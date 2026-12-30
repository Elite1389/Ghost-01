package com.ghost01;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraManager;
import android.location.LocationManager;
import android.media.AudioManager;
import android.net.wifi.WifiManager;
import android.os.Build;

import java.util.HashSet;
import java.util.Set;

/** Reads real device state. Returns null / UNKNOWN instead of guessing. */
final class DeviceManager {
    private final Context c;
    /** Filled by CameraManager callbacks registered in MainActivity. */
    final Set<String> busyCameras = new HashSet<>();

    DeviceManager(Context c) { this.c = c.getApplicationContext(); }

    Boolean isEnabled(Target t) {
        try {
            switch (t) {
                case WIFI: {
                    WifiManager w = (WifiManager) c.getSystemService(Context.WIFI_SERVICE);
                    return w == null ? null : w.isWifiEnabled();
                }
                case BLUETOOTH: {
                    BluetoothAdapter a = bluetooth();
                    return a == null ? null : a.isEnabled();
                }
                default: {
                    LocationManager l = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
                    if (l == null) return null;
                    if (Build.VERSION.SDK_INT >= 28) return l.isLocationEnabled();
                    return l.isProviderEnabled(LocationManager.GPS_PROVIDER)
                            || l.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
                }
            }
        } catch (RuntimeException e) {
            Log.err("DeviceManager.isEnabled(" + t + ") " + e);
            return null;
        }
    }

    BluetoothAdapter bluetooth() {
        BluetoothManager m = (BluetoothManager) c.getSystemService(Context.BLUETOOTH_SERVICE);
        return m == null ? null : m.getAdapter();
    }

    String text(Target t) {
        Boolean v = isEnabled(t);
        return v == null ? "UNKNOWN" : v ? "ENABLED" : "DISABLED";
    }

    String camera() {
        if (!c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) return "NOT PRESENT";
        try {
            CameraManager m = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            if (m.getCameraIdList().length == 0) return "UNAVAILABLE";
        } catch (Exception e) {
            Log.err("DeviceManager.camera() " + e);
            return "UNKNOWN";
        }
        return busyCameras.isEmpty() ? "AVAILABLE" : "IN USE";
    }

    String microphone() {
        if (!c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) return "NOT PRESENT";
        AudioManager a = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        return a.getActiveRecordingConfigurations().isEmpty() ? "AVAILABLE" : "IN USE";
    }

    void readStatus() {
        Log.call("DeviceManager.readStatus()");
        Log.info("CAMERA=" + camera() + "  MIC=" + microphone());
        for (Target t : Target.values()) Log.info(t + "=" + text(t));
    }
}
