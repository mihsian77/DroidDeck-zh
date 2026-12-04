# BACKLOG

## 进度

- 2026-12-04 zh.20（`0.7.11-zh.20` / vc43）已发布：`1438aec7b` 修两处单测红——`KeyboardHostTextTest` 改上游 #1529 的新构造器（断言文本整段进 `sendText` 队列），`build.yml` 的 Unit tests 步骤换成上游 #3620 的 429 判定（只对 Robolectric 的包换 Google 镜像，其余仍 60/180 秒退避，单次 40 分钟）；`test_ci_checks.py` 新增的两条读 `unit-tests.yml` 的用例加 fork skip。构建 `47258833346` 全绿，发版 `47262382477` 成功，release id 468666858，7 个资产（APK 134.0 MB、linuxfs/desktop/proton、bundle、两份 json），数据包由 `47262464881` 补齐，catalog `stable` 指向它（commit `1438aec7b`、vc43、sha256 与资产一致）。测试包 `test-1438aec` 已发布。
- 2026-12-04 定时同步（`47231994962`）失败：`check-strings.py` 报 12 条「英文有、中文没有」（`agent_image_missing` + 11 条 `lsfg_import*`），并自动建 issue #3。手工合入上游 25 条（`f761e5f1d`，merge `4b40f0d82`）：冲突 4 处 —— `KeyboardHost.kt`、`BottomDesktopPanel.kt` 取上游（`type()` 统一走 `sendText` 队列，中文不再靠 evdev 拆字，fork 的 `onUnmappableText` 分支已无调用点，副屏剪贴板兜底暂留），`values/strings.xml` 以上游为底追加 fork 键并拆开上游挤行的 `drawer_pause_game`/`drawer_more_back`，`values-zh-rCN` 以 fork 为底补 20 键（18 键上游没翻，按现有术语手写）；`unit-tests.yml` 删除。上游 #3654 去掉手动导入 Lossless Scaling，12 条 `lsfg_import*` 已无引用，从 en/zh 一并删。最终 en/zh 各 4458 条，`check-strings.py` 干净、`check-resources.sh` 252 项通过、`fork-assertions.txt` 全过。
- 2026-12-03 zh.19（`0.7.11-zh.19` / vc42）已发布：版本号 `878b04a89`，构建 `47127169572`（`604bfd299`）全绿，发版 `47135376378` 成功，release id 467924937，7 个资产（APK 133.9 MB、linuxfs/desktop/proton 数据包、bundle、两份 json），catalog `stable` 指向它（commit `604bfd29`、vc42、sha256 与资产一致）。数据包由 `47135537600` 同步补齐。测试包 `test-604bfd2` 4 个变体已发布。
- 2026-12-03 上游同步 issue #2 已关（14:29Z），附言说明手工合入 21 条、检查与构建通过。
- 2026-12-03 合上游 21 条（`8cf1e60cc`，merge `9bea67b68`）：34 处冲突。除两个 `values/strings.xml` 外，各语言文件一律取上游侧——它们的差异来自上一轮合并，不是 fork 自有内容。英文侧以上游为底追加 fork 独有 156 条（`agent_*`、`bottom_notifications_*`、`ctrl_*` 等），顺手拆开上游挤在同一行的 `drawer_pause_game` / `drawer_more_back`；中文侧以 fork 为底补 18 条缺失键，直接取上游 `values-zh-rCN` 译文。最终 en/zh 各 4449 条，`check-strings.py` 干净，`check-resources.sh` 252 项通过（`repatch-res.py` 回填 28 个语言文件的 `formatted="false"`）。workflow 一律保 fork 版：`authorship.yml`、上游新增的 `unit-tests.yml` 删掉，`build.yml` 取 ours，`release.yml` 回退 HEAD，`AGENTS.md` 回退。
- 2026-12-03 合并后两轮 CI 修正：`34fc08747` 删 `app/build.gradle` 里重复的 `unitTestsOnly` 定义；`40ae3eeb2` 把 `PhantomProcessLimitTest` 的 `blocksSteam` 改成 `blocksSession`（上游把方法名并进 `blocksSession`，测试名同步），三条依赖 `unit-tests.yml` 的 Python 用例改为文件缺失时 skip，`tools/tests/test_ci_checks.py` 的 429 匹配补 `repo1.maven.org`，`build.yml` 同步。
- 2026-12-03 单测超时根因与修正（`00dc7a940`）：`47083489831` 在 20 分钟处被 SIGTERM（exit 143），日志里 Gradle 前置占了十几分钟，测试才跑不到十分钟就到上限。真正的放大器是 fork 自有的 MirrorHub：Robolectric 每个测试类都是新 SharedPreferences，6 小时缓存不生效，`DownloadSource.init` 每类都发一轮 `active-nodes.json` 请求。`init` 里加 `Build.FINGERPRINT == "robolectric"` 判断后不再拉节点；单测预算同步放到 40 分钟、重跑累计上限改 20 分钟，Gate 文案一并改。构建 `47089185219` 全绿，单测步骤 10:59:55→11:10:04。
- 2026-12-03 MaliBridge pin 核清：`external/MaliBridge` 我们与 `upstream/main` 都是 `64a3f223`（上游最新一次也是 v0.5.5.4）。此前记的「pin 与上游 main 分叉」是子模块仓库自己的 main 往前走了，不是我们落后，不需要重定基线。
- 2026-11-29 合上游 19 提交（`16e92db23`，merge `8051eae4d`）。唯一冲突在 `values/strings.xml`：上游新增的 `game_zoom_*` 与我们已有的 `display_*` 落在同一 hunk，保留上游新增、丢掉重复项。四个 Kotlin 文件自动合并，逐处核过自有改动仍在。补「游戏缩放」「调整游戏画面的放大倍率」两条中文后 en/zh 各 4404 条。升 vc40 / `0.7.11-zh.17`（`e9f707c8a`），CI `46226214030` 10/10 全绿。
- 2026-11-29 zh.17 首次 dispatch 发版被 `verify-apk.py` 卡住（误判，见「已修（2026-11-29）」）。修复推 `00fca132a` 后，定时 sync 恰好命中上游新提交 `22642605e`（#3343，DDFG 帧生成性能与稳定性，改 `framegen/ddfg/`、`vk_present.c`，不碰字符串），由 sync 自动合入 main（merge `6069f8b4e`）。构建 `46231218503` 10/10 全绿，发版 `46232896884` 成功，release `0.7.11-zh.17`（id 462117426）tag 指向 `6069f8b4e`。
- 2026-11-29 构建抢占已修（`4cff8a896`）：`catalog.json` 不在 build.yml 的 `paths-ignore` 里，每次 catalog 更新都拉起一轮全量构建；`packs` job 与 sync/catalog 共用 `main-write` 组，排队中的会被后来的顶掉。`46229290645` 就是这样变成 cancelled 的（packs 从 05:28 排到 05:52，被定时 sync 挤掉）。现在 catalog.json 变更不再触发构建。
- 2026-11-29 中文输入补齐两个入口（`535a15d62`）：`BottomDesktopPanel` 与 `SecondScreenPresentation` 各自建的 `KeyboardHost` 都没接 `onUnmappableText`。底部面板接 `BottomDesktop.sendText` → `WaylandCompositor.textInputCommit`，走合成器 text-input，不经剪贴板；副屏走会话键码通路，接 `pasteViaGuestClipboard`（该方法 private 改 internal）。ASCII 仍走原键码。
- 2026-11-29 README 补 DD-FG 署名（`83093b1a5`）：原来只写 LSFG。补 win-fg（The412Banner，MIT）与 `framegen/ddfg` 里改写的 FidelityFX SDK FSR3 Optical Flow，指向同目录 `NOTICE_FIDELITYFX_OPTICALFLOW.md`。
- 2026-11-29 帧生成对比面板可行性（判据，未开工）：`vkp_framegen_set_engine` 只写原子变量并置 `g_cfg_dirty`，支持会话中途切换引擎，不需要重启；`nativeFrameGenStats` 返回 6 槽，`[2]` 是源帧率、`[3]` 是呈现帧率（都是 EMA α=0.25），HUD 已只读 `[3]`。所以 A/B 可以在同一会话里切引擎后各采样一段 `[2][3]`，不用两次启动。**疑点**：`[0]` 与 `[1]` 都返回 `g_planned`（上游 `83ec5708e cleanup (#764)` 引入，两行写重），目前无消费者，暂不影响显示，但谁按「计划/实际生成」去读就会拿到同一个数。
- 2026-11-29 输入链路验证（静态，到 native 层）：`BottomDesktop.sendText` → `droiddeck_host_text_commit` → `text_input_host_commit`，最终走 `zwp_text_input_manager_v3` 的 `commit_string`。接受条件很严：焦点 surface 存在、该客户端已收 keyboard enter、且自己 enable 了输入上下文，三者缺一就丢弃。丢弃只写 logcat（`text-input: typed text dropped: no program accepts text input`），界面没有任何反馈；成功则打 `committed N chars to <program>`。这两行日志就是这套中文输入的判据，有设备时一条 logcat 即可确认。副屏那条走剪贴板，`PASTE_DELAY_MS = 120L`，Xwayland 重新发布 selection 慢于 120ms 时会贴到旧内容。
- 2026-11-29 疑点修正：`win-fg` 仓库最新提交是 2026-09-09，没有领先 `v0.3.0` 之后的改动，之前记的「master 可能领先」不成立；这次 DDFG 改动是上游 DroidDeck 自己做的。
- 2026-11-29 上游又进 2 个提交，待下次 sync 合入：`a847ae5f3`（#3387 右摇杆翻页，改 `FrontEndActivity`/`PadBridge`/`PadMouse`）、`e9f3d8ec9`（把 `InputDevice.INVALID_DEVICE_ID` 换成字面量 -1，修 #3387 引入的问题）。两个都不碰字符串资源，不需要补翻译。


- 2026-11-27 zh.12（`0.7.11-zh.12` / vc35）已推送 `1d431628d`，CI run 45940539154 全绿（构建/单测/签名/catalog 都过），测试包 `test-1d43162` 已发布，catalog preview 已指向它。
- 2026-11-27 机制改造落地：写 main 的三个 workflow 统一 `concurrency: main-write`（catalog-zh 原 cancel-in-progress=true 已关）；sync 的 push 改三次重试并在失败后按白名单恢复 fork workflow、必要时重跑编译预检；白名单收敛到 `tools/ci/fork-whitelist.txt` 单一来源；冲突判定与漂移检查都读该文件，二进制文件单独标注；新增 `tools/ci/fork-assertions.txt` 19 条特性断言；新增 merge 后上游 workflow 漂移检查；`publish-packs` 由 `pull --rebase` 改为 `merge`。
- 2026-11-27 定时 sync 自行跑通（run 45955178883 schedule success），上游再进 9 个提交（#3203/#3237/#3176/#3239/#3251/#3285/#3051/#3311 等），远端 main 已到 `dba4dd57a`，本地需 merge。
- 2026-11-28 合上游 13 提交（`ab99c1a3b`，merge `f253f058d`），其中 `#3322` 正是修 on-screen 布局的提交，11-27 那 3 条 `OnScreenLayoutTest` 红应随之中止；另有 `#3290` bottom 研究/指南面板、`#3021` Steam 启动 EA 游戏、`#3340`/`#3341` 性能。上游版本仍是 `0.7.11`/vc20，基线不用动。
- 2026-11-28 merge 后 aapt 报 `Found item String/theme_custom more than one time`：英文 14 条 `theme_custom*` 重复，中文 14 条 `stats_hud_*` 重复且被压成一整行（78 条挤在 L3715）。已修（`d60cd676d`），并补 `#3290` 12 条中文（`1e34442ed`）。沙箱 `compileReleaseKotlin` 24m21s 通过，产出 6098 个 class。
- 2026-11-28 zh.13（`0.7.11-zh.13` / vc36）已发布，7 个资产（APK、desktop、linuxfs、proton、bundle、两个 json），catalog `stable` 指向它。CI 46104172288 与 46110671248 全绿，`Gate the test results` 转 success，那 3 条 `OnScreenLayoutTest` 确认是上游 `#3322` 修掉的。
- 2026-11-28 Steam 会话改按应用语言设 `LANG`（`0c836e2a4`）：原先只有桌面会话设 locale，Steam/游戏压成 `C.UTF-8`，导致 winecfg、regedit 一直是英文。查 Wine 源码确认界面走 PE 资源 LANGID，只有 `LANG` 能驱动，`LANGUAGE` 无效。游戏会话仍保持 `C.UTF-8`。随 zh.14 发布。
- 2026-11-28 清理：删 `0.7.1-zh.9`、`0.7.1-zh.10` 两个单资产 release 与 8 个孤儿 tag（`0.2.0`/`0.3.0`/`0.3.1`/`0.4.0-zh1`/`0.8.0`/`0.8.1`/`0.7.1-zh.9`/`0.7.1-zh.10`），删前核过 catalog 与代码零引用；issue #1 结案。
- 2026-11-27 沙箱验证方式确定：`-Xmx2560m` + `kotlin.compiler.execution.strategy=in-process` + `--max-workers=1`，跑前清 `~/.gradle/caches/journal-1` 与 `*.lock`；收尾报 `Could not stop all services` / 缓存锁释放失败属环境噪音，看 `kotlin-classes/release` 产物与 `^e: ` 计数判定。

## 本地验证能力（2026-11-29 实测）

- 沙箱里 SDK 其实是齐的：`~/android-sdk` 有 platforms 34/35/36/37、build-tools 34/35/36、NDK 27/28/29；
  JDK 17 在 `~/jdk17`（17.0.2）。之前记的「没有 SDK、JDK 11」是没配 `JAVA_HOME` 造成的误判。
  写法：`export JAVA_HOME=$HOME/jdk17 ANDROID_HOME=$HOME/android-sdk`，`printf 'sdk.dir=...' > local.properties`（已 gitignore）。
- 可用：`./gradlew :app:mergeReleaseResources` 359 秒通过（冷启动，含配置阶段）。这正是两次 CI 挂掉的那个 task，
  以后改任何 res 先本地跑这一条，不用等 40 分钟往返。再快的粗筛是 `aapt2 compile --dir app/src/main/res`，1.7 秒。
- 不可用：`./gradlew :app:compileReleaseKotlin` 在 4GB 内存的沙箱上跑 45 分钟没有 class 产出，
  Gradle daemon RSS 涨到 3.4G、可用内存剩 45MB，等于在颠簸。Kotlin 层验证仍只能靠 CI。
  （11-28 那次 24m21s 跑通，环境内存比现在宽裕，不要拿那次当现在的基线。）

## 机制（2026-11-29）

- `tools/ci/check-resources.sh`（`06ed94f77`）：用 build-tools 里的 aapt2 编 `app/src/main/res`，
  两秒内报出裸单引号、裸百分号这类会让 `mergeReleaseResources` 挂掉的错。`pre_pr.sh` 在 res 有改动时调用，
  机器上没有 aapt2 就按跳过处理（退出码 2），不当失败。配 5 条回归测试。
- `tools/ci/repatch-res.py`（`4113c8c9a`）：上游 `game_zoom_hint` 写的是字面百分号，我们 29 个语言文件
  各加了一个 `formatted="false"`（与上游 diff 就只有这一个属性）。sync 冲掉后 `--check` 会报，不加参数则补回。
  `pre_pr.sh` 与 `fork-assertions.txt` 各接了一条。
- 实测：`pre_pr.sh` 改 res 时的实际输出是「aapt2 2 秒通过 → fork 资源属性核对 → 再进 Kotlin」，前两步都在秒级。

## 待决策

- [已废] cron 挪非整点：实测豆包定时任务「DroidDeck-zh 每日巡检」当前是 `30 10 * * *`（Asia/Shanghai），
  2026-11-29 10:30:54 触发，延迟 54 秒。GitHub 侧三个定时 workflow 是 00:00 / 04:00 / 06:00 UTC，没有延迟证据。
  之前记的「`0 0 * * *` 延迟约 7 小时」是旧配置或误记，判据不成立，不需要改。
- [ ] GPU 兼容层真机验证（设备枚举/帧率/Ubisoft 启动均未测，无真机，靠社区日志）

## 已完成（2026-11-28）

- [x] zh.12 废弃，直接发 zh.13（含上游 13 提交）
- [x] issue #1 关闭
- [x] 6 个孤儿 tag + 2 个单资产 release 清理
- [x] zh.14 发布：Steam 会话按应用语言设 locale（`0c836e2a4`），CI `46129261811` 全绿，release 7 资产，catalog stable 指向 zh.14
- [x] zh.15 合入上游 20 个 Vulkan/framegen 提交（`db12b8a1a` #3355 为首，Vulkan 设备丢失后恢复合成器），版本 vc38，推 `744fff2cc`
- [x] 删 `0.7.11-zh.13`、`0.7.11-zh.11` 两个残缺 stable 与对应 tag；删后仅剩 zh.14 一个正式版
- [x] proton 中文资源验证（P1）：`proton.tar.zst` 内 `winecfg.exe`/`regedit.exe`/`notepad.exe` 均自带 LANGID 2052（zh-CN）完整 STRINGTABLE，`LANG=zh_CN.UTF-8` 即可驱动中文界面，不需要重编 Wine

## 已修（2026-11-28 审查后）

- 退出登录竞态（`13255f3fb`）：`SteamLogout.apply` 原来排在 `killStragglers()` 前面，旧 Steam 退出时回写 `config.vdf` 会盖掉刚清好的版本。现在先杀残留进程、等它们真的消失（上限 2 秒），再清凭证；补了 `SteamLogoutTest` 四个用例。
- MirrorHub（`889ef0a9c`）：非 2xx 分支补 `disconnect`、`getResponseCode` 只调一次；缓存判定改成「差值 >= 0 才认」，时钟回拨不再永久命中；删掉全仓没调用的 `selectFastestSource`/`ProbeTask`（那条路径内部是串行 `get`，最坏 40 秒）。
- DownloadSource（`e7bcdfa9e`）：去掉 `api.github.com` 已提前返回后恒假的 `api` 判断与镜像过滤；`quickest` 不再在排序比较器里读 SharedPreferences。
- 一键安装（`839d85549`）：目录扫描同时认 `desktop` 包，bundle 解出的两个包都会装。

## 本批「输入链路 + 资源编译」收尾（2026-11-29）

- 合上游 12 提交（`#3387` 右摇杆翻页 + `e9f3d8ec9` 修 `INVALID_DEVICE_ID`），merge `017c13866`，只动
  `FrontEndActivity` / `PadBridge` / `PadMouse`，不碰字符串，翻译仍 4405/4405。
- 剪贴板发布失败仍按粘贴键（`309b10309`）：`publish` 吞异常让 `offerToGuest` 恒 true，失败时会把上一份剪贴板
  内容粘进游戏。改成 `publish` 返回 Boolean 一路透传，失败跳过按键并记日志。
- 底部面板放弃 text-input、与副屏统一走剪贴板（`fc1cb0702` / merge `d9b259179`）：`BottomDesktopPanel` 构造加
  `textFallback`，`onUnmappableText` 改为回调；`SessionActivity` 传 `::pasteViaGuestClipboard`，
  `SecondScreenPresentation` 传 `sessionActivity::pasteViaGuestClipboard`，失败时 Toast `input_paste_failed`。
  这样不用改 native、不用跨进程 IPC（`BottomDesktopCompositorService` 在 `:bottom_desktop` 进程，面板调不到）。
- 资源编译两连挂：
  1. [已废] 「`game_zoom_hint` 的字面百分号导致 `46257132295` 失败」——**这条是误判**。翻原始日志，那次任务里
     `Multiple substitutions ... game_zoom_hint` 只是 warning 行（hi/de/ja/ko/zh 各一条），真正让
     `mergeReleaseResources FAILED` 的是同一任务里的 `input_paste_failed`: `Invalid unicode escape sequence`
     → `does not contain a valid string resource`，即裸单引号。30 条 `formatted="false"`（`e0b6f49f5`）
     消掉的是 warning，不是失败原因。保留它是因为 AGP 打 warning、而 aapt2 命令行会按 error 处理，
     留着能让 `check-resources.sh` 干净；不提上游 issue 的理由见下一条。
  1b. 上游侧判据：AGP 的 merge 只把它记成 warning，所以上游 CI 是绿的，他们看不到问题。
  2. `46257724578`：`input_paste_failed` 报 `Invalid unicode escape sequence`，位置还错位到
     `input_strings.xml:3`。真实原因是英文值里 `Couldn't` 的裸单引号（`c57d2b69d` 改成 `Could not`）。
- 构建 `46258311885`（`c57d2b69d`）全绿：Build、单元测试、三个签名变体、`publish-test`、packs 全 success。
- **本地资源校验手段（重要）**：沙箱无 SDK 跑不了 `compileReleaseKotlin`，但 aapt2 是独立可执行文件。
  从 `https://dl.google.com/dl/android/maven2/com/android/tools/build/aapt2/8.9.2-12782657/aapt2-8.9.2-12782657-linux.jar`
  解出 `aapt2`（2.19-12782657）后，`aapt2 compile --dir app/src/main/res -o /tmp/x.zip` 约 1.7 秒完成全量资源编译，
  能直接抓到上面两类错误。改资源前先本地跑一遍，可以省掉一次 40 分钟的 CI 往返。Kotlin 层仍只能靠 CI。
- 待定：上游 `game_zoom_hint` 字面百分号要不要报 issue（现在 30 个文件是本地 patch，下次 sync 可能冲突）；
  中文输入要不要带设置开关、粘贴键是否暴露，尚无结论。

## 已修（2026-11-29）

- 发版校验误判（`cad565771`）：`verify-apk.py` 的中文覆盖检查按同名文件比对，而上游把 `input_command_zoom_*` 的英文放在 `input_strings.xml`、中文放在 `input_zoom_strings.xml`，于是 zh.17 的发布前校验报「`input_strings.xml` 缺 2 条」，发版在第 6 步就停了。判定改成 en 该文件的键减去中文侧全量键集合。整份中文文件漏掉时这些键在全量里也不存在，照样报失败，检查强度没降。本地按三种情形验过：真实资源通过、删整份文件报 2 条、删单条报 1 条。

## 中文输入：现状与路线（2026-11-28 核查）

- 现状（实锤）：字符走 evdev 键码。`KeyboardHost.type()` 用 `CharKeyEvent` 把 codepoint 挂在
  `getUnicodeChar()` 上，交给 `GuestKeys.send()` 去映射 `EvdevKeys.fromKeyCode`；汉字没有 evdev
  键码，`evdev <= 0 && scanCode <= 0` 直接 `return false`，字符被丢掉。键盘里的中文进不去 guest。
- 底座已存在（实锤）：`SessionClipboard.kt` 写 `filesDir/session/android-clipboard`；
  `droiddeck-session:636` 用 `DD_ANDROID_CLIPBOARD` 拉起 `droiddeck-clipboard`，后者（`tools/linuxfs/clipboard/clipboard.c`）
  inotify 监听该文件并把它发布成 X11 clipboard。剪贴板这条链是通的。
- 不走 `winlator-input-kit` 的 keysym 方案：它的前提是有 X 协议注入点（`0x01000000 | codepoint` 当 keysym 发给
  xserver），本仓库输入是写 evdev 环（`heldKeys.set` → fakeinput ring），没有 X 注入通道。接过来要先补一层
  X 协议客户端，比剪贴板路线重得多。
- 已落地（`a103678bf`，CI `46174125366` success）：`KeyboardHost` 加 `onUnmappableText`，`type()` 遇到非
  ASCII 整串交给它；会话侧先 `SessionClipboard.offerToGuest` 写 guest 剪贴板，120ms 后发粘贴键——桌面会话
  `Shift+Insert`，其余 `Ctrl+V`。纯 ASCII 仍走 evdev 逐键，行为不变。四例单测覆盖 CJK、混排、带重音拉丁文、无 sink。
- 未覆盖：底部桌面面板的键盘（`BottomDesktopPanel.kt`）和副屏键盘（`SecondScreenPresentation.kt`）各自建
  `KeyboardHost` 且没接 sink，从那两个入口打中文仍丢弃，与旧版一致。要不要一起接没定。
- 已知副作用：发布前会顶掉 guest 里原有的剪贴板内容；且 `publish` 在主线程写文件（几十 KB 级，未见卡顿）。
- 未验证-需真机：wine/Proton 是否取 `UTF8_STRING` 而非 `STRING`、粘贴键是否被游戏窗口拦截、120ms 够不够
  Xwayland 重新发布 selection。

## 已修

- `sync-upstream.yml` 加「上游 workflow 改动」报告步骤（`7023a2e9e`）：合并完、回退完 workflow 之后，统计本轮上游提交碰了哪些 workflow 文件（提交数 + 行数），写进 step summary，并更新一条固定标题的 issue「上游改动了保留下来的 workflow（需人工移植）」。只算本轮新增的上游提交，不拿整树 diff——两边 workflow 早就分叉，整树 diff 每天都会报 build.yml 几百行的假噪音。issue 更新失败只打 warning，不影响同步本身。
- `build.yml` 单测步骤遇到 Maven 429 重跑（`6562bf1ca`）：合并上游 #3418 时 `build.yml` 被整份保留成我们的版本，把「429 重跑单测」丢了，而同一提交里的断言更新合了进来，`Gate the test results` 因此红了一次（run `46367219586`）。补回重跑，只认日志里确实是 Maven 依赖下载的 429，累计超过 8 分钟不再重跑，避免 Gradle 挂死时叠第二次。缓存键仍按 Robolectric 版本（不用上游的 run_id 键：每次多存近 800 MB），断言改成锁这个不变量。
- `tools/ci/classify-known-differences.py`（新增，`211568232`）：Python 测试的「已知 fork 差异」改成按失败原因判。以前是 5 条用例全名的白名单，上游改测试名或新加同类用例就漂。现在看 KeyError 的键是否落在 `ABSENT_JOBS`（上游 build.yml 的 jobs 减去本仓的），`--list` 打印当前口径。CI 的 `pytest-known-differences.sh` 和本地 `tools/pre_pr.sh` 都调这个脚本，口径统一。
- `tools/i18n/pick-up-new-strings.py --zh-report`（`40de92956`）：按文件对比英文源和 zh-rCN，输出目标文件、key、英文原文，合并上游后直接拿这份清单翻译。
- `tools/i18n/check-strings.py`（新增）：合并后自检重复定义、一行多条、en/zh 缺失、占位符不一致、XML 可解析。`build.yml` 与 `sync-upstream.yml` 各接一步，本地也能直接跑。
- [已废]「test 包堆积 2.2 GB 该清理」：`build.yml:1089` 的 `KEEP: 2` + `publish-test` 里 `gh release delete --cleanup-tag`，每次发测试包都会把更老的删到只剩 2 个。巡检时看到 4 个是两次发布间隔里的瞬时状态，不是缺陷，不用手工清。
- [已废]「`sync-data-packages` 搬走旧版数据包 = 缺陷」：核过 `sync-data-packages.yml:257-265` 与 `tools/release/repoint-packages.py`，删旧版同名资产是为避免每版堆 2.7 GB 重复文件，且脚本会把旧 release 的数据包说明段重写成「已迁到最新版」并指向最新 tag，不是死链。数据包与 App 版本无关，旧 APK 配最新包可用。之前判为 P1 缺陷是误判，不改。
- [已废]「`pick-up-new-strings.py` 压行、不查重」：核过代码，脚本逐条 `render_entry` 追加，且拿 `local_keys` 做过本地去重，本身没有压行逻辑。这次重复的真实来源是手工 merge 时先跑补词再 merge，两段并存；至于那一行 78 条挤在一起是谁造成的，未定位，记疑点。

- `tools/ci/peer-watch.py` + `tools/ci/peers.json` + `tools/tests/test_peer_watch.py`（新增，`da0067772`）：同行巡检从「每天让模型读 API」改成读基线比对。每仓两次请求拿 head SHA、star、archived；只有 head 变或归档翻转报 CHANGED 并以退出码 1 结束，`pushed_at`/star 变化只作 NOTE——上游 ref 操作也会动 `pushed_at`，当事件会天天假报警。`--forks` 扫 fork 列表按「近 N 天推送 + star 门槛」挑清单外的候选，只输出不动文档。基线 14 个仓库，含已归档的 WinNative（留着头，防它复活）。单测 10 条本地全绿。
- 巡检 query 基线已更新（任务 `17876587908098`）：原先写「上游 0.7.1/vc19、我们 zh.3/vc26」，实际是上游 `0.7.11`/vc20、我们 `0.7.11-zh.18`/vc41；另外删掉「`game_zoom_hint` 报上游 issue」的旧建议，补进 fork 增量比对与新同行判定口径。时间表未动，仍是 `30 10 * * *`。

- 上游 13 提交合并（`e4227543c`）：Quest 端 agent 接入、framegen 空间后置上采样、effect 管线按需创建，外加 guest mount 路径、手柄识别、display 提交时序几条修复。构建 `46619282298` 全绿，Gate 的 `py` / `unit` 都是 success（不是 skipped）。
- 合并资源冲突的口径（本轮定）：上游把 `agent_*` / `lab_*` 整块从 `upd_` 段落之后挪到了前面，直接取上游侧会在原位置留一份，和已有条目撞成 200 条重复英文键 / 137 条重复中文键——aapt2 只在 `check-resources.sh` 编译时才报 duplicate，所以合并后这一步不能省。做法：按块去重，保留本 fork 的条目、只补上游真正新增的键；上游改过措辞的 27 条英文（如 `main_non_adreno_text` 改成通用图形后端、`rail_agent` 从 Agent 改成 Dev Harness）采用上游文案，中文同步改写并逐条核对占位符。
- 上游自己也带 `values-zh-rCN`（约 4000 键），和本 fork 译文同名不同译的地方非常多。合并时不能整段取上游中文，会把术语统一冲掉；只按英文侧实际变更的条目对齐中文。


- workflow 漂移报告步骤首次真跑（`46642337257`，步骤 16）：上游这轮 3 条提交都没碰 `.github/workflows/`，步骤正常执行、没有误报 issue（open issue 数仍为 0）。「有改动时建/改 issue」这条分支仍只有桩测覆盖，等上游真改 workflow 才能验。
- 上游 gamescope 从 `gamescope-3.16.29-f3a45b31` 换到 `gamescope-3.16.29-cb9c4861`（源里带两个新补丁：转发缓冲等 scanout、合成光标不再把默认箭头转给宿主）。`build.yml` 的 preloads 步骤会按 `tools/gamescope/release.env` 拉 `gamescope.tzst` 并校验 `GAMESCOPE_SHA256`，所以这类改动会随 APK 走，不需要另建组件链。构建 `46643036573` 日志里 `gamescope.tzst: OK`，新 tag 的 sha 与 release.env 一致。
- 这轮合并后 `build.yml` blob 仍是 `2725ae36`（sync 照旧整份保留本 fork 的 workflow），说明回退逻辑在新加的「报告」步骤前后都没被破坏。


## 疑点与待办

- auto-sync 的调度漂移（实测）：`sync-upstream.yml` 的 cron 是 `0 0 * * *`，但最近三次实际触发在 `05:52Z`、`06:31Z`、`06:57Z`，即北京时间 13:52 / 14:31 / 14:57，比设定晚 6 小时左右（GitHub 公共 runner 的 schedule 队列延迟）。2026-11-30 11:00 实测 origin/main 落后上游 27 条。结论：不能指望当天自动落，查上游要靠 `peer-watch.py` 手动跑；这条是平台行为，不是我们的缺陷，但漏检窗口最长约 6 小时。
- [x] zh.18 已发（`0.7.11-zh.18` / vc41）：从绿构建 `46619282298`（`e4227543c`）取包，发布 job `46635681842` 全绿，7 个资产（APK + linuxfs/desktop/proton 数据包 + 两份清单），catalog `stable` 已切到 vc41，`sha256` 与 GitHub 资产 digest 一致。发布说明首行手写，含「文案改动」措辞重复，已 PATCH 修正并触发 catalog 重刷（`46636125883`）。
- [实锤] 上游对 workflow 的改动一律被丢，且没有提醒渠道。`sync-upstream.yml:144-163` 为绕开「App token 没有 workflows 权限」，把 `.github/workflows/` 下 merge base 里存在的文件全部 checkout 回去，上游新增的 workflow 直接删；注释写「靠 fork-drift.yml 每周提醒」，但 `fork-drift.yml` 是上游文件，本 fork 的 workflows 目录里根本没有，等于没有提醒。
  今天第一次撞上代价：上游 #3418 改的是同一提交里的两半——`build.yml` 被丢掉、测试断言却合进来，`Gate the test results` 红了一次构建（`46367219586`），修它花了额外一轮（`6562bf1ca`）。
  轻量版已做（`7023a2e9e`）：sync 合并后只统计本轮上游提交碰了哪些 workflow 文件，写进 summary 并更新固定 issue。彻底版（带 workflow 权限的 PAT 推送 + 按 `fork-whitelist.txt` 保留自有文件）没做——两边 workflow 已分叉，直接放开会把 test-gate 结构、中文注释、缓存策略一起冲掉，收益和轻量版一样，成本高一个档。
- [已验前置、待决策] DirectAudio NEON 混音：wallentx 的补丁对齐的 DirectAudio 版本与我们完全相同（`52aedbf8` / `directaudio-linux-v1.1.0` / sink sha 一致），但它落在 game unixlib 上，要自编 drv：需 `ValveSoftware/wine@e60892cc` 与 `CachyOS/wine-cachyos@2ce6b44c` 两套 ABI 各编一次，ABI 表不对会编出无声驱动（他们脚本自带 mmdevapi `unixlib.h` sha 校验）。这意味着恢复一条 90 分钟级组件自编链，且音频只能真机听测。补丁与脚本已留档在会话目录 `DroidDeck-同行改动留档/directaudio-neon/`，推进前要先定「是否恢复组件自编链」。
- 驱动源观察项：`TurnipReleases.kt` 的四个来源里还挂着 `WinNative-Emu/Drivers`（该组织 11-02 已归档）。现有 release 还能拉，新驱动不会再有；等上游处理，不主动改。
- 巡检口径修正：上游「CI-only」提交不能当无关事件忽略——它的测试/脚本那一半会随 merge 落地，而 workflow 那一半不会（见上一条）。以后巡检要把「同一提交里是否含 tools/tests 改动」纳入判断。


## 规则

见本轮 AGENTS.md（2026-11-27 九条）。要点：先盘点→再分析→最后改；禁降 SDK／关测试／注释报错／放宽阈值；推、发、删、合必须用动作词并向用户确认；收尾四段（交付物／证据分实测文档推断／未核实／漏做）。
