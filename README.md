# maPKa

System nawigacji wewnątrzbudynkowej i kampusowej dla **Wydziału Mechanicznego Politechniki Krakowskiej (PK WM)** oparty na sieci nadajników **iNode BLE (Bluetooth Low Energy)**.

---

## Architektura i Stack Technologiczny

Projekt jest zorganizowany jako monorepo składające się z trzech głównych części:

1. **Aplikacja mobilna (`mobile/`)** — **Kotlin Multiplatform (KMP) + Compose Multiplatform** (`Android` oraz `iOS`):
   - Cienki klient (*thin client*) komunikujący się z backendem po REST API (`GET`).
   - Skanowanie nadajników BLE **iNode** (`ID / MAC`, `RSSI`) i wyznaczanie pozycji użytkownika `(x, y)` w czasie rzeczywistym.
   - Wyświetlanie interaktywnych planów pięter (25 wyciętych schematów dla budynków `A, B, C, D, E, G, J, K`), rysowanie trasy nawigacji oraz podgląd szczegółów sal i biur.
2. **Panel administracyjny / Frontend (`frontend/`)** — **React + TypeScript + Vite (Bun)**:
   - Webowy panel administracyjny do zarządzania mapami pięter, rozmieszczeniem beaconów, danymi pokoi oraz grafem nawigacji.
3. **Backend (`backend/`)** — **Go + Docker**:
   - Przechowywanie rozmieszczenia beaconów, budynków, pięter, pokoi oraz harmonogramów zajęć i konsultacji.
   - Przechowywanie grafu nawigacji (korytarze, klatki schodowe, windy, łączniki na 1. piętrze, przejścia między budynkami) oraz wyznaczanie najkrótszej trasy (`GET /api/v1/route`).

---

## Struktura Repozytorium

```text
maPKa/
├── backend/                  # Backend w Go + konfiguracja Docker
├── frontend/                 # Panel administracyjny web (React + TypeScript + Vite)
│   ├── src/                  # Kod źródłowy aplikacji webowej
│   ├── public/               # Zasoby statyczne
│   └── package.json          # Konfiguracja zależności i skryptów (Bun / Vite)
├── mobile/                   # Aplikacja mobilna KMP (Android & iOS)
│   ├── composeApp/src/
│   │   ├── commonMain/       # Współdzielone UI (Compose), modele, API (Ktor), pozycjonowanie BLE
│   │   ├── commonTest/       # Testy jednostkowe logiki współdzielonej
│   │   ├── androidMain/      # Implementacje natywne Android (BLE, TTS)
│   │   └── iosMain/          # Implementacje natywne iOS (CoreBluetooth, TTS)
│   ├── gradle/
│   └── iosApp/               # Projekt Xcode dla iOS
├── docs/
│   ├── api-contract.md       # Pełna specyfikacja REST API i payloadów JSON (MVP 1–3)
│   └── building-schemas/     # Schematy budynków A, B, C, D, E, G, J, K
│       └── floors/           # 25 wyciętych planów pojedynczych pięter (building_{code}_f{floor}.png)
├── documentation.md          # Wymagania funkcjonalne i opis etapów MVP 1–3
├── AGENTS.md                 # Wytyczne architektoniczne dla agentów AI
└── GEMINI.md                 # Konfiguracja kontekstu Gemini
```

---

## Roadmapa / Milestones

Szczegółowy zakres funkcjonalny znajduje się w [`documentation.md`](documentation.md), a pełny kontrakt endpointów i formatów JSON w [`docs/api-contract.md`](docs/api-contract.md).

- **[MVP 1 — Lokalizacja BLE (iNode)](https://github.com/knpimi/maPKa/milestone/1)**
  - Skanowanie pobliskich beaconów BLE i pokazywanie realnej lokalizacji użytkownika `(x, y)` na planie.
  - Endpointy backendu (`/api/v1`): `POST /api/v1/beacon`, `DELETE /api/v1/beacon?id=ID`, `GET /api/v1/beacon/place?id=ID`, `GET /api/v1/beacons`.
- **[MVP 2 — Nawigacja w jednym budynku i dane pokoi](https://github.com/knpimi/maPKa/milestone/2)**
  - Prowadzenie użytkownika do wybranego pokoju w obrębie jednego budynku (`GET /api/v1/route`).
  - Dynamiczne plany pięter (`image_url` + lokalny fallback `image_name`) oraz fizyczna skala pięter w metrach (`width_meters`, `height_meters`).
  - Szczegóły pokoju po kliknięciu (`GET /api/v1/rooms/{id}`):
    - **Sala zajęciowa** – nazwa, typ sali
    - **Pokój / biuro** – osoby urzędujące w pokoju
    - **Inne** – godziny otwarcia
- **[MVP 3 — Nawigacja międzybudynkowa i harmonogramy](https://github.com/knpimi/maPKa/milestone/3)**
  - Nawigacja między budynkami kampusu (przez łączniki wewnątrzbudynkowe oraz przejścia zewnętrzne).
  - Rozszerzone dane pokoi: rozkład zajętości sal zajęciowych oraz godziny konsultacji pracowników (z możliwością masowego importu CSV/JSON po stronie admina).
  - Wyszukiwarka sal i prowadzących (`GET /api/v1/search?q=...`).
- **[Extra — TTS i narzędzia administracyjne](https://github.com/knpimi/maPKa/milestone/4)**
  - Głosowe komunikaty nawigacyjne (*Text-to-Speech*) dla osób ze znacznymi problemami wzrokowymi.
  - Webowy panel administracyjny (edytor mapy, beaconów, pokoi i grafu nawigacji) oraz tryb tras dostępnych (`accessible=true`).

---

## Obsługiwane Budynki i Plany Pięter

W katalogu [`docs/building-schemas/floors/`](docs/building-schemas/floors/) (oraz w zasobach aplikacji mobilnej `composeResources/drawable/`) znajduje się **25 gotowych planów pięter**:

| Budynek | Liczba pięter | Identyfikatory pięter (`floor_id`) | Uwagi |
| :--- | :---: | :--- | :--- |
| **Budynek A** | 7 | `a-f0` … `a-f6` (Parter – Piętro VI) | 2 wejścia główne, windy, stołówka/bufet |
| **Budynek B** | 3 | `b-f0` … `b-f2` (Parter – Piętro II) | Łącznik międzybudynkowy na Piętrze I |
| **Budynek C** | 3 | `c-f0` … `c-f2` (Parter – Piętro II) | Aula C, łącznik na Piętrze I |
| **Budynek D** | 3 | `d-f0` … `d-f2` (Parter – Piętro II) | Łącznik na Piętrze I |
| **Budynek E** | 1 | `e-f0` (Parter) | Układ parterowy |
| **Budynek G** | 2 | `g-f0` … `g-f1` (Parter – Piętro I) | Układ z dużymi salami `G18`, `G23`, `G127` |
| **Budynek J** | 3 | `j-f0` … `j-f2` (Parter – Piętro II) | Łącznik na Parterze i Piętrze I |
| **Budynek K** | 3 | `k-f0` … `k-f2` (Parter – Piętro II) | Łącznik na Parterze i Piętrze I |

---

## Uruchomienie lokalne

### Frontend / Panel administracyjny (`frontend/`)

```bash
cd frontend
bun install
bun run dev
```

Dodatkowe komendy: `bun run build` (budowanie produkcyjne), `bun run lint` (ESLint).

### Aplikacja mobilna (`mobile/`)

```bash
cd mobile
./gradlew check
```

Projekt można otworzyć w Android Studio (dla Androida) lub w Xcode (`mobile/iosApp` dla iOS).

---

## Dokumentacja Techniczna

- [`documentation.md`](documentation.md) — wymagania projektowe i podział na MVP.
- [`docs/api-contract.md`](docs/api-contract.md) — specyfikacja REST API, układ współrzędnych `(x, y)` (`0.0..1.0`), wymiary grafik pięter oraz przykładowe odpowiedzi JSON dla zespołu backendowego i mobilnego.
- [Makiety UI w Figmie (read-only)](https://www.figma.com/design/wZh48QjlhyLXJu3EsRwkCz/maPKa?node-id=1-801) — projekt interfejsu dla aplikacji mobilnej (`mobile/`) i panelu administracyjnego (`frontend/`).
