# Modeus sign-in and timetable integration — Design

**Status:** Approved by user for implementation planning (2026-12-01)  
**Date:** 2026-12-01  
**Repository:** `gsaryann/modeus-widget`  
**Target branch:** `feature/android-skeleton-ci`

## Intent

Add a personal, native Android integration that lets the user enter their Modeus credentials into the app for a direct HTTPS authentication request to the official UTMN identity-provider endpoints, then view their own timetable in the app and home-screen widget.

## User-confirmed requirements

- The app opens an authentication window; the user enters credentials directly on the university's sign-in page and completes any MFA/CAPTCHA challenge themselves.
- The app must not ask the user to send credentials to the developer or ChatGPT.
- Do not persist the account password.
- Do not bypass SSO, MFA, CAPTCHA, certificate checks, or access controls.
- Show the user's own timetable: current/next class, start/end time, room, teacher, and daily schedule.
- Cache the timetable locally and show the last successful copy offline.
- Use `Asia/Yekaterinburg` for timetable display and current/next-class calculations.
- Keep the MVP backend-free unless live integration proves that a backend is objectively necessary.

## Existing state and evidence

- The repository currently contains only a minimal Android Activity and a passing status-label unit test; no Modeus client or home-screen widget exists.
- The archived `amodeus-api` project documents the upstream calendar endpoint family `schedule-calendar-v2/api/calendar/events/search` and an OIDC-like login flow. Its README says it is no longer maintained. This is research evidence, not a guarantee that the current Tyumen State University service behaves identically.
- The upstream flow seen in that code returns an `id_token` through a redirect fragment and uses a `commonAuthId` cookie for silent refresh. These details must be revalidated against the live service before relying on them.
- No live account has been used or tested. No current API response schema is assumed.

## Goals

1. Validate the current official sign-in and timetable flow for UTMN Modeus without collecting credentials outside the official page.
2. Implement a secure interactive sign-in experience.
3. Fetch only the signed-in user's timetable.
4. Normalize event data into a small app-owned domain model.
5. Persist a bounded timetable cache and refresh it in the background.
6. Display current/next class and today's schedule in the app and a Jetpack Glance widget.
7. Provide clear logged-out, loading, offline, expired-session, and upstream-error states.

## Non-goals

- Searching for or retrieving other students' timetables.
- Grades, attendance, marks, or unrelated Modeus functions.
- A public multi-user backend or hosted proxy for the MVP.
- Storing the user's Modeus password.
- Circumventing MFA, CAPTCHA, SSO, or Modeus authorization.

## Approaches considered

### A. Native app + official interactive sign-in (selected for feasibility investigation)

Use an Android-controlled sign-in surface restricted to the official Modeus/UTMN identity-provider hosts. The user interacts directly with the official page. The app must not read form fields, inject scripts, or capture passwords. After sign-in, the app may accept only the documented/observed redirect artifacts needed for its own authenticated API calls.

**Trade-off:** A WebView-like embedded user-agent may be rejected by the identity provider and is less preferred by OAuth security guidance than an external browser. Therefore this is a feasibility gate, not permission to weaken security. If the official flow blocks embedded sign-in or cannot safely return the session to the app, stop and present alternatives rather than bypassing the restriction.

### B. External browser / Custom Tabs

Preferable from an OAuth security perspective, but the currently observed Modeus redirect targets the Modeus website rather than an app-owned callback. A secure return path to the app has not been established. Revisit only if official app-link or redirect support is confirmed.

### C. Backend proxy

Not selected for MVP. It adds hosting, account-session custody, operational security, and privacy burden. Consider only if the official supported flow requires it and the user explicitly approves the additional architecture.

## Proposed architecture

- **Authentication:** dedicated `ModeusAuthCoordinator`; official-host allowlist; no password access by app code; no logging of redirect URLs, tokens, cookies, or response bodies containing personal data. Validate the live flow before implementing persistence.
- **Session storage:** if the official flow provides an app-usable session, store only the minimum session material, encrypted with an Android Keystore-backed key. Never store password or raw login form data. If a safe session cannot be established, do not persist or replay it.
- **API client:** dedicated `ModeusApiClient` using HTTPS and the currently verified endpoint/schema. Request only the authenticated user's timetable. No hardcoded tokens or credentials.
- **Domain:** `TimetableEvent` with stable event ID, title, start/end instants, room, teacher, and optional event type. Parse timestamps into instants and render in `Asia/Yekaterinburg`.
- **Persistence:** Room database for bounded local timetable cache and last-sync metadata.
- **Refresh:** WorkManager periodic refresh subject to Android scheduling limits, plus manual refresh when app opens. Handle 401/session expiry by marking the user as needing sign-in; do not loop credential prompts in background.
- **UI/widget:** Jetpack Glance widget reads cached data only; widget refresh is triggered through repository/WorkManager. App UI exposes sign-in, sync state, schedule, and sign-out.

## Security and privacy requirements

- Official identity-provider pages only; validate every navigation host and TLS normally.
- Do not inject JavaScript or inspect username/password fields.
- Never bypass or automate MFA/CAPTCHA.
- Never log passwords, tokens, cookies, authorization headers, full redirect URLs, or private timetable payloads.
- Do not commit real API responses, user IDs, cookies, tokens, or credentials to Git.
- Clear in-memory session state and encrypted stored session material on sign-out.
- Do not disable certificate validation.
- If the live service's terms or technical controls disallow the proposed client flow, stop and ask the user before choosing another method.

## Acceptance criteria

1. User can complete the official sign-in flow without the app reading their password.
2. App obtains an authenticated session only through the supported, currently working flow; no bypasses.
3. App fetches only the current user's events.
4. API errors, expired sessions, empty schedules, and malformed events are handled without crashes or secret leakage.
5. Current/next class is correct around lesson boundaries and across midnight in `Asia/Yekaterinburg`.
6. Cached schedule is visible offline and has a visible last-updated time.
7. Widget shows cached current/next lesson and refreshes after successful sync.
8. Unit tests cover parsing, time-zone conversion, current/next selection, and session-state transitions.
9. CI runs unit tests and assembles the debug APK.

## Open technical gate

Before building persistent authentication, verify the live app config, identity-provider redirect behavior, whether the official flow allows the chosen sign-in surface, how the current session is represented, and the current timetable endpoint/schema. Do not infer these from the archived project alone.
