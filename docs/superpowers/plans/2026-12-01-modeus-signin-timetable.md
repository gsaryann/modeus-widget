# Modeus Sign-in and Timetable — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a personal Android app and home-screen widget that securely signs into the user's UTMN Modeus account, loads their timetable, and serves cached schedule data offline.

**Architecture:** First verify the current official authentication and timetable contract without collecting credentials. If the official flow supports a safe app integration, isolate authentication, API transport, timetable domain logic, Room cache, background refresh, and Glance presentation behind small interfaces. If the technical gate fails, stop and return with the verified limitation and supported alternatives; do not bypass SSO controls.

**Tech Stack:** Kotlin, Android SDK 36, minSdk 26, JDK 17, JUnit 4.13.2; AndroidX components (Room, WorkManager, Jetpack Glance, lifecycle/coroutines) only after compatible stable versions are selected and pinned.

**Spec:** `docs/superpowers/specs/2026-12-01-modeus-auth-timetable-design.md`

## Global Constraints

- Use Kotlin and JDK 17; preserve the existing Android Gradle Plugin 8.13.0 and Kotlin 2.3.0 unless compatibility testing proves a change is required.
- Preserve minSdk 26, compileSdk 36, and targetSdk 36 unless an AndroidX dependency requires a documented adjustment.
- Timetable display and current/next calculations use `Asia/Yekaterinburg`.
- Never request, read, store, log, or transmit the user's password outside the official identity-provider page.
- Never bypass MFA, CAPTCHA, SSO, certificate validation, or identity-provider restrictions.
- Never commit tokens, cookies, user IDs, private API payloads, or credentials.
- No backend for MVP unless live investigation proves it objectively necessary and the user approves the change.
- Do not assume the archived amodeus-api flow or schema matches the live Modeus service.
- Keep `main` untouched; work only on `feature/android-skeleton-ci` or a dedicated child feature branch after confirming its current head.

## Review Focus

- **Expired or revoked session:** background refresh must transition to sign-in-required without repeated credential prompts or crashes.
- **Malformed or incomplete event payload:** invalid timestamps and missing optional room/teacher values must not crash parsing or corrupt the cache.
- **Timezone and daylight-boundary behavior:** events must be compared as instants and rendered in `Asia/Yekaterinburg`, including midnight boundaries.
- **No network / transient server failure:** cached data must remain visible and last-sync metadata must not be advanced on failed refresh.
- **Untrusted redirect or navigation host:** authentication must stop on unexpected hosts and must never leak session material to them.

---

### Task 1: Verify the live Modeus integration gate

**Files:**
- Create: `docs/research/2026-12-01-live-modeus-contract.md`
- Reference: `docs/superpowers/specs/2026-12-01-modeus-auth-timetable-design.md`

**Interfaces:**
- Produces: a written go/no-go decision covering current public app config, official identity-provider hosts, supported interactive sign-in method, redirect/callback behavior, session artifact type, current timetable endpoint, request parameters, and a redacted response schema.
- No password, private cookie, token, personal timetable event, or user identifier may appear in the report.

- [ ] **Step 1: Inspect only public, unauthenticated service configuration**
  - Record the current config URL, relevant auth host names, and publicly exposed endpoint metadata.
  - Do not infer the live contract from the archived project.
- [ ] **Step 2: Verify identity-provider policy and supported client flow**
  - Confirm whether the selected sign-in surface is allowed. If embedded user-agents are rejected or prohibited, mark the selected approach NO-GO; do not disguise the client or automate the login.
  - Do not submit credentials or complete a login on the user's behalf.
- [ ] **Step 3: Define a safe user-assisted validation procedure**
  - If the public evidence is insufficient, document the exact manual validation the user must perform on their own device, including what non-secret success/failure observations to report.
  - Do not ask the user to send credentials, cookies, authorization headers, tokens, or unredacted HAR files.
- [ ] **Step 4: Document the observed API contract**
  - Only document endpoint and schema details that are actually verified. Mark unknown fields explicitly; use redacted synthetic examples.
- [ ] **Step 5: Record GO / NO-GO**
  - GO only if the official flow returns a safely usable session to the app and the timetable endpoint can be called for the authenticated user without bypasses.
  - If NO-GO, stop implementation after committing the report and present supported alternatives for user approval.
- [ ] **Step 6: Commit the research report**
  - `git add docs/research/2026-12-01-live-modeus-contract.md && git commit -m "docs: verify live Modeus integration contract"`

### Task 2: Add timetable domain model and time selection

**Files:**
- Create: `app/src/main/java/org/gsaryann/modeuswidget/timetable/TimetableEvent.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/timetable/TimetableSelection.kt`
- Create: `app/src/test/java/org/gsaryann/modeuswidget/timetable/TimetableSelectionTest.kt`

**Interfaces:**
- `data class TimetableEvent(id: String, title: String, start: Instant, end: Instant, room: String?, teacher: String?, eventType: String?)`
- `data class TimetableSelection(current: TimetableEvent?, next: TimetableEvent?)`
- `fun selectCurrentAndNext(events: List<TimetableEvent>, now: Instant): TimetableSelection`
- Event instants are timezone-independent; formatting belongs in the presentation layer.

- [ ] **Step 1: Write failing tests**
  - `selectsCurrentAndNextWhenOneEventIsInProgress`: current is the event where `start <= now < end`; next is the earliest later event.
  - `selectsNextWhenNoEventIsInProgress`: current is null and next is the earliest event with `start > now`.
  - `returnsEmptySelectionWhenNoUpcomingEventsExist`: both values are null.
  - `sortsUnorderedEventsByStartInstant`: input order does not affect selection.
  - `handlesAdjacentEventsAtExactBoundary`: at the first event's end instant, it is no longer current and the adjacent event is current.
  - `ignoresEventsWithNonPositiveDuration`: events with `end <= start` are excluded.
- [ ] **Step 2: Run the targeted tests and verify RED**
  - Run: `./gradlew :app:testDebugUnitTest --tests "org.gsaryann.modeuswidget.timetable.TimetableSelectionTest"`
  - Expected: FAIL because the model and selector are not implemented.
- [ ] **Step 3: Implement the model and pure selector**
  - Keep selection deterministic and free of Android dependencies.
- [ ] **Step 4: Run targeted tests and verify GREEN**
  - Run the same command; expected: all tests pass.
- [ ] **Step 5: Commit**
  - `git add app/src/main/java/org/gsaryann/modeuswidget/timetable app/src/test/java/org/gsaryann/modeuswidget/timetable && git commit -m "feat: add timetable domain and selection"`

### Task 3: Implement verified authentication and API boundary

**Files:**
- Create: `app/src/main/java/org/gsaryann/modeuswidget/auth/ModeusAuthCoordinator.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/auth/ModeusSession.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/data/ModeusApiClient.kt`
- Create: `app/src/test/java/org/gsaryann/modeuswidget/auth/ModeusAuthStateTest.kt`
- Create: `app/src/test/java/org/gsaryann/modeuswidget/data/ModeusApiContractTest.kt`
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/AndroidManifest.xml`

**Interfaces:**
- `sealed interface AuthState` with `SignedOut`, `SigningIn`, `SignedIn`, and `SignInRequired(reason)`.
- `interface ModeusAuthCoordinator` exposes current auth state, starts the verified official sign-in flow, returns the minimum session representation, and signs out.
- `interface ModeusApiClient` exposes `suspend fun fetchEvents(from: Instant, to: Instant): List<TimetableEvent>`.
- Concrete redirect validation, token/session representation, endpoint path, request body, and response parser must be derived exclusively from Task 1's GO report. Do not invent them in advance.

- [ ] **Step 1: Confirm Task 1 is GO**
  - If Task 1 is NO-GO or incomplete, do not implement this task.
- [ ] **Step 2: Write failing auth-state and API contract tests**
  - `signOutClearsAuthenticatedState`
  - `expiredSessionTransitionsToSignInRequired`
  - `rejectsRedirectFromUnapprovedHost`
  - `mapsVerifiedEventResponseToDomainEvents`
  - `rejectsMalformedEventWithoutCrashing`
  - `doesNotIncludeSessionMaterialInErrorMessages`
- [ ] **Step 3: Run targeted tests and verify RED**
  - Run: `./gradlew :app:testDebugUnitTest --tests "org.gsaryann.modeuswidget.auth.ModeusAuthStateTest" --tests "org.gsaryann.modeuswidget.data.ModeusApiContractTest"`
- [ ] **Step 4: Add only the required pinned AndroidX/network dependencies**
  - Select stable versions compatible with the repository's Gradle, Kotlin, compileSdk, and minSdk settings; document the selected versions in the build file.
- [ ] **Step 5: Implement the verified sign-in boundary and API client**
  - Enforce an explicit official-host allowlist; do not read form fields, inject JavaScript, or log redirects, headers, cookies, tokens, or private response bodies.
  - Use HTTPS and platform certificate validation. Do not disable hostname or certificate checks.
  - Keep parsing isolated from transport and use synthetic fixtures only.
- [ ] **Step 6: Run targeted tests and verify GREEN**
  - Run the Task 3 test command and `./gradlew :app:assembleDebug`.
- [ ] **Step 7: Commit**
  - `git add app/build.gradle.kts app/src/main/AndroidManifest.xml app/src/main/java/org/gsaryann/modeuswidget/auth app/src/main/java/org/gsaryann/modeuswidget/data app/src/test && git commit -m "feat: add verified Modeus auth and API client"`

### Task 4: Add encrypted session storage and Room timetable cache

**Files:**
- Create: `app/src/main/java/org/gsaryann/modeuswidget/auth/EncryptedSessionStore.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/data/TimetableEntity.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/data/TimetableDao.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/data/ModeusDatabase.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/data/TimetableRepository.kt`
- Create: `app/src/test/java/org/gsaryann/modeuswidget/data/TimetableRepositoryTest.kt`
- Modify: `app/build.gradle.kts`

**Interfaces:**
- `interface SessionStore`: `read(): ModeusSession?`, `write(session: ModeusSession)`, `clear()`.
- `interface TimetableRepository`: `observeEvents(from: Instant, to: Instant)`, `refresh(from: Instant, to: Instant)`, `lastSuccessfulSync()`.
- Persist only the minimum session artifact approved by Task 1; if safe encrypted persistence is not possible, keep session in memory and require sign-in again.

- [ ] **Step 1: Write failing repository tests**
  - `refreshPersistsEventsAndSyncTimestampOnSuccess`
  - `refreshFailureKeepsPreviouslyCachedEvents`
  - `failedRefreshDoesNotAdvanceLastSync`
  - `signOutClearsSessionStore`
  - `sessionStoreRoundTripsOnlyApprovedSessionMaterial`
- [ ] **Step 2: Run tests and verify RED**
  - Run: `./gradlew :app:testDebugUnitTest --tests "org.gsaryann.modeuswidget.data.TimetableRepositoryTest"`
- [ ] **Step 3: Implement Room schema and DAO**
  - Store event ID, title, start/end epoch millis, optional room/teacher/type, and last successful sync metadata.
  - Add deterministic ordering and bounded date-range retention.
- [ ] **Step 4: Implement encrypted session storage**
  - Use Android Keystore-backed encryption; never store the password or raw login form values.
  - Add tests for clearing and error behavior; do not assert or print actual secret values.
- [ ] **Step 5: Implement repository refresh semantics**
  - Replace/update cached rows and sync metadata only after a fully successful parse and fetch.
  - Preserve the last known good cache on network, authorization, or parsing failure.
- [ ] **Step 6: Run tests and verify GREEN**
  - Run the Task 4 test command and `./gradlew :app:assembleDebug`.
- [ ] **Step 7: Commit**
  - `git add app/build.gradle.kts app/src/main/java/org/gsaryann/modeuswidget/auth app/src/main/java/org/gsaryann/modeuswidget/data app/src/test && git commit -m "feat: cache timetable and protect session"`

### Task 5: Add background refresh and Android schedule screen

**Files:**
- Create: `app/src/main/java/org/gsaryann/modeuswidget/refresh/TimetableRefreshWorker.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/refresh/RefreshScheduler.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/ui/ScheduleViewModel.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/ui/ScheduleScreen.kt`
- Create: `app/src/test/java/org/gsaryann/modeuswidget/refresh/RefreshPolicyTest.kt`
- Modify: `app/src/main/java/org/gsaryann/modeuswidget/MainActivity.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/build.gradle.kts`

**Interfaces:**
- `class TimetableRefreshWorker(...): CoroutineWorker` delegates to `TimetableRepository.refresh`.
- `interface RefreshScheduler` exposes `schedulePeriodicRefresh()` and `requestImmediateRefresh()`.
- `ScheduleViewModel` exposes observable auth state, events, current/next selection, loading/error state, and last successful sync.

- [ ] **Step 1: Write failing refresh-policy tests**
  - `doesNotRefreshWhenSignedOut`
  - `authorizationFailureRequestsInteractiveSignIn`
  - `transientFailurePreservesCachedSchedule`
- [ ] **Step 2: Run tests and verify RED**
  - Run: `./gradlew :app:testDebugUnitTest --tests "org.gsaryann.modeuswidget.refresh.RefreshPolicyTest"`
- [ ] **Step 3: Implement WorkManager scheduling**
  - Use unique periodic work with network connectivity constraint and Android's minimum periodic interval; add a one-time refresh when the app opens or user taps refresh.
  - Background work must never open a login page or repeatedly prompt for credentials.
- [ ] **Step 4: Implement schedule presentation**
  - Show current/next lesson, full daily list, room, teacher, loading, logged-out, empty, offline, error, and last-updated states.
  - Format event instants using `ZoneId.of("Asia/Yekaterinburg")`.
- [ ] **Step 5: Run tests and assemble**
  - Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`.
- [ ] **Step 6: Commit**
  - `git add app/src/main app/src/test app/build.gradle.kts app/src/main/AndroidManifest.xml && git commit -m "feat: add schedule screen and background refresh"`

### Task 6: Add Jetpack Glance home-screen widget

**Files:**
- Create: `app/src/main/java/org/gsaryann/modeuswidget/widget/ModeusWidget.kt`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/widget/ModeusWidgetReceiver.kt`
- Create: `app/src/main/res/xml/modeus_widget_info.xml`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/build.gradle.kts`
- Create: `app/src/test/java/org/gsaryann/modeuswidget/widget/WidgetContentTest.kt`

**Interfaces:**
- Glance widget reads the repository's cached timetable and never performs authentication or direct network requests.
- Widget states: signed out, current lesson, next lesson, no more lessons today, and last sync/offline indicator.

- [ ] **Step 1: Write failing widget-content tests**
  - `showsSignInPromptWhenSignedOut`
  - `showsCurrentAndNextLessonFromCachedData`
  - `showsNoMoreLessonsWhenDayIsComplete`
  - `showsLastSyncWhenOffline`
- [ ] **Step 2: Run tests and verify RED**
  - Run: `./gradlew :app:testDebugUnitTest --tests "org.gsaryann.modeuswidget.widget.WidgetContentTest"`
- [ ] **Step 3: Implement Glance widget and receiver**
  - Use a small pure widget-state mapper so content can be unit-tested without rendering Android UI.
  - Add the Glance receiver/provider metadata and manifest registration.
- [ ] **Step 4: Run tests and assemble**
  - Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`.
- [ ] **Step 5: Commit**
  - `git add app/src/main app/src/test app/build.gradle.kts && git commit -m "feat: add Modeus home screen widget"`

### Task 7: End-to-end verification, security review, and handoff

**Files:**
- Modify: `README.md`
- Create: `docs/testing/modeus-device-validation.md`
- Review: all changed authentication, networking, persistence, refresh, and widget files.

- [ ] **Step 1: Run complete CI-equivalent verification**
  - Run: `./gradlew clean :app:testDebugUnitTest :app:assembleDebug`.
  - Expected: all unit tests pass and debug APK assembles successfully.
- [ ] **Step 2: Perform manual device validation with the user**
  - User completes official sign-in on their own device.
  - Verify today's schedule, current/next lesson, room/teacher display, manual refresh, offline cache, session expiry, sign-out, and widget update.
  - Ask only for non-secret observations and redacted screenshots if needed.
- [ ] **Step 3: Perform security review**
  - Search the diff and logs for password fields, token/cookie/header logging, private response fixtures, broad redirect acceptance, disabled TLS validation, and unexpected host navigation.
  - Confirm sign-out clears session material and that background work never opens an authentication prompt.
- [ ] **Step 4: Update README and validation report**
  - Document setup, permissions, widget installation, known Modeus limitations, and exact tests actually run.
- [ ] **Step 5: Commit**
  - `git add README.md docs/testing/modeus-device-validation.md && git commit -m "docs: add Modeus setup and device validation"`
- [ ] **Step 6: Request whole-branch code review**
  - Review all commits against the design and this plan; fix findings in separate commits.
  - Do not merge into `main` without explicit user approval.
