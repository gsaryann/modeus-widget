# Modeus API source comparison: CollectionNotFoundException

## Scope and evidence

This note compares the app's current Kotlin request with three public, unofficial implementations supplied for investigation. None is an official Modeus API contract. The 2021 UTMN paper describes the SSO flow and iCal export through a browser automation service; it does not specify the current calendar-search endpoint or its request schema.

Observed in this app/device investigation: the calendar search returned HTTP 404 with `CollectionNotFoundException` / `EventListFilter` when the URL included `tz=Asia/Yekaterinburg`. On the same device, account session, participant, body fields, and date range, removing only the `tz` query parameter returned HTTP 200 and 76 events. The no-`page` request with `tz` still returned HTTP 404, isolating the `tz` parameter as the cause. The successful real response parsed to 76 events, 76 rows were saved to SQLite, and a later cache read returned 76 rows.

No real token, cookie, user ID, name, or timetable data is included in this report.

## Kotlin vs. public implementations

| Parameter | Kotlin app | pydeus (`123jjck/pydeus`) | `amodeus-api` (`amodeus-app`) | `utmn-modeus-api-client` (`alexandrowvw`) | Status / could explain this 404? / safe check |
|---|---|---|---|---|---|
| Calendar URL | `https://utmn.modeus.org/schedule-calendar-v2/api/calendar/events/search?tz=Asia%2FYekaterinburg` before fix; fixed URL omits query | Same path; `tz` is passed by caller | Same path; no `tz` | Same path; no `tz` | **Confirmed cause:** on-device controlled requests returned 404 with `tz` and HTTP 200 with 76 events when only `tz` was removed. Omitting `page` while retaining `tz` still returned 404, so `page` did not explain the result. |
| Method | POST | POST | POST | POST | Confirmed match; unlikely cause. |
| Authorization token | `token_type` + `id_token` | `token_type` + `id_token`; also retains `access_token` | Bearer `id_token` | Bearer `id_token` | ID token use is independently corroborated. Kotlin's not persisting `access_token` is a difference, but no supplied client uses that token for this endpoint. Unlikely cause. Verify only token-presence metadata on a fresh login. |
| `attendeePersonId` | Single-element array containing `person_id` claim from ID token | Single-element array containing `person_id` claim | Single-element array containing caller's `person` UUID; `user_id` is obtained from token claim | Single-element array containing caller/current user's ID; repository's schedule caller obtains it from profile `service.personId` | Array semantics match. Source/type is potentially important: two sources use token claim; one server/client obtains a profile `personId`. Not proven interchangeable. Safely compare claim/profile IDs in memory as equal/different booleans, then request each candidate and log only status and event count. |
| Profile context | Uses `person_id` claim from ID token | No profile call in `fetch_events()` | `person` is a UUID argument; own-user ID derives from token claim | Uses `/students-app/api/pages/student-card/my/primary`; reads `personId` from profile | Checked on device: profile returned HTTP 200, the `personId` field was present, and the profile ID matched the token claim. Not the cause. |
| Body `size` | 500 | 200 by default (caller configurable) | 500 by default | 500 | Differences confirmed; pagination size is not a likely source of a collection-not-found error. |
| Body `page` | 0 | Included (`page=0`) | Omitted | Omitted | Difference confirmed. Could be schema-sensitive, but pydeus includes it and omitting it has not been tested against the live service. Test one variable at a time only after having a known-valid participant ID. |
| `timeMin` / `timeMax` | UTC ISO_INSTANT, may include fractional seconds; app requests a broad window | UTC whole seconds with `Z`; caller supplies dates | `datetime.isoformat()` with an appended `Z` | Local `+05:00`, date boundaries | Several formats differ. A whole-second UTC request was already tried and still returned the same 404. Date format is therefore not a sufficient explanation; exact accepted contract remains unconfirmed. |
| Time zone | Sent as `tz=Asia/Yekaterinburg` before fix; now omitted | `tz` parameter from caller | No explicit timezone query | `Asia/Tyumen` | The Yekaterinburg query parameter caused the 404 in the controlled live comparison. The API accepts the same event request without that query parameter. Event display remains in `Asia/Yekaterinburg` locally. |
| Accept | `application/json` | `application/json` | HTTPX default unless overridden | `application/json, text/plain, */*` | Difference confirmed; unlikely to cause server-side collection resolution. |
| Content-Type | `application/json; charset=utf-8` | Python requests `json=` (normally `application/json`) | HTTPX `json=` | `application/json` | Difference confirmed, semantically JSON in all cases. Low probability. |
| Cookies / client session | API client is separate; explicitly sends only persisted `commonAuthId` cookie | Persistent requests session | Persistent HTTPX session; credentials expose `common_auth_id` | Schedule request creates a fresh HTTPX client and does not carry auth session cookies | Kotlin cookie behavior is closer to one source but differs from others. This is a plausible context difference, not proven. Safely log cookie names only and compare a request through a session-preserving client; never log values. |
| Profile / event response schema | Kotlin expects parser's event payload | HAL `_embedded.events` and related collections | Typed HAL `SearchEventsResult` | HAL `_embedded` event collections | Similar HAL shape is corroborated only for successful responses; current 404 prevents checking current live schema. |

## What the sources establish

- `amodeus-api` and `utmn-modeus-api-client` independently construct the same `schedule-calendar-v2/api/calendar/events/search` POST endpoint and put a person UUID in an `attendeePersonId` array.
- `amodeus-api` and both clients use the ID token as a Bearer token. The separate access token retained by pydeus is not evidence that calendar search requires it.
- `ya-prgm/Modeus-API` explicitly gets the current user's `personId` from the student-card profile before requesting the calendar. This makes identity-source comparison a high-priority experiment, not a proven correction.
- `amodeus-api` was archived in 2026; the project README says it is unsupported. All of these sources are unofficial and may reflect different server versions or account contexts.
- The 2021 paper reports an SSO redirect flow and browser-based iCal retrieval. It does not document the current JSON calendar endpoint. See [the paper PDF](https://elib.utmn.ru/jspui/bitstream/ru-tsu/7215/1/miim_2021_419_424.pdf).

## Current conclusion

The cause of `CollectionNotFoundException` was the `tz=Asia/Yekaterinburg` query parameter on this endpoint. Removing that parameter produced a real HTTP 200 response with 76 events. The app parsed all 76, saved all 76 to SQLite, and read 76 back. The ID-token `person_id` was present and matched the profile `personId`. The time zone remains applied when displaying event times in the app and widget; only the unsupported API query parameter was removed.

## Sources

- [pydeus `client.py`](https://github.com/123jjck/pydeus/blob/main/modeus_client/client.py) and [authentication](https://github.com/123jjck/pydeus/blob/main/modeus_client/auth.py)
- [amodeus-api `requests.py`](https://github.com/amodeus-app/amodeus-api/blob/master/amodeus/upstream/requests.py) and [credentials](https://github.com/amodeus-app/amodeus-api/blob/master/amodeus/upstream/credentials.py)
- [Modeus-API `schedule.py`](https://github.com/ya-prgm/Modeus-API/blob/main/services/schedule.py), [auth.py](https://github.com/ya-prgm/Modeus-API/blob/main/services/auth.py), and [profile.py](https://github.com/ya-prgm/Modeus-API/blob/main/services/profile.py)
- [utmn-modeus-api-client `client.py`](https://github.com/alexandrowvw/utmn-modeus-api-client/blob/main/modeus_client/client.py)
- [UTMN paper: “Проект сервиса упрощения работы с ИС Модеус” (2021)](https://elib.utmn.ru/jspui/bitstream/ru-tsu/7215/1/miim_2021_419_424.pdf)
