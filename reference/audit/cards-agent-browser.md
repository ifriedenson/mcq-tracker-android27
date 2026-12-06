# Audit — Flashcards/Cards, Study agent, Web browser

Reference: `reference/mcq-tracker-plugin` @ `07d7aab` (v1.307.45, Dec 2026).
Android side: `app/` is a scaffold — three hardcoded Compose screens (`TodayScreen.kt`,
`PracticeScreen.kt`, `DashboardScreen.kt`), Room schema that is never instantiated, no card,
agent or browser code at all. Every line below is therefore **missing** on Android unless a
row says otherwise.

Method: read the plugin source and its own docs; no plugin build or test run.

---

## 1. Flashcards / Cards

View type `VIEW_TYPE_CARDS`, title "Flashcards", icon `layers` (`src/cards-view.js:110-120`).
One view with three states — **browse / review / summary** — not tabs
(`cards-view.js:66-76`, `paint()` at `:409`). Settings have **four tabs**:
Decks · Review · Sync · About (`src/cards-settings.js:13-18`).

### 1.1 Browse state (`cards-view.js:432-640`)

| UI block | Behaviour | Source |
|---|---|---|
| Screen head | h2 "Flashcards" + subtitle | `:437-439` |
| Empty state (0 cards) | "No flashcards yet" + **Create the first flashcard** / **Import flashcards instead** | `:441-458` |
| Hero | due-here count; **Start review (N)** / **Review all flashcards**; **Cram session**; **Cram**; hint "Cram session ratings: Again 3m · Hard 5m · Good 10m · Easy 1d"; mother-cram hint "loops every flashcard until you know it … never changes due dates" | `:460-500` |
| Toolbar | New flashcard · Image occlusion · Import · Export · Tag courses from folders | `:502-530` |
| Summary strip | total · due · new · pending grades | `:532-541` |
| Pending grades | list of answers awaiting AI grade (grade / discard) | `:878-1015` |
| Deck picker / course picker | filter with counts | `:837-877` |
| Quality filter | "Needs review N" toggle chip, counts duplicates/long fronts/echoed answer/single cloze | `:563-582` |
| Bulk bar | tick rows → Set course… / Delete N selected (undo) / select all in view | `:671-709` |
| Card rows | checkbox, title, deck · course · kind, pending badge, due pill (New / Due / Due date), Open or Review, Delete | `:601-637` |
| Paging | 40 rows at a time, "Show N more" | `:638-645`, `:76` |
| Retention + grader accuracy | repeat-review accuracy (first review excluded) + AI grader agreement | `:752-832` |

Sorting of the browse list is by `next_review` timestamp, then path (`:586-596`).

### 1.2 Review state (`cards-view.js:1299-1519`)

- Top: **Decks** (back), `3 / 20` progress, mode chip (`Cram · Know / Do not know` or
  `Cram · 3m / 5m / 10m / 1d`) — `:1301-1313`.
- Card head: deck chip, course chip, kind chip (Vocabulary / Cloze / Reversed / Image occlusion /
  Flashcard), open-note button — `:1323-1331`.
- Front: language · part of speech, image-occlusion mask, "Expected: …", Markdown front —
  `:1333-1342`.
- Answer modes (`:391-396`): `flip` → **Show answer**; `type` → textarea + **Dictate** (Web Speech)
  + **Check answer**; `speak`; `auto` resolves to type on desktop, flip on mobile
  (`card-grading.js:39-43`).
- Typed check: local deterministic grade, verdict banner (Correct / Partly correct / Not yet),
  "You wrote: …", AI second opinion when locally unsure (`:1125-1187`).
- Reveal: front + answer + optional example + source line / source passage with quoted span
  (`:1425-1470`).
- Keyboard: space/Enter flips, 1-4 rate (`:173-195`).
- Ratings: **Again / Hard / Good / Easy** with per-rating interval previews
  (`interval-preview.js:31-59`), plus **Known Nd** / **Bury** / **Suspend** / **Exclude** —
  `:1487-1515`.
- Mother cram: Know / Do not know only, no scheduling writes (`:1244-1261`, `cram.js:66-82`).
- Cram: compressed intervals, still writes attempts (`cram.js:8-13`).
- Summary: reviewed / recalled, per-grade counts, **Review again**, **Back to decks** —
  `:1526-1555`.

### 1.3 Card data model

A card is **one Markdown note**, not a DB row (`cards.js` doc comment; `cards-settings.js:899-920`).

- Detection: `item_type|type|note_type` ∈ card/flashcard/vocab/vocabulary, or `card_id` without
  `question_id` (`cards.js:126-133`).
- Frontmatter: `card_id, item_type, deck, course, card_type` (`basic|reversed|cloze|image-occlusion`),
  `scheduler`, `answer_mode`, `grading_strictness`, `accepted_variants`, `front_expectation`,
  `back_expectation`, `part_of_speech`, `language`, `image`, `mask_x/y/w/h`, `mask_label`,
  tags, import provenance (`import_source/format/key/batch/url`), Anki ids, source anchors,
  `attempts, correct_count, streak, next_review, history` (`cards.js:400-515`).
- Body headings: `## Front` / `## Back` (card), `## Term` / `## Definition` (+ Example, Notes)
  for vocab; `## Text` for cloze (`cards.js:322-398`). Cloze marks: `==text==` and
  `{{c1::text}}` (`cards.js:306-318`).
- Deck resolution: explicit `deck` → longest matching deck folder → plain-markdown folder →
  first subfolder of new-card folder → default deck → "Unsorted" (`cards.js:148-170`).
- Course: own `course` → deck course → longest folder→course mapping (`cards.js:189-198`).
- Answer mode / strictness / scheduler precedence: note → deck → global (`cards.js:200-235`).

### 1.4 Scheduling

Four paths, chosen per card/deck/global (`cards.js:217-253`, `schedulerForDeck`).

| Scheduler | Rules | Source |
|---|---|---|
| **Ladder** (default) | streak-indexed days `[1,3,7,21,60]`; Again=1d, Hard=2d, Good=`iv[streak-1]`, Easy=`iv[streak]`; streak resets on Again | `interval-preview.js:11-18`; notes writer |
| **SM-2** | state `sm2\|reps\|interval\|ease\|due\|last\|lapses`; default ease 2.5, min 1.3, grad 1d, easy 4d, hard ×1.2, easy ×1.3, ease −0.2 / +0.15, cap 3650d; Again resets reps, interval 1, lapse++, ease−; first good 1d, second 6d; replays up to 500 history entries once on migration | `sm2.js:20-30,112-160,168-206` |
| **FSRS** | ts-fsrs 5.4.1 vendored (`fsrs-lib.js`); retention clamped 0.85–0.95 (default 0.9), fuzz off, short-term off; same-day result stored as next day; state prefix `fsrs6` | `fsrs.js:1-40` |
| **Cram** | minutes Again 3 · Hard 5 · Good 10 · Easy 1440; due timestamp, not date | `cram.js:8-13` |
| Same-day reviews (opt-in) | Again/Hard stay due today | `card-learning.js:13-17` |
| Adaptive frequency (opt-in) | +15% per extra correct in a row, max 4 steps, cap 3650d | `card-learning.js:19-30` |

Grades → attempt: Again `correct:false conf:0 rating:1`; Hard `true conf:1 rating:2`;
Good `true conf:2 rating:3`; Easy `true conf:3 rating:4` (`cards.js:24-29, 520-532`).
Ladder mapping for note-based attempts (non-card questions) derives conf/time
(`sm2.js:96-110`). Queue: due first, then new, then rest; deck/course filter; limit 1–100
(default 20) (`cards.js:535-567`). Cram/mother-cram ignore the limit (`cards-view.js:1029-1052`).

### 1.5 Typed-answer grading (`card-grading.js`)

- Modes `flip|type|speak|auto`, strictness `strict|standard|lenient` (`:12-13`).
- Normalisation: Markdown strip, NFKC, casefold, quote folding, accent stripping unless strict,
  article stripping unless strict, punctuation to space (`:56-88`).
- Variants from `accepted_variants` (`|`, `;`, newline) (`:90-96`).
- Levenshtein tolerance: strict 0; standard 1/2/3 by length; lenient 2/3/4 (`:113-121`).
- Numeric compare with tolerance 1e-9 / 0.5% / 2%, scientific notation (`:123-140`).
- Token coverage for lenient; verdict `correct|partial|incorrect` with suggested grade
  (`:150-250`).
- AI fallback only when local is unsure and `cards.aiGrading` on (`card-grading-ai.js`,
  `cards-view.js:1125-1187`); failures queue for later grading (`card-grade-queue.js`).

### 1.6 Import (`src/cards-import.js`, 2815 lines)

One dialog, source dropdown with **18 import types** (`IMPORT_TYPES`, `:20`; `CardImportModal:2207`):

`spaced` (Spaced Repetition notes in vault) · `mochi` · `learnkit` · `crowdanki` · `anki` (text) ·
`apkg` (SQLite+zip reader) · `quizlet` (text/CSV **or PDF test bank**) · `gift` · `moodlexml` ·
`qti` (XML/zip) · `flashquiz` (@mc/@sata/@tf) · `quizport` (JSON) · `mdquiz` ·
`mdtable` (Front/Back columns) · `csv`/`tsv` (column mapper) · `kahoot` · `blooket` · `gimkit`.

Dialog fields: source, folder/file picker, "Choose PDF from device…", fallback deck, course tag,
duplicate handling (`skip|update|copy`, update requires reviewing a write diff), CSV column
mapping + header toggle + "remember mapping", **Preview** (counts, duplicates, issues, first rows),
**Import**, per-format help text (`:2221-2410`, `:2420-2700`). Import key = format + content hash,
so re-imports dedupe (`:247`). Batch/window/progress UI lives in `import-window.js`,
`import-complete-modal.js`, `import-health.js`; overnight import is a separate desktop path
(`plugin.js` commands `import-overnight`, `stop/resume/undo-overnight-import`).

### 1.7 Export

Formats in `CardExportModal` (`cards-import.js:2703-2795`): Quizlet text · Anki text ·
Anki `.apkg` · Mochi `.mochi` · LearnKit note · Kahoot CSV · Blooket CSV · Gimkit CSV.
Serializers: `cardsToQuizlet/Anki/QuestionSet` (`:637-724`), `buildApkg` (`apkg-export.js:173`,
real SQLite + zip), `buildMochiArchive` (`mochi-export.js:63`). Plus:

- **Portable card archive** JSON (`card-archive.js`): `{schema:1, exportedAt, count, cards:[{path,deck,course,text}]}`,
  max 5000 cards / 400k chars each, restore with skip/overwrite (`:1-183`).
- **Study bundle** export/import (`study-bundle.js`, `study-bundle-import.js`).
- Folder ZIP share (`folder-share.js`).

### 1.8 Other card surfaces

| Surface | What it does | Source |
|---|---|---|
| Card editor dialog | Type (Flashcard/Vocabulary), style (basic/reversed/cloze), deck picker + new deck (folder, course), course, scheduler, front/back, expectations, live note preview, vocab example/POS/language, source anchor | `card-modal.js:19-230` |
| Image occlusion | Separate dialog: image + percentage mask (x,y,w,h,label) | `image-occlusion-modal.js`; `cards.js:260-304` |
| Quality triage | duplicate front, front > 220 chars, answer echoed in front, single-deletion cloze; per-card Fix/Delete | `card-triage.js:1-93`; view `:711-750` |
| Rule-based extraction | Markdown headings, definition lines, 2-column tables, cloze marks → preview → write | `cards-extract.js:1-381` |
| AI card generation | count 1–20, inline vs multiline, outputs: tracked notes / Spaced note / insert-only; Auto-Anki and Text2Anki shortcuts | `card-generator.js:1-40`; `auto-anki.js`; `text2anki.js` |
| SFC fenced cards | ` ```sfc-cards ` blocks: basic, reversed, cloze, essay, worked, sprint, source; reveal/self-check only, no scheduling | `sfc-cards.js:1-40` |
| Plain Markdown cards | folder of notes: front `---` back, `---` `---` reversed, `~~cloze~~`; subfolders → `::` decks | `plain-cards.js:1-30` |
| AnkiConnect sync | localhost HTTP bridge: push/sync/two-way, exclusions, regex omit, conflict policy, Excalidraw media | `anki-connect.js`; settings `cards-settings.js:295-515` |
| CouchDB sync | manual two-way review-state sync, secrets stored outside data.json | `couchdb-sync.js`; settings `:524-636` |
| Card settings → Review | cards/session, what to review, reveal animation, answer mode, strictness, AI fallback, same-day, adaptive, file-explorer markers, scheduler | `cards-settings.js:638-772` |
| Deck settings | per-deck folder, course, answer mode, strictness, scheduler, ladder intervals / FSRS retention / SM-2 timing; add/delete deck | `cards-settings.js:50-293` |

### 1.9 Android needs (Cards)

| Group | Android need for equivalence | Feasible offline |
|---|---|---|
| Card storage | Either a `cards` Room table (id, deck, course, type, front, back, scheduler fields, history JSON) **or** real files via SAF. Room + MD/JSON import-export is the pragmatic route; must keep `card_id`, scheduling and history portable. | yes |
| Browse | list + deck/course filters + due/new/pending counts + multi-select bulk course/delete + paging; rows need due pill and kind. | yes |
| Review | flip/type modes, front → reveal → 4 ratings with interval labels, keyboard/back-button handling, progress, summary. Typed grading needs the `card-grading.js` algorithm ported (JVM unit-testable). | yes |
| Scheduler | Ladder first (shared with question SRS); SM-2 and FSRS are separate pure ports; menu per deck. | yes |
| Cram / mother-cram | trivial pure loops; no scheduler writes for mother-cram. | yes |
| Import | Start with: Spaced Repetition notes (already have an MD parser), Markdown table, generic CSV (column mapper), Anki text, Quizlet text, `.apkg`. PDF test-bank import needs a PDF text extractor. | yes |
| Export | Quizlet/Anki text + CSV + portable archive JSON are cheap; `.apkg`/`.mochi` need zip+SQLite writers (Android has both). | yes |
| Quality triage | pure function over parsed cards; needs an editor screen. | yes |
| Card editor | Compose form; deck creation; live preview optional. | yes |
| AnkiConnect / CouchDB | need network + a localhost/LAN address; AnkiConnect is desktop-Anki-specific — flag as optional, likely "not equivalent on a phone". | partial |
| AI generation / AI grading | requires a provider key or local model; optional module. | partial |
| Settings | 4 sections + per-deck editors; Android has no settings screen at all today. | yes |

---

## 2. Study agent (`src/agent-view.js`, `chat-panel.js`)

Right-sidebar item view, view type `question-tracker-agent` (`agent-view.js:40,77`).
No branded heading; content starts with the tab strip (`:99-113`).

### 2.1 Layout

| Block | Detail | Source |
|---|---|---|
| Collapsible "Search vault — Local only" | search input, **Search**, "Include a full-vault file index in chat (opt-in)", result list | `agent-view.js:129-151` |
| Tab strip | up to **6** open chats, each with its own messages/model/project/queue/bookmarks/plan/PDFs/session | `:32,185-227` |
| Chat panel | per tab, `ChatPanel` with the options below | `:228-297`, `chat-panel.js:244-496` |
| AI-off hint | "Turn on AI under Settings > Study agent > AI … Local vault search still works below." | `agent-view.js:104-107` |

### 2.2 Chat panel features (`chat-panel.js`)

- Composer: "Type a question · @ mentions · / commands" (`:244+`), **Send**, **Stop generating**,
  **Retry**, **Regenerate**, **Resend** (`:1348-1380,1738-1782`).
- Context toggles: active note, selection, vault excerpts, full-vault index; context preview and
  token gauge/footer (`:641-714, 811-840, 890-1000`).
- Attachments: PDF picker, per-chat PDF chips, page-resolved excerpt block (`:1103-1280`).
- `@` mention picker over vault notes/folders (`:715-790`), `/` study and tutor commands
  (`:1801-1834`).
- Model picker (`:863-890`) and tutor role picker (`:607-616`); projects with filter, create,
  rename, delete/undo (`:1540-1640`).
- Conversation library: search, pin, archive, restore, rename, delete + undo, export Markdown,
  resume past chats (`:1415-1660`, `agent-view.js:953-1182`).
- Branches: rewind/fork a turn, rewind/fork last question (`agent-view.js:379-467`,
  `chat-branches.js`).
- Bookmarks / jump-to-turn and `chat-bookmark:` links (`:1875-1935, 1183-1259`).
- Plan mode: plan steps, approve/skip/stop, run approved plan (`:2118-2414`, `chat-plan.js`).
- Think-first countdown, suggestion deck/rotation, empty state, reasoning steps, tool cards,
  proposal cards for writes (`:191-238, 2622-2890`).
- Compaction ("compact chat"), token budget, pricing, queueing, cancel in flight
  (`:1834-1874, 505-606, 1316-1380`).
- Citations: model must cite `[[path]]`/`[[path#L12]]`; citation paths are rendered as links
  (`:2890-2910`; prompt at `agent-view.js:298-316`).
- **Insert into active note** (explicit button only; never automatic) (`agent-note.js:1-52`).
- Memory editor, skills from a vault folder, chat export (`agent-view.js:318-378`).
- Empty state quick actions: Ask about this note · Summarize my notes · Make flashcards
  (`:262-281`).

### 2.3 Retrieval

Local, offline passage search: terms (≤8, stopwords removed), passages split at headings/blank
lines (≤6 lines / 700 chars), ranking by term coverage → phrase → heading/path, ≤400 files,
≤200k chars each, 2 hits/file, 5000-char excerpt block (`agent-retrieval.js:1-213`).
Vault search is independent of any provider.

### 2.4 Providers

- **API providers** (`api-client.js:11-22`): Anthropic, OpenAI, OpenRouter, Together, Gemini,
  Qwen, Ollama, LM Studio, llama.cpp, Jan, custom OpenAI-compatible. Local ones need no key.
- Provider/model/base URL/key + connection test (`ai-connection.js`, `ai-connection-form.js`).
- Policy layer: 7 AI features, per-feature "what is sent", max 4000 tokens/reply, fresh-install
  caps 100 requests/day and 20/run (`ai-service.js:7-53`).
- **OpenCode**: a managed local agent server. The manager downloads a binary and runs
  `opencode serve` on localhost — explicitly desktop-only ("OpenCode auto-setup needs the desktop
  app (it isn't available on mobile yet)", `opencode-manager.js:24-28,327-360`). The chat panel
  works over plain HTTPS APIs without it; OpenCode is an alternative backend.
- Write safety: `ai-write-guard.js`, `agent-write-guard.js`, `agent-edit-journal.js`,
  `agent-edit-review.js` — proposals require approval; edits are journaled and undoable;
  proposal/approval UI in `chat-panel.js:2772-2866` and `agent-edit-review-modal.js`.

### 2.5 Android needs (Agent)

| Group | Android need | Feasible |
|---|---|---|
| Shell | A 4th destination or drawer screen: chat list + conversation; Android has none. | yes |
| Local vault search + citations | port `agent-retrieval.js` (pure) over the app's notes/cards; citations open the note/screen. Works with **no** API. | yes |
| Chat | OpenAI-compatible client (OkHttp), streaming, cancel, retry/regenerate, model picker, context toggles, token estimate. Needs a provider key or local endpoint (LAN Ollama). | yes |
| Conversations | persist chats (Room), rename/delete/export, multiple tabs not required on phone (one chat + history list is the phone equivalent). | yes |
| Attachments | PDF text extraction on device; mention picker over notes. | partial (PDF lib) |
| Plan / proposals / approvals | if the agent can write cards/notes, the approval sheet is mandatory — port the proposal card + write guard. | yes |
| OpenCode | **Do not port**: downloads and runs a desktop binary. Flag as desktop-only. | no |
| Memory / skills / projects | optional; store as Room/settings rows and plain note files. | yes |
| Think-first / suggestions | small timers + static suggestion list; cosmetic. | yes |

---

## 3. Web browser (`web-browser-view.js`, `web-browser.js`)

An in-app browser view: `iframe` with
`sandbox="allow-scripts allow-same-origin allow-forms allow-popups allow-downloads"`,
`referrerpolicy="no-referrer"`, CSS `transform: scale()` zoom
(`web-browser-view.js:208-400`).

| Feature | Detail | Source |
|---|---|---|
| Module-off state | "Web browser is off" + Open settings | `web-browser-view.js:214-223` |
| Toolbar | Back, Forward, Reload, Home; address/search field + **Go**; bookmark star; new tab; private tab | `:226-286` |
| Tools | zoom −/+ (50–250, step 10), open in system browser, History toggle | `:288-295` |
| Tabs | up to 24, per-tab history (≤300), labels, activate/close, ARIA tablist | `web-browser.js:9-10`, `view:317-339` |
| Bookmarks | ≤200, toggle star, strip | `web-browser.js:331-357` |
| History | rows with host, clear history, click to open | `view:401-419` |
| Address normalisation | only `http`/`https`; bare `localhost`/IP gets `http://`; otherwise search with DuckDuckGo / Google / Bing / Wikipedia | `web-browser.js:17-97` |
| Private tab | in-memory state, not persisted | `web-browser.js:146-158` |
| Home | `https://duckduckgo.com/`, configurable | `:8,98-108` |

Reality note: an `iframe` cannot render most real sites (X-Frame-Options / CSP), so the plugin
browser is already limited. A native Android **WebView** is strictly more capable; parity here
means matching the *chrome* (tabs/bookmarks/history/zoom/address search/private tab), not the
iframe mechanism.

### 3.1 Android needs (Web browser)

| Group | Android need | Feasible |
|---|---|---|
| Screen | WebView + toolbar; `INTERNET` permission; back/forward/reload/home. | yes |
| Tabs / bookmarks / history / zoom | port `web-browser.js` pure state (tabs, visits, bookmarks, zoom, address) to Kotlin; WebView per tab or one WebView with saved state. | yes |
| Private tab | in-memory tab list, no persisted history; cookies optional. | yes |
| Address/search | same normalisation + 4 engines. | yes |
| Open externally | `Intent.ACTION_VIEW`. | yes |
| Risk | WebView is a large attack surface: restrict schemes to http/https, no file/content access, no JS bridge, no mixed content. | must-do |

---

## 4. Cross-cutting dependencies that block all three surfaces

1. **No vault/note abstraction on Android.** Cards and the agent both assume Markdown notes in a
   folder. The app has a Room `questions` table only. A `notes` store (Room row with path + text,
   or SAF tree) is a prerequisite for card notes, citations, source anchors and import/export.
2. **No settings screen.** Card settings (4 tabs), agent provider config and browser home/search
   all need one; none exists.
3. **No module toggles / onboarding.** Plugin hides Cards, Web browser and AI behind module
   switches (`cardsEnabled()`, `webBrowserEnabled()`, `settings.ai.enabled`) and an off-state card
   per view. Android has no such gate.
4. **No note editor.** Card editing, agent "insert into note", source anchors all assume editing.
5. **No network layer.** Agent and browser need HTTP; only the browser needs `INTERNET` today.
