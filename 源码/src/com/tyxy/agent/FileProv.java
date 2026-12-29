package com.tyxy.agent;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

public class FileProv extends ContentProvider {

    public static final String AUTH = "com.tyxy.agent.file";

    public static Uri uriOf(String path) {
        try {
            String enc = android.util.Base64.encodeToString(path.getBytes("UTF-8"),
                    android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
            return Uri.parse("content://" + AUTH + "/" + enc);
        } catch (Throwable t) {
            return Uri.parse("content://" + AUTH + "/x");
        }
    }

    public static String pathOf(Uri u) {
        try {
            String seg = u.getLastPathSegment();
            if (seg == null) {
                return "";
            }
            return new String(android.util.Base64.decode(seg,
                    android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING), "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    public boolean onCreate() {
        return true;
    }

    public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
        String path = pathOf(u);
        if (path.length() == 0) {
            return null;
        }
        File f = new File(path);
        if (!f.exists()) {
            return null;
        }
        String[] cols = p != null ? p : new String[]{
                android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE};
        if (cols.length == 0) {
            cols = new String[]{"_display_name", "_size"};
        }
        String[] vals = new String[cols.length];
        for (int i = 0; i < cols.length; i++) {
            String c = cols[i] == null ? "" : cols[i];
            if (c.equals(android.provider.OpenableColumns.DISPLAY_NAME) || c.equals("_display_name")) {
                vals[i] = f.getName();
            } else if (c.equals(android.provider.OpenableColumns.SIZE) || c.equals("_size")) {
                vals[i] = String.valueOf(f.isDirectory() ? 0L : f.length());
            } else if (c.equals("mime_type")) {
                vals[i] = FileMime.of(path);
            } else if (c.equals("last_modified") || c.equals("date_modified")) {
                vals[i] = String.valueOf(f.lastModified());
            } else if (c.equals("document_id")) {
                vals[i] = path;
            } else if (c.equals("flags")) {
                vals[i] = String.valueOf(android.provider.DocumentsContract.Document.FLAG_SUPPORTS_THUMBNAIL);
            } else {
                vals[i] = "";
            }
        }
        android.database.MatrixCursor c = new android.database.MatrixCursor(cols);
        c.addRow(vals);
        return c;
    }

    public String getType(Uri u) {
        return FileMime.of(pathOf(u));
    }

    public Uri insert(Uri u, ContentValues v) {
        return null;
    }

    public int delete(Uri u, String s, String[] a) {
        return 0;
    }

    public int update(Uri u, ContentValues v, String s, String[] a) {
        return 0;
    }

    public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        String p = pathOf(u);
        if (p.length() == 0) {
            throw new FileNotFoundException("没有路径");
        }
        File f = new File(p);
        if (!f.isFile()) {
            throw new FileNotFoundException("文件不存在：" + p);
        }
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }
}
