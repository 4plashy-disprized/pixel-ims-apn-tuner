package com.bp.pixel_ims_apn_tuner;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Minimal zero-dependency {@link ContentProvider} that exposes sanitized plain-text diagnostic
 * reports from {@code getCacheDir()/diag/} to Android's native Share Sheet via temporary
 * {@code FLAG_GRANT_READ_URI_PERMISSION} grants without requiring any storage permissions.
 */
public final class DiagFileProvider extends ContentProvider {

    public static final String AUTHORITY = "com.bp.pixel_ims_apn_tuner.diagprovider";
    private static final String DIR_NAME = "diag";
    private static final Pattern SAFE_NAME = Pattern.compile("^[A-Za-z0-9._-]{1,96}\\.txt$");

    /**
     * Writes {@code reportText} into {@code getCacheDir()/diag/<fileName>} (deleting stale cached
     * reports first) and returns a {@code content://} URI suitable for {@code Intent.ACTION_SEND}.
     */
    public static Uri writeReport(Context ctx, String fileName, String reportText) throws IOException {
        if (fileName == null || !SAFE_NAME.matcher(fileName).matches()) {
            fileName = "pixel-ims-diag.txt";
        }
        File dir = new File(ctx.getCacheDir(), DIR_NAME);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Unable to create diagnostics cache directory");
        }
        File[] old = dir.listFiles();
        if (old != null) {
            for (File f : old) {
                if (f != null && f.isFile() && !fileName.equals(f.getName())) {
                    // Best-effort cleanup of previous diagnostic snapshots
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        }
        File out = new File(dir, fileName);
        byte[] bytes = (reportText != null ? reportText : "").getBytes(StandardCharsets.UTF_8);
        try (FileOutputStream fos = new FileOutputStream(out, false)) {
            fos.write(bytes);
            fos.flush();
        }
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(fileName)
                .build();
    }

    private File resolveSafeFile(Uri uri) throws FileNotFoundException {
        Context ctx = getContext();
        if (ctx == null || uri == null) throw new FileNotFoundException("Invalid URI");
        String name = uri.getLastPathSegment();
        if (name == null || !SAFE_NAME.matcher(name).matches()) {
            throw new FileNotFoundException("Disallowed diagnostic file name");
        }
        File dir = new File(ctx.getCacheDir(), DIR_NAME);
        File target = new File(dir, name);
        try {
            String dirCanon = dir.getCanonicalPath();
            String fileCanon = target.getCanonicalPath();
            if (!fileCanon.startsWith(dirCanon + File.separator)) {
                throw new FileNotFoundException("Path traversal blocked");
            }
        } catch (IOException e) {
            throw new FileNotFoundException("Canonical path resolution failed");
        }
        if (!target.isFile()) {
            throw new FileNotFoundException("Diagnostic file not found");
        }
        return target;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        File file;
        try {
            file = resolveSafeFile(uri);
        } catch (FileNotFoundException e) {
            return null;
        }
        if (projection == null || projection.length == 0) {
            projection = new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE };
        }
        String[] cols = new String[projection.length];
        Object[] vals = new Object[projection.length];
        int n = 0;
        for (String col : projection) {
            if (OpenableColumns.DISPLAY_NAME.equals(col)) {
                cols[n] = OpenableColumns.DISPLAY_NAME;
                vals[n++] = file.getName();
            } else if (OpenableColumns.SIZE.equals(col)) {
                cols[n] = OpenableColumns.SIZE;
                vals[n++] = Long.valueOf(file.length());
            }
        }
        String[] finalCols = new String[n];
        Object[] finalVals = new Object[n];
        System.arraycopy(cols, 0, finalCols, 0, n);
        System.arraycopy(vals, 0, finalVals, 0, n);
        MatrixCursor cursor = new MatrixCursor(finalCols, 1);
        cursor.addRow(finalVals);
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return "text/plain";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode != null && !mode.equals("r")) {
            throw new SecurityException("Read-only provider");
        }
        File file = resolveSafeFile(uri);
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Read-only provider");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only provider");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only provider");
    }
}
