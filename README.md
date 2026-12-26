# 🔒 FocusLock

An Android app blocker and screen-time limiter to cut down doomscrolling. Everything stays on your phone: no internet permission, no accounts, no ads.

## How it works
1. Set a daily time limit for an app.
2. FocusLock measures usage with Android's usage statistics.
3. When the limit is reached, a blocking overlay appears until the midnight reset.

## Design choices
- Phone, Messages, Settings, the launcher, emergency apps and FocusLock itself can never be blocked
- Split-screen does not bypass a limit
- If a required permission is revoked, blocking pauses instead of trapping you
- No AccessibilityService and no `QUERY_ALL_PACKAGES`

## Permissions
| Permission | Why |
|---|---|
| Usage access | Measure time per app |
| Display over other apps | Show the block screen |
| Notifications and foreground service | Keep monitoring running |
| Run at boot | Resume after restart |

## Tech
Kotlin · Jetpack Compose · Room · DataStore · Coroutines. Requires Android 10 (API 29) or newer.

## Build
Open the folder in Android Studio and run the `app` configuration. The signing configs in `app/build.gradle.kts` expect keystore files at the project root; if a debug build fails on signing, remove the `signingConfig` line from the `debug` block.
