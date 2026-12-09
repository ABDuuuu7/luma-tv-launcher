package com.lumatv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Installed application grid with remote-first favorite management. */
public class AllAppsActivity extends Activity {
    private static final int COLOR_BG = Color.rgb(10, 15, 29);
    private static final int COLOR_PANEL = Color.rgb(20, 30, 49);
    private static final int COLOR_TEXT = Color.rgb(241, 245, 252);
    private static final int COLOR_MUTED = Color.rgb(162, 177, 198);
    private static final int COLOR_AQUA = Color.rgb(112, 215, 204);

    private SharedPreferences prefs;
    private GridLayout grid;
    private int columns;
    private String requestedFocusPackage;
    private final List<AppItem> apps = new ArrayList<>();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        build();
    }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(42), dp(22), dp(42), dp(20));
        root.setBackgroundColor(COLOR_BG);
        setContentView(root);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(54)));
        TextView title = text("ALL APPS", 23, COLOR_TEXT, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Button back = button("BACK", () -> finish());
        header.addView(back, new LinearLayout.LayoutParams(dp(112), dp(40)));

        TextView hint = text("Select an app to open it · Press and hold for favorites, white-glass icons, and size", 14, COLOR_MUTED, false);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(-1, -2);
        hintLp.topMargin = dp(3);
        hintLp.bottomMargin = dp(14);
        root.addView(hint, hintLp);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        grid = new GridLayout(this);
        grid.setAlignmentMode(GridLayout.ALIGN_BOUNDS);
        grid.setUseDefaultMargins(false);
        columns = Math.max(4, Math.min(7, getResources().getDisplayMetrics().widthPixels / Math.max(1, dp(170))));
        grid.setColumnCount(columns);
        scroll.addView(grid, new ScrollView.LayoutParams(-1, -2));
        loadApps();
        populateGrid();
    }

    private void loadApps() {
        apps.clear();
        PackageManager pm = getPackageManager();
        List<ResolveInfo> found = new ArrayList<>();
        collect(pm, found, Intent.CATEGORY_LEANBACK_LAUNCHER);
        collect(pm, found, Intent.CATEGORY_LAUNCHER);
        Collections.sort(found, (a, b) -> String.valueOf(a.loadLabel(pm)).compareToIgnoreCase(String.valueOf(b.loadLabel(pm))));
        Set<String> seen = new HashSet<>();
        for (ResolveInfo info : found) {
            if (info.activityInfo == null || !info.activityInfo.exported) continue;
            String packageName = info.activityInfo.packageName;
            if (packageName.equals(getPackageName()) || !seen.add(packageName)) continue;
            apps.add(new AppItem(packageName, String.valueOf(info.loadLabel(pm))));
        }
    }

    private void collect(PackageManager pm, List<ResolveInfo> into, String category) {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
        List<ResolveInfo> results = pm.queryIntentActivities(query, 0);
        for (ResolveInfo info : results) if (info.activityInfo != null && info.activityInfo.exported) into.add(info);
    }

    private void populateGrid() {
        if (grid == null) return;
        grid.removeAllViews();
        Set<String> hidden = hiddenApps();
        PackageManager pm = getPackageManager();
        for (int i = 0; i < apps.size(); i++) {
            AppItem app = apps.get(i);
            boolean favorite = !hidden.contains(app.packageName);
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(dp(8), dp(8), dp(8), dp(6));
            tile.setFocusable(true);
            tile.setClickable(true);
            tile.setTag(app.packageName);
            tile.setBackground(round(Color.TRANSPARENT, Color.TRANSPARENT, 0));

            ImageView icon = new ImageView(this);
            Drawable installedIcon;
            try { installedIcon = pm.getApplicationIcon(app.packageName); }
            catch (PackageManager.NameNotFoundException e) { installedIcon = getDrawable(android.R.drawable.sym_def_app_icon); }
            icon.setImageDrawable(LauncherIconPack.resolve(this, app.packageName, app.label, installedIcon));
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int sizeSetting = prefs.getInt(MainActivity.KEY_ICON_SIZE, 126);
            int iconSizeDp = Math.max(72, Math.min(104, Math.round(sizeSetting * .62f)));
            tile.addView(icon, new LinearLayout.LayoutParams(dp(iconSizeDp), dp(iconSizeDp)));

            TextView name = text(app.label, 14, COLOR_TEXT, true);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(1);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-1, dp(24));
            nameLp.topMargin = dp(5);
            tile.addView(name, nameLp);

            TextView status = text(favorite ? "ON HOME" : "ADD TO HOME", 10, favorite ? COLOR_AQUA : COLOR_MUTED, true);
            status.setGravity(Gravity.CENTER);
            tile.addView(status, new LinearLayout.LayoutParams(-1, dp(16)));

            tile.setOnFocusChangeListener((v, focused) -> {
                v.animate().scaleX(focused ? 1.045f : 1f).scaleY(focused ? 1.045f : 1f).setDuration(110).start();
                v.setBackground(round(focused ? Color.argb(34, 112, 215, 204) : Color.TRANSPARENT,
                    focused ? COLOR_AQUA : Color.TRANSPARENT, focused ? dp(2) : 0));
            });
            tile.setOnClickListener(v -> launchApp(app.packageName));
            tile.setOnLongClickListener(v -> {
                showFavoriteAction(app);
                return true;
            });

            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                GridLayout.spec(i / columns), GridLayout.spec(i % columns, 1f));
            lp.width = 0;
            lp.height = dp(Math.max(136, iconSizeDp + 64));
            lp.setGravity(Gravity.FILL_HORIZONTAL);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            grid.addView(tile, lp);
        }
        if (apps.isEmpty()) {
            TextView empty = text("No launchable apps were found on this TV.", 16, COLOR_MUTED, false);
            grid.addView(empty, new GridLayout.LayoutParams(GridLayout.spec(0), GridLayout.spec(0, columns)));
        } else if (grid.getChildCount() > 0) {
            String preferred = requestedFocusPackage;
            grid.post(() -> focusGridItem(preferred));
            requestedFocusPackage = null;
        }
    }

    private void focusGridItem(String packageName) {
        if (grid == null || grid.getChildCount() == 0) return;
        View focus = null;
        if (packageName != null) {
            for (int i = 0; i < grid.getChildCount(); i++) {
                View child = grid.getChildAt(i);
                if (packageName.equals(child.getTag())) { focus = child; break; }
            }
        }
        if (focus == null) focus = grid.getChildAt(0);
        focus.requestFocus();
    }

    private void showFavoriteAction(AppItem app) {
        boolean isFavorite = !hiddenApps().contains(app.packageName);
        String label = isFavorite ? "Remove from Home favorites" : "Add to favorites";
        new AlertDialog.Builder(this)
            .setTitle(app.label)
            .setItems(new String[]{label, "White glass icon · original logo", "App icon size · Small / Medium / Large", "Use original app icon", "Open app settings"}, (dialog, which) -> {
                if (which == 0) toggleFavorite(app);
                else if (which == 1) {
                    requestedFocusPackage = app.packageName;
                    LauncherIconPack.showPicker(this, app.packageName, app.label, () -> {
                        requestedFocusPackage = app.packageName;
                        populateGrid();
                    });
                } else if (which == 2) {
                    requestedFocusPackage = app.packageName;
                    LauncherIconPack.showSizePicker(this, () -> {
                        requestedFocusPackage = app.packageName;
                        populateGrid();
                    });
                } else if (which == 3) {
                    prefs.edit().remove(MainActivity.KEY_ICON_VARIANT_PREFIX + app.packageName)
                        .remove(MainActivity.KEY_CUSTOM_ICON_PREFIX + app.packageName).apply();
                    requestedFocusPackage = app.packageName;
                    populateGrid();
                } else if (which == 4) {
                    Intent details = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.packageName));
                    try { startActivity(details); }
                    catch (RuntimeException e) { Toast.makeText(this, "App settings are unavailable.", Toast.LENGTH_SHORT).show(); }
                }
            })
            .show();
    }

    private void toggleFavorite(AppItem app) {
        Set<String> hidden = hiddenApps();
        if (hidden.contains(app.packageName)) hidden.remove(app.packageName);
        else hidden.add(app.packageName);
        prefs.edit().putString(MainActivity.KEY_HIDDEN_APPS, join(hidden)).apply();
        requestedFocusPackage = app.packageName;
        populateGrid();
        Toast.makeText(this, hidden.contains(app.packageName) ? "Removed from Home favorites." : "Added to Home favorites.", Toast.LENGTH_SHORT).show();
    }

    private Set<String> hiddenApps() {
        Set<String> hidden = new HashSet<>();
        String saved = prefs.getString(MainActivity.KEY_HIDDEN_APPS, "");
        if (saved != null) for (String packageName : saved.split("\n")) if (!packageName.trim().isEmpty()) hidden.add(packageName);
        return hidden;
    }

    private String join(Set<String> values) {
        List<String> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        StringBuilder result = new StringBuilder();
        for (String value : sorted) { if (result.length() > 0) result.append('\n'); result.append(value); }
        return result.toString();
    }

    private void launchApp(String packageName) {
        PackageManager pm = getPackageManager();
        Intent launch = pm.getLeanbackLaunchIntentForPackage(packageName);
        if (launch == null) launch = pm.getLaunchIntentForPackage(packageName);
        if (launch == null) {
            Toast.makeText(this, "This app cannot be opened from the TV.", Toast.LENGTH_SHORT).show();
            return;
        }
        try { startActivity(launch); }
        catch (RuntimeException e) { Toast.makeText(this, "Could not open this app.", Toast.LENGTH_SHORT).show(); }
    }

    private Button button(String label, Runnable click) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(13);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(COLOR_TEXT);
        button.setFocusable(true);
        button.setBackground(round(COLOR_PANEL, Color.argb(80, 180, 205, 225), dp(1)));
        button.setOnFocusChangeListener((v, focused) -> {
            v.animate().scaleX(focused ? 1.04f : 1f).scaleY(focused ? 1.04f : 1f).setDuration(100).start();
            v.setBackground(round(focused ? Color.rgb(39, 67, 89) : COLOR_PANEL, focused ? COLOR_AQUA : Color.argb(80, 180, 205, 225), dp(focused ? 2 : 1)));
        });
        button.setOnClickListener(v -> click.run());
        return button;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private GradientDrawable round(int fill, int stroke, int strokeWidth) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(14));
        drawable.setStroke(strokeWidth, stroke);
        return drawable;
    }

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + .5f); }

    private static final class AppItem {
        final String packageName;
        final String label;
        AppItem(String packageName, String label) { this.packageName = packageName; this.label = label; }
    }
}
