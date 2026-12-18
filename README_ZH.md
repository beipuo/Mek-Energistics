# Mek Energistics

[English README](README.md)

Mek Energistics 为 Mekanism 及兼容附属的原版机器提供三种 ME 升级卡，在机器的原生升级槽中安装即可接入 AE2 网络，使用样板供应、被动合成和供料接口。

**旧版本迁移注意事项**：此分支已移除独立 ME 机器、ME 工厂和 ME 工厂安装器。请先备份存档，在 `1.21.1old` 分支移除或替换这些方块，然后再使用新版本加载存档。

## 主要内容

- 为原版 Mekanism 机器提供 ME 样板供应、ME 被动合成和 ME 供料接口升级。
- 根据原生 I/O 配置识别物品、流体、化学品以及额外输入槽。
- 支持原版和附属的不同等级工厂及原生工厂等级升级。
- 机器内置样板总成，可放入编码样板并作为 AE2 合成供应器显示在网络中。
- 支持 AE2 下单后将原料推入机器，并在加工完成后将产物返回 ME 网络。
- 支持连接 AE 网络时使用 AE 能源，同时保留 FE 能源兼容。
- 支持 AE 默认频道传递，机器可参与 AE 网络连接。
- 保留 Mekanism 原版 GUI、侧面配置、自动弹出配置、升级按钮和配置工具交互。
- 在 Mekanism 配置界面中为物品、化学品、流体输出添加 AE 输出开关。
- 支持在 JEI 中查看三种 ME 升级配方，并从 JEI 拖拽供料接口标记。
- 支持 Jade 显示机器 AE 在线状态。
- 提供 ME 样板自动化公共接口，第三方 Mekanism 机器无需再做 ME 方块变体即可接入样板供应器升级。见 [ME 样板自动化接口](docs/me-pattern-automation.zh.md)。

## 配置选项

Mek Energistics 使用 NeoForge 原生模组配置页面：在 Mods 列表中选择 Mek Energistics，然后点击 Config。服务端配置位于 `<存档>/serverconfig/`。

| 选项（键名） | 文件 | 默认值 | 范围 | 说明 |
| --- | --- | --- | --- | --- |
| 样板页数（`patternPages`） | 服务端 | 2 | 1–16 | 每台机器内置样板总成的页数，每页 36 个编码样板槽。**修改后需重新进入存档。** 调小后高位槽位会隐藏，但其中的样板仍保存在机器里。 |
| 优先使用网络能量（`preferNetworkEnergy`） | 服务端 | 开启 | – | 机器连接 AE 网络时，优先消耗 AE 网络（及 Applied Flux）能量，再消耗机器本地 FE 缓冲。关闭后优先使用本地缓冲。 |
| 优先使用 Applied Flux FE（`preferAppliedFluxNetworkFe`） | 服务端 | 关闭 | – | 安装 Applied Flux 时，优先消耗 Applied Flux 存储的 FE，再消耗 AE 网络能量。 |
| 被动合成取料耗电（`passiveCraftingUsesEnergy`） | 服务端 | 关闭 | – | 开启后，ME 被动合成升级从网络取料时消耗 AE 能量。 |

服务端选项按存档保存并同步到客户端，多人游戏中只有服务器管理员可以修改。

## 必需依赖

| 模组 | 最低版本 | 说明 |
| --- | --- | --- |
| Minecraft | 1.21.1 | |
| NeoForge | 21.1.265 | |
| Applied Energistics 2 | 19.2.17 | AE 网络、频道、能源和样板供应能力 |
| Mekanism | 10.7.19 | 原版机器、配方、GUI 和工厂体系 |
| Applied Mekanistics | 1.6.3 | 化学品 AE Key 支持 |

## 兼容模组

| 模组 | 兼容内容 |
| --- | --- |
| JEI | 升级配方和供料接口标记拖拽 |
| Jade | 显示机器是否连接 AE 网络 |
| Mekanism Extras | 支持更高等级工厂安装 ME 升级 |
| Mekanism More Machine（1.4.0+） | 支持扩展机器、大型机器及工厂的 ME 升级 |
| Evolved Mekanism / Evolved Mekanism Extras | 合金炉、化学混合器、固化室、热化器及更高等级工厂 |
| Mekanism Magic | 通过样板自动化接口为其机器提供 ME 升级卡支持 |
| ExtendedAE | 使用石英切割刀在样板访问终端中重命名机器 |
| Applied Flux | 可选支持网络 FE 存储 |
| Mekanism Generators、AE2 JEI Integration、Advanced AE、Omni Cells、Mekanism Unleashed | 可共同加载 |

若已安装某个可选模组但其版本不受支持，对应联动会自动关闭，并在日志中提示（`Mek Energistics integration ... disabled`）。

## 使用说明

1. 在兼容机器的原生升级槽安装 ME 样板供应升级，并连接 AE 网络。
2. 打开机器 GUI，通过样板按钮打开机器内置样板总成。
3. 放入 AE2 编码样板。
4. 在 AE 终端下单。
5. 机器会接收原料、执行对应 Mekanism 配方，并根据配置返回产物。

AE2 合成任务的投料数量由合成 CPU 决定。被动合成倍率只影响被动合成升级，不会再次放大 CPU 交付的原料。

## ME 升级卡

在 Mekanism 机器的原生升级槽中安装以下升级卡：

- **ME 样板供应升级**：使用 AE2 原生样板供应器把原料送入当前机器，包含可接收原料的额外槽。机器按自己的配方加工。拆卡前请取出样板，并等待待发送原料处理完毕。
- **ME 被动合成升级**：需先安装样板供应升级；按间隔直接从 ME 存储提交已安装的样板（间隔 1–72000 tick，单次倍率 1–64；最多装 4 张，每多一张上限翻倍，最高 512）。可设库存目标：低于一个数量时开始，达到另一个数量时停止；可为原料设保留数量；样板可轮流、按顺序或按库存最缺优先执行。
- **ME 供料接口升级**：从 ME 存储为机器保持指定物品、流体和化学品的库存。开启自动下单后，会为网络中没有的材料请求合成。与样板供应升级同时安装时，接口常备一部分原料（如催化剂或化学品），样板只需写其余原料；此时每个输入只保留设定的数量，且最多占一半容量，因此自己写了该原料的样板也能放入。只装接口升级时不运行样板，也不能装被动合成升级。接口中仍有库存时无法拆除。

## 常见问题

| 现象 | 排查方法 |
| --- | --- |
| 附属模组机器不接受 ME 升级卡 | 在日志中搜索 `Mek Energistics integration ... disabled`，说明当前附属模组版本不受支持。 |
| 日志出现 `Skipping invalid encoded pattern` | 该样板已无法解码（例如配方被数据包移除），请重新编码。 |

## 构建与开发环境

使用 JDK 21 和仓库自带的 Gradle Wrapper。Gradle 管理 Maven 依赖。本地模组 JAR 统一放在 `run/mods/`，每个模组只保留一个版本。对 `build.gradle` 中列出的本地覆盖项，Gradle 按文件名前缀选择编译依赖，NeoForge 直接从该目录加载模组。更新时请核对文件名前缀，避免同时加载 Maven 版本。本地 JAR 不随发布包分发。

```powershell
.\gradlew.bat build --no-problems-report                  # 编译、打包
.\gradlew.bat runClient "-Pmekenergistics.debugRuns=true"   # 以 DEBUG 日志启动客户端
```

## 许可协议

代码采用 [MIT 协议](LICENSE)。默认材质和内置可选材质包中的贴图采用 [CC BY-NC-SA 3.0（署名－非商业性使用－相同方式共享）](https://creativecommons.org/licenses/by-nc-sa/3.0/)。详见[材质许可与署名](src/main/resources/META-INF/TEXTURE-LICENSE.txt)。
