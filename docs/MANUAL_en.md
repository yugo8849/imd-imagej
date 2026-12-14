# IMD v3.0 — User Manual

**Intensity Modulated Display for ImageJ/Fiji** · version 3.0.0 · [日本語版](MANUAL_ja.md) · [Quick start](QUICKSTART_en.md)

---

## Contents

1. [What IMD shows](#1-what-imd-shows)
2. [Installation](#2-installation)
3. [Preparing your data](#3-preparing-your-data)
4. [Running IMD: the two dialogs](#4-running-imd-the-two-dialogs)
5. [Display modes and baselines](#5-display-modes-and-baselines)
6. [Background subtraction](#6-background-subtraction)
7. [Colour and brightness](#7-colour-and-brightness)
8. [Brightness normalization over time](#8-brightness-normalization-over-time)
9. [ROIs](#9-rois)
10. [Test mode and a tuning workflow](#10-test-mode-and-a-tuning-workflow)
11. [Output](#11-output)
12. [Macros and batch processing](#12-macros-and-batch-processing)
13. [Settings, and moving from v2 / Normalized IMD](#13-settings-and-moving-from-v2--normalized-imd)
14. [Messages and troubleshooting](#14-messages-and-troubleshooting)
15. [Reporting IMD images in papers](#15-reporting-imd-images-in-papers)
- [Appendix A: Macro option keys](#appendix-a-macro-option-keys)
- [Appendix B: Formulas](#appendix-b-formulas)

---

## 1. What IMD shows

An intensity-modulated display (IMD) shows two quantities in one image:

- **Colour** = the value of interest: the FRET/CFP ratio, its relative change dR/R0, or dF/F0.
  The value is mapped onto a lookup table (LUT) between a minimum and a maximum.
- **Brightness** = the background-subtracted fluorescence intensity, scaled between
  *Intensity min* (black) and *Intensity max* (full brightness).

Each output pixel is the LUT colour multiplied by the brightness factor (0–1). Bright regions
show the activity clearly; dim regions, where the ratio is noisy, fade to black.

![IMD colour key](images/imd_colour_key.png)

*Figure 1. How to read an IMD image (made with the plugin's own renderer, LUT Fire).
Horizontal: ratio. Vertical: brightness.*

> **LUT tip.** With Fire, the low end of the LUT is black, so a low ratio is hard to tell apart
> from a dim pixel (left edge of Figure 1). For IMD, prefer a LUT whose low end is a visible
> colour. Use *Image > Color > Display LUTs* to compare the LUTs installed on your system.

> **IMD images are for display.** The RGB values are not a measurement. Quantify ratios on the
> original (background-subtracted) data, not on the IMD image.

---

## 2. Installation

1. Requirements: **Fiji** or **ImageJ 1.53c or later**.
2. Download `Intensity_Modulated_Display-3.0.0.jar` from the
   [Releases](https://github.com/yugo8849/imd-imagej/releases) page.
3. Copy it into the `plugins/` folder of Fiji/ImageJ (*Fiji.app/plugins/*).
4. For background subtraction, also install
   [Subtract Background Plus](https://github.com/yugo8849/subtract-background-plus) in the same folder.
5. **Remove older versions** from `plugins/`: `Intensity_Modulated_Display-2.*.jar` and
   `Normalized_IMD*.jar`. v3.0 provides both menu entries itself; keeping the old jars creates
   duplicate menu commands.
6. Restart Fiji/ImageJ.

Menu entries (both start the same plugin):

| Menu | Starts with |
|---|---|
| *Plugins > FRET > Intensity Modulated Display* | the display mode you used last |
| *Plugins > FRET > Normalized IMD (dR/R0, dF/F0)* | dR/R0 preselected |

The first dialog's title shows the version (`IMD v3.0.0 - Mode`).

---

## 3. Preparing your data

**Image type.** 8-, 16- or 32-bit grayscale. RGB images are rejected.

**Input arrangements.**

| Display | Input | Requirements |
|---|---|---|
| Ratio, dR/R0 | *Two separate images* | Two single-channel images (FRET, CFP) with identical width, height and number of slices. |
| Ratio, dR/R0 | *Single multi-channel stack* | One hyperstack with ≥ 2 channels; you give the acceptor (FRET) and donor (CFP) channel numbers. |
| dF/F0 | one image | Single channel, or a multi-channel image plus the channel number (*F channel*). |

**Other ratiometric sensors.** IMD computes *numerator / denominator*. The "FRET" field is the
numerator and the "CFP" field the denominator. For an excitation-ratiometric sensor (e.g.
488 nm / 405 nm excitation), put the 488-nm channel in "FRET" and the 405-nm channel in "CFP".

**Time axis.** IMD works in *timepoints*:

- In a hyperstack, the timepoints are the frames (T axis).
- A plain stack with only slices (no T axis) is treated as a time series: every slice is one
  timepoint. Check *Image > Properties…* (Slices vs Frames) and fix it with
  *Image > Hyperstacks > Re-order Hyperstack* or *Image > Properties…* if needed.
- In a Z + T hyperstack, all z-slices of a timepoint are processed together. The output keeps
  the Z and T dimensions.

**Before IMD.** Correct stage drift and channel misregistration first (e.g. with the DriftCorrect
plugin). A shift of even one pixel between FRET and CFP produces coloured halos at cell edges,
and drift moves cells out of a fixed ROI.

---

## 4. Running IMD: the two dialogs

### 4.1 Mode dialog

![Mode dialog](images/dialog_mode.png)

| Field | Choices | Meaning |
|---|---|---|
| **Display** | Ratio (R = FRET/CFP) · dR/R0 · dF/F0 | What the colour shows (section 5). |
| **Ratio input** | Two separate images · Single multi-channel stack | How FRET and CFP are given (Ratio, dR/R0). |
| **Baseline (R0/F0)** | ROI (pre-stimulus mean) · Fixed value | How R0 / F0 is obtained (dR/R0, dF/F0). |
| **Brightness normalization** | None · Histogram matching · Gain only (match 99th percentile) | Keep brightness stable over time (section 8). |
| **Match region** | Whole image · ROI | Region used for the normalization. |

Fields that do not apply to the selected display are ignored.

### 4.2 Main dialog

The main dialog shows only the fields needed for the choices in the mode dialog.

![Main dialog: Ratio with histogram matching](images/dialog_main_ratio_hm.png)

*Ratio display, two images, histogram matching.*

| Section | Field | Default | Notes |
|---|---|---|---|
| Input | FRET image / CFP image | — | Two-image input. |
| | Multi-channel image, Acceptor (FRET) channel, Donor (CFP) channel | 1, 2 | Multi-channel input. |
| | Image (F), F channel | 1 | dF/F0. The channel is used only for multi-channel images. |
| Baseline | FRET0, CFP0 (or F0) | 1000 | Fixed baseline only: **raw** ROI means, before background subtraction. |
| | Baseline first / last timepoint | 1 / 5 | Pre-stimulus timepoints. |
| Background | Subtract background | off | Uses Subtract Background Plus (section 6). |
| | BG method | Sliding paraboloid | Also Rolling ball, Morphological opening. |
| | BG radius (px) | 50 | Larger than the largest object. |
| | BG smoothing sigma (px) | 2.0 | Smoothing before the background estimate. |
| Colour | Ratio max / min | 2.0 / 1.0 | Ratio display. |
| | Delta max / min | 1.0 / −0.5 | dR/R0 and dF/F0. |
| | LUT | physics (Fiji) or Fire | Any LUT in *Image > Lookup Tables*. |
| Brightness | Brightness source | CFP (Donor) | CFP, FRET, or (CFP+FRET)/2. Not shown for dF/F0 (F is used). |
| | Intensity max / min | 6000 / 0 | Brightness display range (section 7). |
| | Donor threshold | 0 | Ratio modes: CFP must be above this value. |
| | Reference first / last timepoint | 1 / 5 | With brightness normalization only. |
| Options | Test mode, Test timepoint | off, 1 | Render one timepoint (section 10). |
| | Multi-threaded processing | on | Uses all CPU cores. |
| | Save parameters | on | Remember these settings (section 13). |

![Main dialog: dR/R0 with a multi-channel stack](images/dialog_main_drr0_multichannel.png)

*dR/R0 display, multi-channel input, ROI baseline.*

![Main dialog: dF/F0 with a fixed baseline and gain normalization](images/dialog_main_dff0_fixed_gain.png)

*dF/F0 display, fixed baseline, gain-only normalization on an ROI.*

---

## 5. Display modes and baselines

| Display | Colour value | Colour range fields |
|---|---|---|
| Ratio | `R = FRET / CFP` | Ratio max / min |
| dR/R0 | `R / R0 − 1` | Delta max / min |
| dF/F0 | `F / F0 − 1` | Delta max / min |

All intensities are background-subtracted first (if *Subtract background* is on). A dR/R0 of
0.5 means the ratio is 50% above baseline.

### 5.1 ROI baseline (recommended)

Draw an area ROI over the region that represents the pre-stimulus state (section 9).

- **dR/R0**: for every baseline timepoint, IMD computes the ratio of the ROI sums (= ratio of
  the ROI means) on the background-subtracted data. R0 is the average over the baseline
  timepoints.
- **dF/F0**: F0 is the ROI mean of the background-subtracted F, averaged over the baseline timepoints.

### 5.2 Fixed baseline

Use this when the same R0/F0 must be applied to several movies, or when no ROI is suitable.

- Enter **raw** ROI means (FRET0, CFP0, or F0) measured **before** background subtraction.
- If *Subtract background* is on, IMD subtracts a scalar background from each value: the mean of
  the Subtract Background Plus "Create background" image over the baseline timepoints.
- R0 = (FRET0 − FRET_bg) / (CFP0 − CFP_bg); F0 = F0 − F_bg.

The value used is written to the **Log** window (`R0 = …`) and to the output image's Info.

---

## 6. Background subtraction

Background subtraction is done by the
[Subtract Background Plus](https://github.com/yugo8849/subtract-background-plus) plugin, on every
slice of the timepoints IMD needs. If the plugin is not installed and *Subtract background* is
on, IMD stops with an error before processing anything.

| Parameter | Guidance |
|---|---|
| **BG method** | *Sliding paraboloid* (default, fast) works for most data. *Rolling ball* and *Morphological opening* are alternatives for structured backgrounds. |
| **BG radius** | Larger than the largest object that is not background, e.g. the largest cell or cell cluster. A radius that is too small removes part of the signal (cells look hollow). |
| **BG smoothing sigma** | Smooths the image before the background is estimated so noise does not pull the estimate down. 1–2 px is typical. |

**Caveats.**

- **Confluent cells.** When cells cover most of the field, a radius-based method can treat the
  cells themselves as background. Check the background with Subtract Background Plus' *Create
  background* option on one frame first.
- **Small residual offset.** These methods estimate the lower envelope of the image, so a small
  positive offset (of the order of the noise) remains in each channel. This matters for the
  ratio of very dim cells, and is one more reason to quantify on the original data with a
  cell-free background ROI.

---

## 7. Colour and brightness

### 7.1 Colour range and LUT

- **Ratio max / min** (Ratio) or **Delta max / min** (dR/R0, dF/F0): values below min get the first
  LUT colour, values above max the last one. The LUT is divided into 256 equal bins.
- Choose the range from the data: run test mode on a pre-stimulus and a post-stimulus timepoint
  (section 10). A range that is too wide makes changes invisible; too narrow saturates the colour.
- **LUT**: all LUTs in *Image > Lookup Tables* are listed (built-in and the `luts/` folder). Fiji's
  *physics* is the default; on plain ImageJ, *Fire* is used if *physics* is not installed.

### 7.2 Brightness

- **Brightness source** (ratio modes):
  - *CFP (Donor)* — default; the denominator, so dim-CFP pixels (noisy ratio) are dark.
  - *FRET* — when the acceptor channel has the better signal.
  - *Average (CFP+FRET)/2* — better signal-to-noise.
  - dF/F0 always uses F.
- **Intensity min**: set it just above the background noise, so the background becomes black.
- **Intensity max**: the intensity at which pixels reach full brightness; brighter pixels are
  clipped. Choose it from the brightest cells you want to keep unsaturated.
- **Donor threshold** (ratio modes): pixels whose background-subtracted CFP is not above this
  value are drawn black (pixels with CFP ≤ 0 are always black). With brightness from FRET or the
  average, set it to about the CFP background noise. Otherwise pixels with almost no CFP produce
  huge ratios and appear in the maximum colour. With brightness from CFP, *Intensity min* already
  does this and the threshold can stay at 0.

### 7.3 Why is a pixel black?

A pixel is black if any of these hold:

1. its brightness is ≤ *Intensity min*;
2. (ratio modes) its CFP is ≤ 0 or ≤ *Donor threshold*;
3. its value cannot be computed (e.g. division by zero).

---

## 8. Brightness normalization over time

### 8.1 Why

Some sensors change their brightness strongly when they respond. With a fixed intensity range,
the cells are too dark before the stimulus and saturate after it. Brightness normalization
rescales the **brightness** of each timepoint to match the **reference timepoints**.
**The colour (ratio, dR/R0, dF/F0) is not changed.**

![Brightness normalization demo](images/brightness_normalization_demo.png)

*Figure 2. Synthetic data: two thirds of the cells respond (ratio 1.2 → 1.8, brightness ×3 to ×6
after the stimulus at t = 4); one third does not change. Rows: no normalization, histogram
matching, gain only. Reference timepoints 1–3, whole image.*

### 8.2 The two methods

| | Histogram matching | Gain only (match 99th percentile) |
|---|---|---|
| What it does | For each timepoint, maps the brightness distribution in the matching region onto the distribution of the reference timepoints (quantile mapping). | Multiplies each timepoint by one factor, chosen so that its 99th percentile in the region equals that of the reference. |
| Within a frame | Non-linear (the whole distribution is equalized). | Linear (relative brightness within a frame is preserved). |
| Robust to changes in cell area | **No** (see 8.4). | Yes, as long as cells cover more than 1% of the region. |
| Use when | The field is stable: same cells, similar cell area over time. | Cells move, divide or spread; or you want to state that brightness was only rescaled. |

### 8.3 Settings

- **Match region**
  - *Whole image*: the transform is computed from all pixels.
  - *ROI*: the transform is computed from the ROI only and then applied to the **whole** frame.
    Values outside the ROI's range are extrapolated with the gain at the end of the curve. The
    cells inside the ROI keep their brightness over time; all others change relative to them.
- **Reference timepoints** (first/last): typically the pre-stimulus frames. Use 1 to the last
  timepoint to take the whole movie as reference.
- **Intensity max/min are in reference units**: set them as you would for a reference timepoint.
- **Z-stacks**: one transform per timepoint, computed from all its z-slices together.
- The Log reports the reference median and 99th percentile, and (gain only) the range of gains.

### 8.4 Limitations — read before using normalized movies

1. **Brightness is no longer comparable between timepoints.** Do not interpret brightness
   changes in a normalized movie, and say in the figure legend that brightness was normalized.
2. **Cells that do not change get dimmer (or brighter).** If only some cells brighten, any
   normalization of the whole frame scales the others down with them (purple cells in Figure 2,
   rows 2–3). Use an ROI over the cells whose brightness should stay constant.
3. **Histogram matching assumes a stable composition.** If the fraction of the region covered by
   cells grows (e.g. from 20% to 40%), pixels of unchanged cells are pushed toward the
   background. Use an ROI over the cells, or *Gain only*.

---

## 9. ROIs

**Which image?** Draw ROIs on: the FRET image (two-image input), the multi-channel image
(multi-channel input), or the F image (dF/F0).

**Which ROI types?** Any area ROI: rectangle, oval, polygon, freehand, or a composite ROI. To use
several cells, add them to the ROI Manager, select them and use *More >> OR (Combine)*, then run IMD.

**When is an ROI needed?** For an ROI baseline, and for normalization with *Match region = ROI*.

**How IMD obtains the ROI:**

| Situation | Behaviour |
|---|---|
| An area ROI is on the image when you start | It is used for **both** the baseline and the normalization; no prompt. |
| No ROI, one ROI needed | IMD asks you to draw it ("IMD - ROI for …" window), then click OK. |
| No ROI, both needed | You are asked twice. The second prompt starts from the first ROI; click OK without changes to reuse it. |
| Running from a macro, both needed, no ROI | The baseline ROI is asked for and reused for normalization. |

Press Esc in the prompt to cancel. The input images are never cropped to the ROI.

---

## 10. Test mode and a tuning workflow

**Test mode** renders only the **Test timepoint**. Baseline and reference timepoints are still
used, so the test image is identical to the same timepoint of a full run.

Recommended workflow:

1. **Background and brightness.** Test mode, a pre-stimulus timepoint, background on. Raise
   *Intensity min* until the background is black; set *Intensity max* so the brightest cells are
   not clipped.
2. **Colour range.** Test a post-stimulus timepoint (and a pre-stimulus one). Adjust the colour
   range so that the response is visible but not saturated.
3. **Brightness changes over time?** If cells are too dark before or saturated after the
   stimulus, enable brightness normalization with the pre-stimulus frames as reference, and test
   both timepoints again.
4. **Full run.** Untick *Test mode*.

---

## 11. Output

An RGB image is opened. Z and T dimensions are preserved (a hyperstack for Z + T).

| Display | Title |
|---|---|
| Ratio | `IMD-Rmax<max>-Rmin<min>-Dmax<int max>-Dmin<int min>-<LUT>` |
| dR/R0 | `NIMD-dRR0-max<max>-min<min>-<LUT>` |
| dF/F0 | `NIMD-dFF0-max<max>-min<min>-<LUT>` |

Suffixes: `-HM` (histogram matching), `-GAIN` (gain only), `-test-t<n>` (test mode).

**All parameters** — input, display, R0/F0, colour and intensity ranges, LUT, background and
normalization settings — are stored in the image's Info (*Image > Show Info…*). TIFF keeps them.

Saving and finishing:

- *File > Save As > Tiff…* keeps the full information.
- *File > Save As > AVI…* for movies.
- Scale bar: *Analyze > Tools > Scale Bar…*; time stamp: *Image > Stacks > Label…*.

---

## 12. Macros and batch processing

IMD is fully macro-recordable: start *Plugins > Macros > Record…*, run IMD once, and copy the
recorded line. Image titles containing spaces are written in brackets, e.g. `fret=[cell 1.tif]`.

**Ratio with histogram matching**

```javascript
run("Intensity Modulated Display",
    "display=[Ratio (R = FRET/CFP)] ratio_input=[Two separate images] baseline=[ROI (pre-stimulus mean)] "
  + "brightness=[Histogram matching] match=[Whole image] fret=FRET cfp=CFP subtract "
  + "bg_method=[Sliding paraboloid (separable, fast)] bg_radius=50 bg_smoothing=2 "
  + "ratio_max=2 ratio_min=1 lut=Fire brightness_source=[CFP (Donor)] intensity_max=4000 intensity_min=100 "
  + "donor_threshold=0 reference_first=1 reference_last=5 test_timepoint=1 multi-threaded");
```

**dR/R0 with an ROI baseline** — set the ROI first, so no prompt appears:

```javascript
selectImage("FRET");
makeRectangle(20, 20, 100, 100);
run("Intensity Modulated Display",
    "display=[dR/R0 (relative ratio change)] ratio_input=[Two separate images] baseline=[ROI (pre-stimulus mean)] "
  + "brightness=None match=[Whole image] fret=FRET cfp=CFP baseline_first=1 baseline_last=5 subtract "
  + "bg_method=[Sliding paraboloid (separable, fast)] bg_radius=50 bg_smoothing=2 "
  + "delta_max=1 delta_min=-0.5 lut=Fire brightness_source=[CFP (Donor)] intensity_max=4000 intensity_min=100 "
  + "donor_threshold=0 test_timepoint=1 multi-threaded");
```

**Batch: every multi-channel TIFF in a folder**

```javascript
dir = getDirectory("Folder with multi-channel TIFFs");
out = dir + "IMD" + File.separator;
File.makeDirectory(out);
list = getFileList(dir);
setBatchMode(true);
for (i = 0; i < list.length; i++) {
    if (!endsWith(list[i], ".tif")) continue;
    open(dir + list[i]);
    src = getTitle();
    run("Intensity Modulated Display",
        "display=[Ratio (R = FRET/CFP)] ratio_input=[Single multi-channel stack] baseline=[ROI (pre-stimulus mean)] "
      + "brightness=None match=[Whole image] multi-channel=[" + src + "] acceptor=1 donor=2 subtract "
      + "bg_method=[Sliding paraboloid (separable, fast)] bg_radius=50 bg_smoothing=2 "
      + "ratio_max=2 ratio_min=1 lut=Fire brightness_source=[CFP (Donor)] intensity_max=4000 intensity_min=100 "
      + "donor_threshold=0 test_timepoint=1 multi-threaded");
    saveAs("Tiff", out + "IMD_" + list[i]);
    close("*");
}
setBatchMode(false);
```

Notes:

- Options that are omitted keep their current (last used) values, and unticked checkboxes are
  simply left out (e.g. omit `subtract` to switch background subtraction off).
- Leave out `save` in batch macros so they do not change your saved settings.
- All keys are listed in [Appendix A](#appendix-a-macro-option-keys).

---

## 13. Settings, and moving from v2 / Normalized IMD

**Where settings are stored.** With *Save parameters* ticked, settings are saved per user in
ImageJ's preferences file `IJ_Prefs.txt` (keys starting with `imd.`):

- Windows / Linux: `~/.imagej/IJ_Prefs.txt` (Windows: `C:\Users\<you>\.imagej\`)
- macOS: `~/Library/Preferences/IJ_Prefs.txt`
- Exception: if an `IJ_Prefs.txt` already exists in the ImageJ/Fiji folder itself (portable
  installations), that file is used.

ImageJ writes this file when it quits. To reset IMD's settings, quit ImageJ and delete the lines
starting with `.imd.` in that file.

**From v2.x / Normalized IMD 1.x.**

- The old `IMD_parameters.txt` / `NIMD_parameters.txt` in the ImageJ folder are imported
  automatically the first time v3.0 runs (a note appears in the Log).
- Delete the old jars (section 2).
- **Macros recorded with v2.x or Normalized IMD must be re-recorded**: the option keys changed.
- The legacy macro `Intensity_Modulated_Display.ijm` in the repository still works, but has no
  dR/R0, dF/F0 or normalization.

---

## 14. Messages and troubleshooting

### 14.1 Error messages

| Message | Cause and fix |
|---|---|
| *Background subtraction is enabled, but the "Subtract Background Plus" plugin is not installed.* | Install Subtract Background Plus, or untick *Subtract background*. Nothing was processed. |
| *Could not load the LUT "…".* | The LUT file is missing or unreadable. Choose another LUT. |
| *Please open at least 2 images (FRET and CFP).* / *Please open an image first.* | Open the input images before starting. |
| *RGB images are not supported.* | Use the grayscale channels, not an RGB snapshot. |
| *"…" has only 1 channel(s). Need at least 2.* | You chose *Single multi-channel stack* for a single-channel image. Use *Two separate images*, or check *Image > Properties…* (channels vs slices). |
| *Channel numbers must be between 1 and N.* / *Acceptor and donor channels must be different.* | Check the channel numbers. |
| *A selected image has several channels.* | With *Two separate images*, each image must be single-channel. Use *Single multi-channel stack*. |
| *FRET and CFP must have the same width, height and number of slices.* | The two images do not match. |
| *Please select different images for FRET and CFP.* | The same image was chosen twice. |
| *Ratio/Delta max must be greater than min.* / *Intensity max must be greater than Intensity min.* / *BG radius must be > 0.* | Fix the value. |
| *No area ROI was provided for …* | Draw an area ROI (not a line or point) when prompted. |
| *Could not obtain a valid R0 (or F0)…* | The baseline ROI has no signal (CFP sum ≤ 0), or the fixed values give R0 ≤ 0. Move the ROI onto cells or check FRET0/CFP0. |
| *CFP0 − CFP_bg must be > 0.* | The fixed CFP0 is not above the estimated background. Enter the raw ROI mean (before background subtraction). |
| *The histogram-matching ROI contains no pixels.* / *The reference timepoints contain no valid pixels.* | Check the ROI and the reference timepoints. |

Log notes such as *"Baseline timepoints 1-10 adjusted to 1-6"* mean a range was outside the data
and has been clipped.

### 14.2 Symptoms

| Symptom | Things to check |
|---|---|
| Everything (or most) is black | *Intensity min* too high or *Intensity max* far too high; *Donor threshold* too high; the background radius too small (signal removed). |
| Background is not black | Raise *Intensity min*; switch background subtraction on; check the radius. |
| Coloured halos at cell edges | FRET and CFP are misregistered; correct the alignment before IMD. |
| Isolated pixels in the maximum colour | Brightness source FRET/average with *Donor threshold* = 0; set the threshold to the CFP noise level. |
| Colour hardly changes | Colour range too wide; check the values with test mode on pre- and post-stimulus timepoints. |
| Cells too dark before / saturated after the stimulus | Use brightness normalization (section 8). |
| Normalized movie: non-responding cells fade after the stimulus | Expected for whole-frame normalization (section 8.4); use an ROI over the cells that should keep their brightness. |
| Slow | Use test mode while tuning; background subtraction is the slowest step. |
| Out of memory | IMD needs roughly 2–3× the input size in addition to the open images. Increase *Edit > Options > Memory & Threads*, or crop / split the movie. |
| Two "Normalized IMD" menu entries | An old `Normalized_IMD*.jar` is still in `plugins/`. Delete it. |

---

## 15. Reporting IMD images in papers

Report the processing so that readers can reproduce the images. All values are in the output's
Info (*Image > Show Info…*). Example methods text:

> Intensity-modulated display images were generated with the IMD plugin (v3.0.0) for Fiji
> (https://github.com/yugo8849/imd-imagej). Background was subtracted with Subtract Background
> Plus (sliding paraboloid, radius 50 px, smoothing σ = 2 px). The FRET/CFP ratio was mapped to
> colour (range 1.0–2.0, LUT "physics"), and the background-subtracted CFP intensity to brightness
> (range 100–4000).

If brightness normalization was used, add for example:

> Brightness was normalized across timepoints by histogram matching to timepoints 1–5; brightness
> is therefore not comparable between timepoints.

Quantitative ratio values should come from the original data, not from the IMD images.

---

## Appendix A: Macro option keys

Choice values containing spaces must be written in brackets, e.g. `display=[dR/R0 (relative ratio change)]`.

**Mode dialog**

| Key | Values |
|---|---|
| `display` | `Ratio (R = FRET/CFP)` · `dR/R0 (relative ratio change)` · `dF/F0 (single channel)` |
| `ratio_input` | `Two separate images` · `Single multi-channel stack` |
| `baseline` | `ROI (pre-stimulus mean)` · `Fixed value` |
| `brightness` | `None` · `Histogram matching` · `Gain only (match 99th percentile)` |
| `match` | `Whole image` · `ROI` |

**Main dialog**

| Key | Used when | Value |
|---|---|---|
| `fret`, `cfp` | two images | image titles |
| `multi-channel`, `acceptor`, `donor` | multi-channel stack | image title, channel numbers |
| `image`, `f_channel` | dF/F0 | image title, channel number |
| `fret0`, `cfp0` / `f0` | fixed baseline | raw values |
| `baseline_first`, `baseline_last` | dR/R0, dF/F0 | timepoints |
| `subtract` | checkbox | present = on |
| `bg_method` | | `Sliding paraboloid (separable, fast)` · `Rolling ball (full resolution)` · `Morphological opening (flat disk)` |
| `bg_radius`, `bg_smoothing` | | pixels |
| `ratio_max`, `ratio_min` | Ratio | numbers |
| `delta_max`, `delta_min` | dR/R0, dF/F0 | numbers |
| `lut` | | LUT name |
| `brightness_source` | Ratio, dR/R0 | `CFP (Donor)` · `FRET` · `Average (CFP+FRET)/2` |
| `intensity_max`, `intensity_min` | | numbers |
| `donor_threshold` | Ratio, dR/R0 | number |
| `reference_first`, `reference_last` | normalization | timepoints |
| `test`, `test_timepoint` | | checkbox, timepoint |
| `multi-threaded`, `save` | checkboxes | present = on |

---

## Appendix B: Formulas

For a pixel with background-subtracted FRET `A` and CFP `D` (or F), brightness value `B` (from
the brightness source, after optional normalization `N_t`), colour range `[c_min, c_max]`,
intensity range `[i_min, i_max]`, and LUT `L[0..255]`:

```
value  = A / D                 (Ratio)
       = (A / D) / R0 − 1      (dR/R0)
       = F / F0 − 1            (dF/F0)

index  = clamp( floor( 256 · (value − c_min) / (c_max − c_min) ), 0, 255 )
k      = clamp( (N_t(B) − i_min) / (i_max − i_min), 0, 1 )
pixel  = round( L[index] · k )      per R, G, B channel
pixel  = black  if  k = 0,  or (ratio modes) D ≤ max(0, donor threshold),  or value undefined
```

Baselines:

```
R0 (ROI)   = mean over baseline timepoints t of  ( Σ_ROI A_t / Σ_ROI D_t )
F0 (ROI)   = mean over baseline timepoints t of  mean_ROI F_t
R0 (fixed) = (FRET0 − FRET_bg) / (CFP0 − CFP_bg)
F0 (fixed) = F0 − F_bg
```

Normalization (per timepoint t, matching region Ω, reference timepoints T_ref):

```
Histogram matching:  N_t(x) = Q_ref( F_t(x) )      F_t = CDF of B over Ω at t,  Q_ref = quantile function of B over Ω, T_ref
Gain only:           N_t(x) = x · q99_ref / q99_t   q99 = 99th percentile of B over Ω
```
