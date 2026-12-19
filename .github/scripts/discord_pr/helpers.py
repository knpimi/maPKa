import json
import re
import sys
import urllib.error
import urllib.parse
import urllib.request

MOBILE_ROLE_ID = "1557494151061180556"
BACKEND_ROLE_ID = "1574461892108226694"
ADMIN_PANEL_ROLE_ID = "1582811237685665912"

TAG_IDS = {
    "pull_request": "1574482634346864831",  # PR
    "frontend": "1574482861036273935",      # Mobile/Frontend
    "backend": "1574482809748324510",       # Backend
    "ci_infra": "1574484884678778944",      # CI/Infra
    "docs": "1574484919621525585",          # Docs
    "feature": "1574484954887356516",       # Feature
    "bugfix": "1574484980120162304",        # Bugfix
    "refactor": "1574485012064112641",      # Refactor
    "breaking": "1574485040924987614",      # Breaking
    "large_pr": "1574485133816234148",      # Large PR
}

LARGE_PR_THRESHOLD = 500
THREAD_MARKER_RE = re.compile(r"<!--\s*discord-thread-id:(\d+)\s*-->")


def truncate(text: str, limit: int) -> str:
    text = (text or "").strip()
    if len(text) <= limit:
        return text
    return text[: limit - 3].rstrip() + "..."


def with_query(url: str, params: dict) -> str:
    parsed = urllib.parse.urlsplit(url)
    query = urllib.parse.parse_qs(parsed.query)
    for key, value in params.items():
        query[key] = [str(value)]
    return urllib.parse.urlunsplit(
        (parsed.scheme, parsed.netloc, parsed.path, urllib.parse.urlencode(query, doseq=True), parsed.fragment)
    )


def http_json(method: str, url: str, body: dict | None = None, headers: dict | None = None) -> dict | list:
    req_headers = {"User-Agent": "GitHub-Actions-Discord-PR-Notifier/1.0"}
    if headers:
        req_headers.update(headers)
    data = None
    if body is not None:
        data = json.dumps(body).encode("utf-8")
        req_headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=data, headers=req_headers, method=method)
    try:
        with urllib.request.urlopen(req) as resp:
            raw = resp.read().decode("utf-8")
            return json.loads(raw) if raw else {}
    except urllib.error.HTTPError as exc:
        err_body = exc.read().decode("utf-8", errors="replace")
        print(f"::error::HTTP {exc.code} for {method} {url}: {err_body}", file=sys.stderr)
        sys.exit(1)


def gh_headers(github_token: str) -> dict:
    return {
        "Authorization": f"Bearer {github_token}",
        "Accept": "application/vnd.github+json",
        "X-GitHub-Api-Version": "2022-11-28",
    }


def fetch_pr_files(repo: str, pr_num: str, github_token: str) -> list[dict]:
    files = []
    for page in range(1, 4):  # Up to 300 files
        url = f"https://api.github.com/repos/{repo}/pulls/{pr_num}/files?per_page=100&page={page}"
        batch = http_json("GET", url, headers=gh_headers(github_token))
        if not batch:
            break
        files.extend(batch)
        if len(batch) < 100:
            break
    return files


def analyze_pr(files: list[dict], pr_title: str, pr_body: str, pr_labels: set[str]) -> dict:
    paths = [f.get("filename", "") for f in files]
    total_changes = sum(f.get("additions", 0) + f.get("deletions", 0) for f in files)
    title_lower = pr_title.lower()
    body_lower = pr_body.lower()

    has_mobile = any(p.startswith("mobile/") for p in paths) or bool(
        {"mobile", "android", "ios"} & pr_labels
    )
    has_admin_panel = any(p.startswith(("frontend/", "admin/", "web/")) for p in paths) or bool(
        {"admin-panel", "admin", "web", "frontend"} & pr_labels
    )
    has_frontend = has_mobile or has_admin_panel
    has_backend = any(p.startswith(("backend/", "server/", "api/")) for p in paths) or bool(
        {"backend", "server", "api"} & pr_labels
    )
    has_ci = (
        any(
            p.startswith((".github/", "infra/", "deploy/"))
            or "dockerfile" in p.lower()
            or "docker-compose" in p.lower()
            for p in paths
        )
        or bool({"ci", "infra", "ci/infra", "devops"} & pr_labels)
    )
    has_docs = (
        any(p.startswith("docs/") for p in paths)
        or (bool(paths) and all(p.lower().endswith(".md") for p in paths))
        or bool({"docs", "documentation"} & pr_labels)
    )

    is_breaking = (
        bool(re.match(r"^[a-z]+(\([^)]+\))?!:", title_lower))
        or "breaking change" in body_lower
        or "breaking" in pr_labels
    )
    is_bugfix = bool(re.match(r"^fix(\([^)]+\))?!?:", title_lower)) or bool(
        {"bug", "bugfix", "hotfix"} & pr_labels
    )
    is_feature = bool(re.match(r"^feat(\([^)]+\))?!?:", title_lower)) or bool(
        {"feature", "enhancement"} & pr_labels
    )
    is_refactor = bool(re.match(r"^(refactor|chore|perf|style)(\([^)]+\))?!?:", title_lower)) or bool(
        {"refactor", "chore", "tech-debt"} & pr_labels
    )
    is_large = total_changes >= LARGE_PR_THRESHOLD

    # Priority order; capped at Discord's 5-tag maximum
    candidates = ["pull_request"]
    if is_breaking:
        candidates.append("breaking")
    if has_frontend:
        candidates.append("frontend")
    if has_backend:
        candidates.append("backend")
    if has_ci:
        candidates.append("ci_infra")
    if has_docs:
        candidates.append("docs")
    if is_bugfix:
        candidates.append("bugfix")
    elif is_feature:
        candidates.append("feature")
    elif is_refactor:
        candidates.append("refactor")
    if is_large:
        candidates.append("large_pr")

    tag_ids = [TAG_IDS[k] for k in candidates if TAG_IDS.get(k)][:5]

    # Smart role targeting: ping only relevant teams, or all teams for cross-cutting/root PRs
    roles_to_ping = []
    if has_mobile:
        roles_to_ping.append(MOBILE_ROLE_ID)
    if has_admin_panel:
        roles_to_ping.append(ADMIN_PANEL_ROLE_ID)
    if has_backend:
        roles_to_ping.append(BACKEND_ROLE_ID)
    if not roles_to_ping:
        roles_to_ping = [MOBILE_ROLE_ID, ADMIN_PANEL_ROLE_ID, BACKEND_ROLE_ID]

    return {
        "tag_ids": tag_ids,
        "roles_to_ping": roles_to_ping,
        "total_changes": total_changes,
        "file_count": len(files),
    }


def find_thread_id(repo: str, pr_num: str, github_token: str) -> str | None:
    page = 1
    while True:
        url = f"https://api.github.com/repos/{repo}/issues/{pr_num}/comments?per_page=100&page={page}"
        comments = http_json("GET", url, headers=gh_headers(github_token))
        if not comments:
            return None
        for comment in comments:
            match = THREAD_MARKER_RE.search(comment.get("body") or "")
            if match:
                return match.group(1)
        if len(comments) < 100:
            return None
        page += 1


def save_thread_id(repo: str, pr_num: str, github_token: str, webhook_url: str, thread_id: str) -> None:
    guild_id = None
    try:
        webhook_info = http_json("GET", webhook_url)
        guild_id = webhook_info.get("guild_id")
    except SystemExit:
        pass

    if guild_id:
        link = f"https://discord.com/channels/{guild_id}/{thread_id}"
        body = f"🧵 [Open Discord thread for this PR]({link})\n<!-- discord-thread-id:{thread_id} -->"
    else:
        body = f"🧵 Linked to Discord thread `{thread_id}`.\n<!-- discord-thread-id:{thread_id} -->"

    url = f"https://api.github.com/repos/{repo}/issues/{pr_num}/comments"
    http_json("POST", url, body={"body": body}, headers=gh_headers(github_token))
