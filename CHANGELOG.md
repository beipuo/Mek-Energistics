# Changelog

## Unreleased

### English

Features

- ME Passive Crafting Upgrade: an optional stock target per machine. Crafting starts when the network holds less of a pattern's main output than the first number and stops at the second. Work already in the machine counts as stock. Off by default.
- ME Passive Crafting Upgrade: a reserve per machine that stays in the network for every ingredient, and a pattern order: rotate (default), slot order, or lowest stock first.
- ME Supply Interface Upgrade: optional auto-crafting. What the network does not hold at all is ordered from a crafting CPU once half of a slot is used up, so machines can feed each other. A failed order is tried again after 5 seconds, then at growing intervals up to a minute. Off by default.
- The ME Supply Interface and the ME Pattern Provider upgrade can be installed together. The interface keeps some inputs stocked, such as a catalyst or a chemical, and patterns only contain the other ingredients. Passive crafting works with both. Each input holds the configured amount of what the interface supplies, at most half of its capacity, so complete patterns still fit. Queued crafts return to the network when the interface no longer supplies what they lack. The machine then runs on network power, uses the output setting of the pattern window and has both window buttons. Native ME machines need the pattern provider card too; with the interface card alone they run no patterns, as before.
- Up to four ME Passive Crafting Upgrades per machine. One card still allows a multiplier of 64; every further card doubles the limit, up to 512.
- The pattern and interface windows and Jade show what the upgrade is doing or waiting for, such as a missing ingredient, a reached stock target or a full network.
- ME Output Interface Upgrade is now called **ME Supply Interface Upgrade**; the item ID is unchanged. It also supplies fluids and chemicals: right-click a slot of the window with a filled container to mark its contents.
- Memory cards also copy the smart multiplication switch, the passive crafting settings and the interface configuration with its auto-crafting switch, and work on Mekanism and add-on machines with ME upgrades.
- New server option `passiveCraftingUsesEnergy` (off by default): passive crafting pays AE power for the inputs it takes.

Changed behaviour

- Passive crafting and the supply interface pause while the machine's redstone setting switches it off. Outputs and stock that is no longer configured still return to the network. Pulse mode does not pause them.
- Passive crafting no longer waits for the full multiplier: it crafts as many copies as the network and the machine allow.
- An infuser with the interface upgrade keeps the chemical in its tank instead of returning it to the network.

Performance

- Batch sizes of smart pattern multiplication are derived from the free input capacity instead of a doubling search. With two ingredients and 18 input ports one capacity probe took about 10 ms before and takes about 1.5 µs now (synthetic measurement).
- Distributing several ingredients over slots they compete for no longer tries every order of equal slots: about 4.4 ms before, about 0.02 ms now with 9 slots (synthetic measurement).
- Crafting CPU batches are computed once from the CPU inventory, task progress and stored power instead of by repeated trial extraction.
- Blocked queues retry every 2 to 20 ticks while the machine inputs are unchanged and at once when they change. Blocked outputs back off the same way when the network accepts nothing.
- Pattern lookups use hash sets, and changing several pattern slots rebuilds the provider once.

Fixes

- A queued craft that an empty machine cannot accept no longer keeps the machine busy forever. After 10 seconds its inputs return to the ME network and a warning is logged; the crafting job has to be cancelled and restarted (#29, #35).
- Factory tier upgrades keep patterns and ME state for every More Machine advanced factory type (#32).
- Breaking a machine with ME contents no longer crashes (#33).
- Upgrading a machine with the ME Factory Installer in a crafting grid keeps its contents, energy, upgrades and settings.
- ME Alloyer, Solidification Chamber, Thermalizer and Chemixer: patterns inserted in the window reach the pattern provider.
  Patterns inserted before this update are recovered from the old save or item.
- With 8 or more pattern pages and without Evolved Mekanism, reloading a machine no longer puts copies of patterns into its own slots.
- Custom names of 42 standalone ME machines are shown in the pattern access terminal.
- The smart multiplication button shows the real state on every ME machine.
- Third-party machines with ME upgrades keep queued inputs, interface stock and settings when broken and placed again.
- Changing the number of pattern pages no longer wipes the inventory of machines stored as items.
- ME machines react to redstone changes, offer a comparator signal, respect private security when mined, and release radiation when broken like Mekanism's machines.
- The ME Factory Installer refuses machines that hold radioactive chemicals.
- Rotary condensentrators follow mode changes made by configuration card or computer.
- The alloying factory of Evolved Mekanism Extras exposes its second extra input to patterns.

Code structure

- ME blocks share one lifecycle implementation instead of repeating it in about 90 classes.
- Removed the generic machine and ten utility machine classes that no registered block used.

Existing save data and the public API are unchanged. Network packets were added, so client and server must both be updated. The installation recipes use the new type `mekenergistics:machine_installation`.

### 中文

新功能

- ME 被动合成升级：每台机器可设库存目标。网络中样板主产物低于第一个数量时开始合成，达到第二个数量时停止；机器里正在加工的也计入库存。默认关闭。
- ME 被动合成升级：每台机器可设保留数量，每种原料都会在网络中留下这么多；样板顺序可选轮流（默认）、按顺序或最缺优先。
- ME 供料接口升级：可开启自动下单。网络中完全没有的材料，会在格内库存用掉一半后向合成处理器下单，几台机器可以互相供料。下单失败后 5 秒重试，之后间隔逐步延长，最长一分钟。默认关闭。
- ME 供料接口升级可以和 ME 样板供应升级同时安装：接口常备一部分原料（如催化剂或化学品），样板只需写其余原料，被动合成也可一起使用。每个输入只保留设定数量的供料，且最多占一半容量，因此完整样板也能放入。接口不再供应所缺原料时，排队的合成原料会退回网络。此时机器使用网络供电，按样板窗口的输出设置退回产物，并同时显示两个窗口按钮。自带样板总成的 ME 机器也需要另装样板供应升级；只装接口升级时和以前一样不运行样板。
- 每台机器最多可装 4 张 ME 被动合成升级。一张的倍率上限仍是 64，每多一张上限翻倍，最高 512。
- 样板窗口、接口窗口和 Jade 会显示升级正在做什么或在等什么，例如缺少的原料、已达到库存目标、网络已满。
- “ME 输出接口升级”更名为 **ME 供料接口升级**，物品 ID 不变。现在也能供应流体和化学品：手持装有内容物的容器右键窗口中的格子即可标记。
- 记忆卡现在还会复制智能倍增开关、被动合成设置和接口配置（含自动下单开关），并可用于安装了 ME 升级的 Mekanism 及附属模组机器。
- 新增服务端选项 `passiveCraftingUsesEnergy`（默认关闭）：被动合成取料时消耗 AE 能量。

行为变化

- 机器被红石设置关闭时，被动合成和供料接口会暂停；产物和不再配置的库存仍会退回网络。脉冲模式不受影响。
- 被动合成不再等原料凑满设定倍率，网络和机器允许几份就做几份。
- 安装接口升级的灌注机会保留罐中的化学品，不再把它退回网络。

性能

- 智能样板倍增的批量大小改为根据输入口剩余容量直接得出，不再反复翻倍试探。两种原料、18 个输入口时，一次容量探测由约 10 ms 降到约 1.5 µs（合成测量）。
- 多种原料争抢同一批槽位时，不再把等价槽位的各种顺序都试一遍：9 个槽位时由约 4.4 ms 降到约 0.02 ms（合成测量）。
- 合成 CPU 的批量改为根据 CPU 库存、任务进度和储能一次算出，不再反复试抽取。
- 队列受阻时，只要机器输入没有变化就每 2 到 20 tick 重试一次，输入一变化立即恢复；网络无法接收产物时，输出同样退避。
- 样板查找改用哈希集合；一次改动多个样板槽只重建一次供应器。

修复

- 空机器无法接收的排队原料不再让机器永久忙碌：10 秒后原料退回 ME 网络并写入日志警告，对应的合成任务需要取消后重新下单（#29、#35）。
- More Machine 的所有高级工厂升级时都会保留样板和 ME 状态（#32）。
- 破坏含有 ME 内容的机器不再崩溃（#33）。
- 在工作台用 ME 工厂安装器升级机器时，保留其内容物、能量、升级和设置。
- ME 合金机、固化仓、热力控制器和化学混合器：在界面中放入的样板现在能被样板供应器读到。
  更新前放入的样板会从旧存档或旧物品中恢复。
- 样板页数为 8 页或更多且未安装 Evolved Mekanism 时，重新加载机器不再把样板复制进机器自身的槽位。
- 42 种独立 ME 机器的自定义名称现在会显示在样板访问终端中。
- 所有 ME 机器的智能倍增按钮都显示真实状态。
- 装有 ME 升级的第三方机器被破坏并重新放置后，保留排队原料、接口库存和设置。
- 修改样板页数后，以物品形式存放的机器不再丢失库存。
- ME 机器会响应红石变化、输出比较器信号、在被挖掘时遵守私有安全设置，并像 Mekanism 机器一样在被破坏时释放辐射。
- ME 工厂安装器拒绝升级存有放射性化学品的机器。
- 回旋式气液转换机会跟随配置卡或电脑修改的模式。
- Evolved Mekanism Extras 合金工厂的第二个额外输入口可供样板使用。

代码结构

- ME 方块共用一份生命周期实现，不再在约 90 个类里各写一遍。
- 移除没有任何已注册方块使用的通用机器类和十个工具机器类。

已有存档数据和公开 API 均未改变。新增了几个网络数据包，客户端和服务端需要一起更新。安装配方改用新类型 `mekenergistics:machine_installation`。

## 3.1.0

### English

- Reduced repeated AE network storage scans during recipe energy checks, addressing the performance hotspot reported for the ME antiprotonic nucleosynthesizer (#31, refs #22).
- Cache network-backed energy availability for up to 20 ticks. Zero network availability is not cached, and incomplete energy extraction invalidates the cache.
- Consume local buffered energy before accessing the network and refill the buffer in batches according to a low-water threshold, reducing per-tick network extractions.
- Keep recipe execution limited to the energy actually requested; batch buffer refills remain in the server-tick refill pass, preserving live upgrade removal behavior.
- Preserve uncached behavior for callers of the existing recipe-energy API overload.
- Added regression tests for cache expiry, refill thresholds, and skipped network access while the local buffer remains above the threshold.
- Validation: build, all 364 unit tests, and all 51 required GameTests passed.

### 中文

- 减少配方能量检查时对 AE 网络存储的重复遍历，针对 ME 反质子核合成器报告的性能热点进行优化（#31，关联 #22）。
- 网络能量可用量最多缓存 20 tick；网络可用量为零时不缓存，实际能量抽取不足时立即使缓存失效。
- 优先消耗本地能量缓冲，并根据低水位阈值批量补充能量，减少逐 tick 抽取网络能量的开销。
- 配方执行只抽取实际请求的能量，批量补充缓冲仍由服务端 tick 补能流程负责，保持升级卸载后即时切换供能的行为。
- 保持现有配方能量 API 重载的不缓存行为，不改变已有调用方的行为。
- 新增缓存到期、补能阈值及本地缓冲高于阈值时跳过网络访问的回归测试。
- 验证：构建、364 项单元测试及全部 51 项必需游戏测试通过。

## 3.0.9

### English

- Fixed carried ME machine items missing their block entity ID and crashing item serialization (#27).
- Reject oversized single-craft inputs before smart-queue admission, including NeoECO native submissions, so rejected patterns cannot permanently lock the machine or resources (#28).
- Added a pending-input refund button to the pattern window (#29). Only unprocessed queued inputs are returned; offline/full networks retain the exact remaining balance across reloads. Repeated requests do not duplicate refunds. Cancel the AE crafting CPU job separately.
- Adapted Thunderbolt's relocated batch API, Data Energistics capacity capture, and NeoECO's native smart batch submission without applying multiplication twice.
- Updated AE2 Lightning Tech to 2.1.3 (`9374836`), Thunderbolt Core to 2.0.3 (`9363797`), Neo ECO AE Extension to 21.2.15 (`9455087`), Data Energistics to 3.3.5 (`9095664`), and OmniSequence Transfinite to 2.0.13 (`9484758`).
- Updated AE2 to 19.2.18 and JEI to 19.56.0.438 to meet integration requirements; added Applied Enhancements 1.1.2 for OmniSequence.
- Validation: 360 unit tests and all 51 required GameTests passed. GameTest servers now use an isolated directory rather than sharing the development client directory.

### 中文

#### 本次重点

- 修复携带 ME 机器时，物品缺少方块实体 ID 导致序列化崩溃的问题（#27）。
- 超容量的单次样板在智能队列接收前直接拒绝，覆盖 NeoECO 原生批量入队路径，避免资源锁死及机器永久 busy（#28）。
- 样板窗口新增待处理原料退回按钮（#29）：只退还尚未投料的队列原料；离线、满网及存盘重载后保留精确余额，重复点击不会多退。AE 合成 CPU 任务需要另行取消。
- 适配 Thunderbolt 新批量 API 包路径、Data Energistics 新容量捕获流程和 NeoECO 原生智能批量提交，避免二次倍增。
- 更新 AE2 Lightning Tech 2.1.3（`9374836`）、Thunderbolt Core 2.0.3（`9363797`）、Neo ECO AE Extension 21.2.15（`9455087`）、Data Energistics 3.3.5（`9095664`）、OmniSequence Transfinite 2.0.13（`9484758`）。
- 为满足联动要求，AE2 更新至 19.2.18、JEI 更新至 19.56.0.438，并加入 OmniSequence 所需的 Applied Enhancements 1.1.2。
- 验证：360 项单元测试、51 项游戏测试全部通过；游戏测试服务器改用独立目录，不再与开发客户端共用目录。

#### 变更

- NeoForge 最低版本提升至 `21.1.238`。
- 安装器操作失败时会在动作栏提示原因：无建造权限、机器界面正被其他玩家打开、多方块所需空间被占用、机器当前无法升级，或升级失败并已回滚。ME 工厂安装器与等级安装器现在共用同一套升级流程。
- 被动合成界面按服务端实际生效的范围限制输入：间隔 1–72000 tick，倍率 1–64，提示中会显示范围。输入框失去焦点或关闭窗口时也会保存修改，不再只在按回车时保存。
- 样板窗口中的 AE 输出开关按钮文字改为可翻译（中文显示为 物/化/流）。
- 配置界面修正了“优先使用网络能量”（`preferNetworkEnergy`）的名称与说明，新增“默认启用智能样板倍增”的翻译以及服务端、客户端配置分区标题。“样板页数”改为重新进入存档后生效。
- 补全俄语翻译缺失的 152 个条目。
- 性能：AE 网络 tick 在输出积压或输出接口缺货、无法推进时会逐步降频，最长 20 tick 一次；一旦有进展立即恢复每 tick 处理。
- 性能：缓存机器物品槽组合列表、升级配置、机器可用性和升级类型查找，减少每 tick 的重复计算与对象分配。
- 性能：样板原料路由只为实际写入的输入端口做快照；配方能量检查不再向 AE 网络模拟抽取无上限的能量。
- 性能：样板窗口缓存样板解码结果，界面覆盖层每帧的检测不再创建对象。

#### 修复

- 修复只安装 Evolved Mekanism（未安装 EMExtras）时，ME 合金炉、化学混合器、固化室、热化器无法打开界面的问题。
- 修复漏斗、管道等外部自动化可以从 ME 机器中抽出编码样板的问题。
- 修复破坏或升级独立 ME 机器时，智能倍增队列中已交付的原料、输出接口库存和回收缓冲会丢失的问题。
- 修复通过内存卡、配置器等方式修改 AE 输出模式后，输入布局未刷新，导致样板原料送错槽位的问题。
- 修复 Mekanism More Machine 的种植站、复制机、化学复制机安装 ME 升级后无法接收 ME 原料的问题。
- 内存卡和石英切割刀重命名现在遵守 Mekanism 的私有/信任安全设置；安装器在冒险模式和受保护区域不可用；升级他人的机器不会再夺取其 ME 所有权。
- 修复调小“样板页数”后，被隐藏槽位中的样板会在下次保存时被删除的问题。
- 修复样板自动化接口机器的运行时永远不会释放，导致退出存档后整个世界仍驻留内存的问题。
- 批量合成记账出错或 OmniSequence 版本不兼容时不再导致 AE2 合成 CPU 崩溃服务器，改为记录日志并回退到普通处理。
- 修复 Data Energistics 更新后其重命名保护失效的问题。
- 修复区块在首次 tick 前保存时丢失 AE 节点所有者的问题，以及备用机器类型可在不支付能量的情况下运行的问题。
- 修复 Evolved Mekanism 高等级 ME 工厂界面宽度不足、元素超出背景的问题。
- 联动机器的安装配方增加物品存在条件，附属模组版本缺少对应机器时，不再在每次数据包重载时报错。
- 无效样板现在只在首次出现时输出完整堆栈，不再在每次重建和每一帧刷屏；智能样板倍增被自动关闭时，日志会写明机器、样板和原因。

#### 维护

- 重写中英文 README 的配置表、依赖最低版本和兼容模组列表，新增“ME 升级卡”和“常见问题”章节。
- 可选联动因附属模组版本不受支持而被禁用时，会在日志中输出一条提示；Mekanism Magic 接口调用失败时记录一次警告。
- 新增翻译一致性、AE tick 频率、能量查询上限、安装器流程、退款及新版倍增集成回归覆盖；360 项单元测试、51 项 GameTest 全部通过。3 个原有 GameTest 不再依赖本地配置。

## 3.0.8

### English

#### Changes

- Refactored smart pattern multiplication into separate request, queue, scheduler, and persistence components while preserving the existing pending-queue behavior and save format.
- Unified counted input admission for capacity checks, overflow-safe scaling, one-shot commits, and input ownership tracking across supported counted crafting integrations.
- Updated the OmniSequence Transfinite compile-time and runtime dependency to CurseMaven file `8622739`.
- Updated Data Energistics compatibility to the newer counted crafting preparation API and CurseMaven file `8841396`.
- Added compatibility with Neo ECO AE Extension `21.2.0-beta6` through its ordinary parallel crafting provider contract.

#### Fixes

- Reduced idle smart-multiplication processing overhead with queue backoff and wake-up handling for new work, machine state changes, and drained outputs.
- Prevented counted CPU integrations from performing a second automatic multiplication or transferring input ownership after a failed submission.
- Added safer validation for complete counted input totals, multi-input patterns, multipliers, and arithmetic overflow.
- Preserved corrupted pending work in quarantine instead of silently discarding it, while keeping legacy pending NBT readable.

#### Maintenance

- Added regression and contract coverage for smart queue scheduling, counted admissions, Data Energistics preparation, Neo ECO batch dispatch, persistence compatibility, and overflow handling.
- Kept AE2 Lightning Tech and Thunderbolt compatibility unchanged because those integrations are currently unavailable for upstream updates.

### 中文

#### 变更

- 将智能样板倍增重构为独立的请求、队列、调度器和持久化组件，同时保持原有 pending 队列行为与存档格式。
- 统一支持的计数型合成集成的容量检查、防溢出缩放、单次提交和输入所有权跟踪逻辑。
- 将 OmniSequence Transfinite 的编译与运行依赖更新为 CurseMaven 文件 `8622739`。
- 将 Data Energistics 兼容更新到新的计数合成准备接口和 CurseMaven 文件 `8841396`。
- 增加对 Neo ECO AE Extension `21.2.0-beta6` 普通并行合成供应器接口的兼容。

#### 修复

- 通过队列退避，以及在新任务、机器状态变化和输出排空时唤醒处理，降低智能倍增空闲时的处理开销。
- 防止计数型 CPU 被重复自动倍增，并防止失败提交后错误转移输入所有权。
- 增强完整计数输入、多输入样板、倍率和算术溢出的安全校验。
- 损坏的 pending 任务现在会进入隔离区而不是被静默丢弃，同时继续兼容读取旧版 pending NBT。

#### 维护

- 增加智能队列调度、计数型 admission、Data Energistics 准备流程、Neo ECO 批量提交、持久化兼容和溢出处理的回归及契约测试。
- AE2 Lightning Tech 与 Thunderbolt 兼容保持不变，因为这些集成当前无法从上游获取更新。

## 3.0.7

### English

#### Changes

- Added an optional built-in resource pack with alternative textures for the ME factory installer and ME upgrade cards.
- Updated the Evolved Mekanism Extras compile and runtime dependency to `1.2.2` (CurseMaven file `8678947`).

#### Fixes

- Fixed factory tier upgrades losing patterns. Patterns, slot order, and ME settings now transfer through the machine upgrade data.
- Fixed energy handling after installing or removing ME upgrades: cached recipes now switch energy sources immediately, and successful AE energy consumption wakes paused recipes without requiring the machine to be broken and replaced.
- Fixed Metallurgic Infusers and Infusing Factories rejecting item + item → item processing patterns by exposing the infusion-material input.

#### Maintenance

- Added regression coverage for pattern transfer, upgrade energy transitions, and infuser inputs, including idle, blocked-output, and simulated energy checks.
- Added ignore rules for local diagnostics, tool caches, test instances, and preserved workspace artifacts.

### 中文

#### 变更

- 新增可选内置资源包，为 ME 工厂安装器和 ME 升级卡提供替代材质。
- 将 Evolved Mekanism Extras 的编译与运行依赖更新为 `1.2.2`（CurseMaven 文件 `8678947`）。

#### 修复

- 修复工厂升阶时样板丢失的问题，通过机器升级数据保留样板、槽位顺序和 ME 设置。
- 修复安装或卸载 ME 升级后的供能处理：缓存配方现在会立即切换能源来源，成功消耗 AE 能量后会唤醒暂停的配方，无需拆除并重新放置机器。
- 修复冶金灌注机及灌注工厂拒绝“物品＋物品→物品”加工样板的问题，补齐灌注材料输入。

#### 维护

- 增加样板迁移、升级供能切换和灌注输入的回归测试，涵盖空闲、输出堵塞和模拟能量查询。
- 补充本地诊断文件、工具缓存、测试实例和工作区保留文件的忽略规则。

## 3.0.6

### English

#### Change

- Adapted Mekanism Magic original machines to ME pattern-provider upgrades through `IMekanismMagicAutomation`, and registered `IN_WORLD_GRID_NODE_HOST` so NeoForge AE2 can discover the hosts.
- Added the first-party ME pattern-automation SPI (`IMePatternAutomationHost` / `MePatternAutomation`) so third-party Mekanism machines can take pattern-provider upgrades on their original blocks, with English and Chinese author documentation.

### 中文

#### 变更

- 通过 `IMekanismMagicAutomation` 为 Mekanism Magic 原机接入 ME 样板供应，并注册 `IN_WORLD_GRID_NODE_HOST`，使 NeoForge AE2 能发现主机。
- 提供 ME 样板自动化公共接口（`IMePatternAutomationHost` / `MePatternAutomation`），第三方 Mekanism 机器可在原方块上接入样板供应器升级，并附中英文作者文档。

## 3.0.5

### English

#### Change

- Updated the Mekanism Extras compile and runtime dependency to CurseMaven file `8677677` (Mekanism Extras `1.4.1`).
- Added ME variants for the Absolute, Supreme, Cosmic, and Infinite Pressing factories.

#### Fix

- Adapted Mekanism Extras and Mekanism: MoreMachine compatibility to the `1.4.1` renamed factory classes and updated Mekanism: Advanced Factory signatures and generics.
- Routed Pressing factory primary, secondary, and tertiary inputs through the AE2 pattern provider and wrapped `TripleItemToItemRecipe` energy handling.
- Added runtime-gated Mixin accessors and GameTest coverage for the new factory registrations and three-lane input layout.

### 中文

#### 变更

- 将 Mekanism Extras 的编译与运行依赖更新为 CurseMaven 文件 `8677677`（Mekanism Extras `1.4.1`）。
- 新增 Absolute、Supreme、Cosmic 与 Infinite 四种压制工厂的 ME 变体。

#### 修复

- 适配 Mekanism Extras 与 Mekanism: MoreMachine `1.4.1` 的工厂类重命名，以及 Mekanism: Advanced Factory 构造器签名和泛型变化。
- 将压制工厂的主输入、secondary 输入和 tertiary 输入接入 AE2 样板供应器，并补充 `TripleItemToItemRecipe` 能量处理包装。
- 增加按运行时类存在性加载的 Mixin 访问器，并为新工厂注册和三路输入布局增加 GameTest 覆盖。

## 3.0.4

### English

#### Change

- Updated the Mekanism: MoreMachine compile and runtime dependency to CurseMaven file `8659501` (MekMM `1.4.0`) and raised the optional compatibility minimum to `1.4.0`.

#### Fix

- Adapted MekMM compatibility to its `1.4.0` API changes, including the renamed recipe-viewer type, two-parameter advanced factory generics, and BigStack inventory slots on the Large Antiprotonic Nucleosynthesizer.
- Added version-gated compatibility for Mekanism Extras and Evolved Mekanism Extras so their `1.4.0` MekMM integrations do not initialize the unsupported Pressing factory path.

### 中文

#### 变更

- 将 Mekanism: MoreMachine 的编译与运行依赖更新为 CurseMaven 文件 `8659501`（MekMM `1.4.0`），并将可选兼容最低版本提高至 `1.4.0`。

#### 修复

- 适配 MekMM `1.4.0` 的 API 变化，包括配方查看器类型重命名、高级工厂双泛型参数，以及大型反质子核合成机的 BigStack 物品槽位。
- 为 Mekanism Extras 与 Evolved Mekanism Extras 增加按版本限定的兼容处理，避免其 MekMM `1.4.0` 集成初始化不受支持的 Pressing 工厂路径。

## 3.0.3

### English

#### Fix

- Fixed dedicated-server interface configuration synchronization by registering the server-to-client payload in the common network channel and dispatching it through the payload context, avoiding duplicate client-side registration.
- Fixed native AE2 crafting CPU smart multiplication being limited to the machine's immediate empty input capacity. Native CPU submissions now batch the complete extractable task balance into the persistent smart queue, while counted third-party provider APIs retain their capacity negotiation.
- Fixed Metallurgic Infuser reaction and conversion mode routing so item, chemical, and output paths remain consistent after changing the output mode, including the corresponding factory layouts.
- Fixed cached ME pattern I/O layouts not being invalidated when factory or infuser output modes change.

### 中文

#### 修复

- 修复专用服务端的接口配置同步问题：现在会在公共网络通道注册服务端到客户端的数据包，并通过 payload 上下文派发，避免客户端重复注册。
- 修复原版 AE2 合成 CPU 的智能倍增被机器当前即时空余输入容量限制的问题。原版 CPU 现在会将当前可提取的完整任务批量提交到持久化智能队列，同时保留第三方计数供应器的容量协商逻辑。
- 修复冶金灌注机反应模式与转换模式的投料和输出路由，使物品、化学品及产物路径在切换输出模式后保持一致，并同步修正对应工厂布局。
- 修复工厂或灌注机切换输出模式后，缓存的 ME 样板输入输出布局未及时失效的问题。

## 3.0.2

### English

#### Fix

- Fixed a server crash in supported chemical recipe machines where energy wrapping could cast a Solar Neutron Activator to a Rotary Condensentrator. Energy containers are now resolved from the machine's registered containers.

### 中文

#### 修复

- 修复受支持化学配方机器在包装能量时，将太阳能中子活化器错误强转为回转式冷凝机而导致服务端崩溃的问题。现在会从机器已注册的能源容器中解析实际能源容器。

## 3.0.1

### English

#### Fix

- Fixed ME Alloyer, ME Chemixer, ME Solidification Chamber, and ME Thermalizer opening incompatible generic screens instead of their matching Evolved Mekanism GUIs. Native ME variants now also report their built-in AE connection correctly in Jade without requiring an installable ME upgrade.
- Fixed the fluid-output-to-AE button on normal and large Rotary Condensentrators changing only on the client, resetting after the GUI was reopened, and leaving produced fluid in the machine. The selected output mode is now applied and persisted by the server for native ME machines and supported machines with an ME upgrade, while switching the Rotary Condensentrator conversion direction refreshes its cached chemical/fluid I/O ports.

### 中文

#### 修复

- 修复 ME 合金炉、ME 化学混合机、ME 固化室与 ME 热能机错误打开不兼容的通用界面，而非对应 Evolved Mekanism 原生 GUI 的问题。原生 ME 变体现在无需安装式 ME 升级，也能在 Jade 中正确显示其内置 AE 连接状态。
- 修复普通及大型回转式冷凝机的“流体输出到 AE”按钮仅在客户端变化、重新打开 GUI 后恢复关闭，并导致产出流体滞留在机器内的问题。所选输出模式现在会由服务端应用并持久保存，同时覆盖原生 ME 机器与安装 ME 升级的受支持机器；切换回转式冷凝机的转换方向时，也会刷新缓存的化学品/流体输入输出端口。

## 3.0.0

### English

#### Change

- Added the ME Pattern Provider Upgrade, allowing supported existing Mekanism and addon machines and factories to join an AE2 network and expose pattern-provider controls without being converted into separate ME blocks. Installed upgrades, patterns, output routing, terminal names, and visibility settings persist across reloads.
- Added the ME Passive Crafting Upgrade with configurable interval and batch multiplier controls. It periodically extracts complete pattern inputs from connected AE storage, submits them atomically to the machine, restores rejected inputs, and is discoverable through JEI.
- Expanded installable-upgrade coverage across Mekanism, Mekanism: MoreMachine, Mekanism Extras, Evolved Mekanism, and Mekanism Empowered machines and factories. Added dedicated upgrade-card artwork, switched the project license to MIT, and updated the Data Energistics compatibility runtime to 2.4.2 through CurseMaven.

#### Fix

- Fixed ME upgrade state, patterns, factory recipes, AE nodes, and adjacent capabilities not being restored or refreshed reliably after world and recipe reloads.
- Fixed pattern-window slot paging, phantom windows on unsupported addon machines, and Jade AE status appearing when no ME upgrade was active.
- Fixed ME-connected machines exposing network energy only to recipe checks instead of refilling every local energy container before work, which could break GUIs, parallel limits, and machine-specific logic.
- Fixed compatibility crashes involving Mekanism Extras factory input layouts, MekBee machines, and unsupported addon machines scanned by AE2 pattern terminals.

### 中文

#### 变更

- 新增 ME 样板供应器升级，使受支持的现有 Mekanism 及其附属机器与工厂无需转换成独立 ME 方块，即可接入 AE2 网络并使用样板供应器控制。已安装升级、样板、输出路由、终端名称与可见性设置均可在重载后保留。
- 新增 ME 被动合成升级，提供可配置的执行间隔与批次数量。它会定期从已连接的 AE 存储提取完整样板输入，原子地提交给机器，在拒绝时返还材料，并可通过 JEI 查询。
- 将可安装升级覆盖扩展至 Mekanism、Mekanism: MoreMachine、Mekanism Extras、Evolved Mekanism 与 Mekanism Empowered 的机器和工厂；新增专用升级卡贴图，将项目许可证切换为 MIT，并通过 CurseMaven 将 Data Energistics 兼容测试版本更新至 2.4.2。

#### 修复

- 修复世界或配方重载后，ME 升级状态、样板、工厂配方、AE 节点及相邻能力未能可靠恢复或刷新的问题。
- 修复样板窗口翻页槽位错误、不受支持的附属机器显示虚假窗口，以及未启用 ME 升级时 Jade 仍显示 AE 状态的问题。
- 修复接入 ME 的机器仅在配方检查中读取网络能量，却未在工作前补充全部本地能源容器，进而影响 GUI、并行限制与机器专用逻辑的问题。
- 修复 Mekanism Extras 工厂输入布局、MekBee 机器，以及 AE2 样板终端扫描不受支持附属机器时的兼容性崩溃。

## 3.0.0-beta4

### English

#### Fix

- Fixed a server crash when a Mekanism Extras factory with an active ME upgrade resolved its pattern input layout. Base factories no longer directly load a Mixin accessor, while alloying factories retain second-input routing through their dedicated Mixin bridge.

### 中文

#### 修复

- 修复 Mekanism Extras 工厂启用 ME 升级后，解析样板输入布局时引发服务端崩溃的问题。基础工厂不再直接加载 Mixin 访问器，合金工厂则通过专用 Mixin 桥接保留第二输入槽路由。

## 3.0.0-beta3

### English

#### Fix

- Fixed unsupported third-party Mekanism factory screens inheriting the ME upgrade hooks and displaying a phantom pattern window. External machines now expose the pattern window only when they match a supported upgrade profile and have an active ME upgrade.
- Fixed a client crash when paging through a pattern window whose backing container did not provide the corresponding virtual slots. Missing page slots are now cleared without being passed to Mekanism's non-null virtual-slot API.

### 中文

#### 修复

- 修复不受支持的第三方 Mekanism 工厂界面因继承 ME 升级钩子而错误显示样板窗口的问题。外部机器现在仅在匹配受支持的升级配置且 ME 升级已启用时显示样板窗口。
- 修复样板窗口缺少对应容器虚拟槽时，翻页导致客户端崩溃的问题。缺失的页面槽现在会被安全清空，不再传给 Mekanism 要求非空的虚拟槽接口。

## 3.0.0-beta2

### English

#### Fix

- Fixed a server crash when AE2 WCWT scanned an unsupported Mekanism addon machine that inherited the ME upgrade interface without a matching machine profile. Pattern-terminal grouping now falls back to the source block's icon and name instead of dereferencing the absent profile.
- Fixed connected ME machines only exposing AE network energy to recipe checks instead of their real local FE state. Every standalone ME machine and machine with an active ME upgrade now draws the exact missing energy from AE before its server work tick and stores it in all local energy containers, so GUIs, parallel-operation limits, and machine-specific logic see the supplied FE.

### 中文

#### 修复

- 修复 AE2 WCWT 扫描未受支持的 Mekanism 附属机器时，机器虽继承 ME 升级接口但没有匹配配置而引发的服务端崩溃。样板终端分组现在会回退到原方块的图标和名称，不再解引用空配置。
- 修复已连接的 ME 机器仅在配方检查中读取 AE 网络能量、本地 FE 状态却未实际更新的问题。现在所有独立 ME 机器及已启用 ME 升级的原机器都会在服务端工作 tick 前，从 AE 网络抽取本地全部能源容器的精确缺口并写入 FE，使 GUI、并行数限制和机器专用逻辑都能读取到实际供能。

## 3.0.0beta1

### English

#### Change

- Added the new ME upgrade card artwork, switched the mod license to MIT, and archived outdated docs and temporary project files for the 3.0.0beta1 cleanup build.

### 中文

#### 变更

- 接入新的 ME 升级卡贴图，将模组协议改为 MIT，并归档过时文档与临时项目文件，作为 3.0.0beta1 清理构建。

## 2.0.6-beta3

### English

#### Fix

- Fixed smart pattern multiplication still dispatching only one craft when Thunderbolt Core was installed. Enabled ME machines and factories now advertise Thunderbolt's unbounded batch-accounting mode, allowing ordinary AE2, NeoECO, AdvancedAE, and AE2 Lightning Tech time-wheel crafting CPUs to use Thunderbolt's official batch-provider path while remaining limited by each CPU's copy budget, available materials and energy, and the machine's physical input capacity. Disabling smart multiplication retains normal single-craft accounting.

### 中文

#### 修复

- 修复安装 Thunderbolt Core 后，智能样板倍增仍只派发单份配方的问题。开启倍增的 ME 机器与工厂现在会声明 Thunderbolt 的无界批量记账模式，使普通 AE2、NeoECO、AdvancedAE 与 AE2 Lightning Tech 时间轮合成 CPU 均可通过 Thunderbolt 官方批量供应器路径派发多份配方，同时仍受各 CPU 的份数预算、可用材料与能量，以及机器物理输入容量限制；关闭智能倍增时继续使用普通单份记账。

## 2.0.6-beta2

### English

#### Change

- Added counted batch-dispatch compatibility for AE2 Lightning Tech and Thunderbolt Core. With smart pattern multiplication enabled, Thunderbolt crafting CPUs can now send ME machines and factories as many complete crafts as their current physical input capacity accepts in one atomic transfer. Disabling smart multiplication keeps the optimized ordinary single-craft path, while direct batch routing prevents duplicate multiplication and returns every unaccepted craft to the CPU.
- Added AE2 Lightning Tech 2.0.4 and Thunderbolt Core 1.0.2 to the compatibility test runtime and compiled directly against Thunderbolt Core's published batch-provider API.

### 中文

#### 变更

- 新增对 AE2 Lightning Tech 与 Thunderbolt Core 计数批量派发的兼容。开启智能样板倍增后，Thunderbolt 合成 CPU 可根据 ME 机器或工厂当前的物理输入容量，在一次原子传输中派发多份完整配方；关闭智能倍增时仍使用优化后的普通单份派发路径。直接批量路由可避免与 Mek-E 自身倍增逻辑重复计算，并将所有未接收的配方份数交还 CPU。
- 将 AE2 Lightning Tech 2.0.4 与 Thunderbolt Core 1.0.2 加入兼容性测试运行环境，并直接使用 Thunderbolt Core 已发布的批量供应器 API 进行编译。

## 2.0.6-beta

### English

#### Change

- Added counted batch-dispatch compatibility for Neo ECO AE Extension 21.2.0. Its crafting CPU can now send ME machines and factories as many complete crafts as their physical inputs, CPU inventory, available AE power, and remaining task count permit, while preserving atomic rollback and preventing duplicate multiplication even when a batch is reduced to one craft.
- Raised the minimum supported dependency versions, without upper bounds, to Applied Energistics 2 19.2.17, Mekanism 10.7.19, and Applied Mekanistics 1.6.3. Updated the NeoForge development baseline to 21.1.228 and the OmniSequence: Transfinite test runtime to the current 1.3.9 build.

#### Fix

- Fixed existing ME Large Chemical Infusers, ME Large Rotary Condensentrators, and ME Large Antiprotonic Nucleosynthesizers converted with the ME Factory Installer not exposing their physical back-face energy capability until broken and placed again. Their fixed Mekanism: MoreMachine energy port is now registered directly, including for already placed converted machines.

### 中文

#### 变更

- 新增对 Neo ECO AE Extension 21.2.0 的计数批量派发兼容。其合成 CPU 现在可根据 ME 机器或工厂的物理输入容量、CPU 库存、可用 AE 能量与任务剩余数量派发多份完整配方；失败时保持原子回滚，并且即使批量缩减为单份也不会与 Mek-E 自身倍增逻辑重复计算。
- 在不设置上限的前提下，将最低支持版本提高至 Applied Energistics 2 19.2.17、Mekanism 10.7.19 与 Applied Mekanistics 1.6.3；同时将 NeoForge 开发基线更新至 21.1.228，并将 OmniSequence: Transfinite 测试运行环境更新到当前 1.3.9 构建。

#### 修复

- 修复使用 ME 工厂安装器转换后，已经放置的 ME 大型化学灌注机、ME 大型旋转式冷凝机与 ME 大型反质子核合成机无法暴露物理背面能源能力，必须拆除重放才能接入能源的问题。现在会直接注册 Mekanism: MoreMachine 的固定能源端口，已放置并完成转换的机器同样生效。

## 2.0.5

### English

#### Fix

- Fixed highly parallel ME machines and factories reporting insufficient energy after an autocrafting order even when the AE network contained enough FE. Network-backed recipe checks now see the full available local and network energy instead of being capped by the machine's local energy buffer.

### 中文

#### 修复

- 修复高并行 ME 机器与工厂在自动合成下单后，即使 AE 网络中有足够 FE 仍显示能量不足的问题。网络供能配方检查现在会读取本地与网络中的完整可用能量，不再受机器本地能量缓存上限限制。

## 2.0.3

### English

#### Change

- Expanded AE2 memory card support to copy patterns together with item, chemical, and fluid output-to-AE settings, the pattern assembly name, and Pattern Access Terminal visibility.
- Preserved stored block-entity components and machine configuration when dismantling ME machines and factories.
- Made the optional OmniSequence and Data Energistics API contracts self-contained for reproducible builds, and updated the GitHub Actions upload/download steps to v5.
- Set the Minecraft 1.21.1 NeoForge development and build baseline to 21.1.220.

#### Fix

- Refreshed AE nodes, published patterns, and neighboring capabilities immediately after an installer converts a machine, so the converted ME machine can accept autocrafting jobs without first being broken and placed again.

### 中文

#### 变更

- 扩展 AE2 内存卡支持：除样板外，现在还会复制物品、化学品和流体的输出至 AE 设置、样板装配名称，以及是否在样板访问终端中显示。
- 拆除 ME 机器与工厂时保留其方块实体组件和机器配置。
- 将 OmniSequence 与 Data Energistics 的可选 API 契约改为项目内自包含，使构建可复现，并将 GitHub Actions 的上传与下载步骤更新至 v5。
- 将 Minecraft 1.21.1 的 NeoForge 开发与构建基线设为 21.1.220。

#### 修复

- 安装器转换机器后会立即刷新 AE 节点、已发布样板和相邻能力，使转换后的 ME 机器无需先拆除重放即可正常接收自动合成订单。

## 2.0.2

### English

#### Change

- Added counted batch-provider integration for Data Energistics, allowing its crafting CPU to negotiate the number of complete crafts that an ME machine or factory can currently accept and transfer the batch atomically.
- Added Omni Batch Provider API v1 integration for OmniSequence: Transfinite 1.3.9, including ordinary ME machines and factory tiers, while preventing duplicate multiplication when an Omni-managed crafting CPU controls the batch.
- Replaced the fixed 1,048,576-copy smart-pattern ceiling with capacity-aware `long` sizing, so large machines can use their actual available input capacity while remaining bounded by the crafting job, input amounts, energy, and atomic routing checks.
- Updated the NeoForge development and build baseline from 21.1.220 to 21.1.238 for Minecraft 1.21.1.

#### Fix

- Preserved pattern input-slot identities and substituted keys during Omni batch admission and used the authoritative delivered totals at commit time, avoiding incorrect assumptions when AE2 substitutions change keys or ratios.
- Kept returned-container, reusable-input, malformed, incomplete, or capacity-changed batches on safe rejection or normal one-craft dispatch paths without partially consuming inputs.

### 中文

#### 变更

- 新增 Data Energistics 计数批处理供应器适配，使其合成 CPU 能按 ME 机器或工厂当前可接收的完整配方数量进行协商，并原子地移交整批材料。
- 新增 OmniSequence: Transfinite 1.3.9 的 Omni Batch Provider API v1 适配，覆盖普通 ME 机器与各等级 ME 工厂；当批处理由 Omni 管理的合成 CPU 执行时，会避免与本模组的倍增逻辑重复计算。
- 移除智能样板固定 1,048,576 份的上限，改为基于机器真实输入容量的 `long` 范围计算，同时仍受合成任务余量、单份输入数量、AE 能量与原子路由检查约束。
- 将 Minecraft 1.21.1 的 NeoForge 开发与构建基线从 21.1.220 更新至 21.1.238。

#### 修复

- Omni 批处理准入现在会保留样板输入槽位及替代材料键，并在提交时使用 API 交付的权威材料总量，避免 AE2 替代材料改变键或比例时产生错误推算。
- 对带返还容器或可复用输入的配方，以及畸形、不完整或容量已变化的批次，保持安全拒绝或回退到普通单份派发，不会部分吞入材料。

## 2.0.1

### English

#### Fix

- Fixed a game crash when ME autocrafting sent recipes such as nutritional liquid to the Mekanism Extras ME Infinite Dissolving Factory by routing conversion items to the factory's real chemical input slot instead of its nullable inherited extra slot.
- Made shared item, chemical, and fluid input adapters reject unavailable optional-machine ports safely, preventing equivalent null-slot crashes when addon machine layouts are missing or change.

### 中文

#### 修复

- 修复 ME 自动合成向 Mekanism Extras 的 ME 悖论无限溶解工厂下单营养液等配方时发生的游戏崩溃；转换物品现在会送入工厂真实的化学品输入槽，而非继承得到的可空附加槽。
- 共用物品、化学品与流体输入适配器现在会安全拒绝不可用的可选机器端口，避免附属模组机器布局缺失或变化时发生同类空槽崩溃。

## 2.0.0

### English

#### Change

- Moved the item, chemical, and fluid output-to-AE controls into the shared pattern window and added a persisted per-machine toggle for showing patterns in the Pattern Access Terminal.
- Expanded Mekanism: MoreMachine large-machine networking so AE2 cables can connect anywhere on an exposed multiblock surface, with correctly owned nodes for AE2 security.
- Matched ME factory energy usage and storage to the base machine and factory tier it mirrors, including Evolved Mekanism, Mekanism: MoreMachine, Mekanism Extras, and Evolved Mekanism Extras machines and factories.
- Reduced per-tick overhead by caching stable pattern I/O layouts, optional-mod lookups, factory tier reflection, pattern-slot views, and machine block lookups.
- Reorganized machine definitions, energy profiles, I/O profiles, factory GUI geometry, and optional compatibility boundaries, with stronger transaction, output-drain, save-compatibility, and architecture tests.

#### Fix

- Fixed `patternPages` and `preferLocalFe` configuration values not being synchronized from the server, which could make clients address the wrong machine inventory slots.
- Fixed optional large-machine and Evolved Mekanism Extras mixins loading when their target classes were absent, and made missing optional block entities or ExtendedAE rename hooks degrade safely instead of crashing startup or world loading.
- Fixed ME factories using a flat 50 J/t cost and 2,000,000 J buffer instead of the upstream machine's configured energy values and tier process count.
- Fixed Jade AE status tooltips using unrelated AE2 translation keys and added consistent localized text for the missing-channel state.

### 中文

#### 变更

- 将物品、化学品和流体的 AE 输出控制移入共用样板窗口，并新增按机器持久化的“是否在样板访问终端中显示”开关。
- 扩展 Mekanism: MoreMachine 大型机器的网络连接，使 AE2 线缆可连接多方块结构任意外露表面，并为所有节点设置正确的 AE2 安全所有者。
- 使 ME 工厂的能耗与储能匹配其对应基础机器和工厂等级，覆盖 Evolved Mekanism、Mekanism: MoreMachine、Mekanism Extras 与 Evolved Mekanism Extras 的机器和工厂。
- 缓存稳定的样板 I/O 布局、可选模组检测、工厂等级反射结果、样板槽视图与机器方块查询，降低每 tick 的重复开销。
- 重构机器定义、能量配置、I/O 配置、工厂 GUI 布局及可选兼容边界，并加强事务安全、输出提取、存档兼容与架构测试。

#### 修复

- 修复 `patternPages` 与 `preferLocalFe` 配置未从服务端同步，导致客户端可能访问错误机器物品栏槽位的问题。
- 修复大型机器与 Evolved Mekanism Extras 的 Mixin 在目标类不存在时仍会加载的问题；当可选方块实体或 ExtendedAE 重命名钩子缺失时，现在会安全降级而非导致启动或世界加载崩溃。
- 修复 ME 工厂统一使用 50 J/t 与 2,000,000 J 储能，而未采用上游机器配置能耗及对应等级并行数的问题。
- 修复 Jade 的 AE 状态提示错误使用无关 AE2 翻译键的问题，并补充统一的“缺少频道”本地化文本。

## 2.0.0-beta

### Change

- Rebuilt ME machine integration around a shared AE support and I/O adapter layer, replacing duplicated lifecycle, pattern, input, output, and smart-batch implementations across Mekanism and supported addons.
- Changed pattern delivery to route actual AE item, chemical, and fluid keys transactionally into declared machine ports without selecting a path from the Mekanism recipe type. Failed deliveries now roll back instead of leaving partial inputs.
- Migrated native Mekanism, Mekanism: MoreMachine, Mekanism Extras, Evolved Mekanism, and Evolved Mekanism Extras machines and factories to the shared input routing and actual-output collection model.
- Centralized optional machine compatibility, registration, client setup, generated resources, factory tier graphs, and installer routes in the compatibility catalog.
- Added ME versions of the Mekanism: MoreMachine Large Rotary Condensentrator, Large Solar Neutron Activator, Large Electrolytic Separator, Large Chemical Infuser, and Large Antiprotonic Nucleosynthesizer.
- Matched the five large machines' upstream models, baked transforms, collision and selection bounds, renderers, menus, recipes, loot, and JEI integration without adding Mekanism side-configuration pages.
- Added independent item, chemical, and fluid output-to-AE controls to the shared pattern window, including support for actual fluid and chemical byproducts.
- Updated the machine adaptation guide for the catalog-driven support and I/O adapter architecture.

### Fix

- Fixed ME nodes failing to reconnect after chunk unloads, world reloads, or reuse of the same block entity instance by recreating destroyed managed nodes from retained state.
- Fixed large Mekanism: MoreMachine nodes so cables can connect through the center of any horizontal face without proxying one node into itself, and deferred large-node setup until the block entity is fully constructed.
- Fixed encoded patterns not being republished reliably after loading, while preserving existing pattern slots, priorities, terminal names, output modes, and pending smart-pattern work.
- Fixed pattern-terminal node access and restored optional Data Energistics interaction after network and world reloads.
- Fixed smart-pattern capacity checks for upgraded input slots, guarded extra-slot limit probing, and kept failed multi-input transactions atomic.
- Fixed ME Metallurgic Infuser conversion patterns so convertible items can enter the extra slot, and corrected pattern-slot quick-move behavior.
- Fixed large-machine item models, lighting and occlusion behavior, dedicated menu resolution, and the Large Antiprotonic Nucleosynthesizer renderer path.

## 1.0.7

### Fix

- Fixed a client crash when showing details for ME factory item tooltips if Mekanism reports no known item containers for the factory stack.

## 1.0.5

### Change

- Added EvolvedMekanism machine compatibility for ME Solidification Chamber, ME Thermalizer, and ME Chemical Mixer.
- Added smart pattern multiplication and faster pattern processing for ME machines and factories.
- Added safer shared AE output, pattern insertion, and network-energy helpers across Mekanism, Mekanism Extras, Mekanism: MoreMachine, EvolvedMekanism, and EvolvedMekanismExtras machines.
- Added a CurseForge publish workflow for GitHub release based publishing.
- Improved ME pattern-machine menus, quick move behavior, and configurable tile screens.

### Fix

- Fixed recipe AE support initialization order for regular recipe machines, chemical machines, Mekanism: MoreMachine machines, and compat factories.
- Fixed malformed encoded pattern handling so invalid third-party patterns are skipped safely instead of crashing the machine integration path.
- Fixed AE-backed energy container construction order and recipe energy usage wrappers.
- Fixed optional EvolvedMekanism, EvolvedMekanismExtras, Mekanism Extras, and Mekanism: MoreMachine factory support delegates.
- Fixed client setup registration on the mod event bus.

## 1.0.0

### Change

- Added smart pattern multiplication for ME pattern slots, so large autocrafting requests can place repeated patterns more conveniently when the machine has room.
- Improved ME machine items to look and read more like their Mekanism counterparts, including colored machine names and clearer item tooltips.
- Improved ME machine registration and item behavior consistency across Mekanism, Mekanism: MoreMachine, Mekanism Extras, and Evolved Mekanism Extras integrations.
- Reorganized the machine adaptation guide for pack makers and future ME machine support.

### Fix

- Fixed ME machine wrench dismantling so machine data, upgrades, side configuration, energy, inventory contents, and installed AE patterns are preserved correctly.
- Fixed ME Factory Installer upgrades across Mekanism Extras and Evolved Mekanism Extras factory chains.
- Fixed ME machine item tooltips and stored-data display by backing item behavior with the expected capabilities.
- Fixed ME Isotopic Centrifuge and ME Centrifuging Factory item icons being too large in inventories.
- Fixed ME centrifuging factory item lighting so their inventory icons match the original factory style more closely.
- Fixed ExtendedAE renaming support so quartz cutting knives can open the renaming screen on ME machines when ExtendedAE is installed.
- Fixed renamed ME machine drops so they restore the machine name through the normal item name instead of saving a separate pattern-terminal name.

## 0.0.14-beta

- Fixed Mekanism: MoreMachine CNC Stamper pattern insertion so non-consumed mold items can stay preloaded in the extra slot while AE patterns only provide consumed input items.
- Applied the same non-consumed mold handling to MekMM and Mekanism Extras stamping factories.
- Improved shared AE pattern insertion helpers for single-item inputs with required extra slots.
- Removed unsupported ME variants for Mekanism utility/configuration machines that do not need AE pattern support.
- Verified the update with Gradle build.

## 0.0.13-beta

- Adapted Mekanism Extras and EvolvedMekanismExtras factory installers so terminal VME ME factories can enter the matching extra factory chains.
- Kept cross-chain installer upgrades gated to the first extra tier, avoiding skips from lower EvolvedMekanism factory tiers.
- Verified the update with Gradle compile.

## 0.0.12-beta

- Added EvolvedMekanism and EvolvedMekanismExtras factory compatibility, including recipes, models, loot tables, lang entries, and EME Extra factory GUI support.
- Added the EvolvedMekanism Iglee Library dependency and updated runtime dependencies for the new compatibility chain.
- Fixed ME Factory Installer behavior so reusing it on existing ME machines does not downgrade them to ME Basic Factories.
- Matched Mekanism's installer interaction behavior by removing the client-side right-click use animation from ME factory installers.
- Matched EvolvedMekanism factory upgrade support for ME Evolved factories while keeping stack upgrades limited to factories whose source mod supports them.
- Added the machine adaptation guide docs.
- Verified the update with Gradle build.

## 0.0.11-beta

- Fixed transparent/missing adjacent block faces next to ME machines, including the ME Metallurgic Infuser case reported with AE2 Additions wireless transceivers.
- Restored Mekanism's original custom block shapes for ME machines and factories so adjacent blocks cull faces correctly.
- Applied the same shape fix across Mekanism, Mekanism Extras factories, and Mekanism: MoreMachine shape-sensitive machines.
- Verified the update with Gradle build.

## 0.0.10-beta

- Fixed ME machine dismantling so wrench removal keeps Mekanism machine data and drops installed AE patterns instead of deleting them.
- Fixed ME Factory Installer upgrades so installed upgrades, machine data, side configuration, energy, and AE patterns are preserved during conversion.
- Fixed Isotopic Centrifuge upgrade paths, including ME Isotopic Centrifuge to ME Basic Centrifuging Factory and Mekanism: MoreMachine centrifuging factories.
- Updated ME centrifuging factory models to use this mod's redesigned local factory indicator bars.
- Fixed machine light occlusion so ME machines, factories, and tall machines match Mekanism's original lighting behavior.
- Verified the update with Gradle build.

## 0.0.9-beta

- Fixed AE-network energy usage for Mekanism machines so recipe execution can consume AE power without displaying network power as stored FE.
- Added AE-aware recipe energy handling for Mekanism: MoreMachine base machines, regular factories, and advanced factories.
- Added AE-aware recipe energy handling for Mekanism Extras regular factories, MoreMachine-derived factories, and advanced factories.
- Kept original Mekanism/compat-mod recipe logic intact while wrapping only the cached recipe energy view.
- Verified the update with `compileJava`.

## 0.0.8-beta

- Added ME Planting Station and ME Replicator base machines for Mekanism: MoreMachine, so the ME Factory Installer maps the original base machines to their matching ME base versions instead of a basic factory.
- Improved ME Factory Installer target resolution and blocked it from remapping machines that are already ME machines.
- Added bounding-block handling for the ME Factory Installer when converting or interacting with tall machines.
- Fixed MekMM planting/replicating base machine AE support initialization during block entity construction.
- Refactored machine and factory registration so tile registration and AE grid-node capability registration share centralized descriptors.
- Matched the ME Planting Station item display transform with the ME planting factory item models.
