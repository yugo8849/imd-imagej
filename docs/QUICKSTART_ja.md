# IMD v3.0 — クイックスタート

[English](QUICKSTART_en.md) · [詳細マニュアル](MANUAL_ja.md)

IMD は、比（または dR/R0、dF/F0）を **色** で、蛍光強度を **明るさ** で表示します。

## インストール（最初の1回だけ）

1. `Intensity_Modulated_Display-3.0.0.jar` を `Fiji.app/plugins/` にコピー。
2. [Subtract Background Plus](https://github.com/yugo8849/subtract-background-plus) もコピー（バックグラウンド除去に必要）。
3. 古い `Intensity_Modulated_Display-2.*.jar` と `Normalized_IMD*.jar` を削除して、Fiji を再起動。

## A. FRET/CFP 比のムービー

1. FRET 画像と CFP 画像（または2チャンネルのスタック1つ）を開く。必要なら先にドリフト補正。
2. *Plugins > FRET > Intensity Modulated Display*。
3. モード選択：**Display** = `Ratio`、**Ratio input** = 画像2枚かマルチチャンネル、
   **Brightness normalization** = `None` → OK。
4. メインダイアログ：画像（またはチャンネル番号）を選び、**Subtract background** をオン
   （半径は最大の細胞より大きく）、**Test mode** をオン、**Test timepoint** = 刺激後のフレーム → OK。
5. 見た目が決まるまで調整して繰り返す：
   - **Intensity min**：バックグラウンドが黒くなるまで上げる。
   - **Intensity max**：最も明るい細胞が頭打ちにならないように。
   - **Ratio min/max**：応答が見えて、飽和しない範囲に。
6. **Test mode** を外して実行。*File > Save As > Tiff…* で保存（パラメータはすべて *Image > Show Info…* に残ります）。

## B. dR/R0（または dF/F0）

1. FRET 画像（または2チャンネル画像／F 画像）に、刺激前の状態の細胞を囲む ROI を描く。
2. モード選択：**Display** = `dR/R0`（または `dF/F0`）、**Baseline** = `ROI (pre-stimulus mean)`。
3. メインダイアログ：**Baseline first/last timepoint** = 刺激前のフレーム、**Delta min/max** は
   たとえば −0.5〜1。A-5 と同じように調整して実行。

## C. センサーの明るさが大きく変わる（刺激前は暗く、刺激後は飽和する）

1. モード選択：**Brightness normalization** = `Histogram matching`（視野が安定している場合）
   または `Gain only`（細胞が移動・分裂・伸展する場合）、**Match region** = `Whole image` または `ROI`。
2. メインダイアログ：**Reference first/last timepoint** = 刺激前のフレーム。
   *Intensity min/max* は参照フレームを見るつもりで設定。
3. 刺激前と刺激後のタイムポイントでテストしてから実行。

正規化されるのは明るさだけで、色は変わりません。正規化後は **タイムポイント間で明るさを比較できません**。また、変化していない細胞が暗く見えることがあります。明るさを一定に保ちたい細胞に ROI を置いてください。

## 5つのコツ

- **最大の色の点が散らばる？** 明るさを FRET や平均から取っているなら、**Donor threshold** を CFP のノイズ程度にする。
- **細胞の縁に色のハロが出る？** FRET と CFP の位置がずれています。IMD の前に位置合わせを。
- **低い比が黒く見える？** LUT の下端が黒です（Fire など）。別の LUT に（*Image > Color > Display LUTs* で一覧できます）。
- **定量は元データで**。IMD 画像では測らないでください。
- **マクロを記録**（*Plugins > Macros > Record…*）すれば、多数のファイルを同じ条件で処理できます。
