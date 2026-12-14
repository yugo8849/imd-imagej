package com.fret.imd;

import ij.IJ;
import ij.ImagePlus;
import ij.Menus;

import java.util.Hashtable;

/**
 * Thin wrapper around the Subtract Background Plus (SBP) plugin.
 *
 * <p>{@code IJ.run(imp, "Subtract Background Plus", ...)} does not throw when the command
 * is missing: it shows an "Unrecognized command" dialog and returns, so processing used
 * to continue silently WITHOUT background subtraction. {@link #isAvailable()} must be
 * checked before any processing starts.</p>
 */
final class BackgroundSubtraction {

    static final String COMMAND = "Subtract Background Plus";
    static final String SBP_CLASS = "com.fret.bgsub.Subtract_Background_Plus";
    static final String SBP_URL = "https://github.com/yugo8849/subtract-background-plus";

    /** Labels must match Subtract Background Plus exactly. */
    static final String[] METHODS = {
        "Sliding paraboloid (separable, fast)",
        "Rolling ball (full resolution)",
        "Morphological opening (flat disk)"
    };

    private BackgroundSubtraction() {}

    /** True if the SBP command can be run in this ImageJ/Fiji. */
    static boolean isAvailable() {
        Hashtable<?, ?> commands = Menus.getCommands();
        if (commands != null) return commands.get(COMMAND) != null;
        // Menus not initialized (unusual): fall back to a class lookup
        try {
            IJ.getClassLoader().loadClass(SBP_CLASS);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    static String missingMessage() {
        return "Background subtraction is enabled, but the \"" + COMMAND + "\" plugin\n"
             + "is not installed. Nothing was processed.\n \n"
             + "Install it from:\n" + SBP_URL + "\n \n"
             + "or uncheck \"Subtract background\".";
    }

    /** Subtracts the background in place (all slices). */
    static void subtract(ImagePlus imp, String method, double radius, double smoothing) {
        IJ.run(imp, COMMAND, options(imp, method, radius, smoothing, false));
    }

    /** Replaces the image by its estimated background (all slices). */
    static void createBackground(ImagePlus imp, String method, double radius, double smoothing) {
        IJ.run(imp, COMMAND, options(imp, method, radius, smoothing, true));
    }

    private static String options(ImagePlus imp, String method, double radius,
                                  double smoothing, boolean create) {
        // The " stack" keyword is required: without it SBP processes only the current slice.
        String stack = imp.getStackSize() > 1 ? " stack" : "";
        return "method=[" + method + "] radius=" + radius + " smoothing=" + smoothing
             + " background=0 shrink=1" + (create ? " create" : "") + stack;
    }
}
