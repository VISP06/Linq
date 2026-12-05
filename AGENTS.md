# AGENTS.md: Rules for the coding agent (Linq)

You are building **Linq**, a Kotlin Multiplatform (Android + Windows desktop) local-Wi-Fi clipboard/file bridge.
`PRD.md` is the roadmap and source of truth. This file defines how you work.

## 0. Prime directives
1. **Read `PRD.md`, `AGENTS.md` and `PROGRESS.md` at the start of every task.**
2. **Work on exactly one milestone at a time**, the one the user names (or the first unfinished one in `PROGRESS.md`). Never start the next milestone on your own.
3. **Stay in scope.** Do not add features, screens, or dependencies that the current milestone does not call for.
4. **Prove it works.** A milestone is done only when its Definition of Done is met and the verification commands below pass. Never claim success without running them.
5. If the PRD is ambiguous or contradicts reality, **choose the simplest option consistent with the PRD**, write the decision in `PROGRESS.md` -> "Decisions", and continue. Do not stop to ask unless blocked by something only the human can do (e.g. a physical device).

## 1. Environment
- Host OS: **Windows**. Use `gradlew.bat` (PowerShell: `.\gradlew.bat`). Use PowerShell-compatible commands only. No bash-isms.
- The human tests Android on an **emulator only**. Do not write code that assumes a physical device, USB, or adb port-forwarding. The emulator reaches the host at `10.0.2.2`.
- The IDE is Android Studio; Gradle sync may be slow. Be patient, and do not kill Gradle daemons without a reason.

## 2. Hard guardrails (never do these)
- **No destructive commands outside the project directory.** Never delete, move or modify files outside `C:\Users\Vishruth\Desktop\Linq`.
- **Never** run `git push`, `git reset --hard`, `git clean -fdx`, force-anything, or rewrite history. Local `git add` + `git commit` is allowed and required at the end of each milestone (message: `M<N>: <short summary>`).
- Do **not** edit `local.properties`, `.idea/`, `.gradle/`, `build/` outputs, or the Gradle wrapper files.
- Do **not** change the Kotlin, AGP, Gradle or Compose Multiplatform versions unless the build is broken without it. If you must, explain in `PROGRESS.md`. Never downgrade.
- Do **not** restructure or rename modules (`:shared`, `:androidApp`, `:desktopApp`) or the root package `com.vishruth.linq`.
- Do **not** launch long-running or interactive processes in the foreground (the desktop app, an emulator, `gradlew run`, servers) because they will hang your session. Verify via build/test tasks. If you need a manual check, tell the human exactly how to run it.
- Do **not** install global tools or system software, or change Windows settings, registry, firewall rules or startup entries **during development**. (The autostart feature in M12 writes only to the current user's Startup folder/`HKCU` when the user toggles it in the app, and tests must not touch the real registry or folders: use an injectable abstraction.)
- Do **not** add cloud/analytics/telemetry SDKs (Firebase, Supabase, Crashlytics, Sentry, etc.) or anything that needs internet at runtime.
- Do **not** commit secrets, tokens, keystores or `local.properties`.
- Do **not** hardcode IPs, tokens, PINs or ports in code except the documented defaults (port `48721`, emulator hint `10.0.2.2`) as named constants.

## 3. Verification commands (run what applies; all must pass before finishing)
```powershell
.\gradlew.bat :shared:jvmTest
.\gradlew.bat :shared:allTests          # when Android host tests exist
.\gradlew.bat :desktopApp:build
.\gradlew.bat :androidApp:assembleDebug
```
- If a task name differs in this project, discover it with `.\gradlew.bat tasks --all` and record the correct one in `PROGRESS.md`.
- Fix compiler warnings that you introduce. Do not suppress warnings or lint to make things pass.
- Never delete or weaken a failing test to get green. Fix the code or explain in `PROGRESS.md` why the test was wrong.

## 4. Architecture rules
- **Maximize `commonMain`.** Platform code goes in `androidMain`/`jvmMain` only when it needs platform APIs, behind `expect/actual` or an interface injected from the app shell.
- `jvmMain` contains the **Ktor server and desktop-only features** (clipboard watcher, tray helpers, JmDNS, autostart). Android never depends on server code.
- Layers: `ui` -> `ViewModel` -> `repository/SyncEngine` -> `data/net`. UI never touches Room, Ktor or files directly.
- Use **coroutines + Flow/StateFlow**. No `GlobalScope`. No blocking I/O on the main thread. Inject dispatchers. Cancel scopes properly.
- ViewModels expose immutable UI state (`data class` / sealed interface) + a single event/intent entry point.
- Network DTOs are separate from DB entities and domain models. Map explicitly.
- Prefer small, testable classes with injected dependencies (constructor injection, manual wiring). Provide fakes for the clock, file store and network in tests.
- Use a `Clock` abstraction for all time logic (rollover/cleanup must be testable).
- Large files are **streamed** (never loaded fully into memory). Writes are atomic (temp file then move).

## 5. Security rules (non-negotiable)
- Pairing via a 6-digit PIN (`SecureRandom`, 2-minute expiry, single use, 5 attempts then 60 s lockout). Issue a 256-bit random bearer token. Store only the **hash** of tokens on the server.
- Compare secrets with a **constant-time** comparison.
- Reject requests from non-private IPs. Enforce size limits (text 1 MB, files 25 MB) **on the server too**.
- Sanitize every incoming file name (no path separators, `..`, reserved Windows names, control characters; limit length) and resolve paths against the storage root to prevent traversal.
- **Never log** tokens, PINs, or clipboard contents. Log IDs, types, sizes and states only.

## 6. Code style
- Idiomatic Kotlin, official style (`kotlin.code.style=official`). 4-space indent, no wildcard imports, no `!!` (use safe calls, `requireNotNull` with a message, or sealed results).
- Small files, one main class per file, names match content. KDoc only on public APIs that are not obvious.
- No dead code, no commented-out code, no TODOs without a milestone reference (`// TODO(M9): ...`).
- UI: Material 3 only, theme tokens (no hard-coded colors/sizes in composables beyond spacing constants), previews for new components where supported. All user-facing strings in one place (Compose resources `strings.xml` or a `Strings` object) so they are easy to change.
- Compose: hoist state, stable parameters, `LazyColumn` with stable `key = item.id`, no heavy work in composition.
- Every public repository/engine/server route gets at least one test.

## 7. Dependencies
- Use the stack in PRD section 4. Add dependencies via the **version catalog** (`gradle/libs.versions.toml`), never as hard-coded strings in build files.
- Check the latest **stable** version compatible with the project's Kotlin/AGP. No alpha/beta/RC unless a library (e.g. Room KMP) only works that way. Record the reason in `PROGRESS.md`.
- Anything not in the PRD stack needs a one-line justification in `PROGRESS.md` -> "Decisions".

## 8. Android specifics
- Min SDK as set by the template. Target the latest stable SDK the template uses.
- Foreground service type, permissions and manifest entries must follow the **current** Android docs. Declare only the permissions you use. Handle runtime permission denial gracefully (`POST_NOTIFICATIONS`).
- Share-target activity must be fast and UI-light. Copy shared content off the main thread. Persist first, sync after.
- Share/open files with `FileProvider`. Never expose `file://` URIs.
- Do not read the clipboard in the background (blocked on Android 10+), and the phone side only uses the Share menu and in-app input.

## 9. Desktop (Windows) specifics
- Data directory: `%APPDATA%\Linq` (db, files, logs). Never write into the install dir.
- The server binds `0.0.0.0` on the configured port, but the private-IP filter applies.
- Clipboard watcher must avoid feedback loops (ignore changes that Linq itself wrote; compare content hash).
- Single instance: a second launch should focus the existing window and exit.

## 10. Working loop for each milestone
1. Read `PRD.md` (the milestone + referenced sections), `AGENTS.md`, `PROGRESS.md`.
2. Write a brief plan (5-10 bullets) at the top of your response, then implement.
3. Implement in small, compiling steps. Run the relevant tests as you go.
4. Run **all** verification commands from section 3.
5. Update `PROGRESS.md`:
   - Milestone status (`[x]` done / `[ ]` not done), date.
   - **Decisions** made and why.
   - **Manual checks for the human** (exact steps to run the desktop app + emulator and what to look for).
   - **Known issues / follow-ups** (with milestone references).
6. `git add -A` then `git commit -m "M<N>: <summary>"`.
7. **Stop.** Summarize what changed and what the human should test. Do not continue to the next milestone.

## 11. `PROGRESS.md` template (create in M0 if missing)
```markdown
# Progress

## Milestones
- [ ] M0 Foundation
- [ ] M1 Data layer
- [ ] M2 Feed UI with local data
- [ ] M3 Desktop server + pairing backend
- [ ] M4 Android pairing + connection
- [ ] M5 Text/link sync E2E
- [ ] M6 Share menu + background service
- [ ] M7 Desktop clipboard + tray
- [ ] M8 Images/screenshots
- [ ] M9 Files/PDFs
- [ ] M10 mDNS discovery + resilience
- [ ] M11 History + rollover + cleanup
- [ ] M12 Autostart, settings, QR
- [ ] M13 Hardening
- [ ] M14 Packaging/release

## Verified commands
(record the exact working Gradle tasks here)

## Decisions
(date, decision, reason)

## Manual checks for the human
(per milestone)

## Known issues
(per milestone)
```

## 12. When blocked
If something needs the human (a physical device, a Windows permission prompt, a missing SDK component, a decision that changes the PRD), **stop, write the blocker in `PROGRESS.md` -> Known issues, finish everything you can without it, and tell the human exactly what you need.** Do not work around guardrails to keep going.
