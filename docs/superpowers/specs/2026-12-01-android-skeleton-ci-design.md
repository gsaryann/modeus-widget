# Android Skeleton and Cloud APK Build — Design

**Date:** 2026-12-01  
**Status:** Proposed for review

## Intent

Create the smallest real Android application in this repository and configure GitHub Actions to build a debug APK. The user currently has only a Samsung phone and no access to a PC, so the build must run in GitHub-hosted CI and expose the APK as a downloadable workflow artifact.

## Goals

- Establish a reproducible Kotlin Android project.
- Add a minimal launchable Activity with a simple placeholder screen.
- Add a small unit-test baseline.
- Build a debug APK on GitHub Actions for pushes and pull requests.
- Make the APK available as a workflow artifact.
- Keep the repository safe: no signing keys, passwords, Modeus cookies, tokens, or personal schedule data.

## Non-goals for this phase

- No Modeus login or network integration.
- No schedule parsing or Room database.
- No Glance widget yet.
- No release signing or Play Store publishing.
- No secrets or personal credentials in GitHub Actions.

## Approaches considered

1. **Native Kotlin + Android Gradle Plugin + GitHub Actions (selected).** Best fit for a true Android home-screen widget later; produces a standard APK and uses Android-native libraries.
2. **Web/PWA wrapper.** Easier to prototype, but does not meet the native home-screen widget requirement without additional native work.
3. **Flutter.** Viable, but adds a second ecosystem and does not provide an advantage for this Kotlin-first Android project.

## Architecture

- Single Android application module: `:app`.
- Kotlin source and AndroidX Activity/Compose only if Compose materially simplifies the placeholder; otherwise keep the first screen minimal.
- Gradle Kotlin DSL and version catalog where useful.
- Unit tests for a small pure Kotlin function so CI verifies both test and build tasks.
- GitHub Actions workflow uses a pinned JDK and Android setup, runs unit tests and assembles debug APK, then uploads the APK as an artifact.
- The APK is unsigned debug output suitable for personal installation; no release keystore is created.

## Constraints and security

- Target timezone for future schedule logic: `Asia/Yekaterinburg`.
- No backend in the MVP unless integration research proves it necessary.
- Do not claim Modeus integration is supported until verified with a real, privacy-safe response.
- Do not log secrets or include personal data in fixtures.
- CI must not require repository secrets for debug builds.
- Dependency and plugin versions must be selected from compatible stable releases at implementation time and recorded in the version catalog/build files.

## Acceptance criteria

- Repository contains a valid Gradle Android project with one `:app` module.
- A clean GitHub Actions run executes unit tests and `:app:assembleDebug` successfully.
- Workflow uploads exactly the generated debug APK as an artifact.
- The APK can be downloaded from the workflow run on the user's phone and installed after allowing installation from that source.
- README explains how to trigger a build and retrieve the artifact.
