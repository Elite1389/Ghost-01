package com.ghost01;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import java.util.ArrayDeque;

/**
 * Runs one step at a time: change (or ask the user to change) a setting, then verify.
 */
final class ControlManager {
    interface Callback { void onChanged(); }

    private static final class Step {
        final Target target;
        final boolean wanted;
        Step(Target target, boolean wanted) { this.target = target; this.wanted = wanted; }
    }

    private final Activity activity;
    private final DeviceManager device;
    private final PrivacyManager privacy;
    private final SnapshotManager snapshot;
    private final VerificationManager verifier;
    private final Callback callback;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayDeque<Step> queue = new ArrayDeque<>();

    private Step current;
    private boolean waitingForUser, leftApp;
    private int failures;
    private String running; // null = idle

    ControlManager(Activity a, DeviceManager d, PrivacyManager p, SnapshotManager s,
                   VerificationManager v, Callback cb) {
        activity = a; device = d; privacy = p; snapshot = s; verifier = v; callback = cb;
    }

    String mode() {
        if (running != null) return running;
        if (!snapshot.exists()) return "STANDBY";
        for (Target t : Target.values()) {
            if (Boolean.TRUE.equals(device.isEnabled(t))) return "PARTIAL";
        }
        return "ACTIVE";
    }

    void activate() {
        Log.cmd("ACTIVATE command received");
        if (busy()) return;
        device.readStatus();
        privacy.checkPermissions();
        if (!snapshot.save(device)) return; // never change anything without a backup
        for (Target t : Target.values()) {
            Boolean v = device.isEnabled(t);
            if (v == null) Log.info(t + " skipped: state unknown");
            else if (v) queue.add(new Step(t, false));
            else Log.info(t + " already DISABLED");
        }
        Log.info("CAMERA/MIC: apps cannot switch these off. Use Quick Settings (Android 12+, if offered)");
        start("ACTIVATING");
    }

    void restore() {
        Log.cmd("RESTORE command received");
        if (busy()) return;
        if (!snapshot.exists()) {
            Log.err("No saved configuration. Nothing to restore");
            return;
        }
        Log.call("SnapshotManager.load()");
        for (Target t : Target.values()) {
            Boolean wanted = snapshot.get(t);
            Boolean now = device.isEnabled(t);
            if (wanted == null) Log.info(t + " skipped: was not recorded");
            else if (!wanted.equals(now)) queue.add(new Step(t, wanted));
            else Log.info(t + " already matches snapshot");
        }
        start("RESTORING");
    }

    /** Single switch from the CONTROLS screen. */
    void toggle(Target t) {
        Log.cmd("TOGGLE " + t + " command received");
        if (busy()) return;
        Boolean now = device.isEnabled(t);
        if (now == null) {
            Log.err(t + " state unknown; cannot toggle");
            return;
        }
        if (!snapshot.save(device)) return;
        queue.add(new Step(t, !now));
        start("WORKING");
    }

    private boolean busy() {
        if (running == null) return false;
        Log.err("Busy: " + running);
        return true;
    }

    private void start(String name) {
        running = name;
        failures = 0;
        next();
    }

    private void next() {
        current = queue.poll();
        if (current == null) {
            finish();
            return;
        }
        callback.onChanged();
        Target t = current.target;
        Log.call("ControlManager.execute(" + t + " -> " + (current.wanted ? "ON" : "OFF") + ")");
        if (privacy.canControlDirectly(t) && direct(t, current.wanted)) {
            handler.postDelayed(this::check, 2500);
        } else {
            openSettings(t);
        }
    }

    @SuppressWarnings({"deprecation", "MissingPermission"})
    private boolean direct(Target t, boolean on) {
        try {
            boolean accepted;
            if (t == Target.WIFI) {
                WifiManager w = (WifiManager) activity.getApplicationContext()
                        .getSystemService(Context.WIFI_SERVICE);
                accepted = w.setWifiEnabled(on);
            } else {
                BluetoothAdapter a = device.bluetooth();
                accepted = on ? a.enable() : a.disable();
            }
            Log.info("Android returned: " + accepted);
            return accepted;
        } catch (RuntimeException e) {
            Log.err(e.toString());
            return false;
        }
    }

    private void openSettings(Target t) {
        String action;
        if (t == Target.WIFI) {
            action = Build.VERSION.SDK_INT >= 29 ? Settings.Panel.ACTION_WIFI : Settings.ACTION_WIFI_SETTINGS;
        } else if (t == Target.BLUETOOTH) {
            action = Settings.ACTION_BLUETOOTH_SETTINGS;
        } else {
            action = Settings.ACTION_LOCATION_SOURCE_SETTINGS;
        }
        waitingForUser = true;
        leftApp = false;
        Log.info("Opening " + action + ". Turn " + t + (current.wanted ? " ON" : " OFF") + ", then come back");
        if (!open(action)) {
            waitingForUser = false;
            handler.post(this::check);
        }
    }

    boolean open(String action) {
        try {
            activity.startActivity(new Intent(action));
            Log.info("Android accepted startActivity");
            return true;
        } catch (RuntimeException e) {
            Log.err(e.toString());
            return false;
        }
    }

    void onPause() {
        if (waitingForUser) leftApp = true;
    }

    void onResume() {
        if (waitingForUser && leftApp) {
            waitingForUser = false;
            Log.info("Returned from system settings");
            handler.postDelayed(this::check, 1000);
        }
    }

    private void check() {
        if (current == null) return;
        if (!verifier.verify(current.target, current.wanted)) failures++;
        next();
    }

    private void finish() {
        String name = running;
        running = null;
        if ("RESTORING".equals(name)) {
            boolean matches = true;
            for (Target t : Target.values()) {
                Boolean wanted = snapshot.get(t);
                if (wanted != null && !wanted.equals(device.isEnabled(t))) matches = false;
            }
            if (matches) {
                snapshot.delete();
                Log.ok("Restoration completed");
            } else {
                Log.err("Restoration incomplete. Snapshot kept; press RESTORE again");
            }
        } else if (failures == 0) {
            Log.ok("Operation completed");
        } else {
            Log.err("Operation finished with " + failures + " unverified step(s)");
        }
        callback.onChanged();
    }

    void destroy() { handler.removeCallbacksAndMessages(null); }
}
