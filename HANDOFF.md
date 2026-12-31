# Pickbook — Handoff

Android ebook + audiobook reader. Owner writes in Egyptian Arabic; the app is in 12 languages; a new install starts in English.

**Name:** the app was called Bambook until 23 Dec 2026 and is now **Pickbook**. Only what people see changed. The repo, the packages (`com.bambook.app`, `.store`), the signing key, the class names, `bambook.db` and the `"app": "bambook"` mark in backup files keep the old name, so updates install over the old app and old backups still open. Do not rename them.

## Status (v0.9.0, Dec 2026)
- Download: https://github.com/ahmedmelaik/bambook/releases/download/latest/Pickbook.apk
- Every push to `main` builds a **release** APK (R8 + resource shrinking) in GitHub Actions and replaces the asset on the `latest` prerelease.
- Signed with the committed key `keystore/bambook-debug.jks` (password/alias `bambook`), so every build installs over the previous one. Keep the same key and keep raising `versionCode`.
- v0.4.0 was checked on an Android 14 emulator inside GitHub Actions (temporary branch + `reactivecircus/android-emulator-runner`): upgrade from v0.3.0 with data, all main screens, audio series. It has not been tested on a real device by the developer. The owner tests each APK and reports back with screenshots.

## Build
- Kotlin 2.0.21, AGP 8.10.1, Gradle 8.11.1, compile/target SDK 36, min SDK 26, JVM 17.
- Libraries: Compose BOM 2024.12.01 (Material3, icons-extended), Room 2.6.1 (KSP), Media3 1.5.1, Coil 2.7, junrar, commons-compress + xz, navigation-compose.
- The Claude cloud container cannot reach `dl.google.com`, so the app **cannot be compiled locally there**. Instead:
  1. Run ktlint (`ktlint "app/src/**/*.kt"`) and fix any "Not a valid Kotlin file" errors.
  2. Push to `main`, then watch `gh api repos/ahmedmelaik/bambook/actions/runs?per_page=1`.
  3. On failure, read the job log and fix.
- R8 rules are in `app/proguard-rules.pro`. Keep the `@JavascriptInterface` rule, because the reader bridge depends on it.

## Architecture (`app/src/main/java/com/bambook/app/`)
- **App setup:**
  - `BambookApp.kt` holds `AppContainer`, a manual DI container with `database`, `settings`, `books`, `audio` and `appScope`.
  - `MainActivity.kt` handles open-with and share intents (`incomingUri`), the theme mode and the language.
- **`data/`:**
  - Entities `Book`, `AudioBook`, `AudioTrack`, `AudioRoot` and `Bookmark`.
  - Room DB at version 5 (`MIGRATION_4_5`: description, genre, year for ebooks), with `MIGRATION_1_2`, `MIGRATION_2_3` (audiobook series) and `MIGRATION_3_4` (chapters inside a file: `AudioTrack.startMs/endMs`, played as clipped media items).
  - `AppSettings` holds the language, the theme mode and imported fonts.
  - Repositories: `BookRepository` (import, series, bookmarks, cover) and `AudioRepository` (SAF folder scan, where each folder with audio is one book).
- **`formats/`:** our own parsers. A sketch of the shared flow follows this list.
  - EPUB: OPF, nav/NCX, series.
  - MOBI/AZW3: PalmDoc, HUFF/CDIC, KF8 split.
  - FB2, TXT and HTML.
  - Comics: CBZ, CBR (RAR4), CB7, CBT.
  - `BookPreparer` turns a book into `ReflowBook` chapters (HTML files in `cacheDir/books/<id>`) and keeps an index cache. Bump its index version when the stored fields change.
  - KFX/KFLX and DRM files cannot be read; the app shows a "convert with Calibre" message.

```kotlin
// Sketch of the shared flow; function names are illustrative, not the real API.
val chapters = BookPreparer.prepare(book)   // parse once, write chapter HTML to cacheDir/books/<id>
webView.loadUrl(chapters[i].fileUri)        // the reader injects its ENGINE after the page loads
```
- **`playback/`:** a Media3 `PlaybackService` (with the sleep timer) and the `PlayerConnection` singleton.
- **`ui/`:**
  - `BambookRoot` holds the NavHost. `BottomBar.kt` is a floating bar as wide as the "Continue reading" button: `BallBar` (soft style, ball hops, timing in `Jump`) and `SlideBar` (matte style, pill slides). Switch tabs only through `openTab`: navigating to Home with `restoreState` left its button dead.
  - `components/Soft.kt`: shared look: `Tone` + `Modifier.soft` (every button, card and panel; reads `Bam.style`), `RoundButton`, `LitDial` (thin progress ring), `CoverFan`, `SwipeCapsule`, `ScreenHeader`.
  - Screens: `home/`, `library/` (series, multi-select, edit), `audio/`, `settings/`, `reader/`.
  - Authors tab in the library and the audio screen: `data/Authors.kt` groups books and joins different spellings of one name; books with no author come last.
  - Text positions: `formats/ChapterText.kt` gives the same text as the WebView's `textContent`, so highlights, search and reading aloud count characters alike in Kotlin and in the ENGINE (`BamR.show/find/speak/paint`). Keep the folding rules in both in step.
  - Highlights and notes: table `highlights`; `reader/Marks.kt` (selection bar, sheet), `library/QuotesScreen.kt`. PDF pages carry only a note (no quote). PDF search and reading aloud need Android 15 (`PdfText`).
  - `speech/SpeechService.kt`: reading aloud with the phone's voice in a foreground service; `Speech` is the screens' side.
  - Natural voices: `speech/Voices.kt` (download from sherpa-onnx releases, pinned SHA-256), `speech/NaturalSpeaker.kt` (sherpa-onnx VITS on one thread, sentences prepared ahead), `speech/TashkeelText.kt` + `assets/tashkeel/model.onnx` (libtashkeel, MIT; run with onnxruntime). sherpa-onnx 1.12.26 and onnxruntime-android must both be 1.17.1 based. sherpa-onnx 2.x dropped the espeak front end these voices need. Ryan's training data is CC BY-NC-SA (no commercial use) and the library includes espeak-ng (GPL-3): check both before any store release.
  - Backup: `data/Backup.kt`, one zip. Books whose files are missing wait in `files/restore` and are filled by `applyWaiting()` after any import or scan. New columns must be added there too.
  - `AudioFx` (skip silence, loudness), `AudioMark` (saved moments; they point into the file, not the chapter).
  - `daily_time` holds reading and listening time per day; `StatsMath` (pure) and `ui/stats/StatsScreen.kt`.
  - `Book.audioId` links an ebook with its audiobook; `data/BookLink.kt` (pure) maps places by chapter number, else by share of the whole.
  - `widget/ContinueWidget.kt`: home screen widget, redrawn on app stop and on audio pause.
  - `library/BulkEditDialog.kt`: one form for several selected books (library, audio screen, audio series). Writes only changed fields through `setShared` in both repositories.
  - `welcome/WelcomeScreen.kt`: four pages on the first start of a new install (`AppSettings.welcomed`, false only when no database exists yet). The name is also editable in settings and feeds `Strings.greeting`.
  - `Strings.kt`: every string is inline and bilingual, written `tr("عربي","English")` or `LocalStrings.current.t(...)`. Layout direction follows the language.
    - Arabic UI text is Modern Standard Arabic (fus-ha), never Egyptian dialect. This is the owner's request. Words used: مجلد, الهاتف, عبر الإنترنت, تصفية, اضغط مطولًا.
  - `Theme.kt`: the `Bam.*` palette is state-backed, with light and dark versions.
    - `Bam.OnDark` is for text on green.
    - `Bam.Accent` and `Bam.OnAccent` are the ink capsule colours.
    - Fonts: Noto Kufi Arabic for Arabic and Ubuntu for English. These are the owner's favourites.

## Reader notes (`ui/reader/WebReader.kt`)
- Reflowable books render in a WebView. After each page load we inject the JS `ENGINE` (`BamR`), which handles themes, pagination, tap zones and restoring the reading position.
- **Paged mode:**
  - It uses CSS columns on `body`, with `column-count:1`, `column-fill:auto` and an explicit page height **in px**. The height is the WebView size from `onSizeChanged`, converted to dp.
  - The WebView must keep `MATCH_PARENT` layout params, `useWideViewPort=false` and the viewport meta tag.
  - Breaking any of these makes pages show one line each, or makes every tap turn the page. This regression has happened twice.
- **Gestures:**
  - Swipe and tap direction follow the book's language (RTL or LTR).
  - Pinch changes the font size.
  - A tap in the middle 40% toggles the reader controls.
- **To test the engine without a device:** build an `.html` page from the `ENGINE` string plus long Arabic text, then open it in headless Chrome with puppeteer-core, using mobile emulation at 412×780.

## Design
- Original reference: cream background, deep forest green, coral, glass cards.
- Dec 2026 redesign: the owner picked the "mix" direction. Mockups are in project files `bambook-design/`. It has:
  - a big bold headline;
  - a calm fixed backdrop (the owner rejected colours that change with the cover);
  - a tall-card carousel;
  - an ink "‹‹‹" capsule button;
  - pastel collection cards;
  - two selectable styles in Settings (`AppStyle`): SOFT (neumorphic, coral accents) and MATTE (flat, black accents). The owner found gradients, glows and badges ugly and wants minimal;
  - three thin dials for the stats (reading / all / finished; the arc is the real share);
  - library as shelves followed by the full grid, audio as wide cards.

## Known gaps / ideas
- Audiobook series are made by hand (long-press, or the edit screen). They could be suggested from the parent folder.
- `PlayerConnection.connect` runs at app start. It could be deferred until audio is first used.
- The Room migrations were checked 2→3 on an emulator only. If the app crashes on start, suspect them first.
- The settings and edit screens only got the new buttons and chips.
- Audio files are opened through the picked folder's permission. Android drops it after a reinstall or restored backup, and the books stay listed: `AudioRepository.lostAccess` detects it and `PlayErrorCard` asks for the folder again. Entries are matched by document id, so positions and covers survive. Never let a player error stay silent (`PlayerState.error`).
- `formats/Mp4Chapters.kt` reads M4B/M4A chapters (QuickTime text track or Nero `chpl`). It has no Android imports, so it can be tested with plain `kotlinc` and ffmpeg-made files.
- Folder kinds (`FolderKind`: ONE, MANY, SERIES) are the user's answer to "what is in this folder?", kept in the `audio` preferences by document id and honoured on every rescan. Without an answer a folder of audio files is one book. `setFolderKind` rebuilds the folder's books and carries the listening position over.
- `CoverSearch` (Apple, Open Library, and Google Books, whose free daily quota is usually used up; no keys) and `CoverSearchScreen` (also Google Images in a WebView, long-press to pick) are the only code that uses the internet. The reader WebView keeps `blockNetworkLoads = true`.
- `EnrichSession` + `EnrichScreen`: bulk search for covers and details, reviewed before saving. Matching rules live in `MetaMatch` (pure Kotlin, testable with `kotlinc`). Owner's rule: details go into empty fields only, and a series that is already set is never changed. Apple allows about 20 requests a minute, hence the spacing.
- Headset buttons while the *phone's* voice reads: `NaturalSpeaker.claimButtons` plays a moment of silence so Android sends the keys to Pickbook. On the emulator a pause pressed in the first seconds was still lost, and a play key pressed later left the reading stopped. Cause not found. The natural voices play inside the app and do not have this problem.
- **Two editions** (product flavors): `full` (`Pickbook.apk`, `com.bambook.app`) is the owner's own app; `store` (`Pickbook-Store.apk`, `com.bambook.app.store`) may carry ads and reads only with the phone's voice. Everything native (sherpa-onnx with espeak-ng GPL-3, onnxruntime, the vowel-mark model), the `Voice` entries and the audiobook export live in `src/full`; `src/store` has empty twins (`Voice.kt`, `Synth.kt`, `Export.kt`). Never move them to `src/main`. UI checks `Voice.entries.isEmpty()`.
- **Before publishing `store`:** its own private signing key (the key in `keystore/` is public), a final application id, a privacy policy, and a look at the Google Images page of the cover search against the store's rules. No ads code exists yet.
- **Reading styles** (`speech/Style.kt`): plain, story, chat, characters. They set speed, pauses and how much the voice varies; the models cannot act emotions. `speech/Dialogue.kt` (pure Kotlin) finds speech by quotation marks or dashes and the speaker by verbs like قالت / "she said"; unknown speakers keep the narrator's voice. Dii's licence forbids derived voices, so her pitch is never changed (`Voice.shift`).
- **v0.18:** everything below is kept as JSON in the `reader` preferences, so the backup file carries it without extra code.
  - `speech/Sayings.kt` + `formats/Wording.kt`: the reader's pronunciations, put in after the automatic vowel marks. Whole words only.
  - `speech/Cast.kt` + `ui/reader/CastSheet.kt` (full edition): voices by character name and speakers corrected per sentence, under the book's file name. Names are learned in `Dialogue` from "قالت ليلى", "said Laura" and repeated "دخلت ليلى ... وقالت".
  - `src/full/.../Export.kt`: one M4A per chapter into a folder the reader picks (`dataSync` service; finished chapters are skipped on a restart).
  - `data/Words.kt` + `library/WordsScreen.kt`: looked-up words and practice cards (1, 3, 7, 16, 35 days).
  - `ui/reader/QuoteImage.kt`: quotes as pictures. `ui/reader/Comfort.kt`: brightness, screen on (10 minutes after the last page turn), volume keys (`PageKeys`, off while something plays).
  - `BamR.count` adds an empty box (`#bam-end`) after the last column; without it the last page of a chapter was 22 px off.
- **v0.19:**
  - `data/AudioSync.kt` (pure Kotlin) + `ui/reader/Follow.kt`: the text follows the linked audiobook. `BookLink` gives the first guess; the reader's "Voice is here" points (`reader` prefs, `sync:<file>`) pull it into place, each only within its own audio chapter. Not word-exact: no speech recognition.
  - `ui/reader/Recap.kt`: "Where were you?" after 3 days away (EPUB-type books only), or by hand from the reader menu.
  - `data/Wishes.kt` + `library/WishScreen.kt`: want-to-read shelf in `reader` prefs; covers come back from their links after a restore.
  - `ui/stats/YearCard.kt`: the year report as a picture. `ui/Pictures.kt`: share/save helpers.
  - `security/AppLock.kt` + `ui/LockGate.kt`: BiometricPrompt (weak biometrics or the phone's code). `MainActivity` is a `FragmentActivity` for it. Settings in the `lock` prefs, deliberately not in the backup. Book locks: "b<id>" / "a<id>". Widget and home cards still show locked books' titles.
  - `ui/reader/Warmth.kt`: multiplied amber over every reader, from the chosen hour to 6 am.
  - `ui/home/RandomPick.kt`: random unfinished book (home and library).
- **v0.20, EPUB 3 read-aloud books (Media Overlays):** `formats/epub/MediaOverlay.kt` (plain JVM) reads the SMIL files of the unzipped book (`<work dir>/epub`) into `Clip`s; `ui/reader/ReadAlong.kt` plays the book's own audio with an ExoPlayer that lives with the open book (no notification, no lock-screen controls yet) and moves the mark by the book's timing (`BamR.markId`). Touching narrated text plays from there (`BamR.along` holds every narrated id; `BamApp.along`). Pickbook does not make these files; Storyteller does.

## v0.21
- Volume keys: reader comfort sheet and app Settings (`VolumeKeysSection`). `volumeKeysQuiet` (default on) leaves the keys as volume keys while Speech, the audiobook player or `ReadAlong.current` plays.
- Read-aloud badge: `data/ReadAloud.kt` keeps the EPUB ids with SMIL files ("reader" prefs `readAloud`), checked on import, once for old books (`narrationScanned`), and when a book opens. `ReadAloudBadge` on library tiles and the home shelf.
- Free books: `formats/Opds.kt` (OPDS 1 Atom, acquisition and `enclosure` links), `data/FreeBooks.kt`, `ui/library/FreeBooksScreen.kt` (route `free`, from the library + menu and a home card). Built in: Gutenberg (personal edition only, search template fixed because its OpenSearch file is 404), Standard Ebooks new releases (Atom; search and full OPDS need Patrons Circle email), Unglue.it. Feedbooks (now an empty "Cantook Market"), Internet Archive (timeouts) and OAPEN (404) were dropped. Users can add their own catalogs; passwords live in the non-backed-up `opdsAuth` prefs. Download pages with a meta refresh (Standard Ebooks) are followed once on the same host. Cleartext http is allowed for home Calibre servers (`res/xml/network_security.xml`).
- `Edition.PERSONAL` (src/full = true, src/store = false): Gutenberg and "follow the audio" in the text are personal-edition only.
- v0.21.1 (personal edition): link many books to audiobooks at once. Select 2+ books → headphones in the selection bar → `BulkLinkDialog`. `BookLink.pairs` gives each unlinked book its best audiobook (score ≥ 0.6, each audiobook used once); touching a row opens `LinkDialog` to change it.

## v0.22
- Table of contents (`ui/reader/TocTree.kt`): top entries are soft cards with a number; entries under them open in an inset panel, with "Start of the part" first. The part being read opens by itself. `tocGroups` groups the flat `TocEntry` list by depth. The sheet opens at full height.
- The current entry is found by anchor: when several entries point into one chapter file, `BamR.tocAt(ids)` returns the last anchor already reached (paged: its page ≤ R.page; scrolling: top above a third of the screen).

## v0.23
- Read-along in the background: `ReadAlongService` (a second `MediaSessionService`, id "readalong") shows `ReadAlong.sessionPlayer` (a `ForwardingPlayer`: next/previous move by sentence). `ReadAlong` connects a `MediaController` on first play and calls `ReadAlongService.end()` on release. The follow loop now keeps running while paused, so play from the notification still moves the mark.
- `widget/ContinueWidget.kt`: `BigWidget` (3×2, `layout/widget_big.xml`) adds the author and today's minutes against the daily goal.
- `ui/reader/Lookup.kt`: "Define"/"Translate" in the selection bar open `LookupHost` (in `BambookRoot`) instead of leaving the app. Translation: ML Kit on-device (en↔ar, language file ~30 MB downloaded once). Meaning: en.wiktionary REST definitions (English text), Arabic tries without diacritics and prefixes. Almaany / Google Translate stay as buttons.
- `formats/TxtChapters.kt`: headings in TXT books (الباب/الفصل/Part/Chapter, مقدمة/خاتمة…) become chapters and a two-level table. Old TXT books are prepared again (marker file "v2"); their saved place may move.
- Two pages side by side (`ReaderPrefs.spread`, default on) when the WebView is wider than tall and ≥ 600 dp: `column-count:2`, side padding P and gap 2P so one turn is one screen.
- Free books: Arabic Wikisource (`data/WikiSource.kt`, "wikisource:" pseudo addresses handled in `FreeBooks.page`): search API, hits in sub-pages stand for the whole work, magazines left out, EPUB made by ws-export.
- v0.23.1: "Show more" in a catalog skips books already listed (Wikisource repeats a work for its chapters; duplicate LazyColumn keys closed the app).

## v0.24 (design)
- Styles `AURORA` («فجر») and `LOTUS` («لوتس»): `AppStyle.glass` (always dark until v0.26). `theme/Backdrop.kt` draws the picture behind every screen (stars, glows, planet ring / bokeh, waves, flowering branch) in code. `Bam.Page` is transparent in these styles, so full screens use it instead of `Bam.Cream`. `Soft.kt`: `Surface.GLASS` (frosted panel) and `Surface.GLOW` (Aurora orange glowing edge, Lotus teal-violet fill); `Tone.glassLook`. Bottom bar: `LiquidBar` — a glass lens over the chosen tab that can be dragged (it swells, rim turns rainbow, icon under it grows) and snaps to the nearest tab.
- Made-up covers (`MadeCover`, `coverPairs`): title colour, a pattern (stars/circles/diamonds), frame, Kufi title, author. Used by `Cover()` when there is no picture and in the free-books lists. Cover title line height is 1.7× so Arabic dots are not cut by the ellipsis clip.
- Typed greeting (`components/Typed.kt`): once per app run.
- Book page (`ui/library/BookScreen.kt`, route `bookpage/{id}`): cover colour (`rememberCoverColor`, androidx.palette) behind the top, progress, last read, marks/notes/highlights, description, linked audiobook. `NavController.openBook` goes there unless Settings → «ابدأ القراءة مباشرة» (`AppSettings.openDirect`). The player is tinted with the cover colour too.
- Reader: `ChapterTrack` in the menu (chapter ticks, drag/tap to seek, time left in the chapter from the learnt pace `ReaderPrefs.secondsPerPage`); the footer shows time left and percent. Page turns (`AppSettings.turn`): slide, paper (`PageFlip`: a snapshot of the old page swings about the spine), fade (`BamR.fadeTo`), none.
- Library wooden shelves view (`AppSettings.shelves`, `WoodShelf`). `ui/Celebrate.kt`: confetti card when a book is first finished or the daily goal is reached (remembered in "app" prefs `celebrated`, `goalDay`); `streak()` for the 🔥 chip on home. `EmptyArt` drawing in `EmptyState`.
- Quote pictures (`QuoteImage.kt`): designs Classic, Cover behind, Aurora, Lotus, Book page, Ornate frame, Big mark; sizes square, 4:5, 9:16, wide; colours incl. violet/teal and "from the cover"; font, alignment, size; show cover / credit / Pickbook name.
- v0.24.1: speed — the backdrop is still and cached (`drawWithCache` + own layer), the greeting caret stops after typing, made-up covers draw in their own layer, glass panels have no blurred shadow, and every `container.x.observeY()` collected in a composable is wrapped in `remember` (a new Room flow on each recomposition re-ran the query every time). Glass styles' bar is now `CapsuleBar` (coloured capsule that widens with the tab's name); the old lens bar captured a stale `onOpen`, so Home did nothing after opening Audio. Selecting text closes the reader's menu bars so the selection tools are visible.
- v0.24.2: dragging a selection handle past the page edge no longer scrolls the paged WebView to between two pages (a scroll listener snaps back to `R.page` while a selection is open; tested in headless Chrome).

## v0.25
- **Tests before every release:** `app/src/test` (JUnit: formats, shelves, quotes file, reminder times, statistics, book links, catalogs, PDF lines) and `tests/engine.test.js` (the `ENGINE` constant cut out of `WebReader.kt`, run in headless Chrome). `build.yml` runs both first, so nothing is published when one fails. Locally: `node tests/engine.test.js` with puppeteer-core.
- **Notes in place:** `BamR.isNote(a)` decides whether a link is a footnote (epub:type/role, or a short number or sign in the middle of the text), `BamR.noteOf(html,id)` reads its words, `ui/reader/NoteSheet.kt` shows them. No words found (or the target is a heading) → the old jump.
- **Shelves:** `data/Shelves.kt` ("reader" prefs `shelves`, by file name, so the backup carries them; `ShelfList` is the pure part), `ui/library/ShelfDialog.kt`, filter "mine" in the library. Not the wooden view, which is `AppSettings.shelves`.
- **Quotes to a file:** `data/QuotesFile.kt` (Markdown or text), buttons in `QuotesScreen`.
- **Reminder:** `remind/` — `ReminderTime` (pure), `Reminder` (two inexact alarms: a ten-minute window, and one that wakes a sleeping phone up to an hour late), `ReminderReceiver` (boot, update, clock change), `ReminderSection` in Settings. Silent when today's goal is reached; never names a locked book.
- **Icon shortcuts:** `ui/Shortcuts.kt`, targets "continue", "listen", "random" handled in `BambookRoot`.
- **Android Auto:** `PlaybackService` is a `MediaLibraryService`; `playback/CarLibrary.kt` gives the lists, search and "go on". `onGetLibraryRoot` must return a finished future: legacy browsers block the main thread on it. Covers go out as FileProvider links granted to the car app only. Locked books are left out. A sideloaded APK shows in Android Auto only after "Unknown sources" is turned on in its developer settings.
- **PDF text before Android 15:** `PdfText` uses PdfBox-Android (Apache-2.0) to collect the signs, `formats/PdfLines.kt` (pure) puts them in reading order (Arabic from the right, marks, brackets, columns, ActualText from Chrome/Google Docs files). Android 15+ still uses the system.
- Fixed on the way: "next page" links like `?page=2` in OPDS catalogs lost part of the address; opening a book at a chapter could land on its first page if the screen size changed at that moment.
- The glass styles' backdrop is now plain (owner's choice): a dark gradient with one faint light from the top corner. No stars, planet, waves or flowers. The quote pictures keep their own Aurora and Lotus drawings.

## v0.26
- Every look has a day and a night version. App styles: `paletteFor(style, dark)` now has `AuroraDayPalette` and `LotusDayPalette`; `Backdrop`, `glassLook`, `glassy` and `glowing` take `dark`. `Tone.DEEP` panels stay dark by day, so accents on them use `Bam.CoralOnDark`, never `Bam.Coral`.
- Book pages: `ReaderTheme` holds two `PageLook`s (`day`, `night`). `PageMode` (like the app / day / night) picks one; the button is in the reader's top bar and the choice is in the text settings. Someone who read in dusk, night or black before v0.26 keeps a dark page. The PDF night switch is now saved.
- `PageBars(dark)`: the phone's status icons follow the page's colour. `values-night` keeps the start window dark.
- Fixes: last audiobook place saved when the service ends; skipping before the length is known; no more silent wipe of the database when a migration is missing (**always write a migration**); another file with the same name no longer replaces an imported book; a failed cover keeps the old one; the reading-aloud wake lock is let go; PDFs with a password or damaged ones show a message; comics whose cached pages were cleared are unpacked again; a locked book locks again when the app was left; scripts in a book cannot open web pages; the reader survives the loss of the WebView process.
- `LooksTest` checks contrast of every palette and page theme.

## v0.26.1
- EPUB and CBZ are unpacked by `formats/BookZip.kt`, from the list at the end of the zip. `ZipInputStream` stopped with "invalid stored block lengths" at empty folders or files marked as compressed. A damaged part no longer stops the book: a damaged chapter shows a page that says so, and an unfinished download gets a clear message.

## v0.27
- **Languages:** 12, in `AppLang`. Sentences are still written inline in Arabic and English; the other ten are looked up by the English sentence in `assets/i18n/<code>.txt` (`Translations.kt`). A new or changed sentence needs a line in all ten files: `python3 tests/strings.py check` fails the build otherwise. Use `isRtl` for direction and `isAr` only for Arabic wording. The translations were written by Claude and no native speaker has checked them.
- A new install starts in English, in the Soft style, following the phone's light or dark mode. An app that was already in use keeps its language.
- **First run:** six pages in `WelcomeScreen` (language, read, listen, keep reading, name, look).
- **About:** `ui/about/`. `Publish.kt` holds the owner's name, e-mail, Play page and policy address. The privacy policy must say what the app really does: change it in `AboutPages.kt`, then run `python3 tools/policy.py` to renew `docs/privacy-policy.html`.
- **Google Play:** target SDK 36 (AGP 8.10.1). Steps, answers and texts are in `docs/play/`. The bundle is built only when the `UPLOAD_*` secrets exist.

## v0.28
- **Paper mode** (personal edition only at first; both editions since v0.28.2): the whole app in grey. `ui/PaperMode.kt` puts a grey layer on the window's root view, and on every menu, sheet and dialog, because each is a window of its own. Found with `WindowInspector` (Android 10+) when the focus moves; before that only the main window turns grey. Buttons: Home's top bar, the lower panel of every reader, and a switch in Settings. Saved as `paper` in the `app` prefs. Pictures that are shared keep their colours.
- **v0.28.1, the drop of ink:** the change to and from grey runs over the screen from the touched button, like the paper key of TCL's phones. `ui/InkSpread.kt`: `InkMap` (plain Kotlin, tested) works out when the ink reaches each cell of a coarse grid; `InkDrawable` lies over the window with a picture of the screen (`PixelCopy`) and shows it through that mask. The grey layer goes on in the frame the ink ends. No show on a new window, or when the phone's animations are off.
- **v0.28.3:** PDF pages stay below the status bar, also while scrolling or zoomed (`PdfReader`: the list sits in a clipped box with `statusBarsPadding`), and the last page ends above the navigation bar.
- **v0.28.4:** the same for the other readers. Books in scroll mode: `html::before` in `css()` is a fixed strip of the page's own paper as high as the status bar, so the WebView stays full size and the paper has no seam. Comics: the pager is below the bar. Page-by-page books already start below it.

## v0.29
- **Home** (`HomeScreen.kt`, the owner's choice from drawings): greeting with two buttons, `BookHero` (covers side by side, the middle one large, over a card with its chapter, time left, progress and "Continue reading"), the last audiobook, then today's goal and the last quote side by side, recent books. Nothing turns by itself any more, so the button never changes under the finger. Five books or more make an endless row.
- **My page** (`ui/me/MeScreen.kt`, `Routes.ME`, fourth tab, «صفحتي»): goal, week, quotes, words, wishes, favourites, random book and paper mode. The type tiles left Home (the Library has the same filters) and free books have a card in the Library.
- **Time left:** `data/Pace.kt` keeps, for each book, the reading time and how much of the book it covered (jumps are left out), and the name of the open chapter. It shows only after five minutes of reading.
- Quotes of locked books are never shown on Home.
- No text in the app is smaller than 12 sp (`bodySmall` and `labelSmall` were 11 and 10).
- **All Arabic is formal (fusha), never dialect** (owner's rule). Counted words: `Strings.books`, `minAr`, `left`.
- **Landscape** (`components/Wide.kt`): `isWide()` puts Home, My page, the player and the first-run pages in two columns; `Centred` (in `BambookRoot`) keeps one-column screens at most 640 dp wide and clear of the camera; the tab bar is at most 480 dp, and stands at the side (`StandingBar`, `BesideBar`) when the window is low (`isLow()`).
- The carousel is drawn by hand in `BookHero`: a `HorizontalPager` with covers wider than its pages did not turn on a swipe.

## v0.30
- **Links** open in every text format and in PDF. `openLink` (`ui/reader/Links.kt`) is the only way out: http, https, mailto and tel. After a link inside the book the phone's back button returns to the place before it (`trail` in both readers).
  - PDF: PdfBox on every phone (`PdfText.links`, files up to 150 MB because it copies the file first). Android 15's own `gotoLinks`/`linkContents` missed links by name and written-out addresses on an Android 16 emulator, so they are only the fallback. `PageLinks` lays touch boxes over the page.
  - Written-out addresses: `BamR.linkify` in the page engine, `WebLinks` in Kotlin for PDF. Keep the two rules in step. The text stays letter for letter the same, so saved places hold.
  - Links to a place in the same file go through `BamApp.go`; left to the WebView they stopped between two pages.
  - Kindle: `formats/mobi/KindleLinks.kt` plants a named place at every byte a link points at (`filepos` in MOBI, `kindle:pos:fid` through the KF8 fragment and skeleton tables). FB2: notes go to `notes.html`, which is not a chapter. The marker file `v3` has old books prepared again.
- **Files opened from another app are guests** (`Book.guest`, database version 7): `BookRepository.openGuest`. `observeAll`/`getAll` leave them out, so no list, widget, statistic or backup shows them. The reader offers «إضافة إلى مكتبتي» (`AddOffer`): over the page for 12 seconds, then with the menu. Adding only clears the flag, so place, bookmarks and notes stay. A guest not opened for 30 days is deleted at the start of the app. The same file already in the library (name and size) opens as the library's book. Several files shared at once are still imported.
- **v0.30.1:** some links hand a file over as "Reportpdf" or without any ending, and the app it was shared to then called it ".bin". `BookFormat.shareName` gives the shared copy the ending of its real format; names that are right already are not touched.
- **v0.30.2:** two pages side by side are parted by a fold (`ui/reader/Spine.kt`), drawn over the WebView in the empty gap between the columns, so text slides under it as a page turns. The footer's two lines stay each under its own page.

## v0.31
- **Quotes on the reader's own photo** (`ui/reader/QuoteImage.kt`, design `PHOTO`): the system photo picker, no permission. The last picture is kept, upright and at most 2400 px, in `filesDir/quote-photo.jpg`. Title and author stand right under the words there, in their colour.
- For every design: the words' colour (`ink`), and a box or a strip behind each line (`Plate`) with its own colour, see-through or solid. "Automatic" picks white or black against the other colour. Without a plate, words on a photo get a soft shadow.
- The picture stays in sight at the top of the sheet while the choices scroll under it (not in a low window).
