package com.ghost01;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

/** Answers: is this app allowed to change a setting itself on this Android version? */
final class PrivacyManager {
    private final Context c;

    PrivacyManager(Context c) { this.c = c.getApplicationContext(); }

    boolean needsBluetoothPrompt() {
        return (Build.VERSION.SDK_INT == 31 || Build.VERSION.SDK_INT == 32) && !bluetoothGranted();
    }

    private boolean bluetoothGranted() {
        if (Build.VERSION.SDK_INT < 31) return true;
        return c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    /** Android removed direct Wi-Fi control in 10 and Bluetooth control in 13. */
    boolean canControlDirectly(Target t) {
        if (t == Target.WIFI) return Build.VERSION.SDK_INT < 29;
        if (t == Target.BLUETOOTH) return Build.VERSION.SDK_INT < 33 && bluetoothGranted();
        return false;
    }

    void checkPermissions() {
        Log.call("PrivacyManager.checkPermissions()  sdk=" + Build.VERSION.SDK_INT);
        for (Target t : Target.values()) {
            Log.info(t + " control: " + (canControlDirectly(t) ? "DIRECT" : "MANUAL (system settings)"));
        }
    }
}
