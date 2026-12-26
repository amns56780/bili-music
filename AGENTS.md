# source/ · Kotlin 仓库（安卓 + 旧桌面） · Agent 入口

- **最新交接（2026-12-26）**：`docs/HANDOVER-2026-12-26.md`（当前状态 / 待办 / 20,819 项卸载残留调查）
- 长期总纲（整个项目）：`docs/PROJECT-MASTER.md`
- 安卓版：`app/`（versionCode/versionName 在 `app/build.gradle.kts`，当前 1.3.2 / 15）
- 旧 Kotlin 桌面版：`desktop/`（packageVersion 1.2.1，仅参考）
- 构建安卓：`./gradlew.bat assembleRelease` → `app/build/outputs/apk/release/app-release.apk`
- **本地 main 与 origin/main 已分叉**（ahead 91 / behind 91）：不要 force push、不要合并。
  当前检出 `fix/android-drag` = origin/main @ 31e8d80（v1.3.2）。要改代码：基于 origin/main 开新分支 → `git push origin HEAD:main`。
- `HANDOVER.md` 是 2026-11-05 旧稿（过期）；以 `docs/PROJECT-MASTER.md` 为准。
- 默认不主动跑自动测试（`testDebugUnitTest` / 冒烟 / UI 自动化）；改完只做必要编译/构建（`assembleRelease`），交用户自己启动实测；用户明确要求才跑测试（2026-12-20）。
