# Arena Pilot — propozycja v2: natywna aplikacja Android (`.apk`) — ARCHIWUM

> ⚠️ **Zastąpiony przez [`SPECYFIKACJA.md`](./SPECYFIKACJA.md) (v3)** — po kolejnej rundzie odpowiedzi wybrano: WebView w APK, Kotlin + Compose, zero chmury, powiadomienia bez Firebase, odpowiedź z powiadomienia. Poniższy dokument zostaje jako analiza wariantów.
>
> **Ten dokument zastąpił** [`PROPOZYCJA_PRODUKTU.md`](./PROPOZYCJA_PRODUKTU.md) (v1, koncepcja web dashboardu).
> Data: 2026-12-09 · Status: discovery, przed implementacją · Język dokumentu: PL

---

## 0. Co się zmieniło po Twoich odpowiedziach

| Decyzja z v1 | Twoja odpowiedź | Konsekwencja |
| --- | --- | --- |
| Forma produktu: web dashboard | **„Robimy działający plik `.apk` ... głównie to ma być aplikacja”** | Cel = natywna aplikacja Android do instalacji (sideload), nie strona WWW |
| Backend: Supabase + Vercel | **„wątpię, że cokolwiek będzie potrzebne, chyba że coś potrzebujesz to korzystaj”** | Domyślnie **zero zależności od chmury**; backend tylko tam, gdzie jest fizycznie niezbędny — i z uzasadnieniem |
| Odbiorca / poziom | **„profesjonalna aplikacja, wiesz z powiadomieniami itp.”** | Material 3, tryb ciemny, powiadomienia jako pierwszorzędny interfejs, nie dodatek |
| „Kontrola nad agentem” | **„chodziło mi o to, że mogę patrzyć na status agenta w powiadomieniu lub na czat itp.”** | Kontrola = **widoczność**, nie zabijanie procesów. Kill switch i Approval Desk schodzą do P2 |
| Priorytet MVP | **Podgląd na żywo + timeline** | Serce produktu: status agenta + strumień zdarzeń w formie czatu |
| Źródło danych | **Rozszerzenie przeglądarki (MV3)** | ⚠️ Konflikt z `.apk` — do rozwiązania w §2 |

**Nowy one-liner:**
> „Arena Pilot — profesjonalna aplikacja Android, która trzyma status Twoich agentów z arena.ai w stałym powiadomieniu, a ich pracę pokazuje jako czat, do którego możesz zajrzeć w każdej chwili.”

---

## 1. Koncepcja: *notification-first*

Większość aplikacji „AI dashboard” zaczyna od ekranu głównego. My zaczynamy od **paska powiadomień**, bo dokładnie o to poprosiłeś: chcesz patrzeć na status agenta bez wchodzenia w przeglądarkę i bez odpalania aplikacji.

### 1.1 Stałe powiadomienie „Live Agent Status” (funkcja-sztandar)

```
┌──────────────────────────────────────────────────────────┐
│ ⬤ Arena Pilot                              3 aktywne    │  ← podsumowanie grupy
│   Agent: „Landing dla kawiarni”          04:12          │
├──────────────────────────────────────────────────────────┤
│ 🔵 Running bash · krok 4/7 · ~$0,38                      │
│    npm run build  ·  ostatnia aktywność 8 s temu          │
│    [ Otwórz ]  [ Oznacz: wymaga uwagi ]  [ Wycisz ]       │
├──────────────────────────────────────────────────────────┤
│ 🟡 Czeka na Twoją odpowiedź · „Deep research: rynek PL”   │
│    [ Odpowiedz ]  [ Otwórz czat ]                         │
└──────────────────────────────────────────────────────────┘
```

- **Stany** wzorowane na tym, co Arena sama pokazuje w publicznym „Live Agent Sessions”: *planning / searching the web / reading a web page / running bash / writing file / waiting for you / session complete / failed* ([leaderboard](https://arena.ai/leaderboard)).
- **Kanały powiadomień** (Android Notification Channels): `Aktywne sesje` (cichy, trwający), `Wymaga uwagi` (heads-up), `Błędy i limity` (heads-up + dźwięk), `Podsumowania` (cichy).
- **Powiadomienie trwające (ongoing)** z aktualizacją w miejscu — bez spamu, bez setek osobnych notyfikacji; grupowanie po sesjach; widoczne na ekranie blokady; postęp planu jako pasek.
- **Akcje:** `Otwórz sesję`, `Wycisz na 30 min`, `Oznacz do przejrzenia`, opcjonalnie `Odpowiedz` (`RemoteInput` — patrz §5, wymaga rozszerzenia).
- **Wyzwalacze alertów:** agent utknął (brak zdarzeń N min), agent prosi o doprecyzowanie, błąd, sesja zakończona, gotowy artefakt/PR, przekroczony budżet, koniec dziennego salda kredytów (Arena nie publikuje jego wysokości [2](https://www.stork.ai/en/arena-ai-agent)).

### 1.2 Widok „Czat” = timeline sesji

Zamiast suchego logu — konwersacyjny strumień w stylu komunikatora:

- kolejne kroki agenta jako „wiadomości” z ikoną narzędzia (🔍 search, 🐚 bash, 📝 plik, 🖼 obraz, ❓ pytanie do Ciebie, ✅ wynik, ⚠️ błąd),
- załączniki: diff z kolorowaniem składni, miniaturka wygenerowanego obrazu, lista plików z workspace, link do PR-a,
- znaczniki czasu i czasy trwania, „agent pisze…” gdy trwa krok,
- Twoje notatki i oznaczenia jako własne wiadomości (lokalne, bez wysyłania do Areny),
- wyszukiwanie w całej historii, filtr po typie zdarzenia, przewijanie do „wymaga uwagi”.

Uzasadnienie produktowe: badania Areny pokazują, że użytkownicy zachowują się jak „hands-on manager” i dwukrotnie częściej doprecyzowują niż luzują kontrolę [1](https://arena.ai/blog/agent-mode) — czat to naturalny interfejs do tego stylu pracy.

### 1.3 Ekran główny „Mission Control”

Karty wszystkich sesji (aktywne na górze), 4 KPI (aktywne / dziś ukończone / średni czas / szacowany koszt), filtry po statusie i projekcie, puste stany z realistycznymi danymi demo. Szybkie akcje: sparuj źródło danych, importuj transkrypt, ustaw reguły alertów.

### 1.4 Detale „profesjonalnej aplikacji”

Widget na ekranie głównym (Glance) z liczbą aktywnych agentów i ostatnim statusem · kafelek Quick Settings „Wycisz alerty” · deep linki z powiadomienia do konkretnej sesji · tryb ciemny + dynamic color (Material You) · PL/EN · ciche godziny · tryb oszczędzania baterii · offline cache w Room · eksport/import danych · „Usuń wszystkie dane” jednym kliknięciem · dostępność (TalkBack, kontrast) · ekran diagnostyczny źródła danych (ostatni event, opóźnienie, stan połączenia).

---

## 2. ⚠️ Jedna rzecz do rozstrzygnięcia: rozszerzenie vs. APK

Wybrałeś **rozszerzenie MV3** jako źródło danych, a jednocześnie chcesz **działający `.apk`**. Rozszerzenie Chrome działa w przeglądarce na komputerze — nie da się go spakować do aplikacji Android, a standardowy Chrome na Androidzie rozszerzeń nie instaluje. Trzeba wybrać, skąd **telefon** ma znać status agenta.

| Wariant | Jak działa | Plusy | Minusy |
| --- | --- | --- | --- |
| **A. Companion + przekaźnik** ⭐ | Rozszerzenie na PC obserwuje `arena.ai/agent` → wysyła zdarzenia do lekkiego przekaźnika (Supabase Realtime/Edge Function) → APK odbiera i pokazuje powiadomienia. Parowanie kodem/QR. | Prawdziwy live status na telefonie nawet przy zgaszonym ekranie; realizuje Twój wybór rozszerzenia; czysty kontrakt zdarzeń | Wymaga komputera z włączonym rozszerzeniem i małego backendu (druga codebase: extension) |
| **B. All-in-APK (WebView)** | Aplikacja sama otwiera `arena.ai/agent` w osadzonym WebView z wstrzykniętym obserwatorem JS. Wszystko na urządzeniu. | Zero backendu, zero kont, zero PC — dokładnie to, o co prosiłeś | Logowanie do Areny w WebView może być zablokowane (OAuth/cookies/bot-detection); monitoring w tle ograniczony; wrażliwe na zmiany UI; pytanie o zgodność z ToS |
| **C. Kanał boczny GitHub + dane publiczne** | APK odpytuje GitHub API o commity/PR z konektora GitHub [3](https://arena.ai/blog/coding-in-agent-mode) oraz publiczny feed sesji [leaderboard](https://arena.ai/leaderboard) | Stabilne, oficjalne API, zero ingerencji w stronę | Tylko zadania kodowe; brak prywatnych kroków „running bash / czeka na odpowiedź” |
| **D. Import + demo** | Udostępnienie transkryptu / `workspace.zip` z przeglądarki do APK przez Android Sharesheet; parser buduje timeline | Działa od dziś, 100% offline, pełna prywatność | Brak „na żywo” — nie spełnia głównego założenia |

**Moja rekomendacja: A + B jako tryb awaryjny (hybryda).**
Aplikacja od pierwszego uruchomienia jest w pełni użyteczna samodzielnie (dane demo, import, czat, powiadomienia lokalne, widget). Gdy sparujesz ją z rozszerzeniem na komputerze — dostaje strumień na żywo. Dzięki temu nie uzależniamy całego produktu od jednej, ryzykownej integracji, a jednocześnie dowozimy to, o co Ci chodzi. Jeśli jednak chcesz **zero chmury i zero PC**, biorę wariant B i od razu mówię, że to najbardziej kruchy punkt projektu.

**Uczciwe ograniczenie:** niezależnie od wariantu, zewnętrzna aplikacja nie zatrzyma agenta działającego w Arena bez API lub rozszerzenia z uprawnieniami do zapisu. Zgodnie z Twoją odpowiedzią traktuję „kontrolę” jako **podgląd + alerty + szybkie dotarcie do sesji**, a nie kill switch. Funkcja „odpowiedz z powiadomienia” jest możliwa tylko w wariancie A i wymaga rozszerzenia wpisującego tekst w pole czatu Areny — oznaczam ją jako eksperymentalną.

---

## 3. Jak dostarczyć działający plik `.apk`

Sprawdziłem środowisko tego sandboxa:

| Potrzebne do buildu | Status |
| --- | --- |
| JDK / Kotlin / Gradle / Android SDK / `aapt2` / `d8` / `apksigner` | ❌ niezainstalowane |
| `dl.google.com`, `services.gradle.org`, `deb.debian.org` | ❌ zablokowane (brak dostępu do SDK i dystrybucji Gradle) |
| `github.com`, `api.github.com`, `codeload.github.com`, `registry.npmjs.org`, `pypi.org` | ✅ dostępne |
| `git` + `gh` (zalogowany jako `rejson59`) | ✅ działa |

**Wniosek:** nie skompiluję APK w tym sandboxie, ale mogę dostarczyć plik APK w sposób powtarzalny i profesjonalny:

1. W repo powstaje kompletny projekt Android (źródła, zasoby, `gradlew`, konfiguracja podpisu debug).
2. Dodaję `.github/workflows/build-apk.yml`: `actions/setup-java` + `android-actions/setup-android` + `./gradlew assembleDebug` + `actions/upload-artifact` (oraz opcjonalnie Release z załączonym APK).
3. Po pushu na branch **GitHub Actions buduje prawdziwy, podpisany `app-debug.apk`**, który pobierasz jednym kliknięciem z zakładki Actions / Releases i instalujesz na telefonie.
4. Lokalnie też zadziała: otwierasz projekt w Android Studio → `Build > Build APK(s)` (albo `./gradlew assembleDebug`).

To nie jest backend dla aplikacji — to tylko maszyna budująca. Supabase/Vercel nie są potrzebne do samego wygenerowania pliku; Supabase byłby potrzebny wyłącznie w wariancie A jako przekaźnik zdarzeń (i wtedy uzasadnię każdą tabelę i każdy endpoint).

---

## 4. Proponowany stack

| Warstwa | Wybór | Dlaczego |
| --- | --- | --- |
| Język / UI | **Kotlin + Jetpack Compose + Material 3** | Najlepsze wsparcie dla trwających powiadomień, akcji, `RemoteInput`, foreground service, widgetów i dynamic color — czyli dokładnie tego, co jest sercem produktu |
| Lokalne dane | **Room + DataStore** | Historia sesji i zdarzeń offline, ustawienia, reguły alertów |
| Praca w tle | **Foreground Service + WorkManager** | Stałe powiadomienie na żywo + okresowe odświeżanie przy mniejszym zużyciu baterii |
| Sieć | **OkHttp/Retrofit + WebSocket (Supabase Realtime)** lub tylko lokalny parser w wariancie B/D | Jeden kontrakt `SessionEvent` niezależny od źródła danych |
| Powiadomienia | Notification Channels + grupy + `RemoteInput` + opcjonalnie FCM | Bez FCM działa w ramach uruchomionej aplikacji; FCM daje push przy zamkniętej apce, ale wymaga projektu Firebase i pliku `google-services.json` od Ciebie |
| DI / architektura | Hilt lub Koin, MVVM + `StateFlow`, moduły `core / data / features` | Łatwa podmiana źródła danych (demo → import → extension → API) |
| Testy | JUnit + Compose UI tests + fixture'y prawdziwych logów sesji | Chronią przed zmianami UI Areny |

Alternatywy do wyboru: **Flutter** (szybsze UI, powiadomienia przez pluginy), **React Native / Expo**, **Capacitor** (aplikacja webowa w WebView — najszybsza, ale najsłabsza w powiadomieniach w tle). Przy wymaganiu „profesjonalna aplikacja z powiadomieniami” rekomenduję natywny Kotlin.

---

## 5. Zakres MVP (v2)

**P0 — pierwszy działający APK do instalacji:**
1. Onboarding: wybór języka, zgoda na powiadomienia, tryb demo od razu gotowy do klikania.
2. **Mission Control** — lista sesji z żywymi statusami i KPI.
3. **Czat / Timeline** — strumień zdarzeń z załącznikami, notatkami i wyszukiwaniem.
4. **Silnik powiadomień** — kanały, grupowanie, trwające powiadomienie z akcjami, alerty „wymaga uwagi / błąd / utknął”, ciche godziny.
5. **Widget + Quick Settings tile + deep linki**.
6. **Źródła danych** — import przez Sharesheet (JSON/ZIP/MD), ekran diagnostyczny, parowanie (tylko wariant A).
7. Ustawienia prywatności: redakcja sekretów przed zapisem, tryb „tylko lokalnie”, eksport i usunięcie danych.
8. Wygląd: Material 3, dark mode, PL/EN, stany puste/ładowania/błędu, dostępność.

**P1:** pełny live z rozszerzenia, budżet i szacunek kredytów, historia i analityka (success rate, heatmapa), tygodniowe podsumowanie, szablony alertów, prywatny ranking modeli.
**P2 (odsunięte zgodnie z Twoją odpowiedzią):** kill switch, Approval Desk, zespoły, odpowiedź z powiadomienia do czatu Areny, weryfikacja deklaracji agenta („uruchomiłem testy” → sprawdzenie logów; Arena sama wskazuje takie przypadki [3](https://arena.ai/blog/coding-in-agent-mode)).

---

## 6. Prywatność, ToS, ryzyka

- Arena jawnie ostrzega, że konwersacje mogą być udostępniane dostawcom modeli i publicznie w celach badawczych [2](https://www.stork.ai/en/arena-ai-agent), a treść promptów nie powinna zawierać danych wrażliwych ([strona główna](https://arena.ai/)). Nasza aplikacja nie powinna tego ryzyka powielać: domyślnie lokalnie, redakcja tokenów/kluczy/maili przed zapisem, brak telemetrii, jawny eksport i usuwanie danych.
- Przed wariantem A/B warto przeczytać [Terms of Use](https://arena.ai/terms-of-use) i [Privacy Policy](https://arena.ai/privacy-policy): obserwacja DOM i wstrzykiwanie JS na cudzej stronie to integracja nieoficjalna; rozszerzenie powinno działać wyłącznie na własnej sesji użytkownika i za jego wyraźną zgodą.
- **Kruchość:** zmiana UI Areny psuje obserwatora → wspólny kontrakt zdarzeń, fixture'y, graceful degradation do trybu demo/import.
- **Szacunki kosztów:** Arena nie publikuje salda kredytów ani kosztu zadania [2](https://www.stork.ai/en/arena-ai-agent) — każda kwota w aplikacji musi być oznaczona jako estymacja.
- **Bateria:** trwałe powiadomienie + WebSocket = foreground service; przewiduję tryb ekonomiczny (WorkManager, odświeżanie co ~15 min) i ciche godziny.
- **Model nieujawniany:** w Agent Mode model jest losowany i niepokazywany [2](https://www.stork.ai/en/arena-ai-agent) — aplikacja nie będzie zgadywać, pokaże „model nieznany”, chyba że źródło danych go ujawni.

---

## 7. Roadmapa

| Faza | Rezultat |
| --- | --- |
| **0. Decyzje** ← *jesteśmy tu* | Wybór wariantu z §2, stacku, sposobu powiadomień; akceptacja zakresu MVP |
| **1. Szkielet + build APK** | Projekt Android, workflow GitHub Actions, pierwszy pobieralny `app-debug.apk` z ekranem głównym i danymi demo |
| **2. Serce produktu** | Czat/Timeline + silnik powiadomień + widget + ustawienia prywatności |
| **3. Live** | Wybrane źródło danych (rozszerzenie + przekaźnik / WebView / import), parowanie, alerty w czasie rzeczywistym |
| **4. Profesjonalizacja** | Koszty, analityka, testy, PL/EN, optymalizacja baterii, Release z podpisanym APK |

---

## 8. Pozostałe pytania (odpowiedzi blokują start implementacji)

1. **Skąd telefon ma brać dane na żywo?** Wariant A (rozszerzenie na PC + przekaźnik) / B (WebView w aplikacji, zero backendu) / hybryda A+B / tylko GitHub + dane publiczne / tylko import + demo?
2. **Powiadomienia przy zgaszonym ekranie i zamkniętej aplikacji:** foreground service + WebSocket (bez Firebase) / FCM (wymaga ode mnie projektu Firebase i `google-services.json` od Ciebie) / WorkManager co ~15 min / zaproponuj kombinację?
3. **Czy mogę użyć Supabase jako przekaźnika i GitHub Actions do zbudowania APK?** (To jedyne dwa „zewnętrzne" elementy, których realnie potrzebuję — Vercel nie jest w ogóle potrzebny.)
4. **Stack:** Kotlin + Compose / Flutter / React Native / Capacitor?
5. **Czy aplikacja ma tylko pokazywać status, czy też pozwolić odpowiedzieć agentowi z powiadomienia?** (Drugie wymaga rozszerzenia z uprawnieniem do wpisywania w pole czatu Areny — eksperymentalne.)
6. Drobne: nazwa (Arena Pilot / Arena Control Tower / własna), język (PL / PL+EN), minimalna wersja Androida (proponuję 8.0 / API 26), czy od razu chcesz Release z podpisanym APK, czy wystarczy artifact z Actions?

**Jeśli nie odpowiesz, przyjmę:** hybryda A+B z trybem demo/import działającym od razu · Kotlin + Jetpack Compose · foreground service + WorkManager bez Firebase na start · Supabase jako przekaźnik + GitHub Actions budujący APK · tylko odczyt statusu (bez odpowiedzi do Areny) · PL+EN · minSdk 26 · artifact `app-debug.apk` z Actions.

---

## 9. Źródła

- [1] Arena Team, *Empowering Users to Get More Done With Agent Mode* — https://arena.ai/blog/agent-mode
- [2] Stork.AI, *Arena AI Agent Review (2026)* — https://www.stork.ai/en/arena-ai-agent
- [3] Arena Team, *Coding in Agent Mode: From Idea to Shipping with GitHub* — https://arena.ai/blog/coding-in-agent-mode
- [4] Arena, *Leaderboard / Live Agent Sessions* — https://arena.ai/leaderboard
- Strona główna, Terms, Privacy — https://arena.ai/ · https://arena.ai/terms-of-use · https://arena.ai/privacy-policy
