package com.lumatv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.LruCache;

import java.util.ArrayDeque;
import java.util.Map;

/** Optional treatments applied to installed apps' own logo artwork. */
final class LauncherIconPack {
    static final int STYLE_ORIGINAL = 0;
    static final int STYLE_WHITE_GLASS = 1;
    static final int STYLE_GLASS_TILE = 2;
    static final int STYLE_MONO = 3;

    static final String[] STYLE_NAMES = {"Original icon", "White glass", "Glass tile", "Mono aqua"};
    private static final int ICON_PIXELS = 256;
    private static final int TILE_INSET = 40;
    private static final int TILE_RADIUS = 52;
    private static final int MONO_COLOR = Color.rgb(168, 232, 223);

    private static final LruCache<String, Bitmap> BITMAPS = new LruCache<String, Bitmap>(12 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return Math.max(1, value.getByteCount() / 1024); }
    };

    private LauncherIconPack() { }

    /** Effective style: an explicit per-app choice, otherwise the global default. */
    static int effectiveStyle(SharedPreferences prefs, String packageName) {
        return prefs.getInt(MainActivity.KEY_ICON_VARIANT_PREFIX + packageName,
            prefs.getInt(MainActivity.KEY_ICON_STYLE, STYLE_ORIGINAL));
    }

    static Drawable resolve(Activity activity, String packageName, String label, Drawable installedIcon) {
        SharedPreferences prefs = activity.getSharedPreferences(MainActivity.PREFS, Activity.MODE_PRIVATE);
        int style = effectiveStyle(prefs, packageName);
        if (style == STYLE_ORIGINAL || installedIcon == null) return installedIcon;
        String key = style + ":" + packageName;
        Bitmap bitmap = BITMAPS.get(key);
        if (bitmap == null) {
            bitmap = render(installedIcon, style);
            if (bitmap != null) BITMAPS.put(key, bitmap);
        }
        return bitmap == null ? installedIcon : new BitmapDrawable(activity.getResources(), bitmap);
    }

    private static Bitmap render(Drawable installedIcon, int style) {
        if (style == STYLE_GLASS_TILE) return makeGlassTileBitmap(installedIcon);
        Bitmap silhouette = makeSilhouetteBitmap(installedIcon, style == STYLE_MONO ? MONO_COLOR : Color.WHITE);
        return silhouette;
    }

    /** Draws the app's artwork into a square bitmap so it can be masked or tinted. */
    private static Bitmap drawToBitmap(Drawable source) {
        Bitmap layer = Bitmap.createBitmap(ICON_PIXELS, ICON_PIXELS, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(layer);
        Rect oldBounds = new Rect(source.getBounds());
        source.setBounds(0, 0, ICON_PIXELS, ICON_PIXELS);
        source.draw(canvas);
        source.setBounds(oldBounds);
        return layer;
    }

    /** One flat colour, original shape preserved; background removed where it is detectable. */
    private static Bitmap makeSilhouetteBitmap(Drawable installedIcon, int tint) {
        if (installedIcon == null) return null;
        Drawable source = installedIcon;
        boolean adaptiveForeground = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && installedIcon instanceof AdaptiveIconDrawable) {
            Drawable foreground = ((AdaptiveIconDrawable) installedIcon).getForeground();
            if (foreground != null) {
                source = foreground;
                adaptiveForeground = true;
            }
        }
        Bitmap layer = drawToBitmap(source);
        int[] pixels = new int[ICON_PIXELS * ICON_PIXELS];
        layer.getPixels(pixels, 0, ICON_PIXELS, 0, 0, ICON_PIXELS, ICON_PIXELS);
        if (!adaptiveForeground) removeConnectedEdgeBackground(pixels);
        boolean visible = false;
        int r = Color.red(tint), g = Color.green(tint), b = Color.blue(tint);
        for (int i = 0; i < pixels.length; i++) {
            int alpha = Color.alpha(pixels[i]);
            if (alpha <= 2) { pixels[i] = Color.TRANSPARENT; continue; }
            visible = true;
            int softened = Math.min(242, Math.round(alpha * 0.95f));
            pixels[i] = Color.argb(softened, r, g, b);
        }
        if (!visible) { layer.recycle(); return null; }
        layer.setPixels(pixels, 0, ICON_PIXELS, 0, 0, ICON_PIXELS, ICON_PIXELS);
        return layer;
    }

    /** Frosted rounded tile with the untouched, full-colour app icon inside. */
    private static Bitmap makeGlassTileBitmap(Drawable installedIcon) {
        if (installedIcon == null) return null;
        Bitmap tile = Bitmap.createBitmap(ICON_PIXELS, ICON_PIXELS, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(tile);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(Color.argb(46, 255, 255, 255));
        RectF box = new RectF(0, 0, ICON_PIXELS, ICON_PIXELS);
        canvas.drawRoundRect(box, TILE_RADIUS, TILE_RADIUS, fill);
        fill.setStyle(Paint.Style.STROKE);
        fill.setStrokeWidth(2f);
        fill.setColor(Color.argb(64, 255, 255, 255));
        canvas.drawRoundRect(new RectF(1, 1, ICON_PIXELS - 1, ICON_PIXELS - 1), TILE_RADIUS, TILE_RADIUS, fill);

        int inner = ICON_PIXELS - 2 * TILE_INSET;
        Bitmap icon = Bitmap.createBitmap(inner, inner, Bitmap.Config.ARGB_8888);
        Canvas iconCanvas = new Canvas(icon);
        Rect oldBounds = new Rect(installedIcon.getBounds());
        installedIcon.setBounds(0, 0, inner, inner);
        installedIcon.draw(iconCanvas);
        installedIcon.setBounds(oldBounds);

        // round the icon's own corners so it sits inside the tile cleanly
        Paint mask = new Paint(Paint.ANTI_ALIAS_FLAG);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        Canvas maskCanvas = new Canvas(icon);
        maskCanvas.drawRoundRect(new RectF(0, 0, inner, inner), TILE_RADIUS - 12, TILE_RADIUS - 12, mask);

        canvas.drawBitmap(icon, TILE_INSET, TILE_INSET, null);
        icon.recycle();
        return tile;
    }

    /** For legacy opaque launcher bitmaps, discard only flat background regions connected to an edge. */
    private static void removeConnectedEdgeBackground(int[] pixels) {
        int w = ICON_PIXELS, h = ICON_PIXELS, count = w * h;
        int[] seeds = {pixels[0], pixels[w - 1], pixels[(h - 1) * w], pixels[count - 1]};
        boolean[] seen = new boolean[count];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int x = 0; x < w; x++) { enqueueIfBackground(x, pixels, seeds, seen, queue); enqueueIfBackground((h - 1) * w + x, pixels, seeds, seen, queue); }
        for (int y = 1; y < h - 1; y++) { enqueueIfBackground(y * w, pixels, seeds, seen, queue); enqueueIfBackground(y * w + w - 1, pixels, seeds, seen, queue); }
        while (!queue.isEmpty()) {
            int p = queue.removeFirst();
            pixels[p] = Color.TRANSPARENT;
            int x = p % w, y = p / w;
            if (x > 0) enqueueIfBackground(p - 1, pixels, seeds, seen, queue);
            if (x + 1 < w) enqueueIfBackground(p + 1, pixels, seeds, seen, queue);
            if (y > 0) enqueueIfBackground(p - w, pixels, seeds, seen, queue);
            if (y + 1 < h) enqueueIfBackground(p + w, pixels, seeds, seen, queue);
        }
    }

    private static void enqueueIfBackground(int index, int[] pixels, int[] seeds, boolean[] seen, ArrayDeque<Integer> queue) {
        if (seen[index] || Color.alpha(pixels[index]) < 8) return;
        int color = pixels[index];
        for (int seed : seeds) {
            if (colorDistance(color, seed) <= 38) {
                seen[index] = true;
                queue.addLast(index);
                return;
            }
        }
    }

    private static int colorDistance(int a, int b) {
        return Math.max(Math.max(Math.abs(Color.red(a) - Color.red(b)), Math.abs(Color.green(a) - Color.green(b))), Math.abs(Color.blue(a) - Color.blue(b)));
    }

    /** Per-app picker: follow the global style, or override this one app. */
    static void showPicker(Activity activity, String packageName, String label, Runnable onApplied) {
        SharedPreferences prefs = activity.getSharedPreferences(MainActivity.PREFS, Activity.MODE_PRIVATE);
        int effective = effectiveStyle(prefs, packageName);
        boolean overridden = prefs.contains(MainActivity.KEY_ICON_VARIANT_PREFIX + packageName);
        String[] items = new String[STYLE_NAMES.length + 1];
        items[0] = "Follow global style" + (overridden ? "" : " (current)");
        for (int i = 0; i < STYLE_NAMES.length; i++) {
            items[i + 1] = STYLE_NAMES[i] + (effective == i ? " · current" : "");
        }
        new AlertDialog.Builder(activity)
            .setTitle("App icon · " + label)
            .setItems(items, (dialog, which) -> {
                if (which == 0) prefs.edit().remove(MainActivity.KEY_ICON_VARIANT_PREFIX + packageName).apply();
                else prefs.edit().putInt(MainActivity.KEY_ICON_VARIANT_PREFIX + packageName, which - 1).apply();
                prefs.edit().remove(MainActivity.KEY_CUSTOM_ICON_PREFIX + packageName).apply();
                if (onApplied != null) onApplied.run();
            })
            .setNegativeButton("CANCEL", null)
            .show();
    }

    /** Applies one style everywhere and clears per-app overrides. */
    static void applyStyleToAll(Activity activity, int style, Runnable onApplied) {
        SharedPreferences prefs = activity.getSharedPreferences(MainActivity.PREFS, Activity.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit().putInt(MainActivity.KEY_ICON_STYLE, style);
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (entry.getKey().startsWith(MainActivity.KEY_ICON_VARIANT_PREFIX)) editor.remove(entry.getKey());
        }
        editor.apply();
        if (onApplied != null) onApplied.run();
    }

    static void showShapePicker(Activity activity, Runnable onApplied) {
        SharedPreferences prefs = activity.getSharedPreferences(MainActivity.PREFS, Activity.MODE_PRIVATE);
        String[] names = {"Rounded square", "Circle", "Square"};
        int selected = Math.max(0, Math.min(2, prefs.getInt(MainActivity.KEY_ICON_SHAPE, 0)));
        new AlertDialog.Builder(activity)
            .setTitle("App icon shape · Home and All Apps")
            .setSingleChoiceItems(names, selected, (dialog, which) -> {
                prefs.edit().putInt(MainActivity.KEY_ICON_SHAPE, which).apply();
                dialog.dismiss();
                if (onApplied != null) onApplied.run();
            })
            .setNegativeButton("CANCEL", null)
            .show();
    }

    static void showSizePicker(Activity activity, Runnable onApplied) {
        SharedPreferences prefs = activity.getSharedPreferences(MainActivity.PREFS, Activity.MODE_PRIVATE);
        int current = prefs.getInt(MainActivity.KEY_ICON_SIZE, 126);
        String[] names = {"Small", "Medium", "Large"};
        int selected = current <= 100 ? 0 : current >= 162 ? 2 : 1;
        new AlertDialog.Builder(activity)
            .setTitle("App icon size · applies on Home and All Apps")
            .setSingleChoiceItems(names, selected, (dialog, which) -> {
                int[] values = {100, 126, 162};
                prefs.edit().putInt(MainActivity.KEY_ICON_SIZE, values[which]).apply();
                dialog.dismiss();
                if (onApplied != null) onApplied.run();
            })
            .setNegativeButton("CANCEL", null)
            .show();
    }
}
