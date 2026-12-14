# IMD v3.0 — 詳細マニュアル

**ImageJ/Fiji 用 Intensity Modulated Display** · バージョン 3.0.0 · [English](MANUAL_en.md) · [クイックスタート](QUICKSTART_ja.md)

---

## 目次

1. [IMD とは](#1-imd-とは)
2. [インストール](#2-インストール)
3. [データの準備](#3-データの準備)
4. [IMD の実行：2つのダイアログ](#4-imd-の実行2つのダイアログ)
5. [表示モードとベースライン](#5-表示モードとベースライン)
6. [バックグラウンド除去](#6-バックグラウンド除去)
7. [色と明るさ](#7-色と明るさ)
8. [明るさの時間方向の正規化](#8-明るさの時間方向の正規化)
9. [ROI](#9-roi)
10. [テストモードと条件出しの手順](#10-テストモードと条件出しの手順)
11. [出力](#11-出力)
12. [マクロとバッチ処理](#12-マクロとバッチ処理)
13. [設定の保存と、v2 / Normalized IMD からの移行](#13-設定の保存とv2--normalized-imd-からの移行)
14. [メッセージとトラブルシューティング](#14-メッセージとトラブルシューティング)
15. [論文で IMD 画像を使うとき](#15-論文で-imd-画像を使うとき)
- [付録A：マクロのオプションキー](#付録aマクロのオプションキー)
- [付録B：計算式](#付録b計算式)

---

## 1. IMD とは

IMD（intensity-modulated display）は、1枚の画像で2つの量を同時に示す表示法です。

- **色** ＝ 見たい値：FRET/CFP 比、その相対変化 dR/R0、または dF/F0。最小値〜最大値の範囲で LUT（ルックアップテーブル）の色に割り当てます。
- **明るさ** ＝ バックグラウンドを除いた蛍光強度。*Intensity min*（黒）〜 *Intensity max*（最大輝度）の範囲で割り当てます。

各画素は「LUT の色 × 明るさ係数（0〜1）」です。明るい領域では活性がはっきり見え、比がノイズで不安定な暗い領域は黒に沈みます。

![IMD のカラーキー](images/imd_colour_key.png)

*図1. IMD 画像の読み方（プラグイン本体の描画関数で作成、LUT は Fire）。横軸が比、縦軸が明るさ。*

> **LUT の選び方。** Fire は LUT の下端が黒なので、比が低い画素と単に暗い画素の区別がつきません（図1の左端）。IMD では下端も見える色になっている LUT を選んでください。*Image > Color > Display LUTs* で、インストール済みの LUT を一覧で比較できます。

> **IMD 画像は表示用です。** RGB の値は測定値ではありません。比の定量は IMD 画像ではなく、元データ（バックグラウンド除去後）で行ってください。

---

## 2. インストール

1. 動作環境：**Fiji**、または **ImageJ 1.53c 以降**。
2. [Releases](https://github.com/yugo8849/imd-imagej/releases) から `Intensity_Modulated_Display-3.0.0.jar` をダウンロード。
3. Fiji/ImageJ の `plugins/` フォルダ（*Fiji.app/plugins/*）にコピー。
4. バックグラウンド除去を使う場合は、[Subtract Background Plus](https://github.com/yugo8849/subtract-background-plus) も同じフォルダに入れる。
5. **古いバージョンを `plugins/` から削除**：`Intensity_Modulated_Display-2.*.jar` と `Normalized_IMD*.jar`。v3.0 は両方のメニュー項目を自前で持っているので、古い jar が残っているとメニューが重複します。
6. Fiji/ImageJ を再起動。

メニュー（どちらも同じプラグインが起動します）：

| メニュー | 起動時の状態 |
|---|---|
| *Plugins > FRET > Intensity Modulated Display* | 前回使った表示モード |
| *Plugins > FRET > Normalized IMD (dR/R0, dF/F0)* | dR/R0 が選択された状態 |

最初のダイアログのタイトルにバージョンが表示されます（`IMD v3.0.0 - Mode`）。

---

## 3. データの準備

**画像の種類。** 8 / 16 / 32 ビットのグレースケール。RGB 画像は受け付けません。

**入力の形式。**

| 表示 | 入力 | 条件 |
|---|---|---|
| Ratio, dR/R0 | *Two separate images* | 1チャンネルの画像2枚（FRET, CFP）。幅・高さ・スライス数が同じであること。 |
| Ratio, dR/R0 | *Single multi-channel stack* | 2チャンネル以上のハイパースタック1つ。アクセプター（FRET）とドナー（CFP）のチャンネル番号を指定。 |
| dF/F0 | 画像1つ | 1チャンネル画像、またはマルチチャンネル画像＋チャンネル番号（*F channel*）。 |

**FRET 以外のレシオ型センサー。** IMD が計算するのは「分子 / 分母」です。"FRET" 欄が分子、"CFP" 欄が分母です。励起比型センサー（例：488 nm / 405 nm 励起）なら、488 nm のチャンネルを "FRET"、405 nm を "CFP" に指定します。

**時間軸。** IMD は *タイムポイント* 単位で処理します。

- ハイパースタックでは、フレーム（T 軸）がタイムポイントです。
- T 軸がなくスライスだけのスタックは、時系列として扱います（各スライスが1タイムポイント）。*Image > Properties…* で Slices と Frames を確認し、必要なら *Image > Properties…* や *Image > Hyperstacks > Re-order Hyperstack* で直してください。
- Z + T のハイパースタックでは、各タイムポイントの全 z スライスをまとめて処理し、出力も Z と T を保持します。

**IMD の前に。** ステージのドリフトとチャンネル間の位置ずれを先に補正してください（DriftCorrect プラグインなど）。FRET と CFP が1画素ずれるだけで細胞の縁に色のハロが出ますし、ドリフトがあると細胞が固定 ROI から外れます。

---

## 4. IMD の実行：2つのダイアログ

### 4.1 モード選択ダイアログ

![モード選択ダイアログ](images/dialog_mode.png)

| 項目 | 選択肢 | 意味 |
|---|---|---|
| **Display** | Ratio (R = FRET/CFP) · dR/R0 · dF/F0 | 色で何を表示するか（5章）。 |
| **Ratio input** | Two separate images · Single multi-channel stack | FRET と CFP の与え方（Ratio, dR/R0）。 |
| **Baseline (R0/F0)** | ROI (pre-stimulus mean) · Fixed value | R0 / F0 の求め方（dR/R0, dF/F0）。 |
| **Brightness normalization** | None · Histogram matching · Gain only (match 99th percentile) | 明るさを時間方向で揃える（8章）。 |
| **Match region** | Whole image · ROI | 正規化に使う領域。 |

選んだ表示モードに関係しない項目は無視されます。

### 4.2 メインダイアログ

メインダイアログには、モード選択の内容に応じて必要な項目だけが表示されます。

![メインダイアログ：Ratio＋ヒストグラムマッチング](images/dialog_main_ratio_hm.png)

*Ratio 表示、画像2枚、ヒストグラムマッチング。*

| 区分 | 項目 | 初期値 | 説明 |
|---|---|---|---|
| Input | FRET image / CFP image | — | 画像2枚の入力。 |
| | Multi-channel image, Acceptor (FRET) channel, Donor (CFP) channel | 1, 2 | マルチチャンネル入力。 |
| | Image (F), F channel | 1 | dF/F0。チャンネル番号はマルチチャンネル画像のときだけ使用。 |
| Baseline | FRET0, CFP0（または F0） | 1000 | 固定値ベースラインのみ。バックグラウンド除去**前**の **生の** ROI 平均値。 |
| | Baseline first / last timepoint | 1 / 5 | 刺激前のタイムポイント。 |
| Background | Subtract background | オフ | Subtract Background Plus を使用（6章）。 |
| | BG method | Sliding paraboloid | ほかに Rolling ball, Morphological opening。 |
| | BG radius (px) | 50 | 最大の対象物より大きく。 |
| | BG smoothing sigma (px) | 2.0 | バックグラウンド推定の前の平滑化。 |
| Colour | Ratio max / min | 2.0 / 1.0 | Ratio 表示。 |
| | Delta max / min | 1.0 / −0.5 | dR/R0 と dF/F0。 |
| | LUT | physics（Fiji）または Fire | *Image > Lookup Tables* にある LUT すべて。 |
| Brightness | Brightness source | CFP (Donor) | CFP、FRET、(CFP+FRET)/2。dF/F0 では表示されません（F を使用）。 |
| | Intensity max / min | 6000 / 0 | 明るさの表示範囲（7章）。 |
| | Donor threshold | 0 | レシオ系モード：CFP がこの値を超える画素だけ表示。 |
| | Reference first / last timepoint | 1 / 5 | 明るさの正規化を使うときのみ。 |
| Options | Test mode, Test timepoint | オフ, 1 | 1タイムポイントだけ描画（10章）。 |
| | Multi-threaded processing | オン | 全 CPU コアを使用。 |
| | Save parameters | オン | 設定を記憶（13章）。 |

![メインダイアログ：dR/R0＋マルチチャンネル](images/dialog_main_drr0_multichannel.png)

*dR/R0 表示、マルチチャンネル入力、ROI ベースライン。*

![メインダイアログ：dF/F0＋固定値＋ゲイン正規化](images/dialog_main_dff0_fixed_gain.png)

*dF/F0 表示、固定値ベースライン、ROI でのゲイン正規化。*

---

## 5. 表示モードとベースライン

| 表示 | 色で示す値 | 色の範囲の項目 |
|---|---|---|
| Ratio | `R = FRET / CFP` | Ratio max / min |
| dR/R0 | `R / R0 − 1` | Delta max / min |
| dF/F0 | `F / F0 − 1` | Delta max / min |

強度はすべて、先にバックグラウンドを除去します（*Subtract background* がオンの場合）。dR/R0 = 0.5 は、比がベースラインより 50% 高いという意味です。

### 5.1 ROI ベースライン（推奨）

刺激前の状態を代表する領域に面積 ROI を描きます（9章）。

- **dR/R0**：各ベースラインタイムポイントで、バックグラウンド除去後のデータの ROI 内合計の比（＝ROI 平均の比）を計算し、ベースラインタイムポイントで平均したものが R0 です。
- **dF/F0**：バックグラウンド除去後の F の ROI 平均を、ベースラインタイムポイントで平均したものが F0 です。

### 5.2 固定値ベースライン

複数のムービーに同じ R0/F0 を使いたいときや、適当な ROI がとれないときに使います。

- バックグラウンド除去**前**に測った **生の** ROI 平均値（FRET0, CFP0, または F0）を入力します。
- *Subtract background* がオンなら、各値からスカラーのバックグラウンドを引きます。この値は、Subtract Background Plus の "Create background" 画像をベースラインタイムポイントで平均したものです。
- R0 = (FRET0 − FRET_bg) / (CFP0 − CFP_bg)、F0 = F0 − F_bg。

使われた値は **Log** ウィンドウ（`R0 = …`）と、出力画像の Info に記録されます。

---

## 6. バックグラウンド除去

バックグラウンド除去は [Subtract Background Plus](https://github.com/yugo8849/subtract-background-plus) プラグインで、IMD が必要とするタイムポイントの全スライスに対して行います。このプラグインが入っていない状態で *Subtract background* をオンにすると、IMD は何も処理せずにエラーで止まります。

| パラメータ | 目安 |
|---|---|
| **BG method** | 多くのデータは *Sliding paraboloid*（初期値、高速）で十分です。構造のあるバックグラウンドには *Rolling ball* や *Morphological opening* も試せます。 |
| **BG radius** | バックグラウンドでない最大の対象物（最大の細胞や細胞塊）より大きくします。小さすぎるとシグナルの一部が削られます（細胞が中抜けに見えます）。 |
| **BG smoothing sigma** | バックグラウンド推定の前に画像を平滑化し、ノイズで推定値が下がるのを防ぎます。1〜2 px が一般的です。 |

**注意点。**

- **コンフルエントな細胞。** 細胞が視野のほとんどを覆っていると、半径ベースの方法では細胞自体がバックグラウンドとして扱われることがあります。まず1フレームで、Subtract Background Plus の *Create background* オプションでバックグラウンドを確認してください。
- **小さなオフセットが残る。** これらの方法は画像の下側の包絡線を推定するので、各チャンネルにノイズ程度の正のオフセットが残ります。とても暗い細胞の比に影響するため、定量は細胞のない領域の ROI でバックグラウンドを引いた元データで行う理由の一つになります。

---

## 7. 色と明るさ

### 7.1 色の範囲と LUT

- **Ratio max / min**（Ratio）または **Delta max / min**（dR/R0, dF/F0）：min 未満は LUT の最初の色、max を超えると最後の色になります。LUT は 256 の等幅の区間に分かれています。
- 範囲はデータを見て決めます。刺激前と刺激後のタイムポイントでテストモードを使ってください（10章）。範囲が広すぎると変化が見えず、狭すぎると色が飽和します。
- **LUT**：*Image > Lookup Tables* にある LUT（組み込みと `luts/` フォルダ）がすべて表示されます。初期値は Fiji の *physics* で、素の ImageJ に *physics* がない場合は *Fire* になります。

### 7.2 明るさ

- **Brightness source**（レシオ系モード）：
  - *CFP (Donor)* — 初期値。分母なので、CFP が暗い（比がノイジーな）画素が暗くなります。
  - *FRET* — アクセプター側のシグナルのほうが良い場合。
  - *Average (CFP+FRET)/2* — S/N が良くなります。
  - dF/F0 では常に F を使います。
- **Intensity min**：バックグラウンドのノイズより少し上に設定すると、バックグラウンドが黒になります。
- **Intensity max**：画素が最大輝度になる強度。これより明るい画素は頭打ちになります。飽和させたくない最も明るい細胞を基準に決めてください。
- **Donor threshold**（レシオ系モード）：バックグラウンド除去後の CFP がこの値を超えない画素は黒になります（CFP ≤ 0 の画素は常に黒）。明るさを FRET や平均から取る場合は、CFP のバックグラウンドノイズ程度に設定してください。そうしないと、CFP がほぼゼロの画素で比が極端に大きくなり、最大の色で表示されます。明るさを CFP から取る場合は *Intensity min* が同じ役割を果たすので、0 のままで構いません。

### 7.3 黒くなる画素の条件

次のいずれかに当てはまる画素は黒になります。

1. 明るさが *Intensity min* 以下；
2. （レシオ系モード）CFP が 0 以下、または *Donor threshold* 以下；
3. 値が計算できない（ゼロ除算など）。

---

## 8. 明るさの時間方向の正規化

### 8.1 目的

応答すると明るさ自体が大きく変わるセンサーがあります。強度の範囲を固定すると、刺激前は暗すぎ、刺激後は飽和してしまいます。明るさの正規化は、各タイムポイントの **明るさ** を **参照タイムポイント** に合わせて調整します。**色（比、dR/R0、dF/F0）は変わりません。**

![明るさの正規化のデモ](images/brightness_normalization_demo.png)

*図2. 合成データ：細胞の2/3が応答し（t = 4 の刺激後に比 1.2 → 1.8、明るさ ×3〜×6）、1/3 は変化しません。行：正規化なし、ヒストグラムマッチング、Gain only。参照タイムポイントは 1〜3、画像全体。*

### 8.2 2つの方法

| | Histogram matching | Gain only (match 99th percentile) |
|---|---|---|
| 処理 | 各タイムポイントについて、対象領域の明るさの分布を参照タイムポイントの分布に写像（分位点写像）。 | 各タイムポイントに係数を1つ掛ける。係数は、領域内の 99 パーセンタイルが参照と一致するように決める。 |
| フレーム内 | 非線形（分布全体を揃える）。 | 線形（フレーム内の相対的な明るさは保たれる）。 |
| 細胞面積の変化への強さ | **弱い**（8.4参照）。 | 強い（細胞が領域の 1% 以上を占めていれば）。 |
| 向いている場面 | 視野が安定している（同じ細胞で、細胞面積がほぼ一定）。 | 細胞が移動・分裂・伸展する。または「明るさは線形に再スケールしただけ」と言いたい場合。 |

### 8.3 設定

- **Match region**
  - *Whole image*：全画素から変換を計算します。
  - *ROI*：ROI 内だけから変換を計算し、それを **フレーム全体** に適用します。ROI の値の範囲を外れる画素には、曲線の端のゲインで外挿します。ROI 内の細胞の明るさは時間方向で保たれ、それ以外の細胞はそれに対して相対的に変わります。
- **Reference timepoints**（first/last）：通常は刺激前のフレーム。1〜最終タイムポイントにすると、ムービー全体を参照にします。
- **Intensity max/min は参照タイムポイント基準の値**：参照タイムポイントを見るつもりで設定してください。
- **Z スタック**：タイムポイントごとに、全 z スライスをまとめて1つの変換を計算します。
- Log には参照の中央値と 99 パーセンタイル、（Gain only では）ゲインの範囲が出力されます。

### 8.4 限界 — 正規化したムービーを使う前に必ず読んでください

1. **タイムポイント間で明るさは比較できなくなります。** 正規化したムービーの明るさの変化を解釈しないでください。図の説明文には、明るさを正規化したことを書いてください。
2. **変化していない細胞が暗く（または明るく）なります。** 一部の細胞だけが明るくなる場合、フレーム全体の正規化では、ほかの細胞も一緒に縮められます（図2の2〜3行目の紫の細胞）。明るさを一定に保ちたい細胞に ROI を置いてください。
3. **ヒストグラムマッチングは、領域の構成が一定であることを前提にしています。** 細胞が占める割合が増えると（例：20% → 40%）、変化していない細胞の画素がバックグラウンド側に押し込まれます。細胞に ROI を置くか、*Gain only* を使ってください。

---

## 9. ROI

**どの画像に描くか。** FRET 画像（画像2枚の入力）、マルチチャンネル画像（マルチチャンネル入力）、F 画像（dF/F0）に描きます。

**使える ROI。** 面積をもつ ROI ならどれでも：矩形、楕円、多角形、フリーハンド、複合 ROI。複数の細胞を使うときは、ROI Manager に追加して選択し、*More >> OR (Combine)* で結合してから IMD を実行します。

**ROI が必要な場面。** ROI ベースラインのときと、*Match region = ROI* で正規化するとき。

**IMD が ROI を取得する方法：**

| 状況 | 動作 |
|---|---|
| 開始時に画像に面積 ROI がある | ベースラインと正規化の **両方** にその ROI を使用。確認なし。 |
| ROI なし、必要な ROI が1つ | ROI を描くよう求められます（"IMD - ROI for …" ウィンドウ）。描いたら OK。 |
| ROI なし、2つとも必要 | 2回求められます。2回目は1回目の ROI が表示された状態で始まるので、そのまま OK を押せば同じ ROI を使います。 |
| マクロから実行、2つとも必要、ROI なし | ベースライン用の ROI を求められ、それが正規化にも使われます。 |

確認ウィンドウで Esc を押すと中止します。入力画像が ROI で切り抜かれることはありません。

---

## 10. テストモードと条件出しの手順

**テストモード** は **Test timepoint** だけを描画します。ベースラインと参照タイムポイントは通常どおり使うので、テスト画像は本番の同じタイムポイントと同一になります。

推奨手順：

1. **バックグラウンドと明るさ。** テストモードで刺激前のタイムポイントを、バックグラウンド除去オンで描画。バックグラウンドが黒になるまで *Intensity min* を上げ、最も明るい細胞が頭打ちにならないよう *Intensity max* を決めます。
2. **色の範囲。** 刺激後（と刺激前）のタイムポイントをテスト。応答が見えて、かつ飽和しないよう色の範囲を調整します。
3. **明るさが時間で大きく変わる？** 刺激前に暗すぎる、または刺激後に飽和する場合は、刺激前のフレームを参照にして明るさの正規化をオンにし、両方のタイムポイントをもう一度テストします。
4. **本番。** *Test mode* のチェックを外して実行します。

---

## 11. 出力

RGB 画像が開きます。Z と T の次元は保持されます（Z + T ならハイパースタック）。

| 表示 | タイトル |
|---|---|
| Ratio | `IMD-Rmax<max>-Rmin<min>-Dmax<int max>-Dmin<int min>-<LUT>` |
| dR/R0 | `NIMD-dRR0-max<max>-min<min>-<LUT>` |
| dF/F0 | `NIMD-dFF0-max<max>-min<min>-<LUT>` |

末尾の記号：`-HM`（ヒストグラムマッチング）、`-GAIN`（Gain only）、`-test-t<n>`（テストモード）。

入力、表示モード、R0/F0、色と強度の範囲、LUT、バックグラウンドと正規化の設定など、**すべてのパラメータ** が画像の Info（*Image > Show Info…*）に保存されます。TIFF で保存すれば残ります。

保存と仕上げ：

- *File > Save As > Tiff…* ならすべての情報が残ります。
- ムービーは *File > Save As > AVI…*。
- スケールバー：*Analyze > Tools > Scale Bar…*、時刻表示：*Image > Stacks > Label…*。

---

## 12. マクロとバッチ処理

IMD はすべてマクロに記録できます。*Plugins > Macros > Record…* を開始して IMD を一度実行し、記録された行をコピーしてください。画像タイトルに空白が含まれる場合は、`fret=[cell 1.tif]` のように角括弧で囲みます。

**Ratio＋ヒストグラムマッチング**

```javascript
run("Intensity Modulated Display",
    "display=[Ratio (R = FRET/CFP)] ratio_input=[Two separate images] baseline=[ROI (pre-stimulus mean)] "
  + "brightness=[Histogram matching] match=[Whole image] fret=FRET cfp=CFP subtract "
  + "bg_method=[Sliding paraboloid (separable, fast)] bg_radius=50 bg_smoothing=2 "
  + "ratio_max=2 ratio_min=1 lut=Fire brightness_source=[CFP (Donor)] intensity_max=4000 intensity_min=100 "
  + "donor_threshold=0 reference_first=1 reference_last=5 test_timepoint=1 multi-threaded");
```

**dR/R0＋ROI ベースライン** — 先に ROI を置いておけば、確認ウィンドウは出ません：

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

**バッチ：フォルダ内のマルチチャンネル TIFF をすべて処理**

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

補足：

- 省略したオプションは現在の値（前回の値）のままになります。チェックボックスはオフなら書かないだけです（例：`subtract` を書かなければバックグラウンド除去はオフ）。
- バッチ用マクロでは `save` を書かないでおくと、保存済みの設定が書き換わりません。
- キーの一覧は [付録A](#付録aマクロのオプションキー) にあります。

---

## 13. 設定の保存と、v2 / Normalized IMD からの移行

**設定の保存場所。** *Save parameters* がオンなら、ユーザーごとに ImageJ の設定ファイル `IJ_Prefs.txt` に保存されます（`imd.` で始まるキー）。

- Windows / Linux：`~/.imagej/IJ_Prefs.txt`（Windows では `C:\Users\<ユーザー名>\.imagej\`）
- macOS：`~/Library/Preferences/IJ_Prefs.txt`
- 例外：ImageJ/Fiji のフォルダ自体に `IJ_Prefs.txt` がすでにある場合（ポータブル運用など）は、そのファイルが使われます。

このファイルは ImageJ の終了時に書き込まれます。IMD の設定をリセットするには、ImageJ を終了してから、このファイルの `.imd.` で始まる行を削除してください。

**v2.x / Normalized IMD 1.x からの移行。**

- ImageJ フォルダにある旧ファイル `IMD_parameters.txt` / `NIMD_parameters.txt` は、v3.0 の初回実行時に自動で取り込まれます（Log に表示されます）。
- 古い jar は削除してください（2章）。
- **v2.x や Normalized IMD で記録したマクロは記録し直してください。** オプションキーが変わっています。
- リポジトリにある旧マクロ `Intensity_Modulated_Display.ijm` は引き続き動きますが、dR/R0、dF/F0、正規化の機能はありません。

---

## 14. メッセージとトラブルシューティング

### 14.1 エラーメッセージ

| メッセージ | 原因と対処 |
|---|---|
| *Background subtraction is enabled, but the "Subtract Background Plus" plugin is not installed.* | Subtract Background Plus を入れるか、*Subtract background* をオフにしてください。何も処理されていません。 |
| *Could not load the LUT "…".* | LUT ファイルがない、または読めません。別の LUT を選んでください。 |
| *Please open at least 2 images (FRET and CFP).* / *Please open an image first.* | 開始前に入力画像を開いてください。 |
| *RGB images are not supported.* | RGB のスナップショットではなく、グレースケールの各チャンネルを使ってください。 |
| *"…" has only 1 channel(s). Need at least 2.* | 1チャンネル画像に *Single multi-channel stack* を選んでいます。*Two separate images* を使うか、*Image > Properties…* でチャンネルとスライスを確認してください。 |
| *Channel numbers must be between 1 and N.* / *Acceptor and donor channels must be different.* | チャンネル番号を確認してください。 |
| *A selected image has several channels.* | *Two separate images* では各画像が1チャンネルである必要があります。*Single multi-channel stack* を使ってください。 |
| *FRET and CFP must have the same width, height and number of slices.* | 2枚の画像のサイズが一致していません。 |
| *Please select different images for FRET and CFP.* | 同じ画像が2回選ばれています。 |
| *Ratio/Delta max must be greater than min.* / *Intensity max must be greater than Intensity min.* / *BG radius must be > 0.* | 値を直してください。 |
| *No area ROI was provided for …* | 確認ウィンドウが出たら、面積 ROI（線や点ではなく）を描いてください。 |
| *Could not obtain a valid R0 (or F0)…* | ベースライン ROI にシグナルがない（CFP の合計 ≤ 0）、または固定値から R0 ≤ 0 になっています。ROI を細胞の上に置くか、FRET0/CFP0 を確認してください。 |
| *CFP0 − CFP_bg must be > 0.* | 固定値の CFP0 が推定バックグラウンドより大きくありません。バックグラウンド除去前の生の ROI 平均を入力してください。 |
| *The histogram-matching ROI contains no pixels.* / *The reference timepoints contain no valid pixels.* | ROI と参照タイムポイントを確認してください。 |

Log に *"Baseline timepoints 1-10 adjusted to 1-6"* のような注記が出た場合は、範囲がデータの外にあったので切り詰めた、という意味です。

### 14.2 症状から探す

| 症状 | 確認すること |
|---|---|
| 全体（またはほとんど）が黒い | *Intensity min* が高すぎる、*Intensity max* が大きすぎる、*Donor threshold* が高すぎる、バックグラウンドの半径が小さすぎてシグナルが削られている。 |
| バックグラウンドが黒くならない | *Intensity min* を上げる、バックグラウンド除去をオンにする、半径を確認する。 |
| 細胞の縁に色のハロが出る | FRET と CFP の位置がずれています。IMD の前に位置合わせしてください。 |
| 最大の色の点が散らばる | 明るさを FRET/平均から取っていて *Donor threshold* = 0。閾値を CFP のノイズレベルにしてください。 |
| 色がほとんど変わらない | 色の範囲が広すぎます。刺激前後のタイムポイントでテストモードを使い、値を確認してください。 |
| 刺激前に暗すぎる／刺激後に飽和する | 明るさの正規化を使ってください（8章）。 |
| 正規化したムービーで、応答しない細胞が刺激後に暗くなる | フレーム全体を正規化した場合は想定どおりの挙動です（8.4）。明るさを保ちたい細胞に ROI を置いてください。 |
| 遅い | 条件出しはテストモードで。最も時間がかかるのはバックグラウンド除去です。 |
| メモリ不足 | 開いている画像に加えて、入力の約 2〜3 倍のメモリが必要です。*Edit > Options > Memory & Threads* で増やすか、ムービーを切り出し・分割してください。 |
| "Normalized IMD" のメニューが2つある | 古い `Normalized_IMD*.jar` が `plugins/` に残っています。削除してください。 |

---

## 15. 論文で IMD 画像を使うとき

読者が画像を再現できるよう、処理内容を記載してください。値はすべて出力画像の Info（*Image > Show Info…*）にあります。Methods の記載例（英語）：

> Intensity-modulated display images were generated with the IMD plugin (v3.0.0) for Fiji
> (https://github.com/yugo8849/imd-imagej). Background was subtracted with Subtract Background
> Plus (sliding paraboloid, radius 50 px, smoothing σ = 2 px). The FRET/CFP ratio was mapped to
> colour (range 1.0–2.0, LUT "physics"), and the background-subtracted CFP intensity to brightness
> (range 100–4000).

明るさの正規化を使った場合は、たとえば次を追加します：

> Brightness was normalized across timepoints by histogram matching to timepoints 1–5; brightness
> is therefore not comparable between timepoints.

比の定量値は IMD 画像ではなく、元データから求めてください。

---

## 付録A：マクロのオプションキー

空白を含む選択肢の値は、`display=[dR/R0 (relative ratio change)]` のように角括弧で囲みます。

**モード選択ダイアログ**

| キー | 値 |
|---|---|
| `display` | `Ratio (R = FRET/CFP)` · `dR/R0 (relative ratio change)` · `dF/F0 (single channel)` |
| `ratio_input` | `Two separate images` · `Single multi-channel stack` |
| `baseline` | `ROI (pre-stimulus mean)` · `Fixed value` |
| `brightness` | `None` · `Histogram matching` · `Gain only (match 99th percentile)` |
| `match` | `Whole image` · `ROI` |

**メインダイアログ**

| キー | 使う場面 | 値 |
|---|---|---|
| `fret`, `cfp` | 画像2枚 | 画像タイトル |
| `multi-channel`, `acceptor`, `donor` | マルチチャンネル | 画像タイトル、チャンネル番号 |
| `image`, `f_channel` | dF/F0 | 画像タイトル、チャンネル番号 |
| `fret0`, `cfp0` / `f0` | 固定値ベースライン | 生の値 |
| `baseline_first`, `baseline_last` | dR/R0, dF/F0 | タイムポイント |
| `subtract` | チェックボックス | 書けばオン |
| `bg_method` | | `Sliding paraboloid (separable, fast)` · `Rolling ball (full resolution)` · `Morphological opening (flat disk)` |
| `bg_radius`, `bg_smoothing` | | ピクセル |
| `ratio_max`, `ratio_min` | Ratio | 数値 |
| `delta_max`, `delta_min` | dR/R0, dF/F0 | 数値 |
| `lut` | | LUT 名 |
| `brightness_source` | Ratio, dR/R0 | `CFP (Donor)` · `FRET` · `Average (CFP+FRET)/2` |
| `intensity_max`, `intensity_min` | | 数値 |
| `donor_threshold` | Ratio, dR/R0 | 数値 |
| `reference_first`, `reference_last` | 正規化 | タイムポイント |
| `test`, `test_timepoint` | | チェックボックス、タイムポイント |
| `multi-threaded`, `save` | チェックボックス | 書けばオン |

---

## 付録B：計算式

バックグラウンド除去後の FRET を `A`、CFP を `D`（または F）、明るさの値を `B`（Brightness source から取り、必要なら正規化 `N_t` を適用）、色の範囲を `[c_min, c_max]`、強度の範囲を `[i_min, i_max]`、LUT を `L[0..255]` とすると：

```
value  = A / D                 (Ratio)
       = (A / D) / R0 − 1      (dR/R0)
       = F / F0 − 1            (dF/F0)

index  = clamp( floor( 256 · (value − c_min) / (c_max − c_min) ), 0, 255 )
k      = clamp( (N_t(B) − i_min) / (i_max − i_min), 0, 1 )
pixel  = round( L[index] · k )      R, G, B それぞれ
pixel  = 黒  （k = 0、またはレシオ系で D ≤ max(0, donor threshold)、または value が定義できない場合）
```

ベースライン：

```
R0 (ROI)   = ベースラインタイムポイント t についての平均  ( Σ_ROI A_t / Σ_ROI D_t )
F0 (ROI)   = ベースラインタイムポイント t についての平均  mean_ROI F_t
R0 (固定値) = (FRET0 − FRET_bg) / (CFP0 − CFP_bg)
F0 (固定値) = F0 − F_bg
```

正規化（タイムポイント t、対象領域 Ω、参照タイムポイント T_ref）：

```
Histogram matching:  N_t(x) = Q_ref( F_t(x) )      F_t = t における Ω 内の B の累積分布、Q_ref = T_ref・Ω 内の B の分位点関数
Gain only:           N_t(x) = x · q99_ref / q99_t   q99 = Ω 内の B の 99 パーセンタイル
```
