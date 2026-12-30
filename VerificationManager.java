package com.ghost01;

/** Success is decided only by reading the state back. */
final class VerificationManager {
    private final DeviceManager d;

    VerificationManager(DeviceManager d) { this.d = d; }

    boolean verify(Target t, boolean wanted) {
        Log.call("VerificationManager.verify(" + t + ")");
        Boolean now = d.isEnabled(t);
        boolean ok = now != null && now == wanted;
        String msg = t + " is " + d.text(t) + ", wanted " + (wanted ? "ENABLED" : "DISABLED");
        if (ok) Log.ok(msg);
        else Log.err(msg);
        return ok;
    }
}
