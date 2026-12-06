// Nucleo - a small mod of the Plag Launcher project (GPL-3.0, see the LICENSE file of the repository).
package com.plag.nucleo;

import java.util.Calendar;

/** The Plag Launcher "P" in pixel art, drawn with rectangles (16 x 16 pixels at scale 1). */
final class NucleoLogo {
    private NucleoLogo() {
    }

    /** The silver "P" of the icon: W = light edge, S = body, D = shadow. 12 x 14 pixels. */
    private static final String[] ART = {
            ".....WW.....",
            "..WWWSSWWW..",
            "..WDSSSSSSWW",
            "....WDDSSSSD",
            ".......WSSSD",
            ".....W.WSSSD",
            "..WWWD.WSSSD",
            ".WSSSD.WSSDD",
            ".WSSSD.WDD..",
            ".WSSSD.W....",
            ".WSSSD......",
            ".WDSSD......",
            "...WSD......",
            "....WD......"
    };

    /** Where the art starts inside the 16 x 16 tile. */
    private static final int ART_X = 2;
    private static final int ART_Y = 1;

    /** Santa hat for the Christmas weeks: R = red, H = white. 9 x 5 pixels. */
    private static final String[] HAT = {
            ".....RHH.",
            "...RRRRRH",
            "..RRRRRR.",
            ".RRRRRR..",
            "HHHHHHHH."
    };
    private static final int HAT_X = 2;
    private static final int HAT_Y = 0;

    /** Santa hat from December 20 until January 6 (the same days as the Christmas wallpaper). */
    static boolean christmas() {
        Calendar now = Calendar.getInstance();
        int month = now.get(Calendar.MONTH);
        int day = now.get(Calendar.DAY_OF_MONTH);
        return (month == Calendar.DECEMBER && day >= 20) || (month == Calendar.JANUARY && day <= 6);
    }

    private static int color(char c) {
        switch (c) {
            case 'W':
                return 0xFFFFFFFF;
            case 'S':
                return 0xFFD6D6E0;
            case 'D':
                return 0xFF8C8C9C;
            case 'R':
                return 0xFFD8302F;
            case 'H':
                return 0xFFFFFFFF;
            default:
                return 0;
        }
    }

    /**
     * Draws the logo with its top left corner at (x, y). {@code scale} is how many screen pixels each logo pixel
     * takes. {@code border} is the color of the thin frame around the black tile.
     */
    static void draw(NucleoPainter painter, int x, int y, int scale, boolean hat, int border) {
        int size = 16 * scale;
        painter.rect(x - 1, y - 1, x + size + 1, y + size + 1, border);
        painter.rect(x, y, x + size, y + size, 0xFF000000);
        sprite(painter, ART, x + ART_X * scale, y + ART_Y * scale, scale);
        if (hat) {
            sprite(painter, HAT, x + HAT_X * scale, y + HAT_Y * scale, scale);
        }
    }

    private static void sprite(NucleoPainter painter, String[] rows, int x, int y, int scale) {
        for (int row = 0; row < rows.length; row++) {
            String line = rows[row];
            int col = 0;
            while (col < line.length()) {
                char c = line.charAt(col);
                if (c == '.') {
                    col++;
                    continue;
                }
                int start = col;
                while (col < line.length() && line.charAt(col) == c) {
                    col++;
                }
                painter.rect(x + start * scale, y + row * scale, x + col * scale, y + (row + 1) * scale, color(c));
            }
        }
    }
}
