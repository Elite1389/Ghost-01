package com.ghost01;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** The only source of terminal text. Every line comes from a real call. Main thread only. */
final class Log {
    enum Level { CMD, CALL, INFO, OK, ERR }

    static final class Entry {
        final Level level;
        final String line;
        Entry(Level level, String line) { this.level = level; this.line = line; }
    }

    interface Listener { void onEntry(Entry e); }

    private static final int MAX = 3000;
    private static final List<Entry> entries = new ArrayList<>();
    private static File file;
    private static Listener listener;

    static void init(Context c) {
        if (file != null) return;
        file = new File(c.getFilesDir(), "history.log");
        if (!file.exists()) return;
        try {
            List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
            for (String s : lines.subList(Math.max(0, lines.size() - MAX), lines.size())) {
                int tab = s.indexOf('\t');
                if (tab > 0) entries.add(new Entry(Level.valueOf(s.substring(0, tab)), s.substring(tab + 1)));
            }
            // Rewrite so the file does not grow forever.
            StringBuilder b = new StringBuilder();
            for (Entry e : entries) b.append(e.level).append('\t').append(e.line).append('\n');
            Files.write(file.toPath(), b.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException | IllegalArgumentException ex) {
            err("Log.init() " + ex);
        }
    }

    static void setListener(Listener l) { listener = l; }
    static List<Entry> all() { return entries; }

    static void cmd(String s)  { add(Level.CMD, s); }
    static void call(String s) { add(Level.CALL, s); }
    static void info(String s) { add(Level.INFO, s); }
    static void ok(String s)   { add(Level.OK, s); }
    static void err(String s)  { add(Level.ERR, s); }

    private static void add(Level level, String msg) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        String tag = level == Level.ERR ? "!! " : level == Level.OK ? "OK " : level == Level.CALL ? "" : "> ";
        Entry e = new Entry(level, "[" + time + "] " + tag + msg.replace('\n', ' '));
        entries.add(e);
        if (entries.size() > MAX) entries.remove(0);
        if (file != null) {
            try (FileOutputStream out = new FileOutputStream(file, true)) {
                out.write((level + "\t" + e.line + "\n").getBytes(StandardCharsets.UTF_8));
            } catch (IOException ex) {
                android.util.Log.e("GHOST-01", "history write failed", ex);
            }
        }
        if (listener != null) listener.onEntry(e);
    }

    static void deleteHistory() {
        entries.clear();
        if (file != null && file.exists() && !file.delete()) err("Log.deleteHistory() failed");
    }
}
