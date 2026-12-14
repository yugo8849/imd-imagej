package com.fret.imd;

import ij.IJ;
import ij.ImagePlus;
import ij.plugin.LutLoader;
import ij.process.ByteProcessor;
import ij.process.LUT;

import java.awt.image.IndexColorModel;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Listing and loading of lookup tables.
 *
 * <p>Earlier versions hard-coded a list of LUT names (physics, Jet, Thermal, ...) that are
 * not ImageJ built-ins but .lut files shipped with Fiji. On plain ImageJ the default
 * ("physics") did not exist, and because a failed {@code IJ.run(lutName)} leaves the
 * default grayscale LUT in place, the failure was never detected and the output was
 * silently rendered in grayscale. LUTs are now listed from the Image&gt;Lookup Tables menu
 * ({@link IJ#getLuts()}) and loaded with {@link LutLoader#getLut(String)}, which returns
 * {@code null} on failure.</p>
 */
final class LutUtil {

    /** LUTs generated in code by ImageJ 1.x itself (always available). */
    private static final String[] IJ_BUILT_IN = {
        "Fire", "Grays", "Ice", "Spectrum", "3-3-2 RGB", "Red", "Green", "Blue",
        "Cyan", "Magenta", "Yellow", "Red/Green"
    };

    private LutUtil() {}

    /** LUT names available in this ImageJ/Fiji installation, in menu order. */
    static String[] list() {
        Set<String> names = new LinkedHashSet<>();
        String[] menu = null;
        try {
            menu = IJ.getLuts();
        } catch (Throwable t) {
            // Menus not initialized (e.g. some headless contexts): fall back below
        }
        if (menu != null) {
            for (String s : menu) names.add(s);
        }
        if (names.isEmpty()) {
            for (String s : IJ_BUILT_IN) names.add(s);
            String dir = IJ.getDirectory("luts");
            if (dir != null) {
                File[] files = new File(dir).listFiles((d, n) -> n.toLowerCase().endsWith(".lut"));
                if (files != null) {
                    List<String> extra = new ArrayList<>();
                    for (File f : files) {
                        String n = f.getName();
                        extra.add(n.substring(0, n.length() - 4));
                    }
                    java.util.Collections.sort(extra, String.CASE_INSENSITIVE_ORDER);
                    names.addAll(extra);
                }
            }
        }
        return names.toArray(new String[0]);
    }

    /** Preferred default: physics (Fiji) if present, otherwise Fire. */
    static String defaultLut(String[] available) {
        for (String s : available) if (s.equals("physics")) return s;
        for (String s : available) if (s.equals("Fire")) return s;
        return available.length > 0 ? available[0] : "Fire";
    }

    /**
     * Loads a LUT as {reds, greens, blues}, each 256 entries.
     * Returns {@code null} if the LUT cannot be loaded.
     */
    static byte[][] load(String name) {
        IndexColorModel cm = null;
        try {
            cm = LutLoader.getLut(name);
        } catch (Throwable t) {
            cm = null;
        }
        if (cm == null) cm = loadViaCommand(name);
        if (cm == null) return null;

        int n = cm.getMapSize();
        byte[] r = new byte[n], g = new byte[n], b = new byte[n];
        cm.getReds(r);
        cm.getGreens(g);
        cm.getBlues(b);
        if (n == 256) return new byte[][] { r, g, b };

        // Resample other map sizes to 256 entries (nearest neighbour)
        byte[] r2 = new byte[256], g2 = new byte[256], b2 = new byte[256];
        for (int i = 0; i < 256; i++) {
            int j = (int) Math.round(i * (n - 1) / 255.0);
            r2[i] = r[j];
            g2[i] = g[j];
            b2[i] = b[j];
        }
        return new byte[][] { r2, g2, b2 };
    }

    /**
     * Fallback for LUT menu entries that are not plain .lut files: run the menu command
     * on a temporary image and verify that the LUT actually changed. Only called for
     * names taken from the LUT menu, so the command is known to exist.
     */
    private static IndexColorModel loadViaCommand(String name) {
        try {
            ByteProcessor bp = new ByteProcessor(256, 1);
            for (int i = 0; i < 256; i++) bp.set(i, 0, i);
            ImagePlus tmp = new ImagePlus("lut-probe", bp);
            IJ.run(tmp, name, "");
            LUT lut = tmp.getProcessor().getLut();
            tmp.close();
            if (lut == null) return null;
            if (isGrayscale(lut) && !name.equalsIgnoreCase("Grays")) return null;
            return lut;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isGrayscale(IndexColorModel cm) {
        if (cm.getMapSize() != 256) return false;
        for (int i = 0; i < 256; i++) {
            if (cm.getRed(i) != i || cm.getGreen(i) != i || cm.getBlue(i) != i) return false;
        }
        return true;
    }
}
