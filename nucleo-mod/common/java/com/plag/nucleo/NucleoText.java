// Nucleo - a small mod of the Plag Launcher project (GPL-3.0, see the LICENSE file of the repository).
package com.plag.nucleo;

import java.util.Locale;

/** The few words of the panel, in Portuguese and in English. */
final class NucleoText {
    private NucleoText() {
    }

    /**
     * True when the panel should speak Portuguese. The Plag Launcher sends its own language with
     * {@code -Dnucleo.lang=pt}; otherwise the language of the Java machine is used.
     */
    static boolean portuguese() {
        String lang = null;
        try {
            lang = System.getProperty("nucleo.lang");
            if (lang == null || lang.length() == 0) {
                lang = Locale.getDefault().getLanguage();
            }
        } catch (Throwable ignored) {
            // English
        }
        return lang != null && lang.toLowerCase(Locale.ROOT).startsWith("pt");
    }

    static String title() {
        return "Núcleo";
    }

    static String inUse(boolean pt) {
        return pt ? "Em uso:" : "In use:";
    }

    static String androidGroup() {
        return "Android";
    }

    static String computerGroup() {
        return "PC";
    }

    /** The name shown under "In use". */
    static String name(NucleoResult result, boolean pt) {
        if (result.launcher != null) {
            return result.launcher.shortName;
        }
        if ("pojav".equals(result.family)) {
            return pt ? "tipo Pojav" : "Pojav-like";
        }
        if (result.android) {
            return "Android";
        }
        return pt ? "desconhecido" : "unknown";
    }

    /** A small remark when the name is not certain, or null. */
    static String note(NucleoResult result, boolean pt) {
        switch (result.confidence) {
            case NucleoResult.GUESS:
                return pt ? "(palpite)" : "(guess)";
            case NucleoResult.LIKELY:
                return pt ? "(provável)" : "(likely)";
            default:
                return null;
        }
    }
}
