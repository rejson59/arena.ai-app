# Arena Pilot — specyfikacja finalna (v3)

> **To jest jedyny aktualny dokument.** Zastępuje [`PROPOZYCJA_PRODUKTU.md`](./PROPOZYCJA_PRODUKTU.md) (v1, web) i [`PROPOZYCJA_v2_ANDROID.md`](./PROPOZYCJA_v2_ANDROID.md) (v2, warianty architektury).
> Data: 2026-12-09 · Status: **decyzje zamknięte, przechodzimy do implementacji** · Język: PL

---

## 1. Zamknięte decyzje

| Obszar | Decyzja |
| --- | --- |
| Produkt | **Działający plik `.apk`** — natywna aplikacja Android, instalowana sideloadem. Nie strona WWW, nie rozszerzenie jako produkt końcowy |
| Stack | **Kotlin + Jetpack Compose + Material 3** |
| Źródło danych | **Wszystko w APK**: osadzony WebView otwiera `arena.ai/agent`, a wstrzyknięty obserwator JS przekazuje zdarzenia do Kotlin przez `JavascriptInterface`. Zero chmury, zero kont, zero komputera |
| Backend | **Brak.** Supabase i Vercel nie są potrzebne. Jedyna zewnętrzna usługa: **GitHub Actions jako maszyna budująca APK** (nie jest to zależność działającej aplikacji) |
| Powiadomienia | **Decyzja agenta:** foreground service + trwałe powiadomienie grupowe + WorkManager (wykrywanie zastoju, restart po restarcie) + próba wyłączenia optymalizacji baterii. Bez Firebase na start (FCM wymagałoby projektu i `google-services.json` od użytkownika) |
| „Kontrola" | **Podgląd statusu + alerty + odpowiedź z powiadomienia/czatu + wiele więcej przydatnych funkcji**. Bez kill switcha w fazie 1 |
| Priorytet MVP | **Live status + timeline w formie czatu** |
| Język | PL + EN z przełącznikiem w aplikacji |
| minSdk | 26 (Android 8.0), target/compile 35 |

---

## 2. Produkt w jednym zdaniu

> **Arena Pilot** trzyma status Twoich agentów z arena.ai w stałym powiadomieniu na Androidzie, pokazuje ich pracę jako czat z załącznikami i pozwala odpowiedzieć prosto z paska powiadomień — bez konta, bez serwera i bez odpalania przeglądarki na komputerze.

Dlaczego to ma sens: Arena jest platformą rankingową (publiczny indeks, `$/task`, `time/task`, „Live Agent Sessions" na [leaderboard](https://arena.ai/leaderboard)), a nie osobistym kokpitem. Agent Mode potrafi sam planować i wykonywać wieloetapowe zadania z narzędziami (bash, search, obrazy, pliki) [1](https://arena.ai/blog/agent-mode), model jest losowany i nieujawniany, a dzienne saldo kredytów nie jest publikowane [2](https://www.stork.ai/en/arena-ai-agent). Użytkownicy zachowują się jak „hands-on managerzy" i wolą doprecyzowywać niż oddawać kontrolę [1](https://arena.ai/blog/agent-mode). Dokładnie tej warstwy brakuje.

---

## 3. Katalog funkcji (rozszerzony o „wiele więcej takich przydatnych funkcji")

Legenda: **F1** = pierwszy działający APK · **F2** = po pierwszym feedbacku · **F3** = później.

### A. Powiadomienia i czat — serce produktu

| # | Funkcja | Opis | Faza |
| --- | --- | --- | --- |
| A1 | **Trwałe powiadomienie „Live Agent Status"** | Grupa powiadomień: podsumowanie + jedno na aktywną sesję. Stan, krok planu `4/7`, czas, szacunkowy koszt, „ostatnia aktywność 8 s temu", pasek postępu. Aktualizacja w miejscu, bez spamu | F1 |
| A2 | **Kanały i priorytety** | Osobne kanały: `Aktywne` (cichy), `Wymaga uwagi` (heads-up), `Błędy i limity`, `Podsumowania`. Ciche godziny, drgania, dźwięk per kanał | F1 |
| A3 | **Odpowiedź z powiadomienia** | `RemoteInput` — piszesz lub dyktujesz odpowiedź bez otwierania aplikacji; trafia do kolejki i jest wstrzykiwana do pola czatu w WebView, gdy jest aktywny | F1 |
| A4 | **Powiadomienie konwersacyjne** | `MessagingStyle` + `Person`: kroki agenta wyglądają jak wątek rozmowy w cieniu powiadomień; na Androidzie 11+ możliwe bubble/chat head | F1 → F2 (bubble) |
| A5 | **Akcje szybkie** | `Otwórz sesję`, `Wycisz na 30 min`, `Oznacz do przejrzenia`, `Kopiuj ostatni prompt` — bezpośrednio z powiadomienia | F1 |
| A6 | **Alerty „agent potrzebuje Cię"** | Wykrycie pytania doprecyzowującego, błędu, braku aktywności przez N min, końca salda, gotowego artefaktu/PR-a; z drzemką i eskalacją | F1 |
| A7 | **„Co się stało, gdy mnie nie było"** | Jedno podsumowanie po powrocie: ukończone sesje, błędy, pliki, czas, koszt — zamiast 30 wycisznotyfikacji | F2 |
| A8 | **Czat z agentem** | Timeline jako konwersacja: dymki per typ zdarzenia (🔍 search, 🐚 bash, 📝 plik, 🖼 obraz, ❓ pytanie, ✅ wynik, ⚠️ błąd), załączniki, „agent pisze…", znaczniki czasu | F1 |
| A9 | **Własne notatki w czacie** | Notatka, tag, przypięcie do projektu, „do przejrzenia" — lokalnie, bez wysyłania czegokolwiek do Areny | F1 |
| A10 | **Szybkie szablony odpowiedzi** | „Doprecyzuj", „Pomiń ten krok", „Wyjaśnij diff", „Uruchom testy jeszcze raz" — gotowe frazy jednym dotknięciem | F2 |
| A11 | **Głosowe podsumowanie** | `TextToSpeech`: „Agent zakończył: trzy pliki, cztery minuty, zero błędów" — w samochodzie / na słuchawkach | F3 |

### B. Obserwacja i dane

| # | Funkcja | Opis | Faza |
| --- | --- | --- | --- |
| B1 | **Monitor w WebView** | Aplikacja otwiera `arena.ai/agent` i wstrzykuje `arena_observer.js`: `MutationObserver` + analiza tekstu + heartbeat + deduplikacja; zdarzenia lecą przez `JavascriptInterface` | F1 |
| B2 | **Wielopoziomowy parser** | Najpierw selektory, potem rozpoznanie fraz statusów (*running bash / searching the web / reading a web page / session complete*), na końcu surowy tekst do parsera w Kotlin. Zmiana UI Areny degraduje jakość, ale nie wywala aplikacji | F1 |
| B3 | **Tryb demo od pierwszego uruchomienia** | Realistyczny generator sesji sprawia, że cały interfejs i powiadomienia działają natychmiast — nawet bez logowania do Areny | F1 |
| B4 | **Import przez Sharesheet** | Udostępnij transkrypt / `workspace.zip` / JSON z przeglądarki → aplikacja buduje timeline offline | F1 |
| B5 | **Lokalne archiwum + pełnotekstowe wyszukiwanie** | Historia sesji i zdarzeń na urządzeniu, wyszukiwanie po promptach, błędach i nazwach plików | F1 (proste) → F2 (SQLite FTS) |
| B6 | **Ekran diagnostyczny** | Wersja obserwatora, ostatnie zdarzenie, opóźnienie, stan WebView, liczba odrzuconych duplikatów, „skopiuj log" | F1 |
| B7 | **Wznawianie po restarcie / ubiciu procesu** | `START_STICKY`, `RECEIVE_BOOT_COMPLETED`, WorkManager co 15 min, powiadomienie „Wznów monitorowanie" zamiast cichej śmierci | F1 |
| B8 | **Automatyczny zrzut ekranu na koniec sesji** | Miniaturka „co widział agent" w archiwum, przydatna przy zgłaszaniu błędów | F2 |
| B9 | **Import z GitHub jako kanał zapasowy** | Jeśli zadanie kodowe: odczyt commitów/PR z konektora GitHub [3](https://arena.ai/blog/coding-in-agent-mode) jako potwierdzenie efektów | F3 |

### C. Praca z wynikami agenta

| # | Funkcja | Opis | Faza |
| --- | --- | --- | --- |
| C1 | **Mission Control** | Karty wszystkich sesji, 4 KPI (aktywne / dziś ukończone / średni czas / szacowany koszt), filtry po statusie i projekcie | F1 |
| C2 | **Przeglądarka w aplikacji** | Zakładka z WebView, pasek adresu, „Wstrzyknij obserwator ponownie", informacja o nieoficjalnym charakterze integracji | F1 |
| C3 | **Biblioteka artefaktów** | Pliki, obrazy, raporty, diffy z workspace; podgląd, wersje, hash, tagi, udostępnianie | F2 |
| C4 | **Podgląd diffu** | Kolorowanie składni, przełączanie „ostatnia tura / cały branch", kopiowanie patcha, link do PR-a | F2 |
| C5 | **Kolejka „do przejrzenia"** | Checklista przed merge'em: czy są logi testów, czy diff nie usuwa plików, czy koszt mieści się w budżecie. Arena sama przyznaje, że modele potrafią deklarować niewykonane testy [3](https://arena.ai/blog/coding-in-agent-mode) | F2 |
| C6 | **Eksport sesji** | Markdown / JSON / ZIP do udostępnienia, plus zestawienie CSV do rozliczeń | F2 |
| C7 | **Skróty aplikacji i udostępnianie** | App Shortcuts („Nowa sesja", „Wycisz 30 min"), deep link z powiadomienia prosto do konkretnej sesji | F1 / F2 |
| C8 | **Widget + kafelek Quick Settings** | Liczba aktywnych agentów i ostatni status na ekranie głównym; szybkie wyciszenie w panelu sterowania | F2 |

### D. Koszty, jakość i nawyki

| # | Funkcja | Opis | Faza |
| --- | --- | --- | --- |
| D1 | **Szacunek kredytów i budżet** | Ręczne wpisanie salda + estymacja kosztu zadania + próg 80/100% + licznik do resetu (24 h po pierwszym prompcie [2](https://www.stork.ai/en/arena-ai-agent)). Wszystkie kwoty wyraźnie oznaczone jako szacunki | F2 |
| D2 | **Prywatny ranking modeli** | Skoro model jest nieujawniany [2](https://www.stork.ai/en/arena-ai-agent), aplikacja zbiera Twoje oceny: sukces, czas, liczba doprecyzowań, typ zadania — „w researchu wolę X, w kodzie Y" | F2 |
| D3 | **Wykrywanie wzorców porażek** | „W projekcie Z agent zawsze utyka na `npm build`" — z archiwum zdarzeń | F3 |
| D4 | **Tygodniowy raport** | Heatmapa aktywności, success rate, rozkład zadań (kod / research / planowanie / automatyzacja zgodnie z kategoriami Areny [1](https://arena.ai/blog/agent-mode)) | F3 |

### E. Prywatność, bezpieczeństwo, niezawodność

| # | Funkcja | Opis | Faza |
| --- | --- | --- | --- |
| E1 | **Tylko na urządzeniu** | Brak konta, brak telemetrii, brak wysyłania promptów na własny serwer, `allowBackup=false` | F1 |
| E2 | **Redakcja przed zapisem** | Klucze API, tokeny, maile, numery kart zamieniane na `[REDACTED]` zanim zdarzenie trafi do archiwum | F1 |
| E3 | **Eksport / usuń wszystko** | Jednym kliknięciem: pełna kopia danych albo twarde czyszczenie historii | F1 |
| E4 | **Blokada biometryczna** | Opcjonalne PIN/odcisk dla archiwum sesji | F3 |
| E5 | **Tryb oszczędzania baterii** | Przełączenie live → polling co 15 min, WiFi-only, ciche godziny | F1 |
| E6 | **Informacja o ryzykach Areny** | Arena ostrzega, że konwersacje mogą być udostępniane dostawcom modeli i publicznie [2](https://www.stork.ai/en/arena-ai-agent) — aplikacja przypomina o tym w onboardingu, zamiast udawać pełną prywatność | F1 |
| E7 | **Zgodność z regulaminem** | Integracja jest nieoficjalna; obserwator działa wyłącznie na własnej sesji użytkownika i tylko po jego świadomym włączeniu. Do sprawdzenia: [Terms of Use](https://arena.ai/terms-of-use), [Privacy Policy](https://arena.ai/privacy-policy) | F1 |

### F. Fundament UX

Material 3 + dynamic color (Material You) · tryb ciemny · PL/EN z przełącznikiem na żywo · stany puste/ładowania/błędu · dostępność (TalkBack, kontrast, rozmiar czcionki) · `Cmd` niepotrzebne, za to gesty: przesuń aby wyciszyć, przytrzymaj aby przypiąć · onboarding z wyjaśnieniem ograniczeń · animacje stanów · responsywny układ na tablet. **F1** w podstawowym zakresie, dopracowanie w **F2**.

---

## 4. „Żeby zawsze dobrze działało" — moje decyzje inżynierskie

To jedyne miejsce, w którym poprosiłeś o pełną delegację. Wybieram niezawodność nad „magiczne" rozwiązania:

1. **Tryb demo jest zawsze dostępny.** Aplikacja nigdy nie pokazuje pustego ekranu: bez logowania, bez sieci i bez zgód działa pełny interfejs z realistycznym strumieniem zdarzeń. To jedyny sposób, żeby produkt był weryfikowalny od pierwszej sekundy.
2. **Żadna zewnętrzna usługa nie jest punktem awarii.** Brak FCM, brak Supabase, brak konta. Nie ma czegoś, co mogłoby przestać działać po stronie serwera.
3. **Foreground service z trwałym powiadomieniem** utrzymuje proces i monitor, dopóki użytkownik sam nie zatrzyma aplikacji. Powiadomienie zawsze pokazuje znacznik czasu ostatniego zdarzenia — nigdy nie udaje „live", gdy dane są stare.
4. **WorkManager (co 15 min) + `BOOT_COMPLETED` + `START_STICKY`** wykrywają zastój i przypominają o wznowieniu monitorowania po restarcie lub ubiciu procesu.
5. **Degradacja zamiast awarii:** obserwator JS ma 3 poziomy rozpoznawania, heartbeat, deduplikację i `try/catch` na każdym wywołaniu mostu. Zmiana UI Areny obniża szczegółowość, ale nie wywala aplikacji — zawsze zostaje import ręczny i demo.
6. **Przejrzystość ograniczeń:** bez działającego procesu aplikacji nie ma skąd brać zdarzeń na żywo (to fizyczna konsekwencja wariantu „zero backendu"). Aplikacja mówi o tym wprost w onboardingu i w diagnostyce. Jeśli kiedyś zechcesz push przy całkiem zamkniętej apce — dodamy FCM albo przekaźnik; wtedy będzie to świadoma decyzja, nie ukryty warunek.
7. **Oszczędzanie baterii jako funkcja pierwszej klasy:** tryb ekonomiczny, ciche godziny, próba wyłączenia optymalizacji baterii z wyjaśnieniem dlaczego, brak niepotrzebnych wake-locków.

---

## 5. Architektura techniczna

```
┌─────────────────────────── APK (pl.arenapilot.app) ───────────────────────────┐
│                                                                                │
│  WebView(arena.ai/agent) ── arena_observer.js ──> @JavascriptInterface         │
│        ▲                                              │                        │
│        │ injectReply()                                ▼                        │
│  ReplyController  <── RemoteInput (powiadomienie)   AppRepository              │
│                                                       │ StateFlow              │
│                                          ┌────────────┼────────────┐         │
│                                          ▼            ▼            ▼         │
│                                    MonitorService  Compose UI  EventStore     │
│                                    (foreground,   (Mission    (JSON/file,    │
│                                     notyfikacje)   Control,    redakcja)     │
│                                                    Czat,                      │
│                                                    Ustawienia)                │
│                                          ▲                                   │
│                             WorkManager (stale-check, 15 min)                 │
│                             BootReceiver (wznowienie)                         │
└────────────────────────────────────────────────────────────────────────────────┘
                    Żadne dane nie opuszczają urządzenia.
```

**Stack:** Kotlin 2.0 · Jetpack Compose + Material 3 · `StateFlow` + korutyny · `NotificationCompat` (`MessagingStyle`, `RemoteInput`, grupy, kanały) · `WebView` + `JavascriptInterface` · `WorkManager` · lokalny `EventStore` (JSON w `filesDir`, FTS w F2) · `SharedPreferences` na ustawienia · brak DI/Room/Hilt w F1 (mniej zależności = mniej punktów awarii).

**Wygenerowanie APK:** w sandboxie nie ma JDK/Android SDK/Gradle, a `dl.google.com` i `services.gradle.org` są zablokowane. Dlatego `.github/workflows/build-apk.yml` (Temurin 17 + Android SDK + `./gradlew assembleDebug`) buduje podpisany `app-debug.apk` i wrzuca go jako artifact zakładki **Actions** (a przy tagu `v*` — do **Releases**). Lokalnie ten sam projekt buduje się w Android Studio jednym kliknięciem.

---

## 6. Znane ograniczenia (komunikowane użytkownikowi w aplikacji)

- Logowanie do Areny w osadzonym WebView może zostać zablokowane przez OAuth/cookies/bot-detection. Mitigacja: pełnowartościowy tryb demo + import + diagnostyka, a w razie potrzeby przejście na wariant z rozszerzeniem desktopowym.
- Obserwacja DOM to integracja **nieoficjalna** i wrażliwa na zmiany UI; wymaga sprawdzenia zgodności z regulaminem Areny.
- Odpowiedź z powiadomienia to wstrzyknięcie tekstu do pola czatu (best-effort) — może wymagać ponownego wstrzyknięcia skryptu po zmianie interfejsu.
- Wszystkie kwoty to **szacunki**: Arena nie publikuje salda kredytów ani kosztu zadania [2](https://www.stork.ai/en/arena-ai-agent). Model w Agent Mode pozostaje nieujawniany.
- Live działa dopóki działa proces aplikacji. Bez FCM/przekaźnika nie da się dostarczyć zdarzeń przy całkowicie zamkniętej aplikacji — to cena za „zero chmury".

---

## 7. Roadmapa

| Faza | Rezultat | Status |
| --- | --- | --- |
| **0. Discovery** | Propozycje, 2 rundy pytań, niniejsza specyfikacja | ✅ zakończona |
| **1. Pierwszy działający APK** | Projekt Kotlin/Compose, CI budujący APK, Mission Control, Czat/Timeline, WebView + obserwator, silnik powiadomień z `RemoteInput`, tryb demo, import, ustawienia, diagnostyka, PL/EN | ▶️ w toku |
| **2. Dopieszczanie** | Widget + Quick Settings, SQLite FTS, artefakty i diff, koszty/budżet, szablony odpowiedzi, prywatny ranking modeli, buble, testy UI | ⏳ |
| **3. Rozszerzenia** | Raporty, wykrywanie wzorców, TTS, blokada biometryczna, opcjonalny FCM / przekaźnik desktopowy | ⏳ |

**Nie ma już pytań blokujących.** Założenia przyjęte i opisane powyżej; jeśli któreś okaże się niezgodne z oczekiwaniami, wystarczy jedno zdanie w kolejnej wiadomości — zmienię kierunek bez przerywania prac.

---

## 7b. Rozszerzenia dodane po zamknięciu discovery (v0.2.0)

| Obszar | Co dodano | Uzasadnienie |
| --- | --- | --- |
| **Samoupdate (U1–U6)** | Sprawdzanie GitHub Releases przy starcie i co 12 h, pobieranie w tle (Wi-Fi domyślnie), weryfikacja czy plik jest poprawnym APK (`ZipFile`: `AndroidManifest.xml` + `classes.dex`), powiadomienie z akcją `Zainstaluj`, `FileProvider` + `REQUEST_INSTALL_PACKAGES`, ekran aktualizacji i baner na Start, przełączniki auto-check / auto-download / Wi-Fi | „Żebym po jednym zainstalowaniu nie musiał pobierać od nowa" |
| **Stały klucz podpisu** | `app/signing/arena-pilot-update.p12` (PKCS#12, algorytmy zgodne z Javą) używany przez `debug` i `release`; wersjonowany APK w Releasie | Bez identycznego certyfikatu Android odrzuca aktualizację komunikatem „App not installed" |
| **Tożsamość wizualna (V1–V5)** | Motyw Paper / Leather z palety rebrandingu Areny 2026, akademicki serif na nagłówkach, mono na danych, cienkie linie pomiaru, 5 kolorów marki jako statusy, oryginalna ikona „Pillar", przełącznik motywu | Dopasowanie do stylu arena.ai bez kopiowania logo |
| **Diagnostyka (D1–D5)** | Lokalny bufor 500 zredagowanych wpisów, eksport/udostępnianie/czyszczenie, **opt-in** wysyłka do Supabase (insert-only RLS), gotowa migracja SQL, jawny słownik danych w UI | Umożliwia mi znajdowanie błędów i ulepszanie kodu bez dostępu do telefonu |
| **Czego celowo NIE ma** | Żadnego zdalnego sterowania, usługi dostępności, kanału poleceń ani wykonywania kodu z zewnątrz; telemetria domyślnie wyłączona | Bezpieczeństwo urządzenia i prywatność promptów |

Szczegóły diagnostyki: [`DIAGNOSTYKA.md`](./DIAGNOSTYKA.md).

**Ograniczenie platformy:** Android zawsze wymaga jednego potwierdzenia w systemowym
instalatorze dla aplikacji z nieznanego źródła. W pełni cicha instalacja wymagałaby
uprawnień device-owner/root i nie jest implementowana.

**Infrastruktura (2026-12-09):** limit 2 darmowych projektów Supabase był zajęty,
więcej użytkownik wybrał istniejący projekt `rejson-widgets`. Zastosowano migrację
`arena_pilot_diagnostics` + `arena_pilot_diagnostics_harden_anon`: tabela z RLS
(`anon` = tylko INSERT, odczyt dla właściciela), z dodatkowo cofniętymi grantami.
Endpoint i klucz publishable wbudowane w APK jako domyślne; raporty nadal domyślnie
wyłączone. Szczegóły w [`DIAGNOSTYKA.md`](./DIAGNOSTYKA.md).

---

## 8. Źródła

- [1] Arena Team, *Empowering Users to Get More Done With Agent Mode* — https://arena.ai/blog/agent-mode
- [2] Stork.AI, *Arena AI Agent Review (2026)* — https://www.stork.ai/en/arena-ai-agent
- [3] Arena Team, *Coding in Agent Mode: From Idea to Shipping with GitHub* — https://arena.ai/blog/coding-in-agent-mode
- [4] Arena, *Leaderboard / Live Agent Sessions* — https://arena.ai/leaderboard
- https://arena.ai/ · https://arena.ai/terms-of-use · https://arena.ai/privacy-policy
