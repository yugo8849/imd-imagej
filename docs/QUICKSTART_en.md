# IMD v3.0 — Quick Start

[日本語](QUICKSTART_ja.md) · [Full manual](MANUAL_en.md)

IMD shows a ratio (or dR/R0, dF/F0) as **colour** and the fluorescence intensity as **brightness**.

## Install (once)

1. Copy `Intensity_Modulated_Display-3.0.0.jar` into `Fiji.app/plugins/`.
2. Also copy [Subtract Background Plus](https://github.com/yugo8849/subtract-background-plus) (needed for background subtraction).
3. Delete old `Intensity_Modulated_Display-2.*.jar` and `Normalized_IMD*.jar`, then restart Fiji.

## A. FRET/CFP ratio movie

1. Open the FRET and CFP images (or one 2-channel stack). Correct drift first if needed.
2. *Plugins > FRET > Intensity Modulated Display*.
3. Mode dialog: **Display** = `Ratio`, **Ratio input** = two images or multi-channel stack,
   **Brightness normalization** = `None` → OK.
4. Main dialog: choose the images (or channel numbers), tick **Subtract background**
   (radius larger than your largest cell), tick **Test mode**, **Test timepoint** = a
   post-stimulus frame → OK.
5. Adjust and repeat until it looks right:
   - **Intensity min**: raise until the background is black.
   - **Intensity max**: the brightest cells should not be clipped.
   - **Ratio min/max**: the response visible, not saturated.
6. Untick **Test mode** and run. Save with *File > Save As > Tiff…* (all parameters are kept in *Image > Show Info…*).

## B. dR/R0 (or dF/F0)

1. Draw an ROI on the FRET image (or the 2-channel / F image) over cells in the pre-stimulus state.
2. Mode dialog: **Display** = `dR/R0` (or `dF/F0`), **Baseline** = `ROI (pre-stimulus mean)`.
3. Main dialog: **Baseline first/last timepoint** = the pre-stimulus frames; **Delta min/max**,
   e.g. −0.5 to 1. Tune as in A-5, then run.

## C. Sensor brightness changes a lot (dark before, saturated after)

1. Mode dialog: **Brightness normalization** = `Histogram matching` (stable field) or
   `Gain only` (cells move, divide or spread); **Match region** = `Whole image` or `ROI`.
2. Main dialog: **Reference first/last timepoint** = the pre-stimulus frames. Set
   *Intensity min/max* as for a reference frame.
3. Test a pre- and a post-stimulus timepoint, then run.

Only the brightness is normalized, never the colour. After normalization, brightness is
**not comparable between timepoints**, and cells that do not change can look dimmer. Put an
ROI on the cells whose brightness should stay constant.

## Five tips

- **Stray max-colour pixels?** If the brightness comes from FRET or the average, set
  **Donor threshold** to about the CFP noise level.
- **Coloured halos at cell edges?** FRET and CFP are misaligned. Register them before IMD.
- **Low ratios look black?** Your LUT's low end is black (e.g. Fire). Pick another LUT
  (*Image > Color > Display LUTs* shows them all).
- **Measure on the original data**, not on the IMD image.
- **Record a macro** (*Plugins > Macros > Record…*) to process many files the same way.
