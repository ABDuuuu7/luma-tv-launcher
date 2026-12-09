package com.lumatv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.LruCache;

import java.util.ArrayDeque;

/** Per-app white/glass treatment of each installed app's own logo. */
final class LauncherIconPack {
    private static final int ICON_PIXELS = 256;
    private static final int WHITE_GLASS = 1;
    private static final LruCache<String, Bitmap> BITMAPS = new LruCache<String, Bitmap>(4 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return Math.max(1, value.getByteCount() / 1024); }
    };

    private LauncherIconPack() { }

    static Drawable resolve(Activity activity, String packageName, String label, Drawable installedIcon) {
        SharedPreferences prefs = activity.getSharedPreferences(MainActivity.PREFS, Activity.MODE_PRIVATE);
        int style = prefs.getInt(MainActivity.KEY_ICON_VARIANT_PREFIX + packageName, 0);
        if (style != WHITE_GLASS) return installedIcon;
        Bitmap bitmap = BITMAPS.get(packageName);
        if (bitmap == null) {
            bitmap = makeWhiteGlassBitmap(installedIcon);
            if (bitmap != null) BITMAPS.put(packageName, bitmap);
        }
        return bitmap == null ? installedIcon : new BitmapDrawable(activity.getResources(), bitmap);
    }

    /** One white-glass style preserves the actual logo shape; the background remains clear. */
    private static Bitmap makeWhiteGlassBitmap(Drawable installedIcon) {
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
        Bitmap layer = Bitmap.createBitmap(ICON_PIXELS, ICON_PIXELS, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(layer);
        Rect oldBounds = new Rect(source.getBounds());
        source.setBounds(0, 0, ICON_PIXELS, ICON_PIXELS);
        source.draw(canvas);
        source.setBounds(oldBounds);

        int[] pixels = new int[ICON_PIXELS * ICON_PIXELS];
        layer.getPixels(pixels, 0, ICON_PIXELS, 0, 0, ICON_PIXELS, ICON_PIXELS);
        if (!adaptiveForeground) removeConnectedEdgeBackground(pixels);
        boolean hasVisiblePixels = false;
        for (int i = 0; i < pixels.length; i++) {
            int alpha = Color.alpha(pixels[i]);
            if (alpha <= 2) { pixels[i] = Color.TRANSPARENT; continue; }
            hasVisiblePixels = true;
            // Consistent milky-white glass mark; original alpha keeps antialiased edges soft.
            int glassAlpha = Math.min(242, Math.round(alpha * 0.95f));
            pixels[i] = Color.argb(glassAlpha, 247, 251, 255);
        }
        if (!hasVisiblePixels) { layer.recycle(); return null; }
        layer.setPixels(pixels, 0, ICON_PIXELS, 0, 0, ICON_PIXELS, ICON_PIXELS);
        return layer;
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

    static void showPicker(Activity activity, String packageName, String label, Runnable onApplied) {
        SharedPreferences prefs = activity.getSharedPreferences(MainActivity.PREFS, Activity.MODE_PRIVATE);
        boolean selected = prefs.getInt(MainActivity.KEY_ICON_VARIANT_PREFIX + packageName, 0) == WHITE_GLASS;
        new AlertDialog.Builder(activity)
            .setTitle("App icon · " + label)
            .setItems(new String[]{selected ? "White glass · selected" : "White glass · keep original logo"}, (dialog, which) -> {
                prefs.edit().putInt(MainActivity.KEY_ICON_VARIANT_PREFIX + packageName, WHITE_GLASS)
                    .remove(MainActivity.KEY_CUSTOM_ICON_PREFIX + packageName).apply();
                if (onApplied != null) onApplied.run();
            })
            .setNeutralButton("USE ORIGINAL APP ICON", (dialog, which) -> {
                prefs.edit().remove(MainActivity.KEY_ICON_VARIANT_PREFIX + packageName)
                    .remove(MainActivity.KEY_CUSTOM_ICON_PREFIX + packageName).apply();
                if (onApplied != null) onApplied.run();
            })
            .setNegativeButton("CANCEL", null)
            .show();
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
