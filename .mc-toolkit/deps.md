# 依存

`fabric.mod.json` の `depends` のうち minecraft・fabricloader・java 以外は `fabric-events-interaction-v0` だけで、fabric-api に含まれる(ビルドスクリプトにある)。
ほかの依存はもともと `common.gradle` にあり、版は `versions/<版>/gradle.properties` で決まる。取り元は Modrinth の Maven(`maven.modrinth:*`)と maven.fallenbreath.me。

| 名前 | 版 | 取り元 | 入れ方 | 何に使うか |
|---|---|---|---|---|
| fabric-api | `fabric_version` | Fabric Maven | `common.gradle`(modImplementation / 26.x は implementation) | イベント(fabric-events-interaction-v0 など) |
| Mod Menu | `modmenu_version` | Modrinth Maven | `common.gradle`(同上) | Mods の画面から設定画面を開く(ModMenuImpl) |
| MaLiLib | `malilib_version` | Modrinth Maven | `common.gradle`(modCompileOnly + **modRuntimeOnly**。26.x は compileOnly + runtimeOnly) | masa の MOD の土台。tweakeroo・litematica・item-scroller・tweakermore が要る |
| Tweakeroo | `tweakeroo_version` | Modrinth Maven | `common.gradle`(modImplementation) | 連携 |
| TweakerMore | `tweakermore_version` | Modrinth Maven | `common.gradle`(modImplementation) | 連携(Utiles.tweakerMore) |
| Item Scroller | `itemscroller_version` | Modrinth Maven | `common.gradle`(modImplementation) | 連携 |
| Litematica | `litematica_version` | Modrinth Maven | `common.gradle`(modImplementation) | 配置制限・マテリアルリスト |
| conditional-mixin | `conditionalmixin_version` | maven.fallenbreath.me | `common.gradle`(modImplementation) | 条件付きの mixin |

setup で変えたこと: MaLiLib は compileOnly だけで、runClient に入らず起動が `Incompatible mods found!`(tweakeroo ほかが malilib を要る)で落ちたため、同じ版を `modRuntimeOnly`(26.x は `runtimeOnly`)で足した。
`.mc-toolkit/deps/` に落とした jar は無い。
