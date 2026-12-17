import json
import os
import sys
from datetime import datetime, timezone

from discord_pr.helpers import analyze_pr, fetch_pr_files, find_thread_id, http_json, save_thread_id, truncate, with_query


def build_event_embed(env: dict) -> tuple[dict, bool] | None:
    event = env["EVENT_NAME"]
    action = env.get("ACTION", "")
    pr_num = env["PR_NUMBER"]
    pr_title = env.get("PR_TITLE", "").strip()
    pr_body = env.get("PR_BODY", "")
    pr_url = env.get("PR_URL", "")
    pr_draft = env.get("PR_DRAFT", "false").lower() == "true"
    pr_merged = env.get("PR_MERGED", "false").lower() == "true"
    pr_base = env.get("PR_BASE", "")
    pr_head = env.get("PR_HEAD", "")
    pr_author = env.get("PR_AUTHOR", "")
    pr_avatar = env.get("PR_AVATAR", "")

    ping_roles = False
    author_name = pr_author
    author_avatar = pr_avatar
    embed_url = pr_url

    if event == "pull_request":
        if action == "opened":
            if pr_draft:
                title = f"📝 Draft PR #{pr_num}: {pr_title}"
                color = 0x99AAB5
            else:
                title = f"🔀 PR #{pr_num} Opened: {pr_title}"
                color = 0x5865F2
                ping_roles = True
            description = truncate(pr_body, 3500) or "_No description provided._"
        elif action == "ready_for_review":
            title = f"👀 PR #{pr_num} Ready for Review"
            color = 0x5865F2
            description = f"**{pr_title}** is ready for review (`{pr_head}` → `{pr_base}`)."
            ping_roles = True
        elif action == "reopened":
            title = f"🔄 PR #{pr_num} Reopened"
            color = 0x5865F2
            description = f"Reopened `{pr_head}` → `{pr_base}`."
        elif action == "closed":
            if pr_merged:
                title = f"🟣 PR #{pr_num} Merged"
                color = 0x9B59B6
                description = f"Merged `{pr_head}` into `{pr_base}`."
            else:
                title = f"🔴 PR #{pr_num} Closed"
                color = 0xED4245
                description = "Closed without merging."
        else:
            return None
    elif event == "pull_request_review":
        state = env.get("REVIEW_STATE", "").lower()
        review_body = env.get("REVIEW_BODY", "").strip()
        author_name = env.get("REVIEW_AUTHOR", "") or pr_author
        author_avatar = env.get("REVIEW_AVATAR", "")
        embed_url = env.get("REVIEW_URL", "") or pr_url

        if state == "approved":
            title = f"✅ Approved by {author_name}"
            color = 0x57F287
            description = truncate(review_body, 3500) or "_Approved without comment._"
        elif state == "changes_requested":
            title = f"🛠️ Changes Requested by {author_name}"
            color = 0xED4245
            description = truncate(review_body, 3500) or "_Changes requested._"
        elif state == "commented" and review_body:
            title = f"💬 Review Comment by {author_name}"
            color = 0x99AAB5
            description = truncate(review_body, 3500)
        else:
            return None
    else:
        return None

    embed = {
        "title": truncate(title, 256),
        "url": embed_url,
        "description": description,
        "color": color,
        "timestamp": datetime.now(timezone.utc).isoformat(),
    }
    if author_name:
        embed["author"] = {"name": author_name}
        if author_avatar:
            embed["author"]["icon_url"] = author_avatar
    return embed, ping_roles


def main() -> None:
    env = os.environ
    webhook_url = env["DISCORD_PR_WEBHOOK_URL"]
    github_token = env["GITHUB_TOKEN"]
    repo = env["REPO_NAME"]
    pr_num = env["PR_NUMBER"]
    pr_title = env.get("PR_TITLE", "").strip()
    pr_body = env.get("PR_BODY", "")
    pr_base = env.get("PR_BASE", "")
    pr_head = env.get("PR_HEAD", "")
    pr_labels = {str(lbl).strip().lower() for lbl in (json.loads(env.get("PR_LABELS_JSON") or "[]") or [])}

    result = build_event_embed(env)
    if result is None:
        sys.exit(0)
    embed, ping_roles = result

    thread_id = find_thread_id(repo, pr_num, github_token)
    analysis = analyze_pr(fetch_pr_files(repo, pr_num, github_token), pr_title, pr_body, pr_labels) if (not thread_id or ping_roles) else None

    footer_text = f"{repo} • PR #{pr_num} ({pr_head} → {pr_base})"
    if analysis and not thread_id:
        footer_text += f" • {analysis['file_count']} files ({analysis['total_changes']} lines)"
    embed["footer"] = {"text": footer_text}

    payload = {"embeds": [embed]}
    if ping_roles and analysis:
        roles = analysis["roles_to_ping"]
        payload["content"] = " ".join(f"<@&{r}>" for r in roles)
        payload["allowed_mentions"] = {"parse": [], "roles": roles}

    if thread_id:
        http_json("POST", with_query(webhook_url, {"thread_id": thread_id}), body=payload)
    else:
        payload["thread_name"] = truncate(f"PR #{pr_num}: {pr_title}", 100)
        if analysis and analysis["tag_ids"]:
            payload["applied_tags"] = analysis["tag_ids"]
        response = http_json("POST", with_query(webhook_url, {"wait": "true"}), body=payload)
        new_thread_id = response.get("channel_id")
        if not new_thread_id:
            print(f"::error::Discord did not return channel_id: {response}", file=sys.stderr)
            sys.exit(1)
        save_thread_id(repo, pr_num, github_token, webhook_url, new_thread_id)


if __name__ == "__main__":
    main()
