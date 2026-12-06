// Nucleo - a small mod of the Plag Launcher project (GPL-3.0, see the LICENSE file of the repository).
package com.plag.nucleo;

/**
 * The Nucleo panel: the Plag Launcher logo, the tags of the other launchers (phone and computer) and the one
 * that seems to be in use. It is drawn on the left side of the title screen, only with the five small methods
 * of {@link NucleoPainter}, so the code is the same for every version of the game.
 */
public final class NucleoPanel {
    private NucleoPanel() {
    }

    private static final int BADGE = 11;
    private static final int GAP = 3;
    private static final int PAD = 3;
    private static final int INNER = 58;
    private static final int WIDTH = INNER + 2 * PAD;

    private static final int COMPACT = 0;
    private static final int MEDIUM = 1;
    private static final int FULL = 2;

    private static final int DIM = 0xFFAAAAAA;
    private static final int WHITE = 0xFFFFFFFF;

    /** The other launchers for phones (the Plag Launcher is the big logo). */
    private static final NucleoLauncher[] PHONE = {
            NucleoLauncher.TOKITO, NucleoLauncher.ZALITH, NucleoLauncher.POJAV, NucleoLauncher.FCL,
            NucleoLauncher.MOJO
    };

    /** The launchers for computers that most people use. */
    private static final NucleoLauncher[] COMPUTER = {
            NucleoLauncher.VANILLA, NucleoLauncher.PRISM, NucleoLauncher.MULTIMC, NucleoLauncher.HMCL,
            NucleoLauncher.PCL, NucleoLauncher.MODRINTH, NucleoLauncher.CURSEFORGE, NucleoLauncher.ATLAUNCHER
    };

    private static NucleoResult result;
    private static boolean broken;

    /** What was found about the launcher (looked up once, then remembered). */
    public static synchronized NucleoResult result() {
        if (result == null) {
            result = NucleoDetect.detect();
            System.out.println("[Nucleo] " + result);
        }
        return result;
    }

    /** Draws the panel and never lets an error reach the game: after one error the panel stays off. */
    public static void safeDraw(NucleoPainter painter) {
        if (broken) {
            return;
        }
        try {
            draw(painter, System.currentTimeMillis());
        } catch (Throwable error) {
            broken = true;
            System.err.println("[Nucleo] the panel was turned off after an error: " + error);
        }
    }

    /** Draws the panel for the given time (the time only moves the frame around the launcher in use). */
    public static void draw(NucleoPainter p, long now) {
        if ("true".equals(System.getProperty("nucleo.hide"))) {
            return;
        }
        draw(p, now, result());
    }

    /** Draws the panel for a given result (used by the tests, to see every case). */
    public static void draw(NucleoPainter p, long now, NucleoResult r) {
        boolean pt = NucleoText.portuguese();
        int sw = p.width();
        int sh = p.height();
        int x0 = 4;
        // The buttons of the title screen are 200 pixels wide and centered: stay out of their way.
        if (x0 + WIDTH + 4 > sw / 2 - 100) {
            return;
        }
        int mode = FULL;
        while (mode >= COMPACT && height(mode, r, pt) > sh - 8) {
            mode--;
        }
        if (mode < COMPACT) {
            return;
        }
        int h = height(mode, r, pt);
        int y0 = Math.max(4, (sh - h) / 2 - 6);
        render(p, r, pt, mode, x0, y0, h, now);
    }

    private static int rows(int count, int columns) {
        return (count + columns - 1) / columns;
    }

    private static int gridHeight(int count, int columns) {
        return rows(count, columns) * (BADGE + GAP) - GAP;
    }

    private static int height(int mode, NucleoResult r, boolean pt) {
        int h = PAD;
        h += (mode == FULL ? 32 : 16) + 4;
        h += 9 + 3;
        h += 1 + 3;
        if (mode != COMPACT) {
            if (mode == FULL) {
                h += 10;
            }
            h += gridHeight(PHONE.length, 3) + 4;
            if (mode == FULL) {
                h += 10;
            }
            h += gridHeight(COMPUTER.length, 4) + 4;
            h += 1 + 3;
        }
        h += 9 + 10;
        if (NucleoText.note(r, pt) != null) {
            h += 10;
        }
        return h + PAD;
    }

    private static void render(NucleoPainter p, NucleoResult r, boolean pt, int mode, int x0, int y0, int h,
                               long now) {
        int cx = x0 + WIDTH / 2;
        int ring = mix(WHITE, 0xFFFFC857, 0.5 + 0.5 * Math.sin(now / 350.0));

        // panel
        p.rect(x0, y0, x0 + WIDTH, y0 + h, 0xB0101014);
        outline(p, x0, y0, WIDTH, h, 0x66FFFFFF, 1);

        int y = y0 + PAD;

        // the Plag Launcher logo
        int scale = mode == FULL ? 2 : 1;
        int size = 16 * scale;
        int lx = cx - size / 2;
        boolean plag = r.launcher == NucleoLauncher.PLAG;
        if (plag) {
            outline(p, lx - 2, y - 2, size + 4, size + 4, ring, 1);
        }
        NucleoLogo.draw(p, lx, y, scale, NucleoLogo.christmas(), plag ? ring : 0xFF3A3A44);
        y += size + 4;

        centered(p, NucleoText.title(), cx, y, WHITE);
        y += 9 + 3;
        p.rect(x0 + PAD, y, x0 + WIDTH - PAD, y + 1, 0x40FFFFFF);
        y += 1 + 3;

        if (mode != COMPACT) {
            if (mode == FULL) {
                p.text(NucleoText.androidGroup(), x0 + PAD, y, DIM);
                y += 10;
            }
            grid(p, PHONE, 3, cx, y, r, ring);
            y += gridHeight(PHONE.length, 3) + 4;
            if (mode == FULL) {
                p.text(NucleoText.computerGroup(), x0 + PAD, y, DIM);
                y += 10;
            }
            grid(p, COMPUTER, 4, cx, y, r, ring);
            y += gridHeight(COMPUTER.length, 4) + 4;
            p.rect(x0 + PAD, y, x0 + WIDTH - PAD, y + 1, 0x40FFFFFF);
            y += 1 + 3;
        }

        centered(p, NucleoText.inUse(pt), cx, y, DIM);
        y += 9;
        centered(p, fit(p, NucleoText.name(r, pt), INNER), cx, y, r.launcher != null ? WHITE : 0xFFBBBBBB);
        y += 10;
        String note = NucleoText.note(r, pt);
        if (note != null) {
            centered(p, note, cx, y, DIM);
        }
    }

    private static void grid(NucleoPainter p, NucleoLauncher[] list, int columns, int cx, int y, NucleoResult r,
                             int ring) {
        for (int row = 0; row < rows(list.length, columns); row++) {
            int inRow = Math.min(columns, list.length - row * columns);
            int rowWidth = inRow * BADGE + (inRow - 1) * GAP;
            int bx = cx - rowWidth / 2;
            for (int i = 0; i < inRow; i++) {
                NucleoLauncher launcher = list[row * columns + i];
                badge(p, launcher, bx + i * (BADGE + GAP), y + row * (BADGE + GAP), launcher == r.launcher, ring);
            }
        }
    }

    /** A small colored tag with the letters of the launcher (NOT the official logo of that launcher). */
    private static void badge(NucleoPainter p, NucleoLauncher launcher, int x, int y, boolean active, int ring) {
        if (active) {
            outline(p, x - 2, y - 2, BADGE + 4, BADGE + 4, ring, 1);
        }
        p.rect(x, y, x + BADGE, y + BADGE, launcher.color);
        p.rect(x, y, x + BADGE, y + 1, 0x55FFFFFF);
        p.rect(x, y, x + 1, y + BADGE, 0x55FFFFFF);
        p.rect(x, y + BADGE - 1, x + BADGE, y + BADGE, 0x66000000);
        p.rect(x + BADGE - 1, y, x + BADGE, y + BADGE, 0x66000000);
        int tx = x + (BADGE - NucleoFont.width(launcher.badge)) / 2;
        int ty = y + (BADGE - 5) / 2;
        NucleoFont.draw(p, launcher.badge, tx + 1, ty + 1, 0x99000000);
        NucleoFont.draw(p, launcher.badge, tx, ty, WHITE);
    }

    private static void outline(NucleoPainter p, int x, int y, int w, int h, int argb, int thick) {
        p.rect(x, y, x + w, y + thick, argb);
        p.rect(x, y + h - thick, x + w, y + h, argb);
        p.rect(x, y + thick, x + thick, y + h - thick, argb);
        p.rect(x + w - thick, y + thick, x + w, y + h - thick, argb);
    }

    private static void centered(NucleoPainter p, String text, int cx, int y, int argb) {
        p.text(text, cx - p.textWidth(text) / 2, y, argb);
    }

    /** Shortens the text with a dot when it is wider than the panel. */
    private static String fit(NucleoPainter p, String text, int max) {
        if (p.textWidth(text) <= max) {
            return text;
        }
        String cut = text;
        while (cut.length() > 1 && p.textWidth(cut + ".") > max) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + ".";
    }

    private static int mix(int a, int b, double t) {
        int result = 0xFF000000;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int ca = (a >> shift) & 0xFF;
            int cb = (b >> shift) & 0xFF;
            result |= ((int) Math.round(ca + (cb - ca) * t) & 0xFF) << shift;
        }
        return result;
    }
}
