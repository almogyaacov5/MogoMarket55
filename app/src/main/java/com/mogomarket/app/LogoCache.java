package com.mogomarket.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Company logos, kept in memory and in the app cache folder so each is downloaded once. */
final class LogoCache {

    private static final LruCache<String, Bitmap> MEMORY = new LruCache<String, Bitmap>(8 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount() / 1024;
        }
    };

    private LogoCache() {}

    @Nullable
    static Bitmap fromMemory(String symbol) {
        return MEMORY.get(symbol);
    }

    static void remember(String symbol, Bitmap bitmap) {
        MEMORY.put(symbol, bitmap);
    }

    /** The saved image file's bytes decoded, or null if this logo was never saved. */
    @Nullable
    static Bitmap fromDisk(Context context, String symbol) {
        File file = file(context, symbol);
        return file.isFile() ? BitmapFactory.decodeFile(file.getPath()) : null;
    }

    static void save(Context context, String symbol, Bitmap bitmap) {
        File file = file(context, symbol);
        File folder = file.getParentFile();
        if (folder == null || (!folder.isDirectory() && !folder.mkdirs())) return;
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException ignored) {
            // The logo is downloaded again next time.
        }
    }

    private static File file(Context context, String symbol) {
        return new File(new File(context.getCacheDir(), "logos"),
                symbol.replaceAll("[^A-Za-z0-9._-]", "_") + ".png");
    }
}
