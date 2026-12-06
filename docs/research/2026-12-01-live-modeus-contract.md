# Live UTMN Modeus integration research

**Date:** 2026-12-01  
**Repository:** `gsaryann/modeus-widget`  
**Working branch:** `work/modeus-implementation-2026-12-01`  
**Decision:** **NO-GO for native authentication implementation with currently verifiable evidence**

## Executive summary

The public Modeus site is reachable and presents a JavaScript-required page. A current third-party browser extension for UTMN Modeus provides useful implementation evidence: its manifest targets `utmn.modeus.org`, `auth.modeus.org`, and the university ADFS host `fs.utmn.ru/adfs/`. Its public architecture notes describe the Modeus OAuth redirect returning tokens in a URL fragment on the Modeus origin, with the browser application reading them from same-origin web storage.

However, no official documentation or public evidence was found that UTMN's authorization server supports a native-app redirect URI, Authorization Code + PKCE for this app, or another supported way to return an authorization response to a separately installed Android application.

This is not proof that Modeus forbids native clients. It means the required safe, supported native-app flow is currently unverified. Therefore do not implement a WebView-based sign-in or extract tokens from a browser session.

## Findings

### 1. Public Modeus entry point

- `https://utmn.modeus.org/` is reachable through public web access and returns a page indicating JavaScript must be enabled.
- The previously documented public configuration path `/schedule-calendar/assets/app.config.json` could not be retrieved through the available public research interface. Its current contents remain unverified.
- No authenticated account was accessed and no credentials were submitted.

### 2. Public third-party implementation evidence

The public repository [Modeus Student Enhancer](https://github.com/student1245/Modeus-Student-Enhancer) identifies itself as a non-official extension for UTMN Modeus. Its manifest lists these hosts:

- `https://utmn.modeus.org/*`
- `https://auth.modeus.org/*`
- `https://fs.utmn.ru/adfs/*`

Its source and architecture documentation describe a browser-extension flow in which the user authenticates through the university ADFS page, is redirected through `auth.modeus.org`, and eventually returns to the Modeus origin with tokens in the URL fragment. The extension then reads the same-origin Modeus session context.

The extension's documented session-renewal implementation also modifies frame-related security headers for hidden subframes. That technique is explicitly out of scope for this app: we will not remove or bypass CSP/X-Frame-Options, automate the sign-in form, inject scripts into the identity-provider page, or reuse the extension's credential-vault/autologin behavior.

These are third-party observations, not official Modeus API documentation or a guarantee of current server behavior. The extension repository itself states that it is not affiliated with UTMN or Modeus.

### 3. Native OAuth security requirement

IETF RFC 8252, the OAuth 2.0 for Native Apps Best Current Practice, requires native apps to perform OAuth authorization in an external user-agent and says embedded user-agents such as WebViews must not be used. The external-browser pattern also requires a redirect URI that can return the authorization response to the native app; public native clients must use PKCE.

Reference: [RFC 8252](https://www.rfc-editor.org/rfc/rfc8252/).

The currently observed Modeus return target is the Modeus web origin, not an app-owned or app-claimed redirect URI. We have not verified that UTMN will register or accept a native-app redirect URI or PKCE client for this personal app.

### 4. Timetable endpoint evidence

The third-party extension's public architecture document describes the endpoint:

`POST https://utmn.modeus.org/schedule-calendar-v2/api/calendar/events/search`

with an OAuth bearer token and a body containing a time range and attendee person identifier. The archived `amodeus-api` project also documents this endpoint family.

This is sufficient to identify a likely endpoint for later validation, but not sufficient to treat its current schema, token audience, query parameters, or access policy as verified. No private timetable data or live authenticated response was obtained.

## Go / No-Go decision

**NO-GO for implementing authentication and timetable API access in the Android app at this stage.**

Reasons:

1. No official native-app redirect URI or PKCE support has been established.
2. The publicly observed browser flow returns its session to the Modeus web origin; extracting its tokens from a WebView would violate the selected security boundary and RFC 8252's native-app guidance.
3. Reusing the browser's session storage/cookies from an external browser is not available to a normal Android app and must not be worked around by capturing credentials or weakening browser protections.
4. The live public config and current authenticated API response schema remain unverified.

This is a conservative implementation gate, not a claim that the university has explicitly prohibited every native integration.

## Safe ways to proceed

1. **Official native OAuth support:** Ask UTMN/Modeus administrators whether a native public client can be registered with Authorization Code + PKCE and an Android app redirect URI (claimed HTTPS app link preferred). If they confirm and provide the supported configuration, revisit the native app plan.
2. **Official export/subscription:** Check whether the Modeus account exposes an official calendar subscription or export URL that can be consumed without copying browser cookies or tokens. This needs user-side confirmation; no such feature was verified in this research.
3. **Browser-only companion:** Keep Modeus authentication and timetable viewing in the official browser. This does not provide a native widget unless Modeus offers a supported export/feed.

Do not proceed with WebView credential entry, DOM/token scraping, browser-cookie extraction, hidden-iframe refresh, security-header removal, CAPTCHA/MFA automation, or a backend that stores or replays the user's password.

## Verification still needed from UTMN or the user's own device

- Official confirmation of supported native OAuth client registration and redirect URI.
- Whether Authorization Code + PKCE is supported for a native public client.
- If official calendar export exists, its documented format and access model.
- If a supported native flow is confirmed, a redacted test result showing only status codes and non-sensitive field names; never share passwords, cookies, tokens, authorization headers, full HAR files, or unredacted personal timetable data.

## References

- [UTMN Modeus](https://utmn.modeus.org/)
- [Modeus Student Enhancer — public third-party repository](https://github.com/student1245/Modeus-Student-Enhancer)
- [Modeus Student Enhancer manifest](https://github.com/student1245/Modeus-Student-Enhancer/blob/main/manifest.json)
- [Modeus Student Enhancer SSO script](https://github.com/student1245/Modeus-Student-Enhancer/blob/main/src/sso-autologin.js)
- [Modeus Student Enhancer architecture notes](https://github.com/student1245/Modeus-Student-Enhancer/blob/main/docs/architecture.md)
- [IETF RFC 8252](https://www.rfc-editor.org/rfc/rfc8252/)
