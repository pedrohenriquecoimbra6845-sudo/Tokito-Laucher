// Nucleo - a small mod of the Plag Launcher project (GPL-3.0, see the LICENSE file of the repository).
package com.plag.nucleo;

/**
 * A tiny 3x5 pixel font (capital letters and digits) for the letters on the badges.
 * It is drawn with rectangles, so it looks the same in every version of the game.
 */
final class NucleoFont {
    private NucleoFont() {
    }

    /**
     * Five rows per glyph, one octal digit per row (bit 2 = left column). First A to Z, then 0 to 9.
     */
    private static final String GLYPHS =
            "25755" + "65656" + "34443" + "65556" + "74647" + "74644" + "34553" + "55755" + "72227" + "11152"
                    + "55655" + "44447" + "57755" + "65555" + "25552" + "65644" + "25573" + "65655" + "34216"
                    + "72222" + "55557" + "55552" + "55775" + "55255" + "55222" + "71247"
                    + "75557" + "26227" + "61247" + "61216" + "55711" + "74616" + "34757" + "71222" + "75757"
                    + "75716";

    /** Width in pixels of the text (one pixel between letters). */
    static int width(String text) {
        int count = text.length();
        return count == 0 ? 0 : count * 4 - 1;
    }

    /** Draws the text with its top left corner at (x, y). Characters without a glyph are left blank. */
    static void draw(NucleoPainter painter, String text, int x, int y, int argb) {
        for (int i = 0; i < text.length(); i++) {
            glyph(painter, text.charAt(i), x + i * 4, y, argb);
        }
    }

    private static void glyph(NucleoPainter painter, char c, int x, int y, int argb) {
        int index;
        if (c >= 'A' && c <= 'Z') {
            index = c - 'A';
        } else if (c >= '0' && c <= '9') {
            index = 26 + (c - '0');
        } else {
            return;
        }
        for (int row = 0; row < 5; row++) {
            int bits = GLYPHS.charAt(index * 5 + row) - '0';
            int col = 0;
            while (col < 3) {
                if (((bits >> (2 - col)) & 1) == 0) {
                    col++;
                    continue;
                }
                int start = col;
                while (col < 3 && ((bits >> (2 - col)) & 1) != 0) {
                    col++;
                }
                painter.rect(x + start, y + row, x + col, y + row + 1, argb);
            }
        }
    }
}
