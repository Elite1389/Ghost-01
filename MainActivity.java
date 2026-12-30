package com.ghost01;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraManager;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.AudioRecordingConfiguration;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** UI only. Device logic lives in the *Manager classes. */
public class MainActivity extends Activity {
    private static final int WHITE = Color.WHITE;
    private static final int GREY = Color.rgb(150, 150, 150);
    private static final int DIM = Color.rgb(100, 100, 100);

    private DeviceManager device;
    private PrivacyManager privacy;
    private SnapshotManager snapshot;
    private ControlManager control;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, String> lastState = new HashMap<>();

    private View home, controls, logs;
    private TextView mode, overview, terminal, cursor, pauseButton, history, controlState;
    private ScrollView terminalScroll;
    private final TextView[] tabs = new TextView[3];
    private boolean paused;
    private Log.Entry clearedAt; // CLEAR hides this entry and everything before it

    private CameraManager cameraManager;
    private AudioManager audioManager;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refresh(); }
    };

    private final CameraManager.AvailabilityCallback cameraCallback = new CameraManager.AvailabilityCallback() {
        @Override public void onCameraAvailable(String id) { device.busyCameras.remove(id); refresh(); }
        @Override public void onCameraUnavailable(String id) { device.busyCameras.add(id); refresh(); }
    };

    private final AudioManager.AudioRecordingCallback audioCallback = new AudioManager.AudioRecordingCallback() {
        @Override public void onRecordingConfigChanged(List<AudioRecordingConfiguration> list) { refresh(); }
    };

    private final Runnable blink = new Runnable() {
        @Override public void run() {
            cursor.setVisibility(cursor.getVisibility() == View.VISIBLE ? View.INVISIBLE : View.VISIBLE);
            handler.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Log.init(this);
        device = new DeviceManager(this);
        privacy = new PrivacyManager(this);
        snapshot = new SnapshotManager(this);
        control = new ControlManager(this, device, privacy, snapshot,
                new VerificationManager(device), this::refresh);
        cameraManager = (CameraManager) getSystemService(CAMERA_SERVICE);
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        buildUi();
        Log.setListener(e -> { renderTerminal(); renderHistory(); });

        Log.call("SYSTEM.initialize()");
        privacy.checkPermissions();
        device.readStatus();
        if (snapshot.exists()) Log.info("Unrestored snapshot found");
        Log.info("Waiting for command");

        if (privacy.needsBluetoothPrompt()) {
            Log.call("requestPermissions(BLUETOOTH_CONNECT)");
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1);
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] results) {
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        Log.info("BLUETOOTH_CONNECT " + (granted ? "GRANTED" : "DENIED"));
    }

    // ---------- lifecycle ----------

    @Override protected void onStart() {
        super.onStart();
        IntentFilter f = new IntentFilter();
        f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(LocationManager.MODE_CHANGED_ACTION);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(receiver, f);
        cameraManager.registerAvailabilityCallback(cameraCallback, handler);
        audioManager.registerAudioRecordingCallback(audioCallback, handler);
        handler.post(blink);
    }

    @Override protected void onStop() {
        unregisterReceiver(receiver);
        cameraManager.unregisterAvailabilityCallback(cameraCallback);
        audioManager.unregisterAudioRecordingCallback(audioCallback);
        handler.removeCallbacks(blink);
        super.onStop();
    }

    @Override protected void onResume() {
        super.onResume();
        control.onResume();
        refresh();
    }

    @Override protected void onPause() {
        control.onPause();
        super.onPause();
    }

    @Override protected void onDestroy() {
        control.destroy();
        Log.setListener(null);
        super.onDestroy();
    }

    // ---------- UI ----------

    private void buildUi() {
        LinearLayout root = column();
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(dp(14), dp(8), dp(14), dp(8));

        root.addView(text("GHOST-01", 22, WHITE));
        root.addView(text("PRIVATE CONTROL SYSTEM\n──────────────────────", 12, GREY));
        mode = text("", 12, WHITE);
        root.addView(mode);

        home = buildHome();
        controls = buildControls();
        logs = buildLogs();
        for (View v : new View[]{home, controls, logs}) root.addView(v, fill());

        LinearLayout nav = row();
        String[] names = {"HOME", "CONTROLS", "LOGS"};
        View[] pages = {home, controls, logs};
        for (int i = 0; i < 3; i++) {
            final int n = i;
            tabs[i] = button(names[i], () -> show(pages[n], n));
            nav.addView(tabs[i], weight());
        }
        root.addView(nav);
        setContentView(root);
        show(home, 0);
    }

    private View buildHome() {
        LinearLayout v = column();
        v.addView(button("[ ACTIVATE ]", () -> control.activate()), wide());
        v.addView(button("[ RESTORE ]", () -> control.restore()), wide());
        overview = text("", 12, GREY);
        overview.setPadding(0, dp(6), 0, dp(6));
        v.addView(overview);

        LinearLayout box = column();
        box.setBackground(border());
        box.setPadding(dp(8), dp(4), dp(8), dp(4));
        box.addView(text("GHOST TERMINAL", 12, WHITE));
        terminal = text("", 11, GREY);
        cursor = text("_", 11, WHITE);
        LinearLayout content = column();
        content.addView(terminal);
        content.addView(cursor);
        terminalScroll = new ScrollView(this);
        terminalScroll.addView(content);
        box.addView(terminalScroll, fill());

        LinearLayout bar = row();
        bar.addView(button("CLEAR", () -> {
            List<Log.Entry> all = Log.all();
            clearedAt = all.isEmpty() ? null : all.get(all.size() - 1);
            renderTerminal();
        }), weight());
        bar.addView(button("COPY", () -> copy(firstVisible())), weight());
        pauseButton = button("PAUSE", () -> {
            paused = !paused;
            pauseButton.setText(paused ? "RESUME" : "PAUSE");
            renderTerminal();
        });
        bar.addView(pauseButton, weight());
        box.addView(bar);
        v.addView(box, fill());
        return v;
    }

    private View buildControls() {
        LinearLayout v = column();
        controlState = text("", 13, WHITE);
        controlState.setPadding(0, dp(8), 0, dp(8));
        v.addView(controlState);
        for (Target t : Target.values()) {
            v.addView(button("[ TOGGLE " + t + " ]", () -> {
                control.toggle(t);
                show(home, 0);
            }), wide());
        }
        v.addView(button("[ PRIVACY SETTINGS: CAMERA / MIC ]", () -> {
            Log.cmd("Open privacy settings");
            control.open(Settings.ACTION_PRIVACY_SETTINGS);
        }), wide());
        ScrollView s = new ScrollView(this);
        s.addView(v);
        return s;
    }

    private View buildLogs() {
        LinearLayout v = column();
        history = text("", 11, GREY);
        ScrollView s = new ScrollView(this);
        s.addView(history);
        v.addView(s, fill());
        LinearLayout bar = row();
        bar.addView(button("COPY ALL", () -> copy(0)), weight());
        bar.addView(button("DELETE HISTORY", () -> new AlertDialog.Builder(this)
                .setMessage("Delete all log history?")
                .setPositiveButton("DELETE", (d, w) -> {
                    Log.deleteHistory();
                    clearedAt = null;
                    renderTerminal();
                    renderHistory();
                })
                .setNegativeButton("CANCEL", null)
                .show()), weight());
        v.addView(bar);
        return v;
    }

    private void show(View page, int index) {
        for (View v : new View[]{home, controls, logs}) v.setVisibility(v == page ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 3; i++) tabs[i].setTextColor(i == index ? WHITE : DIM);
        renderTerminal();
        renderHistory();
    }

    /** Re-reads real state and logs only what changed. */
    private void refresh() {
        String[][] rows = {
                {"CAMERA", device.camera()},
                {"MICROPHONE", device.microphone()},
                {"WIFI", device.text(Target.WIFI)},
                {"BLUETOOTH", device.text(Target.BLUETOOTH)},
                {"LOCATION", device.text(Target.LOCATION)}};
        StringBuilder b = new StringBuilder();
        for (String[] r : rows) {
            String old = lastState.put(r[0], r[1]);
            if (old != null && !old.equals(r[1])) Log.info("STATE " + r[0] + ": " + old + " -> " + r[1]);
            b.append(String.format("%-13s%s\n", r[0], r[1]));
        }
        String table = b.toString().trim();
        overview.setText(table);
        controlState.setText(table);
        mode.setText("SYSTEM: ONLINE\nMODE: " + control.mode());
    }

    private CharSequence styled(int from) {
        SpannableStringBuilder b = new SpannableStringBuilder();
        List<Log.Entry> all = Log.all();
        for (int i = Math.max(from, all.size() - 500); i < all.size(); i++) {
            Log.Entry e = all.get(i);
            int start = b.length();
            b.append(e.line).append('\n');
            int colour = e.level == Log.Level.CALL ? DIM : e.level == Log.Level.INFO ? GREY : WHITE;
            b.setSpan(new ForegroundColorSpan(colour), start, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (e.level == Log.Level.CMD || e.level == Log.Level.ERR) {
                b.setSpan(new StyleSpan(Typeface.BOLD), start, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return b;
    }

    /** Stays correct when old entries are trimmed (indexOf then returns -1). */
    private int firstVisible() { return Log.all().indexOf(clearedAt) + 1; }

    /** While paused the panel is frozen; entries are still recorded. */
    private void renderTerminal() {
        if (terminal == null || paused) return;
        terminal.setText(styled(firstVisible()));
        terminalScroll.post(() -> terminalScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void renderHistory() {
        if (logs != null && logs.getVisibility() == View.VISIBLE) history.setText(styled(0));
    }

    private void copy(int from) {
        StringBuilder b = new StringBuilder();
        List<Log.Entry> all = Log.all();
        for (int i = Math.min(from, all.size()); i < all.size(); i++) b.append(all.get(i).line).append('\n');
        ClipboardManager m = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        m.setPrimaryClip(ClipData.newPlainText("GHOST-01 log", b.toString()));
        Log.ok("Log copied to clipboard");
    }

    // ---------- small view helpers ----------

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, int size, int colour) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(colour);
        t.setTypeface(Typeface.MONOSPACE);
        return t;
    }

    private GradientDrawable border() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.BLACK);
        g.setStroke(dp(1), GREY);
        return g;
    }

    private TextView button(String label, Runnable action) {
        TextView t = text(label, 13, WHITE);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(44));
        t.setBackground(border());
        t.setClickable(true);
        t.setFocusable(true);
        t.setOnClickListener(v -> action.run());
        return t;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() { return new LinearLayout(this); }

    private LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p.setMargins(dp(2), dp(2), dp(2), dp(2));
        return p;
    }

    private LinearLayout.LayoutParams wide() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(0, dp(4), 0, dp(4));
        return p;
    }
}
