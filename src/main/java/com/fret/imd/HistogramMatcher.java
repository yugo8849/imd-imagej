package com.fret.imd;

/**
 * Histogram matching (quantile mapping) for the brightness channel.
 *
 * <p>For each timepoint, the empirical distribution of brightness values inside the
 * matching region (whole image or ROI) is mapped onto a reference distribution (the
 * pooled values of the reference timepoints). The mapping is the monotone function
 * {@code y = Q_ref(F_src(x))}, approximated by a piecewise-linear curve through
 * {@link #N_QUANTILES} matched quantiles. Only the brightness (intensity modulation)
 * is transformed; the ratio / relative change that sets the colour is untouched.</p>
 *
 * <p>Values outside the source range of the region (possible in ROI mode, because the
 * mapping is applied to the whole frame) are extrapolated multiplicatively using the
 * gain at the nearest end of the curve, which matches the expected behaviour of an
 * overall brightness change of the sensor.</p>
 *
 * <p>Distributions are accumulated in fixed-bin histograms (O(N) per frame instead of
 * sorting) with linear interpolation inside each bin.</p>
 */
final class HistogramMatcher {

    static final int N_BINS = 65536;
    static final int N_QUANTILES = 1025;

    private HistogramMatcher() {}

    /** Fixed-range histogram with linear interpolation inside bins. */
    static final class Histogram {
        final double lo, hi;
        private final double scale;
        final long[] counts = new long[N_BINS];
        long total;

        Histogram(double lo, double hi) {
            this.lo = lo;
            this.hi = hi;
            this.scale = hi > lo ? N_BINS / (hi - lo) : 0;
        }

        /** Adds values where mask != 0 (all values if mask is null). NaN is ignored. */
        void add(float[] values, byte[] mask) {
            final long[] c = counts;
            final double s = scale, l = lo;
            long n = 0;
            for (int i = 0; i < values.length; i++) {
                if (mask != null && mask[i] == 0) continue;
                float v = values[i];
                if (v != v) continue; // NaN
                int b = s == 0 ? 0 : (int) ((v - l) * s);
                if (b < 0) b = 0;
                else if (b >= N_BINS) b = N_BINS - 1;
                c[b]++;
                n++;
            }
            total += n;
        }

        void add(Histogram other) {
            for (int i = 0; i < N_BINS; i++) counts[i] += other.counts[i];
            total += other.total;
        }

        /** nq evenly spaced quantiles (p = 0 ... 1), or null if the histogram is empty. */
        double[] quantiles(int nq) {
            if (total == 0) return null;
            double[] q = new double[nq];
            double w = (hi - lo) / N_BINS;
            int bin = 0;
            long before = 0; // count in bins < bin
            for (int k = 0; k < nq; k++) {
                double target = (double) k / (nq - 1) * total;
                while (bin < N_BINS - 1 && (counts[bin] == 0 || before + counts[bin] < target)) {
                    before += counts[bin];
                    bin++;
                }
                double frac = counts[bin] > 0 ? (target - before) / counts[bin] : 0;
                if (frac < 0) frac = 0;
                else if (frac > 1) frac = 1;
                q[k] = lo + (bin + frac) * w;
            }
            return q;
        }
    }

    /** Quantile used by the gain-only normalization. */
    static final double GAIN_PERCENTILE = 0.99;

    /**
     * Gain-only normalization: one multiplicative factor per timepoint, chosen so that the
     * {@link #GAIN_PERCENTILE} of the region matches the reference. Unlike full histogram
     * matching it keeps brightness linear within a frame and is insensitive to changes in
     * the fraction of the region covered by cells, as long as cells occupy more than
     * (1 - GAIN_PERCENTILE) of it.
     */
    static Mapping gainFromQuantiles(double[] src, double[] ref) {
        if (src == null || ref == null) return Mapping.identity();
        int k = (int) Math.round(GAIN_PERCENTILE * (src.length - 1));
        if (!(src[k] > 0) || !(ref[k] > 0)) return Mapping.identity();
        return Mapping.gain(ref[k] / src[k]);
    }

    /** Monotone piecewise-linear mapping from source values to reference values. */
    static final class Mapping {
        private final double[] x, y;
        private final boolean identity;
        private final double gain; // > 0: pure gain mapping

        private Mapping(double[] x, double[] y, boolean identity) {
            this(x, y, identity, 0);
        }

        private Mapping(double[] x, double[] y, boolean identity, double gain) {
            this.x = x;
            this.y = y;
            this.identity = identity;
            this.gain = gain;
        }

        static Mapping identity() {
            return new Mapping(null, null, true);
        }

        static Mapping gain(double g) {
            return new Mapping(null, null, false, g);
        }

        /** Gain of a gain-only mapping (1 for identity, NaN for a full histogram mapping). */
        double gainValue() {
            if (identity) return 1;
            return gain > 0 ? gain : Double.NaN;
        }

        /**
         * Builds the mapping from matched quantiles. Runs of equal source quantiles
         * (ties, e.g. many pixels at exactly 0) are merged and mapped to the mean of the
         * corresponding reference quantiles, keeping the curve a function.
         */
        static Mapping fromQuantiles(double[] src, double[] ref) {
            if (src == null || ref == null || src.length != ref.length || src.length < 2) {
                return identity();
            }
            int n = src.length;
            double range = Math.abs(src[n - 1] - src[0]);
            double eps = 1e-9 * Math.max(1.0, range);
            double[] xs = new double[n], ys = new double[n];
            int m = 0;
            int i = 0;
            while (i < n) {
                int j = i;
                double sumY = 0;
                while (j < n && src[j] - src[i] <= eps) {
                    sumY += ref[j];
                    j++;
                }
                xs[m] = src[i];
                ys[m] = sumY / (j - i);
                m++;
                i = j;
            }
            if (m < 2) return identity();
            // Guard against tiny non-monotonicities from floating point
            for (int k = 1; k < m; k++) if (ys[k] < ys[k - 1]) ys[k] = ys[k - 1];
            double[] x = new double[m], y = new double[m];
            System.arraycopy(xs, 0, x, 0, m);
            System.arraycopy(ys, 0, y, 0, m);
            return new Mapping(x, y, false);
        }

        boolean isIdentity() {
            return identity;
        }

        float apply(float v) {
            if (identity || v != v) return v;
            if (gain > 0) return (float) (v * gain);
            int last = x.length - 1;
            if (v <= x[0]) return (float) extrapolate(v, x[0], y[0]);
            if (v >= x[last]) return (float) extrapolate(v, x[last], y[last]);
            int lo = 0, hi = last;
            while (hi - lo > 1) {
                int mid = (lo + hi) >>> 1;
                if (x[mid] <= v) lo = mid;
                else hi = mid;
            }
            double t = (v - x[lo]) / (x[hi] - x[lo]);
            return (float) (y[lo] + t * (y[hi] - y[lo]));
        }

        void applyInPlace(float[] values) {
            if (identity) return;
            for (int i = 0; i < values.length; i++) values[i] = apply(values[i]);
        }

        private static double extrapolate(double v, double xe, double ye) {
            if (xe > 0 && ye > 0) return v * (ye / xe); // constant gain
            return ye + (v - xe);                       // constant offset
        }
    }
}
