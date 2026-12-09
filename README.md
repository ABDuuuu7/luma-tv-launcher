# Luma TV — independent Android TV launcher

[![Android CI and APK](https://github.com/ABDuuuu7/luma-tv-launcher/actions/workflows/android.yml/badge.svg)](https://github.com/ABDuuuu7/luma-tv-launcher/actions/workflows/android.yml)

Luma TV is an Android TV launcher with its own app identity (`com.lumatv.launcher`).

## Version 1.3.20

- App icon style is now a real setting instead of a single white-glass toggle: Original, White glass, Glass tile, and Mono aqua. Glass tile puts each app's full-colour icon on a frosted rounded tile, which suits photo wallpapers; white glass gives the most uniform look; mono aqua is a single soft tone for very dark backgrounds.
- A style picked in Settings > Icons applies to every app at once and clears per-app choices. Press and hold one app to override only that app, or to put it back on the global style.
- Glass tile rendering masks the app icon's corners into the tile and keeps a hairline border so tiles read as separate objects on a busy wallpaper.
- Bump to versionCode 26 / 1.3.20.

## Version 1.3.19

- Continue Watching now explains itself instead of silently staying empty. Reading Android TV Watch Next requires the `READ_TV_LISTINGS` runtime permission, which Luma previously never declared, so every query was denied. Luma declares it, asks once when Continue Watching becomes active, and shows a permission state with an OK action on the home screen. Settings gained a permission row with Allow and Luma app info buttons.
- Continue Watching still depends on streaming apps publishing resume entries. Apps that never publish Watch Next data cannot appear no matter what permission is granted, and the empty state says so.
- App icons are requested from each app's resources at roughly dock pixel size rather than the default density, which keeps TV tiles sharp instead of soft.
- New icon shape option: rounded square, circle, or square, applied to every dock icon on Home and in All Apps and compatible with the white glass treatment and custom PNG icons. Available from the app long-press menu and Settings > Icons.
- New launcher identity: a cleaner glass "L" mark replaces the old ring-and-cross icon, with a proper adaptive icon (background plus foreground), a round icon variant, and a redrawn 320x180 TV banner with the Luma wordmark.

## Version 1.3.18

- Home reliability: the home activity is marked `stateNotNeeded` and excluded from recents, so switching between Luma and an app no longer rebuilds the screen, and the system does not keep a stale task around. Activity configuration changes for UI mode, density, screen layout, and navigation no longer recreate the launcher.
- Pressing Home while Luma is already open now refreshes the dock and returns focus to the app you last had selected instead of starting from the featured area.
- A reminder appears in the top bar when Luma is not the default Home app. Press OK on it to open Android's Home-role prompt; hold OK on it to hide the reminder permanently. Settings still reports the current Home app.
- The dock resolves app labels and icons once per process and refreshes only when a package is installed, removed, replaced, or changed. Returning from an app is noticeably faster because icons are no longer re-fetched on every resume.
- Remote number keys 1-9 launch the corresponding app in the dock, in dock order.
- The app long-press menu gained Uninstall, which hands the package to Android's own uninstall confirmation. Firmware may still refuse for protected system apps.

## Version 1.3.17 preview

- Android TV / Leanback launcher entry and an Android Home candidate entry.
- Remote-first cinematic home screen with a full-screen movie/series backdrop, overlaid title, metadata, optional description and slide indicator; the bottom dock uses the installed apps' actual icons.
- Hero text width is calculated in density-independent units from the TV's reported screen width, then clamped to avoid text-panel overflow; the layout uses safe outer margins and scales with Android display density.
- The installed-app dock uses square icon tiles so real launcher artwork fills the tile instead of appearing small in a wide card; label size is more legible and the redundant bottom Home-status footer is removed.
- The recommendation image now fills the complete screen edge-to-edge. The top controls and installed-app icons overlay the image; the app dock has no opaque shelf background, and its focus outline appears only on the selected app.
- The extra Luma TV wordmark has been removed from the home-screen top bar.
- Settings can hide the recommendation title, metadata, and description while keeping the full-screen artwork and an invisible remote focus target. Left/Right browses while the feature is focused, Down moves to the favorites dock, and Up opens the gear control; Up from an app returns to the featured area. OK searches availability for a recommendation or resumes the selected Continue Watching item. There is no visible Title Details button.
- Press and hold an app on the home screen to open its actions, remove it from Home favorites, move it left or right, choose the original-logo white-glass treatment, select a custom PNG icon, reset it to the installed icon, or open Android app settings. Removing a favorite hides it only from Home; it remains installed and available in All Apps, where it can be added again. Reordering is saved and remains available in Settings as well.
- The Home action now checks whether Android actually granted Luma the Home role and reports when device firmware refused it; it cannot bypass a TV manufacturer's launcher restrictions. MainActivity is reused as a single task, Back stays on the home surface, and Settings Back returns to the launcher.
- Settings controls retain their selected appearance after focus moves. Home resumes with invisible focus on the featured area, falling back to the first app tile if the artwork is disabled.
- The top bar omits network-status text and uses compact, icon-only Refresh and Settings controls plus the four-square All Apps icon. These remain transparent and show a subtle focus glow rather than large boxes.
- Hold an app and choose the single “Reorder app” action to enter reorder mode. The selected app stays focused; Left/Right shifts it one position at a time, Down moves focus to Done, and Back cancels without saving.
- Appearance & Focus settings offer a borderless Glass highlight (the icon stays visible under a soft translucent overlay) or the classic aqua outline for the selected Home app. The gentle focus-scale animation can be toggled separately; Glass is the default.
- The home-screen All Apps control opens Luma's own grid of installed apps. Select an app to launch it; press and hold to add it to Home favorites or remove it from the home row, choose the original-logo white-glass treatment, change shared icon size, or restore the installed icon. The change is saved immediately and appears on both screens.
- The Home dock gives each of up to six favorites an equal-width cell based on the available screen width, removing trailing empty space. With more than six, the dock uses fixed-width horizontal scrolling. App icons remain installed icons unless the user chooses the per-app white-glass treatment or a custom Home PNG; the dock does not install sample apps.
- Settings select exactly one featured mode: Recommendations, Continue Watching, or Schedule. Continue Watching reads [Android TV Watch Next](https://developer.android.com/training/tv/discovery/watch-next-add-programs) resume entries published by apps on the device; pressing OK sends the provider's resume intent. It cannot show apps that do not publish a Watch Next entry or provide a working resume link.
- Schedule mode alternates Recommendations and Continue Watching using two local-time start settings. Each mode runs until the other mode's start time, including across midnight.
- Recommendations advance automatically every 10 or 15 seconds while Home is active. Left/Right on the invisible featured focus target also changes the item and restarts the timer. Settings can show all titles, movies only, or series only.
- Luma requests four pages from each public Cinemeta movie and series popularity catalog, then deduplicates and caches up to 160 titles. This gives the slideshow a wider pool than the previous first-page-only feed. Catalogs can be checked every 1, 2, or 6 hours while Home is open and when returning Home; they can also be refreshed manually. A quicker refresh does not guarantee the source has changed.
- Catalog title metadata and poster images are cached locally. When offline, saved titles and downloaded poster images can still be shown; a first-time offline launch has no saved catalog to show.
- Pressing OK on a recommendation opens a [JustWatch availability search](https://www.justwatch.com/) in a browser. Luma does not have a service-specific Netflix, Disney+, or Apple TV catalog integration and cannot promise direct playback from a recommendation; regional availability depends on the destination site.
- Catalog disclosure and refresh action are available in Settings and on the home screen. The source is Stremio's public Cinemeta movie/top and series/top catalogs. Its popularity ordering is not verified as a real-time or daily global viewing/trending chart, and provider apps control whether their resume entries are shared through Android TV Watch Next.
- Settings backups are format/version validated and size limited before a preview dialog; preferences are only replaced after confirmation. Returning from an app or Settings restores focus to the previously selected Home app when it is still available.
- Movie and series catalog pages refresh independently, so failed pages do not block successful pages. Continue Watching distinguishes loading, provider errors, and genuinely empty results, and sorts provider entries before limiting the displayed list. It can show only entries that installed streaming apps publish to Android TV Watch Next with accessible resume information.
- Custom wallpaper and custom PNG icon decoding run off the UI thread. Stale image loads are discarded so a previous selection cannot overwrite a newer one.
- Moving apps in Settings retains the scroll position and returns focus to the same Up or Down control. Button Mapper can launch Luma from a mapped key, but it cannot set Android's default Home role or override firmware that intercepts Home.
- Settings > Icons explains per-app icon selection. Press and hold an app on either Home or All Apps to apply one white-glass treatment to the actual installed app logo, or restore its installed icon. No generated icon designs, humorous marks, or tile backgrounds are used. Choosing White glass or Original clears that app's custom Home PNG so its appearance is consistent across screens. The long-press menu also opens the shared Small, Medium, and Large icon-size options.
- Recommendation poster downloads use a size limit, temporary-file replacement, and an oldest-first cache cap (60 images / 32 MB) to reduce partial files and unbounded cache growth. Settings also reports whether recommendation cache exists and when it was last refreshed.
- A Setup checker at the top of Settings reports the current Android Home app, Luma accessibility-service state, and the most recent catalog result with its age. It links directly to Home settings, Accessibility settings, and Luma App info, and can queue a catalog retry. It explains that TV firmware can block default-Home or accessibility changes.
- Home settings include installed-app visibility/order, shared Home/All Apps icon sizing (available in Settings and app long-press menus), labels, custom wallpaper and dimming, clock format/visibility, recommendation text visibility, transparent PNG icon overrides, and JSON settings export/import.
- A Settings button requests Android's Home role for Luma and also opens system Home settings. The app checks whether the role was granted. Android or TV firmware can deny or restrict the change; Luma cannot silently replace the current Home app.
- Default Home settings now show which activity Android resolves for the Home intent rather than treating a role result alone as proof that the remote's Home key opens Luma. Firmware can still intercept the physical Home key or refuse third-party launchers.
- Settings show whether Luma's AccessibilityService is enabled and link to Luma App info. On Android 13 or newer, sideloaded apps may require the user to open App info > More > Allow restricted settings before enabling an accessibility service. Android controls this approval; Luma cannot switch it on itself.
- The optional AccessibilityService lets the user assign a system accessibility shortcut to open Luma. It cannot retrieve window content and ignores accessibility events; the user must explicitly enable it and device firmware must expose a compatible shortcut.

The app requires internet access to refresh catalog metadata and backdrop images. The catalog is a third-party public metadata source and can change, rate-limit, or become unavailable. No streaming-account credentials are used. The public metadata provider can deny requests from some networks or devices; in that case Luma keeps its last saved list and reports that the catalog could not refresh.

## Preview-build limitations and testing

This is a preview build. Recommendations are public-catalog metadata, not a verified live worldwide trending chart. Continue Watching depends on installed apps publishing entries to Android TV's Watch Next provider; some streaming apps or TV firmware may publish no readable items, poster, or resume intent. A title appearing in the catalog does not mean it is available in the user's region or subscription services. There is no weather provider or app-folder feature. Per-app White glass uses the installed logo artwork rather than a generated symbol. Adaptive app icons use their foreground artwork on transparency; older opaque app icons may retain some background if it cannot be safely separated. Custom PNG-file selection is available from Home long-press actions. Wallpaper references are local to Android's document provider and may not restore on another device or after the original image is removed. Android Home selection and Accessibility Shortcut availability may be restricted by the TV manufacturer.

The target device was reported as Xiaomi TV Box S 3rd Gen (`MiTV-AFMU0`, codename `twilight`) on Android TV 14, build `UKG3.250826.001 / V816.0.11.0.UZFAABX`. No physical TV or emulator runtime test was available for this build; a successful Gradle build is not proof of on-device behavior. The debug unit-test task has no project test sources at present.

## Build

Requirements: Android SDK platform 35, build-tools 35, and Java 17+. The checked-in Gradle wrapper downloads and runs Gradle 8.7.

```sh
export ANDROID_HOME=/path/to/Android/Sdk
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## GitHub Actions

The `Android CI and APK` workflow runs on pushes to `main`, pull requests targeting `main`, and manual dispatch. It sets up Java 17 and Android SDK 35, runs `testDebugUnitTest`, `lintDebug`, and `assembleDebug`, then uploads `app-debug.apk` as the `luma-tv-debug-apk` artifact for 30 days. Pushing a version tag such as `v1.3.18` also creates a GitHub Release with that validated APK attached.

These CI outputs are debug-signed for testing and installation. They are not production/release-key builds.

### Stable debug signing

CI builds used to be signed with the runner's throwaway debug key, so each run produced a different certificate and Android rejected the new APK as an update to an already-installed copy. Builds now sign with one fixed keystore, which is never committed:

- The keystore is stored base64-encoded in the `LUMA_KEYSTORE_BASE64` repository secret and decoded at build time.
- `app/build.gradle` uses it only when it is available; without it the build still works but signs with the default debug key.
- The certificate is `CN=Android Debug`, alias `androiddebugkey`, PKCS12, valid until 2056. SHA-256: `AA:7C:E1:CA:0F:B2:90:6E:76:1C:4E:46:C8:72:84:E7:BC:C3:CB:ED:41:01:1F:66:43:EB:11:62:1C:75:D8:BB`.
- Every build fails if the produced APK is not signed with that fingerprint.
- The standard debug password (`android`) applies. This is a debug key: anyone holding the file can sign a build Android will accept as an update, so treat it as build identity, not as a security boundary. A real release key is still needed before publishing outside sideloading.

For local builds, create an untracked `keystore.properties`:

```properties
storeFile=/absolute/path/to/luma-debug.keystore
storeType=PKCS12
storePassword=android
keyAlias=androiddebugkey
keyPassword=android
```

or set `keystoreBase64` to the base64 file contents instead of `storeFile`. Rotating the key permanently breaks update installs for existing users; they would have to uninstall once.

The CI checks do not replace testing on the target television. The debug unit-test task currently has no project test sources, and a successful build alone cannot confirm remote navigation or launcher behavior on a specific TV.
