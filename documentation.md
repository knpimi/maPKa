# Dokumentacja projektu

Końcowe rozwiązanie zawiera:
- **Aplikację mobilną** (później nazywaną *aplikacją*) – cienki klient (KMP: Android / iOS), korzystający wyłącznie z publicznych endpointów `GET` pod prefiksem `/api/v1`
- **Backend** (nazywany *backendem*) – Go + Docker (zarządzanie danymi, graf nawigacji, wyznaczanie tras, serwowanie planów pięter, autoryzowane endpointy administracyjne)

Nawigacja opiera się o sieć nadajników **iNode**, używających technologii **BLE** do propagacji swojego ID, dzięki czemu użytkownik wie, gdzie się znajduje. Zarządzanie beaconami, budynkami, piętrami, planami graficznymi, pokojami oraz grafem nawigacji odbywa się po stronie backendu poprzez zabezpieczone (`Authorization: Bearer <token>`) endpointy administracyjne (obsługiwane ze Swaggera, skryptów importujących lub przyszłego panelu webowego) — tak aby przyszli administratorzy mogli wprowadzać zmiany **bez konieczności przebudowywania i wydawania nowej wersji aplikacji mobilnej**.

Szczegółowa specyfikacja payloadów JSON, wersjonowania `/api/v1` oraz endpointów administracyjnych znajduje się w pliku [`docs/api-contract.md`](docs/api-contract.md).

---

## MVP 1

### Opis
- **Aplikacja** skanuje pobliskie nadajniki BLE (ID + RSSI), pobiera ich współrzędne z backendu i pokazuje realną lokalizację użytkownika `(x, y)` względem kilku pobliskich nadajników.
- **Backend** przechowuje dane beaconów oraz obsługuje wszystkie wymagane dla tego etapu API (prefiks `/api/v1`):
  - `POST /api/v1/beacon` *(Admin — wymagana autoryzacja)* – dodanie / aktualizacja beacona i jego pozycji `(id, mac, x, y, tx_power, floor_id, is_active, notes)`
  - `DELETE /api/v1/beacon?id=ID` *(Admin — wymagana autoryzacja)* – usunięcie beacona
  - `GET /api/v1/beacon/place?id=ID` – pobranie pozycji `(x, y, tx_power, floor_id)` konkretnego beacona
  - `GET /api/v1/beacons` – pobranie listy aktywnych zarejestrowanych beaconów (do lokalnego cache'u aplikacji mobilnej)

---

## MVP 2

### Opis
- **Aplikacja** jest w stanie prowadzić użytkownika w zakresie jednego budynku (rysowanie trasy wyznaczonej przez backend na planie piętra).
- **Aplikacja** pokazuje dane pokoju po kliknięciu, tj.:
  - **Sala zajęciowa** (`classroom`) – nazwa, typ sali
  - **Pokój / biuro** (`office`) – kto urzęduje w tym pokoju
  - **Inne** (`other`) – w jakich godzinach jest otwarte
- **Backend** przechowuje strukturę budynku (piętra, wymiary fizyczne pięter w metrach, plany graficzne, pokoje, graf korytarzy/schodów/wind), wyznacza najkrótszą ścieżkę (np. A* / Dijkstra) i udostępnia API dla aplikacji:
  - `GET /api/v1/buildings` – lista budynków i ich pięter (wraz z `image_url`, `image_version` oraz lokalnym fallbackiem `image_name`)
  - `GET /api/v1/floors/{id}` – plan piętra (dynamiczny `image_url`, `image_version`, wymiary `width_px`/`height_px`, fizyczna skala `width_meters`/`height_meters` do trilateracji BLE, opcjonalny `path_loss_exponent`), lista pokoi oraz lista aktywnych beaconów przypisanych do piętra
  - `GET /api/v1/rooms/{id}` – szczegóły pokoju (`type`: `classroom` | `office` | `other`, nazwa, typ sali, osoby urzędujące, godziny otwarcia, flaga `is_active` / `closed_reason`)
  - `GET /api/v1/route?from_floor={floorId}&from_x={x}&from_y={y}&to_room_id={roomId}` – wyznaczenie trasy wewnątrz budynku (zwraca uporządkowaną listę odcinków `[{floor_id, transition_type, points: [{x, y}], instruction}]` gotową do narysowania w aplikacji; opcjonalny parametr `accessible=true` dla tras bez schodów)
  - `GET /api/v1/meta` – wersja zbioru danych (`data_version`, `updated_at`) pozwalająca aplikacji mobilnej automatycznie odświeżyć cache po zmianach wprowadzonych przez administratora
  - Autoryzowane endpointy administracyjne (`/api/v1/admin/...`: `POST` / `PUT` / `DELETE`) dla budynków, pięter (w tym upload nowych planów PNG), pokoi oraz węzłów/krawędzi grafu nawigacji (z flagami `is_active` i `is_accessible`)

---

## MVP 3

### Opis
- **Aplikacja** pozwala na nawigację międzybudynkową oraz wyszukiwanie sal i pracowników.
- **Aplikacja** pokazuje dane pokoju po kliknięciu, tj.:
  - **Sala zajęciowa** (`classroom`) – nazwa, typ sali, rozkład kiedy sala jest zajęta
  - **Pokój / biuro** (`office`) – kto urzęduje w tym pokoju, kiedy ma konsultacje
  - **Inne** (`other`) – w jakich godzinach jest otwarte
- **Backend** rozszerza graf nawigacji o połączenia między budynkami oraz harmonogramy pokoi:
  - `GET /api/v1/rooms/{id}` – rozszerzone o harmonogram zajętości sali (`schedule`), godziny konsultacji (`consultations`) oraz datę ostatniej aktualizacji (`updated_at`)
  - `GET /api/v1/route?from_building={bId}&from_floor={fId}&from_x={x}&from_y={y}&to_room_id={roomId}` – wyznaczanie trasy międzybudynkowej (odcinki zawierają `building_id`, `floor_id`, `transition_type`, punkty `[{x, y}]` oraz instrukcję tekstową)
  - `GET /api/v1/search?q={query}` – wyszukiwanie pokoi po numerze/nazwie sali, typie sali lub nazwisku prowadzącego
  - `POST /api/v1/admin/schedules/import` *(Admin)* – masowy import harmonogramów sal i konsultacji (`CSV` / `JSON`), ułatwiający semestralną aktualizację danych

---

## Utrzymywalność i łatwość administracji (Future-Proofing)

Aby przyszli administratorzy systemu mogli zarządzać kampusem bez ingerencji programistów:
1. **Dynamiczne plany pięter**: Aplikacja mobilna pobiera i cache'uje plany z `image_url` (z wersjonowaniem `image_version`), a wbudowane grafiki `image_name` służą jedynie jako fallback offline. Dodanie budynku lub zmiana planu po remoncie nie wymaga aktualizacji aplikacji w sklepach.
2. **Skala fizyczna w metrach (`width_meters`, `height_meters`)**: Każde piętro niesie ze sobą rzeczywiste wymiary w metrach, dzięki czemu algorytm pozycjonowania BLE nie ma zahardkodowanych stałych dla poszczególnych budynków.
3. **Flagi operacyjne (`is_active`, `closed_reason`)**: Administrator może tymczasowo wyłączyć rozładowany beacon, zamkniętą salę albo remontowany korytarz/windę bez usuwania ich konfiguracji z bazy.
4. **Bezpieczeństwo i wersjonowanie API**: Wszystkie endpointy zapisu wymagają autoryzacji (`Bearer token`), a prefiks `/api/v1` chroni starsze wersje aplikacji mobilnej przy przyszłej rozbudowie backendu.

---

## Dodatkowe featury (jak zostanie czas)
- **TTS** – głosowe kierowanie dla osób ze znacznymi problemami wzrokowymi (aplikacja odczytuje pole `instruction` zwracane przez backend dla kolejnych kroków w `GET /api/v1/route`).
- **Lokalizacja GSM / GPS (fallback na zewnątrz)** – w przypadku niewystarczających lub nieprawidłowych danych z beaconów BLE (np. gdy użytkownik znajduje się na zewnątrz poza budynkami), aplikacja wykorzystuje lokalizację z sieci GSM / GPS do określenia położenia na kampusie oraz wyznaczenia trasy do odpowiedniego budynku.
- **Webowy Panel Administracyjny (Map Editor)** – prosty interfejs przeglądarkowy korzystający z `/api/v1/admin/*`, umożliwiający klikanie na planie piętra w celu umieszczania/przesuwania beaconów, pokoi i węzłów/krawędzi grafu nawigacji oraz wgrywania nowych planów pięter i plików CSV z harmonogramami.
- **Trasy dostępne (Accessibility / Wheelchair mode)** – przełącznik w aplikacji wysyłający `accessible=true` do `GET /api/v1/route`, preferujący windy i podjazdy zamiast schodów.
- **Wielojęzyczność (`Accept-Language`)** – obsługa języka angielskiego (np. dla studentów Erasmus) w instrukcjach tras i opisach pokoi.
