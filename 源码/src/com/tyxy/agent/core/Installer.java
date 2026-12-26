package com.tyxy.agent.core;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;

import com.tyxy.agent.FileProv;

import java.io.File;

public final class Installer {

    private Installer() {
    }

    public static boolean canInstall(Context c) {
        if (android.os.Build.VERSION.SDK_INT < 26) return true;
        return c.getPackageManager().canRequestPackageInstalls();
    }

    public static Intent authIntent(Context c) {
        try {
            return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + c.getPackageName()));
        } catch (Throwable t) {
            return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
        }
    }

    public static Intent viewIntent(File f) {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(FileProv.uriOf(f.getAbsolutePath()), "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }
}
