package com.fret.imd;

import ij.IJ;
import ij.ImagePlus;
import ij.ImageStack;
import ij.WindowManager;
import ij.gui.GenericDialog;
import ij.gui.Roi;
import ij.gui.WaitForUserDialog;
import ij.plugin.PlugIn;
import ij.process.ByteProcessor;
import ij.process.ColorProcessor;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Intensity Modulated Display (IMD) for FRET / ratiometric / single-channel imaging.
 *
 * <p>Display modes:</p>
 * <ul>
 *   <li><b>Ratio</b>: colour = FRET/CFP</li>
 *   <li><b>dR/R0</b>: colour = (FRET/CFP)/R0 - 1</li>
 *   <li><b>dF/F0</b>: colour = F/F0 - 1</li>
 * </ul>
 * Brightness is a background-subtracted intensity (CFP, FRET, their average, or F). It can
 * optionally be histogram-matched across timepoints, so that sensors whose brightness
 * changes strongly on stimulation stay visible without saturating.
 *
 * <p>v3.0 merges the former "Normalized IMD" plugin (dR/R0, dF/F0) into this plugin. The
 * menu entry "Normalized IMD (dR/R0, dF/F0)" runs this class with the dR/R0 mode
 * preselected.</p>
 *
 * @version 3.0.0
 */
public class Intensity_Modulated_Display implements PlugIn {

    static final String VERSION = "3.0.0";
    private static final String TITLE = "IMD";

    /** Session settings, loaded from IJ_Prefs.txt on first use. */
    private static ImdSettings S;

    // ---- Resolved inputs ----
    private ImagePlus srcA;        // FRET (ratio modes) or F (dF/F0)
    private ImagePlus srcB;        // CFP (ratio modes) or null
    private ImagePlus roiSource;   // image the user draws ROIs on
    private String inputDescription;

    // ---- Timepoint structure of the inputs ----
    private int nZ, nT;
    private boolean zAsTime;       // plain stack without a T axis: slices treated as timepoints

    // ---- Dialog selections ----
    private int idxA, idxB;

    @Override
    public void run(String arg) {
        if (S == null) {
            S = new ImdSettings();
            S.load();
        }

        if (!showModeDialog("normalized".equals(arg))) return;

        int[] ids = WindowManager.getIDList();
        int needed = (S.usesTwoChannels() && !S.isMultiChannelInput()) ? 2 : 1;
        if (ids == null || ids.length < needed) {
            IJ.error(TITLE, needed == 2
                ? "Please open at least 2 images (FRET and CFP)."
                : "Please open an image first.");
            return;
        }
        String[] titles = new String[ids.length];
        for (int i = 0; i < ids.length; i++) titles[i] = WindowManager.getImage(ids[i]).getTitle();

        String[] luts = LutUtil.list();
        if (!showMainDialog(titles, luts)) return;

        // ---- Checks that must pass before anything is processed ----
        if (S.subtractBG && !BackgroundSubtraction.isAvailable()) {
            IJ.error(TITLE, BackgroundSubtraction.missingMessage());
            return;
        }
        byte[][] lut = LutUtil.load(S.lut);
        if (lut == null) {
            IJ.error(TITLE, "Could not load the LUT \"" + S.lut + "\". Nothing was processed.");
            return;
        }
        if (!resolveInputs(ids)) return;
        resolveTimepoints();
        clampFrameRanges();

        // ---- ROIs ----
        Roi baselineRoi = null, matchRoi = null;
        if (S.usesRoiBaseline() || S.usesRoiMatching()) {
            Roi existing = areaRoi(roiSource);
            if (S.usesRoiBaseline()) {
                baselineRoi = existing != null ? existing
                    : promptRoi(roiSource, "the baseline (R0/F0)",
                        "Draw an area ROI over the baseline (pre-stimulus) region.\n"
                        + "Timepoints " + S.baselineFirst + "-" + S.baselineLast + " will be averaged.", null);
                if (baselineRoi == null) return;
            }
            if (S.usesRoiMatching()) {
                if (existing != null) {
                    matchRoi = existing;
                } else if (baselineRoi != null && IJ.isMacro()) {
                    matchRoi = baselineRoi;
                } else {
                    matchRoi = promptRoi(roiSource, "histogram matching",
                        "Draw an area ROI whose brightness distribution should be kept\n"
                        + "constant over time (it is mapped to timepoints "
                        + S.referenceFirst + "-" + S.referenceLast + ").\n"
                        + (baselineRoi != null ? "Click OK without changes to reuse the baseline ROI." : ""),
                        baselineRoi);
                }
                if (matchRoi == null) return;
            }
        }

        if (S.saveParams) S.save();

        long t0 = System.currentTimeMillis();
        ImagePlus result;
        try {
            result = process(lut, baselineRoi, matchRoi);
        } catch (IllegalStateException e) {
            IJ.error(TITLE, e.getMessage());
            return;
        }
        if (result == null) return;
        long dt = System.currentTimeMillis() - t0;

        result.show();
        IJ.showProgress(1.0);
        IJ.showStatus("IMD complete");
        IJ.log("=== IMD complete (" + dt + " ms) ===");
        IJ.log("Output: " + result.getTitle());
        if (S.testMode) IJ.log("*** TEST MODE: only timepoint " + clampedTestTimepoint() + " was rendered ***");
    }

    // ==================================================================
    // Dialogs
    // ==================================================================

    private boolean showModeDialog(boolean normalizedEntry) {
        String display = S.display;
        if (normalizedEntry && S.isRatioDisplay()) display = ImdSettings.DISPLAY_DRR0;

        GenericDialog gd = new GenericDialog("IMD v" + VERSION + " - Mode");
        gd.addChoice("Display:", ImdSettings.DISPLAYS, display);
        gd.addChoice("Ratio_input:", ImdSettings.RATIO_INPUTS, S.ratioInput);
        gd.addChoice("Baseline (R0/F0):", ImdSettings.BASELINES, S.baselineSource);
        gd.addChoice("Brightness normalization:", ImdSettings.BRIGHTNESS_NORMS, S.brightnessNorm);
        gd.addChoice("Match region:", ImdSettings.MATCH_REGIONS, S.matchRegion);
        gd.addMessage("Ratio input: Ratio and dR/R0.   Baseline: dR/R0 and dF/F0.\n"
                    + "Brightness normalization keeps the brightness stable over time (display only;\n"
                    + "the colour is not affected). Histogram matching equalizes the whole distribution;\n"
                    + "Gain only scales each timepoint linearly and is robust to changes in cell area.");
        gd.showDialog();
        if (gd.wasCanceled()) return false;
        S.display = gd.getNextChoice();
        S.ratioInput = gd.getNextChoice();
        S.baselineSource = gd.getNextChoice();
        S.brightnessNorm = gd.getNextChoice();
        S.matchRegion = gd.getNextChoice();
        return true;
    }

    private boolean showMainDialog(String[] titles, String[] luts) {
        String lutDefault = contains(luts, S.lut) ? S.lut : LutUtil.defaultLut(luts);

        GenericDialog gd = new GenericDialog("IMD v" + VERSION + " - " + S.display);

        // ---- Input ----
        gd.addMessage("=== Input ===");
        if (S.isDFF0()) {
            gd.addChoice("Image (F):", titles, titles[0]);
            gd.addNumericField("F_channel (multi-channel images only):", S.singleChannel, 0);
        } else if (S.isMultiChannelInput()) {
            gd.addChoice("Multi-channel image:", titles, titles[0]);
            gd.addNumericField("Acceptor (FRET) channel:", S.acceptorChannel, 0);
            gd.addNumericField("Donor (CFP) channel:", S.donorChannel, 0);
        } else {
            gd.addChoice("FRET image:", titles, titles[0]);
            gd.addChoice("CFP image:", titles, titles[Math.min(1, titles.length - 1)]);
        }

        // ---- Baseline ----
        if (S.isNormalized()) {
            gd.addMessage("=== Baseline (" + S.baselineSource + ") ===");
            if (S.usesFixedBaseline()) {
                gd.addMessage("Raw ROI means measured BEFORE background subtraction:");
                if (S.isDFF0()) {
                    gd.addNumericField("F0:", S.f0, 2);
                } else {
                    gd.addNumericField("FRET0:", S.fret0, 2);
                    gd.addNumericField("CFP0:", S.cfp0, 2);
                }
            }
            gd.addNumericField("Baseline_first timepoint:", S.baselineFirst, 0);
            gd.addNumericField("Baseline_last timepoint:", S.baselineLast, 0);
        }

        // ---- Background ----
        gd.addMessage("=== Background (Subtract Background Plus) ===");
        gd.addCheckbox("Subtract background", S.subtractBG);
        gd.addChoice("BG_method:", BackgroundSubtraction.METHODS, S.bgMethod);
        gd.addNumericField("BG_radius (px):", S.bgRadius, 0);
        gd.addNumericField("BG_smoothing sigma (px):", S.bgSmoothing, 1);

        // ---- Colour ----
        gd.addMessage("=== Colour ===");
        if (S.isRatioDisplay()) {
            gd.addNumericField("Ratio_max:", S.ratioMax, 3);
            gd.addNumericField("Ratio_min:", S.ratioMin, 3);
        } else {
            gd.addNumericField("Delta_max:", S.deltaMax, 3);
            gd.addNumericField("Delta_min:", S.deltaMin, 3);
        }
        gd.addChoice("LUT:", luts, lutDefault);

        // ---- Brightness ----
        gd.addMessage("=== Brightness (background-subtracted intensity) ===");
        if (!S.isDFF0()) gd.addChoice("Brightness_source:", ImdSettings.BRIGHTNESS_SOURCES, S.brightnessSource);
        gd.addNumericField("Intensity_max:", S.intensityMax, 0);
        gd.addNumericField("Intensity_min:", S.intensityMin, 0);
        if (!S.isDFF0()) gd.addNumericField("Donor_threshold (min CFP for a valid ratio):", S.minDenominator, 0);
        if (S.usesHistogramMatching()) {
            gd.addMessage(S.usesGainOnly()
                ? "Gain only (" + S.matchRegion + "): each timepoint's brightness is scaled so that its\n"
                  + "99th percentile matches the reference timepoints (linear within a frame)."
                : "Histogram matching (" + S.matchRegion + "): each timepoint's brightness distribution\n"
                  + "is mapped onto that of the reference timepoints.");
            gd.addMessage("Intensity max/min are in reference units.\n"
                        + "Set first=1 and last=(number of timepoints) to use all as reference.");
            gd.addNumericField("Reference_first timepoint:", S.referenceFirst, 0);
            gd.addNumericField("Reference_last timepoint:", S.referenceLast, 0);
        }

        // ---- Options ----
        gd.addMessage("=== Options ===");
        gd.addCheckbox("Test mode (render one timepoint only)", S.testMode);
        gd.addNumericField("Test_timepoint:", S.testTimepoint, 0);
        gd.addCheckbox("Multi-threaded processing", S.multiThread);
        gd.addCheckbox("Save parameters", S.saveParams);

        gd.showDialog();
        if (gd.wasCanceled()) return false;

        // ---- Read back in the same order ----
        if (S.isDFF0()) {
            idxA = gd.getNextChoiceIndex();
            S.singleChannel = (int) gd.getNextNumber();
        } else if (S.isMultiChannelInput()) {
            idxA = gd.getNextChoiceIndex();
            S.acceptorChannel = (int) gd.getNextNumber();
            S.donorChannel = (int) gd.getNextNumber();
        } else {
            idxA = gd.getNextChoiceIndex();
            idxB = gd.getNextChoiceIndex();
        }
        if (S.isNormalized()) {
            if (S.usesFixedBaseline()) {
                if (S.isDFF0()) {
                    S.f0 = gd.getNextNumber();
                } else {
                    S.fret0 = gd.getNextNumber();
                    S.cfp0 = gd.getNextNumber();
                }
            }
            S.baselineFirst = (int) gd.getNextNumber();
            S.baselineLast = (int) gd.getNextNumber();
        }
        S.subtractBG = gd.getNextBoolean();
        S.bgMethod = gd.getNextChoice();
        S.bgRadius = gd.getNextNumber();
        S.bgSmoothing = gd.getNextNumber();
        if (S.isRatioDisplay()) {
            S.ratioMax = gd.getNextNumber();
            S.ratioMin = gd.getNextNumber();
        } else {
            S.deltaMax = gd.getNextNumber();
            S.deltaMin = gd.getNextNumber();
        }
        S.lut = gd.getNextChoice();
        if (!S.isDFF0()) S.brightnessSource = gd.getNextChoice();
        S.intensityMax = gd.getNextNumber();
        S.intensityMin = gd.getNextNumber();
        if (!S.isDFF0()) S.minDenominator = gd.getNextNumber();
        if (S.usesHistogramMatching()) {
            S.referenceFirst = (int) gd.getNextNumber();
            S.referenceLast = (int) gd.getNextNumber();
        }
        S.testMode = gd.getNextBoolean();
        S.testTimepoint = (int) gd.getNextNumber();
        S.multiThread = gd.getNextBoolean();
        S.saveParams = gd.getNextBoolean();

        if (gd.invalidNumber()) {
            IJ.error(TITLE, "A numeric field contains an invalid number.");
            return false;
        }
        if (!(S.colourMax() > S.colourMin())) {
            IJ.error(TITLE, (S.isRatioDisplay() ? "Ratio" : "Delta") + " max must be greater than min.");
            return false;
        }
        if (!(S.intensityMax > S.intensityMin)) {
            IJ.error(TITLE, "Intensity max must be greater than Intensity min.");
            return false;
        }
        if (S.subtractBG && !(S.bgRadius > 0)) {
            IJ.error(TITLE, "BG radius must be > 0.");
            return false;
        }
        return true;
    }

    // ==================================================================
    // Inputs
    // ==================================================================

    private boolean resolveInputs(int[] ids) {
        ImagePlus a = WindowManager.getImage(ids[idxA]);
        ImagePlus bCheck = (S.usesTwoChannels() && !S.isMultiChannelInput()) ? WindowManager.getImage(ids[idxB]) : null;
        if (a.getBitDepth() == 24 || (bCheck != null && bCheck.getBitDepth() == 24)) {
            IJ.error(TITLE, "RGB images are not supported. Use 8-, 16- or 32-bit grayscale images.");
            return false;
        }
        if (S.isDFF0()) {
            int nc = a.getNChannels();
            if (nc > 1) {
                if (S.singleChannel < 1 || S.singleChannel > nc) {
                    IJ.error(TITLE, "F channel must be between 1 and " + nc + ".");
                    return false;
                }
                srcA = channelView(a, S.singleChannel);
                inputDescription = a.getTitle() + " (channel " + S.singleChannel + ")";
            } else {
                srcA = a;
                inputDescription = a.getTitle();
            }
            srcB = null;
            roiSource = a;
            return true;
        }
        if (S.isMultiChannelInput()) {
            int nc = a.getNChannels();
            if (nc < 2) {
                IJ.error(TITLE, "\"" + a.getTitle() + "\" has only " + nc + " channel(s). Need at least 2.");
                return false;
            }
            if (S.acceptorChannel < 1 || S.acceptorChannel > nc || S.donorChannel < 1 || S.donorChannel > nc) {
                IJ.error(TITLE, "Channel numbers must be between 1 and " + nc + ".");
                return false;
            }
            if (S.acceptorChannel == S.donorChannel) {
                IJ.error(TITLE, "Acceptor and donor channels must be different.");
                return false;
            }
            srcA = channelView(a, S.acceptorChannel);
            srcB = channelView(a, S.donorChannel);
            roiSource = a;
            inputDescription = a.getTitle() + " (FRET = ch" + S.acceptorChannel + ", CFP = ch" + S.donorChannel + ")";
            return true;
        }
        ImagePlus b = WindowManager.getImage(ids[idxB]);
        if (a == b) {
            IJ.error(TITLE, "Please select different images for FRET and CFP.");
            return false;
        }
        if (a.getNChannels() > 1 || b.getNChannels() > 1) {
            IJ.error(TITLE, "A selected image has several channels.\n"
                          + "Use \"Single multi-channel stack\" as the ratio input instead.");
            return false;
        }
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()
                || a.getStackSize() != b.getStackSize()) {
            IJ.error(TITLE, "FRET and CFP must have the same width, height and number of slices.");
            return false;
        }
        srcA = a;
        srcB = b;
        roiSource = a;
        inputDescription = "FRET = " + a.getTitle() + ", CFP = " + b.getTitle();
        return true;
    }

    /**
     * One channel of a hyperstack as a single-channel image that shares the pixel arrays
     * (no copy, and unlike Duplicator it is never cropped to an ROI on the source).
     */
    static ImagePlus channelView(ImagePlus imp, int channel) {
        ImageStack src = imp.getStack();
        int nz = imp.getNSlices(), nt = imp.getNFrames();
        ImageStack out = new ImageStack(imp.getWidth(), imp.getHeight());
        for (int t = 1; t <= nt; t++) {
            for (int z = 1; z <= nz; z++) {
                int idx = imp.getStackIndex(channel, z, t);
                out.addSlice(src.getSliceLabel(idx), src.getProcessor(idx));
            }
        }
        ImagePlus v = new ImagePlus(imp.getTitle() + "-C" + channel, out);
        v.setDimensions(1, nz, nt);
        v.setCalibration(imp.getCalibration().copy());
        return v;
    }

    private void resolveTimepoints() {
        int n = srcA.getStackSize();
        nZ = srcA.getNSlices();
        nT = srcA.getNFrames();
        if (nZ * nT != n) {
            nZ = 1;
            nT = n;
        }
        zAsTime = false;
        if (nT == 1 && nZ > 1) {
            // Plain stack without a T axis (e.g. a time-lapse saved as slices):
            // treat each slice as a timepoint, as earlier versions did.
            zAsTime = true;
            nT = nZ;
            nZ = 1;
        }
    }

    private void clampFrameRanges() {
        if (S.isNormalized()) {
            int[] b = clampRange(S.baselineFirst, S.baselineLast, "Baseline");
            S.baselineFirst = b[0];
            S.baselineLast = b[1];
        }
        if (S.usesHistogramMatching()) {
            int[] r = clampRange(S.referenceFirst, S.referenceLast, "Reference");
            S.referenceFirst = r[0];
            S.referenceLast = r[1];
        }
    }

    private int[] clampRange(int first, int last, String name) {
        int f = Math.max(1, Math.min(first, nT));
        int l = Math.max(f, Math.min(last, nT));
        if (f != first || l != last) {
            IJ.log("Note: " + name + " timepoints " + first + "-" + last + " adjusted to " + f + "-" + l
                 + " (data has " + nT + " timepoint(s)).");
        }
        return new int[] { f, l };
    }

    private int clampedTestTimepoint() {
        return Math.max(1, Math.min(S.testTimepoint, nT));
    }

    // ==================================================================
    // ROIs
    // ==================================================================

    private static Roi areaRoi(ImagePlus imp) {
        Roi r = imp.getRoi();
        return (r != null && r.isArea()) ? (Roi) r.clone() : null;
    }

    private static Roi promptRoi(ImagePlus src, String purpose, String message, Roi preset) {
        if (src.getWindow() != null) src.getWindow().toFront();
        else src.show();
        if (preset != null) src.setRoi((Roi) preset.clone());
        WaitForUserDialog d = new WaitForUserDialog("IMD - ROI for " + purpose,
            message + "\n \nImage: " + src.getTitle() + "\nThen click OK.");
        d.show();
        if (d.escPressed()) return null;
        Roi r = areaRoi(src);
        if (r == null) IJ.error(TITLE, "No area ROI was provided for " + purpose + ".");
        return r;
    }

    static byte[] roiMask(Roi roi, int w, int h) {
        ByteProcessor m = new ByteProcessor(w, h);
        m.setValue(255);
        m.fill(roi);
        return (byte[]) m.getPixels();
    }

    // ==================================================================
    // Processing
    // ==================================================================

    private ImagePlus process(byte[][] lut, Roi baselineRoi, Roi matchRoi) {
        final int w = srcA.getWidth(), h = srcA.getHeight();

        IJ.log("\n=== IMD v" + VERSION + " ===");
        IJ.log("Display: " + S.display + "   Input: " + inputDescription);
        IJ.log("Timepoints: " + nT + (nZ > 1 ? ", z-slices: " + nZ : ""));

        // ---- Which timepoints are needed ----
        int[] renderT = S.testMode ? new int[] { clampedTestTimepoint() } : range(1, nT);
        TreeSet<Integer> needSet = new TreeSet<>();
        for (int t : renderT) needSet.add(t);
        if (S.usesRoiBaseline()) for (int t = S.baselineFirst; t <= S.baselineLast; t++) needSet.add(t);
        if (S.usesHistogramMatching()) for (int t = S.referenceFirst; t <= S.referenceLast; t++) needSet.add(t);
        int[] needed = toArray(needSet);
        final int[] pos = new int[nT + 1]; // timepoint -> index in the working stacks
        java.util.Arrays.fill(pos, -1);
        for (int i = 0; i < needed.length; i++) pos[needed[i]] = i;

        // ---- Working copies (only the needed timepoints), background-subtracted ----
        ImagePlus workA = workingCopy(srcA, needed, "IMD-work-A");
        ImagePlus workB = srcB != null ? workingCopy(srcB, needed, "IMD-work-B") : null;
        if (S.subtractBG) {
            IJ.log("Background: " + S.bgMethod + " (radius=" + S.bgRadius + ", smoothing=" + S.bgSmoothing + ")");
            IJ.showStatus("IMD: subtracting background...");
            BackgroundSubtraction.subtract(workA, S.bgMethod, S.bgRadius, S.bgSmoothing);
            if (workB != null) BackgroundSubtraction.subtract(workB, S.bgMethod, S.bgRadius, S.bgSmoothing);
        } else {
            IJ.log("Background: not subtracted");
        }
        final ImageStack stA = workA.getStack();
        final ImageStack stB = workB != null ? workB.getStack() : null;

        // ---- Baseline (R0 / F0) ----
        double baseline = 1.0;
        if (S.isNormalized()) {
            baseline = S.usesRoiBaseline()
                ? measureBaselineFromRoi(stA, stB, pos, roiMask(baselineRoi, w, h))
                : fixedBaseline();
            if (!(baseline > 0) || Double.isInfinite(baseline)) {
                throw new IllegalStateException("Could not obtain a valid " + (S.isDFF0() ? "F0" : "R0")
                    + " (value = " + IJ.d2s(baseline, 5) + "). Nothing was rendered.");
            }
            IJ.log((S.isDFF0() ? "F0" : "R0") + " = " + IJ.d2s(baseline, 5));
        }

        final ImdRenderer renderer = new ImdRenderer(S.kind(), S.colourMin(), S.colourMax(),
            S.intensityMin, S.intensityMax, baseline, S.isDFF0() ? 0 : S.minDenominator,
            S.brightnessSourceCode(), lut);
        IJ.log("Colour range: " + S.colourMin() + " to " + S.colourMax() + "   LUT: " + S.lut);
        IJ.log("Intensity range: " + S.intensityMin + " to " + S.intensityMax
             + (S.isDFF0() ? "" : "   Brightness source: " + S.brightnessSource));
        if (!S.isDFF0() && S.minDenominator <= 0 && renderer.brightnessSource() != ImdRenderer.SRC_CFP) {
            IJ.log("Hint: with brightness from FRET/average, pixels with very low CFP can show the maximum\n"
                 + "colour. Set 'Donor threshold' to about the background noise level of CFP.");
        }

        // ---- Histogram matching: reference distribution ----
        final byte[] region = S.usesRoiMatching() ? roiMask(matchRoi, w, h) : null;
        final double[] refQ;
        final double histLo, histHi;
        if (S.usesHistogramMatching()) {
            if (region != null && countNonZero(region) == 0) {
                throw new IllegalStateException("The histogram-matching ROI contains no pixels.");
            }
            TreeSet<Integer> scan = new TreeSet<>();
            for (int t : renderT) scan.add(t);
            for (int t = S.referenceFirst; t <= S.referenceLast; t++) scan.add(t);
            double[] mm = brightnessRange(stA, stB, pos, toArray(scan), region, renderer.brightnessSource());
            histLo = mm[0];
            histHi = mm[1];
            HistogramMatcher.Histogram ref = new HistogramMatcher.Histogram(histLo, histHi);
            for (int t = S.referenceFirst; t <= S.referenceLast; t++) {
                for (int z = 1; z <= nZ; z++) {
                    float[][] ab = slicePair(stA, stB, pos, t, z);
                    ref.add(ImdRenderer.brightness(ab[0], ab[1], renderer.brightnessSource()), region);
                }
            }
            refQ = ref.quantiles(HistogramMatcher.N_QUANTILES);
            if (refQ == null) throw new IllegalStateException("The reference timepoints contain no valid pixels.");
            IJ.log(S.brightnessNorm + ": region = " + S.matchRegion + ", reference timepoints "
                 + S.referenceFirst + "-" + S.referenceLast
                 + " (reference median = " + IJ.d2s(refQ[refQ.length / 2], 1)
                 + ", 99th pct = " + IJ.d2s(refQ[(int) Math.round(0.99 * (refQ.length - 1))], 1) + ")");
        } else {
            refQ = null;
            histLo = histHi = 0;
        }

        // ---- Render ----
        final int nRender = renderT.length;
        final int[][][] rgb = new int[nRender][][];
        final boolean gainOnly = S.usesGainOnly();
        final double[] gains = new double[nRender];
        final AtomicInteger done = new AtomicInteger();
        List<Callable<Void>> tasks = new ArrayList<>();
        for (int k = 0; k < nRender; k++) {
            final int ki = k, t = renderT[k];
            tasks.add(() -> {
                int[][] out = new int[nZ][];
                float[][][] ab = new float[nZ][][];
                float[][] bright = new float[nZ][];
                for (int z = 1; z <= nZ; z++) {
                    ab[z - 1] = slicePair(stA, stB, pos, t, z);
                    bright[z - 1] = ImdRenderer.brightness(ab[z - 1][0], ab[z - 1][1], renderer.brightnessSource());
                }
                if (refQ != null) {
                    HistogramMatcher.Histogram hs = new HistogramMatcher.Histogram(histLo, histHi);
                    for (int z = 0; z < nZ; z++) hs.add(bright[z], region);
                    double[] srcQ = hs.quantiles(HistogramMatcher.N_QUANTILES);
                    HistogramMatcher.Mapping map = gainOnly
                        ? HistogramMatcher.gainFromQuantiles(srcQ, refQ)
                        : HistogramMatcher.Mapping.fromQuantiles(srcQ, refQ);
                    gains[ki] = map.gainValue();
                    for (int z = 0; z < nZ; z++) map.applyInPlace(bright[z]);
                }
                for (int z = 0; z < nZ; z++) out[z] = renderer.render(ab[z][0], ab[z][1], bright[z]);
                rgb[ki] = out;
                int d = done.incrementAndGet();
                IJ.showProgress(d, nRender);
                IJ.showStatus("IMD: " + d + "/" + nRender);
                return null;
            });
        }
        runTasks(tasks, S.multiThread && nRender > 1);
        if (gainOnly) {
            double gMin = Double.POSITIVE_INFINITY, gMax = 0;
            for (double g : gains) { gMin = Math.min(gMin, g); gMax = Math.max(gMax, g); }
            IJ.log("Brightness gain per timepoint: " + IJ.d2s(gMin, 3) + " to " + IJ.d2s(gMax, 3));
        }

        workA.flush();
        if (workB != null) workB.flush();

        // ---- Output ----
        ImageStack out = new ImageStack(w, h);
        for (int k = 0; k < nRender; k++) {
            for (int z = 0; z < nZ; z++) out.addSlice(null, new ColorProcessor(w, h, rgb[k][z]));
        }
        ImagePlus result = new ImagePlus(outputTitle(), out);
        if (zAsTime) result.setDimensions(1, nRender, 1);
        else result.setDimensions(1, nZ, nRender);
        if (result.getNSlices() > 1 && result.getNFrames() > 1) result.setOpenAsHyperStack(true);
        result.setCalibration(srcA.getCalibration().copy());
        result.setProperty("Info", info(baseline));
        return result;
    }

    // ---- Working data ----

    /** Copies the slices of the given timepoints (all z) into a new, independent image. */
    private ImagePlus workingCopy(ImagePlus src, int[] timepoints, String title) {
        ImageStack s = src.getStack();
        ImageStack ws = new ImageStack(src.getWidth(), src.getHeight());
        for (int t : timepoints) {
            for (int z = 1; z <= nZ; z++) {
                ws.addSlice(null, s.getProcessor(stackIndex(t, z)).duplicate());
            }
        }
        ImagePlus imp = new ImagePlus(title, ws);
        imp.setCalibration(src.getCalibration().copy());
        return imp;
    }

    private int stackIndex(int t, int z) {
        return (t - 1) * nZ + z;
    }

    /** Float pixels {A, B} of working slice (t, z); B is null in dF/F0. */
    private float[][] slicePair(ImageStack stA, ImageStack stB, int[] pos, int t, int z) {
        int n = pos[t] * nZ + z;
        float[] a = toFloat(stA.getPixels(n));
        float[] b = stB != null ? toFloat(stB.getPixels(n)) : null;
        return new float[][] { a, b };
    }

    static float[] toFloat(Object pixels) {
        if (pixels instanceof float[]) return ((float[]) pixels).clone();
        if (pixels instanceof short[]) {
            short[] p = (short[]) pixels;
            float[] f = new float[p.length];
            for (int i = 0; i < p.length; i++) f[i] = p[i] & 0xffff;
            return f;
        }
        if (pixels instanceof byte[]) {
            byte[] p = (byte[]) pixels;
            float[] f = new float[p.length];
            for (int i = 0; i < p.length; i++) f[i] = p[i] & 0xff;
            return f;
        }
        throw new IllegalStateException("RGB or unsupported image type. IMD needs 8-, 16- or 32-bit grayscale images.");
    }

    // ---- Baselines ----

    /**
     * dR/R0: per-timepoint ratio of ROI sums (= ratio of ROI means) on background-subtracted
     * data, averaged over the baseline timepoints. dF/F0: ROI mean, averaged.
     */
    private double measureBaselineFromRoi(ImageStack stA, ImageStack stB, int[] pos, byte[] mask) {
        double acc = 0;
        int count = 0;
        for (int t = S.baselineFirst; t <= S.baselineLast; t++) {
            double sumA = 0, sumB = 0;
            long n = 0;
            for (int z = 1; z <= nZ; z++) {
                float[][] ab = slicePair(stA, stB, pos, t, z);
                for (int i = 0; i < mask.length; i++) {
                    if (mask[i] == 0) continue;
                    sumA += ab[0][i];
                    if (ab[1] != null) sumB += ab[1][i];
                    n++;
                }
            }
            if (n == 0) continue;
            if (S.isDFF0()) {
                acc += sumA / n;
                count++;
            } else if (sumB > 0) {
                acc += sumA / sumB;
                count++;
            }
        }
        double v = count > 0 ? acc / count : Double.NaN;
        IJ.log("Baseline from ROI over timepoints " + S.baselineFirst + "-" + S.baselineLast
             + (S.subtractBG ? " (background-subtracted)" : ""));
        return v;
    }

    /**
     * Fixed baseline: raw FRET0/CFP0 (or F0) minus a scalar background, the mean of the
     * SBP "Create background" image over the baseline timepoints.
     */
    private double fixedBaseline() {
        if (S.isDFF0()) {
            double bg = S.subtractBG ? scalarBackground(srcA) : 0;
            IJ.log("F_bg = " + IJ.d2s(bg, 3));
            return S.f0 - bg;
        }
        double fretBg = S.subtractBG ? scalarBackground(srcA) : 0;
        double cfpBg = S.subtractBG ? scalarBackground(srcB) : 0;
        IJ.log("FRET_bg = " + IJ.d2s(fretBg, 3) + "   CFP_bg = " + IJ.d2s(cfpBg, 3));
        double cfp = S.cfp0 - cfpBg, fret = S.fret0 - fretBg;
        if (!(cfp > 0)) {
            throw new IllegalStateException("CFP0 - CFP_bg must be > 0 (CFP0 = " + S.cfp0
                + ", CFP_bg = " + IJ.d2s(cfpBg, 2) + ").");
        }
        if (!(fret > 0)) IJ.log("Warning: FRET0 - FRET_bg <= 0; R0 will be non-positive.");
        return fret / cfp;
    }

    private double scalarBackground(ImagePlus src) {
        ImagePlus tmp = workingCopy(src, range(S.baselineFirst, S.baselineLast), "IMD-bg");
        BackgroundSubtraction.createBackground(tmp, S.bgMethod, S.bgRadius, S.bgSmoothing);
        ImageStack st = tmp.getStack();
        double sum = 0;
        long count = 0;
        for (int i = 1; i <= st.getSize(); i++) {
            float[] p = toFloat(st.getPixels(i));
            for (float v : p) sum += v;
            count += p.length;
        }
        tmp.flush();
        return count > 0 ? sum / count : 0;
    }

    // ---- Histogram matching helpers ----

    private double[] brightnessRange(ImageStack stA, ImageStack stB, int[] pos, int[] timepoints,
                                     byte[] region, int source) {
        double lo = Double.POSITIVE_INFINITY, hi = Double.NEGATIVE_INFINITY;
        for (int t : timepoints) {
            for (int z = 1; z <= nZ; z++) {
                float[][] ab = slicePair(stA, stB, pos, t, z);
                float[] br = ImdRenderer.brightness(ab[0], ab[1], source);
                for (int i = 0; i < br.length; i++) {
                    if (region != null && region[i] == 0) continue;
                    float v = br[i];
                    if (v != v) continue;
                    if (v < lo) lo = v;
                    if (v > hi) hi = v;
                }
            }
        }
        if (lo > hi) { lo = 0; hi = 1; }
        if (hi == lo) hi = lo + 1;
        return new double[] { lo, hi };
    }

    private static int countNonZero(byte[] m) {
        int n = 0;
        for (byte b : m) if (b != 0) n++;
        return n;
    }

    // ---- Threads ----

    private static void runTasks(List<Callable<Void>> tasks, boolean parallel) {
        if (!parallel) {
            try {
                for (Callable<Void> c : tasks) c.call();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException("Rendering failed: " + e, e);
            }
            return;
        }
        int nThreads = Math.max(1, Math.min(Runtime.getRuntime().availableProcessors(), tasks.size()));
        ExecutorService ex = Executors.newFixedThreadPool(nThreads);
        try {
            List<Future<Void>> fs = ex.invokeAll(tasks);
            for (Future<Void> f : fs) f.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Rendering was interrupted.");
        } catch (ExecutionException e) {
            Throwable c = e.getCause();
            if (c instanceof RuntimeException) throw (RuntimeException) c;
            throw new IllegalStateException("Rendering failed: " + c, c);
        } finally {
            ex.shutdownNow();
        }
    }

    // ---- Output metadata ----

    private String outputTitle() {
        String t;
        if (S.isRatioDisplay()) {
            t = "IMD-Rmax" + S.ratioMax + "-Rmin" + S.ratioMin
              + "-Dmax" + (long) S.intensityMax + "-Dmin" + (long) S.intensityMin + "-" + S.lut;
        } else {
            t = "NIMD-" + (S.isDFF0() ? "dFF0" : "dRR0") + "-max" + S.deltaMax + "-min" + S.deltaMin + "-" + S.lut;
        }
        if (S.usesHistogramMatching()) t += S.usesGainOnly() ? "-GAIN" : "-HM";
        if (S.testMode) t += "-test-t" + clampedTestTimepoint();
        return t;
    }

    private String info(double baseline) {
        StringBuilder sb = new StringBuilder();
        sb.append("IMD version: ").append(VERSION).append('\n');
        sb.append("Display: ").append(S.display).append('\n');
        sb.append("Input: ").append(inputDescription).append('\n');
        if (S.isNormalized()) {
            sb.append("Baseline: ").append(S.baselineSource).append(", timepoints ")
              .append(S.baselineFirst).append('-').append(S.baselineLast).append('\n');
            sb.append(S.isDFF0() ? "F0: " : "R0: ").append(baseline).append('\n');
        }
        sb.append("Colour range: ").append(S.colourMin()).append(" to ").append(S.colourMax()).append('\n');
        sb.append("LUT: ").append(S.lut).append('\n');
        if (!S.isDFF0()) {
            sb.append("Brightness source: ").append(S.brightnessSource).append('\n');
            sb.append("Donor threshold: ").append(S.minDenominator).append('\n');
        }
        sb.append("Intensity range: ").append(S.intensityMin).append(" to ").append(S.intensityMax).append('\n');
        sb.append("Background subtraction: ").append(S.subtractBG
            ? S.bgMethod + ", radius " + S.bgRadius + ", smoothing " + S.bgSmoothing : "none").append('\n');
        sb.append("Brightness normalization: ").append(S.brightnessNorm);
        if (S.usesHistogramMatching()) {
            sb.append(" (").append(S.matchRegion).append(", reference timepoints ")
              .append(S.referenceFirst).append('-').append(S.referenceLast).append(')');
        }
        sb.append('\n');
        if (S.testMode) sb.append("Test mode: timepoint ").append(clampedTestTimepoint()).append('\n');
        return sb.toString();
    }

    // ---- Small utilities ----

    private static int[] range(int first, int last) {
        int[] r = new int[Math.max(0, last - first + 1)];
        for (int i = 0; i < r.length; i++) r[i] = first + i;
        return r;
    }

    private static int[] toArray(TreeSet<Integer> set) {
        int[] a = new int[set.size()];
        int i = 0;
        for (int v : set) a[i++] = v;
        return a;
    }

    private static boolean contains(String[] arr, String v) {
        for (String s : arr) if (s.equals(v)) return true;
        return false;
    }
}
