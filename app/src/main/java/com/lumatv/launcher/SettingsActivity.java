package com.lumatv.launcher;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** TV remote-first, persistent launcher settings. */
public class SettingsActivity extends Activity {
    private static final int PICK_WALLPAPER = 301;
    private static final int EXPORT_BACKUP = 302;
    private static final int IMPORT_BACKUP = 303;
    private static final int COLOR_BG = Color.rgb(10, 15, 29);
    private static final int COLOR_PANEL = Color.rgb(20, 30, 49);
    private static final int COLOR_TEXT = Color.rgb(241, 245, 252);
    private static final int COLOR_MUTED = Color.rgb(162, 177, 198);
    private static final int COLOR_AQUA = Color.rgb(112, 215, 204);
    private SharedPreferences prefs;
    private LinearLayout list;
    private TextView homeState;
    private TextView accessibilityState;
    private TextView recommendationState;
    private final List<AppItem> apps = new ArrayList<>();

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        build();
    }

    @Override protected void onResume() {
        super.onResume();
        updateSystemStatus();
    }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(50), dp(26), dp(50), dp(24));
        root.setBackgroundColor(COLOR_BG);
        setContentView(root);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(62)));
        TextView title = text("LUMA TV SETTINGS", 24, COLOR_AQUA, true);
        title.setLetterSpacing(.08f);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Button done = button("DONE", true, this::finish);
        header.addView(done, new LinearLayout.LayoutParams(dp(150), dp(48)));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(12), 0, dp(18));
        scroll.addView(list);

        section("Setup checker", "See which Home app Android selected, whether Luma’s optional shortcut service is enabled, and the last recommendation refresh result.");
        homeState = text("Checking current Home app…", 15, COLOR_MUTED, false);
        accessibilityState = text("Checking Luma accessibility service…", 15, COLOR_MUTED, false);
        recommendationState = text("Checking recommendation status…", 15, COLOR_MUTED, false);
        homeState.setPadding(dp(12), dp(7), dp(12), dp(7));
        accessibilityState.setPadding(dp(12), dp(7), dp(12), dp(7));
        recommendationState.setPadding(dp(12), dp(7), dp(12), dp(7));
        list.addView(homeState, wideButtonParams());
        list.addView(accessibilityState, wideButtonParams());
        list.addView(recommendationState, wideButtonParams());

        LinearLayout homeActions = new LinearLayout(this);
        homeActions.setOrientation(LinearLayout.HORIZONTAL);
        Button setHome = button("SET LUMA AS HOME", true, this::requestDefaultHome);
        Button openHome = button("HOME SETTINGS", false, this::openHomeSettings);
        LinearLayout.LayoutParams actionHalf = new LinearLayout.LayoutParams(0, dp(52), 1);
        actionHalf.rightMargin = dp(8);
        homeActions.addView(setHome, actionHalf);
        homeActions.addView(openHome, new LinearLayout.LayoutParams(0, dp(52), 1));
        list.addView(homeActions, wideButtonParams());

        LinearLayout accessibilityActions = new LinearLayout(this);
        accessibilityActions.setOrientation(LinearLayout.HORIZONTAL);
        Button accessibility = button("ACCESSIBILITY SETTINGS", false, this::openAccessibilitySettings);
        Button appInfo = button("LUMA APP INFO", false, this::openLumaAppInfo);
        LinearLayout.LayoutParams accessHalf = new LinearLayout.LayoutParams(0, dp(52), 1);
        accessHalf.rightMargin = dp(8);
        accessibilityActions.addView(accessibility, accessHalf);
        accessibilityActions.addView(appInfo, new LinearLayout.LayoutParams(0, dp(52), 1));
        list.addView(accessibilityActions, wideButtonParams());
        Button retryCatalog = button("RETRY RECOMMENDATIONS", false, this::requestCatalogRefresh);
        list.addView(retryCatalog, wideButtonParams());

        section("Home Layout & Apps", "Choose which apps appear, arrange their order, and tune tile size.");
        toggle("Show app names", "Display each installed app label beneath its tile.", MainActivity.KEY_LABELS, true);
        addTileSize();
        addIconShape();
        addAppManager();

        section("Full-screen Recommendations", "A cinematic movie or series backdrop rotates edge-to-edge behind the top controls and transparent app icons. Featured and Popular catalogs are public feeds, not verified real-time trend charts.");
        row("Featured content mode", "Choose Recommendations or Continue Watching, use the daily schedule, or shuffle Recommendations, Continue Watching, and Trending in random order every 10 seconds.", null);
        LinearLayout contentModes = new LinearLayout(this);
        contentModes.setOrientation(LinearLayout.HORIZONTAL);
        addChoice(contentModes, "RECOMMEND", MainActivity.MODE_RECOMMENDATIONS, MainActivity.KEY_CONTENT_MODE, MainActivity.MODE_SHUFFLE_ALL);
        addChoice(contentModes, "CONTINUE", MainActivity.MODE_CONTINUE_WATCHING, MainActivity.KEY_CONTENT_MODE, MainActivity.MODE_SHUFFLE_ALL);
        addChoice(contentModes, "SCHEDULE", MainActivity.MODE_SCHEDULE, MainActivity.KEY_CONTENT_MODE, MainActivity.MODE_SHUFFLE_ALL);
        addChoice(contentModes, "SHUFFLE 3", MainActivity.MODE_SHUFFLE_ALL, MainActivity.KEY_CONTENT_MODE, MainActivity.MODE_SHUFFLE_ALL);
        list.addView(contentModes, wideButtonParams());
        addWatchPermission();
        addContentScheduleTimes();
        addCatalogRefreshInterval();
        toggle("Show recommendation slideshow", "Show or hide the full-screen movie and series backdrop.", MainActivity.KEY_HERO, true);
        toggle("Show recommendation title and description", "Turn this off to keep the full-screen artwork and hide the title, metadata, description, and progress text.", MainActivity.KEY_RECOMMENDATION_TEXT, true);
        addSlideInterval();
        addMediaFilter();
        Button refreshRecommendations = button("REFRESH RECOMMENDATIONS", false, this::requestCatalogRefresh);
        list.addView(refreshRecommendations, wideButtonParams());
        row("Online catalog", "Recommendations use Cinemeta Featured catalogs; Trending uses Cinemeta Popular catalogs. These public catalogs are not verified real-time global trend charts. Continue Watching reads Android TV Watch Next items published by installed streaming apps; providers that do not publish resume data will not appear.", null);
        row("Catalog cache status", catalogCacheStatus(), null);

        section("Wallpapers", "Use a photo stored on this TV. The image is saved locally as a persistent document reference.");
        addWallpaperButtons();
        addDimSlider();

        section("Appearance & Focus", "Choose how the selected Home app is highlighted for remote navigation.");
        row("Home app focus style", "Glass keeps the app icon visible beneath a soft translucent highlight and removes the outline. Outline restores the aqua border.", null);
        LinearLayout focusStyles = new LinearLayout(this);
        focusStyles.setOrientation(LinearLayout.HORIZONTAL);
        addChoice(focusStyles, "GLASS · NO LINE", 0, MainActivity.KEY_FOCUS_STYLE, 0);
        addChoice(focusStyles, "AQUA OUTLINE", 1, MainActivity.KEY_FOCUS_STYLE, 0);
        list.addView(focusStyles, wideButtonParams());
        toggle("Emphasize focused app", "Use a gentle scale animation on the selected app.", "focus_emphasis", true);

        section("Icons", "Choose how installed app logos are drawn on Home and in All Apps. A style chosen here applies to every app; press and hold a single app to override just that one.");
        addIconStyle();
        row("Change icon size from an app", "Press and hold any app on Home or All Apps, choose \u2018App icon size\u2019, then select Small, Medium, or Large. This shared size applies across both screens. You can also change it here under Home Layout & Apps.", null);
        row("Your own PNG files", "Home only: press and hold an app and choose \u2018Choose transparent PNG icon\u2019 to select your own image. That choice clears any glass or mono treatment for the app so the PNG shows as-is, and it still follows the icon shape and size settings.", null);
        section("Clock & Widgets", "Configure the clock visible on the home screen.");
        toggle("Show clock", "Show or hide the clock in the top bar.", MainActivity.KEY_CLOCK, true);
        toggle("Use 24-hour clock", "Display time in 24-hour format.", MainActivity.KEY_CLOCK_24, false);
        row("Weather widgets", "Not available yet: no weather provider or forecast data is connected.", null);

        section("Folders", "Apps are currently arranged in horizontal rows; app folders are not implemented yet.");
        row("App folders", "Not available in this preview build.", null);

        section("Home & Accessibility help", "Use the Setup checker above for current status and direct system links.");
        row("Accessibility shortcut privacy", "When enabled and assigned, this service opens Luma only after your shortcut activation. It does not read screen content or control other apps.", null);
        row("If accessibility is off or blocked", "On Android 13 or newer, open Luma App info, select the three-dot menu, choose Allow restricted settings, then return and enable Luma under Accessibility. This is a system security approval; Luma cannot enable it for you.", null);
        row("Button Mapper and default Home", "Button Mapper can assign the remote Home key to open Luma, but this does not make Luma Android's default Home app or guarantee it opens after restart. To change the real default, select Luma in Home Settings if the TV allows it. Firmware may block third-party Home apps.", null);
        row("If Button Mapper does not open Luma", "In Button Mapper, assign the Home button to launch an app and select Luma TV. Button Mapper's available actions vary by version. Test the mapped button after saving; Android or TV firmware can still intercept Home.", null);

        section("Backup & Restore", "Export these Luma TV preferences to a file, or restore a prior Luma settings backup.");
        LinearLayout backupRow = new LinearLayout(this);
        backupRow.setOrientation(LinearLayout.HORIZONTAL);
        Button export = button("EXPORT SETTINGS", false, () -> chooseBackupExport());
        Button restore = button("RESTORE SETTINGS", false, () -> chooseBackupImport());
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, dp(52), 1);
        half.rightMargin = dp(10);
        backupRow.addView(export, half);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0, dp(52), 1);
        backupRow.addView(restore, half2);
        list.addView(backupRow, wideButtonParams());
        root.post(() -> {
            View initialFocus = findFirstFocusable(list);
            if (initialFocus == null || !initialFocus.requestFocus()) done.requestFocus();
        });
    }

    private View findFirstFocusable(View view) {
        if (view.isFocusable()) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findFirstFocusable(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private void requestDefaultHome() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                RoleManager roles = getSystemService(RoleManager.class);
                if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 41);
                    return;
                }
            }
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        } catch (RuntimeException e) {
            Toast.makeText(this, "Android or TV firmware did not open Home selection. Try the system Home settings.", Toast.LENGTH_LONG).show();
        }
    }

    private void openHomeSettings() {
        try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
        catch (RuntimeException e) { Toast.makeText(this, "Home settings are unavailable on this TV.", Toast.LENGTH_LONG).show(); }
    }

    private void requestCatalogRefresh() {
        prefs.edit().putBoolean(MainActivity.KEY_REFRESH_REQUEST, true)
            .putString(MainActivity.KEY_CATALOG_STATUS, "Refresh queued")
            .putLong(MainActivity.KEY_CATALOG_STATUS_TIME, System.currentTimeMillis()).apply();
        Toast.makeText(this, "Luma will retry the catalog when you return home.", Toast.LENGTH_LONG).show();
        finish();
    }

    private void openAccessibilitySettings() {
        try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
        catch (RuntimeException e) {
            Toast.makeText(this, "Accessibility Settings are unavailable on this TV.", Toast.LENGTH_LONG).show();
        }
    }

    private void openLumaAppInfo() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException e) {
            Toast.makeText(this, "Luma App info is unavailable on this TV.", Toast.LENGTH_LONG).show();
        }
    }

    private void reportHomeRoleResult() {
        if (isLumaResolvedHome()) {
            Toast.makeText(this, "Android currently resolves Home to Luma. Test the TV remote Home key; firmware can still intercept it.", Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle("Home selection was not applied")
            .setMessage("This TV did not grant Luma the Home role. Open the TV’s Home app settings and select Luma if it is listed. Some TV firmware only allows its built-in launcher.")
            .setPositiveButton("OPEN HOME SETTINGS", (d, w) -> openHomeSettings())
            .setNegativeButton("CLOSE", null)
            .show();
    }

    private boolean isLumaResolvedHome() {
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo resolved = getPackageManager().resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
            return resolved != null && resolved.activityInfo != null
                && getPackageName().equals(resolved.activityInfo.packageName);
        } catch (RuntimeException ignored) { return false; }
    }

    private void updateSystemStatus() {
        if (homeState != null) {
            try {
                ResolveInfo resolved = getPackageManager().resolveActivity(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
                String label = resolved == null || resolved.activityInfo == null ? "No Home app was resolved"
                    : String.valueOf(resolved.loadLabel(getPackageManager()));
                boolean luma = resolved != null && resolved.activityInfo != null
                    && getPackageName().equals(resolved.activityInfo.packageName);
                homeState.setText(luma ? "Current Android Home app: Luma TV. Test the remote Home key; firmware can still intercept it."
                    : "Current Android Home app: " + label + ". Luma is not the selected Home app.");
                homeState.setTextColor(luma ? COLOR_AQUA : COLOR_MUTED);
            } catch (RuntimeException e) { homeState.setText("Could not read the current Android Home app."); }
        }
        if (accessibilityState != null) {
            boolean enabled = false;
            try {
                AccessibilityManager manager = (AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE);
                if (manager != null) {
                    for (AccessibilityServiceInfo info : manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
                        ResolveInfo service = info.getResolveInfo();
                        if (service != null && service.serviceInfo != null
                            && getPackageName().equals(service.serviceInfo.packageName)
                            && (getPackageName() + ".LauncherShortcutService").equals(service.serviceInfo.name)) {
                            enabled = true;
                            break;
                        }
                    }
                }
            } catch (RuntimeException ignored) { }
            accessibilityState.setText(enabled ? "Luma accessibility service: enabled. The system shortcut may still need assignment."
                : "Luma accessibility service: off or blocked. Use App info to allow restricted settings, then turn it on in Accessibility.");
            accessibilityState.setTextColor(enabled ? COLOR_AQUA : COLOR_MUTED);
        }
        updateRecommendationSetupStatus();
    }

    private void updateRecommendationSetupStatus() {
        if (recommendationState == null) return;
        String status = prefs.getString(MainActivity.KEY_CATALOG_STATUS, "");
        boolean hasCache = !prefs.getString(MainActivity.KEY_POPULAR_CACHE, "").isEmpty();
        if (status == null || status.isEmpty()) {
            recommendationState.setText(hasCache
                ? "Recommendations: saved titles are available; no recent refresh result is recorded."
                : "Recommendations: not checked yet. Connect the TV to the internet and tap Retry.");
            recommendationState.setTextColor(hasCache ? COLOR_AQUA : COLOR_MUTED);
            return;
        }
        long at = prefs.getLong(MainActivity.KEY_CATALOG_STATUS_TIME, 0L);
        String age = at <= 0 ? "" : " · " + relativeAge(at);
        recommendationState.setText("Recommendations: " + status + age
            + (hasCache ? " · saved titles available" : " · no saved titles"));
        boolean issue = status.contains("Could not") || status.contains("Offline") || status.contains("Partially");
        recommendationState.setTextColor(issue ? COLOR_MUTED : COLOR_AQUA);
    }

    private String relativeAge(long time) {
        long minutes = Math.max(0, (System.currentTimeMillis() - time) / 60_000L);
        if (minutes < 1) return "just now";
        if (minutes < 60) return minutes + " min ago";
        long hours = minutes / 60;
        if (hours < 24) return hours + " h ago";
        return (hours / 24) + " d ago";
    }

    private void section(String title, String description) {
        TextView heading = text(title, 22, COLOR_AQUA, true);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = dp(23);
        hp.bottomMargin = dp(4);
        list.addView(heading, hp);
        TextView desc = text(description, 15, COLOR_MUTED, false);
        desc.setPadding(0, 0, 0, dp(9));
        list.addView(desc);
    }

    private void toggle(String title, String explanation, String key, boolean defaultValue) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(16), dp(7), dp(16), dp(7));
        item.setBackground(round(COLOR_PANEL, Color.argb(75, 180, 205, 225)));
        TextView label = text(title + "\n" + explanation, 16, COLOR_TEXT, true);
        label.setMaxLines(3);
        item.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        boolean value = prefs.getBoolean(key, defaultValue);
        Button toggle = button(value ? "ON" : "OFF", value, () -> {
            boolean next = !prefs.getBoolean(key, defaultValue);
            prefs.edit().putBoolean(key, next).apply();
            Button self = (Button) item.getChildAt(1);
            self.setText(next ? "ON" : "OFF");
            self.setActivated(next);
            self.setBackground(round(next ? Color.rgb(41, 91, 91) : Color.rgb(48, 57, 73), COLOR_AQUA));
            self.setTextColor(next ? COLOR_AQUA : COLOR_MUTED);
        });
        item.addView(toggle, new LinearLayout.LayoutParams(dp(110), dp(46)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(76));
        p.bottomMargin = dp(7);
        list.addView(item, p);
    }

    private void addTileSize() {
        row("App tile size", "Small, medium, or large icons. One choice resizes app icons on both the Home dock and All Apps grid.", null);
        LinearLayout choices = new LinearLayout(this);
        choices.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {"SMALL", "MEDIUM", "LARGE"};
        int[] values = {100, 126, 162};
        for (int i = 0; i < names.length; i++) {
            final int value = values[i];
            Button b = button(names[i], prefs.getInt(MainActivity.KEY_ICON_SIZE, 126) == value, () -> {
                prefs.edit().putInt(MainActivity.KEY_ICON_SIZE, value).apply();
                for (int j = 0; j < choices.getChildCount(); j++) {
                    Button child = (Button) choices.getChildAt(j);
                    boolean selected = ((Integer) child.getTag()) == value;
                    child.setActivated(selected);
                    child.setTextColor(selected ? COLOR_AQUA : COLOR_TEXT);
                    child.setBackground(round(selected ? Color.rgb(41, 91, 91) : COLOR_PANEL, selected ? COLOR_AQUA : Color.argb(75, 180, 205, 225)));
                }
            });
            b.setTag(value);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, dp(48), 1);
            cp.rightMargin = dp(8);
            choices.addView(b, cp);
        }
        list.addView(choices, wideButtonParams());
    }

    private void addIconStyle() {
        row("App icon style", "Color tile keeps each app's colours on a frosted rounded tile. White tile is the most uniform: one frosted tile for every app with the logo drawn as a white mark at a shared optical size, so wordmarks and square marks finally line up. White glass leaves the mark floating with no tile, and Mono aqua tints that mark soft aqua.", null);
        int current = prefs.getInt(MainActivity.KEY_ICON_STYLE, LauncherIconPack.STYLE_ORIGINAL);
        String[] shortNames = {"ORIGINAL", "WHITE GLASS", "COLOR TILE", "WHITE TILE", "MONO AQUA"};
        int[] order = LauncherIconPack.STYLE_ORDER;
        for (int start = 0; start < order.length; start += 3) {
            LinearLayout rowView = new LinearLayout(this);
            rowView.setOrientation(LinearLayout.HORIZONTAL);
            int end = Math.min(order.length, start + 3);
            for (int i = start; i < end; i++) {
                final int value = order[i];
                Button b = button(shortNames[i], current == value, () -> LauncherIconPack.applyStyleToAll(this, value, this::recreate));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1);
                lp.rightMargin = dp(8);
                rowView.addView(b, lp);
            }
            for (int i = end; i < start + 3; i++) {
                View filler = new View(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1);
                lp.rightMargin = dp(8);
                rowView.addView(filler, lp);
            }
            LinearLayout.LayoutParams rowLp = wideButtonParams();
            rowLp.topMargin = dp(start == 0 ? 6 : 8);
            list.addView(rowView, rowLp);
        }
    }

    private void addIconShape() {
        row("App icon shape", "Rounded square, circle, or square. The shape clips every dock icon on Home and in All Apps, and works with the white glass treatment or a custom PNG.", null);
        LinearLayout shapes = new LinearLayout(this);
        shapes.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {"ROUNDED", "CIRCLE", "SQUARE"};
        int current = prefs.getInt(MainActivity.KEY_ICON_SHAPE, 0);
        for (int i = 0; i < names.length; i++) {
            final int value = i;
            Button b = button(names[i], current == i, () -> {
                prefs.edit().putInt(MainActivity.KEY_ICON_SHAPE, value).apply();
                for (int j = 0; j < shapes.getChildCount(); j++) {
                    Button child = (Button) shapes.getChildAt(j);
                    boolean selected = ((Integer) child.getTag()) == value;
                    child.setActivated(selected);
                    child.setTextColor(selected ? COLOR_AQUA : COLOR_TEXT);
                    child.setBackground(round(selected ? Color.rgb(41, 91, 91) : COLOR_PANEL, selected ? COLOR_AQUA : Color.argb(75, 180, 205, 225)));
                }
            });
            b.setTag(value);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1);
            lp.rightMargin = dp(8);
            shapes.addView(b, lp);
        }
        list.addView(shapes, wideButtonParams());
    }

    private boolean watchPermissionGranted() {
        try { return checkSelfPermission("android.permission.READ_TV_LISTINGS") == PackageManager.PERMISSION_GRANTED; }
        catch (RuntimeException e) { return false; }
    }

    private void addWatchPermission() {
        final boolean granted = watchPermissionGranted();
        row("Continue Watching permission", granted
            ? "Granted. Luma can read resume items from TV apps that publish them to Android TV Watch Next. Apps that never publish resume data still cannot appear."
            : "Android blocks all resume data until Luma holds the TV listings permission, which is why Continue Watching can sit empty. Allow it here once; the prompt is a normal Android permission dialog.", null);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button allow = button(granted ? "PERMISSION GRANTED" : "ALLOW TV LISTINGS", granted, () -> {
            if (granted) return;
            try { requestPermissions(new String[]{"android.permission.READ_TV_LISTINGS"}, 501); }
            catch (RuntimeException e) {
                Toast.makeText(this, "This TV cannot show the dialog. Allow TV listings for Luma in TV Settings.", Toast.LENGTH_LONG).show();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1);
        lp.rightMargin = dp(8);
        actions.addView(allow, lp);
        Button appInfo = button("LUMA APP INFO", false, () -> {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
            catch (RuntimeException ignored) { }
        });
        actions.addView(appInfo, new LinearLayout.LayoutParams(0, dp(48), 1));
        list.addView(actions, wideButtonParams());
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request != 501) return;
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        Toast.makeText(this, granted ? "Continue Watching can now read TV resume items." : "Permission denied. Android will not show the dialog again; use Luma app info > Permissions.", Toast.LENGTH_LONG).show();
        recreate();
    }

    private void addContentScheduleTimes() {
        row("Daily schedule", "Recommendations run from their start time until Continue Watching starts. Continue Watching runs until the next Recommendations start time, including overnight.", null);
        LinearLayout times = new LinearLayout(this);
        times.setOrientation(LinearLayout.HORIZONTAL);
        Button recommendations = button("PICKS START · " + formatMinute(prefs.getInt(MainActivity.KEY_RECOMMENDATION_START_MINUTE, 8 * 60)), false, () -> { });
        Button continueWatching = button("CONTINUE START · " + formatMinute(prefs.getInt(MainActivity.KEY_CONTINUE_START_MINUTE, 20 * 60)), false, () -> { });
        recommendations.setOnClickListener(v -> showTimePicker(MainActivity.KEY_RECOMMENDATION_START_MINUTE, 8 * 60, recommendations, "PICKS START · "));
        continueWatching.setOnClickListener(v -> showTimePicker(MainActivity.KEY_CONTINUE_START_MINUTE, 20 * 60, continueWatching, "CONTINUE START · "));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1);
        p.rightMargin = dp(8);
        times.addView(recommendations, p);
        times.addView(continueWatching, new LinearLayout.LayoutParams(0, dp(48), 1));
        list.addView(times, wideButtonParams());
    }

    private void showTimePicker(String key, int defaultValue, Button target, String prefix) {
        int minutes = prefs.getInt(key, defaultValue);
        new TimePickerDialog(this, (picker, hour, minute) -> {
            int value = hour * 60 + minute;
            prefs.edit().putInt(key, value).apply();
            target.setText(prefix + formatMinute(value));
        }, minutes / 60, minutes % 60, true).show();
    }

    private String formatMinute(int value) {
        return String.format(java.util.Locale.getDefault(), "%02d:%02d", value / 60, value % 60);
    }

    private void addCatalogRefreshInterval() {
        row("Refresh recommendations", "Check the online popularity catalog at this interval while Luma is open and whenever you return Home. A faster check does not make the source a live global chart.", null);
        LinearLayout intervals = new LinearLayout(this);
        intervals.setOrientation(LinearLayout.HORIZONTAL);
        addChoice(intervals, "1 HOUR", 1, MainActivity.KEY_POPULAR_REFRESH_HOURS, 2);
        addChoice(intervals, "2 HOURS", 2, MainActivity.KEY_POPULAR_REFRESH_HOURS, 2);
        addChoice(intervals, "6 HOURS", 6, MainActivity.KEY_POPULAR_REFRESH_HOURS, 2);
        list.addView(intervals, wideButtonParams());
    }

    private void addSlideInterval() {
        row("Slide interval", "Choose how long a single-mode title stays on screen. Shuffle 3 always switches sources every 10 seconds.", null);
        LinearLayout choices = new LinearLayout(this);
        choices.setOrientation(LinearLayout.HORIZONTAL);
        addChoice(choices, "10 SECONDS", 10, MainActivity.KEY_SLIDE_INTERVAL_SECONDS, 10);
        addChoice(choices, "15 SECONDS", 15, MainActivity.KEY_SLIDE_INTERVAL_SECONDS, 10);
        list.addView(choices, wideButtonParams());
    }

    private void addMediaFilter() {
        row("Catalog type", "Show all recommendations or limit the slideshow to movies or series.", null);
        LinearLayout choices = new LinearLayout(this);
        choices.setOrientation(LinearLayout.HORIZONTAL);
        addChoice(choices, "ALL", 0, MainActivity.KEY_MEDIA_FILTER, 0);
        addChoice(choices, "MOVIES", 1, MainActivity.KEY_MEDIA_FILTER, 0);
        addChoice(choices, "SERIES", 2, MainActivity.KEY_MEDIA_FILTER, 0);
        list.addView(choices, wideButtonParams());
    }

    private void addChoice(LinearLayout choices, String label, int value, String key, int defaultValue) {
        Button choice = button(label, prefs.getInt(key, defaultValue) == value, () -> {
            prefs.edit().putInt(key, value).apply();
            for (int i = 0; i < choices.getChildCount(); i++) {
                Button other = (Button) choices.getChildAt(i);
                boolean selected = ((Integer) other.getTag()) == value;
                other.setActivated(selected);
                other.setTextColor(selected ? COLOR_AQUA : COLOR_TEXT);
                other.setBackground(round(selected ? Color.rgb(41, 91, 91) : COLOR_PANEL, selected ? COLOR_AQUA : Color.argb(75, 180, 205, 225)));
            }
        });
        choice.setTag(value);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, dp(48), 1);
        cp.rightMargin = dp(8);
        choices.addView(choice, cp);
    }

    private void addWallpaperButtons() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button choose = button("CHOOSE WALLPAPER", true, () -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(intent, PICK_WALLPAPER);
        });
        Button clear = button("USE DEFAULT", false, () -> {
            prefs.edit().remove(MainActivity.KEY_WALLPAPER_URI).apply();
            Toast.makeText(this, "Default Luma background restored.", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), 1);
        p.rightMargin = dp(10);
        row.addView(choose, p);
        row.addView(clear, new LinearLayout.LayoutParams(0, dp(52), 1));
        list.addView(row, wideButtonParams());
    }

    private void addDimSlider() {
        row("Wallpaper brightness", "Adjust the dark overlay from 0% to 70% to keep app tiles legible.", null);
        SeekBar bar = new SeekBar(this);
        bar.setMax(70);
        bar.setProgress(prefs.getInt(MainActivity.KEY_WALLPAPER_DIM, 30));
        bar.setContentDescription("Wallpaper dim level");
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) prefs.edit().putInt(MainActivity.KEY_WALLPAPER_DIM, progress).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        list.addView(bar, wideButtonParams());
    }

    private void addAppManager() {
        loadApps();
        row("App visibility and order", "Hide apps you do not use. Move up/down to change the home-row order.", null);
        for (int i = 0; i < apps.size(); i++) {
            AppItem item = apps.get(i);
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setPadding(dp(12), dp(4), dp(10), dp(4));
            line.setBackground(round(COLOR_PANEL, Color.argb(70, 180, 205, 225)));
            TextView appName = text(item.label, 16, COLOR_TEXT, true);
            appName.setMaxLines(1);
            line.addView(appName, new LinearLayout.LayoutParams(0, -2, 1));
            Button up = button("▲", false, () -> moveApp(item.packageName, -1));
            Button down = button("▼", false, () -> moveApp(item.packageName, 1));
            up.setTag("move-up:" + item.packageName);
            down.setTag("move-down:" + item.packageName);
            line.addView(up, new LinearLayout.LayoutParams(dp(54), dp(42)));
            line.addView(down, new LinearLayout.LayoutParams(dp(54), dp(42)));
            boolean hidden = hiddenPackages().contains(item.packageName);
            Button visibility = button(hidden ? "HIDDEN" : "SHOWN", !hidden, () -> {
                Set<String> set = hiddenPackages();
                if (set.contains(item.packageName)) set.remove(item.packageName); else set.add(item.packageName);
                prefs.edit().putString(MainActivity.KEY_HIDDEN_APPS, join(set)).apply();
                visibilityRefresh();
            });
            visibility.setTag("visibility:" + item.packageName);
            line.addView(visibility, new LinearLayout.LayoutParams(dp(110), dp(42)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(58));
            lp.bottomMargin = dp(6);
            list.addView(line, lp);
        }
        if (apps.isEmpty()) row("No launchable apps found", "Install apps from TV Settings to populate this list.", null);
    }

    private void visibilityRefresh() {
        for (AppItem app : apps) {
            View v = list.findViewWithTag("visibility:" + app.packageName);
            if (v instanceof Button) {
                boolean hidden = hiddenPackages().contains(app.packageName);
                Button button = (Button) v;
                button.setText(hidden ? "HIDDEN" : "SHOWN");
                button.setActivated(!hidden);
                button.setTextColor(hidden ? COLOR_MUTED : COLOR_AQUA);
                button.setBackground(round(hidden ? Color.rgb(48, 57, 73) : Color.rgb(41, 91, 91), hidden ? Color.argb(75, 180, 205, 225) : COLOR_AQUA));
            }
        }
    }

    private void loadApps() {
        apps.clear();
        PackageManager pm = getPackageManager();
        Intent leanback = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = new ArrayList<>();
        found.addAll(pm.queryIntentActivities(leanback, 0));
        found.addAll(pm.queryIntentActivities(launcher, 0));
        Collections.sort(found, new Comparator<ResolveInfo>() {
            @Override public int compare(ResolveInfo a, ResolveInfo b) { return String.valueOf(a.loadLabel(pm)).compareToIgnoreCase(String.valueOf(b.loadLabel(pm))); }
        });
        Set<String> seen = new HashSet<>();
        for (ResolveInfo r : found) {
            if (r.activityInfo == null) continue;
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || seen.contains(pkg) || !r.activityInfo.exported) continue;
            seen.add(pkg);
            apps.add(new AppItem(pkg, String.valueOf(r.loadLabel(pm))));
        }
        List<String> order = split(prefs.getString(MainActivity.KEY_APP_ORDER, ""));
        Collections.sort(apps, (a, b) -> {
            int ai = order.indexOf(a.packageName), bi = order.indexOf(b.packageName);
            if (ai < 0) ai = Integer.MAX_VALUE;
            if (bi < 0) bi = Integer.MAX_VALUE;
            if (ai != bi) return Integer.compare(ai, bi);
            return a.label.compareToIgnoreCase(b.label);
        });
    }

    private void moveApp(String packageName, int direction) {
        loadApps();
        int index = -1;
        for (int i = 0; i < apps.size(); i++) if (apps.get(i).packageName.equals(packageName)) index = i;
        int target = index + direction;
        if (index < 0 || target < 0 || target >= apps.size()) return;
        Collections.swap(apps, index, target);
        List<String> order = new ArrayList<>();
        for (AppItem app : apps) order.add(app.packageName);
        prefs.edit().putString(MainActivity.KEY_APP_ORDER, join(order)).apply();
        Toast.makeText(this, "App order saved. Back out to see the updated home row.", Toast.LENGTH_SHORT).show();
        rebuildPreservingScroll("move-" + (direction < 0 ? "up:" : "down:") + packageName);
    }

    private void rebuildPreservingScroll(String focusTag) {
        ScrollView oldScroll = (ScrollView) list.getParent();
        int y = oldScroll.getScrollY();
        build();
        ScrollView newScroll = (ScrollView) list.getParent();
        newScroll.post(() -> {
            newScroll.scrollTo(0, y);
            View focus = list.findViewWithTag(focusTag);
            if (focus != null) focus.requestFocus();
        });
    }

    private Set<String> hiddenPackages() { return new HashSet<>(split(prefs.getString(MainActivity.KEY_HIDDEN_APPS, ""))); }
    private List<String> split(String s) {
        List<String> out = new ArrayList<>();
        if (s != null) for (String value : s.split("\\n")) if (!value.trim().isEmpty() && !out.contains(value)) out.add(value);
        return out;
    }
    private String join(Iterable<String> values) {
        StringBuilder b = new StringBuilder();
        for (String value : values) { if (b.length() > 0) b.append('\n'); b.append(value); }
        return b.toString();
    }

    private void row(String title, String description, View action) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setPadding(dp(15), dp(11), dp(15), dp(11));
        item.setBackground(round(COLOR_PANEL, Color.argb(75, 180, 205, 225)));
        item.addView(text(title, 17, COLOR_TEXT, true));
        TextView detail = text(description, 14, COLOR_MUTED, false);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, -2);
        dp.topMargin = dp(4);
        item.addView(detail, dp);
        if (action != null) item.addView(action);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(7);
        list.addView(item, lp);
    }

    private void chooseBackupExport() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "luma-tv-settings.json");
        startActivityForResult(intent, EXPORT_BACKUP);
    }

    private void chooseBackupImport() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, IMPORT_BACKUP);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 41) {
            reportHomeRoleResult();
            return;
        }
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            if (request == PICK_WALLPAPER) {
                if ((data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0) {
                    try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (RuntimeException ignored) { }
                }
                prefs.edit().putString(MainActivity.KEY_WALLPAPER_URI, uri.toString()).apply();
                Toast.makeText(this, "Wallpaper saved. Return to the home screen to preview it.", Toast.LENGTH_LONG).show();
            } else if (request == EXPORT_BACKUP) {
                JSONObject json = new JSONObject();
                json.put("format", "luma-tv-settings");
                json.put("version", 1);
                JSONObject values = new JSONObject();
                for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) values.put(entry.getKey(), entry.getValue());
                json.put("preferences", values);
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (out == null) throw new IllegalStateException("File could not be opened");
                    out.write(json.toString(2).getBytes(StandardCharsets.UTF_8));
                }
                Toast.makeText(this, "Luma settings backup exported.", Toast.LENGTH_LONG).show();
            } else if (request == IMPORT_BACKUP) {
                StringBuilder text = new StringBuilder();
                java.io.InputStream input = getContentResolver().openInputStream(uri);
                if (input == null) throw new IllegalStateException("The selected file could not be opened");
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (text.length() + line.length() > 2 * 1024 * 1024) throw new IllegalArgumentException("Backup file is too large");
                        text.append(line);
                    }
                }
                JSONObject json = new JSONObject(text.toString());
                if (!"luma-tv-settings".equals(json.optString("format"))) throw new IllegalArgumentException("This is not a Luma TV settings backup");
                int version = json.optInt("version", -1);
                if (version != 1) throw new IllegalArgumentException("This backup version is not supported");
                JSONObject values = json.optJSONObject("preferences");
                if (values == null || values.length() == 0 || values.length() > 1000) throw new IllegalArgumentException("The backup has no valid preferences");
                validateBackupValues(values);
                showRestorePreview(values, version);
            }
        } catch (Exception e) {
            Toast.makeText(this, "Could not process this file: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private String catalogCacheStatus() {
        String cache = prefs.getString(MainActivity.KEY_POPULAR_CACHE, "");
        if (cache == null || cache.isEmpty()) return "No saved recommendations yet. Use Refresh Recommendations while the TV is online.";
        long last = prefs.getLong(MainActivity.KEY_POPULAR_REFRESH, 0L);
        if (last <= 0) return "Saved recommendations are available; refresh time is unknown.";
        long hours = Math.max(0, (System.currentTimeMillis() - last) / (60L * 60L * 1000L));
        return hours == 0 ? "Saved recommendations available · updated within the last hour."
            : "Saved recommendations available · updated " + hours + " hour" + (hours == 1 ? "" : "s") + " ago.";
    }

    private void validateBackupValues(JSONObject values) throws Exception {
        java.util.Iterator<String> keys = values.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = values.get(key);
            if (key.trim().isEmpty() || value == JSONObject.NULL
                || !(value instanceof Boolean || value instanceof Number || value instanceof String)) {
                throw new IllegalArgumentException("The backup contains an unsupported setting value");
            }
            if (value instanceof Number) {
                double number = ((Number) value).doubleValue();
                if (Double.isNaN(number) || Double.isInfinite(number)) throw new IllegalArgumentException("The backup contains an invalid number");
                if (!(value instanceof Integer || value instanceof Long) && Math.abs(number) > Float.MAX_VALUE)
                    throw new IllegalArgumentException("The backup contains a number that is too large");
            }
        }
    }

    private void showRestorePreview(JSONObject values, int version) {
        new AlertDialog.Builder(this)
            .setTitle("Preview settings restore")
            .setMessage("Luma backup version " + version + " contains " + values.length()
                + " settings. Restoring replaces the current Luma preferences. Nothing will change unless you choose Restore.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Restore", (dialog, which) -> applyBackupValues(values))
            .show();
    }

    private void applyBackupValues(JSONObject values) {
        SharedPreferences.Editor editor = prefs.edit().clear();
        java.util.Iterator<String> keys = values.keys();
        try {
            while (keys.hasNext()) {
                String key = keys.next();
                Object value = values.get(key);
                if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
                else if (value instanceof Integer) editor.putInt(key, (Integer) value);
                else if (value instanceof Long) editor.putLong(key, (Long) value);
                else if (value instanceof Number) editor.putFloat(key, ((Number) value).floatValue());
                else if (value instanceof String) editor.putString(key, (String) value);
            }
            if (!editor.commit()) throw new IllegalStateException("Settings could not be saved");
            Toast.makeText(this, "Settings restored. Return home to apply everything.", Toast.LENGTH_LONG).show();
            build();
        } catch (Exception e) {
            Toast.makeText(this, "Restore failed; check the selected backup file.", Toast.LENGTH_LONG).show();
        }
    }

    private Button button(String label, boolean selected, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setTextColor(selected ? COLOR_AQUA : COLOR_TEXT);
        b.setActivated(selected);
        b.setFocusable(true);
        b.setBackground(round(selected ? Color.rgb(41, 91, 91) : COLOR_PANEL, selected ? COLOR_AQUA : Color.argb(75, 180, 205, 225)));
        b.setOnFocusChangeListener((v, focus) -> {
            v.setScaleX(focus ? 1.035f : 1f);
            v.setScaleY(focus ? 1.035f : 1f);
            boolean active = v.isActivated();
            v.setBackground(round(focus ? Color.rgb(39, 67, 89) : (active ? Color.rgb(41, 91, 91) : COLOR_PANEL), focus ? COLOR_AQUA : Color.argb(75, 180, 205, 225)));
            ((Button) v).setTextColor(focus || active ? COLOR_AQUA : COLOR_TEXT);
        });
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void row(String title, String description, View action, boolean ignored) { row(title, description, action); }
    private LinearLayout.LayoutParams wideButtonParams() { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.bottomMargin = dp(8); return p; }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextColor(color); t.setTextSize(size); if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t;
    }
    private android.graphics.drawable.GradientDrawable round(int color, int strokeColor) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(12)); d.setStroke(dp(1), strokeColor); return d;
    }
    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + .5f); }

    private static final class AppItem {
        final String packageName; final String label;
        AppItem(String packageName, String label) { this.packageName = packageName; this.label = label; }
    }
}
