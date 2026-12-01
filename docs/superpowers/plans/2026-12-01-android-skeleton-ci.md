# Android Skeleton and Cloud APK Build Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Add a minimal Kotlin Android app and a GitHub Actions workflow that builds and uploads an installable debug APK without requiring a local PC.

**Architecture:** A single-module Android Gradle project (`:app`) with a minimal Activity and a pure Kotlin unit-test target. GitHub Actions installs the required JDK/Android SDK, runs tests, assembles the debug APK, and uploads it as a workflow artifact.

**Tech Stack:** Kotlin 2.3.0, Android Gradle Plugin 8.13.0, Gradle 8.13, JDK 17, Android SDK 36, JUnit 4.13.2, GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-12-01-android-skeleton-ci-design.md`

## Global Constraints

- No Modeus authentication, API calls, schedule data, or credentials in this phase.
- No signing keystore or release signing configuration.
- Debug CI build must not require GitHub secrets.
- Keep timezone reserved for future schedule logic as `Asia/Yekaterinburg`.
- Toolchain verified against official compatibility documentation: Gradle 8.13, AGP 8.13.0, Kotlin 2.3.0, JDK 17, compile SDK 36.
- Do not claim CI works until a real GitHub Actions run completes successfully.

## Review Focus

1. **Clean checkout:** Gradle wrapper and all project files must be sufficient for GitHub-hosted CI to build without a local machine.
2. **SDK/JDK compatibility:** Chosen AGP, Gradle, JDK, and compile SDK versions must be mutually compatible; CI must use the matching JDK.
3. **Artifact path:** Workflow must upload the actual generated APK and fail clearly if the APK is missing.
4. **No secrets:** Workflow logs and repository files must not contain credentials, signing keys, cookies, or personal data.
5. **Installability:** APK must be a debug APK with a stable application ID and a launchable Activity.

---

### Task 1: Create the minimal Android Gradle project

**Files:**
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts`
- Create: `gradle.properties`
- Create: `gradle/libs.versions.toml` (if using a version catalog)
- Create: `gradle/wrapper/gradle-wrapper.properties`
- Create: `gradlew` and `gradlew.bat` plus wrapper JAR
- Create: `app/build.gradle.kts`
- Create: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/org/gsaryann/modeuswidget/MainActivity.kt`

**Interfaces:**
- Produces Android application module `:app`.
- Application ID: `org.gsaryann.modeuswidget`.
- Launch Activity: `org.gsaryann.modeuswidget.MainActivity`.

- [x] **Step 1: Confirm toolchain versions** against current official Android/Gradle compatibility documentation; record exact compatible JDK, Gradle, AGP, Kotlin, and compile SDK versions.
- [x] **Step 2: Add Gradle settings and plugin configuration** using Kotlin DSL and the selected stable versions.
- [x] **Step 3: Add the app module and manifest** with the stable application ID and exported launcher Activity.
- [x] **Step 4: Add a minimal Activity** that displays the app name and a clear placeholder message that Modeus sync is not implemented yet.
- [x] **Step 5: Generate and commit the Gradle wrapper** using the selected Gradle version; include wrapper JAR and scripts.
- [x] **Step 6: Inspect the project tree** and confirm no local SDK paths, secrets, or machine-specific files were added.

### Task 2: Add a test-first domain baseline

**Files:**
- Create: `app/src/main/java/org/gsaryann/modeuswidget/domain/WidgetStatus.kt`
- Test: `app/src/test/java/org/gsaryann/modeuswidget/domain/WidgetStatusTest.kt`
- Modify: `app/build.gradle.kts`

**Interfaces:**
- `enum class WidgetStatus { NOT_CONNECTED, LOADING, READY, OFFLINE }`
- `fun statusLabel(status: WidgetStatus): String`

- [x] **Step 1: Write `statusLabel_returnsExpectedTextForEveryStatus`** asserting the exact labels for all four enum values.
- [x] **Step 2: Run the targeted unit test** and verify it fails because `WidgetStatus` / `statusLabel` do not yet exist.
- [x] **Step 3: Add the minimal enum and pure mapping function** in `WidgetStatus.kt`.
- [x] **Step 4: Run the targeted unit test** and verify it passes.
- [x] **Step 5: Run the full app unit-test task** and verify all tests pass.

### Task 3: Configure GitHub Actions debug APK build

**Files:**
- Create: `.github/workflows/android-ci.yml`

**Interfaces:**
- Trigger: push and pull request to the default branch; allow manual `workflow_dispatch`.
- Runs: Gradle unit tests and `:app:assembleDebug`.
- Artifact: `modeus-widget-debug-apk`, containing `app/build/outputs/apk/debug/app-debug.apk`.

- [x] **Step 1: Add workflow permissions** with read-only repository contents permission.
- [x] **Step 2: Configure JDK and Android SDK setup** matching the versions selected in Task 1.
- [x] **Step 3: Configure Gradle caching and validation**; run `./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug`.
- [x] **Step 4: Add an explicit APK existence check** before upload so a missing artifact fails the workflow.
- [x] **Step 5: Upload the debug APK** with the artifact upload action; do not upload build caches, local properties, or secrets.

### Task 4: Document build and phone installation

**Files:**
- Modify: `README.md`

- [x] **Step 1: Document how to start a build** by pushing a commit or using the Actions tab's manual workflow trigger.
- [x] **Step 2: Document how to download the APK artifact** from a successful Actions run on Android.
- [x] **Step 3: Explain Android's install-from-this-source permission** and note that this is a debug build for personal testing, not a Play Store release.

### Task 5: Verify the repository and CI result

**Files:**
- Review: all files created in Tasks 1–4.

- [x] **Step 1: Run `./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug`** in an Android-capable environment; record the full result.
- [x] **Step 2: Inspect the Git diff and workflow** for accidental secrets, incorrect paths, and unnecessary dependencies.
- [x] **Step 3: Trigger GitHub Actions** and inspect the completed run and uploaded artifact.
- [x] **Step 4: Report the exact workflow result and artifact URL**; if CI cannot be run from the available environment, state that explicitly and do not claim a successful build.

---

## Self-review

- Spec coverage: app skeleton, test baseline, cloud debug build, artifact upload, install instructions, and security constraints each have a task.
- Step granularity: each checklist item is one file/configuration or one verification action.
- Interface consistency: application ID, module name, test function, Gradle task, and artifact path are fixed above.
- Review-focus cases are covered by wrapper/toolchain checks, CI setup, artifact existence assertion, secret review, and install instructions.
- Scope is limited to a buildable shell; Modeus connectivity and home-screen widget implementation remain later phases.


## Execution record

- Branch: `feature/android-skeleton-ci`; `main` was not modified.
- TDD RED: GitHub Actions run `46660964715` failed at `:app:compileDebugUnitTestKotlin` with the expected unresolved `WidgetStatus` and `statusLabel` references.
- TDD GREEN: after adding `WidgetStatus.kt`, run `46661274255` passed `:app:testDebugUnitTest` and `:app:assembleDebug`.
- Artifact existence check passed; artifact `modeus-widget-debug-apk` uploaded (ID `15493619588`, 869,671-byte ZIP).
- Debug APK extracted and inspected as an Android package; SHA-256: `6ae7db7a9dc20ff6f9db94c6d7b69bea14a08903229abc4691c613399e4e7b6a`.
- Workflow correction: `android-actions/setup-android@v3` defaults to the removed SDK package `tools`; explicitly setting `packages: "platform-tools"` resolved setup.
- Wrapper correction: the distribution URL in `gradle-wrapper.properties` must contain one escaped colon (`https\\://`) so Java properties parsing produces a valid HTTPS URL.
- Review: no subagent tool is available in this session; final review is a self-review by the implementer.
