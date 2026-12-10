# Diagnostyka Arena Pilot — co, jak i dlaczego

Dokument opisuje mechanizm raportów diagnostyczny dodany w wersji 0.2.0.

## Zasady

1. **Opt-in.** Domyślnie wyłączone. Aplikacja nie wysyła niczego, dopóki użytkownik nie włączy przełącznika w `Ustawienia → Diagnostyka` **i** nie poda endpointu.
2. **Lokalnie zawsze.** Bufor technicznych wpisów (max 500) działa bez sieci. Można go wyeksportować, udostępnić i usunąć jednym dotknięciem — bez włączania wysyłania.
3. **Redakcja przed zapisem.** `redact()` usuwa maile, tokeny, klucze API i długie hexy, zanim cokolwiek trafi do pliku.
4. **Insert-only.** Tabela Supabase ma RLS: klient z kluczem publishable może tylko dodawać wpisy; odczyt jest zarezerwowany dla właściciela projektu.
5. **Brak zdalnego sterowania.** Aplikacja nie ma żadnego kanału poleceń, usługi dostępności ani możliwości wykonania kodu z zewnątrz. Raporty służą do znajdowania błędów, nie do kontrolowania telefonu.

## Co dokładnie jest zbierane

| Pole | Przykład | Po co |
| --- | --- | --- |
| `ts` | `1765320000000` | Kiedy wystąpiło zdarzenie |
| `app` | `0.2.0` | Która wersja aplikacji |
| `android` | `34` | Wersja systemu (diagnoza problemów z powiadomieniami / FGS) |
| `device` | losowy UUID instalacji | Powiązanie wpisów z jednego telefonu, bez identyfikacji osoby |
| `category` | `APP`, `WORKER`, `TELEMETRY` | Gdzie szukać błędu |
| `level` | `INFO`, `WARN`, `ERROR` | Priorytet |
| `message` | `observer injected: null` | Krótka, zredagowana wiadomość techniczna (max 300 znaków) |
| `counters` | `{"stalled": 1}` | Opcjonalne liczniki |

**Nigdy nie zbierane:** treść promptów, zawartość strony z WebView, pliki z workspace,
ciasteczka, tokeny sesji, adresy e-mail, schowek, kontakty, lokalizacja, historia przeglądania.

## Format i miejsce zapisu

- Lokalnie: `filesDir/diagnostics.jsonl` (JSON Lines, append, przycinany do 500 wpisów).
- Wysyłka: `POST {SUPABASE_URL}/rest/v1/arena_pilot_diagnostics` z nagłówkami
  `apikey`, `Authorization: Bearer`, `Prefer: return=minimal`. Body = tablica wpisów.
- Po udanym HTTP 2xx bufor jest czyszczony i dopisywany jest jeden wpis potwierdzający.

## Uruchomienie Supabase

1. Zastosuj migrację [`../supabase/migrations/0001_arena_pilot_diagnostics.sql`](../supabase/migrations/0001_arena_pilot_diagnostics.sql)
   w wybranym projekcie (SQL Editor albo konektor Supabase → `create_migration`).
2. Skopiuj **Project URL** oraz **publishable / anon key** (klucz publiczny, zgodny z RLS — nie jest sekretem).
3. W aplikacji: `Ustawienia → Diagnostyka → Automatyczne raporty` → wklej oba pola.
4. Opcjonalnie `Wyślij / udostępnij`, żeby sprawdzić połączenie od razu.

> **Stan na 2026-12-09 (po decyzji użytkownika):** konto miało zajęty limit 2 darmowych
> projektów, więc wybrano istniejący projekt **`rejson-widgets`** (`hzbqzfimtroixnldzjeq`,
> `eu-central-1`). Zastosowano dwie migracje: utworzenie tabeli z RLS oraz zacieśnienie
> grantów (`anon` ma wyłącznie `INSERT`). Endpoint i klucz publishable są wbudowane w APK
> jako wartości domyślne — użytkownik nadal musi sam włączyć przełącznik.
> Klucz `service_role` nie jest i nigdy nie będzie używany w aplikacji.

## Dlaczego nie „kontrola wszystkiego"

Zdalne sterowanie aplikacją z zewnątrz wymagałoby jednego z: usługi dostępności,
uprawnień device-owner, zdalnego wykonywania kodu albo stałego kanału poleceń.
Każda z tych rzeczy zamienia aplikację monitorującą w potencjalne narzędzie
nadwzględne i jest klasycznym wektorem ataku. Świadomie tego nie implementuję.
Agent pracujący nad kodem może **czytać zredagowane raporty** (przez konektor Supabase)
i na ich podstawie poprawiać kod — ale nie ma dostępu do Twojego urządzenia;
aplikację musisz uruchomić i przetestować sam.
