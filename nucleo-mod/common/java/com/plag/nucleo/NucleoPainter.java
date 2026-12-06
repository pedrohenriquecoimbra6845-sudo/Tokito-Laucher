// Nucleo - a small mod of the Plag Launcher project (GPL-3.0, see the LICENSE file of the repository).
package com.plag.nucleo;

/**
 * What the Nucleo needs from the game to draw: filled rectangles and text, in scaled GUI pixels.
 * Each version of the mod only has to write these five small methods.
 */
public interface NucleoPainter {
    /** Fills the area from (x1, y1) up to, but not including, (x2, y2) with an ARGB color. */
    void rect(int x1, int y1, int x2, int y2, int argb);

    /** Draws text with the game font (8 pixels tall) with its top left corner at (x, y). */
    void text(String text, int x, int y, int argb);

    /** Width of the text in the game font. */
    int textWidth(String text);

    /** Width of the screen in scaled GUI pixels. */
    int width();

    /** Height of the screen in scaled GUI pixels. */
    int height();
}
