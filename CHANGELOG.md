# Changelog

All notable changes to the Intensity Modulated Display (IMD) ImageJ Plugin will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [3.0.0] - 2026-12-11

### Added
- **Normalized IMD merged into this plugin.** New *Display* choice: Ratio, dR/R0, dF/F0, with
  ROI (pre-stimulus mean) or fixed-value baselines, as in Normalized IMD 1.1.0. The menu entry
  "Normalized IMD (dR/R0, dF/F0)" now runs this plugin with dR/R0 preselected.
- **Brightness normalization over time** (display only; the colour is never changed):
  - *Histogram matching*: per-timepoint quantile mapping of the brightness onto the
    distribution of user-selected reference timepoints.
  - *Gain only (match 99th percentile)*: one multiplicative factor per timepoint; linear within
    a frame and robust to changes in the fraction of the image covered by cells.
  - Matching region: whole image or an ROI (the transform is applied to the whole frame).
- **Test timepoint**: test mode can render any timepoint (e.g. post-stimulus), not only the
  first. Baseline and reference timepoints are still used, so the result equals the same frame
  of a full run.
- **Donor threshold** (ratio modes): pixels whose CFP is not above it are drawn black.
- dF/F0 accepts one channel of a multi-channel image (*F channel*).
- RGB inputs are rejected with a clear message.
- All parameters, including R0/F0 and the normalization settings, are written to the output
  image's Info.

### Fixed
- **Background subtraction silently skipped when Subtract Background Plus was not installed.**
  `IJ.run` only showed "Unrecognized command" and processing continued; the plugin now checks
  for the command first and stops with an error.
- **Grayscale output when a LUT was unavailable.** The LUT list hard-coded Fiji-only LUTs
  (physics, Jet, Thermal, ...); on plain ImageJ the default `physics` did not exist, and the
  failed load was not detected (the temporary image kept its gray LUT), so the Fire fallback
  never ran. LUTs are now listed from *Image > Lookup Tables* (`IJ.getLuts()`) and loaded with
  `LutLoader.getLut()`. Same fix for the list in the legacy macro (`getList("LUTs")`).
- **Hyperstack dimensions lost**: Z/T are now preserved in the output.
- **Near-zero donor pixels shown in the maximum colour** when the brightness source was FRET or
  the average; pixels with CFP <= 0 (or <= the donor threshold) are now black.
- **Parameter file not writable / shared between users**: settings are stored per user in
  IJ_Prefs.txt (`imd.*`). IMD_parameters.txt and NIMD_parameters.txt are imported once. The
  macro and the plugin no longer overwrite each other's keys.
- Input images are no longer cropped when an ROI is present (multi-channel extraction used the
  Duplicator, which crops to the ROI bounding box).
- Exceptions in worker threads are reported instead of being swallowed.
- LUT bins are now equally wide (the top colour was used only for values exactly at max).

### Changed
- **Breaking**: macro option keys changed (re-record macros made with v2.x or Normalized IMD).
- Only the timepoints that are needed are copied and background-subtracted (test mode is
  faster on long stacks); pixels are converted to float one slice at a time.
- Two images with several channels are rejected (use the multi-channel input instead); FRET
  and CFP must also match in width and height.
- Default ratio range for new users: 1 to 2 (was -1 to 3).
- `target/` is no longer tracked in git.
- The .ijm macro is marked as legacy (bug fixes only).

## [2.0.1] - 2026-06-24

### Added
- **Multi-channel stack input mode**: select acceptor (FRET) and donor (CFP) channels
  from a single hyperstack, instead of opening two separate images
- **Subtract Background Plus integration**: choose Sliding paraboloid (default),
  Rolling ball, or Morphological opening for background subtraction
- Dynamic LUT selection listing all LUTs installed in ImageJ (built-in + custom in luts/)
- Background smoothing sigma parameter
- Acceptor/donor channel numbers persisted in IMD_parameters.txt

### Fixed
- Background subtraction now processes **all slices** of a stack. Previously only the
  first slice was processed because the `stack` option was missing from the plugin call.

### Changed
- Background subtraction switched from the built-in Rolling Ball to the
  **Subtract Background Plus** plugin (now a runtime dependency when background
  subtraction is enabled)
- Selected LUT name is appended to the output image title

### Requirements
- The [Subtract Background Plus](https://github.com/yugo8849/subtract-background-plus)
  plugin must be installed when background subtraction is enabled.

## [1.0.0] - 2025-11-06

### Added
- Interactive dialog for image selection
- Automatic FRET/CFP ratio calculation
- Automatic detection of stack vs. single images
- Test mode for processing first frame only (parameter optimization)
- Rolling Ball background subtraction with adjustable radius
- Batch mode to hide intermediate images
- Parameter persistence (save/load from text file)
- Detailed logging of processing steps
- Support for both stack and single image Split Channels naming conventions
- Comprehensive error handling and validation

### Features
- **Image Selection**: Choose FRET and CFP images from dropdown menu
- **Ratio Range**: Customizable min/max values (default: -1 to 3)
- **Donor Range**: Customizable intensity normalization (default: 0 to 6000)
- **Test Mode**: Process only first frame for quick parameter testing
- **Background Subtraction**: Optional Rolling Ball with configurable radius
- **Batch Mode**: Clean processing without intermediate image display
- **Parameter Storage**: Automatic save/load of settings

### Technical Details
- Handles ImageJ Split Channels naming differences:
  - Stack images: C1-, C2-, C3- prefix
  - Single images: (red), (green), (blue) suffix
- Preserves original images (works on duplicates)
- Automatic cleanup of temporary images
- Cross-platform compatibility (Windows, Mac, Linux)

### Documentation
- Comprehensive user guide (README_IMD.md)
- Installation instructions for multiple methods
- Troubleshooting guide
- Technical implementation notes

## [Unreleased]

### Planned Features
- GUI for real-time parameter preview
- 2D colour legend (ratio x intensity)
- 32-bit ratio / relative-change output for quantification
- Batch processing of multiple image sets

## Notes

### From Original Macro
This plugin is an enhanced version of the original IMD macro with the following improvements:
- No manual ratio image creation required
- Works with both stacks and snapshots
- Interactive parameter adjustment
- Persistent settings
- Batch mode support
- Background subtraction integration

### Known Issues
- None reported in v1.0.0

### Migration from Original Macro
Users of the original macro can:
1. Use saved parameters from previous sessions
2. Apply the same ratio and donor ranges
3. Benefit from automatic ratio calculation
4. Use test mode for faster parameter optimization

## Support

For issues, feature requests, or questions:
- GitHub Issues: https://github.com/yugo8849/IMD-ImageJ-Plugin/issues
- Email: goto.yuhei.4c@kyoto-u.ac.jp

---

**Legend:**
- `Added` for new features
- `Changed` for changes in existing functionality
- `Deprecated` for soon-to-be removed features
- `Removed` for now removed features
- `Fixed` for any bug fixes
- `Security` in case of vulnerabilities
