# Mek Energistics 工作约定

## 项目与用户数据

- 操作前检查当前分支和工作区。保留未提交改动，不擅自重置、覆盖、提交、推送或发布。只有用户明确授权后才执行相应操作。
- 保护 `run/saves/`、`run/world/`、`run/backups/`、`run/config/`、截图、资源包、个人设置和用户全局缓存。移动或清理前确认实际路径，避免沿目录联接进入项目外部。
- `archiv/` 是本次交给用户手动处理的待清理区。未经用户授权，不清空、不读取其中的模组作为依赖，也不把它当作常规备份目录。

## 构建与模组

- 使用 JDK 21 和项目 Gradle Wrapper。可按需执行 `.\gradlew.bat compileJava` 编译主源码。游戏内验证由用户手动完成，按用户要求启动游戏。
- 默认不写、不跑测试，不自行引入 GameTest、JUnit、测试源集或测试工作流。用户明确要求的临时测试只能放在 `Temp/tests/`。
- Maven 依赖由 Gradle 管理。非 Maven 模组 JAR 只放在 `run/mods/`，禁止另建 `libs/`、`run/mod/` 或模组备份目录。升级时不保留旧模组备份。
- 本地模组由 NeoForge 发现。需要编译 API 时只用 `compileOnly`，核对文件名前缀与 `build.gradle` 的匹配规则，避免运行时类路径或 Maven 同时加载同一模组。检查模组 ID 和版本。本地 JAR 不提交、不打入发布包。

## 临时文件与文档

- 手动生成的临时文件统一放在根目录 `Temp/`，按需建立 `tests/`、`scripts/`、`logs/`、`diagnostics/`、`decompile/`、`reports/`、`patches/`。禁止散放在根目录或源码中。临时文件不参与构建、发布和 Git，任务完成后清理无用临时产物。
- 正式文档放在 `docs/`。优先更新现有文档，保持中英文 README 和 ME 样板自动化说明同步，检查相对链接，保留 `CHANGELOG.md` 历史。
- 不随意创建 `.omo/`、备份、计划或总结文件。
