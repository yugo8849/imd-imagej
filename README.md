# Intensity Modulated Display (IMD) for ImageJ/Fiji

An ImageJ/Fiji plugin that turns FRET, ratiometric or single-channel time-lapse data into
**intensity-modulated displays**: the colour encodes the ratio (or its relative change),
the brightness encodes the background-subtracted signal.

Since v3.0 this plugin also contains the former **Normalized IMD** plugin (dR/R0, dF/F0).

## Documentation / ドキュメント

| | English | 日本語 |
|---|---|---|
| Quick start (1 page) | [QUICKSTART_en.md](docs/QUICKSTART_en.md) | [QUICKSTART_ja.md](docs/QUICKSTART_ja.md) |
| Full manual | [MANUAL_en.md](docs/MANUAL_en.md) | [MANUAL_ja.md](docs/MANUAL_ja.md) |

## Display modes

| Display | Colour | Brightness |
|---|---|---|
| **Ratio (R = FRET/CFP)** | `R = FRET / CFP` | CFP, FRET or (CFP+FRET)/2 |
| **dR/R0** | `R / R0 - 1` | CFP, FRET or (CFP+FRET)/2 |
| **dF/F0** | `F / F0 - 1` | F |

All intensities are background-subtracted first when *Subtract background* is checked.
`R0` / `F0` come from an ROI over pre-stimulus timepoints (recommended) or from fixed values.

## Brightness normalization (new in v3.0)

Sensors whose brightness changes strongly on stimulation are hard to show with IMD: before
the stimulus the cells are too dark, afterwards they saturate. *Brightness normalization*
keeps the brightness stable over time. **It only changes the brightness; the colour (ratio,
dR/R0, dF/F0) is never modified.**

| Method | What it does | Use when |
|---|---|---|
| **Histogram matching** | For every timepoint, the brightness distribution inside the matching region is mapped onto the distribution of the reference timepoints (quantile mapping). | The field of view is stable (same cells, similar cell area over time). |
| **Gain only (match 99th percentile)** | Every timepoint is multiplied by one factor so that its 99th percentile matches the reference. Brightness stays linear within a frame. | Cells move, divide or spread so that the fraction of the image covered by cells changes; or when you want to state that brightness is only rescaled. |

* **Match region**: *Whole image*, or *ROI* (the transform is computed from the ROI and
  applied to the whole frame; values outside the ROI's range are extrapolated with the
  gain at the end of the curve).
* **Reference timepoints**: e.g. the pre-stimulus frames, or `1` to the last frame to use
  all of them. *Intensity max/min* are then in units of the reference timepoints.
* A z-stack at one timepoint is normalized as one volume (one transform per timepoint).

Limitation of histogram matching: it assumes the composition of the matching region is
stable. If the cell-covered fraction grows (e.g. from 20% to 40% of the image), pixels of
unchanged cells are pushed toward background. Use an ROI over the cells of interest or
*Gain only* in that case.

## Requirements

- ImageJ 1.53c or later, or Fiji
- [Subtract Background Plus](https://github.com/yugo8849/subtract-background-plus) — only
  when *Subtract background* is used. If it is missing, the plugin now stops with an error
  instead of silently skipping the background subtraction.

## Installation

1. Download the latest `Intensity_Modulated_Display-x.y.z.jar` from [Releases](../../releases).
2. Copy it to the `plugins/` folder of ImageJ/Fiji.
3. Install [Subtract Background Plus](https://github.com/yugo8849/subtract-background-plus)
   in the same folder if you subtract background.
4. **If you used the stand-alone Normalized IMD plugin, delete `Normalized_IMD*.jar`** —
   its menu entry is now provided by this plugin.
5. Restart ImageJ/Fiji.

Menu entries (both run this plugin):

- **Plugins > FRET > Intensity Modulated Display**
- **Plugins > FRET > Normalized IMD (dR/R0, dF/F0)** — same plugin, opens with dR/R0 selected

## Quick start

1. Open the data: two images (FRET, CFP), one multi-channel stack, or (dF/F0) one image.
2. Run **Plugins > FRET > Intensity Modulated Display**.
3. First dialog: *Display*, *Ratio input*, *Baseline (R0/F0)*, *Brightness normalization*,
   *Match region*.
4. Second dialog: images/channels, background, colour range, LUT, brightness range, reference
   timepoints.
5. For an ROI baseline or ROI matching, draw an area ROI on the input image before running, or
   when prompted. With both ROI options and no ROI drawn beforehand, you are asked twice; the
   second prompt starts from the first ROI so you can just click OK to reuse it.
6. Use **Test mode** with a **Test timepoint** (e.g. a post-stimulus frame) to tune the
   ranges quickly. Baseline and reference timepoints are still used in test mode, so the
   test frame looks exactly like the same frame in the full run.

## Parameters

### Input
- **FRET image / CFP image** (two images), or **Multi-channel image** with **Acceptor/Donor channel**
- **Image (F)** and **F channel** (dF/F0; the channel is used only for multi-channel images)

### Baseline (dR/R0, dF/F0)
- **ROI (pre-stimulus mean)**: per-timepoint ratio of ROI means (dR/R0) or ROI mean (dF/F0) on
  the background-subtracted data, averaged over the baseline timepoints.
- **Fixed value**: raw `FRET0`/`CFP0` or `F0` (ROI means measured *before* background
  subtraction). A scalar background — the mean of the Subtract Background Plus "Create
  background" image over the baseline timepoints — is subtracted.

### Background
- **Subtract background**, **BG method** (Sliding paraboloid / Rolling ball / Morphological
  opening), **BG radius**, **BG smoothing sigma** — passed to Subtract Background Plus and
  applied to all slices.

### Colour
- **Ratio max/min** (Ratio) or **Delta max/min** (dR/R0, dF/F0)
- **LUT**: any LUT in *Image > Lookup Tables* (built-in and the `luts/` folder)

### Brightness
- **Brightness source** (ratio modes): CFP, FRET, or their average
- **Intensity max/min**: brightness display range
- **Donor threshold** (ratio modes): pixels whose background-subtracted CFP is not above this
  value are drawn black. Pixels with CFP ≤ 0 are always black. When the brightness source is
  FRET or the average, set this to about the CFP background noise level; otherwise dim-CFP
  pixels can show the maximum colour.
- **Reference first/last timepoint** (with brightness normalization)

### Options
- **Test mode** / **Test timepoint**, **Multi-threaded processing**, **Save parameters**

## Output

An RGB image (hyperstack dimensions Z/T are preserved):

- Ratio: `IMD-Rmax<x>-Rmin<y>-Dmax<z>-Dmin<w>-<LUT>`
- dR/R0, dF/F0: `NIMD-dRR0-max<x>-min<y>-<LUT>` / `NIMD-dFF0-...`
- suffix `-HM` (histogram matching) or `-GAIN` (gain only), and `-test-t<n>` in test mode

All parameters (including R0/F0 and the normalization settings) are stored in the image's
Info (*Image > Show Info...*).

## Parameter storage

Settings are stored per user in ImageJ's preferences (`IJ_Prefs.txt`, keys `imd.*`). The
old `IMD_parameters.txt` / `NIMD_parameters.txt` in the ImageJ folder are imported once.

## Macro recording

The plugin is fully recordable (*Plugins > Macros > Record...*). Example:

```
run("Intensity Modulated Display",
    "display=[Ratio (R = FRET/CFP)] ratio_input=[Two separate images] baseline=[ROI (pre-stimulus mean)] "
  + "brightness=[Histogram matching] match=[Whole image] fret=FRET cfp=CFP subtract "
  + "bg_method=[Sliding paraboloid (separable, fast)] bg_radius=50 bg_smoothing=2 "
  + "ratio_max=2 ratio_min=1 lut=Fire brightness_source=[CFP (Donor)] intensity_max=4000 intensity_min=100 "
  + "donor_threshold=0 reference_first=1 reference_last=5 test_timepoint=1 multi-threaded save");
```

Macros recorded with v2.x or with Normalized IMD 1.x must be re-recorded (the option keys
changed in v3.0).

## Legacy macro version

`Intensity_Modulated_Display.ijm` is kept for users who want to edit the processing steps. It
is no longer developed and does not include dR/R0, dF/F0 or brightness normalization.

## Scientific background

- The ratio / relative change is pseudocoloured with the selected LUT.
- The brightness is the (optionally normalized) background-subtracted intensity.
- The result shows activity (colour) and localization/expression (brightness) together.

## Building

```bash
mvn clean package        # target/Intensity_Modulated_Display-3.0.0.jar
```

## License

MIT License — see [LICENSE](LICENSE).

## Citation

```
Intensity Modulated Display (IMD) for ImageJ
GitHub: https://github.com/yugo8849/imd-imagej
```

## Acknowledgments

- Based on the original IMD macro concept (Dr. Yohei Kondo)
- Developed with assistance from Claude (Anthropic)
