# maPKa — Backend REST API Contract (MVP 1 – MVP 3)

This document defines the HTTP/JSON contract between the **KMP Mobile App (`frontend/`)**, future **Admin Tools**, and the **Go Backend (`backend/`)**.

- **Base Path & Versioning**: All endpoints below are served under **`/api/v1`** (e.g. `GET /api/v1/beacons`). Prefixing with `/api/v1` ensures future schema changes will not break older installed mobile clients.
- **Localization (Future-Proofing)**: Clients may send `Accept-Language: pl` (default) or `en` so backend-generated route `instruction` strings and labels can be localized later without API changes.

## Design Principles (Thin Mobile Client & Admin Future-Proofing)

1. **Read-Only Mobile Client & Protected Admin Writes**:
   - The mobile app only consumes public `GET` endpoints.
   - All mutating operations (`POST`, `PUT`, `PATCH`, `DELETE` for beacons, buildings, floors, rooms, schedules, and navigation graphs) are backend admin endpoints protected by authentication (`Authorization: Bearer <token>`).
2. **Dynamic Floor Plans with Local Fallback & Real-World Scale**:
   - All composite building schemas in `docs/building-schemas/building_{a..k}.png` have been sliced into **25 individual per-floor images** stored in:
     - `docs/building-schemas/floors/building_{code}_f{floor}.png` (for backend reference / coordinate mapping)
     - `frontend/composeApp/src/commonMain/composeResources/drawable/building_{code}_f{floor}.png` (bundled in the mobile app as offline defaults/fallbacks)
   - To allow future admins to add new buildings or replace renovated floor plans **without rebuilding the mobile app**, `GET /api/v1/floors/{floorId}` supports `image_url` + `image_version` (with `image_name` kept as an offline/local fallback).
   - All `(x, y)` coordinates for beacons, rooms, and route waypoints are **normalized (`0.0` to `1.0`)** relative to the cropped floor image (`x = px / width_px`, `y = py / height_px`, where `(0.0, 0.0)` is the top-left corner and `(1.0, 1.0)` is the bottom-right corner).
   - Each floor provides real-world dimensions (`width_meters`, `height_meters`) and optional BLE calibration (`path_loss_exponent`, default `2.5`) so BLE trilateration works accurately across differently scaled floors and newly added buildings without hardcoding scale factors in the mobile app.
   - `tx_power` is the calibrated RSSI at 1 meter (in dBm, e.g. `-59`), used to estimate distance from BLE RSSI.
3. **Server-Side Pathfinding & Operational Toggles**:
   - The backend stores the walkable navigation graph (corridor nodes, doors, stairs, elevators, 1st-floor indoor *łączniki*, and outdoor connectors) and runs shortest-path routing (A* / Dijkstra).
   - Beacons, rooms, and graph edges support `is_active` flags so admins can temporarily disable a dead beacon, close a room, or route around an out-of-service elevator/corridor without deleting data.
4. **Client Cache Freshness**:
   - Backend `GET` responses should support standard `ETag` / `If-None-Match` headers (or expose `GET /api/v1/meta`) so the mobile client can refresh cached floor plans, beacons, and building catalogs whenever an admin publishes changes.

---

## Reference Table: Buildings & Cropped Floor Schemas

| Building ID | Building Name | Floor ID | Floor Number | Label | Image File (`docs/building-schemas/floors/`) | Image Size (`width_px × height_px`) |
| :--- | :--- | :--- | :---: | :--- | :--- | :---: |
| `a` | Budynek A | `a-f0` | `0` | Parter | `building_a_f0.png` | `221 × 950` |
| `a` | Budynek A | `a-f1` | `1` | Piętro I | `building_a_f1.png` | `223 × 931` |
| `a` | Budynek A | `a-f2` | `2` | Piętro II | `building_a_f2.png` | `203 × 952` |
| `a` | Budynek A | `a-f3` | `3` | Piętro III | `building_a_f3.png` | `192 × 949` |
| `a` | Budynek A | `a-f4` | `4` | Piętro IV | `building_a_f4.png` | `189 × 949` |
| `a` | Budynek A | `a-f5` | `5` | Piętro V | `building_a_f5.png` | `189 × 947` |
| `a` | Budynek A | `a-f6` | `6` | Piętro VI | `building_a_f6.png` | `189 × 949` |
| `b` | Budynek B | `b-f0` | `0` | Parter | `building_b_f0.png` | `361 × 782` |
| `b` | Budynek B | `b-f1` | `1` | Piętro I *(łącznik)* | `building_b_f1.png` | `558 × 767` |
| `b` | Budynek B | `b-f2` | `2` | Piętro II | `building_b_f2.png` | `276 × 783` |
| `c` | Budynek C | `c-f0` | `0` | Parter *(Aula C)* | `building_c_f0.png` | `335 × 813` |
| `c` | Budynek C | `c-f1` | `1` | Piętro I *(łącznik)* | `building_c_f1.png` | `286 × 816` |
| `c` | Budynek C | `c-f2` | `2` | Piętro II | `building_c_f2.png` | `287 × 813` |
| `d` | Budynek D | `d-f0` | `0` | Parter | `building_d_f0.png` | `374 × 822` |
| `d` | Budynek D | `d-f1` | `1` | Piętro I *(łącznik)* | `building_d_f1.png` | `297 × 823` |
| `d` | Budynek D | `d-f2` | `2` | Piętro II | `building_d_f2.png` | `286 × 824` |
| `e` | Budynek E | `e-f0` | `0` | Parter | `building_e_f0.png` | `1467 × 825` |
| `g` | Budynek G | `g-f0` | `0` | Parter | `building_g_f0.png` | `719 × 810` |
| `g` | Budynek G | `g-f1` | `1` | Piętro I | `building_g_f1.png` | `474 × 829` |
| `j` | Budynek J | `j-f0` | `0` | Parter | `building_j_f0.png` | `700 × 836` |
| `j` | Budynek J | `j-f1` | `1` | Piętro I *(łącznik)* | `building_j_f1.png` | `653 × 860` |
| `j` | Budynek J | `j-f2` | `2` | Piętro II | `building_j_f2.png` | `277 × 820` |
| `k` | Budynek K | `k-f0` | `0` | Parter | `building_k_f0.png` | `652 × 865` |
| `k` | Budynek K | `k-f1` | `1` | Piętro I *(łącznik)* | `building_k_f1.png` | `650 × 906` |
| `k` | Budynek K | `k-f2` | `2` | Piętro II | `building_k_f2.png` | `279 × 829` |

---

## MVP 1 — Beacons & Live BLE Positioning

### 1. `GET /api/v1/beacon/place?id={id}`
Returns the placement of a single beacon by its iNode hardware ID / MAC address (or internal ID).

**Response `200 OK`**:
```json
{
  "id": "inode-a0-01",
  "mac": "D0:39:72:A1:B2:C3",
  "name": "Budynek A - Parter Wejście",
  "building_id": "a",
  "floor_id": "a-f0",
  "x": 0.52,
  "y": 0.48,
  "tx_power": -59,
  "is_active": true,
  "notes": "Mounted above main entrance door (2.5m)",
  "updated_at": "2026-10-01T10:00:00Z"
}
```
> **Optional maintenance fields**: `is_active` (defaults to `true`), `notes`, and `updated_at` help admins track hardware mounting locations and temporarily disable dead beacons without deleting them.

### 2. `GET /api/v1/beacons`
Optional query parameters: `?floor_id={floorId}`, `?building_id={buildingId}`, or `?include_inactive=true` (defaults to returning active beacons only).
Returns registered beacons so the mobile app can preload/cache them and compute live `(x, y)` at 5–10 Hz without waiting for network calls on every BLE packet.

**Response `200 OK`**:
```json
{
  "beacons": [
    {
      "id": "inode-a0-01",
      "mac": "D0:39:72:A1:B2:C3",
      "name": "Budynek A - Parter Północ",
      "building_id": "a",
      "floor_id": "a-f0",
      "x": 0.55,
      "y": 0.22,
      "tx_power": -59,
      "is_active": true,
      "notes": "North corridor ceiling",
      "updated_at": "2026-10-01T10:00:00Z"
    },
    {
      "id": "inode-a0-02",
      "mac": "D0:39:72:A1:B2:C4",
      "name": "Budynek A - Parter Środek",
      "building_id": "a",
      "floor_id": "a-f0",
      "x": 0.55,
      "y": 0.48,
      "tx_power": -59,
      "is_active": true,
      "notes": "Central lobby column",
      "updated_at": "2026-10-01T10:00:00Z"
    }
  ]
}
```

### 3. `POST /api/v1/beacon` *(Backend Admin — Auth Required)*
Registers or updates (upserts) a beacon. Requires `Authorization: Bearer <token>`.

**Request Body**:
```json
{
  "id": "inode-a0-01",
  "mac": "D0:39:72:A1:B2:C3",
  "name": "Budynek A - Parter Północ",
  "building_id": "a",
  "floor_id": "a-f0",
  "x": 0.55,
  "y": 0.22,
  "tx_power": -59,
  "is_active": true,
  "notes": "North corridor ceiling"
}
```

### 4. `DELETE /api/v1/beacon?id={id}` *(Backend Admin — Auth Required)*
Deletes a beacon by ID. Requires `Authorization: Bearer <token>`. Returns `200 OK` or `204 No Content`.

---

## MVP 2 — Single-Building Navigation & Room Details

### 1. `GET /api/v1/buildings`
Lists available buildings (`a`, `b`, `c`, `d`, `e`, `g`, `j`, `k`) and their floors.

**Response `200 OK`**:
```json
{
  "buildings": [
    {
      "id": "a",
      "name": "Budynek A",
      "code": "A",
      "floors": [
        { "id": "a-f0", "number": 0, "name": "Parter", "image_name": "building_a_f0.png", "image_url": "/static/floors/building_a_f0.png", "image_version": 1 },
        { "id": "a-f1", "number": 1, "name": "Piętro I", "image_name": "building_a_f1.png", "image_url": "/static/floors/building_a_f1.png", "image_version": 1 },
        { "id": "a-f2", "number": 2, "name": "Piętro II", "image_name": "building_a_f2.png", "image_url": "/static/floors/building_a_f2.png", "image_version": 1 },
        { "id": "a-f3", "number": 3, "name": "Piętro III", "image_name": "building_a_f3.png", "image_url": "/static/floors/building_a_f3.png", "image_version": 1 },
        { "id": "a-f4", "number": 4, "name": "Piętro IV", "image_name": "building_a_f4.png", "image_url": "/static/floors/building_a_f4.png", "image_version": 1 },
        { "id": "a-f5", "number": 5, "name": "Piętro V", "image_name": "building_a_f5.png", "image_url": "/static/floors/building_a_f5.png", "image_version": 1 },
        { "id": "a-f6", "number": 6, "name": "Piętro VI", "image_name": "building_a_f6.png", "image_url": "/static/floors/building_a_f6.png", "image_version": 1 }
      ]
    }
  ]
}
```

### 2. `GET /api/v1/floors/{floorId}`
Returns the floor dimensions (in pixels and real-world meters), dynamic `image_url` + local fallback `image_name`, BLE calibration metadata, all clickable rooms on the floor, and active beacons assigned to this floor.

**Response `200 OK`**:
```json
{
  "id": "a-f1",
  "building_id": "a",
  "number": 1,
  "name": "Piętro I",
  "image_name": "building_a_f1.png",
  "image_url": "/static/floors/building_a_f1.png",
  "image_version": 1,
  "width_px": 223,
  "height_px": 931,
  "width_meters": 18.0,
  "height_meters": 75.0,
  "path_loss_exponent": 2.5,
  "updated_at": "2026-10-01T10:00:00Z",
  "beacons": [
    {
      "id": "inode-a1-01",
      "mac": "D0:39:72:A1:B2:D1",
      "x": 0.55,
      "y": 0.30,
      "tx_power": -59,
      "is_active": true
    }
  ],
  "rooms": [
    {
      "id": "A104",
      "name": "A104",
      "type": "classroom",
      "x": 0.34,
      "y": 0.24,
      "is_active": true
    },
    {
      "id": "A112",
      "name": "A112",
      "type": "office",
      "x": 0.72,
      "y": 0.23,
      "is_active": true
    },
    {
      "id": "A123",
      "name": "A123 (Stołówka / Bufet)",
      "type": "other",
      "x": 0.36,
      "y": 0.65,
      "is_active": true
    }
  ]
}
```
> **Client Image Loading Rule**: If `image_url` is present, the mobile app downloads and caches it locally (invalidating cache when `image_version` increases). If `image_url` is null or the device is offline, the mobile app falls back to the bundled drawable matching `image_name`.
> **Physical Scale Rule**: `width_meters` and `height_meters` represent the real-world physical span of the cropped floor image so BLE trilateration can convert distances in meters into normalized `(0.0..1.0)` coordinates for any floor without hardcoded building constants.

### 3. `GET /api/v1/rooms/{roomId}`
Returns room metadata when the user taps a room on the map.
- `type` is one of: `"classroom"` | `"office"` | `"other"`.
- In **MVP 2**, `classroom_type`, `occupants`, and `opening_hours` are populated.
- In **MVP 3**, `schedule` (for `classroom`) and `consultations` inside `occupants` (for `office`) are populated.
- `is_active` (default `true`), `closed_reason` (optional), and `updated_at` allow admins to communicate temporary closures (e.g. renovation) and data freshness.

**Response `200 OK` (Classroom — Sala zajęciowa)**:
```json
{
  "id": "A104",
  "building_id": "a",
  "floor_id": "a-f1",
  "name": "Sala A104",
  "type": "classroom",
  "is_active": true,
  "closed_reason": null,
  "classroom_type": "Sala wykładowa / ćwiczeniowa",
  "occupants": [],
  "opening_hours": null,
  "schedule": [],
  "updated_at": "2026-10-01T10:00:00Z"
}
```

**Response `200 OK` (Office — Pokój / biuro)**:
```json
{
  "id": "A112",
  "building_id": "a",
  "floor_id": "a-f1",
  "name": "Pokój A112",
  "type": "office",
  "is_active": true,
  "closed_reason": null,
  "classroom_type": null,
  "occupants": [
    {
      "name": "dr inż. Jan Kowalski",
      "title": "Adiunkt",
      "consultations": []
    }
  ],
  "opening_hours": null,
  "schedule": [],
  "updated_at": "2026-10-01T10:00:00Z"
}
```

**Response `200 OK` (Other — Inne, np. Stołówka / Sklep / Dziekanat)**:
```json
{
  "id": "A123",
  "building_id": "a",
  "floor_id": "a-f1",
  "name": "Bufet A123",
  "type": "other",
  "is_active": true,
  "closed_reason": null,
  "classroom_type": null,
  "occupants": [],
  "opening_hours": "Pon-Pt 08:00 - 16:00",
  "schedule": [],
  "updated_at": "2026-10-01T10:00:00Z"
}
```

### 4. `GET /api/v1/route`
Computes the shortest walkable path from the user's current position to a target room.

**Query Parameters**:
- `from_floor` (required) — current `floor_id` (e.g. `a-f0`)
- `from_x` (required) — current normalized user X (`0.0..1.0`, e.g. `0.52`)
- `from_y` (required) — current normalized user Y (`0.0..1.0`, e.g. `0.48`)
- `to_room_id` (required) — destination `room_id` (e.g. `A104`)
- `from_building` (optional in MVP 2, used in MVP 3) — current `building_id` (e.g. `a`)
- `accessible` (optional boolean, default `false`) — when `true`, prefer step-free edges (elevators/ramps) and avoid stairs

**Response `200 OK`**:
```json
{
  "destination_room_id": "A104",
  "total_distance_meters": 145,
  "estimated_duration_seconds": 180,
  "steps": [
    {
      "step_index": 0,
      "building_id": "a",
      "floor_id": "a-f0",
      "is_outdoor": false,
      "transition_type": "stairs",
      "distance_meters": 28,
      "instruction": "Idź do klatki schodowej lub windy na środku korytarza",
      "points": [
        { "x": 0.52, "y": 0.48 },
        { "x": 0.45, "y": 0.51 }
      ]
    },
    {
      "step_index": 1,
      "building_id": "a",
      "floor_id": "a-f1",
      "is_outdoor": false,
      "transition_type": "walk",
      "distance_meters": 52,
      "instruction": "Na 1. piętrze idź korytarzem w górę planu do sali A104 po lewej",
      "points": [
        { "x": 0.45, "y": 0.51 },
        { "x": 0.55, "y": 0.51 },
        { "x": 0.55, "y": 0.24 },
        { "x": 0.34, "y": 0.24 }
      ]
    }
  ]
}
```
> `transition_type` (optional): one of `"walk" | "stairs" | "elevator" | "ramp" | "connector" | "outdoor"`. Allows the UI to render appropriate icons/badges and support accessibility routing without breaking schema changes.
> `total_distance_meters`, `estimated_duration_seconds`, and per-step `distance_meters` are optional numeric summary fields used by the mobile turn-by-turn UI to display ETA and segment lengths.

---

## MVP 3 — Multi-Building Navigation, Schedules & Search

### 1. Extended `GET /api/v1/rooms/{roomId}` (with `schedule` & `consultations`)

**Classroom with occupancy schedule**:
```json
{
  "id": "A104",
  "building_id": "a",
  "floor_id": "a-f1",
  "name": "Sala A104",
  "type": "classroom",
  "is_active": true,
  "closed_reason": null,
  "classroom_type": "Sala ćwiczeniowa",
  "occupants": [],
  "opening_hours": null,
  "schedule": [
    {
      "day_of_week": "MONDAY",
      "start_time": "08:15",
      "end_time": "09:45",
      "subject": "Programowanie Urządzeń Mobilnych",
      "lecturer": "dr inż. Jan Kowalski"
    },
    {
      "day_of_week": "MONDAY",
      "start_time": "10:00",
      "end_time": "11:30",
      "subject": "Sieci Komputerowe",
      "lecturer": "dr Anna Nowak"
    }
  ],
  "updated_at": "2026-10-01T10:00:00Z"
}
```

**Office with consultation hours**:
```json
{
  "id": "A112",
  "building_id": "a",
  "floor_id": "a-f1",
  "name": "Pokój A112",
  "type": "office",
  "is_active": true,
  "closed_reason": null,
  "classroom_type": null,
  "occupants": [
    {
      "name": "dr inż. Jan Kowalski",
      "title": "Adiunkt",
      "consultations": [
        {
          "day_of_week": "WEDNESDAY",
          "start_time": "12:00",
          "end_time": "13:30",
          "notes": "Pokój A112"
        }
      ]
    }
  ],
  "opening_hours": null,
  "schedule": [],
  "updated_at": "2026-10-01T10:00:00Z"
}
```

### 2. Multi-Building `GET /api/v1/route`
Uses the same schema as MVP 2 `GET /api/v1/route`.
- Buildings **B, C, D, J, K** are connected indoors via **Piętro I corridors (*łączniki*)** (`b-f1`, `c-f1`, `d-f1`, `j-f1`, `k-f1`), so a route from Building B (`b-f0`) to Building C (`C204` on `c-f2`) can go:
  1. `b-f0` → stairs to `b-f1`
  2. `b-f1` → through 1st-floor *łącznik* into `c-f1`
  3. `c-f1` → stairs to `c-f2` → `C204`
- For unconnected buildings (e.g. Building A to Building G), the route includes an outdoor transition step (`"is_outdoor": true`, `"transition_type": "outdoor"`) from Building A's Parter entrance (`a-f0`) to Building G's Parter entrance (`g-f0`).

### 3. `GET /api/v1/search?q={query}`
Searches active rooms across all buildings (`A, B, C, D, E, G, J, K`) by room code (`A104`, `Aula C`, `G23`), classroom type, or lecturer surname.

**Response `200 OK`**:
```json
{
  "results": [
    {
      "room_id": "A112",
      "room_name": "Pokój A112",
      "type": "office",
      "building_id": "a",
      "building_name": "Budynek A",
      "floor_id": "a-f1",
      "floor_name": "Piętro I",
      "matched_text": "dr inż. Jan Kowalski"
    }
  ]
}
```

---

## Dataset Sync & Admin Management (Future-Proofing)

To ensure future university administrators can maintain buildings, floor plans, beacons, schedules, and navigation graphs without editing raw SQL or rebuilding the mobile app, the backend should expose the following metadata and protected admin endpoints.

### 1. `GET /api/v1/meta` *(Public — Client Cache Sync)*
Returns the current dataset version so the mobile client knows when to refresh cached beacons, buildings, or floor plans.

**Response `200 OK`**:
```json
{
  "data_version": 12,
  "updated_at": "2026-10-01T10:00:00Z"
}
```

### 2. Admin Authentication
All mutating endpoints (`POST`, `PUT`, `PATCH`, `DELETE`) — including `POST /api/v1/beacon`, `DELETE /api/v1/beacon`, and `/api/v1/admin/*` — must require an authenticated admin credential:
```http
Authorization: Bearer <admin_jwt_or_api_token>
```
Unauthenticated requests must return `401 Unauthorized`; insufficient privileges must return `403 Forbidden`.

The admin web panel supports **two authentication flows** (both producing a `Bearer` credential sent in `Authorization`):

#### 2a. `POST /api/v1/admin/login` *(Public — Admin Account Sign-In)*
Authenticates an administrator account with email & password and returns a signed Bearer JWT.

**Request Body**:
```json
{
  "email": "admin@mech.pk.edu.pl",
  "password": "secret-password",
  "remember_me": true
}
```

**Response `200 OK`**:
```json
{
  "access_token": "<signed_jwt>",
  "token_type": "Bearer",
  "expires_at": "2026-10-08T10:00:00Z",
  "admin": {
    "id": "adm-01",
    "email": "admin@mech.pk.edu.pl",
    "name": "Jakub M."
  }
}
```
Invalid credentials return `401 UNAUTHORIZED` using the standard error envelope.

#### 2b. `GET /api/v1/admin/auth/me` *(Protected — Session / API Token Verification)*
Validates either a login JWT (`auth_type: "session"`) or a static admin API token (`auth_type: "api_token"`) so the admin panel can verify active credentials on startup or direct Bearer token sign-in.

**Response `200 OK`**:
```json
{
  "auth_type": "session",
  "admin": {
    "id": "adm-01",
    "email": "admin@mech.pk.edu.pl",
    "name": "Jakub M."
  }
}
```

> **Immediate Persistence & Dataset Versioning**: Every successful admin mutation (`POST`, `PUT`, `PATCH`, `DELETE`) persists immediately and automatically increments `data_version` (exposed via `GET /api/v1/meta`). No separate draft/publish workflow is required.

### 3. Recommended Admin CRUD & Bulk Import Endpoints
These endpoints power Swagger UI, automated university scripts, or a future **Web Admin Map Editor**:

| Resource | Endpoints | Purpose |
| :--- | :--- | :--- |
| **Buildings** | `POST /api/v1/admin/buildings`<br>`PUT /api/v1/admin/buildings/{id}`<br>`DELETE /api/v1/admin/buildings/{id}` | Add or rename campus buildings without a mobile app release. |
| **Floors & Maps** | `POST /api/v1/admin/floors`<br>`PUT /api/v1/admin/floors/{id}`<br>`DELETE /api/v1/admin/floors/{id}`<br>`POST /api/v1/admin/floors/{id}/image` | Manage floor metadata (`width_meters`, `height_meters`, `path_loss_exponent`) and upload/replace floor plan images (`multipart/form-data`), automatically incrementing `image_version`. |
| **Rooms** | `POST /api/v1/admin/rooms`<br>`PUT /api/v1/admin/rooms/{id}`<br>`DELETE /api/v1/admin/rooms/{id}` | Create/update room coordinates, type, occupants, opening hours, and `is_active` / `closed_reason`. |
| **Schedules & Consultations** | `POST /api/v1/admin/schedules/import` | Bulk import (`JSON` or `CSV`) for semester-start timetable and consultation updates (supports replace-per-room or full-semester sync). |
| **Navigation Graph** | `GET /api/v1/admin/graph`<br>`POST / PUT / DELETE /api/v1/admin/graph/nodes/{id}`<br>`POST / PUT / DELETE /api/v1/admin/graph/edges/{id}` | Manage corridor nodes and edges (`weight`, `transition_type`, `is_accessible`, `is_active`) so admins can visually edit routes or temporarily close corridors/elevators. |

---

## Standard Error Format

All `4xx` / `5xx` responses from the backend should return:
```json
{
  "error": {
    "code": "NOT_FOUND",
    "message": "Beacon with id 'inode-99' was not found"
  }
}
```
