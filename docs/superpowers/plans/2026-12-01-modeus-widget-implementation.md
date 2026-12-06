# Modeus Android Integration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a personal Android app that authenticates the user against UTMN Modeus, fetches their own timetable, caches it locally, and displays the current/next class in the app and home-screen widget.

**Architecture:** Keep the implementation entirely on-device. A dedicated authentication client performs the observed Modeus/ADFS form flow directly against official HTTPS hosts, keeps the password only in memory for the login attempt, and stores only the minimum session material encrypted with an Android Keystore-backed key. A timetable repository fetches the authenticated user's events, normalizes them into a timezone-aware domain model, stores a bounded cache, and exposes it to the app and Glance widget. If the live service requires MFA/CAPTCHA or rejects this client flow, stop at that gate and report the limitation; do not bypass the challenge or weaken transport security.

**Tech Stack:** Kotlin, Android SDK 36, JDK 17, OkHttp, kotlinx serialization or org.json (choose the dependency already present/least invasive), Android Keystore AES-GCM, Room, WorkManager, Jetpack Glance, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-01-modeus-auth-timetable-design.md`

## Global Constraints

- Personal-use app; no hosted backend or public multi-user API.
- Never store the Modeus password; hold it only in memory for the active login attempt and clear references immediately after.
- Never log passwords, tokens, cookies, authorization headers, full redirect URLs, or private timetable payloads.
- Use HTTPS and normal certificate validation; never disable TLS checks.
- Do not bypass MFA, CAPTCHA, SSO controls, or access restrictions; stop and report if they appear or the flow is rejected.
- Store only minimum session material, encrypted with an Android Keystore-backed key.
- Restrict requests to the observed official Modeus/UTMN hosts.
- Request only the authenticated user's timetable.
- Use `Asia/Yekaterinburg` for schedule calculations and display.
- Do not commit real credentials, session material, user IDs, or personal timetable responses.

## Review Focus

- Login fails or upstream changes the ADFS form fields: show a safe actionable error without logging request/response secrets.
- MFA/CAPTCHA is required: stop without attempting to automate or circumvent it.
- Expired or malformed session: transition to signed-out state and require manual sign-in; no background login loop.
- Empty, malformed, duplicate, or overlapping events: parse safely and select current/next class deterministically.
- Events near midnight or DST/time-zone boundaries: preserve instants and render in `Asia/Yekaterinburg`.

---

### Task 1: Timetable domain model and selection logic

**Files:**
- Create: `app/src/main/java/org/gsaryann/modeuswidget/domain/TimetableEvent.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/domain/TimetableSelector.kt`
- Test: `app/src/test/java/org/gsaryann/modeuswidget/domain/TimetableSelectorTest.kt`

**Interfaces:**
- Produces `TimetableEvent(id: String, title: String, startsAt: Instant, endsAt: Instant, room: String?, teacher: String?)`.
- Produces `TimetableSelector.currentOrNext(events: List<TimetableEvent>, now: Instant): TimetableEvent?` and `TimetableSelector.today(events: List<TimetableEvent>, now: Instant, zone: ZoneId = ZoneId.of("Asia/Yekaterinburg")): List<TimetableEvent>`.

- [ ] **Step 1: Write failing tests** for no events, upcoming event, event in progress, exact end boundary, overlapping events, and local-day filtering in Asia/Yekaterinburg.
- [ ] **Step 2: Run the focused tests** and verify they fail because the domain types/functions do not exist.
- [ ] **Step 3: Implement the immutable event model and deterministic selector** using Instants; sort by start then end then ID.
- [ ] **Step 4: Run focused tests** and verify all pass.
- [ ] **Step 5: Commit** as `feat: add timetable domain and selection`.

### Task 2: Modeus event response parser

**Files:**
- Create: `app/src/main/java/org/gsaryann/modeuswidget/data/ModeusScheduleParser.kt`
- Test: `app/src/test/java/org/gsaryann/modeuswidget/data/ModeusScheduleParserTest.kt`
- Create: `app/src/test/resources/fixtures/modeus-events-minimal.json` (synthetic fixture only)

**Interfaces:**
- Produces `ModeusScheduleParser.parse(json: String): List<TimetableEvent>`.
- Parser accepts the event structure observed in the reference implementation but tolerates missing optional room/teacher fields and rejects invalid time ranges.

- [ ] **Step 1: Write failing parser tests** for a valid synthetic event, missing optional fields, missing ID/title, invalid timestamps, end-before-start, and empty event list.
- [ ] **Step 2: Run focused tests** and verify they fail.
- [ ] **Step 3: Implement parser** with explicit field validation and no logging of payloads.
- [ ] **Step 4: Run parser tests** and verify they pass.
- [ ] **Step 5: Commit** as `feat: parse Modeus timetable events`.

### Task 3: Secure on-device session storage

**Files:**
- Create: `app/src/main/java/org/gsaryann/modeuswidget/auth/SessionStore.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/auth/EncryptedSessionStore.kt`
- Test: `app/src/test/java/org/gsaryann/modeuswidget/auth/SessionStoreContractTest.kt`

**Interfaces:**
- `SessionStore.read(): SessionMaterial?`
- `SessionStore.write(session: SessionMaterial)`
- `SessionStore.clear()`
- `SessionMaterial(idToken: String, commonAuthId: String?, expiresAt: Instant?)`
- Android Keystore implementation uses AES/GCM/NoPadding and stores only ciphertext/IV in app-private preferences.

- [ ] **Step 1: Write contract tests** for absent, saved, replaced, and cleared session states using an in-memory fake.
- [ ] **Step 2: Run focused tests** and verify failure.
- [ ] **Step 3: Implement the Android Keystore-backed store**; never expose token values in logs or UI.
- [ ] **Step 4: Run unit tests and add an Android instrumentation/manual verification checklist** for encryption/decryption and key invalidation.
- [ ] **Step 5: Commit** as `feat: store Modeus session securely`.

### Task 4: Modeus authentication client

**Files:**
- Create: `app/src/main/java/org/gsaryann/modeuswidget/auth/ModeusAuthClient.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/auth/AuthResult.kt`
- Test: `app/src/test/java/org/gsaryann/modeuswidget/auth/ModeusAuthClientTest.kt`
- Modify: `app/build.gradle.kts` (OkHttp dependency only if needed)

**Interfaces:**
- `ModeusAuthClient.login(username: String, password: CharArray): AuthResult`
- `ModeusAuthClient.restoreSession(): SessionState`
- `ModeusAuthClient.signOut()`
- `AuthResult.Success(session: SessionMaterial)`, `AuthResult.InvalidCredentials`, `AuthResult.InteractionRequired(reason)`, `AuthResult.NetworkError`, `AuthResult.UpstreamChanged`.

- [ ] **Step 1: Write tests** using MockWebServer for redirect parsing, ADFS form field encoding, official-host allowlist, missing token, invalid credentials, MFA/CAPTCHA/interstitial detection, and unexpected redirect host.
- [ ] **Step 2: Run tests** and verify they fail.
- [ ] **Step 3: Implement the observed ADFS/SAML exchange** against official HTTPS hosts only, with per-attempt random state/nonce where the upstream protocol permits; do not hardcode reusable authentication state. Do not follow or submit to an unapproved host.
- [ ] **Step 4: Verify tests** and ensure request/response logging is disabled/redacted for auth traffic.
- [ ] **Step 5: Commit** as `feat: add on-device Modeus authentication`.

**Manual gate:** User completes a login attempt locally on their own device. Do not request credentials or tokens in chat. If MFA/CAPTCHA or a policy rejection appears, stop and document it; do not automate the challenge or seek a workaround.

### Task 5: Authenticated timetable API and repository

**Files:**
- Create: `app/src/main/java/org/gsaryann/modeuswidget/data/ModeusApiClient.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/data/TimetableRepository.kt`
- Test: `app/src/test/java/org/gsaryann/modeuswidget/data/ModeusApiClientTest.kt`

**Interfaces:**
- `ModeusApiClient.fetchEvents(session: SessionMaterial, from: Instant, to: Instant, personId: String): List<TimetableEvent>`.
- `TimetableRepository.refresh(from: Instant, to: Instant): RefreshResult`.
- Resolve the current user's person ID from the authenticated profile response; do not accept arbitrary person IDs from UI input.

- [ ] **Step 1: Write tests** for profile person-ID extraction, request path/body/time zone, bearer header, 401, 403, timeout, malformed JSON, and valid response using synthetic MockWebServer responses.
- [ ] **Step 2: Run tests** and verify they fail.
- [ ] **Step 3: Implement API client** using the verified calendar events endpoint and parser; avoid requesting unrelated profile/grades data.
- [ ] **Step 4: Run tests** and verify they pass.
- [ ] **Step 5: Commit** as `feat: fetch authenticated Modeus timetable`.

### Task 6: Local cache and background refresh

**Files:**
- Create: `app/src/main/java/org/gsaryann/modeuswidget/data/TimetableDatabase.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/data/TimetableDao.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/data/TimetableEntity.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/sync/TimetableRefreshWorker.kt`
- Modify: `app/build.gradle.kts`

**Interfaces:**
- DAO exposes `observeEvents(from: Instant, to: Instant)`, `replaceRange(from: Instant, to: Instant, events: List<TimetableEvent>)`, and `lastSuccessfulSync(): Instant?`.
- Worker refreshes only when a valid session exists; on 401 it marks sign-in required and exits without retry loops.

- [ ] **Step 1: Add DAO/repository tests** for replace-range, bounded retention, offline reads, and stale-session handling.
- [ ] **Step 2: Run tests** and verify they fail.
- [ ] **Step 3: Implement Room cache and WorkManager refresh** with unique work and network constraints.
- [ ] **Step 4: Run all unit tests** and verify they pass.
- [ ] **Step 5: Commit** as `feat: cache timetable and schedule refresh`.

### Task 7: App UI and Glance widget

**Files:**
- Modify: `app/src/main/java/org/gsaryann/modeuswidget/MainActivity.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/ui/ScheduleScreen.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/widget/TimetableWidget.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/build.gradle.kts`

**Interfaces:**
- UI supports logged-out, signing-in, loading, loaded, offline/stale, expired-session, and error states.
- Widget reads only cached events and displays current/next class plus last-sync state.

- [ ] **Step 1: Add pure UI-state tests** for logged-out, empty schedule, current class, next class, offline cache, and expired session.
- [ ] **Step 2: Implement sign-in form** with password field clearing after the login attempt; never persist or log the password.
- [ ] **Step 3: Implement schedule screen** with manual refresh and sign-out.
- [ ] **Step 4: Implement Glance widget** backed by repository/cache; add widget receiver metadata.
- [ ] **Step 5: Run unit tests and assemble debug APK**; verify app manifest and widget registration.
- [ ] **Step 6: Commit** as `feat: add schedule UI and home widget`.

### Task 8: End-to-end QA and release artifact

**Files:**
- Modify: `.github/workflows/android-ci.yml`
- Modify: `README.md`
- Create: `docs/qa/2026-12-01-modeus-widget-test-checklist.md`

- [ ] **Step 1: Add CI checks** for unit tests, lint, and debug APK assembly.
- [ ] **Step 2: Run CI** and verify green status and APK artifact.
- [ ] **Step 3: Execute device checklist**: first login, wrong password, MFA/CAPTCHA stop behavior, refresh, session expiry, offline cache, midnight boundary, widget update, sign-out and encrypted session clearing.
- [ ] **Step 4: Review diff for secrets, unsafe logs, cleartext storage, and unexpected network hosts.**
- [ ] **Step 5: Commit** as `test: verify personal Modeus widget flow`.

## Completion criteria

- Unit tests and CI pass.
- Debug APK is produced from the implementation branch.
- Local device test confirms the currently supported auth flow and schedule response without exposing secrets.
- No real credentials, tokens, cookies, user IDs, or timetable payloads are committed.
- If the live auth flow cannot be used without bypassing an interactive security challenge, report the blocker instead of claiming integration complete.
