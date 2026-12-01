# Modeus Widget via iCalendar Feed — Design Proposal

**Date:** 2026-12-01  
**Status:** Proposed alternative; awaiting user approval  
**Branch:** `work/modeus-implementation-2026-12-01`

## Summary

Replace direct Modeus authentication with a user-provided iCalendar (ICS) subscription URL. The Android app will never authenticate to Modeus, handle university credentials, or extract browser session data. The user obtains an ICS feed from a provider they choose and pastes the URL into the app. The app fetches the feed, parses events, caches them locally, and displays the schedule in the app and a Jetpack Glance home-screen widget.

## Why this alternative

The live Modeus native OAuth flow could not be verified as supporting a native Android public client with Authorization Code + PKCE. The current public evidence describes a browser-origin redirect and does not establish a safe native redirect URI. See `docs/research/2026-12-01-live-modeus-contract.md`.

The public service [СинхроКалендарь](https://sync-calendar.ru/) advertises a flow where a student enters a corporate email, receives a personal calendar subscription link, and adds that link to a calendar app. A 2024 paper in the Tyumen State University repository describes a similar system that retrieves a Modeus timetable and publishes it as a subscribable calendar URL, refreshed hourly.

This service is not verified as an official UTMN service. Its current privacy policy, data retention, security controls, operator identity, and current uptime have not been independently established in this research. The user must decide whether to trust a third party with their corporate email and timetable.

## User flow

1. User independently obtains an ICS feed URL from a provider they trust. A possible provider is `https://sync-calendar.ru/`, but use is optional.
2. User opens Modeus Widget and pastes the full HTTPS feed URL.
3. App validates that it is HTTPS, performs a test fetch, and verifies that the response is parseable iCalendar content.
4. App stores the feed URL using Android Keystore-backed encryption (or keeps it in memory if secure persistence cannot be implemented).
5. WorkManager periodically fetches the ICS feed under network constraints.
6. App parses events and stores normalized events in Room. Failed refreshes preserve the last successful cache.
7. Jetpack Glance displays the current/next class and today's schedule from the local cache.
8. User can replace or remove the feed URL at any time. Removing it clears the feed URL and cached schedule.

## Architecture

- **Feed setup UI:** paste/test/save/remove URL. Never ask for Modeus credentials.
- **IcsFeedClient:** HTTPS-only fetch with timeouts, response size limit, redirect validation, and no logging of full URL (it may contain a private feed token).
- **IcsParser:** RFC 5545-compatible parsing for VEVENT, DTSTART, DTEND, SUMMARY, LOCATION, DESCRIPTION, UID, LAST-MODIFIED, DTSTAMP, timezone definitions, line folding, escaped text, and CRLF.
- **Timetable domain:** normalized event instants and optional room/teacher extraction only when provider format reliably includes them. Do not assume teacher data is always present.
- **Room cache:** event records and last successful sync time; preserve cache on fetch/parse failures.
- **Refresh:** WorkManager periodic refresh plus manual refresh and refresh-on-open.
- **Widget:** reads cached data only; never performs network or authentication from Glance.

## Security and privacy

- No Modeus username/password, no OAuth tokens, no browser cookies, no DOM scraping, no WebView login, no MFA/CAPTCHA automation.
- Treat the ICS URL as a bearer secret: anyone possessing it may be able to read the timetable.
- Never put the full feed URL in logs, crash reports, analytics, screenshots, test fixtures, or Git.
- Encrypt the saved feed URL at rest with Android Keystore-backed encryption. If not feasible, do not persist it silently; require re-entry after app restart.
- HTTPS only. Validate redirect destinations and restrict to safe public HTTPS hosts; reject localhost, private-network IPs, cleartext HTTP, and unexpected schemes to reduce SSRF-like abuse.
- Bound response size and request timeouts; reject HTML login pages and non-iCalendar responses.
- Do not upload schedule contents to any service from this app.
- Clearly explain that third-party feed providers may process the user's email and schedule. The app itself cannot verify the provider's privacy practices.
- Allow user to revoke/remove the feed and clear cached events.

## Timezone

- Use `Asia/Yekaterinburg` for display.
- Respect explicit TZID and VTIMEZONE information in ICS. If timestamps are UTC, convert instants for display. If a floating local time has no TZID, apply `Asia/Yekaterinburg` as a documented fallback.
- Test DST transitions and all-day events.

## Acceptance criteria

- User can save a valid HTTPS ICS URL without entering university credentials.
- Invalid URL, HTTP URL, HTML response, malformed ICS, oversized response, and network failures produce safe actionable errors.
- Valid VEVENTs are parsed with correct start/end, title, optional location, stable UID, and timezone semantics.
- Event updates and cancellations from refreshed feeds update the cache without duplicates.
- On failed refresh, the last good schedule remains available and last-sync timestamp is unchanged.
- App and widget show current/next class and today's schedule from cached data, including offline.
- Feed URL never appears in logs or repository.
- Removing the feed clears URL and cached timetable.

## Open questions

- Does the user's chosen feed provider issue a stable HTTPS ICS URL accessible directly by Android's HTTP client?
- Does the feed include room and teacher details in structured fields or description text?
- What is the provider's refresh cadence and retention behavior?
- Does the user approve using a third-party service such as SyncCalendar, after reviewing its privacy and data handling information?

## Decision requested

Approve or reject switching the integration boundary from direct Modeus OAuth to a user-provided ICS feed URL. The first implementation milestone will be the feed parser and feed setup UI using synthetic ICS fixtures; no real personal feed URL is needed in GitHub or test logs.
