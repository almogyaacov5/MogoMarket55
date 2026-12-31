package com.mogomarket.app;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.GenericTypeIndicator;
import com.google.firebase.storage.FirebaseStorage;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Keeps trade screenshots in the app's private storage on this phone and records their names on
 * the trade. Cloud storage needs a paid Firebase plan, so the images themselves are not uploaded.
 */
public class TradeScreenshotStorage {
    public interface Callback {
        void onResult(boolean success, String message);
    }

    /** Marks a screenshot kept on the phone; anything else is an older cloud upload. */
    private static final String LOCAL_PREFIX = "local:";
    /** Also named in file_paths.xml and the backup rules. */
    private static final String FOLDER = "trade-screenshots";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    /**
     * @param userRef   users/{uid} database reference
     * @param tradePath path of the trade relative to userRef, e.g. "portfolio-stocks/AAPL"
     */
    public static void saveAndAttach(Context context, Uri uri, DatabaseReference userRef,
                                     String tradePath, Callback callback) {
        if (context == null || uri == null || userRef == null || tradePath == null) {
            report(callback, false, "Could not save the screenshot");
            return;
        }
        Context app = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        IO.execute(() -> {
            File file = copyToPhone(app, uri);
            main.post(() -> {
                if (file == null) {
                    report(callback, false, "Could not save the screenshot");
                } else {
                    attach(userRef.child(tradePath), file, callback);
                }
            });
        });
    }

    private static File copyToPhone(Context context, Uri uri) {
        String type = context.getContentResolver().getType(uri);
        String extension = type == null
                ? null : MimeTypeMap.getSingleton().getExtensionFromMimeType(type);
        File folder = new File(context.getFilesDir(), FOLDER);
        if (!folder.isDirectory() && !folder.mkdirs()) return null;
        File file = new File(folder,
                UUID.randomUUID() + "." + (extension == null ? "jpg" : extension));
        try (InputStream input = context.getContentResolver().openInputStream(uri);
             OutputStream output = new FileOutputStream(file)) {
            if (input == null) throw new IOException("Could not open the picked image");
            byte[] buffer = new byte[16 * 1024];
            for (int read; (read = input.read(buffer)) != -1; ) output.write(buffer, 0, read);
            return file;
        } catch (IOException | SecurityException error) {
            android.util.Log.w("TradeScreenshot", "Could not copy the screenshot", error);
            file.delete();
            return null;
        }
    }

    private static void attach(DatabaseReference tradeRef, File file, Callback callback) {
        tradeRef.get().addOnCompleteListener(task -> {
            if (!task.isSuccessful() || task.getResult() == null || !task.getResult().exists()) {
                file.delete();
                report(callback, false, "Trade not found, screenshot was not saved");
                return;
            }
            DataSnapshot snapshot = task.getResult();
            List<String> paths = readList(snapshot.child("screenshotPaths"));
            List<String> urls = readList(snapshot.child("screenshotUrls"));
            paths.add(LOCAL_PREFIX + file.getName());
            urls.add(LOCAL_PREFIX + file.getName());
            Map<String, Object> update = new HashMap<>();
            update.put("screenshotPaths", paths);
            update.put("screenshotUrls", urls);
            tradeRef.updateChildren(update)
                    .addOnSuccessListener(unused -> report(callback, true, "Screenshot saved"))
                    .addOnFailureListener(error ->
                            report(callback, false, "Could not save screenshot: " + error.getMessage()));
        });
    }

    /** Opens a screenshot in the phone's image viewer. */
    public static void open(Context context, String reference) {
        if (context == null || reference == null) return;
        Intent view;
        if (reference.startsWith(LOCAL_PREFIX)) {
            File file = localFile(context, reference);
            if (!file.isFile()) {
                AppLanguage.toast(context, "This screenshot is saved on another phone",
                        Toast.LENGTH_LONG).show();
                return;
            }
            Uri uri = FileProvider.getUriForFile(context,
                    context.getPackageName() + ".screenshots", file);
            view = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            view = new Intent(Intent.ACTION_VIEW, Uri.parse(reference));
        }
        try {
            context.startActivity(view);
        } catch (ActivityNotFoundException error) {
            AppLanguage.toast(context, "No app can open this screenshot", Toast.LENGTH_SHORT).show();
        }
    }

    /** Small pictures of the screenshots kept on this phone; a tap opens the full one. */
    static android.view.View previews(Context context, StockData trade) {
        android.widget.LinearLayout box = new android.widget.LinearLayout(context);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        List<String> all = trade.screenshotUrls == null ? new ArrayList<>() : trade.screenshotUrls;
        for (String reference : all) {
            if (reference == null || !reference.startsWith(LOCAL_PREFIX)) continue;
            File file = localFile(context, reference);
            if (!file.isFile()) continue;
            android.graphics.BitmapFactory.Options half = new android.graphics.BitmapFactory.Options();
            half.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(file.getPath(), half);
            half.inSampleSize = Math.max(1, Math.max(half.outWidth, half.outHeight) / 1000);
            half.inJustDecodeBounds = false;
            android.widget.ImageView image = new android.widget.ImageView(context);
            image.setImageBitmap(android.graphics.BitmapFactory.decodeFile(file.getPath(), half));
            image.setAdjustViewBounds(true);
            image.setMaxHeight(Ui.dp(context, 260));
            image.setContentDescription(AppLanguage.tr("Trade screenshots"));
            image.setPadding(0, Ui.dp(context, 12), 0, 0);
            image.setOnClickListener(v -> open(context, reference));
            box.addView(image);
        }
        return box;
    }

    private static File localFile(Context context, String reference) {
        // getName() keeps a stored value from pointing outside the folder.
        String name = new File(reference.substring(LOCAL_PREFIX.length())).getName();
        return new File(new File(context.getFilesDir(), FOLDER), name);
    }

    @NonNull
    private static List<String> readList(DataSnapshot snapshot) {
        List<String> list = snapshot.getValue(new GenericTypeIndicator<List<String>>() { });
        return list == null ? new ArrayList<>() : new ArrayList<>(list);
    }

    public static void deleteAll(Context context, List<String> paths) {
        if (paths == null) return;
        for (String path : paths) {
            if (path == null || path.trim().isEmpty()) continue;
            if (path.startsWith(LOCAL_PREFIX)) {
                if (context != null) localFile(context, path).delete();
            } else {
                FirebaseStorage.getInstance().getReference().child(path).delete();
            }
        }
    }

    private static void report(Callback callback, boolean success, String message) {
        if (callback != null) callback.onResult(success, message);
    }
}
