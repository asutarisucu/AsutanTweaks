# 機能

版は defaultVersion の 1.19.4 で確かめた。機能のトグルはどれも既定で OFF、既定のホットキーは無い(設定画面のパネルか Hotkeys で割り当てる)。

## 設定画面(TweaksConfigScreen)
- 動かし方: B+C を押す。またはゲームメニュー > Mods > AsutanTweaks の設定ボタン
- 結果: TweaksConfigScreen が開く(ui の screen)。タブは ALL / Features / Options / Hotkeys。開くと滑り込むアニメーションがあり、約 1 秒で位置が落ち着く。開いていたタブは static に残り、次に開いたときもそのタブになる
- 画面: mock/TweaksConfigScreen.html(ALL タブ、開いた直後)
- シナリオ: scenarios/config-screen-open-modmenu.json、scenarios/config-screen-close.json、scenarios/config-screen-hotkeys-tab.json、scenarios/config-screen-details.json、scenarios/known-failing/config-screen-open-hotkey.json
- 通らない理由: config-screen-open-hotkey の手順 1 `{"input":{"action":"press","key":"B"}}` が `agent error (400): unknown action press`。~/.mcaitk/dist/0.1.0 の fabric-agent-mc1.19.4.jar が press/release に対応する前のもの(MOD の問題ではない)

## Clear Block Render の画面(TweaksConfigScreen の cbr モード)
- 動かし方: Hotkeys の Clear Block Render Screen(既定は割り当て無し)。シナリオでは K を割り当て、press の後 200 ms 待って release で開く
- 結果: TweaksConfigScreen が title `Clear Block Render` で開く。Rec Option タブの Format は WebM (VP9) → MOV (ProRes 4444) → MP4 (H.264) と回り、その次の行に MP4 Background(既定 #000000)がある。MP4 は透明な部分を MP4 Background の色で塗り、幅と高さを偶数に切り捨てる
- シナリオ: scenarios/cbr-mp4-s1.json
- 通らない理由: モックが無い(既存の画面に行が増えただけのため作っていない)

## Trencher Verify の画面(TweaksConfigScreen の trencher モード)
- 動かし方: Hotkeys の Trencher Verify Screen(既定は割り当て無し)
- 結果: TweaksConfigScreen がタブ Settings で開く
- シナリオ: なし
- 通らない理由: 既定のホットキーが無いため、画面を開けなかった。モックも無い

## 機能のトグル
下の機能は設定画面のパネル(または割り当てたホットキー)で ON/OFF し、切り替えると HUD に「<名前> ON/OFF」が出る(HudLogger。ログには出ない)。
動きの多くは描画か、サバイバルでの手持ちやコンテナの状態に依るため、シナリオ(ui・world・logs)では確かめていない。

| 機能 | 結果 |
|---|---|
| Last Use Cancel | 手のスタックが残り 1 個のとき、ブロックへの右クリックを止める(クリエイティブと、Last Use Blacklist のブロックは除く) |
| Item Restock | 手のアイテムを使い切ったらインベントリから補充する |
| Auto Fill Inventory | 開いたコンテナからインベントリのスタックを補充する |
| Disable Void Dive | 奈落に落ちるのを防ぐ |
| Restriction State Whitelist | Litematica の配置制限で、1 マスに 1 つだけ置けるようにする |
| Simple Item Entity Render / Simple Mob Entity Render / Simple Entity Render Count | 多数のアイテム・モブのエンティティを 1 つにまとめて描き、数を出す。Clear Item Count のホットキーで数を消す |
| Ender Chest Material List | Litematica のマテリアルリストにエンダーチェストの中身を含める |
| Search Block Highlight / Search Container Highlight | 登録したブロック、登録したアイテムを含むコンテナを強調する。Add Highlight Item のホットキーで手のアイテムを登録 |
| Placement / Breaking Update Viewer、Update View Instant Only、Update Suppression View | ブロックを置く・壊すときの更新範囲と、更新抑制の起きうる位置を描く |
| Third Eye / Third Eye Movement | 別のウィンドウに別の視点から世界を描く。WASD 等でそのカメラを動かす |
| Visualise Lazy Entity | lazy チャンクのエンティティをサーバー上の位置に描く |
| Pick Block Ultimate | 距離の制限なしで中クリックのピックブロック。Pick Block State(既定 LEFT_ALT)を押しながらでブロックの状態もコピー |
| WorldEdit GUI | WorldEdit の選択範囲を格子で描く(WorldEdit が要る) |
| Clear Block Render | WorldEdit の選択範囲を動画に書き出す(WebM・MOV は透過あり、MP4 は背景色で塗る) |
| Comparator Signal View | コンパレーターの出力の強さを上面に描く |
| Desktop Drop | 持ったアイテムをウィンドウの外へ出してデスクトップに落とす |

- シナリオ: なし
- 通らない理由: 描画・サバイバルの状態・外部の MOD(WorldEdit、Litematica の配置)に依る動きで、シナリオの条件では確かめられない。仕様書を書くときに個別のシナリオを足す
