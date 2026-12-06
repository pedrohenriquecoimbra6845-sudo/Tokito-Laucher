// Nucleo - a small mod of the Plag Launcher project (GPL-3.0, see the LICENSE file of the repository).
package com.plag.nucleo;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Tests that run without the game: what the detection answers for typical launchers, that the panel never draws
 * outside the screen, and (with {@code --png <folder>}) pictures of how the panel looks.
 */
public final class NucleoSelfTest {
    private static int failures;
    private static int checks;

    private static final class Fake implements NucleoDetect.Source {
        final Map<String, String> props = new HashMap<String, String>();
        final Map<String, String> env = new HashMap<String, String>();

        Fake prop(String key, String value) {
            props.put(key, value);
            return this;
        }

        Fake env(String key, String value) {
            env.put(key, value);
            return this;
        }

        @Override
        public String prop(String key) {
            return props.get(key);
        }

        @Override
        public Map<String, String> props() {
            return props;
        }

        @Override
        public Map<String, String> env() {
            return env;
        }
    }

    private static void expect(String name, NucleoResult result, NucleoLauncher launcher, int minConfidence,
                               boolean android) {
        checks++;
        boolean ok = result.launcher == launcher && result.confidence >= minConfidence && result.android == android;
        if (!ok) {
            failures++;
            System.out.println("FAIL " + name + " -> " + result + " (wanted "
                    + (launcher == null ? "?" : launcher.id) + " >= " + minConfidence + " android=" + android + ")");
        } else {
            System.out.println("ok   " + name + " -> " + result);
        }
    }

    private static void ensure(String name, boolean condition) {
        checks++;
        if (!condition) {
            failures++;
            System.out.println("FAIL " + name);
        } else {
            System.out.println("ok   " + name);
        }
    }

    // ---------------------------------------------------------------- detection

    private static void detection() {
        expect("Plag Launcher says its name",
                NucleoDetect.detect(new Fake().prop("nucleo.launcher", "plag")
                        .prop("minecraft.launcher.brand", "Plag Launcher")),
                NucleoLauncher.PLAG, NucleoResult.SURE, true);
        expect("Tokito Launcher says its name",
                NucleoDetect.detect(new Fake().prop("nucleo.launcher", "tokito")),
                NucleoLauncher.TOKITO, NucleoResult.SURE, true);
        expect("Plag Launcher by brand only",
                NucleoDetect.detect(new Fake().prop("minecraft.launcher.brand", "Plag Launcher")),
                NucleoLauncher.PLAG, NucleoResult.SURE, true);
        expect("Zalith by brand",
                NucleoDetect.detect(new Fake().prop("minecraft.launcher.brand", "Zalith Launcher 2")
                        .env("ANDROID_ROOT", "/system")),
                NucleoLauncher.ZALITH, NucleoResult.SURE, true);
        expect("Pojav by app folder",
                NucleoDetect.detect(new Fake().prop("user.home", "/data/user/0/net.kdt.pojavlaunch/files")),
                NucleoLauncher.POJAV, NucleoResult.LIKELY, true);
        expect("Zalith by folder on the SD card",
                NucleoDetect.detect(new Fake().prop("minecraft.client.jar",
                        "/storage/emulated/0/Android/data/com.movtery.zalithlauncher/files/.minecraft/versions/1.21/1.21.jar")),
                NucleoLauncher.ZALITH, NucleoResult.LIKELY, true);
        expect("FCL by folder",
                NucleoDetect.detect(new Fake().prop("java.home", "/data/user/0/com.tungsten.fcl/files/runtimes/jre17")),
                NucleoLauncher.FCL, NucleoResult.LIKELY, true);
        expect("Mojo by brand",
                NucleoDetect.detect(new Fake().prop("minecraft.launcher.brand", "MojoLauncher")),
                NucleoLauncher.MOJO, NucleoResult.SURE, true);
        expect("Tokito by folder (typo in the package is real)",
                NucleoDetect.detect(new Fake().prop("user.dir", "/data/user/0/com.tokito.laucher.debug/files")),
                NucleoLauncher.TOKITO, NucleoResult.LIKELY, true);
        expect("Pojav-like environment only",
                NucleoDetect.detect(new Fake().env("POJAV_RENDERER", "opengles3")),
                null, NucleoResult.GUESS, true);
        expect("A phone without any hint",
                NucleoDetect.detect(new Fake().env("ANDROID_DATA", "/data")),
                null, NucleoResult.GUESS, true);
        expect("HMCL by brand",
                NucleoDetect.detect(new Fake().prop("minecraft.launcher.brand", "HMCL")),
                NucleoLauncher.HMCL, NucleoResult.SURE, false);
        expect("PCL by brand",
                NucleoDetect.detect(new Fake().prop("minecraft.launcher.brand", "PCL")),
                NucleoLauncher.PCL, NucleoResult.SURE, false);
        expect("Vanilla launcher by brand",
                NucleoDetect.detect(new Fake().prop("minecraft.launcher.brand", "minecraft-launcher")),
                NucleoLauncher.VANILLA, NucleoResult.LIKELY, false);
        expect("MultiMC brand but Prism folder",
                NucleoDetect.detect(new Fake().prop("minecraft.launcher.brand", "multimc")
                        .prop("java.home", "C:\\Users\\a\\AppData\\Roaming\\PrismLauncher\\java\\java-runtime-gamma")),
                NucleoLauncher.PRISM, NucleoResult.LIKELY, false);
        expect("Prism by environment",
                NucleoDetect.detect(new Fake().env("INST_ID", "My Pack").env("INST_NAME", "My Pack")
                        .prop("user.dir", "/home/me/.local/share/PrismLauncher/instances/My Pack/.minecraft")),
                NucleoLauncher.PRISM, NucleoResult.LIKELY, false);
        expect("MultiMC by environment",
                NucleoDetect.detect(new Fake().env("INST_ID", "x")
                        .prop("user.dir", "/home/me/multimc/instances/x/.minecraft")),
                NucleoLauncher.MULTIMC, NucleoResult.LIKELY, false);
        expect("Modrinth App by folder",
                NucleoDetect.detect(new Fake().prop("java.home",
                        "C:\\Users\\a\\AppData\\Roaming\\ModrinthApp\\meta\\java_versions\\zulu21")),
                NucleoLauncher.MODRINTH, NucleoResult.LIKELY, false);
        expect("CurseForge by folder",
                NucleoDetect.detect(new Fake().prop("user.dir", "C:\\Users\\a\\curseforge\\minecraft\\Instances\\Pack")),
                NucleoLauncher.CURSEFORGE, NucleoResult.LIKELY, false);
        expect("Vanilla by its own Java folder",
                NucleoDetect.detect(new Fake().prop("java.home",
                        "C:\\Users\\a\\AppData\\Roaming\\.minecraft\\runtime\\java-runtime-delta\\windows-x64")),
                NucleoLauncher.VANILLA, NucleoResult.LIKELY, false);
        expect("Nothing at all",
                NucleoDetect.detect(new Fake().prop("os.name", "Linux")),
                null, NucleoResult.UNKNOWN, false);
        ensure("an error never escapes", NucleoDetect.detect(null) != null);
        ensure("byId is case insensitive", NucleoLauncher.byId(" PLAG ") == NucleoLauncher.PLAG);
        ensure("unknown id gives null", NucleoLauncher.byId("nope") == null);
        ensure("real system does not crash", NucleoDetect.detect() != null);
    }

    // ---------------------------------------------------------------- drawing

    /** Remembers what was drawn, to check it. */
    private static final class Recorder implements NucleoPainter {
        final int width;
        final int height;
        int rects;
        int texts;
        int outside;

        Recorder(int width, int height) {
            this.width = width;
            this.height = height;
        }

        @Override
        public void rect(int x1, int y1, int x2, int y2, int argb) {
            rects++;
            if (x1 < 0 || y1 < 0 || x2 > width || y2 > height || x2 <= x1 || y2 <= y1) {
                outside++;
            }
        }

        @Override
        public void text(String text, int x, int y, int argb) {
            texts++;
            if (x < 0 || y < 0 || x + textWidth(text) > width || y + 8 > height) {
                outside++;
            }
        }

        @Override
        public int textWidth(String text) {
            return text.length() * 6;
        }

        @Override
        public int width() {
            return width;
        }

        @Override
        public int height() {
            return height;
        }
    }

    private static NucleoResult[] samples() {
        return new NucleoResult[]{
                new NucleoResult(NucleoLauncher.PLAG, NucleoResult.SURE, true, null, "test"),
                new NucleoResult(NucleoLauncher.ZALITH, NucleoResult.LIKELY, true, null, "test"),
                new NucleoResult(NucleoLauncher.FCL, NucleoResult.GUESS, true, null, "test"),
                new NucleoResult(NucleoLauncher.PRISM, NucleoResult.LIKELY, false, null, "test"),
                new NucleoResult(NucleoLauncher.ATLAUNCHER, NucleoResult.SURE, false, null, "test"),
                new NucleoResult(null, NucleoResult.GUESS, true, "pojav", "test"),
                new NucleoResult(null, NucleoResult.UNKNOWN, false, null, "test")
        };
    }

    private static void drawing() {
        int[][] sizes = {{427, 240}, {480, 270}, {600, 270}, {640, 360}, {400, 180}, {854, 480}, {1920, 1080},
                {300, 150}, {240, 135}, {320, 100}};
        for (int[] size : sizes) {
            for (NucleoResult result : samples()) {
                Recorder recorder = new Recorder(size[0], size[1]);
                NucleoPanel.draw(recorder, 1234L, result);
                ensure("inside the screen " + size[0] + "x" + size[1] + " "
                        + (result.launcher == null ? "?" : result.launcher.id), recorder.outside == 0);
            }
        }
        Recorder big = new Recorder(854, 480);
        NucleoPanel.draw(big, 0L, samples()[0]);
        ensure("big screen draws logo, badges and texts", big.rects > 150 && big.texts >= 5);
        Recorder tiny = new Recorder(200, 100);
        NucleoPanel.draw(tiny, 0L, samples()[0]);
        ensure("too small a screen draws nothing", tiny.rects == 0 && tiny.texts == 0);
    }

    // ---------------------------------------------------------------- pictures

    /** Draws into an image, with the width of the text measured by a plain font. */
    private static final class ImagePainter implements NucleoPainter {
        final BufferedImage image;
        final Graphics2D g;
        final int width;
        final int height;

        ImagePainter(int width, int height) {
            this.width = width;
            this.height = height;
            image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            g = image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 9));
        }

        void background() {
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int r = 40 + (x * 40) / width;
                    int gg = 70 + (y * 60) / height;
                    int b = 40 + ((x + y) % 7 == 0 ? 8 : 0);
                    image.setRGB(x, y, 0xFF000000 | (r << 16) | (gg << 8) | b);
                }
            }
            // the 200 pixel wide buttons of the title screen
            g.setColor(new Color(0xB0606060, true));
            for (int i = 0; i < 4; i++) {
                g.fillRect(width / 2 - 100, height / 2 - 20 + i * 24, 200, 20);
            }
        }

        @Override
        public void rect(int x1, int y1, int x2, int y2, int argb) {
            int alpha = (argb >>> 24) & 0xFF;
            for (int y = Math.max(0, y1); y < Math.min(height, y2); y++) {
                for (int x = Math.max(0, x1); x < Math.min(width, x2); x++) {
                    int under = image.getRGB(x, y);
                    int out = 0xFF000000;
                    for (int shift = 16; shift >= 0; shift -= 8) {
                        int a = (under >> shift) & 0xFF;
                        int b = (argb >> shift) & 0xFF;
                        out |= ((a * (255 - alpha) + b * alpha) / 255 & 0xFF) << shift;
                    }
                    image.setRGB(x, y, out);
                }
            }
        }

        @Override
        public void text(String text, int x, int y, int argb) {
            g.setColor(new Color(0xFF3F3F3F));
            g.drawString(text, x + 1, y + 8);
            g.setColor(new Color(argb, true));
            g.drawString(text, x, y + 7);
        }

        @Override
        public int textWidth(String text) {
            return g.getFontMetrics().stringWidth(text);
        }

        @Override
        public int width() {
            return width;
        }

        @Override
        public int height() {
            return height;
        }
    }

    private static void pictures(File folder) throws Exception {
        folder.mkdirs();
        NucleoResult[] results = samples();
        int[][] sizes = {{427, 240}, {427, 140}, {400, 180}, {480, 130}};
        List<String> done = new ArrayList<String>();
        for (int[] size : sizes) {
            for (int i = 0; i < results.length; i += 3) {
                ImagePainter painter = new ImagePainter(size[0], size[1]);
                painter.background();
                NucleoPanel.draw(painter, 0L, results[i]);
                int zoom = 3;
                BufferedImage big = new BufferedImage(size[0] * zoom, size[1] * zoom, BufferedImage.TYPE_INT_RGB);
                Graphics2D bg = big.createGraphics();
                bg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                bg.drawImage(painter.image, 0, 0, size[0] * zoom, size[1] * zoom, null);
                bg.dispose();
                String name = "panel_" + size[0] + "x" + size[1] + "_"
                        + (results[i].launcher == null ? "unknown" : results[i].launcher.id) + ".png";
                ImageIO.write(big, "png", new File(folder, name));
                done.add(name);
            }
        }
        System.out.println("pictures: " + done);
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        detection();
        drawing();
        for (int i = 0; i + 1 < args.length; i++) {
            if ("--png".equals(args[i])) {
                pictures(new File(args[i + 1]));
            }
        }
        System.out.println(checks + " checks, " + failures + " failures");
        if (failures > 0) {
            System.exit(1);
        }
    }
}
