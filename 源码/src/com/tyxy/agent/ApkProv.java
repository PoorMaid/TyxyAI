package com.tyxy.agent;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

public class ApkProv extends ContentProvider {

    public static final String AUTH = "com.tyxy.agent.apk";

    public boolean onCreate() {
        return true;
    }

    public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
        return null;
    }

    public String getType(Uri u) {
        return "application/vnd.android.package-archive";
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
        String n = u == null ? null : u.getLastPathSegment();
        if (n == null || n.length() == 0) {
            throw new FileNotFoundException("缺少文件名");
        }
        if (n.indexOf('/') >= 0 || n.indexOf('\\') >= 0 || n.indexOf("..") >= 0) {
            throw new FileNotFoundException("非法文件名");
        }
        File d = new File(getContext().getCacheDir(), "apk");
        if (!d.exists()) {
            d.mkdirs();
        }
        File f = new File(d, n);
        try {
            File base = d.getCanonicalFile();
            File real = f.getCanonicalFile();
            if (!real.getPath().startsWith(base.getPath() + File.separator)) {
                throw new FileNotFoundException("越界路径");
            }
        } catch (Throwable t) {
            throw new FileNotFoundException("路径校验失败");
        }
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }
}
