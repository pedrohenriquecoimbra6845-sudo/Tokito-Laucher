// Nucleo - a small mod of the Plag Launcher project (GPL-3.0, see the LICENSE file of the repository).
package com.plag.nucleo;

/** What the Nucleo found out about the launcher that started the game. */
public final class NucleoResult {
    /** Nothing was found. */
    public static final int UNKNOWN = 0;
    /** A weak sign only (an environment variable of a family of launchers, for example). */
    public static final int GUESS = 1;
    /** A good sign (the folder where the game lives, a generic brand text). */
    public static final int LIKELY = 2;
    /** The launcher told it itself (the Plag Launcher does) or sent a clear brand name. */
    public static final int SURE = 3;

    /** The launcher, or null when it is not known. */
    public final NucleoLauncher launcher;
    /** One of {@link #UNKNOWN}, {@link #GUESS}, {@link #LIKELY}, {@link #SURE}. */
    public final int confidence;
    /** True when the game seems to run on a phone. */
    public final boolean android;
    /** "pojav" when only the family of Pojav-like launchers is known, otherwise null. */
    public final String family;
    /** Short text with what was used to decide (goes to the game log). */
    public final String evidence;

    public NucleoResult(NucleoLauncher launcher, int confidence, boolean android, String family, String evidence) {
        this.launcher = launcher;
        this.confidence = confidence;
        this.android = android;
        this.family = family;
        this.evidence = evidence;
    }

    @Override
    public String toString() {
        return "launcher=" + (launcher == null ? "?" : launcher.id)
                + " confidence=" + confidence
                + " android=" + android
                + (family == null ? "" : " family=" + family)
                + " (" + evidence + ")";
    }
}
