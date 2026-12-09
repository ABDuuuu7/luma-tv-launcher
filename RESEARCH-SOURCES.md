# Recommendation source notes

- Stremio describes Cinemeta as its official movie/series metadata add-on. Its documentation gives an example of retrieving the top 50 series; it does not describe a day/week global trend metric: https://github.com/Stremio/stremio-addons/blob/master/docs/tutorial/using-cinemeta.md
- Cinemeta's public listing describes movie and series catalogs: https://v3-cinemeta.strem.io/
- TMDB documents a true all-media trending endpoint with `day` or `week` windows: https://developer.themoviedb.org/reference/trending-all
- TMDB's official application authentication documentation says the API uses either an `api_key` query parameter or a Bearer access token: https://developer.themoviedb.org/docs/authentication-application

Implementation consequence: Luma's no-key feed can honestly be called a public popularity/top catalog. It cannot be described as a verified live/day/week global trending chart. A TMDB-authenticated integration would require credentials and a protected server-side proxy; embedding a private API secret in a TV APK would expose it.


## Continue Watching integration

- Android TV's Watch Next channel is maintained by the system. Streaming apps can insert programs they stopped in the middle of, including the resume intent, last playback position, duration, and artwork: https://developer.android.com/training/tv/discovery/watch-next-add-programs
- Google's Android TV recommendations-channel guide documents the `TvProvider` content URI and notes that `READ_EPG_DATA` was deprecated and is no longer needed: https://developer.android.com/training/tv/discovery/recommendations-channel
- The platform API defines the Watch Next table columns for title, poster URI, launch intent, type, progress, duration, and owning package: https://developer.android.com/reference/android/media/tv/TvContract.WatchNextPrograms
- Google's Android TV sample queries `TvContractCompat.WatchNextPrograms.CONTENT_URI` and maps rows from the system provider: https://github.com/android/codelab-tv-recommendations-kotlin/blob/master/step_1/src/main/java/com/android/tv/classics/utils/TvLauncherUtils.kt
- Google TV's newer Engage SDK Continue Watching API requires each media app to publish its own entities. It is not an API for a launcher to retrieve private resume data from unrelated apps: https://developer.android.com/guide/playcore/engage/tv/continue-watching/client

Implementation consequence: Luma reads Android TV Watch Next rows and launches the app-provided intent. Netflix, Disney+, Apple TV, and other services appear only if their installed TV app publishes a readable resume entry and working intent. This cannot be verified without running Luma on the target TV.

## Home role and AccessibilityService controls

- Android's `RoleManager.createRequestRoleIntent()` opens system UI to request the Home role; `isRoleHeld()` reports whether the role is held: https://developer.android.com/reference/android/app/role/RoleManager
- AOSP describes the HOME role as requiring a launcher activity that handles the Home button and provides app icons and navigation: https://source.android.com/docs/core/permissions/android-roles
- Android's AccessibilityService API says the service lifecycle is managed by the system and starts only after the user explicitly enables it in device settings: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
- Android Help documents that Android 13+ may block restricted settings after app installation and instructs users to open App info, choose More, then Allow restricted settings. It explicitly includes accessibility settings as restricted: https://support.google.com/android/answer/12623953?hl=en
- Android documents `Settings.ACTION_HOME_SETTINGS` as the screen for choosing a preferred Home activity when multiple HOME activities exist: https://developer.android.com/reference/android/provider/Settings#ACTION_HOME_SETTINGS
- A community-maintained device-specific report for Xiaomi MiTV-AFMU0 on firmware `UKG3.250826.001 / V816.0.11.0.UZFAABX` demonstrates third-party launcher handover only after disabling the stock `com.google.android.apps.tv.launcherx` package through ADB; this is not an official Xiaomi guarantee: https://github.com/Gathin23/cleanyourtv/blob/main/examples/xiaomi-mitv-afmu0/README.md

Implementation consequence: Luma can improve status checks and open system settings, but it cannot grant itself the Home role, enable its AccessibilityService, allow restricted settings, or disable the stock launcher. The user must approve each system change, and firmware may refuse third-party Home selection.
