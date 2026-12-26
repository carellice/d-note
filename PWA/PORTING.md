# D Note · port to PWA

Checklist of the conversion from the Android app 3.0.0 (Kotlin + Jetpack Compose). Status: `verified` =
compared in the browser with the native app; `done` = written, not compared side by side; `omitted` = Android only.

Native sources: `app/src/main/java/app/dnote/`. Web files: `PWA/web/src/`. 1 dp = 1 px.

## Screens

| Screen | Native file | Web file | Status |
|---|---|---|---|
| Login / registration with invite code (no native counterpart) | | `screens/Login.tsx` | done |
| Guide, 3 animated lessons | Introduction.kt | `screens/Guide.tsx` | verified |
| Home: Detta / Scrivi, filters, search, cards, floating dock, empty states | Home.kt | `screens/Home.tsx` | verified |
| Dictated note | Editor.kt `VoicePage` | `screens/Editor.tsx` | verified |
| Handwritten note: inks, eraser, undo, sheets | Editor.kt `Sketch`, InkPad.kt | `screens/Editor.tsx`, `screens/InkPad.tsx` | verified |
| Settings | Archive.kt `Preferences` | `screens/Settings.tsx` + account | verified |
| Confirm dialog, message, buttons, chips, fields | Components.kt | `components/ui.tsx` | verified |
| Archive of D Note 1.x (`pages.json`) | Archive.kt `Archive`, `LegacyPage` | | omitted |

## Theme and type

The app has one theme, dark (`Theme.kt` → tokens in `styles.css`). Fonts: Bricolage Grotesque (titles),
Inter (text), Caveat (notes), the same files as the app converted to WOFF2.

## Motion

| Animation | Spec | Native file | Web file | Status |
|---|---|---|---|---|
| Page change | note: vertical 7% (back −3%), tween 520 Reveal; others: horizontal 8%, 460 Reveal; fade 300 in, 140 out | MainActivity.kt `turn` | `App.tsx` `Turn` | verified |
| Press scale | spring, .88–.97 by component | Components.kt `press` | `components/ui.tsx` `Press` | done |
| Cascade of the first opening | only within 700 ms | Components.kt `reveal` | `components/ui.tsx` `Reveal` | done |
| Dock | spring(.7, 380), out 220 | Home.kt | `screens/Home.tsx` | done |
| Capture cards: seven bars, 3200 ms loop; pen stroke 1400 ms after 500 | Home.kt `Capture` | `Wave`, `.drawn` | verified |
| Voice halo and level bars | spring, scale 1.04 + level × .2 | Editor.kt | `screens/Editor.tsx` | verified |
| Selected ink | 22 → 30, spring(.42, 380) | Editor.kt | `screens/Editor.tsx` | verified |
| Guide pages | tween 390, illustration 0 → 1 in 2200 ms | Introduction.kt | `screens/Guide.tsx` | verified |
| Background glow and dust | `Random(7)` | Components.kt `Aurora` | `components/Aurora.tsx`, `lib/kotlinRandom.ts` | verified |

## Data

| Native | PWA |
|---|---|
| `notes(id, body, modified)` + `sheets(note, pos, part, data)` | `notes(id, body, modified, sheets, rev)`: the sheets of a note in one column |
| `pack()` / `unpack()`, big endian, points as 16 bits | `shared/notes.ts`, the same bytes (tested) |
| Saving a blank note deletes it | The same; the server keeps a blank row, so every device learns it is gone |
| Inks as saved colors, lighter on screen | `shown()` |
| `sentence()`, date format | `shared/notes.ts` |
| Local database | Server database per account + copy in IndexedDB (`lib/local.ts`), changes sent when the server is there |

`GET /api/state?since=<epoch>.<rev>` answers only the notes changed after that revision; `reset: true` means the
list is all the server has: the first time, or after the server started again from another database. Then phone and
browser join the two sides and send what the server lacks, so an empty server never empties the copies. `POST /api/notes` saves or, when blank, deletes. The last change
to arrive wins.

## Device features

| Native | Web | Status |
|---|---|---|
| Vosk with the Italian model in the APK | vosk-browser 0.0.8 (WebAssembly in a worker), same model, downloaded once from the server | verified in Chrome with synthetic speech |
| AudioRecord 16 kHz | getUserMedia + ScriptProcessor; Vosk resamples | verified in Chrome |
| Landscape while drawing | `screen.orientation.lock` where the browser has it, otherwise a hint to turn the phone | done |
| Share text or drawing | Web Share, otherwise copy / download | done |
| APK updates from GitHub | New build waiting in the service worker, "Installa aggiornamento" | done |
| Back gesture | `lib/back.ts` (history) | done |

## Android app on the server (3.1.0)

| What | File |
|---|---|
| Client, encrypted session, sync | `Server.kt` |
| Notes waiting to be sent (`pending`, database version 2), merge on first connection | `Notebook.kt` |
| Settings screen "Il tuo server" | `ServerScreen.kt` |
| Tests | `androidTest/StorageTest.kt` |

- A save and its row in `pending` are one transaction: a change is never forgotten, even if the app is killed.
- First connection (`reset`): both sides are joined, the most recent version of a note stays, the phone's own notes are sent.
- `pending` is cleared only if the note has not changed since it was read for sending.
