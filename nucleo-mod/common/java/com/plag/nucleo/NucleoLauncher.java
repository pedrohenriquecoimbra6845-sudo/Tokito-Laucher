// Nucleo - a small mod of the Plag Launcher project (GPL-3.0, see the LICENSE file of the repository).
package com.plag.nucleo;

import java.util.Locale;

/**
 * A launcher that the Nucleo knows about.
 *
 * <p>The badges (letters on a color) are drawn by the mod itself. They are NOT the official logos of these
 * launchers, only a small colored tag so that each one can be told apart.
 */
public enum NucleoLauncher {
    PLAG("plag", "Plag Launcher", "Plag", "P", 0xFF2B2B33, true, "plag"),
    TOKITO("tokito", "Tokito Launcher", "Tokito", "T", 0xFF8E4A9E, true, "tokito"),
    ZALITH("zalith", "Zalith Launcher", "Zalith", "Z", 0xFF2E6FB7, true, "zalith"),
    POJAV("pojav", "PojavLauncher", "Pojav", "PJ", 0xFF3F7D3A, true, "pojav"),
    FCL("fcl", "Fold Craft Launcher", "FCL", "FC", 0xFFB5651D, true, "fcl", "fold craft", "foldcraft"),
    MOJO("mojo", "MojoLauncher", "Mojo", "MJ", 0xFF7A4B2A, true, "mojo"),

    VANILLA("vanilla", "Minecraft Launcher", "Minecraft", "MC", 0xFF3F8F3A, false, "minecraft-launcher", "mojang", "vanilla"),
    PRISM("prism", "Prism Launcher", "Prism", "PR", 0xFF7B4FC9, false, "prism"),
    MULTIMC("multimc", "MultiMC", "MultiMC", "MM", 0xFFC77A1E, false, "multimc"),
    POLYMC("polymc", "PolyMC", "PolyMC", "PO", 0xFF4E7FA8, false, "polymc"),
    ATLAUNCHER("atlauncher", "ATLauncher", "ATLauncher", "AT", 0xFFB53C3C, false, "atlauncher"),
    GDLAUNCHER("gdlauncher", "GDLauncher", "GDLauncher", "GD", 0xFF2F6FD0, false, "gdlauncher"),
    CURSEFORGE("curseforge", "CurseForge", "CurseForge", "CF", 0xFFE0642C, false, "curse"),
    MODRINTH("modrinth", "Modrinth App", "Modrinth", "MR", 0xFF1FA55A, false, "modrinth"),
    TLAUNCHER("tlauncher", "TLauncher", "TLauncher", "TL", 0xFF5E6B78, false, "tlauncher"),
    SKLAUNCHER("sklauncher", "SKLauncher", "SKLauncher", "SK", 0xFF8A5A2B, false, "sklauncher", "skmedix"),
    HMCL("hmcl", "HMCL", "HMCL", "HM", 0xFF3B8B8B, false, "hmcl"),
    PCL("pcl", "PCL", "PCL", "PC", 0xFF2D5FA8, false, "pcl"),
    LUNAR("lunar", "Lunar Client", "Lunar", "LC", 0xFF3563C9, false, "lunar"),
    BADLION("badlion", "Badlion Client", "Badlion", "BC", 0xFF2A3A55, false, "badlion"),
    FEATHER("feather", "Feather Client", "Feather", "FE", 0xFF3C9C8A, false, "feather");

    /** Short internal name, also what a launcher sends in {@code -Dnucleo.launcher=}. */
    public final String id;
    /** Full name, for the game log. */
    public final String fullName;
    /** Short name that fits on the small panel. */
    public final String shortName;
    /** One or two capital letters, drawn on the badge. */
    public final String badge;
    /** Badge color (ARGB). */
    public final int color;
    /** True for the launchers that run on a phone. */
    public final boolean android;

    private final String[] words;

    NucleoLauncher(String id, String fullName, String shortName, String badge, int color, boolean android,
                   String... words) {
        this.id = id;
        this.fullName = fullName;
        this.shortName = shortName;
        this.badge = badge;
        this.color = color;
        this.android = android;
        this.words = words;
    }

    /** Finds a launcher by its {@link #id}, or null. */
    public static NucleoLauncher byId(String id) {
        if (id == null) {
            return null;
        }
        String wanted = id.trim().toLowerCase(Locale.ROOT);
        for (NucleoLauncher launcher : values()) {
            if (launcher.id.equals(wanted)) {
                return launcher;
            }
        }
        return null;
    }

    /** Finds a launcher whose name appears in the given (lower case) brand text, or null. */
    public static NucleoLauncher byWords(String lowerText) {
        if (lowerText == null || lowerText.length() == 0) {
            return null;
        }
        for (NucleoLauncher launcher : values()) {
            for (String word : launcher.words) {
                if (lowerText.contains(word)) {
                    return launcher;
                }
            }
        }
        return null;
    }
}
