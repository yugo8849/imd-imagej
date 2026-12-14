package com.fret.imd;

/**
 * Per-pixel IMD compositing: colour from the ratio (or its relative change), brightness
 * from a background-subtracted intensity, optionally histogram-matched.
 *
 * <pre>
 *   RATIO : value = FRET / CFP
 *   DRR0  : value = (FRET / CFP) / R0 - 1
 *   DFF0  : value = F / F0 - 1
 *   colour     = LUT[ (value - cMin) / (cMax - cMin) ]
 *   brightness = map( source ),  source = CFP | FRET | (CFP+FRET)/2 | F
 *   pixel      = colour * clamp((brightness - iMin) / (iMax - iMin), 0, 1)
 * </pre>
 *
 * In the ratio modes a pixel is invalid (rendered black) when the donor is not above
 * {@code minDenominator} (and always when it is &lt;= 0). Previously a near-zero donor
 * produced a huge ratio that showed up in the maximum colour wherever the brightness
 * source was FRET or the average.
 */
final class ImdRenderer {

    enum Kind { RATIO, DRR0, DFF0 }

    static final int SRC_CFP = 0, SRC_FRET = 1, SRC_AVG = 2;

    private final Kind kind;
    private final float cMin, cRange, iMin, iRange;
    private final float baseline;      // R0 (DRR0) or F0 (DFF0); unused for RATIO
    private final float minDenominator;
    private final int brightnessSource;
    private final byte[] reds, greens, blues;

    ImdRenderer(Kind kind, double cMin, double cMax, double iMin, double iMax,
                double baseline, double minDenominator, int brightnessSource, byte[][] lut) {
        if (!(cMax > cMin)) throw new IllegalArgumentException("Colour max must be > min");
        if (!(iMax > iMin)) throw new IllegalArgumentException("Intensity max must be > min");
        this.kind = kind;
        this.cMin = (float) cMin;
        this.cRange = (float) (cMax - cMin);
        this.iMin = (float) iMin;
        this.iRange = (float) (iMax - iMin);
        this.baseline = (float) baseline;
        this.minDenominator = (float) Math.max(0, minDenominator);
        this.brightnessSource = kind == Kind.DFF0 ? SRC_FRET : brightnessSource;
        this.reds = lut[0];
        this.greens = lut[1];
        this.blues = lut[2];
    }

    /**
     * Brightness source values for one slice (before histogram matching).
     * a = FRET (or F), b = CFP (null in DFF0).
     */
    static float[] brightness(float[] a, float[] b, int source) {
        int n = a.length;
        float[] out = new float[n];
        if (b == null || source == SRC_FRET) {
            System.arraycopy(a, 0, out, 0, n);
        } else if (source == SRC_CFP) {
            System.arraycopy(b, 0, out, 0, n);
        } else {
            for (int i = 0; i < n; i++) out[i] = 0.5f * (a[i] + b[i]);
        }
        return out;
    }

    int brightnessSource() {
        return brightnessSource;
    }

    /**
     * Renders one slice to packed RGB.
     *
     * @param a      FRET (ratio modes) or F (DFF0), background-subtracted
     * @param b      CFP (ratio modes) or null (DFF0), background-subtracted
     * @param bright brightness values (already histogram-matched if requested); if null,
     *               computed from a/b with the configured source
     */
    int[] render(float[] a, float[] b, float[] bright) {
        final int n = a.length;
        if (bright == null) bright = brightness(a, b, brightnessSource);
        final int[] rgb = new int[n];
        final byte[] R = reds, G = greens, B = blues;
        final boolean ratioKind = kind != Kind.DFF0;
        final boolean relative = kind != Kind.RATIO;
        final float base = baseline, minDen = minDenominator;
        final float cm = cMin, cr = cRange, im = iMin, ir = iRange;

        for (int i = 0; i < n; i++) {
            float value;
            if (ratioKind) {
                float cfp = b[i];
                if (!(cfp > 0) || cfp <= minDen) continue; // invalid -> black
                value = a[i] / cfp;
                if (relative) value = value / base - 1f;
            } else {
                value = a[i] / base - 1f;
            }
            if (value != value || Float.isInfinite(value)) continue; // invalid -> black

            float mask = (bright[i] - im) / ir;
            if (!(mask > 0)) continue;   // also catches NaN
            if (mask > 1) mask = 1;

            float norm = (value - cm) / cr;
            int idx = (int) (norm * 256f);
            if (idx < 0) idx = 0;
            else if (idx > 255) idx = 255;

            int r = (int) ((R[idx] & 0xff) * mask + 0.5f);
            int g = (int) ((G[idx] & 0xff) * mask + 0.5f);
            int bl = (int) ((B[idx] & 0xff) * mask + 0.5f);
            rgb[i] = (r << 16) | (g << 8) | bl;
        }
        return rgb;
    }
}
