# cbr-mp4
承認: 2026-12-05
実装: 2026-12-05 7bea549

## 目的
Clear Block Render の録画を、Discord・X・スマホなどでそのまま再生できる MP4 でも保存できるようにする。録画した動画をそのまま人に見せたいプレイヤーが使う。MP4 は透過を保てないので、透過していた部分は背景色で塗る。

## ふるまい
- Clear Block Render の画面(Clear Block Render Screen のホットキーで開く TweaksConfigScreen の cbr モード。title は `Clear Block Render`)の Rec Option タブの `Format` に、選択肢 `MP4 (H.264)` が増える。
  - 並びは `WebM (VP9)` → `MOV (ProRes 4444)` → `MP4 (H.264)`。値の欄の左 1/3 より右を左クリックすると次、左 1/3 の左クリックか右クリックで前に回る。`MP4 (H.264)` の次は `WebM (VP9)` に戻る。
  - 既定は今のまま `WebM (VP9)`。
  - 設定ファイル `asutantweaks.json` には `cbr_format` の値 `mp4_h264` として保存される。
- Rec Option タブの `Format` の次の行(`FFmpeg Path` の前)に、文字列の設定 `MP4 Background` が増える。既定は `#000000`。Format がどれでも表示する。
- Format が `MP4 (H.264)` のとき、録画(Clear Block Render Rec のホットキーで始めて止める録画と、Record 1 Turn のボタンの 1 周の録画)は次のようになる。
  - ファイルは今と同じ `clear_block_render/` に `yyyyMMdd_HHmmss.mp4` の名前で保存される。
  - コーデックは H.264(libx264)、画素の形式は yuv420p。
  - 透明な部分は `MP4 Background` の色で塗る。半透明の部分は、その色と画素の不透明度に応じて混ぜる(ffmpeg の overlay で、背景の単色の画の上に録画の画を重ねる)。
  - `MP4 Background` が正しい形(`#` と 16 進数 6 桁)でないときは、黒(`#000000`)で塗る。
  - 動画の幅と高さは、それぞれ偶数に切り捨てる(Width 1921 なら 1920、1920 なら 1920 のまま)。切り捨てた 1px は、画の右端と下端を削る。
  - 録画の速さ(FPS・Playback Speed)の扱いは今と同じ。
- Format が `WebM (VP9)` と `MOV (ProRes 4444)` のときは、今と同じ(透過あり、幅と高さは切り捨てない、ffmpeg に渡す引数も今と同じ)。
- FfmpegEncoder が起動する ffmpeg のコマンドは、形式によらず `FfmpegCommand.build` の結果をそのまま使う。
- ffmpeg を起動できないとき、途中で ffmpeg が止まったとき(libx264 の無い ffmpeg など)は、今と同じメッセージを HUD に出す。MP4 専用のメッセージは足さない。
- 保存の後にクリップボードへ写す動き(Record 1 Turn の後の `Saved %s and copied it to the clipboard`)は今と同じで、MP4 のファイルが写る。

## 公開 API
- `org.asutarisucu.core.FfmpegCommand`(pure Java。Minecraft・Fabric・このプロジェクトのほかのパッケージに頼らない)
  - `public static int evenFloor(int size)`: `size` を偶数に切り捨てる。偶数ならそのまま、奇数なら 1 引く。`size` は 64〜7680 の範囲で呼ばれる
  - `public static String parseBackground(String text)`: `MP4 Background` の文字列を、ffmpeg に渡す 16 進 6 桁の大文字(`#` 無し)にする
    - 前後の空白を除いてから見る
    - `#` で始まり、その後ろがちょうど 6 文字の 16 進数字(`0-9`、`a-f`、`A-F`)なら、その 6 文字を大文字にして返す
    - それ以外(`null`、空文字、`#` が無い、桁が 6 でない、16 進数字でない文字がある)は `"000000"` を返す
  - `public static double inputRate(int fps, double speed)`: ffmpeg の入力の速さ。`fps * speed` と `1.0` の大きい方(今の FfmpegEncoder の `Math.max(1.0, fps * speed)` と同じ)
  - `public static List<String> build(String ffmpegPath, String format, int width, int height, double inputRate, String background, String outputPath)`: FfmpegEncoder が起動する ffmpeg のコマンドの全部を、この順の `List<String>` で返す
    - `ffmpegPath` が `null` か空白だけなら `ffmpeg`、それ以外はそのまま先頭に置く
    - `format` は `webm_vp9`、`mov_prores`、`mp4_h264` のどれか(`VideoFormat` の定数名の小文字)。ほかの値と `null` は `IllegalArgumentException`
    - `width`・`height` は設定の Width・Height(切り捨てる前)。`background` は設定 `MP4 Background` の文字列そのまま(`build` の中で `parseBackground` を通す。`mp4_h264` のときだけ使う)
    - `R = String.format(Locale.ROOT, "%.4f", inputRate)`、`W = evenFloor(width)`、`H = evenFloor(height)`、`BG = parseBackground(background)` として、並びは次のとおり
    - 入力の側(どの形式も同じ): `<ffmpegPath>`、`-y`、`-f`、`rawvideo`、`-pixel_format`、`rgba`、`-video_size`、`<width>x<height>`、`-framerate`、`<R>`、`-i`、`-`
    - 続けて、`webm_vp9` のとき: `-vf`、`vflip`、`-c:v`、`libvpx-vp9`、`-pix_fmt`、`yuva420p`、`-b:v`、`0`、`-crf`、`24`、`-deadline`、`realtime`、`-cpu-used`、`8`、`-row-mt`、`1`
    - `mov_prores` のとき: `-vf`、`vflip`、`-c:v`、`prores_ks`、`-profile:v`、`4444`、`-pix_fmt`、`yuva444p10le`
    - `mp4_h264` のとき: `-filter_complex`、`color=c=0x<BG>:s=<W>x<H>:r=<R>[bg];[0:v]vflip,crop=<W>:<H>:0:0[fg];[bg][fg]overlay=shortest=1,format=yuv420p`、`-c:v`、`libx264`、`-preset`、`veryfast`、`-crf`、`20`、`-pix_fmt`、`yuv420p`、`-movflags`、`+faststart`
    - 最後に `<outputPath>`

## 識別子と文字列
- `VideoFormat` の定数: `MP4_H264`(拡張子 `mp4`)。`MOV_PRORES` の後に置く。ffmpeg の引数は `FfmpegCommand.build` に移す
- 設定: `cbr_mp4_background`(StringConfig、既定 `#000000`)。`Configs.Generic.CBR_MP4_BACKGROUND`。`options` に登録し、`ConfigEntries.cbrRecOptions()` の `CBR_FORMAT` の次に置く
- 言語ファイル(en_us.json):
  - `asutantweaks.enum.videoformat.mp4_h264`: `MP4 (H.264)`
  - `asutantweaks.option.cbr_mp4_background`: `MP4 Background`
  - `asutantweaks.option.cbr_mp4_background.detail`: `Background color of MP4 videos, as #RRGGBB. MP4 cannot keep transparency, so transparent parts are filled with this color and translucent parts are blended with it. Any other value uses black.`
  - `asutantweaks.option.cbr_format.detail` を `WebM (VP9) plays in browsers. MOV (ProRes 4444) is for video editors. Both keep transparency. MP4 (H.264) plays almost anywhere but cannot keep transparency, so its background is filled with MP4 Background.` に変える
- 言語ファイル(ja_jp.json):
  - `asutantweaks.enum.videoformat.mp4_h264`: `MP4 (H.264)`
  - `asutantweaks.option.cbr_mp4_background.detail`: `MP4の動画の背景色を#RRGGBBで指定します。MP4は透過を保てないため、透明な部分をこの色で塗り、半透明の部分はこの色と混ぜます。形が正しくないときは黒になります。`
  - `asutantweaks.option.cbr_format.detail` を `WebM (VP9)はブラウザで再生できます。MOV (ProRes 4444)は動画編集ソフト向けです。どちらも透過を保ちます。MP4 (H.264)はほとんどの環境で再生できますが透過を保てないため、背景をMP4 Backgroundの色で塗ります。` に変える
  - ほかの設定と同じく、名前(`asutantweaks.option.cbr_mp4_background`)は ja_jp.json に置かない
- 画面: `TweaksConfigScreen`。Clear Block Render の画面は title `Clear Block Render`、設定画面は title `AsutanTweaks Config`
- キー: `K`(シナリオの中で Clear Block Render Screen に割り当てる)、`Escape`。どちらも手順 5 で確かめた。Clear Block Render Screen のホットキーは `input` の `press` の後 200 ms 待ってから `release` で押したときだけ効き、`key`(と `hold`)では効かない(2026-12-05、1.19.4 で確かめた)
- 文字(シナリオで使う。手順 5 で `ui` に出ることを確かめたもの): `Mods`、`Done`(ModsScreen)、`Hotkeys`、`Search`、`×`(TweaksConfigScreen)、`Press keys`、`Hotkey: K`(ホットキーの割り当て)、`Rec Option`、`Format`、`WebM (VP9)`、`MOV (ProRes 4444)`。この仕様で足す文字は `MP4 (H.264)`、`MP4 Background`、`#000000`
- 文字の無い要素: ModsScreen の `texturedbuttonwidget` の index 1(AsutanTweaks の設定ボタン)
- 文字では選べない要素: 設定画面の Hotkeys タブで `Clear Block Render Screen` を検索し 1 秒待った後の、割り当ての欄の文字。`ui` の木の種類 `text` の index 13(欄の文字は割り当てによって `None` か `K` になるので、文字では選べない)。2026-12-05 に 1.19.4 で、S1 の手順 1〜2 の並びのまま流し、この要素を押すと `Press keys` が出ることを確かめた
  - そのときの `text` の並び: 0 `AsutanTweaks`、1 `ALL`、2 `Features`、3 `Options`、4 `Hotkeys`、5 `×`、6 `Details`、7〜9 Details の既定の 3 行、10 `Appearance`、11 検索欄の `Clear Block Render Screen`、12 `Clear Block Render S...`(行の名前)、13 割り当ての欄(`None` か `K`)

## 受け入れ条件

### 単体テスト
U1〜U9 は `FfmpegCommand` の値だけを見る。U10〜U12 は本物の ffmpeg を動かす。

- U1: `evenFloor` は、`64` → `64`(下限、偶数)、`65` → `64`(下限のすぐ上、奇数)、`1919` → `1918`、`1920` → `1920`(正常値)、`4319` → `4318`、`4320` → `4320`(高さの上限)、`7679` → `7678`、`7680` → `7680`(幅の上限)を返す
- U2: `parseBackground` は、正しい形の値で次を返す
  - `"#000000"` → `"000000"`
  - `"#FF8800"` → `"FF8800"`
  - `"#ff8800"` → `"FF8800"`(小文字は大文字に)
  - `"#a1B2c3"` → `"A1B2C3"`
  - `"  #00FF00  "` → `"00FF00"`(前後の空白を除く)
- U3: `parseBackground` は、正しくない形の値で `"000000"` を返す
  - `null`、`""`、`"   "`
  - `"#12345"`(5 桁)、`"#1234567"`(7 桁)、`"#FFFF8800"`(8 桁)
  - `"FF8800"`(`#` 無し)、`"##FF8800"`
  - `"#GG0000"`、`"#FF 800"`
  - `"red"`
- U4: `inputRate` は、`(30, 1.0)` → `30.0`、`(30, 0.5)` → `15.0`、`(30, 2.0)` → `60.0`、`(3, 0.5)` → `1.5`、`(2, 0.5)` → `1.0`(ちょうど境界)、`(1, 0.5)` → `1.0`(境界より下は 1.0)
- U5: `build("ffmpeg", "mp4_h264", 1920, 1080, 30.0, "#FF8800", "C:/out/a.mp4")` は、次の 25 個をこの順で返す
  `ffmpeg`、`-y`、`-f`、`rawvideo`、`-pixel_format`、`rgba`、`-video_size`、`1920x1080`、`-framerate`、`30.0000`、`-i`、`-`、`-filter_complex`、`color=c=0xFF8800:s=1920x1080:r=30.0000[bg];[0:v]vflip,crop=1920:1080:0:0[fg];[bg][fg]overlay=shortest=1,format=yuv420p`、`-c:v`、`libx264`、`-preset`、`veryfast`、`-crf`、`20`、`-pix_fmt`、`yuv420p`、`-movflags`、`+faststart`、`C:/out/a.mp4`
- U6: `build("ffmpeg", "mp4_h264", 1921, 1081, 7.5, "red", "b.mp4")` は、`-video_size` の次が `1921x1081`(入力は切り捨てない)、`-framerate` の次が `7.5000`、`-filter_complex` の次が `color=c=0x000000:s=1920x1080:r=7.5000[bg];[0:v]vflip,crop=1920:1080:0:0[fg];[bg][fg]overlay=shortest=1,format=yuv420p`(幅も高さも切り捨てる。正しくない色は黒)。`build("ffmpeg", "mp4_h264", 65, 64, 45.0, "#00ff00", "c.mp4")` の `-filter_complex` の次は `color=c=0x00FF00:s=64x64:r=45.0000[bg];[0:v]vflip,crop=64:64:0:0[fg];[bg][fg]overlay=shortest=1,format=yuv420p`(幅だけ切り捨てる)
- U7: `build("ffmpeg", "webm_vp9", 65, 33, 30.0, "#FF8800", "a.webm")` は `ffmpeg`、`-y`、`-f`、`rawvideo`、`-pixel_format`、`rgba`、`-video_size`、`65x33`、`-framerate`、`30.0000`、`-i`、`-`、`-vf`、`vflip`、`-c:v`、`libvpx-vp9`、`-pix_fmt`、`yuva420p`、`-b:v`、`0`、`-crf`、`24`、`-deadline`、`realtime`、`-cpu-used`、`8`、`-row-mt`、`1`、`a.webm` を返す。`build("ffmpeg", "mov_prores", 65, 33, 30.0, "#FF8800", "a.mov")` は `ffmpeg`、`-y`、`-f`、`rawvideo`、`-pixel_format`、`rgba`、`-video_size`、`65x33`、`-framerate`、`30.0000`、`-i`、`-`、`-vf`、`vflip`、`-c:v`、`prores_ks`、`-profile:v`、`4444`、`-pix_fmt`、`yuva444p10le`、`a.mov` を返す(どちらも幅と高さを切り捨てず、背景色を使わない)
- U8: `build` の先頭は、`ffmpegPath` が `null`、`""`、`"   "` のとき `ffmpeg`、`"D:/ffmpeg/bin/ffmpeg.exe"` のとき `D:/ffmpeg/bin/ffmpeg.exe`
- U9: `build` は、`format` が `"gif"`、`"MP4_H264"`(大文字)、`null` のとき `IllegalArgumentException` を投げる

U10〜U12 の共通の手順:
- テストの画: 幅 65、高さ 33(どちらも奇数)の RGBA。1 画素 4 バイト(R、G、B、A の順)、行は上から、各行は左から並べる。色は x だけで決まる(どの行も同じ)
  - x 0〜15: `0,0,0,0`(透明)
  - x 16〜31: `255,0,0,255`(不透明の赤)
  - x 32〜47: `0,0,255,128`(半透明の青)
  - x 48〜64: `255,255,255,255`(不透明の白)
- `build` の `ffmpegPath` は `ffmpeg`(PATH の ffmpeg)、`inputRate` は `30.0`、`background` は `#FF8800`、`outputPath` は JUnit の `@TempDir` の中の `out.<拡張子>`
- その `List<String>` を `ProcessBuilder` でそのまま起動し(標準エラーは捨てる)、標準入力にテストの画を 10 回続けて書いて閉じ、終わるのを 60 秒まで待つ。終了コードは 0
- 出力を `ffprobe -v error -select_streams v:0 -count_frames -show_entries stream=codec_name,width,height,pix_fmt,nb_read_frames -of default=noprint_wrappers=1 <出力>` で読み、`codec_name=`、`width=`、`height=`、`pix_fmt=`、`nb_read_frames=` の行を見る
- 最初の 1 フレームを `ffmpeg -v error [-c:v libvpx-vp9] -i <出力> -frames:v 1 -f rawvideo -pix_fmt rgba -` で RGBA に戻して標準出力から読む(`-c:v libvpx-vp9` は WebM のときだけ。ffmpeg の標準の VP9 のデコーダーはアルファを捨てるため)。画素 (x, y) は `(y * 出力の幅 + x) * 4` バイト目から
- 色は y=2、16、(出力の高さ − 3) の 3 行の x=8、24、40、56 で見る。「±3」は各チャンネルが期待の値との差 3 以内。期待の値は 2026-12-05 に ffmpeg N-114079-ge6d933404f-20240308(D:/ffmpeg/bin)で上の手順を動かして測った値

- U10〜U12 は、始める前に `ffmpeg -version` と `ffprobe -version` を起動し、どちらかが起動できない(`IOException`)か終了コードが 0 でないときは、JUnit の `Assumptions`(`assumeTrue` など)で飛ばす(失敗にしない)。どちらも動くときは、上の手順のどこで外れても失敗にする
- U10(MP4): `build(..., "mp4_h264", 65, 33, ...)` で書き出すと
  - `codec_name=h264`、`width=64`、`height=32`、`pix_fmt=yuv420p`、`nb_read_frames=10`
  - 戻した RGBA は 64×32×4 = 8192 バイト
  - x=8(透明): `254,135,0,255` ±3(背景色 `#FF8800` で塗る)
  - x=24(赤): `253,0,0,255` ±3
  - x=40(半透明の青): `126,65,129,255` ±3(背景色と混ぜた色)
  - x=56(白): `255,255,255,255` ±3
- U11(WebM): `build(..., "webm_vp9", 65, 33, ...)` で書き出すと
  - `codec_name=vp9`、`width=65`、`height=33`、`nb_read_frames=10`(`pix_fmt` はアルファが別に入るため `yuv420p` と出る。見ない)
  - 戻した RGBA は 65×33×4 = 8580 バイト
  - x=8(透明): `0,0,0,0`。アルファはちょうど 0(差を許さない)
  - x=24(赤): `254,0,0,255` ±3
  - x=40(半透明の青): `0,0,255,129` ±3(アルファが残る)
  - x=56(白): `255,255,255,255` ±3
- U12(MOV): `build(..., "mov_prores", 65, 33, ...)` で書き出すと
  - `codec_name=prores`、`width=65`、`height=33`、`pix_fmt=yuva444p12le`、`nb_read_frames=10`
  - 戻した RGBA は 8580 バイト
  - x=8(透明): `0,0,0,0`。アルファはちょうど 0
  - x=24(赤): `255,0,0,255` ±3
  - x=40(半透明の青): `0,0,255,129` ±3
  - x=56(白): `255,255,255,255` ±3

### シナリオ
シナリオは `.mc-toolkit/scenarios/cbr-mp4-s1.json`。版は `1.19.4`。

- S1: Clear Block Render の画面の Format が WebM → MOV → MP4 → WebM と回り、MP4 Background の行が `#000000` で出る
  - setup: client(noop、新しいワールド)、server なし
  - 手順:
    1. `Escape` を押す → `GameMenuScreen` を待つ → `Mods` をクリック → `ModsScreen` を待つ → `texturedbuttonwidget` の index 1 をクリック → title `AsutanTweaks Config` を待つ → 1000 ms 待つ
    2. `Hotkeys` をクリック → 500 ms 待つ → `Search` をクリック → `Clear Block Render Screen` を打つ → 1000 ms 待つ → `Clear Block Render S...` が出る → 種類 `text` の index 13 をクリック → `Press keys` が出る → `K` を押す → `Hotkey: K` が出る
    3. `×` をクリック → `ModsScreen` を待つ → `Done` をクリック → `GameMenuScreen` を待つ → `Escape` を押す → 500 ms 待つ
    4. `K` を `press` する → 200 ms 待つ → `K` を `release` する → title `Clear Block Render` を待つ → 1000 ms 待つ → `Rec Option` をクリック → 500 ms 待つ → `Search` をクリック → `Format` を打つ → 1000 ms 待つ
    5. `WebM (VP9)` が出る → `WebM (VP9)` をクリック → `MOV (ProRes 4444)` が出る → `MOV (ProRes 4444)` をクリック → `MP4 (H.264)` が出る → `MP4 (H.264)` をクリック → `WebM (VP9)` が出る
    6. `Escape` を押す(検索欄を空にする)→ 500 ms 待つ → `Search` をクリック → `MP4` を打つ → 1000 ms 待つ
  - 期待: 手順 5 の各表示のとおり。手順 6 の後、`MP4 Background` と `#000000` が出る

## 決めたこと
- 透過の扱い: MP4(H.264)には透過が無いので、透明な部分を背景色で塗り、半透明の部分は背景色と混ぜる。WebM と MOV は今のまま透過ありにする(開発者の指示)。
- 背景色は設定 `MP4 Background`(`#RRGGBB` の文字列、既定 `#000000`)で変えられる。正しくない形の値では黒にする。小文字の 16 進と前後の空白は受け付ける(仮。打ち間違いで黒になる場面を減らすため)。`#` の無い値と 8 桁(`#AARRGGBB`)は受け付けない(仮。説明文の `#RRGGBB` の形に合わせるため)。
- コーデック: H.264(libx264)と yuv420p、`-preset veryfast`、`-crf 20`、`-movflags +faststart`。録画中に ffmpeg が遅れて画が飛ぶのを減らすため、速さ優先の preset にする。H.265 は再生できない環境があるので使わない。
- 合成は ffmpeg の filter で行う(`color` の単色の画の上に `overlay` で重ねる)。Java 側で画素を混ぜると、書き出しのスレッドの負荷が上がるため。`color` の `r` を入力の速さに合わせ、`shortest=1` で録画の画が終わったら止める(U10 の `nb_read_frames=10` で、フレームの数がずれないことを見る)。混ぜ方は ffmpeg の overlay(ストレートのアルファ)に任せる。
- 奇数の幅と高さ: MP4 のときだけ偶数に切り捨て、右端と下端の 1px を削る(開発者の指示)。設定の Width・Height の値は変えない。
- 表示名は英語・日本語とも `MP4 (H.264)`。選択肢の最後に置き、既定は WebM のまま。
- `MP4 Background` は Format がどれでも表示する(仮。表示を切り替える仕組みが今の画面に無いため)。
- libx264 の無い ffmpeg などで失敗したときは、今のメッセージのまま。MP4 専用のメッセージは足さない。
- 確かめ方(開発者の指示): 手で確かめる項目は置かない。画面はシナリオ S1、書き出しは本物の ffmpeg を動かす単体テスト U10〜U12 で確かめる。そのため、FfmpegEncoder のコマンドの組み立て(入力の側の引数も含めて全部)を `FfmpegCommand.build` に出し、テストは同じコマンドを動かす。
- 本物の ffmpeg のテストは PATH の `ffmpeg` と `ffprobe` に頼り、どちらかが無ければ飛ばす(開発者の指示。ffmpeg の無い環境でビルドする人がいるため)。H.264・VP9 の圧縮で色が少しずれるので、色は ±3 の差を許す。透明な画素のアルファ 0 だけは差を許さない。期待の値は実際に測った値にした(開発者の指示)。ffmpeg の版が変わって値が ±3 を越えてずれたら、測り直して仕様を直す。
- シナリオの Clear Block Render の画面は、シナリオの中で設定画面の Hotkeys タブから Clear Block Render Screen に `K` を割り当てて開く。ホットキーは tick ごとに GLFW のキーの状態を直接読むため、`input` の `key` では効かない。`press` の後 200 ms 待ってから `release` で押す(続けて `release` すると tick の間に離れてしまい、効かなかった。2026-12-05 に確かめた)。割り当ての欄は文字が `None` か `K` で変わるので、`ui` の木の種類 `text` の index 13 で押す(開発者の指示で座標から変えた。この画面は自前の描画で widget を持たず、要素は種類 `text` の描画の文字としてだけ出る。index は手前の文字の数で決まるので、S1 の手順 1〜2 の並び(Details を押さない、検索の文字のまま)を崩さない)。
- クライアントの設定は実行をまたいで残る。S1 は Format を 3 回回して元の `WebM (VP9)` に戻して終わる。途中で止まったときは Format が WebM 以外で残り、次の S1 の手順 5 の最初で外れることがある。
- シナリオ(S1)は 1.19.4 だけで流す。26.2 は Mojang の公式マッピングで画面の名前(GameMenuScreen が PauseScreen になる)や ui の要素の種類が違うため、手順 7 では 26.2 の build だけを確かめ、scenario_run は回さない。26.2 の起動のため、versions/26.2/gradle.properties に loader_version=0.19.3 を足した(開発者の指示。配る jar の要求は fabric.mod.json の ">=0.11.4" のまま)。
- モックは作らない。新しい画面は無く、Clear Block Render の画面に行が 1 つ増えるだけで、その画面には今もモックが無いため。行の文字と並びは S1 で確かめる。
