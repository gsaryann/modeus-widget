# pydeus repository review

**Reviewed:** 2026-12-01  
**Source:** https://github.com/123jjck/pydeus  
**Branch:** main  
**Commit inspected:** 46b365153348dd24763de24285399a975d20a028  
**Repository metadata at review:** public, not archived, Python, last push 2026-08-05, no declared repository license.

## Conclusion

Useful technical reference for the personal Modeus widget. It is the most complete of the repositories reviewed so far for understanding the current Modeus SAML/OAuth exchange, the calendar API request, and normalization of room/building/teacher data. It is still an unofficial Python client, not a supported API contract, and must not be copied wholesale into the Android app.

## What it contributes

- Dynamically parses HTML forms from the identity-provider response rather than hardcoding all SAML form fields.
- Uses per-auth-attempt random `state` and `nonce` values.
- Documents the observed authorization endpoint `https://auth.modeus.org/oauth2/authorize`, `/commonauth`, and the redirect URI `https://utmn.modeus.org/schedule-calendar/`.
- Uses `response_type=id_token token` and extracts access/id tokens from the redirect URL fragment.
- Documents the calendar endpoint `https://utmn.modeus.org/schedule-calendar-v2/api/calendar/events/search`.
- Extracts `person_id` from the ID-token payload and uses it to scope the calendar query to the authenticated user.
- Normalizes HAL-linked event, course-unit-realization, room, building, person, and event-attendee data to produce room/building and teacher information.
- Uses the requested timezone in the calendar URL and supports date-range/page-size parameters.

## Security and correctness review

1. **Password lifetime:** `ModeusClient` and `ModeusAuthenticator` retain username/password as ordinary object fields for the object's lifetime. Our app must avoid this pattern: pass a mutable character buffer only for the login attempt, clear the input immediately, and never persist the password.
2. **Redirect trust:** the authentication code resolves form actions and redirect locations but does not enforce an explicit official-host allowlist at every hop. Our implementation must validate scheme and host before following or posting to every redirect/form action.
3. **OAuth flow:** the code creates random state/nonce but does not visibly validate returned state/nonce. It uses an implicit token response in a URL fragment rather than Authorization Code + PKCE. Do not treat this as modern OAuth best practice or assume it is supported indefinitely; validate the current service behavior and do not weaken upstream controls.
4. **JWT handling:** `decode_jwt` explicitly decodes the payload without validating the signature. The person ID claim is useful for understanding the API shape, but decoded claims are not independently trusted identity proof. Treat the token as opaque for API authorization and use only claims required by the observed calendar request after the token has been received from the official TLS endpoint; validate issuer/audience/signature if a trustworthy JWKS/validation route is available.
5. **No MFA/CAPTCHA handling:** the parser expects an ordinary login form and a SAML form. A challenge or changed flow should produce an explicit stop condition, not automation or bypass.
6. **No explicit network timeouts:** our client must set bounded connect/read/write timeouts and handle cancellation.
7. **No paging loop:** `fetch_schedule` requests one page; the Android implementation should handle pagination only if the live response indicates more pages.
8. **Raw payload exposure:** the convenience return includes `raw_payload`; our app should retain only the minimal fields needed for display/cache and never log or commit raw personal responses.
9. **CLI password exposure:** the example accepts password via a command-line argument, which may be visible in shell history/process listings. Do not reproduce this UI pattern.

## Implementation decisions for modeus-widget

- Use this repository as a reference for endpoint paths, the observed form/SAML sequence, and HAL event normalization.
- Prefer a native Kotlin implementation; do not add a Python server or backend for the personal-use MVP.
- Keep the direct-on-device credential submission explicitly limited to official HTTPS hosts and subject to live feasibility verification.
- Stop if MFA/CAPTCHA or unexpected redirects/hosts appear.
- Resolve the authenticated user's person ID from the token/profile flow; never let UI supply an arbitrary attendee ID.
- Implement event parsing and domain selection with synthetic fixtures and unit tests before any real account test.
- Do not use any real credentials or live personal timetable payloads in development fixtures.

## Evidence limitation

Repository source is community-maintained and unofficial. Its last observed push is 2026-08-05. No authenticated request was made during this review; compatibility with the live service on 2026-12-01 remains unverified.
