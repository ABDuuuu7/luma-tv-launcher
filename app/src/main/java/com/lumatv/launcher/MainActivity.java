package com.lumatv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.media.tv.TvContract;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Standalone Android TV home screen with live public popular-title metadata. */
public class MainActivity extends Activity {
    static final String PREFS = "luma_settings";
    static final String KEY_HERO = "show_featured";
    static final String KEY_CLOCK = "show_clock";
    static final String KEY_LABELS = "show_app_labels";
    static final String KEY_ICON_SIZE = "icon_size";
    static final String KEY_WALLPAPER_DIM = "wallpaper_dim";
    static final String KEY_WALLPAPER_URI = "wallpaper_uri";
    static final String KEY_HIDDEN_APPS = "hidden_apps";
    static final String KEY_APP_ORDER = "app_order";
    static final String KEY_CLOCK_24 = "clock_24";
    static final String KEY_POPULAR_CACHE = "popular_cache";
    static final String KEY_FEATURED_CACHE = "featured_cache";
    static final String KEY_POPULAR_REFRESH = "popular_refresh";
    static final String KEY_CATALOG_STATUS = "catalog_status";
    static final String KEY_CATALOG_STATUS_TIME = "catalog_status_time";
    static final String KEY_REFRESH_REQUEST = "popular_refresh_request";
    static final String KEY_SLIDE_INTERVAL_SECONDS = "slide_interval_seconds";
    static final String KEY_MEDIA_FILTER = "media_filter";
    static final String KEY_RECOMMENDATION_TEXT = "show_recommendation_text";
    static final String KEY_CUSTOM_ICON_PREFIX = "custom_icon_uri_";
    static final String KEY_ICON_VARIANT_PREFIX = "icon_variant_";
    static final String KEY_FOCUS_STYLE = "home_app_focus_style";
    static final String KEY_CONTENT_MODE = "content_mode";
    static final String KEY_RECOMMENDATION_START_MINUTE = "schedule_recommendation_start";
    static final String KEY_CONTINUE_START_MINUTE = "schedule_continue_start";
    static final String KEY_POPULAR_REFRESH_HOURS = "popular_refresh_hours";
    private static final String KEY_HOME_BANNER_DISMISSED = "home_banner_dismissed";
    static final String KEY_ICON_SHAPE = "icon_shape";
    static final String KEY_ICON_STYLE = "icon_style";
    private static final String KEY_WATCH_PERMISSION_ASKED = "watch_permission_asked";
    private static final String KEY_SHUFFLE_MODE_MIGRATED = "shuffle_3_mode_migrated";
    private static final String WATCH_PERMISSION = "android.permission.READ_TV_LISTINGS";
    private static final int REQUEST_READ_TV_LISTINGS = 42;
    private static final String KEY_RETURN_FOCUS_PACKAGE = "return_focus_package";
    static final int MODE_RECOMMENDATIONS = 0;
    static final int MODE_CONTINUE_WATCHING = 1;
    static final int MODE_SCHEDULE = 2;
    static final int MODE_SHUFFLE_ALL = 3;
    private static final int MODE_TRENDING = 4;
    private static final int PICK_CUSTOM_ICON = 910;

    private static final int COLOR_BG = Color.rgb(10, 15, 29);
    private static final int COLOR_PANEL = Color.rgb(20, 30, 49);
    private static final int COLOR_TEXT = Color.rgb(241, 245, 252);
    private static final int COLOR_MUTED = Color.rgb(162, 177, 198);
    private static final int COLOR_AQUA = Color.rgb(112, 215, 204);
    private static final String SOURCE = "https://v3-cinemeta.strem.io/catalog/";
    private final ExecutorService io = Executors.newFixedThreadPool(4);
    private final Handler slideHandler = new Handler(Looper.getMainLooper());
    private final Runnable slideTask = new Runnable() {
        @Override public void run() {
            if (!resumed || destroyed || prefs == null || !prefs.getBoolean(KEY_HERO, true)) return;
            if (selectedContentMode() == MODE_SHUFFLE_ALL) advanceShuffledContentMode();
            else advanceContent(1);
            scheduleNextSlide();
        }
    };
    private final Runnable refreshCheckTask = new Runnable() {
        @Override public void run() {
            if (!resumed || destroyed || prefs == null) return;
            updateScheduledContentMode();
            refreshRecommendationsIfNeeded(false);
            if ((activeContentMode() == MODE_CONTINUE_WATCHING || selectedContentMode() == MODE_SHUFFLE_ALL)
                && System.currentTimeMillis() - lastContinueQuery > 5L * 60L * 1000L) loadContinueWatching();
            slideHandler.postDelayed(this, 60_000L);
        }
    };

    private SharedPreferences prefs;
    private FrameLayout screenRoot;
    private LinearLayout contentRoot;
    private LinearLayout heroInfo;
    private FrameLayout heroPanel;
    private ImageView heroImage;
    private View heroScrim;
    private TextView heroTitle;
    private TextView heroEyebrow;
    private TextView heroMeta;
    private TextView heroDescription;
    private FrameLayout watchProgressTrack;
    private View watchProgressFill;
    private TextView slideDots;
    private HorizontalScrollView appScroll;
    private LinearLayout appsContainer;
    private LinearLayout reorderBar;
    private TextView reorderHint;
    private TextView recommendationStatus;
    private TextView homeStatus;
    private TextClock clock;
    private Button settingsButton;
    private List<MediaItem> recommendationItems = new ArrayList<>();
    private List<MediaItem> trendingItems = new ArrayList<>();
    private List<WatchItem> continueWatchingItems = new ArrayList<>();
    private int currentSlideIndex;
    private int recommendationSlideIndex;
    private int continueWatchingSlideIndex;
    private int trendingSlideIndex;
    private final List<Integer> shuffledModeOrder = new ArrayList<>();
    private int shuffledModeCursor;
    private int shuffledMode = MODE_RECOMMENDATIONS;
    private int mediaFilter;
    private boolean isLoadingRecommendations;
    private boolean destroyed;
    private boolean resumed;
    private int dockHeightDp = 106;
    private String pendingCustomIconPackage;
    private boolean reorderMode;
    private boolean isLoadingContinueWatching;
    private boolean watchQueryFailed;
    private String watchQueryError = "";
    private long lastContinueQuery;
    private int lastShownContentMode = -1;
    private int lastSelectedContentMode = -1;
    private int wallpaperLoadGeneration;
    private List<AppEntry> appEntriesCache;
    private boolean packageWatcherRegistered;
    private TextView homeBanner;
    private String reorderingPackage;
    private List<String> reorderWorkingOrder;

    /** Keeps the dock in sync when apps are installed, removed, or updated. */
    private final BroadcastReceiver packageWatcher = new BroadcastReceiver() {
        @Override public void onReceive(android.content.Context context, Intent intent) {
            String changed = intent == null ? null : intent.getData() == null ? null : intent.getData().getSchemeSpecificPart();
            if (changed != null && changed.equals(getPackageName())) return;
            appEntriesCache = null;
            if (appsContainer != null) populateApps();
        }
    };

    @Override protected void onStart() {
        super.onStart();
        if (packageWatcherRegistered) return;
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        try {
            registerReceiver(packageWatcher, filter);
            packageWatcherRegistered = true;
        } catch (RuntimeException ignored) { }
    }

    @Override protected void onStop() {
        if (packageWatcherRegistered) {
            try { unregisterReceiver(packageWatcher); } catch (RuntimeException ignored) { }
            packageWatcherRegistered = false;
        }
        super.onStop();
    }

    /** Pressing Home while already on Luma should refresh, not rebuild from scratch. */
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (appsContainer == null) return;
        populateApps();
        screenRoot.post(() -> {
            String savedPackage = prefs.getString(KEY_RETURN_FOCUS_PACKAGE, "");
            if (savedPackage.isEmpty() || !focusApp(savedPackage)) focusFeaturedOrFirstApp();
        });
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (!prefs.getBoolean(KEY_SHUFFLE_MODE_MIGRATED, false)) {
            prefs.edit().putInt(KEY_CONTENT_MODE, MODE_SHUFFLE_ALL).putBoolean(KEY_SHUFFLE_MODE_MIGRATED, true).apply();
        }
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        buildScreen();
        loadCachedRecommendations();
        refreshRecommendationsIfNeeded(false);
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (prefs == null) prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (homeStatus != null) updateHomeStatus();
        if (screenRoot != null) applyWallpaper();
        if (heroPanel != null) applyHomePreferences();
        updateScheduledContentMode();
        if (activeContentMode() == MODE_CONTINUE_WATCHING) loadContinueWatching();
        else showCurrentSlide();
        if (appsContainer != null) {
            populateApps();
            screenRoot.post(() -> {
                String savedPackage = prefs.getString(KEY_RETURN_FOCUS_PACKAGE, "");
                if (savedPackage.isEmpty() || !focusApp(savedPackage)) focusFeaturedOrFirstApp();
            });
        }
        if (prefs.getBoolean(KEY_REFRESH_REQUEST, false)) {
            prefs.edit().putBoolean(KEY_REFRESH_REQUEST, false).apply();
            refreshRecommendationsIfNeeded(true);
        }
        refreshRecommendationsIfNeeded(false);
        scheduleNextSlide();
        slideHandler.removeCallbacks(refreshCheckTask);
        slideHandler.postDelayed(refreshCheckTask, 60_000L);
    }

    /** Remote number keys 1-9 open the matching dock app. */
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (event.getAction() == android.view.KeyEvent.ACTION_UP && !reorderMode && appsContainer != null) {
            int code = event.getKeyCode();
            if (code >= android.view.KeyEvent.KEYCODE_1 && code <= android.view.KeyEvent.KEYCODE_9) {
                List<String> packages = visibleAppPackages();
                int index = code - android.view.KeyEvent.KEYCODE_1;
                if (index < packages.size()) {
                    launchApp(packages.get(index));
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override protected void onPause() {
        resumed = false;
        String focusedPackage = focusedAppPackage();
        if (!focusedPackage.isEmpty() && prefs != null) prefs.edit().putString(KEY_RETURN_FOCUS_PACKAGE, focusedPackage).apply();
        slideHandler.removeCallbacks(slideTask);
        slideHandler.removeCallbacks(refreshCheckTask);
        super.onPause();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        resumed = false;
        slideHandler.removeCallbacks(slideTask);
        slideHandler.removeCallbacks(refreshCheckTask);
        io.shutdownNow();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (reorderMode) {
            cancelReorderMode();
            return;
        }
        // The launcher home surface has no in-app back stack; keep it open instead of exiting.
    }

    private void buildScreen() {
        screenRoot = new FrameLayout(this);
        heroPanel = new FrameLayout(this);
        heroPanel.setFocusable(false);
        heroPanel.setClickable(false);
        heroPanel.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{Color.rgb(19, 31, 53), COLOR_BG, Color.rgb(8, 12, 22)}));
        screenRoot.addView(heroPanel, new FrameLayout.LayoutParams(-1, -1));
        heroImage = new ImageView(this);
        heroImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        heroPanel.addView(heroImage, new FrameLayout.LayoutParams(-1, -1));
        GradientDrawable horizontalShade = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{Color.argb(232, 5, 9, 17), Color.argb(190, 5, 9, 17), Color.argb(28, 5, 9, 17)});
        GradientDrawable verticalShade = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{Color.argb(75, 5, 9, 17), Color.argb(0, 5, 9, 17), Color.argb(35, 5, 9, 17), Color.argb(218, 5, 9, 17)});
        heroScrim = new View(this);
        heroScrim.setBackground(new LayerDrawable(new Drawable[]{verticalShade, horizontalShade}));
        heroPanel.addView(heroScrim, new FrameLayout.LayoutParams(-1, -1));

        heroInfo = new LinearLayout(this);
        heroInfo.setOrientation(LinearLayout.VERTICAL);
        heroInfo.setGravity(Gravity.CENTER_VERTICAL);
        heroInfo.setPadding(dp(48), dp(30), dp(36), dp(32));
        heroInfo.setFocusable(true);
        heroInfo.setFocusableInTouchMode(false);
        heroInfo.setContentDescription("Featured title. Press OK to find where to watch.");
        heroInfo.setOnClickListener(v -> openCurrentFeatured());
        heroInfo.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
            if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) { advanceContent(1); scheduleNextSlide(); return true; }
            if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) { advanceContent(-1); scheduleNextSlide(); return true; }
            if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP && settingsButton != null && settingsButton.requestFocus()) return true;
            if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) { focusFirstDockItem(); return true; }
            return false;
        });
        FrameLayout.LayoutParams infoLp = new FrameLayout.LayoutParams(dp(heroInfoWidthDp()), -1, Gravity.START | Gravity.CENTER_VERTICAL);
        heroPanel.addView(heroInfo, infoLp);
        heroEyebrow = text("GLOBAL PICKS  ·  MOVIES & SERIES", 14, COLOR_AQUA, true);
        heroEyebrow.setLetterSpacing(.14f);
        heroInfo.addView(heroEyebrow);
        heroTitle = text("Loading recommendations…", 42, Color.WHITE, true);
        heroTitle.setMaxLines(2);
        heroTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(15);
        heroInfo.addView(heroTitle, titleLp);
        heroMeta = text("Public popularity catalog", 17, Color.rgb(225, 232, 244), false);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(-1, -2);
        metaLp.topMargin = dp(12);
        heroInfo.addView(heroMeta, metaLp);
        watchProgressTrack = new FrameLayout(this);
        watchProgressTrack.setBackground(round(Color.argb(58, 255, 255, 255), dp(3), Color.TRANSPARENT, 0));
        watchProgressTrack.setVisibility(View.GONE);
        watchProgressFill = new View(this);
        watchProgressFill.setBackground(round(COLOR_AQUA, dp(3), Color.TRANSPARENT, 0));
        watchProgressTrack.addView(watchProgressFill, new FrameLayout.LayoutParams(0, dp(5), Gravity.START));
        LinearLayout.LayoutParams progressLp = new LinearLayout.LayoutParams(dp(320), dp(5));
        progressLp.topMargin = dp(12);
        heroInfo.addView(watchProgressTrack, progressLp);
        heroDescription = text("Online movie and series recommendations. Press OK to search where to watch.", 10, Color.rgb(213, 221, 234), false);
        heroDescription.setMaxLines(2);
        heroDescription.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(-1, -2);
        descLp.topMargin = dp(10);
        heroInfo.addView(heroDescription, descLp);
        slideDots = text("●  ○  ○  ○", 15, Color.WHITE, true);
        slideDots.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams dotsLp = new FrameLayout.LayoutParams(-2, dp(38), Gravity.END | Gravity.BOTTOM);
        dotsLp.rightMargin = dp(46);
        dotsLp.bottomMargin = dp(dockHeightDp + 24);
        heroPanel.addView(slideDots, dotsLp);

        contentRoot = new LinearLayout(this);
        contentRoot.setOrientation(LinearLayout.VERTICAL);
        contentRoot.setPadding(dp(48), dp(18), dp(48), dp(12));
        screenRoot.addView(contentRoot, new FrameLayout.LayoutParams(-1, -1));
        setContentView(screenRoot);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setOrientation(LinearLayout.HORIZONTAL);
        contentRoot.addView(top, new LinearLayout.LayoutParams(-1, dp(58)));
        homeBanner = text("Luma is not your Home app — OK to fix", 13, Color.rgb(8, 24, 34), true);
        homeBanner.setGravity(Gravity.CENTER);
        homeBanner.setSingleLine(true);
        homeBanner.setPadding(dp(16), dp(6), dp(16), dp(6));
        homeBanner.setBackground(round(COLOR_AQUA, dp(10), Color.TRANSPARENT, 0));
        homeBanner.setFocusable(true);
        homeBanner.setFocusableInTouchMode(false);
        homeBanner.setContentDescription("Luma TV is not the default Home app. Press OK to choose Luma as Home.");
        homeBanner.setOnClickListener(v -> chooseHome());
        homeBanner.setOnLongClickListener(v -> {
            prefs.edit().putBoolean(KEY_HOME_BANNER_DISMISSED, true).apply();
            homeBanner.setVisibility(View.GONE);
            Toast.makeText(this, "Hide this reminder. Settings still shows Home status.", Toast.LENGTH_SHORT).show();
            return true;
        });
        homeBanner.setOnFocusChangeListener((v, focused) -> {
            v.animate().scaleX(focused ? 1.04f : 1f).scaleY(focused ? 1.04f : 1f).setDuration(110).start();
            homeBanner.setBackground(round(focused ? Color.WHITE : COLOR_AQUA, dp(10), Color.TRANSPARENT, 0));
        });
        homeBanner.setVisibility(View.GONE);
        LinearLayout.LayoutParams bannerLp = new LinearLayout.LayoutParams(-2, dp(34));
        bannerLp.rightMargin = dp(10);
        top.addView(homeBanner, bannerLp);
        View topSpacer = new View(this);
        top.addView(topSpacer, new LinearLayout.LayoutParams(0, 1, 1));
        Button refresh = topControlButton("↻", () -> refreshRecommendationsIfNeeded(true));
        refresh.setContentDescription("Refresh recommendations");
        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(dp(34), dp(36));
        refreshLp.rightMargin = dp(4);
        top.addView(refresh, refreshLp);
        settingsButton = topControlButton("⚙", () -> startActivity(new Intent(this, SettingsActivity.class)));
        settingsButton.setContentDescription("Settings");
        LinearLayout.LayoutParams settingsLp = new LinearLayout.LayoutParams(dp(34), dp(36));
        settingsLp.rightMargin = dp(4);
        top.addView(settingsButton, settingsLp);
        Button allApps = topControlButton("", this::openAllApps);
        allApps.setContentDescription("All Apps");
        Drawable grid = fourSquareIcon();
        grid.setBounds(0, 0, dp(20), dp(20));
        allApps.setCompoundDrawables(grid, null, null, null);
        LinearLayout.LayoutParams allAppsLp = new LinearLayout.LayoutParams(dp(34), dp(36));
        allAppsLp.rightMargin = dp(4);
        top.addView(allApps, allAppsLp);
        LinearLayout.LayoutParams clockLp = new LinearLayout.LayoutParams(-2, -2);
        clockLp.leftMargin = dp(18);
        clock = new TextClock(this);
        clock.setTag("luma_clock");
        clock.setTextColor(COLOR_TEXT);
        clock.setTextSize(15);
        top.addView(clock, clockLp);

        View spacer = new View(this);
        contentRoot.addView(spacer, new LinearLayout.LayoutParams(-1, 0, 1));
        appScroll = new HorizontalScrollView(this);
        appScroll.setHorizontalScrollBarEnabled(false);
        appScroll.setFocusable(false);
        appScroll.setBackgroundColor(Color.TRANSPARENT);
        appScroll.setClipToPadding(false);
        appScroll.setFillViewport(true);
        appsContainer = new LinearLayout(this);
        appsContainer.setOrientation(LinearLayout.HORIZONTAL);
        appsContainer.setGravity(Gravity.CENTER_VERTICAL);
        appScroll.addView(appsContainer);
        contentRoot.addView(appScroll, new LinearLayout.LayoutParams(-1, dp(dockHeightDp)));
        reorderBar = new LinearLayout(this);
        reorderBar.setGravity(Gravity.CENTER_VERTICAL);
        reorderBar.setOrientation(LinearLayout.HORIZONTAL);
        reorderBar.setBackgroundColor(Color.TRANSPARENT);
        reorderHint = text("Use  ← / →  to move  ·  ↓  then Done", 14, COLOR_TEXT, true);
        reorderBar.addView(reorderHint, new LinearLayout.LayoutParams(0, -2, 1));
        Button doneReorder = actionButton("DONE", true, this::finishReorderMode);
        reorderBar.addView(doneReorder, new LinearLayout.LayoutParams(dp(112), dp(42)));
        reorderBar.setVisibility(View.GONE);
        contentRoot.addView(reorderBar, new LinearLayout.LayoutParams(-1, dp(48)));
        populateApps();
        applyHomePreferences();
        applyWallpaper();
    }

    private void applyHomePreferences() {
        if (contentRoot == null || prefs == null) return;
        boolean show = prefs.getBoolean(KEY_HERO, true);
        if (heroPanel != null) heroPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        if (heroInfo != null) {
            heroInfo.setVisibility(View.VISIBLE);
            boolean showText = prefs.getBoolean(KEY_RECOMMENDATION_TEXT, true);
            for (int i = 0; i < heroInfo.getChildCount(); i++) heroInfo.getChildAt(i).setVisibility(showText ? View.VISIBLE : View.GONE);
        }
        if (show) showCurrentSlide();
        slideHandler.removeCallbacks(slideTask);
        if (show && resumed) scheduleNextSlide();
        if (clock != null) {
            clock.setVisibility(prefs.getBoolean(KEY_CLOCK, true) ? View.VISIBLE : View.GONE);
            String fmt = prefs.getBoolean(KEY_CLOCK_24, false) ? "HH:mm" : "h:mm a";
            clock.setFormat12Hour(fmt);
            clock.setFormat24Hour(fmt);
        }
    }

    private void loadCachedRecommendations() {
        String featuredSaved = prefs.getString(KEY_FEATURED_CACHE, "");
        String popularSaved = prefs.getString(KEY_POPULAR_CACHE, "");
        if ((featuredSaved == null || featuredSaved.isEmpty()) && (popularSaved == null || popularSaved.isEmpty())) return;
        try {
            if (featuredSaved != null && !featuredSaved.isEmpty()) recommendationItems = parseItems(new JSONArray(featuredSaved));
            else if (popularSaved != null && !popularSaved.isEmpty()) recommendationItems = parseItems(new JSONArray(popularSaved));
            if (popularSaved != null && !popularSaved.isEmpty()) trendingItems = parseItems(new JSONArray(popularSaved));
            if (!recommendationItems.isEmpty() || !trendingItems.isEmpty()) {
                showCurrentSlide();
                long last = prefs.getLong(KEY_POPULAR_REFRESH, 0L);
                setRecommendationStatus("Cached · " + ageLabel(last));
            }
        } catch (Exception ignored) { }
    }

    private void refreshRecommendationsIfNeeded(boolean force) {
        long last = prefs.getLong(KEY_POPULAR_REFRESH, 0L);
        boolean missingCatalogCache = prefs.getString(KEY_FEATURED_CACHE, "").isEmpty()
            || prefs.getString(KEY_POPULAR_CACHE, "").isEmpty();
        if (!force && !missingCatalogCache && System.currentTimeMillis() - last < recommendationRefreshIntervalMs()) return;
        if (isLoadingRecommendations) return;
        if (!isOnline()) {
            if (recommendationStatus != null) setRecommendationStatus("Offline · showing saved titles");
            if (recommendationItems.isEmpty() && heroTitle != null) {
                showRecommendationMessage("Connect this TV to the internet to load movie and series recommendations.");
            }
            return;
        }
        isLoadingRecommendations = true;
        setRecommendationStatus("Refreshing…");
        io.execute(() -> {
            try {
                JSONArray combined = new JSONArray();
                JSONArray featuredCombined = new JSONArray();
                List<MediaItem> popularItems = new ArrayList<>();
                List<MediaItem> featuredItems = new ArrayList<>();
                int successfulFeeds = 0;
                int failedFeeds = 0;
                String[] types = {"movie", "series"};
                int[] offsets = {0, 20, 40, 60};
                String[] catalogs = {"imdbRating", "top"};
                for (String catalog : catalogs) for (int offset : offsets) for (String type : types) {
                    String feed = type + "/" + catalog + "/skip=" + offset + ".json";
                    JSONObject response;
                    try {
                        response = getJson(SOURCE + feed);
                        successfulFeeds++;
                    } catch (Exception feedError) {
                        failedFeeds++;
                        continue;
                    }
                    JSONArray metas = response.optJSONArray("metas");
                    if (metas == null) continue;
                    for (int i = 0; i < metas.length(); i++) {
                        JSONObject m = metas.optJSONObject(i);
                        if (m == null || m.optString("name").trim().isEmpty()) continue;
                        String poster = m.optString("background", "");
                        if (poster.isEmpty() || poster.equals("null")) poster = m.optString("poster", "");
                        if (poster.isEmpty() || poster.equals("null")) continue;
                        JSONObject pop = m.optJSONObject("popularities");
                        double rank = pop == null ? m.optDouble("popularity", 0) : pop.optDouble("moviedb", m.optDouble("popularity", 0));
                        MediaItem item = new MediaItem(m.optString("name"), m.optString("type"), m.optString("year"),
                            m.optString("description"), m.optString("imdbRating"), m.optString("imdb_id"), poster, rank);
                        ("top".equals(catalog) ? popularItems : featuredItems).add(item);
                    }
                }
                List<MediaItem> uniquePopular = uniqueMediaItems(popularItems);
                List<MediaItem> uniqueFeatured = uniqueMediaItems(featuredItems);
                for (MediaItem item : uniquePopular) combined.put(item.toJson());
                for (MediaItem item : uniqueFeatured) featuredCombined.put(item.toJson());
                if (successfulFeeds == 0 || (uniquePopular.isEmpty() && uniqueFeatured.isEmpty())) throw new IllegalStateException("The catalog returned no titles");
                int total = uniquePopular.size() + uniqueFeatured.size();
                prefs.edit().putString(KEY_POPULAR_CACHE, combined.toString()).putString(KEY_FEATURED_CACHE, featuredCombined.toString())
                    .putLong(KEY_POPULAR_REFRESH, System.currentTimeMillis()).apply();
                String refreshMessage = failedFeeds > 0 ? "Partially refreshed · " + total + " titles · some pages unavailable"
                    : "Online catalog · " + total + " titles · refreshed just now";
                runOnUiThread(() -> {
                    isLoadingRecommendations = false;
                    if (!destroyed) {
                        recommendationItems = uniqueFeatured;
                        trendingItems = uniquePopular;
                        recommendationSlideIndex = 0;
                        trendingSlideIndex = 0;
                        currentSlideIndex = savedSlideIndex(activeContentMode());
                        showCurrentSlide();
                        scheduleNextSlide();
                        setRecommendationStatus(refreshMessage);
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    isLoadingRecommendations = false;
                    if (!destroyed) {
                        if (prefs.getString(KEY_POPULAR_CACHE, "").isEmpty()) showRecommendationMessage("Could not load the catalog. Check the TV's internet connection and refresh.");
                        setRecommendationStatus("Could not refresh · saved titles kept");
                    }
                });
            }
        });
    }

    private List<MediaItem> uniqueMediaItems(List<MediaItem> source) {
        List<MediaItem> unique = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (MediaItem item : source) {
            String key = item.id.isEmpty() ? item.type + item.title : item.id;
            if (seen.add(key)) unique.add(item);
            if (unique.size() >= 160) break;
        }
        return unique;
    }

    private long recommendationRefreshIntervalMs() {
        int hours = prefs == null ? 2 : prefs.getInt(KEY_POPULAR_REFRESH_HOURS, 2);
        if (hours != 1 && hours != 6) hours = 2;
        return hours * 60L * 60L * 1000L;
    }

    private int selectedContentMode() {
        int selected = prefs == null ? MODE_SHUFFLE_ALL : prefs.getInt(KEY_CONTENT_MODE, MODE_SHUFFLE_ALL);
        return selected == MODE_CONTINUE_WATCHING || selected == MODE_SCHEDULE || selected == MODE_SHUFFLE_ALL
            ? selected : MODE_RECOMMENDATIONS;
    }

    private int activeContentMode() {
        int selected = selectedContentMode();
        if (selected == MODE_SHUFFLE_ALL) return shuffledMode;
        if (selected != MODE_SCHEDULE) return selected;
        Calendar now = Calendar.getInstance();
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int recStart = prefs.getInt(KEY_RECOMMENDATION_START_MINUTE, 8 * 60);
        int continueStart = prefs.getInt(KEY_CONTINUE_START_MINUTE, 20 * 60);
        if (recStart == continueStart) return MODE_RECOMMENDATIONS;
        boolean recommendationsActive = recStart < continueStart
            ? minute >= recStart && minute < continueStart
            : minute >= recStart || minute < continueStart;
        return recommendationsActive ? MODE_RECOMMENDATIONS : MODE_CONTINUE_WATCHING;
    }

    private void updateScheduledContentMode() {
        int selected = selectedContentMode();
        boolean selectionChanged = selected != lastSelectedContentMode;
        if (selectionChanged) {
            lastSelectedContentMode = selected;
            if (selected == MODE_SHUFFLE_ALL) startShuffledModeCycle(shuffledMode);
        }
        int active = activeContentMode();
        if (!selectionChanged && active == lastShownContentMode) return;
        lastShownContentMode = active;
        currentSlideIndex = selected == MODE_SHUFFLE_ALL ? savedSlideIndex(active) : 0;
        if (active == MODE_CONTINUE_WATCHING) loadContinueWatching();
        showCurrentSlide();
        scheduleNextSlide();
    }

    private void startShuffledModeCycle(int previousMode) {
        shuffledModeOrder.clear();
        shuffledModeOrder.add(MODE_RECOMMENDATIONS);
        shuffledModeOrder.add(MODE_CONTINUE_WATCHING);
        shuffledModeOrder.add(MODE_TRENDING);
        Collections.shuffle(shuffledModeOrder);
        if (shuffledModeOrder.size() > 1 && shuffledModeOrder.get(0) == previousMode)
            Collections.swap(shuffledModeOrder, 0, 1);
        shuffledModeCursor = 0;
        shuffledMode = shuffledModeOrder.get(0);
    }

    private void advanceShuffledContentMode() {
        rememberNextSlideForMode(activeContentMode());
        if (shuffledModeOrder.isEmpty()) startShuffledModeCycle(shuffledMode);
        shuffledModeCursor++;
        if (shuffledModeCursor >= shuffledModeOrder.size()) startShuffledModeCycle(shuffledMode);
        else shuffledMode = shuffledModeOrder.get(shuffledModeCursor);
        lastShownContentMode = shuffledMode;
        currentSlideIndex = savedSlideIndex(shuffledMode);
        if (shuffledMode == MODE_CONTINUE_WATCHING) loadContinueWatching();
        showCurrentSlide();
    }

    private int savedSlideIndex(int mode) {
        if (mode == MODE_CONTINUE_WATCHING) return continueWatchingSlideIndex;
        if (mode == MODE_TRENDING) return trendingSlideIndex;
        return recommendationSlideIndex;
    }

    private void rememberSlideIndex(int mode, int index) {
        if (mode == MODE_CONTINUE_WATCHING) continueWatchingSlideIndex = index;
        else if (mode == MODE_TRENDING) trendingSlideIndex = index;
        else recommendationSlideIndex = index;
    }

    private void rememberNextSlideForMode(int mode) {
        int count = mode == MODE_CONTINUE_WATCHING ? continueWatchingItems.size()
            : mode == MODE_TRENDING ? visibleTrending().size() : visibleRecommendations().size();
        if (count > 0) rememberSlideIndex(mode, Math.floorMod(currentSlideIndex + 1, count));
    }

    private boolean hasWatchNextPermission() {
        try {
            return checkSelfPermission(WATCH_PERMISSION) == PackageManager.PERMISSION_GRANTED;
        } catch (RuntimeException e) { return false; }
    }

    /** Android asks the user once; afterwards only Android's own settings can change it. */
    private void requestWatchNextPermission() {
        if (prefs != null) prefs.edit().putBoolean(KEY_WATCH_PERMISSION_ASKED, true).apply();
        try {
            requestPermissions(new String[]{WATCH_PERMISSION}, REQUEST_READ_TV_LISTINGS);
        } catch (RuntimeException e) {
            Toast.makeText(this, "This TV cannot show the permission dialog. Allow TV listings for Luma in TV Settings.", Toast.LENGTH_LONG).show();
        }
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request != REQUEST_READ_TV_LISTINGS) return;
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        watchQueryFailed = false;
        watchQueryError = "";
        if (granted) {
            Toast.makeText(this, "Continue Watching can now read TV resume items.", Toast.LENGTH_SHORT).show();
            loadContinueWatching();
        } else {
            if (activeContentMode() == MODE_CONTINUE_WATCHING) showCurrentSlide();
            Toast.makeText(this, "Luma cannot read Continue Watching without the TV listings permission. Allow it in Settings > Apps > Luma TV > Permissions.", Toast.LENGTH_LONG).show();
        }
    }

    private void loadContinueWatching() {
        if (isLoadingContinueWatching) return;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            continueWatchingItems = new ArrayList<>();
            watchQueryFailed = true;
            if (activeContentMode() == MODE_CONTINUE_WATCHING) showCurrentSlide();
            return;
        }
        if (!hasWatchNextPermission()) {
            continueWatchingItems = new ArrayList<>();
            watchQueryFailed = true;
            watchQueryError = "permission";
            isLoadingContinueWatching = false;
            if (activeContentMode() == MODE_CONTINUE_WATCHING) showCurrentSlide();
            if (!prefs.getBoolean(KEY_WATCH_PERMISSION_ASKED, false)) requestWatchNextPermission();
            return;
        }
        isLoadingContinueWatching = true;
        io.execute(() -> {
            List<WatchItem> found = new ArrayList<>();
            boolean queryFailed = false;
            try (Cursor cursor = getContentResolver().query(
                TvContract.WatchNextPrograms.CONTENT_URI, null, null, null, null)) {
                if (cursor != null) {
                    int typeCol = cursor.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE);
                    int titleCol = cursor.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_TITLE);
                    int posterCol = cursor.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI);
                    int thumbCol = cursor.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_THUMBNAIL_URI);
                    int intentCol = cursor.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_INTENT_URI);
                    int packageCol = cursor.getColumnIndex("package_name");
                    int positionCol = cursor.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS);
                    int durationCol = cursor.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS);
                    int engagementCol = cursor.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS);
                    int idCol = cursor.getColumnIndex("_id");
                    while (cursor.moveToNext()) {
                        if (typeCol < 0 || cursor.isNull(typeCol)
                            || cursor.getInt(typeCol) != TvContract.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE) continue;
                        String title = titleCol < 0 ? "" : cursor.getString(titleCol);
                        if (title == null || title.trim().isEmpty()) continue;
                        String poster = posterCol < 0 ? "" : cursor.getString(posterCol);
                        if ((poster == null || poster.isEmpty()) && thumbCol >= 0) poster = cursor.getString(thumbCol);
                        String intent = intentCol < 0 ? "" : cursor.getString(intentCol);
                        String owner = packageCol < 0 ? "" : cursor.getString(packageCol);
                        long position = positionCol < 0 ? 0 : cursor.getLong(positionCol);
                        long duration = durationCol < 0 ? 0 : cursor.getLong(durationCol);
                        long engaged = engagementCol < 0 ? 0 : cursor.getLong(engagementCol);
                        long id = idCol < 0 ? found.size() : cursor.getLong(idCol);
                        found.add(new WatchItem(title.trim(), poster == null ? "" : poster,
                            intent == null ? "" : intent, owner == null ? "" : owner, position, duration, engaged, id));
                    }
                } else queryFailed = true;
            } catch (SecurityException e) {
                queryFailed = true;
                watchQueryError = "TV provider blocked Luma";
            } catch (RuntimeException e) {
                queryFailed = true;
                watchQueryError = e.getClass().getSimpleName();
            }
            Collections.sort(found, (a, b) -> Long.compare(b.engagementMs, a.engagementMs));
            if (found.size() > 30) found = new ArrayList<>(found.subList(0, 30));
            List<WatchItem> ready = found;
            boolean failed = queryFailed;
            String error = watchQueryError;
            runOnUiThread(() -> {
                isLoadingContinueWatching = false;
                watchQueryFailed = failed;
                watchQueryError = error;
                lastContinueQuery = System.currentTimeMillis();
                if (!destroyed) {
                    continueWatchingItems = ready;
                    if (activeContentMode() == MODE_CONTINUE_WATCHING) {
                        showCurrentSlide();
                        scheduleNextSlide();
                    }
                }
            });
        });
    }

    private JSONObject getJson(String urlValue) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(urlValue).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(12000);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("User-Agent", "LumaTV/1.3 AndroidTV");
        try {
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) throw new IllegalStateException("Catalog HTTP " + status);
            try (InputStream input = connection.getInputStream()) {
                return new JSONObject(new String(readAll(input), StandardCharsets.UTF_8));
            }
        } finally { connection.disconnect(); }
    }

    private List<MediaItem> parseItems(JSONArray array) throws Exception {
        List<MediaItem> items = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject m = array.optJSONObject(i);
            if (m == null) continue;
            items.add(new MediaItem(m.optString("title"), m.optString("type"), m.optString("year"), m.optString("description"),
                m.optString("rating"), m.optString("id"), m.optString("image"), m.optDouble("popularity", 0)));
        }
        return items;
    }

    private void showRecommendations(List<MediaItem> items) {
        recommendationItems = new ArrayList<>(items);
        currentSlideIndex = 0;
        showCurrentSlide();
        scheduleNextSlide();
    }

    private List<MediaItem> visibleRecommendations() {
        return visibleMedia(recommendationItems);
    }

    private List<MediaItem> visibleTrending() {
        return visibleMedia(trendingItems);
    }

    private List<MediaItem> visibleMedia(List<MediaItem> source) {
        List<MediaItem> result = new ArrayList<>();
        int filter = prefs == null ? 0 : prefs.getInt(KEY_MEDIA_FILTER, 0);
        for (MediaItem item : source) {
            boolean series = "series".equalsIgnoreCase(item.type);
            if (filter == 1 && series) continue;
            if (filter == 2 && !series) continue;
            result.add(item);
        }
        return result;
    }

    private void showCurrentSlide() {
        if (heroTitle == null || heroPanel == null) return;
        int mode = activeContentMode();
        if (mode == MODE_CONTINUE_WATCHING) {
            showCurrentContinueItem();
            return;
        }
        boolean trending = mode == MODE_TRENDING;
        if (heroEyebrow != null) heroEyebrow.setText(trending ? "TRENDING  ·  MOVIES & SERIES" : "GLOBAL PICKS  ·  MOVIES & SERIES");
        List<MediaItem> items = trending ? visibleTrending() : visibleRecommendations();
        if (items.isEmpty()) {
            heroImage.setTag(trending ? "trending:none" : "recommendations:none");
            heroTitle.setText(trending ? "Trending titles" : "Recommendations for movie night");
            heroMeta.setText(trending ? "POPULAR MOVIES & SERIES" : "GLOBAL MOVIES & SERIES");
            setWatchProgress(-1f);
            heroDescription.setText(trending ? "Connect to the internet to load popular movie and series titles."
                : "Connect to the internet to load featured movie and series recommendations.");
            heroImage.setImageDrawable(null);
            slideDots.setText("○  ○  ○  ○");
            return;
        }
        currentSlideIndex = Math.floorMod(currentSlideIndex, items.size());
        MediaItem item = items.get(currentSlideIndex);
        heroTitle.setText(item.title);
        String meta = "series".equalsIgnoreCase(item.type) ? "SERIES" : "MOVIE";
        if (!item.year.isEmpty() && !"null".equals(item.year)) meta += "  ·  " + item.year;
        if (!item.rating.isEmpty() && !"null".equals(item.rating)) meta += "  ·  IMDb " + item.rating;
        heroMeta.setText(meta);
        setWatchProgress(-1f);
        String description = item.description == null || item.description.trim().isEmpty() || "null".equals(item.description)
            ? (trending ? "A popular title from the public movie and series catalog." : "A featured movie or series selected for you.") : item.description.trim();
        heroDescription.setText(description);
        int count = Math.min(items.size(), 5);
        StringBuilder dots = new StringBuilder();
        for (int i = 0; i < count; i++) dots.append(i == currentSlideIndex % count ? "●" : "○").append(i + 1 < count ? "  " : "");
        slideDots.setText(dots.toString());
        heroImage.setAlpha(.45f);
        loadImage(item.imageUrl, heroImage);
        heroImage.animate().alpha(1f).setDuration(350).start();
    }

    private void showCurrentContinueItem() {
        if (heroEyebrow != null) heroEyebrow.setText("CONTINUE WATCHING  ·  FROM YOUR TV APPS");
        if (continueWatchingItems.isEmpty()) {
            heroImage.setTag("watch:none");
            heroTitle.setText(isLoadingContinueWatching ? "Loading Continue Watching…"
                : watchQueryFailed ? "Continue Watching unavailable" : "Nothing to continue yet");
            heroMeta.setText("ANDROID TV WATCH NEXT");
            setWatchProgress(-1f);
            boolean needsPermission = "permission".equals(watchQueryError);
            heroDescription.setText(isLoadingContinueWatching
                ? "Checking the resume items shared by your TV apps."
                : needsPermission
                ? "Luma needs the TV listings permission to read resume items. Press OK to allow it, then Continue Watching can load titles from apps that publish them."
                : watchQueryFailed ? "The TV Watch Next provider could not be read" + (watchQueryError.isEmpty() ? "." : " (" + watchQueryError + ").") + " Try again later; only apps that publish resume items can appear."
                : "A streaming app will appear here if it shares its resume items with Android TV.");
            heroImage.setImageDrawable(null);
            slideDots.setText("○");
            return;
        }
        currentSlideIndex = Math.floorMod(currentSlideIndex, continueWatchingItems.size());
        WatchItem item = continueWatchingItems.get(currentSlideIndex);
        heroTitle.setText(item.title);
        String app = item.ownerPackage.isEmpty() ? "STREAMING APP" : appLabel(item.ownerPackage).toUpperCase(Locale.getDefault());
        heroMeta.setText(app + progressLabel(item.positionMs, item.durationMs));
        setWatchProgress(item.durationMs > 0 ? item.positionMs / (float) item.durationMs : -1f);
        heroDescription.setText("Press OK to resume in " + appLabel(item.ownerPackage) + ".");
        StringBuilder dots = new StringBuilder();
        int count = Math.min(continueWatchingItems.size(), 5);
        for (int i = 0; i < count; i++) dots.append(i == currentSlideIndex % count ? "●" : "○").append(i + 1 < count ? "  " : "");
        slideDots.setText(dots.toString());
        heroImage.setImageDrawable(null);
        loadWatchPoster(item);
    }


    /** Thin aqua bar under the resume card's meta line; pass a negative value to hide it. */
    private void setWatchProgress(float fraction) {
        if (watchProgressTrack == null || watchProgressFill == null) return;
        if (fraction < 0f) {
            watchProgressTrack.setVisibility(View.GONE);
            return;
        }
        float clamped = Math.max(0.03f, Math.min(1f, fraction));
        watchProgressTrack.setVisibility(View.VISIBLE);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) watchProgressFill.getLayoutParams();
        lp.width = Math.max(dp(3), Math.round(dp(320) * clamped));
        watchProgressFill.setLayoutParams(lp);
    }

    private void advanceContent(int delta) {
        int mode = activeContentMode();
        if (mode == MODE_CONTINUE_WATCHING) {
            if (continueWatchingItems.size() < 2) return;
            currentSlideIndex = Math.floorMod(currentSlideIndex + delta, continueWatchingItems.size());
        } else {
            List<MediaItem> items = mode == MODE_TRENDING ? visibleTrending() : visibleRecommendations();
            if (items.size() < 2) return;
            currentSlideIndex = Math.floorMod(currentSlideIndex + delta, items.size());
        }
        rememberSlideIndex(mode, currentSlideIndex);
        showCurrentSlide();
    }

    private void scheduleNextSlide() {
        slideHandler.removeCallbacks(slideTask);
        int mode = activeContentMode();
        int count = mode == MODE_CONTINUE_WATCHING ? continueWatchingItems.size()
            : mode == MODE_TRENDING ? visibleTrending().size() : visibleRecommendations().size();
        boolean shuffleAll = selectedContentMode() == MODE_SHUFFLE_ALL;
        if (resumed && prefs != null && prefs.getBoolean(KEY_HERO, true) && (shuffleAll || count > 1)) {
            int seconds = shuffleAll ? 10 : prefs.getInt(KEY_SLIDE_INTERVAL_SECONDS, 10);
            if (seconds != 15) seconds = 10;
            slideHandler.postDelayed(slideTask, seconds * 1000L);
        }
    }

    private void openCurrentFeatured() {
        if (activeContentMode() == MODE_CONTINUE_WATCHING) {
            if (continueWatchingItems.isEmpty()) {
                if (!hasWatchNextPermission()) requestWatchNextPermission();
                else {
                    loadContinueWatching();
                    Toast.makeText(this, "Checking TV apps for resume items.", Toast.LENGTH_SHORT).show();
                }
                return;
            }
            WatchItem item = continueWatchingItems.get(Math.floorMod(currentSlideIndex, continueWatchingItems.size()));
            try {
                if (!item.intentUri.isEmpty()) {
                    Intent launch = item.intentUri.startsWith("intent:")
                        ? Intent.parseUri(item.intentUri, Intent.URI_INTENT_SCHEME)
                        : new Intent(Intent.ACTION_VIEW, Uri.parse(item.intentUri));
                    if (launch.getPackage() == null && launch.getComponent() == null && !item.ownerPackage.isEmpty())
                        launch.setPackage(item.ownerPackage);
                    startActivity(launch);
                }
                else if (!item.ownerPackage.isEmpty()) launchApp(item.ownerPackage);
                else Toast.makeText(this, "This app did not provide a resume link.", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                if (!item.ownerPackage.isEmpty()) launchApp(item.ownerPackage);
                else Toast.makeText(this, "The streaming app did not provide a working resume link.", Toast.LENGTH_LONG).show();
            }
            return;
        }
        List<MediaItem> items = activeContentMode() == MODE_TRENDING ? visibleTrending() : visibleRecommendations();
        if (items.isEmpty()) return;
        MediaItem item = items.get(Math.floorMod(currentSlideIndex, items.size()));
        Uri search = Uri.parse("https://www.justwatch.com/search?q=" + Uri.encode(item.title));
        try { startActivity(new Intent(Intent.ACTION_VIEW, search)); }
        catch (RuntimeException e) { Toast.makeText(this, "No browser is available to search streaming availability.", Toast.LENGTH_LONG).show(); }
    }

    private void showRecommendationMessage(String message) {
        if (heroTitle == null) return;
        heroTitle.setText("Luma recommendations");
        heroMeta.setText("GLOBAL MOVIES & SERIES");
        heroDescription.setText(message);
        heroImage.setImageDrawable(null);
        slideDots.setText("○  ○  ○  ○");
    }

    private void setRecommendationStatus(String value) {
        if (recommendationStatus != null) recommendationStatus.setText(value);
        if (prefs != null && !value.startsWith("Cached")) prefs.edit().putString(KEY_CATALOG_STATUS, value)
            .putLong(KEY_CATALOG_STATUS_TIME, System.currentTimeMillis()).apply();
    }

    private String ageLabel(long time) {
        if (time <= 0) return "saved";
        long hours = Math.max(0, (System.currentTimeMillis() - time) / (60L * 60L * 1000L));
        return hours == 0 ? "updated recently" : "updated " + hours + "h ago";
    }

    private void loadImage(String url, ImageView target) {
        if (url == null || url.isEmpty() || !url.startsWith("https://")) return;
        target.setTag(url);
        io.execute(() -> {
            HttpURLConnection connection = null;
            try {
                File cache = posterCacheFile(url);
                Bitmap bitmap = cache.isFile() ? decodePoster(cache) : null;
                if (bitmap != null) cache.setLastModified(System.currentTimeMillis());
                if (bitmap == null && isOnline()) {
                    connection = (HttpURLConnection) new URL(url).openConnection();
                    connection.setConnectTimeout(8000);
                    connection.setReadTimeout(10000);
                    connection.setInstanceFollowRedirects(true);
                    int status = connection.getResponseCode();
                    if (status < 200 || status >= 300) throw new IllegalStateException("Poster HTTP " + status);
                    if (connection.getContentLengthLong() > 12L * 1024L * 1024L) throw new IllegalStateException("Poster is too large");
                    byte[] data;
                    try (InputStream input = connection.getInputStream()) { data = readBounded(input, 12 * 1024 * 1024); }
                    bitmap = decodePoster(data);
                    if (bitmap != null) {
                        File parent = cache.getParentFile();
                        if (parent != null) {
                            parent.mkdirs();
                            File temp = new File(parent, cache.getName() + ".tmp");
                            try (FileOutputStream output = new FileOutputStream(temp)) {
                                output.write(data);
                                output.getFD().sync();
                            }
                            if (!temp.renameTo(cache)) temp.delete();
                            trimPosterCache(parent);
                        }
                    }
                }
                Bitmap ready = bitmap;
                if (ready != null) runOnUiThread(() -> {
                    if (!destroyed && url.equals(target.getTag())) target.setImageBitmap(ready);
                });
            } catch (Exception ignored) {
            } finally { if (connection != null) connection.disconnect(); }
        });
    }

    private File posterCacheFile(String url) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
        StringBuilder name = new StringBuilder();
        for (byte value : digest) name.append(String.format(Locale.US, "%02x", value & 0xff));
        return new File(new File(getCacheDir(), "recommendation-posters"), name + ".img");
    }

    private Bitmap decodePoster(File file) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        int sample = 1;
        while (bounds.outWidth / sample > 1200 || bounds.outHeight / sample > 700) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        return BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
    }

    private byte[] readBounded(InputStream input, int maximumBytes) throws java.io.IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > maximumBytes) throw new java.io.IOException("Image exceeds cache size limit");
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private void trimPosterCache(File directory) {
        if (directory == null || !directory.isDirectory()) return;
        File[] files = directory.listFiles((dir, name) -> name.endsWith(".img"));
        if (files == null) return;
        java.util.Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        long total = 0;
        for (File file : files) total += file.length();
        int count = files.length;
        for (File file : files) {
            if (count <= 60 && total <= 32L * 1024L * 1024L) break;
            long size = file.length();
            if (file.delete()) { total -= size; count--; }
        }
    }

    private Bitmap decodePoster(byte[] data) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        int sample = 1;
        while (bounds.outWidth / sample > 1200 || bounds.outHeight / sample > 700) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
    }

    private String appLabel(String packageName) {
        if (packageName == null || packageName.isEmpty()) return "your streaming app";
        try { return String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(packageName, 0))); }
        catch (PackageManager.NameNotFoundException ignored) { return packageName; }
    }

    private String progressLabel(long positionMs, long durationMs) {
        if (durationMs <= 0) return "";
        int percent = Math.max(0, Math.min(100, (int) (100L * positionMs / durationMs)));
        return "  ·  " + percent + "% watched";
    }

    private void loadWatchPoster(WatchItem item) {
        String imageUri = item.posterUri;
        if (imageUri.isEmpty()) return;
        String tag = "watch:" + item.rowId + ":" + imageUri;
        heroImage.setTag(tag);
        if (imageUri.startsWith("https://")) {
            loadImage(imageUri, heroImage);
            return;
        }
        io.execute(() -> {
            try (InputStream input = getContentResolver().openInputStream(Uri.parse(imageUri))) {
                if (input == null) return;
                Bitmap bitmap = decodePoster(readAll(input));
                if (bitmap != null) runOnUiThread(() -> {
                    if (!destroyed && tag.equals(heroImage.getTag())) heroImage.setImageBitmap(bitmap);
                });
            } catch (Exception ignored) { }
        });
    }

    private boolean isOnline() {
        try {
            ConnectivityManager manager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (manager == null) return false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                android.net.Network network = manager.getActiveNetwork();
                NetworkCapabilities caps = network == null ? null : manager.getNetworkCapabilities(network);
                return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            }
            android.net.NetworkInfo info = manager.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (SecurityException e) { return false; }
    }

    private void applyWallpaper() {
        if (screenRoot == null || prefs == null) return;
        String uriValue = prefs.getString(KEY_WALLPAPER_URI, "");
        int request = ++wallpaperLoadGeneration;
        if (uriValue == null || uriValue.isEmpty()) {
            screenRoot.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(19, 31, 53), COLOR_BG, Color.rgb(8, 12, 22)}));
            contentRoot.setBackgroundColor(Color.TRANSPARENT);
            return;
        }
        io.execute(() -> {
            Bitmap bitmap = null;
            Exception failure = null;
            try (InputStream input = getContentResolver().openInputStream(Uri.parse(uriValue))) {
                if (input == null) throw new IllegalStateException("Wallpaper unavailable");
                byte[] bytes = readBounded(input, 48 * 1024 * 1024);
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new IllegalStateException("Unsupported image");
                int sample = 1;
                while (bounds.outWidth / sample > 1920 || bounds.outHeight / sample > 1080) sample *= 2;
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
                if (bitmap == null) throw new IllegalStateException("Unsupported image");
            } catch (Exception e) { failure = e; }
            Bitmap ready = bitmap;
            boolean failed = failure != null;
            runOnUiThread(() -> {
                if (destroyed || request != wallpaperLoadGeneration || screenRoot == null
                    || !uriValue.equals(prefs.getString(KEY_WALLPAPER_URI, ""))) return;
                if (ready != null) {
                    Drawable image = new BitmapDrawable(getResources(), ready);
                    int dim = Math.max(0, Math.min(70, prefs.getInt(KEY_WALLPAPER_DIM, 30)));
                    ColorDrawable shade = new ColorDrawable(Color.argb((int) (255 * dim / 100f), 0, 0, 0));
                    screenRoot.setBackground(new LayerDrawable(new Drawable[]{image, shade}));
                    contentRoot.setBackgroundColor(Color.TRANSPARENT);
                } else if (failed) {
                    prefs.edit().remove(KEY_WALLPAPER_URI).apply();
                    screenRoot.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                        new int[]{Color.rgb(19, 31, 53), COLOR_BG, Color.rgb(8, 12, 22)}));
                    Toast.makeText(this, "Wallpaper could not be loaded. Choose another image.", Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private byte[] readAll(InputStream input) throws java.io.IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        return output.toByteArray();
    }

    /** A launchable app, resolved once and then reused while the app is running. */
    private static final class AppEntry {
        final String packageName;
        final String label;
        final Drawable icon;
        AppEntry(String packageName, String label, Drawable icon) {
            this.packageName = packageName;
            this.label = label;
            this.icon = icon;
        }
    }

    /** Resolves labels and icons once. Re-resolving every resume made the dock noticeably slower. */
    private List<AppEntry> appEntries() {
        if (appEntriesCache != null) return appEntriesCache;
        PackageManager pm = getPackageManager();
        List<ResolveInfo> results = new ArrayList<>();
        collect(pm, results, Intent.CATEGORY_LEANBACK_LAUNCHER);
        collect(pm, results, Intent.CATEGORY_LAUNCHER);
        List<AppEntry> entries = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ResolveInfo info : results) {
            if (info.activityInfo == null) continue;
            String packageName = info.activityInfo.packageName;
            if (packageName.equals(getPackageName()) || !info.activityInfo.exported || seen.contains(packageName)) continue;
            seen.add(packageName);
            String label = String.valueOf(info.loadLabel(pm));
            entries.add(new AppEntry(packageName, label, loadAppIcon(pm, packageName)));
        }
        Collections.sort(entries, (a, b) -> a.label.compareToIgnoreCase(b.label));
        appEntriesCache = entries;
        return entries;
    }

    /** Asks for the icon at roughly the pixel size the dock draws it, so TV tiles stay crisp. */
    private Drawable loadAppIcon(PackageManager pm, String packageName) {
        try {
            android.content.pm.ApplicationInfo info = pm.getApplicationInfo(packageName, 0);
            if (info != null && info.icon != 0) {
                android.content.res.Resources res = pm.getResourcesForApplication(info);
                int density = Math.round(160f * 256f / 48f);
                Drawable sharp = res.getDrawableForDensity(info.icon, density, getTheme());
                if (sharp != null) return sharp;
            }
        } catch (Exception ignored) { }
        try { return pm.getApplicationIcon(packageName); }
        catch (Exception e) { return getDrawable(android.R.drawable.sym_def_app_icon); }
    }

    private void populateApps() {
        if (appsContainer == null) return;
        appsContainer.removeAllViews();
        List<String> order = reorderMode && reorderWorkingOrder != null
            ? new ArrayList<>(reorderWorkingOrder) : splitList(prefs.getString(KEY_APP_ORDER, ""));
        List<AppEntry> sorted = new ArrayList<>(appEntries());
        Collections.sort(sorted, (a, b) -> {
            int ai = order.indexOf(a.packageName), bi = order.indexOf(b.packageName);
            if (ai < 0) ai = Integer.MAX_VALUE;
            if (bi < 0) bi = Integer.MAX_VALUE;
            if (ai != bi) return Integer.compare(ai, bi);
            return a.label.compareToIgnoreCase(b.label);
        });
        Set<String> hidden = new HashSet<>(splitList(prefs.getString(KEY_HIDDEN_APPS, "")));
        List<AppEntry> visible = new ArrayList<>();
        for (AppEntry entry : sorted) {
            if (hidden.contains(entry.packageName)) continue;
            visible.add(entry);
        }
        boolean distributeAcrossRow = visible.size() <= 6;
        int dockWidthPx = Math.max(1, getResources().getDisplayMetrics().widthPixels
            - contentRoot.getPaddingLeft() - contentRoot.getPaddingRight());
        appsContainer.setLayoutParams(new HorizontalScrollView.LayoutParams(distributeAcrossRow ? -1 : -2, -1));
        if (visible.isEmpty()) {
            setDockHeightDp(106);
            TextView empty = text("No visible TV apps. Open Settings to manage installed apps.", 16, COLOR_MUTED, false);
            empty.setFocusable(true);
            empty.setGravity(Gravity.CENTER_VERTICAL);
            appsContainer.addView(empty, new LinearLayout.LayoutParams(-1, dp(90)));
            return;
        }
        boolean showLabels = prefs.getBoolean(KEY_LABELS, true);
        int iconSize = prefs.getInt(KEY_ICON_SIZE, 126);
        iconSize = Math.max(100, Math.min(162, iconSize));
        int iconSide = Math.max(72, Math.min(104, Math.round(iconSize * .62f)));
        setDockHeightDp(Math.max(106, iconSide + (showLabels ? 36 : 12)));
        int appIndex = 0;
        for (AppEntry entry : visible) {
            String packageName = entry.packageName;
            String label = entry.label;
            LinearLayout tile = new LinearLayout(this);
            tile.setGravity(Gravity.CENTER);
            tile.setOrientation(LinearLayout.VERTICAL);
            FrameLayout iconFrame = new FrameLayout(this);
            iconFrame.setFocusable(true);
            iconFrame.setClickable(true);
            int iconShape = prefs.getInt(KEY_ICON_SHAPE, 0);
            iconFrame.setBackground(iconBackground(iconShape, Color.TRANSPARENT, Color.TRANSPARENT, 0));
            iconFrame.setClipToOutline(true);
            ImageView icon = new ImageView(this);
            String customIconUri = prefs.getString(KEY_CUSTOM_ICON_PREFIX + packageName, "");
            icon.setImageDrawable(LauncherIconPack.resolve(this, packageName, label, entry.icon));
            if (customIconUri != null && !customIconUri.isEmpty()) {
                icon.setTag(customIconUri);
                loadCustomIcon(customIconUri, icon);
            }
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setPadding(dp(3), dp(3), dp(3), dp(3));
            iconFrame.addView(icon, new FrameLayout.LayoutParams(-1, -1));
            View glassOverlay = new View(this);
            glassOverlay.setFocusable(false);
            glassOverlay.setClickable(false);
            glassOverlay.setBackground(round(Color.argb(38, 255, 255, 255), dp(15), Color.TRANSPARENT, 0));
            glassOverlay.setVisibility(View.GONE);
            iconFrame.addView(glassOverlay, new FrameLayout.LayoutParams(-1, -1));
            iconFrame.setOnFocusChangeListener((v, focused) -> {
                boolean emphasis = prefs.getBoolean("focus_emphasis", true);
                boolean glassStyle = prefs.getInt(KEY_FOCUS_STYLE, 0) == 0;
                v.animate().scaleX(focused && emphasis ? 1.055f : 1f).scaleY(focused && emphasis ? 1.055f : 1f).setDuration(120).start();
                v.setElevation(focused ? dp(6) : dp(1));
                glassOverlay.setVisibility(focused && glassStyle ? View.VISIBLE : View.GONE);
                boolean outline = focused && !glassStyle;
                v.setBackground(iconBackground(iconShape, outline ? Color.argb(45, 45, 73, 99) : Color.TRANSPARENT,
                    outline ? COLOR_AQUA : Color.TRANSPARENT, dp(outline ? 3 : 0)));
            });
            iconFrame.setOnClickListener(v -> {
                if (!reorderMode) launchApp(packageName);
            });
            iconFrame.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
                if (!reorderMode && keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP) { focusFeaturedOrSettings(); return true; }
                if (!reorderMode || !packageName.equals(reorderingPackage)) return false;
                if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) { shiftReorderedApp(-1); return true; }
                if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) { shiftReorderedApp(1); return true; }
                return false;
            });
            iconFrame.setOnLongClickListener(v -> {
                showAppActions(packageName, label);
                return true;
            });
            tile.addView(iconFrame, new LinearLayout.LayoutParams(dp(iconSide), dp(iconSide)));
            TextView name = text(label.toUpperCase(Locale.getDefault()), 13, COLOR_MUTED, true);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(1);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setShadowLayer(dp(2), 0f, dp(1), Color.BLACK);
            name.setVisibility(showLabels ? View.VISIBLE : View.GONE);
            LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(dp(iconSide + 18), dp(showLabels ? 24 : 1));
            nameLp.topMargin = dp(3);
            tile.addView(name, nameLp);
            int tileHeight = dp(iconSide + (showLabels ? 30 : 6));
            LinearLayout.LayoutParams itemLp;
            if (distributeAcrossRow) {
                int cellWidth = dockWidthPx / visible.size() + (appIndex < dockWidthPx % visible.size() ? 1 : 0);
                itemLp = new LinearLayout.LayoutParams(cellWidth, tileHeight);
            } else {
                itemLp = new LinearLayout.LayoutParams(dp(iconSide + 30), tileHeight);
            }
            if (!distributeAcrossRow) itemLp.rightMargin = dp(10);
            tile.setTag(packageName);
            appsContainer.addView(tile, itemLp);
            appIndex++;
        }
    }

    private void focusFirstDockItem() {
        if (appsContainer == null || appsContainer.getChildCount() == 0) return;
        View tile = appsContainer.getChildAt(0);
        if (tile instanceof LinearLayout && ((LinearLayout) tile).getChildCount() > 0)
            ((LinearLayout) tile).getChildAt(0).requestFocus();
        else tile.requestFocus();
    }

    private void focusFeaturedOrFirstApp() {
        if (prefs.getBoolean(KEY_HERO, true) && heroInfo != null && heroInfo.requestFocus()) return;
        focusFirstDockItem();
    }

    private void focusFeaturedOrSettings() {
        if (prefs.getBoolean(KEY_HERO, true) && heroInfo != null
            && heroInfo.getVisibility() == View.VISIBLE && heroInfo.requestFocus()) return;
        if (settingsButton != null) settingsButton.requestFocus();
    }

    private void showAppActions(String packageName, String label) {
        List<String> choices = new ArrayList<>();
        List<Integer> actions = new ArrayList<>();
        choices.add("Open app"); actions.add(0);
        choices.add("Remove from Home favorites"); actions.add(5);
        choices.add("Reorder app"); actions.add(1);
        choices.add("App icon style · original / glass / mono"); actions.add(6);
        choices.add("App icon size · Small / Medium / Large"); actions.add(7);
        choices.add("App icon shape · Rounded / Circle / Square"); actions.add(9);
        choices.add("Choose transparent PNG icon"); actions.add(2);
        String custom = prefs.getString(KEY_CUSTOM_ICON_PREFIX + packageName, "");
        boolean overridden = prefs.contains(KEY_ICON_VARIANT_PREFIX + packageName);
        if ((custom != null && !custom.isEmpty()) || overridden) { choices.add("Reset this app to the global icon style"); actions.add(3); }
        choices.add("Open app settings"); actions.add(4);
        choices.add("Uninstall app"); actions.add(8);
        new AlertDialog.Builder(this).setTitle(label).setItems(choices.toArray(new String[0]), (dialog, which) -> {
            int action = actions.get(which);
            if (action == 0) launchApp(packageName);
            else if (action == 5) removeFromHomeFavorites(packageName);
            else if (action == 1) enterReorderMode(packageName);
            else if (action == 6) LauncherIconPack.showPicker(this, packageName, label, this::populateApps);
            else if (action == 7) LauncherIconPack.showSizePicker(this, this::populateApps);
            else if (action == 9) LauncherIconPack.showShapePicker(this, this::populateApps);
            else if (action == 2) chooseCustomIcon(packageName);
            else if (action == 3) {
                prefs.edit().remove(KEY_CUSTOM_ICON_PREFIX + packageName)
                    .remove(KEY_ICON_VARIANT_PREFIX + packageName).apply();
                populateApps();
                Toast.makeText(this, "This app follows the global icon style again.", Toast.LENGTH_SHORT).show();
            } else if (action == 4) {
                Intent appSettings = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + packageName));
                try { startActivity(appSettings); } catch (RuntimeException ignored) { }
            } else if (action == 8) {
                try {
                    startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + packageName)));
                } catch (RuntimeException e) {
                    Toast.makeText(this, "This TV does not allow uninstalling that app.", Toast.LENGTH_LONG).show();
                }
            }
        }).show();
    }

    private void removeFromHomeFavorites(String packageName) {
        if (reorderMode) cancelReorderMode();
        List<String> current = visibleAppPackages();
        int index = current.indexOf(packageName);
        String nextFocus = index >= 0 && index + 1 < current.size() ? current.get(index + 1)
            : (index > 0 ? current.get(index - 1) : null);
        List<String> hidden = splitList(prefs.getString(KEY_HIDDEN_APPS, ""));
        if (!hidden.contains(packageName)) hidden.add(packageName);
        StringBuilder saved = new StringBuilder();
        for (String pkg : hidden) { if (saved.length() > 0) saved.append('\n'); saved.append(pkg); }
        prefs.edit().putString(KEY_HIDDEN_APPS, saved.toString()).apply();
        populateApps();
        if (nextFocus != null) focusApp(nextFocus); else focusFirstDockItem();
        Toast.makeText(this, "Removed from Home favorites. Find it again in All Apps.", Toast.LENGTH_SHORT).show();
    }

    private List<String> visibleAppPackages() {
        List<String> packages = new ArrayList<>();
        if (appsContainer == null) return packages;
        for (int i = 0; i < appsContainer.getChildCount(); i++) {
            Object tag = appsContainer.getChildAt(i).getTag();
            if (tag instanceof String) packages.add((String) tag);
        }
        return packages;
    }

    private void enterReorderMode(String packageName) {
        reorderWorkingOrder = visibleAppPackages();
        if (!reorderWorkingOrder.contains(packageName)) return;
        reorderMode = true;
        reorderingPackage = packageName;
        reorderBar.setVisibility(View.VISIBLE);
        updateSlideDotsPosition();
        populateApps();
        focusReorderingApp();
    }

    private void shiftReorderedApp(int direction) {
        if (!reorderMode || reorderWorkingOrder == null) return;
        int current = reorderWorkingOrder.indexOf(reorderingPackage);
        int next = current + direction;
        if (current < 0 || next < 0 || next >= reorderWorkingOrder.size()) return;
        Collections.swap(reorderWorkingOrder, current, next);
        populateApps();
        focusReorderingApp();
    }

    private void finishReorderMode() {
        if (reorderWorkingOrder != null) {
            List<String> order = new ArrayList<>(reorderWorkingOrder);
            for (String old : splitList(prefs.getString(KEY_APP_ORDER, ""))) if (!order.contains(old)) order.add(old);
            StringBuilder saved = new StringBuilder();
            for (String pkg : order) { if (saved.length() > 0) saved.append('\n'); saved.append(pkg); }
            prefs.edit().putString(KEY_APP_ORDER, saved.toString()).apply();
        }
        exitReorderMode(true);
        Toast.makeText(this, "App order saved.", Toast.LENGTH_SHORT).show();
    }

    private void cancelReorderMode() {
        if (!reorderMode) return;
        exitReorderMode(true);
        Toast.makeText(this, "Reorder cancelled. Original order kept.", Toast.LENGTH_SHORT).show();
    }

    private void exitReorderMode(boolean restoreFocus) {
        String selectedPackage = reorderingPackage;
        reorderMode = false;
        reorderingPackage = null;
        reorderWorkingOrder = null;
        if (reorderBar != null) reorderBar.setVisibility(View.GONE);
        updateSlideDotsPosition();
        populateApps();
        if (restoreFocus) focusApp(selectedPackage);
    }

    private void focusReorderingApp() {
        focusApp(reorderingPackage);
    }

    private boolean focusApp(String packageName) {
        if (packageName == null || appsContainer == null) return false;
        for (int i = 0; i < appsContainer.getChildCount(); i++) {
            View tile = appsContainer.getChildAt(i);
            if (packageName.equals(tile.getTag()) && tile instanceof LinearLayout && ((LinearLayout) tile).getChildCount() > 0) {
                View icon = ((LinearLayout) tile).getChildAt(0);
                icon.requestFocus();
                appScroll.post(() -> appScroll.smoothScrollTo(Math.max(0, tile.getLeft() - dp(40)), 0));
                return true;
            }
        }
        return false;
    }

    private String focusedAppPackage() {
        View current = getCurrentFocus();
        while (current != null) {
            Object tag = current.getTag();
            if (tag instanceof String && appsContainer != null) {
                String packageName = (String) tag;
                for (int i = 0; i < appsContainer.getChildCount(); i++) {
                    if (packageName.equals(appsContainer.getChildAt(i).getTag())) return packageName;
                }
            }
            android.view.ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
        }
        return "";
    }

    private void chooseCustomIcon(String packageName) {
        pendingCustomIconPackage = packageName;
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("image/png");
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(picker, PICK_CUSTOM_ICON); }
        catch (RuntimeException e) { Toast.makeText(this, "An image picker is unavailable on this TV.", Toast.LENGTH_LONG).show(); }
    }

    private void loadCustomIcon(String uriValue, ImageView target) {
        io.execute(() -> {
            Bitmap bitmap = null;
            try (InputStream input = getContentResolver().openInputStream(Uri.parse(uriValue))) {
                if (input != null) {
                    byte[] bytes = readBounded(input, 12 * 1024 * 1024);
                    BitmapFactory.Options bounds = new BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                    int sample = 1;
                    while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2;
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inSampleSize = sample;
                    bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                }
            } catch (Exception ignored) { }
            Bitmap ready = bitmap;
            if (ready != null) runOnUiThread(() -> {
                if (!destroyed && uriValue.equals(target.getTag())) target.setImageBitmap(ready);
            });
        });
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_CUSTOM_ICON || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            if ((data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (RuntimeException ignored) { }
        if (pendingCustomIconPackage != null) {
            prefs.edit().putString(KEY_CUSTOM_ICON_PREFIX + pendingCustomIconPackage, uri.toString()).apply();
            populateApps();
            Toast.makeText(this, "Custom icon saved for this app.", Toast.LENGTH_SHORT).show();
        }
        pendingCustomIconPackage = null;
    }

    private void setDockHeightDp(int heightDp) {
        dockHeightDp = heightDp;
        if (appScroll == null) return;
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) appScroll.getLayoutParams();
        if (params.height != dp(heightDp)) {
            params.height = dp(heightDp);
            appScroll.setLayoutParams(params);
        }
        updateSlideDotsPosition();
    }

    private void updateSlideDotsPosition() {
        if (slideDots != null) {
            FrameLayout.LayoutParams dots = (FrameLayout.LayoutParams) slideDots.getLayoutParams();
            dots.bottomMargin = dp(dockHeightDp + 24 + (reorderMode ? 48 : 0));
            slideDots.setLayoutParams(dots);
        }
    }

    private void collect(PackageManager pm, List<ResolveInfo> into, String category) {
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(category);
        List<ResolveInfo> list = pm.queryIntentActivities(intent, 0);
        for (ResolveInfo item : list) if (item.activityInfo != null && item.activityInfo.exported) into.add(item);
    }

    private List<String> splitList(String value) {
        List<String> out = new ArrayList<>();
        if (value == null || value.trim().isEmpty()) return out;
        for (String item : value.split("\\n")) if (!item.trim().isEmpty() && !out.contains(item)) out.add(item);
        return out;
    }

    private void launchApp(String packageName) {
        PackageManager pm = getPackageManager();
        Intent launch = pm.getLeanbackLaunchIntentForPackage(packageName);
        if (launch == null) launch = pm.getLaunchIntentForPackage(packageName);
        if (launch == null) {
            Toast.makeText(this, "This app cannot be opened from the TV home screen.", Toast.LENGTH_SHORT).show();
            return;
        }
        try { startActivity(launch); }
        catch (RuntimeException e) { Toast.makeText(this, "Could not open this app.", Toast.LENGTH_SHORT).show(); }
    }

    private void openAllApps() {
        try { startActivity(new Intent(this, AllAppsActivity.class)); }
        catch (RuntimeException e) { Toast.makeText(this, "Luma All Apps could not be opened.", Toast.LENGTH_SHORT).show(); }
    }

    private void chooseHome() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                RoleManager roles = getSystemService(RoleManager.class);
                if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 41);
                    return;
                }
            }
            startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
        } catch (RuntimeException ex) {
            new AlertDialog.Builder(this).setTitle("Home selection unavailable")
                .setMessage("This TV's software may restrict third-party Home apps. Luma TV cannot bypass system policy.")
                .setPositiveButton("Open TV settings", (d, w) -> openSettings())
                .setNegativeButton("Close", null).show();
        }
    }

    private boolean isDefaultHome() {
        try {
            ResolveInfo resolved = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
            return resolved != null && resolved.activityInfo != null
                && getPackageName().equals(resolved.activityInfo.packageName);
        } catch (RuntimeException ignored) { return false; }
    }

    private void updateHomeStatus() {
        String current = "not set as default";
        boolean isDefault = false;
        try {
            ResolveInfo resolved = getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
            if (resolved != null && resolved.activityInfo != null) {
                isDefault = getPackageName().equals(resolved.activityInfo.packageName);
                current = isDefault ? "is your current Home app" : "current Home: " + resolved.loadLabel(getPackageManager());
            }
        } catch (RuntimeException ignored) { current = "Home status unavailable"; }
        if (homeStatus != null) homeStatus.setText("Luma TV " + current + " · TV policy applies");
        if (homeBanner != null) {
            boolean dismissed = prefs != null && prefs.getBoolean(KEY_HOME_BANNER_DISMISSED, false);
            homeBanner.setVisibility(isDefault || dismissed ? View.GONE : View.VISIBLE);
        }
    }

    private void openSettings() {
        try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        catch (RuntimeException e) { Toast.makeText(this, "TV Settings are not available on this device.", Toast.LENGTH_LONG).show(); }
    }

    private Button actionButton(String label, boolean primary, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(primary ? Color.rgb(8, 24, 34) : COLOR_TEXT);
        b.setTextSize(13);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setFocusable(true);
        b.setFocusableInTouchMode(false);
        b.setBackground(round(primary ? COLOR_AQUA : COLOR_PANEL, dp(12), Color.argb(85, 180, 205, 225), dp(1)));
        b.setOnFocusChangeListener((v, focused) -> {
            v.setScaleX(focused ? 1.045f : 1f);
            v.setScaleY(focused ? 1.045f : 1f);
            v.setElevation(focused ? dp(9) : dp(1));
            v.setBackground(round(focused ? Color.rgb(45, 73, 99) : (primary ? COLOR_AQUA : COLOR_PANEL), dp(12), focused ? COLOR_AQUA : Color.argb(75, 180, 205, 225), dp(focused ? 3 : 1)));
            b.setTextColor(focused && !primary ? COLOR_AQUA : (primary ? Color.rgb(8, 24, 34) : COLOR_TEXT));
        });
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private Button topControlButton(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(Color.argb(225, 255, 255, 255));
        b.setTextSize(label.equals("↻") ? 22 : label.equals("⚙") ? 19 : 12);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setFocusable(true);
        b.setFocusableInTouchMode(false);
        b.setMinWidth(0);
        b.setMinHeight(0);
        b.setPadding(dp(2), 0, dp(2), 0);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setOnFocusChangeListener((v, focused) -> {
            v.animate().scaleX(focused ? 1.08f : 1f).scaleY(focused ? 1.08f : 1f).setDuration(110).start();
            v.setElevation(0f);
            b.setTextColor(Color.WHITE);
            b.setShadowLayer(focused ? dp(8) : 0f, 0f, 0f, Color.argb(210, 255, 255, 255));
            b.setBackgroundColor(Color.TRANSPARENT);
        });
        b.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
            if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP && heroInfo != null && prefs != null
                && prefs.getBoolean(KEY_HERO, true) && heroInfo.getVisibility() == View.VISIBLE && heroInfo.requestFocus()) return true;
            if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) { focusFirstDockItem(); return true; }
            return false;
        });
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private Drawable fourSquareIcon() {
        return new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override public void draw(Canvas canvas) {
                android.graphics.Rect bounds = getBounds();
                float gap = dp(3);
                float cell = (Math.min(bounds.width(), bounds.height()) - gap) / 2f;
                float left = bounds.centerX() - cell - gap / 2f;
                float top = bounds.centerY() - cell - gap / 2f;
                float radius = dp(2);
                paint.setColor(Color.argb(235, 255, 255, 255));
                canvas.drawRoundRect(left, top, left + cell, top + cell, radius, radius, paint);
                canvas.drawRoundRect(left + cell + gap, top, left + 2 * cell + gap, top + cell, radius, radius, paint);
                canvas.drawRoundRect(left, top + cell + gap, left + cell, top + 2 * cell + gap, radius, radius, paint);
                canvas.drawRoundRect(left + cell + gap, top + cell + gap, left + 2 * cell + gap, top + 2 * cell + gap, radius, radius, paint);
            }
            @Override public int getIntrinsicWidth() { return dp(20); }
            @Override public int getIntrinsicHeight() { return dp(20); }
            @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(color);
        t.setTextSize(size);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    /** 0 rounded square, 1 circle, 2 plain square. The tile is clipped to this outline. */
    private GradientDrawable iconBackground(int shape, int color, int strokeColor, int strokeWidth) {
        int radius = shape == 1 ? dp(400) : shape == 2 ? 0 : dp(15);
        return round(color, radius, strokeColor, strokeWidth);
    }

    private GradientDrawable round(int color, int radius, int strokeColor, int strokeWidth) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(radius); d.setStroke(strokeWidth, strokeColor); return d;
    }

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + .5f); }

    private int heroInfoWidthDp() {
        android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
        float density = metrics.density > 0f ? metrics.density : 1f;
        int screenWidthDp = Math.round(metrics.widthPixels / density);
        int availableWidthDp = Math.max(320, screenWidthDp - 2 * 48 - 16);
        return Math.max(320, Math.min(820, Math.round(availableWidthDp * .58f)));
    }

    private final class MediaItem {
        final String title, type, year, description, rating, id, imageUrl;
        final double popularity;
        MediaItem(String title, String type, String year, String description, String rating, String id, String imageUrl, double popularity) {
            this.title=title; this.type=type; this.year=year; this.description=description; this.rating=rating; this.id=id; this.imageUrl=imageUrl; this.popularity=popularity;
        }
        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject(); o.put("title", title); o.put("type", type); o.put("year", year); o.put("description", description); o.put("rating", rating); o.put("id", id); o.put("image", imageUrl); o.put("popularity", popularity); return o;
        }
    }

    private static final class WatchItem {
        final String title, posterUri, intentUri, ownerPackage;
        final long positionMs, durationMs, engagementMs, rowId;
        WatchItem(String title, String posterUri, String intentUri, String ownerPackage,
                  long positionMs, long durationMs, long engagementMs, long rowId) {
            this.title = title;
            this.posterUri = posterUri;
            this.intentUri = intentUri;
            this.ownerPackage = ownerPackage;
            this.positionMs = positionMs;
            this.durationMs = durationMs;
            this.engagementMs = engagementMs;
            this.rowId = rowId;
        }
    }
}
