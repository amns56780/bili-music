# source/ · Kotlin 仓库（安卓 + 旧桌面） · Agent 入口

- 长期总纲（整个项目）：`docs/PROJECT-MASTER.md`
- 安卓版：`app/`（versionCode/versionName 在 `app/build.gradle.kts`，当前 1.2.7 / 12）
- 旧 Kotlin 桌面版：`desktop/`（packageVersion 1.2.1，仅参考）
- 构建安卓：`./gradlew.bat assembleRelease` → `app/build/outputs/apk/release/app-release.apk`
- **本地 main 与 origin/main 已分叉**（ahead 91 / behind 89）：不要 force push、不要合并。
  当前检出 `fix/android-drag` = origin/main @ 72f77ae（v1.2.7）。要改代码：基于 origin/main 开新分支 → `git push origin HEAD:main`。
- `HANDOVER.md` 是 2026-11-05 旧稿（过期）；以 `docs/PROJECT-MASTER.md` 为准。
