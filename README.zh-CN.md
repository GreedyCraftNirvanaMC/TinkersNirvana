# TinkersNirvana

<img src="src/main/resources/tinkersnirvana-logo.png" alt="TinkersNirvana" width="192">

[English](README.md)

**版本 1.21.1-1.0.8 · Minecraft Java 版 1.21.1 · NeoForge**

TinkersNirvana 将《匠魂怀古》移植到 Minecraft 1.21.1。你可以用不同材质的部件组装工具，借助强化定制工具，并使用冶炼炉、工匠储罐和焦黑熔炉加工材料。移植版包含工坊、史莱姆空岛、实用装置、游戏内宝典《匠魂宝典》，以及重新绘制的方块和物品贴图。

## 从 1.0.4 升级

先备份存档，再替换旧版 JAR。模组 ID 和资源命名空间改为 `tconsnirvana`。若没有安装其他使用 `tconstruct` 的模组，读取存档时会识别旧版物品、方块、实体和组件 ID。首次启动时如果新配置文件尚不存在，会复制旧配置到 `config/tconsnirvana-common.toml`。

请更新自定义数据包、资源包和脚本中的旧命名空间。Java 附属需要把模组依赖改为 `tconsnirvana`，Java 包名与 KubeJS 的 `TinkerEvents` 保持原样。版本改动见[更新日志](docs/zh-CN/CHANGELOG.md)。

## 从源码构建

使用 JDK 21 执行 `./gradlew build`。Windows 下执行 `.\gradlew.bat build`。构建生成的模组 JAR 位于 `build/libs/`。

构建时会编译 `src/gametest/` 下的回归测试。执行 `./gradlew runGameTestServer` 或 `.\gradlew.bat runGameTestServer` 即可在独立目录 `run/gameTestServer/` 中运行测试。发布的 JAR 不包含测试类和测试结构模板。

要验证附属联动，先用本体 JAR 构建两个附属，再同时传入它们的运行 JAR。测试服会在独立的 `run/interopGameTest/` 目录中加载 `src/interopTest/kubejs/` 的测试脚本。开发环境还可以使用 `-PintegrationRuntime` 同时加载 KubeJS、JEI 和 Jade。

```sh
./gradlew runGameTestServer -PintegrationRuntime -PtinkersArmoryNirvanaJar=/path/to/armory.jar -PtinkersToolUpgradeJar=/path/to/upgrade.jar
```

## 可选联动

- **JEI 19.25.0.322 或更高版本** 可查询加工配方，并把合成配方填入合成站。最低版本与 KubeJS 2101.7.2-build.381 一致。若服务器修改了通用配置，请在客户端使用相同的值，以获得准确的配方预览。
- **Jade** 可显示设备状态和加工进度。服务端与客户端都安装 Jade 后即可同步这些数据。按 Jade 的详情键可查看分层储液。
- **TinkersToolUpgrade** 可配合 `tconsnirvana-common.toml` 中的 `tools.deconstructXPRequirement` 和 `tools.deconstructLevelRequirement` 限制工具拆解。两项分别检查剩余经验和等级，默认均为 0。查看预览不会消耗经验。

## 开发/魔改

- [KubeJS 材料与词条接口](docs/zh-CN/KUBEJS.md)
- [Java 附属开发接口](docs/zh-CN/TOOL_API.md)
- [将附属部件接入原生工作台](docs/EXTERNAL_PARTS.md)

## 许可证与署名

项目中采用 MIT 许可的部分适用 [MIT 许可证](LICENSE)，另附[中文译文](LICENSE.zh-CN.md)。源自匠魂怀古的代码和资源沿用 [LGPL-3.0-only](third_party/TinkersAntique-LICENSE.txt)，源自 Mantle 的代码和资源沿用 [Mantle 的 MIT 许可证](third_party/Mantle-LICENSE.txt)。Slime Knights 及其贡献者的署名和源自 Minecraft 的美术资源说明见[第三方声明](third_party/NOTICE.md)。
