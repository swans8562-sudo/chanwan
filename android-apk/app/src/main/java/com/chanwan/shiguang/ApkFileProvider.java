package com.chanwan.shiguang;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

public class ApkFileProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        return true;
    }

    private File resolveTargetFile(Uri uri) {
        if (getContext() == null) return null;
        String path = (uri != null && uri.getPath() != null) ? uri.getPath() : "";
        String seg = (uri != null && uri.getLastPathSegment() != null) ? uri.getLastPathSegment() : "";
        String safeSeg = seg.replaceAll("[^a-zA-Z0-9._-]", "");
        if (path.contains("capture_photo")) {
            String fn = (safeSeg.startsWith("capture_photo_") && safeSeg.endsWith(".jpg"))
                    ? ("cw_cam_" + safeSeg.substring("capture_".length()))
                    : "cw_cam_photo.jpg";
            return new File(getContext().getCacheDir(), fn);
        }
        if (path.contains("capture_video")) {
            String fn = (safeSeg.startsWith("capture_video_") && safeSeg.endsWith(".mp4"))
                    ? ("cw_cam_" + safeSeg.substring("capture_".length()))
                    : "cw_cam_video.mp4";
            return new File(getContext().getCacheDir(), fn);
        }
        if (path.contains("multi_pick_") && safeSeg.startsWith("multi_pick_")) {
            String fn = "cw_pick_" + safeSeg.substring("multi_pick_".length());
            return new File(getContext().getCacheDir(), fn);
        }
        if (path.contains("custom_notif_tone_")) {
            String ext = ".mp3";
            String lower = safeSeg.toLowerCase();
            if (lower.endsWith(".wav")) ext = ".wav";
            else if (lower.endsWith(".ogg")) ext = ".ogg";
            else if (lower.endsWith(".m4a") || lower.endsWith(".mp4") || lower.endsWith(".aac")) ext = ".m4a";
            return new File(getContext().getFilesDir(), "cw_custom_notif_sound" + ext);
        }
        return new File(getContext().getCacheDir(), "chanwan-update.apk");
    }

    private String resolveDisplayName(Uri uri) {
        String path = (uri != null && uri.getPath() != null) ? uri.getPath() : "";
        String seg = (uri != null && uri.getLastPathSegment() != null) ? uri.getLastPathSegment() : "";
        if (path.contains("capture_photo")) return seg.endsWith(".jpg") ? seg : "camera_photo.jpg";
        if (path.contains("capture_video")) return seg.endsWith(".mp4") ? seg : "camera_video.mp4";
        if (path.contains("multi_pick_")) return !seg.isEmpty() ? seg : "picked_photo.jpg";
        if (path.contains("custom_notif_tone_")) return !seg.isEmpty() ? seg : "chanwan_custom_tone.mp3";
        return "chanwan-shiguang.apk";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = resolveTargetFile(uri);
        if (f == null) throw new FileNotFoundException("Target null");
        String effMode = (mode != null && !mode.isEmpty()) ? mode : "r";
        boolean wantsWrite = effMode.contains("w") || effMode.contains("W") || effMode.contains("a");
        if (wantsWrite) {
            try {
                File parent = f.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                if (!f.exists()) f.createNewFile();
            } catch (IOException ioe) {
                throw new FileNotFoundException("Cannot create capture file");
            }
            int parsedMode;
            try {
                parsedMode = ParcelFileDescriptor.parseMode(effMode);
            } catch (IllegalArgumentException iae) {
                parsedMode = ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_CREATE;
                if (effMode.contains("t") || "w".equalsIgnoreCase(effMode)) {
                    parsedMode |= ParcelFileDescriptor.MODE_TRUNCATE;
                }
            }
            return ParcelFileDescriptor.open(f, parsedMode);
        }
        if (!f.exists()) throw new FileNotFoundException("File not found: " + f.getName());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        String path = (uri != null && uri.getPath() != null) ? uri.getPath() : "";
        if (path.contains("capture_photo")) return "image/jpeg";
        if (path.contains("capture_video")) return "video/mp4";
        if (path.contains("multi_pick_")) {
            String lower = path.toLowerCase();
            if (lower.endsWith(".png")) return "image/png";
            if (lower.endsWith(".gif")) return "image/gif";
            if (lower.endsWith(".webp")) return "image/webp";
            if (lower.endsWith(".mp4")) return "video/mp4";
            return "image/jpeg";
        }
        if (path.contains("custom_notif_tone_")) {
            String lower = path.toLowerCase();
            if (lower.endsWith(".wav")) return "audio/wav";
            if (lower.endsWith(".ogg")) return "audio/ogg";
            if (lower.endsWith(".m4a") || lower.endsWith(".aac")) return "audio/mp4";
            return "audio/mpeg";
        }
        return "application/vnd.android.package-archive";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File f = resolveTargetFile(uri);
        String dispName = resolveDisplayName(uri);
        String[] cols = projection != null ? projection : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor mc = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) {
                row[i] = dispName;
            } else if (OpenableColumns.SIZE.equals(cols[i])) {
                row[i] = (f != null && f.exists()) ? f.length() : 0L;
            } else {
                row[i] = null;
            }
        }
        mc.addRow(row);
        return mc;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) { return null; }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
