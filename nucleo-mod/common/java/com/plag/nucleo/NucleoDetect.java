// Nucleo - a small mod of the Plag Launcher project (GPL-3.0, see the LICENSE file of the repository).
package com.plag.nucleo;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;

/**
 * Finds out which launcher started the game.
 *
 * <p>This is a plain heuristic (properties, environment variables and folder names), NOT artificial intelligence.
 * A launcher that knows the Nucleo (the Plag Launcher) says its name with {@code -Dnucleo.launcher=plag} and is
 * recognized for sure. For the others the result is a guess, and says how sure it is.
 */
public final class NucleoDetect {
    private NucleoDetect() {
    }

    /** Where the properties and variables come from (the real system, or a fake one in the tests). */
    public interface Source {
        /** A system property, or null. */
        String prop(String key);

        /** All the system properties. */
        Map<String, String> props();

        /** All the environment variables. */
        Map<String, String> env();
    }

    /** The real system. */
    public static final Source SYSTEM = new Source() {
        @Override
        public String prop(String key) {
            try {
                return System.getProperty(key);
            } catch (Throwable ignored) {
                return null;
            }
        }

        @Override
        public Map<String, String> props() {
            Map<String, String> all = new java.util.HashMap<String, String>();
            try {
                for (String name : System.getProperties().stringPropertyNames()) {
                    String value = System.getProperty(name);
                    if (value != null) {
                        all.put(name, value);
                    }
                }
            } catch (Throwable ignored) {
                // keep what was read
            }
            return all;
        }

        @Override
        public Map<String, String> env() {
            try {
                return System.getenv();
            } catch (Throwable ignored) {
                return Collections.<String, String>emptyMap();
            }
        }
    };

    /** Package names of the launchers for phones: the game files live inside their folders. */
    private static final String[][] PACKAGES = {
            {"com.plag.launcher", "plag"},
            {"com.tokito.laucher", "tokito"},
            {"com.movtery.zalithlauncher", "zalith"},
            {"net.kdt.pojavlaunch", "pojav"},
            {"com.tungsten.fcl", "fcl"},
            {"git.artdeell.mojo", "mojo"}
    };

    /** Names that show up in the folders of the launchers for computers. */
    private static final String[][] PC_WORDS = {
            {"prismlauncher", "prism"}, {"prism launcher", "prism"},
            {"polymc", "polymc"}, {"multimc", "multimc"},
            {"atlauncher", "atlauncher"}, {"gdlauncher", "gdlauncher"},
            {"curseforge", "curseforge"},
            {"modrinthapp", "modrinth"}, {"modrinth app", "modrinth"}, {"com.modrinth", "modrinth"},
            {"tlauncher", "tlauncher"}, {"sklauncher", "sklauncher"},
            {"hmcl", "hmcl"},
            {"plain craft launcher", "pcl"}, {"pcl2", "pcl"}, {"\\pcl\\", "pcl"}, {"/pcl/", "pcl"},
            {"lunarclient", "lunar"}, {"badlion", "badlion"}, {".feather", "feather"},
            {"minecraft\\runtime", "vanilla"}, {"minecraft/runtime", "vanilla"}, {"minecraft launcher", "vanilla"}
    };

    /** The properties where the folder of a launcher for computers can show up. */
    private static final String[] PC_KEYS = {
            "java.home", "user.dir", "java.class.path", "sun.java.command", "java.library.path", "java.io.tmpdir",
            "minecraft.client.jar", "org.lwjgl.librarypath", "org.lwjgl.system.SharedLibraryExtractPath"
    };

    /** Looks at the real system. */
    public static NucleoResult detect() {
        return detect(SYSTEM);
    }

    /** Looks at the given source. Never throws. */
    public static NucleoResult detect(Source source) {
        try {
            return decide(source);
        } catch (Throwable error) {
            return new NucleoResult(null, NucleoResult.UNKNOWN, false, null, "error " + error);
        }
    }

    private static NucleoResult decide(Source s) {
        // 1. A launcher that knows the Nucleo says its name by itself.
        String marker = lower(s.prop("nucleo.launcher"));
        if (marker != null) {
            NucleoLauncher known = NucleoLauncher.byId(marker);
            if (known != null) {
                return new NucleoResult(known, NucleoResult.SURE, known.android, null, "nucleo.launcher=" + marker);
            }
        }

        String everything = all(s);
        String pcText = pcText(s);
        boolean android = looksAndroid(s, everything);

        // 2. The brand that every launcher is supposed to send to the game.
        String brand = lower(s.prop("minecraft.launcher.brand"));
        NucleoLauncher fromBrand = NucleoLauncher.byWords(brand);
        if (fromBrand != null) {
            boolean generic = fromBrand == NucleoLauncher.VANILLA || fromBrand == NucleoLauncher.MULTIMC;
            if (generic) {
                // Many launchers copy these two names, so the folders may say more.
                NucleoLauncher better = fromPc(pcText);
                if (better != null && better != fromBrand) {
                    return new NucleoResult(better, NucleoResult.LIKELY, false, null,
                            "brand=" + brand + " + folder");
                }
            }
            return new NucleoResult(fromBrand, generic ? NucleoResult.LIKELY : NucleoResult.SURE,
                    fromBrand.android || android, null, "brand=" + brand);
        }

        // 3. Where the game lives: the launchers for phones keep it inside their own app folder.
        for (String[] pack : PACKAGES) {
            if (everything.contains(pack[0])) {
                NucleoLauncher found = NucleoLauncher.byId(pack[1]);
                return new NucleoResult(found, NucleoResult.LIKELY, true, null, "folder " + pack[0]);
            }
        }
        NucleoLauncher pc = fromPc(pcText);
        if (pc != null) {
            return new NucleoResult(pc, NucleoResult.LIKELY, false, null, "folder of " + pc.id);
        }

        // 4. Variables that a family of launchers leaves in the environment.
        Map<String, String> env = s.env();
        if (hasPrefix(env, "FCL_")) {
            return new NucleoResult(NucleoLauncher.FCL, NucleoResult.GUESS, true, null, "env FCL_*");
        }
        if (env.containsKey("INST_ID") || env.containsKey("INST_NAME") || env.containsKey("INST_DIR")) {
            NucleoLauncher guess = pcText.contains("polymc") ? NucleoLauncher.POLYMC
                    : pcText.contains("multimc") ? NucleoLauncher.MULTIMC : NucleoLauncher.PRISM;
            return new NucleoResult(guess, NucleoResult.GUESS, false, null, "env INST_*");
        }
        if (hasPrefix(env, "POJAV_") || env.containsKey("LIBGL_ES")) {
            return new NucleoResult(null, NucleoResult.GUESS, true, "pojav", "env POJAV_*");
        }

        // 5. Not even a hint.
        return new NucleoResult(null, android ? NucleoResult.GUESS : NucleoResult.UNKNOWN, android, null,
                android ? "looks like a phone" : "nothing found");
    }

    /** Finds a launcher for computers by the words in its folders. */
    private static NucleoLauncher fromPc(String text) {
        for (String[] word : PC_WORDS) {
            if (text.contains(word[0])) {
                return NucleoLauncher.byId(word[1]);
            }
        }
        return null;
    }

    private static boolean looksAndroid(Source s, String everything) {
        Map<String, String> env = s.env();
        if (env.containsKey("ANDROID_ROOT") || env.containsKey("ANDROID_DATA") || env.containsKey("ANDROID_STORAGE")) {
            return true;
        }
        return everything.contains("/data/data/") || everything.contains("/data/user/")
                || everything.contains("/storage/emulated/") || everything.contains("/android/data/");
    }

    /** All property values and variables in one lower case text (to look for the package names). */
    private static String all(Source s) {
        StringBuilder text = new StringBuilder(2048);
        for (String value : s.props().values()) {
            append(text, value);
        }
        for (Map.Entry<String, String> entry : s.env().entrySet()) {
            String key = entry.getKey();
            if ("PATH".equals(key) || "LS_COLORS".equals(key)) {
                continue;
            }
            append(text, entry.getValue());
        }
        return text.toString();
    }

    /** The properties and variables where the folder of a launcher for computers can show up. */
    private static String pcText(Source s) {
        StringBuilder text = new StringBuilder(1024);
        for (String key : PC_KEYS) {
            append(text, s.prop(key));
        }
        append(text, s.env().get("INST_DIR"));
        append(text, s.env().get("INST_MC_DIR"));
        append(text, s.env().get("INST_JAVA"));
        return text.toString();
    }

    private static void append(StringBuilder text, String value) {
        if (value == null) {
            return;
        }
        if (value.length() > 6000) {
            value = value.substring(0, 6000);
        }
        text.append(value.toLowerCase(Locale.ROOT)).append('\n');
    }

    private static boolean hasPrefix(Map<String, String> env, String prefix) {
        for (String key : env.keySet()) {
            if (key.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static String lower(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() == 0 ? null : trimmed.toLowerCase(Locale.ROOT);
    }
}
