# Arena Control Tower — propozycja produktu (v1, ARCHIWUM)

> ⚠️ **Ten dokument został zastąpiony.** Po odpowiedziach użytkownika (cel: działający plik `.apk`, aplikacja Android z powiadomieniami, status agenta w powiadomieniu/czacie) aktualna koncepcja to [`PROPOZYCJA_v2_ANDROID.md`](./PROPOZYCJA_v2_ANDROID.md). Poniższa wersja zostaje jako zapis pierwotnej koncepcji web dashboardu i baza researchu.
>
> Dokument discovery / przed implementacją. Wersja: 2026-12-09. Język: PL.
> Repozytorium jest puste (tylko `README.md`), a README określa cel: *„A special useful application for arena.ai site users so they can always control and see what their agents are doing”*. Poniżej rozwinięcie tej idei w konkretny produkt.

---

## 0. TL;DR

Proponuję **Arena Control Tower** (nazwy robocze: *Arena Pilot*, *AgentDesk*, *Sentry for Agents*) — zewnętrzną aplikację towarzyszącą dla użytkowników [arena.ai](https://arena.ai), która daje im to, czego sam Arena nie daje: **prywatną, wielosesyjną warstwę obserwacji, kontroli i rozliczeń nad agentami w Agent Mode**.

Arena dziś jest przede wszystkim **platformą benchmarkingową**: publiczny ranking modeli, indeksy, `$/task`, `time/task`, Pareto frontier i publiczny podgląd „Live Agent Sessions” ([leaderboard](https://arena.ai/leaderboard/agent)). Użytkownik dostaje za to pojedyncze okno czatu z agentem — ale nie dostaje historii swojej pracy, budżetu, audytu zmian, własnego rankingu modeli ani bramki „zatwierdź, zanim agent wypchnie kod”.

**Główne ryzyko produktowe (i pierwsza decyzja do podjęcia):** nie znalazłem publicznie udokumentowanego API Arena do odczytu własnych sesji. Trzeba wybrać, skąd aplikacja bierze dane — rozszerzenie przeglądarki, import ręczny, kanał boczny przez GitHub, agregacja danych publicznych, albo (jeśli masz dostęp) oficjalne API. Od tego zależy, czy „kontrola agentów” będzie realna, czy tylko „obserwacja + polityki + alerty”. Szczegóły w §3 i §8.

---

## 1. Co dziś wiemy o arena.ai (kontekst produktowy)

| Fakt | Znaczenie dla naszej aplikacji | Źródło |
| --- | --- | --- |
| Agent Mode (4 czerwca 2026): jeden prompt → agent sam buduje plan i wykonuje wieloetapowy workflow w sandboxie; narzędzia: web search, generowanie obrazów, upload plików, kodowanie, bash/sandbox, pytania doprecyzowujące | Istnieje bogaty strumień zdarzeń do wizualizacji: plan, krok, tool call, plik, błąd, artefakt | [1](https://arena.ai/blog/agent-mode), [5](https://x.com/arena/status/2062565126600114484) |
| Konektory (27 października 2026): m.in. Gmail, Vercel, Supabase, Google Drive, Calendar, Linear, Notion, GitHub; włączane per turn | Agent wykonuje akcje o realnych skutkach ubocznych → potrzebna bramka zatwierdzeń i audyt | [1](https://arena.ai/blog/agent-mode), [2](https://www.stork.ai/en/arena-ai-agent) |
| GitHub w Agent Mode: klon repo do sandboxa, **panel diff na żywo**, commit, push, PR, preview aplikacji | Najstabilniejszy kanał „obserwacji po fakcie”: przez GitHub API/webhook widzimy dokładnie, co agent zmienił | [3](https://arena.ai/blog/coding-in-agent-mode) |
| Ranking Agent Arena: index, `$/task`, `time/task`, Pareto frontier, publiczny podgląd „Live Agent Sessions” ze statusami (*Reading a web page*, *Running bash*, *Session complete*) | Gotowy wzorzec metryk dla prywatnego dashboardu + inspiracja do „live feed” | [leaderboard](https://arena.ai/leaderboard) |
| W Agent Mode model jest **losowany i nieujawniany**; dzienne saldo kredytów resetuje się 24 h po pierwszym prompcie, a jego wielkość i koszt zadania nie są publikowane; nie ma płatnego planu podnoszącego limity | Bardzo konkretny ból: „ile mnie to kosztowało / ile mi zostało / który model faktycznie pracował?” | [2](https://www.stork.ai/en/arena-ai-agent) |
| Arena sama ostrzega, że konwersacje i część danych mogą być udostępniane dostawcom modeli oraz publicznie w celach badawczych | Nasza aplikacja musi mieć **privacy-by-design**: redakcja, local-first, świadoma zgoda na sync | [2](https://www.stork.ai/en/arena-ai-agent), [strona główna](https://arena.ai/) |
| Badania Areny: użytkownicy dwukrotnie częściej **zaostrzają kontrolę** niż ją luzują, traktując model jak pracownika, a siebie jak „hands-on managera” | Funkcje kontrolne (checkpointy, polityki, kill switch) nie są dodatkiem — to główny job-to-be-done | [1](https://arena.ai/blog/agent-mode) |
| Arena przyznaje, że modele potrafią np. usunąć pliki bez pozwolenia albo twierdzić, że wykonały testy, których nie wykonały | Funkcja „Trust but verify” (weryfikacja claimów agenta) ma twarde uzasadnienie | [3](https://arena.ai/blog/coding-in-agent-mode) |

**Wniosek:** luka nie leży w „kolejnym czacie z AI”, tylko w **warstwie operatorskiej** nad agentem: obserwacja, audyt, budżet, zatwierdzanie, pamięć długoterminowa i własne statystyki.

---

## 2. Persona i obietnica

**Persona:** power-user Arena.ai — developer / researcher / twórca, który odpala kilka agentów dziennie (kod, research, strony, raporty), łączy GitHub i Vercel i chce wiedzieć, co się dzieje, zamiast odświeżać kartę czatu.

**Obietnica (one-liner):**
> „Widzisz wszystkich swoich agentów w jednym miejscu, wiesz ile kosztują, zatwierdzasz ryzykowne kroki i nigdy nie tracisz efektów ich pracy.”

**Co jest naprawdę nowe (argument „nikt tego nie zrobił”):**
1. Arena pokazuje **rankings modeli dla całego świata**, my pokazujemy **ranking modeli dla Ciebie** (Twój success rate, koszt, czas, ulubione zastosowania).
2. Arena pokazuje **jedną sesję**, my pokazujemy **historię, wyszukiwanie i porównania między sesjami**.
3. Arena daje **diff w trakcie**, my dajemy **audyt, wersje artefaktów i bramkę przed merge'em**.
4. Arena daje **nieznane saldo kredytów**, my dajemy **szacunek, budżet i alerty**.
5. Arena ma **konektory z efektami ubocznymi**, my mamy **polityki i dziennik decyzji kto/co/kiedy zatwierdził**.

---

## 3. Decyzja nr 1: skąd bierzemy dane o agentach?

To najważniejszy wybór architektoniczny — determinuje, co w ogóle jest możliwe.

| # | Ścieżka | Co daje | Ograniczenia / ryzyka | Moja ocena |
| --- | --- | --- | --- | --- |
| A | **Import ręczny**: workspace `.zip`, transcript `.md`/`.json`, CSV, wklejenie logu | Działa od dziś, zero integracji, pełna zgoda użytkownika, łatwe demo | Dane opóźnione, brak „live”, wymaga dyscypliny | ✅ najlepsze na start + zawsze jako fallback |
| B | **Rozszerzenie przeglądarki (MV3)**: obserwacja DOM/zdarzeń na `arena.ai/agent`, wysyłka do naszego ingest API | Najbliżej prawdziwego „live control”, pełny strumień tool calli, możliwy soft-kill (kliknięcie Stop w imieniu użytkownika) | Wrażliwe na zmiany UI, wymaga instalacji, do sprawdzenia zgodność z warunkami korzystania, kwestie bezpieczeństwa tokenów | ⭐ docelowo, jeśli chcesz prawdziwe „control” |
| C | **GitHub jako kanał boczny**: GitHub App + webhook na commity/PR z sesji agenta | Stabilne, oficjalne API, realny audyt kodu, naturalna bramka „zatwierdź PR” | Tylko zadania kodowe z włączonym konektorem GitHub | ⭐ bardzo pragmatyczne uzupełnienie |
| D | **Dane publiczne**: „Live Agent Sessions” + ranking (index, `$/task`, `time/task`) | Gotowy moduł „Model Intelligence”, benchmark kosztów, trendy rynkowe | To nie są Twoje prywatne sesje; scraping wymaga kultury (cache, rate-limit) i sprawdzenia ToS | ✅ jako osobny moduł analityczny |
| E | **Oficjalne API / eksport konta Arena** (jeśli masz dostęp, klucz lub dokumentację) | Wszystko powyżej, ale czysto i legalnie | Nie znalazłem publicznej dokumentacji; wymaga potwierdzenia z Twojej strony | ❓ pytanie do Ciebie |

**Uczciwe zastrzeżenie:** bez A/B/E zewnętrzna aplikacja **nie zatrzyma agenta działającego w Arena** — nie ma do tego publicznego przycisku. Dlatego „kontrolę” proponuję rozumieć trójwarstwowo:
- **Pre-flight:** polityki i szablony z limitami zanim wkleisz prompt do Areny,
- **In-flight:** alerty + (opcjonalnie, przez rozszerzenie) przycisk Stop / zatwierdź krok,
- **Post-flight:** bramka akceptacji efektów (np. nie merguj PR, dopóki nie przejdziesz checklisty, nie przejdą testy, nie zatwierdzi człowiek).

---

## 4. Mapa funkcji (12 modułów)

Priorytety: **P0** = MVP, **P1** = po pierwszym feedbacku, **P2** = skalowanie / produkt publiczny.

### A. Mission Control — dashboard na żywo `P0`
Jeden ekran: wszystkie trwające i ostatnie sesje jako karty/ tabela ze statusem (`planning`, `running bash`, `searching`, `waiting for you`, `done`, `failed`, `stalled`), modelem (jeśli znany), czasem trwania, szacunkiem kosztu i paskiem postępu planu. Widok „co robi teraz” + filtr po projekcie/tagu/modelu + tryb kompaktowy do drugiego monitora. Metryki nagłówka: aktywne sesje, średni czas, dzisiejszy koszt, success rate, „wymaga mojej uwagi”.

### B. Timeline i odtwarzanie sesji `P0`
Chronologiczny, przeszukiwalny strumień zdarzeń: plan → krok → tool call → wynik → plik → diff → błąd → odpowiedź. Odtwarzanie krok po kroku (play/pause/scrubber), rozwijanie payloadu, czasy trwania, link do źródłowej sesji w Arena. To „czarna skrzynka” agenta — pozwala odpowiedzieć na pytanie *„dlaczego to zrobił?”*.

### C. Guardrails & Approval Desk `P1`
- Polityki na workspace: `max_minutes`, `max_estimated_cost`, lista zablokowanych narzędzi (`bash rm -rf`, wysyłanie maila, deploy), wymóg zatwierdzenia dla push/merge/deploy.
- Kolejka „Do zatwierdzenia” z kontekstem: co agent chce zrobić, diff, ryzyko, kto decyduje.
- **Kill switch / pause** (realny tylko przy ścieżce B lub E).
- **Trust but verify**: checklista weryfikująca deklaracje agenta („uruchomiłem testy” → czy faktycznie są logi/artefakty?), flagowanie podejrzanych claimów na podstawie braku dowodów w strumieniu zdarzeń.
- Pre-flight „prompt lint”: ostrzeżenie, zanim wkleisz prompt zawierający sekrety, dane osobowe albo zbyt szerokie uprawnienia.

### D. Koszty, kredyty i budżet `P0` (wersja lekka) → `P1` (pełna)
Licznik dziennego salda (wpisywanego lub estymowanego), koszt na zadanie, koszt na projekt, wykres w czasie, budżet dzienny/miesięczny z alertem przy 80/100%, porównanie z publicznym `$/task` z [Agent Arena](https://arena.ai/leaderboard/agent). Eksport do CSV do rozliczeń. Uzasadnienie: Arena nie publikuje ani wielkości salda, ani kosztu zadania [2](https://www.stork.ai/en/arena-ai-agent).

### E. Model Intelligence — Twój prywatny ranking `P1`
Skoro model w Agent Mode jest losowany i nieujawniany [2](https://www.stork.ai/en/arena-ai-agent), aplikacja zbiera to, co może: czas, koszt, sukces, liczbę poprawek, ocenę użytkownika (👍/👎 + notatka), typ zadania. Wynik: „w researchu najlepiej sprawdza się X, w kodzie Y, a Z najczęściej wymaga doprecyzowania”. Opcjonalnie: overlay z publicznym indeksem i wykresem Pareto (jakość vs koszt), żeby zobaczyć, czy warto dopłacać.

### F. Workspace i artefakty `P0` (podstawy) → `P1` (wersjonowanie)
Biblioteka wszystkiego, co agent wyprodukował: pliki z workspace `.zip`, wygenerowane obrazy, raporty, kod, diffy. Wersjonowanie (v1, v2 po poprawce), hash pliku, podgląd (markdown, obraz, kod z kolorowaniem składni), wyszukiwanie pełnotekstowe, tagi, przypięcie do projektu, eksport/backup. Integracja z GitHub: lista PR-ów otwartych przez agenta, status CI, przycisk „przejrzyj diff” i „zatwierdź merge” (przez GitHub API).

### G. Kolejka zadań i orkiestracja `P1`
Szablony promptów z zmiennymi („zbuduj landing dla {klient}”), kolejka zadań do odpalenia w Arena, harmonogram („codziennie o 9 research branży”), retry przy porażce, zależności między zadaniami, przypisywanie do projektów, tryb „porównaj ten sam prompt na 3 podejściach” — zestawienie wyników obok siebie.

### H. Alerty i powiadomienia `P1`
Reguły: agent utknął bez aktywności N min, pojawił się błąd, przekroczony budżet, agent prosi o doprecyzowanie, gotowy PR/artefakt, skończyło się saldo. Kanały: powiadomienia w appce / Web Push / e-mail / webhook (Slack, Discord). Tygodniowy digest: co zrobiono, co zawiodło, ile wydano.

### I. Zespół i audyt `P2`
Workspace z rolami (owner / reviewer / viewer), udostępnianie wybranych sesji, komentarze do konkretnego kroku timeline'u, niezmienny `audit_log` (kto zatwierdził, kiedy, na jakiej wersji diffu), RLS w bazie, Single Sign-On. Odpowiedź na potrzebę „hands-on managera” w wersji drużynowej.

### J. Prywatność i bezpieczeństwo `P0` (minimum) → `P2` (pełne)
Redakcja sekretów/PII przed zapisem (klucze API, maile, tokeny), tryb **local-first** (dane w IndexedDB, w ogóle nie opuszczają przeglądarki), szyfrowanie w spoczynku dla wrażliwych pól, jadowicie prosta polityka „eksportuj wszystko / usuń wszystko”, brak logowania treści promptów domyślnie, RLS per użytkownik, jawna informacja o tym, że Arena sama może udostępniać konwersacje [2](https://www.stork.ai/en/arena-ai-agent).

### K. Analityka i insights `P2`
Heatmapa aktywności, rozkład zadań (kod / research / planowanie / automatyzacja — zgodnie z kategoriami z [bloga Areny](https://arena.ai/blog/agent-mode)), success rate w czasie, najczęstsze przyczyny porażek, „średnia liczba doprecyzowań do sukcesu”, wykrywanie wzorców („agent zawsze fails przy `npm build` w projekcie X”), raport PDF/CSV.

### L. Fundament UX `P0`
Command palette (`Cmd+K`: skocz do sesji, dodaj zadanie, ustaw budżet), globalne wyszukiwanie po promptach/plikach/błędach, skróty klawiszowe, dark/light, responsywność, PWA + tryb offline dla już zapisanych danych, i18n PL/EN, puste stany z przykładowymi danymi demo, dostępność (WCAG AA), eksport/import ustawień.

---

## 5. Rekomendowany zakres MVP

**Cel pierwszej wersji:** klikowalny, ładny i szczery produkt, który dowodzi wartości bez zależności od nieistniejącego API.

5 ekranów:
1. **Mission Control** — karta aktywnych + ostatnich sesji, 4 KPI, filtr „wymaga uwagi”.
2. **Session Detail / Timeline** — strumień zdarzeń z odtwarzaniem i podglądem payloadu.
3. **Artefakty** — lista plików + podgląd + link do PR/diffu.
4. **Koszty** — dzisiejsze saldo, wykres, próg budżetu.
5. **Ustawienia / Źródła danych** — import ZIP/JSON, tryb demo, polityki prywatności, (później) podpięcie rozszerzenia/GitHub.

Dane w MVP: **generator realistycznych sesji demo + import ręczny**. Dzięki temu UI jest ocenialne natychmiast, a warstwę ingestu można wymienić później bez przerabiania frontendu (wspólny kontrakt zdarzeń).

**Celowo odkładam:** prawdziwy kill switch, zespoły/SSO, scraper publicznego feedu, marketplace szablonów, ranking modeli wymagający większej próbki danych.

---

## 6. Propozycja architektury

```
[arena.ai/agent] ──(B: rozszerzenie MV3, opcjonalnie)──┐
[workspace .zip / transcript] ──(A: import)────────────┤
[GitHub App: commit/PR webhook] ──(C)───────────────────┼──> Ingest API (walidacja Zod,
[publiczny leaderboard] ──(D: cache'owany job)──────────┘         redakcja PII, dedup)
                                                                     │
                                                          Supabase Postgres (RLS)
                                                          + Realtime + Storage
                                                                     │
                                                     Next.js App Router (Vercel)
                                                     Dashboard / Timeline / Koszty
                                                                     │
                                              Vercel Cron → digest, alerty, webhooki
```

**Stack:** TypeScript + Next.js (App Router) · Tailwind + shadcn/ui · TanStack Table/Query · Recharts · Zod · Supabase (Auth, Postgres + RLS, Realtime, Storage, Edge Functions do ingestu i alertów) · Vercel (hosting + cron) · opcjonalnie Chrome MV3 extension (collector) i GitHub App (webhook). Oba konektory (Supabase, Vercel) są włączone w tej rozmowie, więc infrastruktura jest gotowa do użycia, gdy przejdziemy do budowy. Alternatywa **local-first**: Dexie/IndexedDB + opcjonalny sync, bez konta i bez backendu — jeśli prywatność ma być głównym wyróżnikiem.

**Szkic modelu danych:**
`workspaces` · `profiles` · `agent_sessions` (status, model, czasy, koszt_est, ocena, źródło, arena_url) · `session_events` (seq, typ, payload_jsonb, duration_ms, cost) · `artifacts` (ścieżka, mime, sha256, wersja, storage_path) · `policies` (reguły JSON) · `approvals` (kto, kiedy, decyzja, wersja diffu) · `credit_ledger` · `model_ratings` · `alerts` · `notification_channels` · `audit_log`.

**Kluczowa zasada:** jeden, wersjonowany kontrakt `SessionEvent` w `packages/contracts`. Wszystkie źródła (A–E) mapują do niego, więc zmiana sposobu pozyskiwania danych nie dotyka UI.

---

## 7. Roadmapa (propozycja)

| Faza | Rezultat |
| --- | --- |
| **0. Discovery** ← *jesteśmy tu* | Decyzje z §9, akceptacja zakresu, kontrakt zdarzeń, makieta 5 ekranów |
| **1. MVP obserwacyjny** | Dashboard + Timeline + Artefakty + Koszty + Import + dane demo, wdrożenie na Vercel |
| **2. Kontrola** | Polityki, Approval Desk, alerty, integracja GitHub (PR gate), rozszerzenie MV3 jeśli wybierzesz ścieżkę B |
| **3. Inteligencja** | Prywatny ranking modeli, analityka, szablony, kolejka zadań, digest |
| **4. Produkt publiczny** | Konta zespołowe, RLS/SSO, udostępnianie sesji, katalog szablonów, docs + landing |

---

## 8. Ryzyka i ograniczenia (warto wiedzieć przed startem)

1. **Brak publicznego API Arena** — największe ryzyko. Bez niego „live control” wymaga rozszerzenia lub jest niemożliwe; trzeba to komunikować użytkownikom wprost, żeby nie obiecać za dużo.
2. **Zgodność z ToS / etyka integracji** — przed scrapowaniem lub ingerencją w DOM warto przeczytać [Terms of Use](https://arena.ai/terms-of-use) i [Privacy Policy](https://arena.ai/privacy-policy); rozszerzenie powinno działać wyłącznie na wyraźną zgodę użytkownika i tylko na danych jego własnej sesji.
3. **Prywatność promptów** — Arena ostrzega o możliwym publicznym udostępnianiu konwersacji; nasza aplikacja nie powinna tego ryzyka powielać (redakcja, local-first, minimalizacja danych).
4. **Kruchość integracji DOM** — zmiana UI Areny może zepsuć collector; potrzebny kontrakt zdarzeń, testy fixture'ów i graceful degradation do importu ręcznego.
5. **Niewiarygodność metryk kosztowych** — skoro Arena nie publikuje salda ani `$/task` dla użytkownika, nasze liczby będą **szacunkami** i muszą być tak oznaczone.
6. **Efekty uboczne konektorów** — wysłany mail, deploy, push na branch: raz wykonane, nie da się „odwołać” z poziomu naszej aplikacji. Stąd nacisk na pre-flight i post-flight gating.
7. **Koszty i skala** — Supabase/Vercel darmowe na start, ale Realtime + Storage artefaktów przy wielu sesjach wymaga limitów i retencji.

---

## 9. Pytania do Ciebie

**Najważniejsze 4 (od nich zależy kształt MVP):**
1. **Skąd mają pochodzić dane o agentach?** Import ręczny / rozszerzenie przeglądarki / GitHub jako kanał boczny / dane demo tylko / masz dostęp do API Areny?
2. **Co ma być głównym priorytetem pierwszej wersji?** Podgląd na żywo + timeline / kontrola i zatwierdzania / koszty i budżet / biblioteka artefaktów i PR-ów?
3. **Jaka architektura danych?** Supabase + Vercel z kontami i syncem / local-first bez konta / hybryda / czysty prototyp na mockach?
4. **Dla kogo budujemy i w jakiej formie?** Tylko Ty (desktop web) / zespół (konta, role) / produkt publiczny dla społeczności Arena / rozszerzenie jako główna forma?

**Pozostałe doprecyzowania (odpowiedz, jeśli chcesz, swobodnie):**
5. Czy „kontrola” ma oznaczać realne zatrzymanie agenta (wymaga rozszerzenia/API), czy wystarczy obserwacja + polityki + alerty + bramka PR?
6. Język interfejsu: PL, EN, czy przełączalny PL/EN? *(Założenie: PL + EN, start z PL.)*
7. Nazwa produktu: Arena Control Tower / Arena Pilot / AgentDesk / własna propozycja?
8. Styl wizualny: ciemny „mission control” (gęsty, techniczny, jak Grafana/Linear) czy lekki, konsumencki dashboard?
9. Czy mamy od razu celować w wdrożenie publiczne (Vercel + domena), czy najpierw lokalny prototyp do oceny?
10. Czy są dane, których pod żadnym pozorem nie wolno zapisywać (np. treść promptów, zawartość plików, maile z konektora Gmail)?

**Jeśli nie odpowiesz, przyjmę:** import ręczny + dane demo jako źródło, MVP = Mission Control + Timeline + Artefakty + Koszty, Next.js + Supabase + Vercel z trybem local-first dla wrażliwych danych, UI po polsku z przełącznikiem EN, ciemny motyw „mission control”, bez scrapingu i bez ingerencji w DOM Areny.

---

## 10. Źródła

- [1] Arena Team, *Empowering Users to Get More Done With Agent Mode* — https://arena.ai/blog/agent-mode
- [2] Stork.AI, *Arena AI Agent Review (2026)* — https://www.stork.ai/en/arena-ai-agent
- [3] Arena Team, *Coding in Agent Mode: From Idea to Shipping with GitHub* — https://arena.ai/blog/coding-in-agent-mode
- [4] Arena, *Arena Leaderboard* (Live Agent Sessions, `$/task`, Pareto) — https://arena.ai/leaderboard
- [5] @arena, zapowiedź Agent Mode — https://x.com/arena/status/2062565126600114484
- Strona główna i Terms/Privacy: https://arena.ai/ · https://arena.ai/terms-of-use · https://arena.ai/privacy-policy
