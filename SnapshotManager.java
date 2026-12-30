package com.ghost01;

import android.content.Context;
import android.content.SharedPreferences;

/** Stores the original state so RESTORE knows what to go back to. */
final class SnapshotManager {
    private final SharedPreferences p;

    SnapshotManager(Context c) { p = c.getSharedPreferences("snapshot", Context.MODE_PRIVATE); }

    boolean exists() { return p.getBoolean("exists", false); }

    /** null = state was unknown when saved. */
    Boolean get(Target t) { return p.contains(t.name()) ? p.getBoolean(t.name(), false) : null; }

    /** Never overwrites an unrestored snapshot, so pressing ACTIVATE twice is safe. */
    boolean save(DeviceManager d) {
        Log.call("SnapshotManager.save()");
        if (exists()) {
            Log.info("Original snapshot already saved; keeping it");
            return true;
        }
        SharedPreferences.Editor e = p.edit().putBoolean("exists", true);
        for (Target t : Target.values()) {
            Boolean v = d.isEnabled(t);
            if (v != null) e.putBoolean(t.name(), v);
        }
        boolean ok = e.commit();
        if (ok) Log.ok("Original configuration saved");
        else Log.err("Snapshot could not be written");
        return ok;
    }

    void delete() {
        Log.call("SnapshotManager.delete()");
        if (!p.edit().clear().commit()) Log.err("Snapshot could not be deleted");
    }
}
