package com.fret.imd;

import ij.IJ;
import ij.Prefs;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.HashMap;
import java.util.Map;

/**
 * All user parameters of the IMD plugin, persisted per user in ImageJ's preferences
 * (IJ_Prefs.txt) under the "imd." prefix.
 *
 * <p>Earlier versions wrote IMD_parameters.txt / NIMD_parameters.txt into the ImageJ
 * folder, which fails silently when that folder is not writable (e.g. Program Files)
 * and is shared by every user of the computer. On first use, values from those legacy
 * files are imported once.</p>
 */
final class ImdSettings {

    // ---- Choice labels (also the macro values) ----
    static final String DISPLAY_RATIO = "Ratio (R = FRET/CFP)";
    static final String DISPLAY_DRR0 = "dR/R0 (relative ratio change)";
    static final String DISPLAY_DFF0 = "dF/F0 (single channel)";
    static final String[] DISPLAYS = { DISPLAY_RATIO, DISPLAY_DRR0, DISPLAY_DFF0 };

    static final String INPUT_TWO = "Two separate images";
    static final String INPUT_MULTI = "Single multi-channel stack";
    static final String[] RATIO_INPUTS = { INPUT_TWO, INPUT_MULTI };

    static final String BASE_ROI = "ROI (pre-stimulus mean)";
    static final String BASE_FIXED = "Fixed value";
    static final String[] BASELINES = { BASE_ROI, BASE_FIXED };

    static final String NORM_NONE = "None";
    static final String NORM_HM = "Histogram matching";
    static final String NORM_GAIN = "Gain only (match 99th percentile)";
    static final String[] BRIGHTNESS_NORMS = { NORM_NONE, NORM_HM, NORM_GAIN };

    static final String REGION_WHOLE = "Whole image";
    static final String REGION_ROI = "ROI";
    static final String[] MATCH_REGIONS = { REGION_WHOLE, REGION_ROI };

    static final String SRC_CFP = "CFP (Donor)";
    static final String SRC_FRET = "FRET";
    static final String SRC_AVG = "Average (CFP+FRET)/2";
    static final String[] BRIGHTNESS_SOURCES = { SRC_CFP, SRC_FRET, SRC_AVG };

    private static final String PREFIX = "imd.";
    private static final String VERSION = "3.0.0";

    // ---- Mode ----
    String display = DISPLAY_RATIO;
    String ratioInput = INPUT_TWO;
    String baselineSource = BASE_ROI;
    String brightnessNorm = NORM_NONE;
    String matchRegion = REGION_WHOLE;

    // ---- Input ----
    int acceptorChannel = 1;
    int donorChannel = 2;
    int singleChannel = 1;

    // ---- Baseline (dR/R0, dF/F0) ----
    double fret0 = 1000, cfp0 = 1000, f0 = 1000;
    int baselineFirst = 1, baselineLast = 5;

    // ---- Background ----
    boolean subtractBG = false;
    String bgMethod = BackgroundSubtraction.METHODS[0];
    double bgRadius = 50;
    double bgSmoothing = 2;

    // ---- Colour ----
    double ratioMax = 2.0, ratioMin = 1.0;
    double deltaMax = 1.0, deltaMin = -0.5;
    String lut = "physics";

    // ---- Brightness ----
    String brightnessSource = SRC_CFP;
    double intensityMax = 6000, intensityMin = 0;
    double minDenominator = 0;
    int referenceFirst = 1, referenceLast = 5;

    // ---- Options ----
    boolean testMode = false;
    int testTimepoint = 1;
    boolean multiThread = true;
    boolean saveParams = true;

    // ---- Derived helpers ----
    boolean isRatioDisplay() { return display.equals(DISPLAY_RATIO); }
    boolean isDRR0() { return display.equals(DISPLAY_DRR0); }
    boolean isDFF0() { return display.equals(DISPLAY_DFF0); }
    boolean isNormalized() { return !isRatioDisplay(); }
    boolean usesTwoChannels() { return !isDFF0(); }
    boolean isMultiChannelInput() { return usesTwoChannels() && ratioInput.equals(INPUT_MULTI); }
    boolean usesRoiBaseline() { return isNormalized() && baselineSource.equals(BASE_ROI); }
    boolean usesFixedBaseline() { return isNormalized() && baselineSource.equals(BASE_FIXED); }
    /** True for any brightness normalization (full histogram matching or gain only). */
    boolean usesHistogramMatching() { return !brightnessNorm.equals(NORM_NONE); }
    boolean usesGainOnly() { return brightnessNorm.equals(NORM_GAIN); }
    boolean usesRoiMatching() { return usesHistogramMatching() && matchRegion.equals(REGION_ROI); }

    ImdRenderer.Kind kind() {
        if (isDRR0()) return ImdRenderer.Kind.DRR0;
        if (isDFF0()) return ImdRenderer.Kind.DFF0;
        return ImdRenderer.Kind.RATIO;
    }

    int brightnessSourceCode() {
        if (brightnessSource.equals(SRC_FRET)) return ImdRenderer.SRC_FRET;
        if (brightnessSource.equals(SRC_AVG)) return ImdRenderer.SRC_AVG;
        return ImdRenderer.SRC_CFP;
    }

    double colourMax() { return isRatioDisplay() ? ratioMax : deltaMax; }
    double colourMin() { return isRatioDisplay() ? ratioMin : deltaMin; }

    // ------------------------------------------------------------------
    // Persistence
    // ------------------------------------------------------------------

    void load() {
        if (Prefs.get(PREFIX + "version", null) == null) importLegacyFiles();

        display = oneOf(get("display", display), DISPLAYS, display);
        ratioInput = oneOf(get("ratio_input", ratioInput), RATIO_INPUTS, ratioInput);
        baselineSource = oneOf(get("baseline_source", baselineSource), BASELINES, baselineSource);
        brightnessNorm = oneOf(get("brightness_norm", brightnessNorm), BRIGHTNESS_NORMS, brightnessNorm);
        matchRegion = oneOf(get("match_region", matchRegion), MATCH_REGIONS, matchRegion);

        acceptorChannel = (int) get("acceptor_channel", acceptorChannel);
        donorChannel = (int) get("donor_channel", donorChannel);
        singleChannel = (int) get("single_channel", singleChannel);

        fret0 = get("fret0", fret0);
        cfp0 = get("cfp0", cfp0);
        f0 = get("f0", f0);
        baselineFirst = (int) get("baseline_first", baselineFirst);
        baselineLast = (int) get("baseline_last", baselineLast);

        subtractBG = get("subtract_bg", subtractBG);
        bgMethod = oneOf(get("bg_method", bgMethod), BackgroundSubtraction.METHODS, bgMethod);
        bgRadius = get("bg_radius", bgRadius);
        bgSmoothing = get("bg_smoothing", bgSmoothing);

        ratioMax = get("ratio_max", ratioMax);
        ratioMin = get("ratio_min", ratioMin);
        deltaMax = get("delta_max", deltaMax);
        deltaMin = get("delta_min", deltaMin);
        lut = get("lut", lut);

        brightnessSource = oneOf(get("brightness_source", brightnessSource), BRIGHTNESS_SOURCES, brightnessSource);
        intensityMax = get("intensity_max", intensityMax);
        intensityMin = get("intensity_min", intensityMin);
        minDenominator = get("min_denominator", minDenominator);
        referenceFirst = (int) get("reference_first", referenceFirst);
        referenceLast = (int) get("reference_last", referenceLast);

        testMode = get("test_mode", testMode);
        testTimepoint = (int) get("test_timepoint", testTimepoint);
        multiThread = get("multi_thread", multiThread);
        saveParams = get("save_params", saveParams);
    }

    void save() {
        set("version", VERSION);
        set("display", display);
        set("ratio_input", ratioInput);
        set("baseline_source", baselineSource);
        set("brightness_norm", brightnessNorm);
        set("match_region", matchRegion);
        set("acceptor_channel", acceptorChannel);
        set("donor_channel", donorChannel);
        set("single_channel", singleChannel);
        set("fret0", fret0);
        set("cfp0", cfp0);
        set("f0", f0);
        set("baseline_first", baselineFirst);
        set("baseline_last", baselineLast);
        set("subtract_bg", subtractBG);
        set("bg_method", bgMethod);
        set("bg_radius", bgRadius);
        set("bg_smoothing", bgSmoothing);
        set("ratio_max", ratioMax);
        set("ratio_min", ratioMin);
        set("delta_max", deltaMax);
        set("delta_min", deltaMin);
        set("lut", lut);
        set("brightness_source", brightnessSource);
        set("intensity_max", intensityMax);
        set("intensity_min", intensityMin);
        set("min_denominator", minDenominator);
        set("reference_first", referenceFirst);
        set("reference_last", referenceLast);
        set("test_mode", testMode);
        set("test_timepoint", testTimepoint);
        set("multi_thread", multiThread);
        set("save_params", saveParams);
    }

    /** One-time import of IMD_parameters.txt / NIMD_parameters.txt (v2.x and NIMD 1.x). */
    private void importLegacyFiles() {
        String dir = IJ.getDirectory("imagej");
        if (dir == null) return;
        Map<String, String> nimd = readKeyValues(new File(dir, "NIMD_parameters.txt"));
        Map<String, String> imd = readKeyValues(new File(dir, "IMD_parameters.txt"));
        if (nimd.isEmpty() && imd.isEmpty()) return;
        try {
            // Normalized-IMD specific values
            if (nimd.containsKey("delta_max")) deltaMax = Double.parseDouble(nimd.get("delta_max"));
            if (nimd.containsKey("delta_min")) deltaMin = Double.parseDouble(nimd.get("delta_min"));
            if (nimd.containsKey("fret0")) fret0 = Double.parseDouble(nimd.get("fret0"));
            if (nimd.containsKey("cfp0")) cfp0 = Double.parseDouble(nimd.get("cfp0"));
            if (nimd.containsKey("f0")) f0 = Double.parseDouble(nimd.get("f0"));
            if (nimd.containsKey("bg_first")) baselineFirst = Integer.parseInt(nimd.get("bg_first").trim());
            if (nimd.containsKey("bg_last")) baselineLast = Integer.parseInt(nimd.get("bg_last").trim());
            if (nimd.containsKey("baseline_source")) baselineSource = oneOf(nimd.get("baseline_source"), BASELINES, baselineSource);
            if (nimd.containsKey("subtract_bg")) subtractBG = Boolean.parseBoolean(nimd.get("subtract_bg").trim());
            if (nimd.containsKey("bg_radius")) bgRadius = Double.parseDouble(nimd.get("bg_radius"));
            if (nimd.containsKey("int_max")) intensityMax = Double.parseDouble(nimd.get("int_max"));
            if (nimd.containsKey("int_min")) intensityMin = Double.parseDouble(nimd.get("int_min"));
            // IMD values take precedence for the shared settings
            if (imd.containsKey("rmax")) ratioMax = Double.parseDouble(imd.get("rmax"));
            if (imd.containsKey("rmin")) ratioMin = Double.parseDouble(imd.get("rmin"));
            if (imd.containsKey("dmax")) intensityMax = Double.parseDouble(imd.get("dmax"));
            if (imd.containsKey("dmin")) intensityMin = Double.parseDouble(imd.get("dmin"));
            if (imd.containsKey("rolling_ball_radius")) bgRadius = Double.parseDouble(imd.get("rolling_ball_radius"));
            Map<String, String> shared = new HashMap<>(nimd);
            shared.putAll(imd);
            if (shared.containsKey("bg_smoothing")) bgSmoothing = Double.parseDouble(shared.get("bg_smoothing"));
            if (shared.containsKey("bg_method")) bgMethod = oneOf(shared.get("bg_method"), BackgroundSubtraction.METHODS, bgMethod);
            if (shared.containsKey("lut")) lut = shared.get("lut").trim();
            if (shared.containsKey("mask_source")) brightnessSource = oneOf(shared.get("mask_source"), BRIGHTNESS_SOURCES, brightnessSource);
            if (shared.containsKey("acceptor_channel")) acceptorChannel = Integer.parseInt(shared.get("acceptor_channel").trim());
            if (shared.containsKey("donor_channel")) donorChannel = Integer.parseInt(shared.get("donor_channel").trim());
            save();
            IJ.log("IMD: imported settings from legacy parameter file(s) in " + dir);
        } catch (Exception e) {
            // Malformed legacy file: keep defaults
        }
    }

    private static Map<String, String> readKeyValues(File f) {
        Map<String, String> m = new HashMap<>();
        if (!f.isFile()) return m;
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = r.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq > 0) m.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
            }
        } catch (Exception e) {
            // ignore
        }
        return m;
    }

    private static String oneOf(String value, String[] allowed, String fallback) {
        if (value == null) return fallback;
        for (String s : allowed) if (s.equals(value)) return s;
        return fallback;
    }

    private static String get(String key, String def) { return Prefs.get(PREFIX + key, def); }
    private static double get(String key, double def) { return Prefs.get(PREFIX + key, def); }
    private static boolean get(String key, boolean def) { return Prefs.get(PREFIX + key, def); }
    private static void set(String key, String v) { Prefs.set(PREFIX + key, v); }
    private static void set(String key, double v) { Prefs.set(PREFIX + key, v); }
    private static void set(String key, int v) { Prefs.set(PREFIX + key, v); }
    private static void set(String key, boolean v) { Prefs.set(PREFIX + key, v); }
}
