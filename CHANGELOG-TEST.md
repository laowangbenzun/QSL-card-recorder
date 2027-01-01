# 内部测试包与日常迭代构建记录（归档备查）

> 本文件完整归档 1.0.1 之后的内部调试签名构建与日常迭代过程记录（含版本号临时保持不变、固定调试签名与过程验证说明），不在 App 关于页展示。
> 正式对外的更新日志见 `CHANGELOG.md`：2.0 正式版发布前的内部构建记录已合并进 `[2.0]` 正式版；2.0 之后至 2.3 之前的 15 个日常迭代（`测试版 20261227-17` 至 `测试版 20261228-31`，对应序号 17–31）的全部实质功能与修复已于 2026-12-28 合并进 `[2.3]` 正式版（versionName 2.3 / versionCode 50，正式签名）；2.3 之后至 2.4 之前的 3 个日常迭代（`测试包 20261231-32` 至 `测试包 20270101-34`，对应序号 32–34）的全部实质更新已于 2027-01-01 合并进 `[2.4]` 正式版（versionName 2.4 / versionCode 51，正式签名），下方过程记录原样保留备查。

## 测试包 20270101-34（2.3 后日常迭代 · 序号 34）

- **交付文件**：`QSL卡片记录-测试版-2.3-20270101-34.apk`（调试签名 `keystore/debug.keystore`，证书 SHA-256 `935ff973775ead04efeed8bdfc0f34fafce015fb11769e84e611ab843d9837a5`）。与上一测试包 2.3-20270101-33 同证书，可直接覆盖安装；不能直接覆盖 2.3 正式包。
- **需求来源**：王总真机截图反馈「图中这串文字太影响美观，改为在开关旁边加个感叹号，点击后显示文字内容」；圈选的是设置页「启动与输入」中「主页一言签名」与「呼号输入键盘」共用的一段长说明。
- **实现明细**：
  1. 设置页移除原来直接铺开的长说明 `ioHint` 文本，改为在「主页一言签名」开关左侧增加一个 28dp 圆形感叹号入口（内容描述「启动与输入说明」）。
  2. 点击感叹号弹出「启动与输入说明」窗口，原文完整保留（主页一言签名开关行为、网络说明、长按出处，以及内嵌呼号键盘的弹出与切换说明），底部「知道了」关闭。
  3. 仅调整展示入口，未改动开关、网络请求、协议或设置持久化逻辑；`SettingsPanel.toggleRow` 新增可选的右侧说明入口重载，未传说明的其他开关行保持原样。
- **测试与构建归档**：`Round30HitokotoTest` 新增 `testStartupInputHintCollapsesIntoInfoDialog`（断言长说明不再直接显示、感叹号与开关同一行且可点击、弹窗保留两段原文），该类 9 项全过；完整套件 **226 项中 225 项通过**，唯一失败仍是临时 Robolectric 4.18.1 环境下既有的 `HyperUiMotionTest.testAuroraBackdropRetouchCancelsFadeInertiaFollowAndIdleStops` 动画帧兼容断言（非本轮改动）。`README.md` / `README.en.md` 测试总数同步为 226，并补充 Round30 说明入口说明。`QSL_DEBUG=1 bash build.sh` 通过；APK **723,772 字节**，APK SHA-256 `e537cfd31776a100c690ce3ebc036e5e1bd1e17a544bf7c6fd964de959c06e66`；`versionName=2.3`、`versionCode=50`、仅 `INTERNET` + `RECORD_AUDIO` 两项权限；APK 不含 `org/robolectric` 引用；`Consent.VERSION=6` 保持不变。
- **铁律遵守**：`versionName=2.3`、`versionCode=50`、`AndroidManifest.xml` 仅 2 项权限不变；正式版更新日志 `CHANGELOG.md` 与 `Changelog.java` 保持原样；本地 HEAD 仍为 `a1baa84`，本轮改动未 commit、未推送 GitHub。

## 测试包 20270101-33（2.3 后日常迭代 · 序号 33）

- **交付文件**：`QSL卡片记录-测试版-2.3-20270101-33.apk`（调试签名 `keystore/debug.keystore`，证书 SHA-256 `935ff973775ead04efeed8bdfc0f34fafce015fb11769e84e611ab843d9837a5`）。注意：与 2.3 正式包及历史 2.0 测试包（证书 `60e4d4e4504f03f3aafd3e2853a91e669491e2420b9e2b88d4b7dcd813d45d0b`）签名均不同，不能直接覆盖正式包；与上一测试包 2.3-20261231-32 同证书，可直接覆盖安装。
- **需求来源**：王总提出「做一个新功能，检查软件更新，默认每天一次，在设置里可以调整是否自动检查更新」，随后要求「打个测试版本的包」。
- **实现明细**：
  1. 更新检查核心：新增 `UpdateClient`（原生 `HttpURLConnection` 请求 GitHub 最新正式 Release，无第三方库；不返回草稿/预发布；解析前校验 `http/https` 链接；成功响应限 512KB；连接超时 5 秒、读取超时 8 秒；`notes` 最长 12000 字；按版本号数值比较，如 2.10 > 2.9）与 `UpdateManager`（`AUTO_CHECK_INTERVAL_MS = 24h`，自动检查需已同意协议、开关开启且距上次检查满 24 小时；成功或失败都写入 `last_update_check_ms`，因此失败不会循环重试；手动检查不受间隔和开关限制；同一时间只允许一个检查任务；手动检查失败显示具体原因）。
  2. 自动与手动检查：应用启动或回到前台后延迟 1.2 秒，自动检查满足条件时最多每天发起一次；离开前台清理未执行的回调。设置页「数据」卡后新增「软件更新」区：行「检查软件更新」（显示检查中/已是最新版本/发现新版本）与开关「自动检查更新」（默认开启，立即持久化，关闭后仍可手动检查）。检查过程不自动下载、不自动安装。
  3. 发现新版：弹窗显示当前版本、最新版本、发布说明和「下载 APK」「发布页」按钮；APK 链接来自 Release 资产（仅当链接为 `http/https` 时提供），否则只提供发布页；用户点击链接后才交给系统浏览器。
  4. 隐私与文档：新增更新检查这一联网用途，`Consent.VERSION` 由 `5` 升至 `6`；`AgreementActivity` 日期更新为 `2027年1月1日`，说明检查 GitHub 最新版本信息、不携带呼号/日志/设备标识、默认每天最多一次、可在设置关闭、不自动下载安装。`AboutActivity` 与 `README.md`/`README.en.md` 同步。未改 `CHANGELOG.md`、`Changelog.java` 的正式版历史。
- **测试与构建归档**：新增 `Round33UpdateTest` 5 项（Release 解析与版本比较；协议/开关/每日节流/手动检查；设置开关默认开启与持久化；更新弹窗展示及只放行 `http/https` 链接；MainActivity 回前台每日一次自动检查）。`Round30HitokotoTest`、`Round31UxMotionTest`、`HyperUiMotionTest` 的协议版本断言由 5 改为 6，并同步协议日期与隐私文案断言；`tests/run-tests.sh` 注册 Round33（共 11 个测试类）。本机 aarch64 上仓库固定 Robolectric 4.12.2 的 SQLite native 不可用，仍在临时副本使用 Robolectric 4.18.1 / android-all 15 验证：**225 项中 224 项通过**；唯一失败是临时测试环境中既有的 `HyperUiMotionTest.testAuroraBackdropRetouchCancelsFadeInertiaFollowAndIdleStops` 动画帧兼容断言（非本轮改动），Round33 5 项全过。`QSL_DEBUG=1 bash build.sh` 清单检查与签名通过；APK **723,772 字节**（约 706.8 KiB），APK SHA-256 `e0e0fce01b9b57b37d0f9a26ad9bb446791f925a7792120af6b7b3b59dcfbeeb`；`aapt dump badging` 核对 `versionName=2.3`、`versionCode=50`、仅 `INTERNET` + `RECORD_AUDIO` 两项权限；APK 的 dex 含 `UpdateClient`/`UpdateManager`/`UpdateUi`，且不含任何 `org/robolectric` 引用。
- **铁律遵守**：`versionName=2.3`、`versionCode=50`、仅 2 项权限保持不变；因新增联网服务与协议内容，`Consent.VERSION` 已按隐私政策实质变更由 5 升至 6；正式版更新日志保持原样；本地 HEAD 仍为 `a1baa84`，本轮改动未 commit、未推送 GitHub。

## 测试包 20261231-32（2.3 后日常迭代 · 序号 32）

- **交付文件**：`QSL卡片记录-测试版-2.3-20261231-32.apk`（调试签名 `keystore/debug.keystore`，证书 SHA-256 `935ff973775ead04efeed8bdfc0f34fafce015fb11769e84e611ab843d9837a5`）。注意：与 2.3 正式包及历史 2.0 测试包（证书 `60e4d4e4504f03f3aafd3e2853a91e669491e2420b9e2b88d4b7dcd813d45d0b`）签名均不同，不能直接覆盖。安装前先在「设置 → 数据」导出备份 zip，卸载旧包后再安装。
- **需求来源**：用户真机截图反馈「图一“高功率”没有识别出；图二超出 token 预算」。
- **实现明细**：
  1. 定性功率保留：`VoiceQsoParser` 新增 `P_POWER_QUALITATIVE`（最大/最小/中等/高/大/中/低/满/半/微/全功率，可带「发射/工作/通联」后缀）与 `extractQualitativePowerFromText`、`appendQualitativePowerNote`；本地解析、AI 提示词规则 9/11、AI 后处理清洗统一为「power 仍只存纯数字，未报瓦数时留空；定性描述归入 comment 且不重复，不编造瓦数」；「小功率」仍按原有 `/QRP` 后缀处理。
  2. 思考输出防截断：`AiVoiceEngine` 思考预算 low 2000→8192、high 4000→16384（关闭思考仍为 380）；思考模式读取超时由 30 秒改为 60 秒（关闭思考仍为 20 秒）；DeepSeek 思考模式遇到 `finish_reason=length` 或截断解析异常时自动重试 1 次，预算翻倍且封顶 32768；重试仍失败或截断时退回本地规则，并保留原声、AI 原始输出/思考过程/提示词；成功解析但被截断时在摘要标出「已保留可解析字段」。Round28 的预算/超时断言同步更新。
- **测试与构建归档**：新增 `Round32VoiceFixesTest` 3 项（`testQualitativePowerIsKeptInCommentLocallyAndByAiSanitize`、`testThinkingBudgetsAndRetryAfterLengthTruncation`、`testThinkingTruncationExhaustsRetryThenFallsBackToLocal`），`tests/run-tests.sh` 注册 Round32。本机 aarch64 上仓库固定 Robolectric 4.12.2 的 SQLite native 不可用，故在临时副本使用 Robolectric 4.18.1 / android-all 15 验证：**220 项中 219 项通过**；唯一失败是临时测试环境中既有的 `HyperUiMotionTest.testAuroraBackdropRetouchCancelsFadeInertiaFollowAndIdleStops` 动画帧兼容断言（非本轮改动），Round32 3 项全过。`QSL_DEBUG=1 bash build.sh` 清单检查与签名通过；APK **715,580 字节**（约 698.8 KiB），APK SHA-256 `1c4b7a1afc73fe99f771f1e983c40972e56804fca355cad2d0bf248ff705328f`；`versionName=2.3`、`versionCode=50`、`Consent.VERSION=5`、两项权限（INTERNET + RECORD_AUDIO）均未变。`Changelog.ALL`、`CHANGELOG.md` 不改，测试版仅归档于本文件，不在 App 关于页展示。
- **铁律遵守**：`versionName=2.3`、`versionCode=50`、仅 2 项权限不变；`Consent.VERSION=5` 不变（无新增联网服务或隐私实质变更）；正式版更新日志保持原样；本地 HEAD 仍为 `a1baa84`，本轮改动未 commit、未推送 GitHub。

## 测试包 20261228-31（2.0 后日常迭代 · 序号 31）

- **交付文件**：`QSL卡片记录-测试版-2.0-20261228-31.apk`（固定调试签名 `keystore/debug.keystore`，可覆盖安装，历史数据保留）。
- **需求来源**：王总提出「1. 正常启动多选后返回应当是退出多选功能，而应用中为直接退出应用；2. 查看卡片大图详情增加图片目录的显示，以及在详情旁再加一个保存到相册按钮；3. 在关于页底部增加灰字内容 powered by laowangbenzun；4. 通联页部分动效缺失」。
- **实现明细**：
  1. 多选返回修复：`MainActivity.onBackPressed()` 最前面新增 `if (selecting)` 分支，依次收起内嵌键盘、清除 `search` 焦点、`hideKeyboardOnly()` 并调用现有 `exitSelect()`（清空 `selectedIds`、`refreshSelectBar()`、`refreshVisibleSelectionUi(false)`），随后 `return` 不再触发 `super.onBackPressed()`。
  2. 大图详情与保存到相册：`ImageViewerActivity` 在 `文件名` 下新增「图片目录」与「相册目录」两行（`addInfoRow` 返回 value `TextView` 便于原地刷新）；右上角 `infoBtn` 左侧（`rightMargin=68dp`）新增玻璃胶囊「保存到相册」并接入 `playChromeEntrance` 错落掉落动画；详情弹窗按钮改为 Positive「保存到相册」（自定义 `OnClickListener` 不 dismiss 弹窗）+ Negative「关闭」。API 29+ 通过 `MediaStore`（`Pictures/QSL卡片` 目录，`IS_PENDING` 事务）原图字节流直写；API 24–28 回退 `ACTION_CREATE_DOCUMENT` SAF 另存并在 `onActivityResult` 中流拷贝。内置包内测试钩子 `testAlbumSaver` 便于测试验证保存链路及真实字节一致性。
  3. 关于页署名：`AboutActivity` 在 `Changelog.ALL` 全部更新日志卡后追加 `tag="aboutPoweredBy"` 的居中灰字 `powered by laowangbenzun`（`p.sub`、12sp、alpha 0.85），保留原版本小字「语音速记可选联网」文案。
  4. 通联动效补齐：`QsoLogPanel` 中 `saveBtn` 提为成员字段；`setAdvExpanded` 改为 `ValueAnimator` 平滑高度+alpha+translationY 过渡（`WRAP_CONTENT` 终态恢复、动画身份比对 + cancel 标志防连点覆盖、`testAnimatorScale=0` 立即终态）；`listView` 绑定 `Motion.bindGridItemMotion`；`selectMode` 选中项变化时 `Motion.pop` 与 `extraModeChip` 淡入；保存成功 `Motion.confirmPulse(saveBtn)` + `refreshData(true)`（列表 alpha 过渡 + 首条新 QSO 滑入淡入）；`clearBtn`/`resetTv` 加 `Motion.pressFeedback`；空状态出现淡入；`VoiceQsoController` 麦克风按钮仅在录音 `active` 状态翻转时 `Motion.pop`（去重不影响音量刷新）。
- **测试与构建归档**：全量 JUnit + Robolectric 测试 **OK (216 tests)**（原 204 项全部回归通过，新增第 31 轮专项 `Round31UxMotionTest` 共 **12 项**：长按/enterSelect 与顶部「多选」按钮两条进入路径下的多选返回分层退出且绝不退出应用、退出多选后再次返回正常退出、搜索词与键盘叠加态保护、大图右上角保存按钮位于详情图标左侧且布局不重叠、详情弹窗「图片目录/相册目录」行与「保存到相册/关闭」双按钮、弹窗内与右上角两处入口保存真实路径回调且字节与原 PNG 逐字节一致、多图切 index 后保存当前对应原图、弹窗内保存不自动关弹窗并原地刷新「已保存至 Pictures/QSL卡片/...」目录提示、低版本 SAF `ACTION_CREATE_DOCUMENT` 分支与 Android 10+ MediaStore 分支路由隔离且不申请存储权限、文件名/MIME/父目录工具与异常清理、关于页 `powered by laowangbenzun` 为末尾最后子 View 且保留原「语音速记可选联网」版本小字、「详细」折叠区关闭动画立即终态/开启高度插值动画结束恢复 `WRAP_CONTENT`/快速连点取消竞态终态正确、列表已绑定 `Motion.bindGridItemMotion` 触摸微动效且保存新 QSO 入库并保留设备天线功率、模式切换（快捷模式与 `AM` 额外模式胶囊）显隐状态正确、空列表淡入状态正确、Manifest 仅 2 项权限与 `versionName=2.0`/`versionCode=49`/`Consent.VERSION=5` 守护）。产物 `QSL卡片记录-测试版-2.0-20261228-31.apk`（固定调试签名 `keystore/debug.keystore`），大小 **727,868 字节**（约 710.8 KB），APK SHA-256 `e4a9c7501c2ccbdf397f005986dd7197850cc51b1e4abe07b4b147c771da6abc`，签名证书 SHA-256 `60e4d4e4504f03f3aafd3e2853a91e669491e2420b9e2b88d4b7dcd813d45d0b`；已核验正式 APK 的 dex 包含全部新增文案与类逻辑且 **不含任何 `org/robolectric` 字节引用**，`aapt dump permissions` 仅 INTERNET + RECORD_AUDIO 两项。`versionName=2.0`、`versionCode=49`、`Consent.VERSION=5` 与 `Changelog` 中 2.0 正式版 18 条均未改动，本地 HEAD 仍为 `97b73a9`（未提交、未推送 GitHub）。
- **铁律遵守**：`versionName=2.0`、`versionCode=49`、`AndroidManifest.xml` 仅 2 项权限不变；`Consent.VERSION=5` 不变（本轮无新增联网服务或隐私实质变更）；`Changelog.ALL` 中 2.0 正式版保持原 18 条不变；HEAD 保持 `97b73a9` 未 commit、未 push 到 GitHub。

## 测试包 20261228-30（2.0 后日常迭代 · 序号 30）

- **交付文件**：`QSL卡片记录-测试版-2.0-20261228-30.apk`（固定调试签名 `keystore/debug.keystore`，可覆盖安装，历史数据保留）。
- **需求来源**：王总确认采用「方案 A（主页副标题一言签名）默认开启，并改隐私政策，只在每次应用启动时 get 一次」。
- **实现明细**：
  1. 新增 `HitokotoClient.java`：原生 `HttpURLConnection` GET + `org.json` 解析（零第三方库），固定 `c=i&c=k&c=d`（诗词/哲学/文学）、长度 `4~20`、`encode=json&charset=utf-8`；超时连接 3000ms / 读取 3500ms；支持 gzip、HTTP 4xx/5xx 抛 `HttpException`；解析时严格处理 `from_who: null`（`isNull` 判空，不产出 `"null"` 字符串）与换行折叠单行，HTTP 400 错误体因无 `hitokoto` 字段返回 null。
  2. 新增 `HitokotoManager.java`：进程级 `sProcessFetchAttempted` 原子守卫保证每次应用启动最多一次 GET；本地私有 `hitokoto_cache` 持久化缓存最近一条网络句供冷启动秒显；失败静默回退缓存或 12 句本地精选诗词/电波寄语；点按副标题仅走本地句池换句不联网；监听器弱引用并在主线程回调，`MainActivity.onDestroy` 注销防泄漏。
  3. 主页与设置联动：`MainActivity` 仅在 `Consent.hasAgreed` 为 true 后才执行 `initHitokotoSubtitle()`（未同意时仍照旧跳协议页并 `finish`），副标题单行 `ellipsize=END`，开启一言且有句子时显示一言，关闭时显示原四句固定文案并带淡入淡出切换；长按出处弹窗带「查看原句」（跳 `https://hitokoto.cn/?uuid=...`，捕获无浏览器异常）与「换一句本地寄语」。`SettingsPanel` 「启动与输入」卡新增 `toggleRow("主页一言签名", 默认 true)` 与说明文案，开关切换通过 `onDataChanged` 立即刷新主页副标题。
  4. 隐私政策更新：`AgreementActivity` 更新日期改为 `2026年12月28日`，修改「一、服务说明」1/2 条、「二、数据与隐私」第 1 条（`INTERNET` 用途、启动一次 GET、不携带个人数据、IP 限流说明、缓存与关闭路径，改为「不使用上述语音功能且关闭主页一言签名时……不发起任何网络请求」）和第 7 条；`Consent.VERSION` 由 `4` 升至 `5`，老用户升级须重新同意协议后才进入主页触发一言请求。
- **测试与构建归档**：全量 JUnit + Robolectric 测试 **OK (204 tests)**（原 196 项全部回归通过，新增第 30 轮专项 8 项：协议版本 5 与隐私文本、`from_who=null`/HTTP 400 错误体/换行折叠解析、本机回环 `HttpServer` 实测 `DefaultTransport` GET 与 400 抛错、启动一次 GET 与旋转/重建/点按零重复请求、未同意协议与关闭开关零联网双保险、长按出处弹窗与本地寄语弹窗、断网本地兜底与跨进程磁盘缓存、设置页开关持久化）；另加固 `HitokotoManager` 内部 `Consent.hasAgreed` 双保险，并以运行时是否存在 `org.robolectric.RuntimeEnvironment` 类确保测试 JVM 默认绝不向公网发起真实请求。产物 `QSL卡片记录-测试版-2.0-20261228-30.apk`（固定调试签名 `keystore/debug.keystore`），大小 **723,772 字节**（约 706.8 KB），APK SHA-256 `ab20a3f832b8726bd1a475f78dc71a6a5ec0b03c874ccd9c54a936e2f1984c59`，签名证书 SHA-256 `60e4d4e4504f03f3aafd3e2853a91e669491e2420b9e2b88d4b7dcd813d45d0b`；已用脚本核验正式 APK 包含 `HitokotoClient`/`HitokotoManager` 且 **不含任何 `org/robolectric` 类**（保证真机必走真实一言接口）。`versionName=2.0`、`versionCode=49`、两项权限保持不变，仅 `Consent.VERSION` 按隐私政策实质变更由 4 升至 5，本地 HEAD 仍为 `97b73a9`（未提交、未推送 GitHub）。
- **铁律遵守**：`versionName=2.0`、`versionCode=49`、`AndroidManifest.xml` 仅 2 项权限不变；HEAD 保持 `97b73a9` 未提交、未推送 GitHub。

## 测试包 20261228-29（2.0 后日常迭代 · 序号 29）
- **文件名**：`QSL卡片记录-测试版-2.0-20261228-29.apk`；版本号保持 `2.0 (49)` 不变；固定 `keystore/debug.keystore` 调试签名；未 commit / push GitHub；权限白名单仍严格为 INTERNET + RECORD_AUDIO。
- **需求来源**：王总提出「在通联里增加记录设备名称 天线名称 和功率。ai提示词记得同步更新」。
- **技术盘点**：底层 `power`（`QslCard`/`QsoRecord`/`QsoItem`/`cards`/`qsos`/`card_qsos` 及 ADIF `TX_PWR`）原本已存在但藏在「详细」折叠区且语音链路未接入；`rig` 与 `antenna` 为全新全链路字段；第 26 轮临时塞进 `comment` 的设备型号本轮正式迁移归位到专属 `rig` 字段。
- **改动清单**：
  - 数据层：`QslCard`/`QsoRecord`/`QsoItem` 新增 `rig`/`antenna`（`power` 复用为纯数字字符串 W）并同步 `copy`/`toViewCard`/`fromCard`/`fromMainCard`；`QslDb` 版本 `10→11`，三表 `onCreate` 与 `onUpgrade`（新增通用 `addTextColumnToTableIfMissing`）补齐 `rig`、`antenna` 列并兜底 `power` 列，`values`/`qsoValues`/`extraValues` 与对应 `read` 方法全部读写新列。
  - 备份与交换：`Backup` 三个 CSV 表头与行末尾追加 `rig,antenna`（解析器 `cell(row,col,name)` 按表头名取列，缺列自动返回 `""`，兼容旧备份）；`Adif` 导出 `MY_RIG`/`MY_ANTENNA`（与 `TX_PWR` 一起）、导入兼容 `RIG`/`ANTENNA` 别名；`AdifIO` 合卡明细导出继承主卡 `rig`/`antenna`。
  - 语音与 AI：`VoiceQsoResult` 新增 `rig/antenna/power` 并接入 `copy`/`hasNonCommandFields`/`toJson`/`fromJson`；`RadioGearLexicon` 新增 `maskGearRegions` 在字符掩码上抹掉已识别型号防干扰呼号；`VoiceQsoParser` 新增 `P_POWER`/`P_ANT_*` 正则与 `extractPowerFromText`/`normalizePowerString`/`extractAntennaFromText`/`cleanAntennaName`/`parseWattsToNumberString`（范围 `0.05~5000W`），在步骤 5.5 提取并涂白功率、天线、型号区间，移除原 `comment` 拼型号逻辑；`AiVoiceEngine.buildSystemPrompt` 更新规则 9/10、新增规则 11（rig/antenna/power 细则）与原防幻觉顺延规则 12、JSON 模板加三键；`parseAndSanitizeContent` 增加 `rig`/`antenna`/`power` 清洗、备注去型号污染与原声本地兜底。
  - UI 与联动：`QsoLogPanel` 主区新增常显三栏行（`功率 (W)`/`设备名称`/`天线名称`），折叠区改为两行两列加整行备注；保存保留并记忆默认设备/天线/功率；列表 `tvExtra` 展示三字段并设 `maxLines=2`；动作弹窗新增「查看完整通联参数」（`showQsoDetailDialog`）；编辑弹窗支持三字段编辑；`applyVoiceResult` 三字段填入蓝闪且不触发折叠蓝点；`openOutCardDraftFor` 传新草稿 extra。`Defaults` 新增 `rig`/`antenna`/`power` 存取；`SettingsPanel` 的 QSO 默认值卡新增三项设置并更新说明文案。`VoiceQsoController.buildResultSummary` 加入三字段摘要。`CardDetailActivity` 展示设备名称、天线名称；`EditCardActivity` 主表单新增 `etRig`/`etAntenna`、草稿/合并/保存/旋转状态恢复同步并新增 `EXTRA_DRAFT_RIG`/`EXTRA_DRAFT_ANTENNA`。
- **测试与构建归档**：全量 JUnit + Robolectric 测试 **OK (196 tests)**（原 188 项全部回归通过，新增第 29 轮专项 7 项并更新第 26 轮型号归位断言与第 29 轮日志守护测试）；产物 `QSL卡片记录-测试版-2.0-20261228-29.apk`（固定调试签名 `keystore/debug.keystore` 可覆盖安装），大小 **715,580 字节**（约 698.8 KB），APK SHA-256 `90723534b90c1e1d84cbcbf2c2bc1b11d15207a6f01eaf93d1e84d5849f98b82`，签名证书 SHA-256 `60e4d4e4504f03f3aafd3e2853a91e669491e2420b9e2b88d4b7dcd813d45d0b`；`versionName=2.0`、`versionCode=49`、`Consent.VERSION=4`、两项权限保持不变，本地 HEAD 仍为 `97b73a9`（未提交、未推送 GitHub）。

## 测试包 20261228-28（2.0 后日常迭代 · 序号 28）
- **文件名**：`QSL卡片记录-测试版-2.0-20261228-28.apk`；版本号保持 `2.0 (49)` 不变；固定 `keystore/debug.keystore` 调试签名；未 commit / push GitHub；权限白名单仍严格为 INTERNET + RECORD_AUDIO。
- **需求来源**：王总问「要不要开个低档思考？」，确认采用「三档思考开关（默认关闭思考）+ 记录 AI 思考过程」方案。
- **官方参数核对**：DeepSeek 官方 Chat Completions 当前支持 `reasoning_effort`（`none/low/high/max`）与 `thinking.type`（`enabled/disabled`），开启思考用 `thinking.type="enabled"` + `reasoning_effort="low"/"high"`，返回思维链在 `message.reasoning_content`、最终回答在 `message.content`；官方文档明确思考模式下 `temperature` 不生效、思维链与正文共享 completion token 预算（思考模式默认 max_tokens 64K 而非 8K 即印证）。
- **改动清单**：
  - `VoiceQsoSettings`：新增 `THINKING_NONE/LOW/HIGH` 常量、`normalizeThinkingEffort`（非法值归一化为 `none`）、`thinkingEffort`/`setThinkingEffort`/`thinkingEffortIndex`（存于私有 prefs `voice_qso` 的 `thinking_effort` 键，默认 `none`）及三档展示文案数组。
  - `AiVoiceEngine`：`parseTextWithAi` 新增 7 参重载（原 6 参重载传 `THINKING_NONE` 委托）；仅 `isDeepSeekBaseUrl` 为真时按档位设置 `thinking` 与 `reasoning_effort`，`max_tokens` 按 380（关）/2000（低）/4000（高）设置，思考开启时不传 `temperature` 且 `readTimeoutMs=30000`（关闭为 20000）；`testConnection` 原样保持 `thinking.type=disabled` 与 `max_tokens=12`。新增 `ChatMessage` 与 `parseChatMessage(resp, thinkingExpected)`，对 `finish_reason=length` 且 content 为空抛出含「截断」的明确异常；`parseTextWithAi` 三个返回出口（AI 正常、解析异常本地兜底、AI 无字段本地补强）均填 `reasoningContent`，截断兜底 note 写明思考超预算原因。
  - `VoiceQsoResult` / `VoiceHistoryStore`：新增 `reasoningContent`（历史 Item 另加 `reasoningEffort`），完整接入 `copy`/`toJson`/`fromJson`/`toJsonObject`/`fromJsonObject`/`buildDiagnosticText`。
  - `VoiceQsoController`：两处调用 `parseTextWithAi` 传入 `VoiceQsoSettings.thinkingEffort(activity)`；`recordVoiceHistory` 记录 `reasoningContent` 与 `reasoningEffort`。
  - `SettingsPanel`：新增「AI 思考强度」行、`showThinkingEffortDialog`（单选列表带档位说明，点选即保存并刷新行文字）；`vHint` 补充思考过程仅存文字记录说明。
  - `VoiceHistoryActivity`：详情展开区若 `reasoningContent` 非空则优先显示「AI 思考过程（低档 low / 高档 high）」章节并自动顺排后续序号；列表第二行模式后追加 `思考:low` / `思考:high` 标识。
- **测试与构建归档**：全量 `tests/run-tests.sh` **OK (188 tests)** 全部通过（第 27 轮日志守卫升级为第 28 轮 + 5 个新增 `testRound28...` 测试；测试中发现并补上了「思考截断抛异常时半截思维链未落变量」问题，增加 `extractReasoningQuietly` 从原始响应兜底捞取思维链）；`build.sh` 清单检查通过；`aapt dump permissions` 仅 `INTERNET` + `RECORD_AUDIO`；`versionName=2.0`、`versionCode=49` 不变；`apksigner verify --print-certs` 证书 SHA-256 `60e4d4e4504f03f3aafd3e2853a91e669491e2420b9e2b88d4b7dcd813d45d0b`；APK SHA-256 `3d326afee9f24ad6f639f7b382f0c39b63dc6e903910e85a6a3d5e80d6cb8a59`（691KB，与构建产物逐字节一致）；HEAD 保持 `97b73a9` 未 commit/push。

## 测试包 20261228-27（2.0 后日常迭代 · 序号 27）
- **文件名**：`QSL卡片记录-测试版-2.0-20261228-27.apk`；版本号保持 `2.0 (49)` 不变；固定 `keystore/debug.keystore` 调试签名；未 commit / push GitHub；权限白名单仍严格为 INTERNET + RECORD_AUDIO。
- **需求来源**：王总提出「1. 提示词在设置里也展示出来；2. 增加对语音识别的记录」。
- **实现方案**：
  - **提示词可见可查**：`SettingsPanel` 新增「AI 纠错提示词」行与 `showVoicePromptDialog()` / `buildVoicePromptForPreview()`，实时用 `AiVoiceEngine.buildSystemPrompt(h)` 生成完整 System Prompt（随 `Defaults.stationCallsign` 即语音本方呼号与默认波段/频率/模式变化），支持长按选择与一键复制、刷新预览。此外每条历史详情还保存了「当次实际发送的 `systemPromptUsed`」，可在记录里单独查看，区分「此刻预览 Prompt」与「历史当次 Prompt」。
  - **语音历史数据层**：新增 `VoiceHistoryStore.java`（私有目录 `filesDir/voice_history_v1.json`，临时文件 + `renameTo` 原子替换，上限 `MAX_ITEMS = 100`，最新在前，1.5s 内相同 `errorMsg` 去重）。`Item` 保存 `id/timeMs/costMs/entryMode/channel/status/asrText/llmRaw/systemPrompt/resultJson/resultSummary/note/errorMsg`，`buildDiagnosticText()` 一键拼出完整诊断文本。**只存文字，原始 WAV 录音绝不写盘**，不进 ZIP 备份与 ADIF。
  - **结果对象扩展**：`VoiceQsoResult` 新增 `asrTranscript`、`llmRawOutput`、`systemPromptUsed` 三字段（`copy()` 同步拷贝）与 `toJson()` / `fromJson(String)`（含 `altCalls` 数组及全部业务字段，异常返回 null）；`AiVoiceEngine.parseTextWithAi` 在正常 AI 成功分支与本地兜底分支均填入这三项元数据。
  - **采集埋点**：`VoiceQsoController` 在 `startSession` 记录入口（音量键 PTT / 点按语音）并清空上轮 ASR 缓存；在 `enterProcessingVisuals` 记 `lastProcessStartMs` 用于算耗时；`processWavOnCloud` / `processTranscript` 记录原文并在 AI 异常兜底时往 `note` 附加 `shortReason(aiErr)`；`deliverResult` 的 CLEAR / SAVE / 正常解析分支与 `showInlineError` 统一经 `recordVoiceHistory` 落盘（全程 try/catch 包裹，绝不影响主录入流程）。历史回填走独立的 `replayFromHistory` 方法，**不写历史、不自动保存**。
  - **页面与回填**：新增 `VoiceHistoryActivity`（极光背景 + 玻璃卡列表，支持展开三段对照、查看当次提示词、一键复制诊断记录、二次确认清空、一键填入通联表单）；`MainActivity` 新增 `handleVoiceHistoryFillIntent`（处理 `from_voice_history` / `voice_result_json` extra，`onCreate` 在非旋转重建时调用、`onNewIntent` 同步调用），切到 `PAGE_LOG` 调 `QsoLogPanel.applyVoiceResultFromHistory`；`onResume` 调用 `SettingsPanel.refreshVoiceHistoryRowCount()` 实时刷新条数。`QsoLogPanel.applyVoiceResultFromHistory` 同时重现状态卡 `replayFromHistory`。
  - **合规**：`AgreementActivity` 第 3 条末尾纯追加本机文字记录说明，`Consent.VERSION` 保持 4；`AndroidManifest.xml` 仅注册 `.VoiceHistoryActivity`（`exported="false"`），无新增 `<uses-permission>`。
- **测试与构建归档**：全量 `tests/run-tests.sh` **OK (183 tests)** 全部通过（含第 26 轮升级日志守卫 `Consent.VERSION==4` 断言 + 7 个新增 `testRound27...` 测试）；`build.sh` 清单注册检查通过；`aapt dump permissions` 确认仅 `android.permission.INTERNET` 与 `android.permission.RECORD_AUDIO`；`versionName=2.0`、`versionCode=49` 不变；`apksigner verify --print-certs` 证书 DN `CN=Android Debug, O=Android, C=CN`、SHA-256 `60e4d4e4504f03f3aafd3e2853a91e669491e2420b9e2b88d4b7dcd813d45d0b`；APK SHA-256 `cbdd61745609c15e7b2c427999fd653d8ab53fbeb4c1a802a13bdd32cb82bb94`（687KB，与构建产物逐字节一致）；HEAD 保持 `97b73a9` 未 commit/push。

## 测试包 20261228-26（2.0 后日常迭代 · 序号 26）
- **文件名**：`QSL卡片记录-测试版-2.0-20261228-26.apk`；版本号保持 `2.0 (49)` 不变；固定 `keystore/debug.keystore` 调试签名；未 commit / push GitHub；权限白名单仍严格为 INTERNET + RECORD_AUDIO。
- **需求来源**：王总真机反馈截图：① 本方呼号 `BH6TJU` 被识别为 `BH6TGU` 并当成对方呼号填入（备选 `BH6TGU/P`）；② 设备「泉盛 UVK6」被识别成谐音「全是用K6」，其它品牌型号也有类似问题。
- **根因**：
  1. `AiVoiceEngine.parseAndSanitizeContent` 与 `VoiceQsoParser.parse` 剔除本方仅做精确 `stripSuffix(call).equals(ownBody)`，ASR/LLM 拼错 1 个字母即漏网；`BH6TGU` 在备选中被模型挂 `/P` 后同样漏过；若用户未在设置里填「我的默认呼号」，Prompt 中的本方呼号锚点为空则连精确匹配也无从生效。
  2. Prompt 无任何电台品牌型号先验与谐音对照，ASR 把「泉盛 UVK6」听成「全是用K6」后 LLM 原样当普通中文备注保留；同时模型把原文 `produces tenkou uniform` 等英文乱码碎片塞进 `qth`，而 `etQth`/`etComment` 位于折叠区，用户只能看到「已填入 QTH·备注」标题却看不到写了什么。
- **改动清单**：
  - 新增 `VoiceQsoParser.isNearOwnCallsign`（前缀+区号一致、后缀 Levenshtein ≤1 等保守规则）；`AiVoiceEngine` 与本地解析器统一执行「精确本台剔除、近形本台降级备选（不进主 call、不自动从备选提升）」，备选按主体去重，`/P` 严格限定口令触发。
  - 新建 `RadioGearLexicon.java`（谐音替换规则、型号规范化、设备摘要提取、型号精确拦截 `isExactGearToken`、乱码 QTH 判定 `isNoisyQth`），在 `AiVoiceEngine`（Prompt 第 9/10/11 条规则 + 本地后处理）与 `VoiceQsoParser.parse` 双通道落地；补 `qth`/`comment` 清洗与型号备注兜底。
  - `QsoLogPanel` 折叠区写入 QTH/备注补 `flashVoiceField` 与 `详细 •` 蓝点提示，`setAdvExpanded` 恢复常规文字颜色；`VoiceQsoController` 状态卡回显详细栏具体写入值、`resultTv` 最大行数调至 5；`SettingsPanel` 语音卡顶部新增「语音本方呼号」`editRow` 与 `updateOwnVoiceTip` 状态提示。
  - 测试：第 25 轮日志守护测试升级为第 26 轮版本与权限守卫，新增 5 个 `testRound26...` 专项测试。
- **构建与验签记录**：全量 `tests/run-tests.sh` **OK (176 tests)** 全部通过；`aapt dump permissions` 确认仅 `android.permission.INTERNET` 与 `android.permission.RECORD_AUDIO`；`versionName=2.0`、`versionCode=49` 不变；`apksigner verify --print-certs` 证书 DN `CN=Android Debug, O=Android, C=CN`、SHA-256 `60e4d4e4504f03f3aafd3e2853a91e669491e2420b9e2b88d4b7dcd813d45d0b`；APK SHA-256 `bee02f8e2cf68cca6ce6d52acb4ed7bbf99be601a77cb24d797e4caa9d1b822c`（与构建产物逐字节一致）；HEAD 保持 `97b73a9` 未 commit/push。

## 测试包 20261227-25（2.0 后日常迭代 · 序号 25）
- **文件名**：`QSL卡片记录-测试版-2.0-20261227-25.apk`；版本号保持 `2.0 (49)` 不变；固定 `keystore/debug.keystore` 调试签名；未 commit / push GitHub；权限白名单仍严格为 INTERNET + RECORD_AUDIO。
- **需求来源**：王总真机反馈「我还没有松手，怎么就自动停止记录了？」（音量键 PTT 提前结束）。
- **根因分析（多因叠加）**：
  1. `VoiceQsoController.startAudioRecordChannel` 不分点按/PTT 统一传 `autoStopOnSilence`，导致 PTT 说话中途静音 1.1s 触发 `onAutoStop` 自动调 `finishRecording`；
  2. 未填 Key / 非 AI 直传模式下 PTT 走系统 `SpeechRecognizer`，系统端点 `onEndOfSpeech` 直接把状态切为 `STATE_PROCESSING`，`ERROR_SPEECH_TIMEOUT` 直接把状态打回 `STATE_IDLE`；
  3. 状态提前退出 PTT 后，手指仍按着的音量键继续产生 `repeatCount > 0` 连发 Down，被 `handleVolumeKeyEvent` 的 `if (repeatCount > 0) return false` 放行给系统，弹出系统音量面板抢占输入焦点并吞掉最终松手 `ACTION_UP`；
  4. 首次授权弹窗导致松手事件丢失、窗口失焦缺少 PTT 收尾。
- **修复方案**：
  - `VoiceAudioRecorder` 支持 `maxDurationMs` 构造参数（PTT 传 60000ms，点按保持 15000ms），PTT 强制 `autoStopSilence=false` 且控制器 `onAutoStop` 忽略 PTT 非 `reachedMax` 回调。
  - 抽取 `buildSystemRecognitionListener(myGen)` 与 `buildSpeechIntent(ptt)`（附带放宽静音时长 Extra）；PTT 下 `onEndOfSpeech`/`ERROR_NO_MATCH`/`ERROR_SPEECH_TIMEOUT` 只触发 `schedulePttRestart` 分段续听，`onResults` 累加进 `pttTranscriptBuf`（带尾部去重），`pttStopRequested` 为 true（松手）时才 `flushPttTranscriptBuffer` 统一解析；支持在分段重启间隙松手、超时缓冲兜底与 60s 硬上限收尾。
  - 新增 `pttOwnedPressCycle` 按压周期锁 + `MainActivity.dispatchKeyEvent` 前置拦截 + `onWindowFocusChanged(false)` 安全收尾 + `cancelForHostPauseOrPageLeave` 释放锁定；权限获批后 PTT 不自动重启。
- **测试与日志**：升级 `Changelog.ALL[0]` 守护测试为 `testRound25...`，新增 5 项 PTT 专项测试（含模拟系统判停/超时/分段回调/按压周期锁定/焦点丢失）。

## 测试包 20261227-24（2.0 后日常迭代 · 序号 24）
- **文件名**：`QSL卡片记录-测试版-2.0-20261227-24.apk`；版本号严格保持 `versionName=2.0`、`versionCode=49` 不变；固定 `keystore/debug.keystore` 调试签名覆盖安装；仅在本地修改与构建，未执行 git push/commit/tag/Release。
- **权限变更（经用户拍板同意）**：打破原「零权限」规则，仅新增 `android.permission.INTERNET` 与 `android.permission.RECORD_AUDIO` 两项权限（不加 VIBRATE、不加 ACCESS_NETWORK_STATE），权限守护测试升级为白名单校验；`Consent.VERSION` 由 3 升至 4。
- **需求来源**：王总提出「部分通联没时间打字，通过语音输入完成记录」，并明确拍板：1) 同意新增 INTERNET + RECORD_AUDIO 权限并修改协议与相关断言；2) 默认 DeepSeek 双步（`/v1/tools/asr` + `deepseek-flash`），Key 设置自填+测试连接+自定义 BaseURL/模型名，**提示词随本方呼号实时替换**；3) 点按语音按钮与音量键按住说话 PTT 交互全都要，本地规则解析器保留作离线兜底与防幻觉校验。
- **实现概要**：
  - 新增核心与 UI 文件：`VoiceQsoResult`、`VoiceQsoSettings`、`VoiceQsoParser`、`AiVoiceEngine`、`VoiceAudioRecorder`、`VoiceWaveView`、`MicGlyphDrawable`、`VoiceQsoController`。
  - `QsoLogPanel` 录入卡标题行新增「语音」胶囊与状态卡容器；实现 `applyVoiceResult` 只填非空且只高亮真变化字段（蓝闪+弹性落位）、`applyVoiceAltCall`、`saveQuickQso(boolean fromVoice)`（语音保存不聚焦弹键盘、保留「已记录 QSO」Toast）、口令清草稿与保存当前表单。
  - `MainActivity` 接入 `onKeyDown/onKeyUp` 音量键 PTT 路由（仅通联页且开关开启）、`onRequestPermissionsResult`（请求码 9201）、切页/退后台取消录音与销毁释放。
  - `SettingsPanel` 新增「AI 语音速记」分组：三档录入模式、密码遮罩 Key+显示切换、Base URL、模型、异步测试连接、恢复默认、三个液态拨动开关与说明文案。
  - 开发自测提前修复本地解析器三个隐藏 Bug：中文数字波段正则漏方括号导致「二十米」未剥离、「点二七」截取 `new String` 长度越界崩溃、双方呼号同句或裸「五九」粘连串段导致呼号丢失；修复后 10 组典型场景探针全部准确通过。
- **日志与测试**：`Changelog.ALL` 第一条新增「测试版 20261227-24」，`CHANGELOG.md` 与 `CHANGELOG-TEST.md` 同步记录；`HyperUiMotionTest` 升级铁律与协议断言并新增 11 项语音专项测试。

## 测试包 20261227-23（2.0 后日常迭代 · 序号 23）

- 内嵌键盘底部新增工具功能栏（收起键盘 / 清空 / 系统键盘）垫高字母区至原生键盘甜区，磨砂底封底。
- 「记录/完成」移至顶栏右侧蓝胶囊，根除右下角误触保存；底排左 `/P` + 7 字母 + 右加宽退格对称布局。
- 新增按压蓝底白字大气泡预览（带尖角投影、触摸穿透、跟手不叠加）+ 键帽蓝底白字高反差 + Overshoot 回弹 + `VIRTUAL_KEY` 强触感。
- 修复 `QsoLogPanel` 频率（如 438.900MHz）与波段胶囊（20m）偶发不同步问题。
- 版本号保持 `2.0 (49)` 不变、零权限、固定调试签名；测试序号递增至 23。

## 测试包 20261227-22（2.0 后日常迭代 · 序号 22）
- **文件名**：`QSL卡片记录-测试版-2.0-20261227-22.apk`；版本号严格保持 `versionName=2.0`、`versionCode=49` 不变；固定 `keystore/debug.keystore` 调试签名覆盖安装；仅在本地修改与构建，未执行 git push/commit/tag/Release，零权限。
- **需求来源**：王总反馈「优化呼号输入键盘。键位靠下而且有点小，提升输入速度」。
- **实现概要**：
  - 键位整体上抬（原生键盘式底部结构）：磨砂实色底板通铺至屏幕最底边封闭手势热区（不悬空漏半截列表文字），底部内边距 10dp→32dp 将整组键帽整体上抬落入拇指甜区；防遮挡避让公式同步适配。候选横滑条开启 22dp fadingEdge 柔和渐隐。
  - 键帽加大网格对齐：键高 46dp→56dp、字号 17.5sp→20sp Bold、面板左右内边距 10dp→5dp；10 列网格对齐（底排字母与上排严格等宽，退格 1.3f、主键 1.7f 加宽）；顶栏预览 19sp、工具胶囊 32dp 高；大键缩放 0.93、退格图标精修。
  - 历史呼号联想提速：`QslDb.recentCallsignCandidates` 汇总去重最近 QSO 与卡片呼号；键盘新增候选横滑条（双色高亮前缀、横滑不误触、点击一键补全且保留已敲 `/P` 后缀、不抢焦点、无候选自动收起）；联想非侵入不改手动输入；保存新 QSO 后自动刷新缓存。
- **日志与测试**：`Changelog.ALL` 第一条新增「测试版 20261227-22」，`CHANGELOG.md` 同步记录；新增 3 项专项测试并升级铁律守护测试至 `testRound22`。

## 测试包 20261227-21（2.0 后日常迭代 · 序号 21）
- **文件名**：`QSL卡片记录-测试版-2.0-20261227-21.apk`；版本号严格保持 `versionName=2.0`、`versionCode=49` 不变，`Consent.VERSION` 不变；固定 `keystore/debug.keystore` 调试签名覆盖安装；仅在本地修改与构建，未执行 git push/commit/tag/Release，零权限（无 INTERNET / VIBRATE / 任何新增权限）。
- **需求来源**：王总提出 3 项改进：① QSO 中的默认值应该与设置中相同；② 设置增加启动时的页面选择；③ 内嵌一个输入法在输入呼号场景使用，满足快速输入的要求。
- **实现概要**：
  - 默认值统一：根除 `QsoLogPanel` 保存 QSO / 切模式反向覆盖 `Defaults` 的污染源；构造与干净态回面板统一 `syncDefaultsFromSettings` 读取 `Defaults` 五值；新增非六胶囊模式的 `extraModeChip` 扩展模式高亮胶囊与选择弹窗；`defaultFreqForBand` 兼顾设置默认频率与跨波段参考频率合法性；设置分组更名「通联与卡片默认值」并同步说明。
  - 启动页选择：`Defaults` 新增 `startPage`（0–3，默认 0）；`SettingsPanel` 新增「启动与输入」分组（「启动时打开的页面」四选一纯净单选 + 「呼号输入键盘」内嵌/系统二选一开关）；`MainActivity` 冷启动应用该偏好，`savedInstanceState` 恢复优先留原页。
  - 内嵌呼号键盘：新增 `CallsignKeyboardController.java`（柔光玻璃底部悬浮面板、实时呼号预览、A–Z/0–9/`/`、自绘退格图标支持长按连删、`/P` 切换、清空、切系统键盘、收起；主键通联页为「记录」直接存库续敲、编辑页为「完成」）；通过全局焦点监听与 `setShowSoftInputOnFocus` 接管呼号输入而不覆盖原焦点监听；具备光标插入/选区替换、防遮挡自动留白滚动与精确复位、返回优先收起、横滑与后台自动收起、销毁彻底解绑；设置页可统一开关。
- **日志与测试**：`Changelog.ALL` 第一条新增「测试版 20261227-21」（`-20` 及后续测试版顺延，`2.0` 正式版 18 条原貌不动）；`CHANGELOG.md` 同步新增对应小节；顺手理顺 `Changelog.java` 中旧测试版条目连行的缩进排版。新增 5 项专项测试并升级铁律守护测试至 `testRound21`，全量测试全部通过。

## 测试包 20261227-20（2.0 后日常迭代 · 序号 20）
- **文件名**：`QSL卡片记录-测试版-2.0-20261227-20.apk`；版本号严格保持 `versionName=2.0`、`versionCode=49` 不变，`Consent.VERSION` 不变；固定 `keystore/debug.keystore` 调试签名覆盖安装；仅在本地修改与构建，未执行 git push/commit/tag/Release，未新增 INTERNET 权限。
- **需求来源**：王总拍板「QSO 是主要功能，在底部加一个 Tab 很有必要」，实施第一期「QSO 通联日志（Logbook）」——以「通联日志为主事实、QSL 卡片为确认载体」双向打通，同时保留底部「来卡、去卡」原有位置。
- **实现概要**：
  - 数据层：新增 `QsoRecord` POJO；`QslDb` 升级 v10 新增 `qsos` 表及索引、全套 CRUD/筛选计数/匹配查询/`bindQsoCard`/三参 `restoreAll` 与删卡解绑、合卡改绑保护；`QsoTime` 增加 `dayLocalEpochFromUtcMs` 与 `currentUtcDayLocalEpoch`。
  - 备份与导出：`Backup` 备份写入/恢复解析 `qsos.csv`（双向兼容老备份无该条目场景，失效外键 Java 侧安全过滤避免 SQLite 变量上限）；`AdifIO` 新增 `exportQsosTo` 与 `suggestQsoLogFileName` 导出中立 ADIF。
  - 界面与交互：新增 `QsoLogPanel` 作为主页第 3 个 Surface；`MainActivity` Dock 改 4 项（来卡/去卡/通联/设置）、`selectPage`/左右横滑/`capturePagerSnapshot`/`touchInsideChild` 全部适配 4 页，修复父容器 `GONE` 时排除区误拦截 bug；新增 `REQ_EXPORT_QSO_ADIF` SAF 导出回调与 `onResume` 日志徽章刷新；`NavIcon` 新增第 4 枚电码日志本图标与扫描微动画。
  - 视觉细节自查精修（NATIVE 3x 真像素预览审阅发现）：修复 `row2` 固定宽度总和过大导致 `etFreq` 净文字宽被挤至十余 dp（`14.195` 只显示 `14.`）的问题；高级字段区改为独立 label + 左对齐输入框并精简 hint；搜索框 hint 缩短避免截断。
  - 录入页联动：`EditCardActivity` 新增 `EXTRA_DRAFT_*` 预填与保存自动回绑、`logMatchBar` 来卡日志匹配提示与 `applyMatchedQsoToForm`，并修复失焦监听误覆盖聚焦边框变色问题（统一走 `bindFieldFocus`）。
- **日志与测试**：`Changelog.ALL` 第一条新增「测试版 20261227-20」（`-19`/`-18`/`-17` 顺延，`2.0` 正式版 18 条原貌不动）；`CHANGELOG.md` 同步新增独立小节。新增 13 项功能/联动/兼容专项测试 + 1 项版本与日志铁律守护测试，全量测试全部通过。

## 测试包 20261227-19（2.0 后日常迭代 · 序号 19）
- **文件名**：`QSL卡片记录-测试版-2.0-20261227-19.apk`；版本号保持 `versionName=2.0`、`versionCode=49` 不变，`Consent.VERSION=3` 不变；固定 `keystore/debug.keystore` 调试签名可直接覆盖安装；仅在本地开发测试，未执行任何 git push/tag/Release。
- **需求来源**：王总确认执行 2.0 后续三步规划中的「第一步：通联与回卡数据看板」（含回卡健康度与超期催卡中心、波段×模式热力矩阵、近 12 月趋势与波段占比纯自绘图表、LoTW/eQSL 离线 `.adi` 对账回填四子项），并严守零 INTERNET 权限、不引第三方图表 SDK、不改数据库表结构原则。
- **实现概要**：
  - 新增 `StatsEngine.java`（纯函数统计：回卡率/平均回卡天数/超期清单与排序/邮箱提取与英文催卡文案/12 月趋势/波段×模式矩阵与波段占比，矩阵含「其他」行列兜底守恒）。
  - 新增 `StatsActivity.java`（玻璃卡片看板 + 自绘进度环 `ProgressRingView`、趋势柱状图 `TrendChartView`、占比色条 `ShareBarView` + 可点击矩阵格子 + 超期邮件/复制/标记回卡/详情弹窗 + 对账进度与撤销快照还原）。
  - `AdifIO.java` 新增 `reconcileConfirmedOutgoing` 与 `ReconcileSummary`（内存同步去重 + `batchSetState` 单事务回填，绝不新建卡片、保留 `sentAt` 与照片）；`Backup.java` 新增 `createReconcileSafetyBackup` 与 `last-reconcile-safety.zip` 独立快照。
  - `MainActivity` 顶栏右侧加 `STATS` 图标玻璃入口，`IconDrawable` 加 `STATS=8`，新增 `onNewIntent` / `handleStatsFilterIntent` 支持看板回跳筛选；`SettingsPanel` 在「导入 ADIF」下方新增「ADIF 对账回填（仅更新回卡）」行；`AndroidManifest.xml` 注册 `.StatsActivity`（未导出）。
- **日志与测试**：`Changelog.ALL` 第一条新增 `测试版 20261227-19`（`-18`、`-17`、`2.0` 等依次向下顺延，`2.0` 正式版原 18 条纯净不动）；`CHANGELOG.md` 同步独立小节。新增 6 项专项测试，全量 **133 项测试全部通过**。

## 测试包 20261227-18（2.0 后日常迭代 · 序号 18）
- **文件名**：`QSL卡片记录-测试版-2.0-20261227-18.apk`；版本号保持 `versionName=2.0`、`versionCode=49` 不变，固定 `keystore/debug.keystore` 调试签名覆盖安装；仅在本地修改，未向 GitHub 推送或提交。
- **需求来源**：王总反馈「怎么只有设置有小动画，给另外两个也加上」——诊断根因是设置有独立 `gearAnim` 位移动画（420ms 旋转 45°），而来卡只有 15%~25% 弱填充渐变、去卡前冲仅 1dp 且混在 `fillAnim` 里播完停在偏移值，肉眼近乎不可察觉。
- **改进内容**：
  - 来卡新增 `waveAnim`（480ms 线性相位）：`cardDropCurve` 阻尼下落（起点精确 `-2.4`、阻尼过冲 `+0.34` 后收敛），`cardPulseCurve` 正弦包络驱动邮票 1.22 倍盖章顿感与电波微波 1.75 倍振幅脉冲；
  - 去卡新增 `flyAnim`（540ms 线性相位）：`planeLaunchCurve` 三段连续曲线（0~20% 蓄力至 `-0.55` → 20~52% easeOutCubic 冲刺至 `+1.0` → 52~100% 阻尼回弹归 0），位移放大为 `(flyOffset*1.5, -flyOffset*1.5)`（最大 `(1.5,-1.5)`，机头最远 `(22.5,1.5)` 不越 24 画布边界）；`planeTrailCurve` 驱动尾迹拉长、加粗、提亮流光；
  - 将 `flyOffset` 从 `fillAnim` 剥离，所有微动画播完统一精确归零（图标静止构图永远居中）；全部微动画增加 `onAnimationEnd` 引用相等保护防旧回调串扰，`onDetachedFromWindow` 回收全部 5 个 Animator。
- **日志**：按铁律在 `Changelog.ALL` 第一条新增 `测试版 20261227-18`（关于页置顶可见），`CHANGELOG.md` 顶部同步新增独立小节；`-17` 与 `2.0` 依次排在下方保持完整。
- **测试**：新增 `testRound18AllDockIconsHaveDistinctMicroAnimations`（曲线特征 + 三图标 Animator 独立触发 + 连续打断 + 5 Animator 回收 + 关动画零位移），全量测试通过。

## 测试包 20261227-17（2.0 后日常迭代 · 序号 17）
- **文件名**：`QSL卡片记录-测试版-2.0-20261227-17.apk`；版本号严格保持 `versionName=2.0`、`versionCode=49` 不变，固定 `keystore/debug.keystore` 调试签名可直接覆盖安装保留数据；`Consent.VERSION` 保持 3 不变；**仅在本地修改，未向 GitHub 做任何提交、推送、tag 或 Release**。
- **底部 Dock 图标全面重绘（`MainActivity.NavIcon`）**：
  - 统一升级为标准 24dp 矢量坐标系精算几何，可视主体由原先约 15dp 放大至约 18–20dp，饱满挺拔、视觉重量对齐；
  - **来卡（电波邮戳明信片）**：20×17.2 圆角明信片外框（选中柔和主色填充），右上圆角邮票（选中淡蓝底 + 主色圆心徽章）、左侧两条长短阶梯圆头地址线、底部两段镜像对称正弦「电波签名微波纹」；
  - **去卡（流线电波音寄）**：用坐标几何验算修复原版折线自相交（领结扭结）问题，重构黄金比例流线纸飞机（尾部内凹折角 C），选中时主色实色徽章填充 + 内缩安全边距反白折脊（不冒白尖）+ 右侧机身翼面柔影，左下两道电波尾迹与选中前冲微位移形成飞行速度感；
  - **设置（精密调谐齿轮）**：彻底替换「三横线三小点」画法，采用极坐标 32 顶点 + 二次贝塞尔 `quadTo` 切角生成圆润八齿齿轮（外半径 10、齿根 7.5），中心调谐圆环选中平滑加粗且保留清晰内孔（内孔半径 2.08 不糊成实心饼）；每次切入设置页触发 420ms 顺滑旋转 45°（恰为 8 齿整周期，结束归零零残差）的调台微动效；
  - **动效与生命周期**：新增 300ms `fillProgress` 面性填充过渡与 220ms 颜色平滑过渡协同，系统关闭动画或测试 `Motion.testAnimatorScale = 0f` 时立即落到精确终态；`onDetachedFromWindow` 完整取消并置空 `colorAnim`、`fillAnim`、`gearAnim` 三个动画器，杜绝泄漏。
- **更新日志（按测试版铁律独立置顶）**：在 `Changelog.java` 的 `ALL` 数组**第一条**新增 `测试版 20261227-17` 独立条目（App 关于页「更新日志」最顶部独立卡片直接可见），并在根目录 `CHANGELOG.md` 顶部同步新增 `## [测试版 20261227-17] - 2026-12-27` 独立小节；已发布的 `2.0` 正式版日志（原 18 条）保持原貌不混入测试条目；测试包归档详情同时记录于本文件。新增 `testRound17DockIconsRedrawnDuotoneAndLifecycle` 覆盖页签切换填充状态、三图标非空与饱满度包围盒、选中前后像素差异、深色态绘制、动画器 detach 全回收、关于页置顶测试版卡片渲染及正式版纯净度断言，全量 JUnit 通过。

## 测试包 20261227-16（2.0 内容验证 · 序号 16）
- **文件名**：`QSL卡片记录-测试版-2.0-20261227-16.apk`；内部版本号 `versionName=2.0`、`versionCode=49`（按王总要求不改版本号），固定 `keystore/debug.keystore` 调试签名可直接覆盖安装；`Consent.VERSION` 保持 3 不变（尚未对外发布，正式版老用户统一在 2→3 重签时确认最终协议，避免重复弹窗）；未向 GitHub 做任何提交、推送、tag 或 Release。
- **协议第五条方案 A 落地**：按王总选定的「方案 A」将第五条「知识产权」改写为「知识产权与开源许可」——著作权归作者 BH6TJU，依据 GNU GPL v3+ 开源发布（以仓库 `LICENSE` 全文为准），明确允许在遵守 GPL v3 前提下自由使用、修改与再分发（含商业使用，再分发修改版须同许可开源并注明修改），删除原与 GPLv3 冲突的「不得用于商业售卖」表述；新增名称与官方标识保护（「QSL卡片记录」名称及官方标识归作者，禁止再分发/修改版冒用官方名义或制造官方背书混淆）。
- **日志同步**：2.0 正式版合并日志第 17 条与 `CHANGELOG.md` 同步补入知识产权条款对齐说明，App 内日志仍只保留 `2.0`/`1.0.1`/`1.0` 三条正式版。
- **测试**：新增 `testRound16AgreementIpClauseAlignedWithGplv3` 验证第五条含 GPLv3 授权与标识保护、不再含「不得用于商业售卖」，全量 JUnit 通过。

## 测试包 20261227-15（2.0 内容验证 · 序号 15）
- **文件名**：`QSL卡片记录-测试版-2.0-20261227-15.apk`；内部版本号 `versionName=2.0`、`versionCode=49`（按王总要求版本号不变），固定 `keystore/debug.keystore` 调试签名，可直接覆盖安装保留数据；未向 GitHub 做任何提交、推送、tag 或 Release。
- **关于页清理**：删除作者卡中的「QRZ 主页」链接（`https://www.qrz.com/db/BH6TJU`）并移除不再使用的 `linkRow` 方法；底部灰色构建字改为「使用 DeepSeek V4.1 Flash / Kimi K3.2 Flash 构建」。
- **日志合并**：将 `-13` 至 `-02` 全部 12 个测试版条目的实质更新去噪合并进 `Changelog.java` 的 `2.0` 正式版条目，`ALL` 仅保留 `2.0`、`1.0.1`、`1.0` 三条正式版；`CHANGELOG.md` 同步仅保留正式版小节，原测试版小节原文移至本文件下方归档。
- **协议合规与查阅体验**：设置页新增「用户协议与隐私政策」纯查阅入口（`EXTRA_VIEW_ONLY=true`，隐藏不同意/同意按钮、不改同意状态）；协议修正权限表述为与 Manifest 一致的零敏感权限声明、补充本地崩溃日志说明/查阅与撤回路径/删除路径/未成年人提示/合法免责边界，第五条商业授权条款暂保留待王总拍板（详见会话合规报告）；`Consent.VERSION` 由 2 升至 3，老用户升级后重新确认一次协议。
- **崩溃日志闭环**：`LogActivity.clearAllLogs()` 同步删除内部 `filesDir/crash-log.txt` 与外部 `getExternalFilesDir(null)/crash-log.txt` 两份日志；`QslApp` 写入加 512KB 体积上限与目录自建，防止无限追加膨胀。
- **测试**：更新日志合并与关于页断言，新增第 15 轮专项测试，全量 JUnit 回归通过。

## 测试包 20261227-14（2.0 大版本欢迎页验证包）
- **文件名**：`QSL卡片记录-测试版-2.0-20261227-14.apk`；内部 `versionName=2.0`、`versionCode=49`，固定 `keystore/debug.keystore` 调试签名（可直接覆盖 48/调试测试包），未推送 GitHub。
- **内容**：新增沉浸式 `WelcomeActivity`（极光背景、双层 QSL 徽章与摩斯 73 彩蛋、蓝紫青渐变标题、7 张渐变矢量图标特性卡、「73！愿每一次 CQ 都有回响」落款），取代旧纯文本升级弹窗；更新到 49 首次启动自动展示一次（协议已同意为前提），设置页「探索 2.0 新特性」与关于页「2.0 新特性一览」可随时重温；版本号升为 `2.0`（49）、写正式版 2.0 日志（保留当时全部测试版历史条目）；全量 121 项测试通过，并多轮真 Skia density=3 像素预览打磨。

---

## 以下为已合并进 2.0 的原始测试版日志小节（原文归档）

## [1.0.1（测试版 20261227-13）]（未发布，versionCode 仍为 48，版本名仍为 1.0.1）

日期：2026-12-27

### 1. 保存成功 Toast 反馈（`EditCardActivity`）
- **保存即提示「保存成功」**：点击编辑卡片页「保存」并成功写入数据库（含 `replaceExtraQsos` 明细保存与去卡 `sentAt` 继承）后，在 `finish()` 前调用 `toast("保存成功")`（`Toast.LENGTH_SHORT`），页面平滑关闭后 Toast 仍完整悬浮展示。
- **来卡联动合并为一条 Toast**：`linkIncoming` 改为返回联动说明文本而不自行弹 Toast；触发联动时展示单条 `保存成功（…）`（如 `保存成功（已自动新建待寄出去卡：XXX）`、`保存成功（同次去卡已标为已回卡）`），既明确提示保存成功，又不丢失联动去向，且不会两条 Toast 互相顶掉。
- **不误报边界**：空呼号、网格/功率格式校验失败、`db.insert` 返回非正数或抛异常、`pendingImports > 0` 挂起等待照片导入时均保持原有错误/等待提示、绝不弹「保存成功」；照片导入全部成功自动续存后正常弹出「保存成功」。
- **回弹手感保持不变**：延续第 12 轮 `LIQUID_SPRING`（峰值约 5.4% 饱满回弹）与卡片微 3D 按压手感，本轮不做任何削弱。

### 2. 测试与签名
- 新增第 13 轮专项测试 `testRound13SaveShowsSuccessToastOnlyOnRealSave` 与 `testRound13PendingImportAndLinkMergeToast`（Robolectric `ShadowToast` 精确断言提示文本、时长与 `shownToastCount()` 严格为 1），并同步更新当前日志断言；全量测试跑通。
- `versionCode` 保持 48、`versionName` 保持 `1.0.1` 不变；固定 `keystore/debug.keystore` 调试签名，可直接覆盖安装历史测试包；未向 GitHub 做任何提交或推送。

## [1.0.1（测试版 20261227-12）]（未发布，versionCode 仍为 48，版本名仍为 1.0.1）

日期：2026-12-27

### 1. 漫射柔光玻璃 3.0：去假、去脏、真通透（`GlassDrawable`）
- **彻底去除假光学图层**：删掉底部灰黑晕染暗带、中心截断式白亮高光条、底部亮线叠成的假浮雕边、局部光斑块、噪点颗粒、斜向滚动流光条与青色色散圆环（这些正是上一版「像塑料贴纸、底边发灰、圆角被框方」的直接根因）。
- **真实物理三层漫射结构**：低浓度薄染色玻璃膜（浅色 alpha 约 68%）+ 顶部天光内漫射（`Style.FILL` 柔渐变填充，无线条、圆角顺滑连续）+ 环绕四角恒细（0.6dp）折射棱线与极细外描边；按压光效改为纯柔光内透（`drawGlow` 大范围径向光），无圆环硬边。
- **色彩与极光背景**：`AuroraBackdrop` 光池改 4-stop 高斯衰减曲线消除圆饼轮廓并新增第 4 团冷暖互补光池；浅色玻璃透出蓝/青/紫极光层次，深色玻璃改深海靛蓝高透并收敛整屏蓝幕保留深邃对比。

### 2. 真背景模糊引擎 `BackdropBlur`（新文件）
- **真高斯模糊而非透明塑料片**：把玻璃后方背景/内容层绘制到独立低分辨率 `Bitmap`，在 `int[]` 像素数组上做 **3 轮可分离水平/垂直盒式滤波**（逼近高斯核），彻底消除双线性放大的马赫带与文字轮廓残影，再经 `BitmapShader` 双线性放大并按屏幕坐标对位。
- **悬浮 Dock 实时模糊（`MainActivity`）**：窄带采样（只截 Dock 上下约 36dp 余量的纵带，`View.draw` 自动裁剪无关上方卡片），56ms 节流 + 尾帧精确补刷，链式挂入 `grid.onScroll` 不覆盖原监听；只抓取不含 Dock/FAB 的 `mainShell` 与 `aurora`，零自反馈鬼影；模糊就绪后自动切到薄毛玻璃 tint，失败回退默认玻璃色。
- **弹窗一次性背景模糊（`Ui.styleDialog`）**：所有 `Ui` 弹窗工厂创建的弹窗自动绑定后方 Activity 的模糊快照（`decor.post` + 最多 4 次延迟重试，离窗即停），模糊就绪后切薄 tint，未就绪时用 `solidTop` 保底可读性。

### 3. 回弹保留与手感润色
- 按反馈「不介意回弹」保留并加强回弹生命力：`Motion.LIQUID_SPRING` 调整为约 5.4% 饱满超调（起步零导数柔起、尾段干净收敛），网格卡片松手回弹改用 `LIQUID_SPRING`。

### 4. 验证与契约
- 打通 Robolectric `@GraphicsMode(NATIVE)` 真实 Skia 像素渲染流水线，输出浅/深色主页与弹窗 PNG 亲自审图迭代。
- 新增 4 项第 12 轮专项测试（模糊融色与矩阵对位、窄带偏移像素验证、无底部暗带与真实透光率、Dock/弹窗模糊绑定与节流清理），同步更新 3 项第 11 轮旧假图层测试；`versionCode=48`、`versionName=1.0.1` 不变，固定 `keystore/debug.keystore` 签名，未向 GitHub 提交。

## [1.0.1（测试版 20261227-11）]（未发布，versionCode 仍为 48，版本名仍为 1.0.1）

日期：2026-12-27

### 1. 四阶光学柔光玻璃引擎 2.0（`GlassDrawable`）
- **四阶光学层**：左上环境色透光池 + 屏幕锚定微磨砂颗粒（消除深色色带、滚动时颗粒不随卡片漂移）+ 底部内凹折射暗边与内侧弧光折射亮线（玻璃真实厚度）+ 左上对角折光与聚焦「宝石顶光」（高光峰值随指尖按压位置平滑聚光，松手按曲线精确回中）
- **色散与羽化涟漪**：青蓝色散外环 + 双层错峰羽化径向光环替代生硬 1px 圆环；描边内缩半线宽；滚动斜向流光带随列表滚动流淌
- **性能与透明度契约**：全部新 Shader 图层与基底/高光/描边共享同一 `ColorMatrixColorFilter` 实例同步线性 `setAlpha`；所有 Shader/矩阵缓存复用跨帧零重建（含 `rimSide=0` 时对角折光有效色值缓存键修正），常规绘制零对象分配
- **`asGlass()` 分级策略**：`soft` / `solidCard` / `accent` 默认全开四阶光学；`tonal` 默认保持徽标/标签干净扁平，对交互按钮与选中态胶囊显式 `.asGlass()` 开启玻璃层

### 2. 全局玻璃统一与去脏投影
- `glassCard`、`primaryButton`、`tonalButton`、Dock 外框、FAB、多选操作条与按钮、详情页 `hero`/`bottomBar`/分组卡、空态卡、弹窗按钮等 Material elevation 投影全部清零，杜绝半透明玻璃底部灰黑晕染
- Dock 选中胶囊、搜索框空闲/聚焦双层玻璃（保留 `TransitionDrawable` 交叉淡化）、顶栏「多选」按钮、激活态筛选 chip 与重置按钮、编辑页「添加通联明细」、多选条取消/全选、协议页「不同意」、日志页「清空」、大图查看页浮动胶囊与详情数据分组卡统一接入柔光玻璃
- 照片底部遮罩改为多段平滑 S 曲线衰减渐变

### 3. 超流动物理动效与液态玻璃分段滑块
- 新增 `Motion.LIQUID_SPRING`（阻尼比 0.72 解析解，约 3.8% 精致超调、零初速度起步），接入按钮松手回弹、分段滑块与错落入场
- 弹窗窗口动画改为纯淡入 `hyper_dialog_fade_in` / 快淡出 `hyper_fade_out_quick`，内容层用 `Motion.dialogLiquidPop` 弹簧上浮缩放（零窗口缩放叠乘）；弹窗底色升级 `solidCard` 四阶玻璃，dim 由 0.44 调至 0.36，Android 12+ 安全反射开启 `blurBehindRadius=18dp` 系统毛玻璃
- **液态玻璃分段滑块**：`Motion.moveGlassSegmentThumb` 驱动设置页外观三档与编辑页来卡/去卡的独立玻璃滑块平滑滑行 + 体积守恒拉伸，支持中断接续、首次无滑入落位与未布局延迟落位，保留文字色与 `isSelected` 契约
- `staggerChildrenIn` 增加后序项递增起始位移的分层景深视差；列表卡片按压增加 ±2° 微 3D 捏持倾斜（单帧时钟回正归零停表，`resetVisualState`/`hardResetScale` 清零 `rotationX/Y`）；主页 `grid.onScroll` 与详情页 `sv` 滚动联动玻璃流光

### 4. 顺手修复与测试验证
- 修复 `bindGridItemMotion` 命中判断只看 Y 坐标导致两列网格「点右列卡片缩放左列卡片」的交互 Bug，改为精确 X+Y 二维命中，继续保持 `OnTouchListener` 返回 `false` 不吞点击/长按
- 新增 15 项第 11 轮专项测试（玻璃光学层缓存、共享滤镜、顶光跟随与回中、液态弹簧曲线、弹窗弹簧/取消/纯淡入样式与玻璃按钮、设置与编辑页滑块落位、双列命中与旋转清零、滚动流光相位、主页与大图玻璃类型保持、分层波前、版本与日志契约）
- `versionCode=48`、`versionName=1.0.1` 保持不变，固定 `keystore/debug.keystore` 调试签名，未向 GitHub 做任何提交或推送

## [1.0.1（测试版 20261227-10）]（未发布，versionCode 仍为 48，版本名仍为 1.0.1）

日期：2026-12-27

### 1. 超流体视觉与柔光玻璃引擎精修
- `GlassDrawable.setAlpha` 统一走 `ColorMatrixColorFilter` 调制基底 Shader / 高光 / 描边三层 alpha（`fillPaint` 基准 alpha 恒为 255 防重复衰减）；搜索框聚焦态改 `TransitionDrawable` 真交叉淡化
- 圆角安全钳制 `clampedRadii`：修复胶囊高度小于 2 倍圆角时 8 元素 `radii` 触发 Skia 空 `Path` 导致整块填充被裁空的隐藏缺陷，缩放保持四角同心曲率比例
- `AuroraBackdrop` 改为单一帧时钟同时驱动惯性位置跟随与光强趋近包络（按住升至满光强稳定保持、松手余晖衰减归零自动停表、重按立即回升不自熄），Shader 矩阵复用零每帧分配
- `BasePage` 统一驱动所有页面的指尖触控光流（补齐协议页、关于页、日志页），只观察触摸流不拦截事件

### 2. 动效细节升级（按压、Dock、入场、一镜到底、弹窗）
- 修复 `Motion.pressFeedback` 缩放监听器被 `attachGlowTracking` 覆盖导致按钮不缩放的问题（合并监听器，支持滑出/滑回与多指防卡死）
- Dock 选中胶囊加入 `Motion.fluidStretch` 液态拉伸包络（首尾归零、中段峰值），缩放动画每帧中心 pivot 自动校正；`NavIcon` 选中颜色平滑过渡并零分配绘制
- `staggerChildrenIn` / `staggerIn` 改为非零初始 alpha 单时间轴波前动画，消除闪空白与悬空错位
- `morphFromRect` 改为底层 `plate` 圆角玻璃底板展开 + 内容层等比缩放位移淡入（文字零拉伸，结束/取消强制移除底板并 `resetVisualState`）
- 详情页 `bottomBar` 上浮入场与确认光波；`hyper_dialog_in.xml` 改 alpha 210ms + scale 320ms + 上浮复合曲线；主页副标题情境流转、计数柔和更新、再点当前 Tab 回顶

### 3. 深层 Bug 修复（数据、生命周期、手势、多选、批量事务）
- **新建卡片默认值丢失**：`buildUi` 补填 `etMyCallsign`/`etMyGrid`（`card.myCallsign`/`myGrid`），保存不再被空输入框清空默认本台呼号与默认网格
- **编辑页配置变更丢草稿与误删照片**：新增 `onSaveInstanceState` / `restoreDraftState` 全量保存恢复字段、多 QSO（`serializeQso` 0x01 分隔 `split(..., -1)` 保留尾空串）与照片；`onDestroy` 在 `isChangingConfigurations()` 时跳过 `sessionImports` 删除并移交新实例，正常退出仍清理未引用照片
- `ImageViewerActivity` `onSaveInstanceState` 保存 `viewer_index` 并在 `onCreate` 恢复页码；`CardDetailActivity` 重绘后恢复 `sv.scrollY` 滚动位置
- `ZoomImageView`：追踪 `activePointerId` 在 `ACTION_POINTER_UP` 切换到剩余手指并重置基准坐标防瞬移；`animateMatrixTo` 取消分支从当前 `matrix` 同步 `curScale`；未超阈值横滑松手走 `animateFit()` 平滑回弹
- 多选：手绘 `CheckDotView` 替代字体 `✓`，局部刷新可见卡片勾选态与计数；`reload` 回调不再 `exitSelect()`；`pageCache` 在 `onResume`、改状态/分类、删除、批量、合卡时统一 `clear()`
- 主页搜索 `query` 与输入框文字随 `onSaveInstanceState` 保存并在 `onCreate` 恢复
- 数据库批量事务：`QslDb.batchSetState`（保留原 `sentAt`）、`batchSetCategory`、`batchDelete` 单事务执行并清理 `card_qsos` 与无引用照片，主页批量菜单全部接入

### 4. 测试与签名
- `HyperUiMotionTest` 新增 15 项第 10 轮专项回归测试，全量 **98 项测试全部通过（OK (98 tests)）**
- `versionCode=48`、`versionName=1.0.1` 保持不变；固定使用 `keystore/debug.keystore` 调试签名；未做任何 Git 提交或 GitHub 推送

## [1.0.1（测试版 20261227-09）]（未发布，versionCode 仍为 48，版本名仍为 1.0.1）

日期：2026-12-27

### 1. 主界面横滑去生硬（物理连续横滑重构）
- 废弃旧版 `commitSwipePage` 的「145ms 旧页淡出到 alpha=0 → 静态归零 `selectPage` → 新页从 30% 屏宽淡入」两段式假滑（中间有消失换场断档）
- 松手确认翻页时用 `capturePagerSnapshot` 把当前页（`pagerContent` 整幅，临时归零位移后绘制再还原）生成为旧页快照 `ImageView` 覆盖在松手原位，真实页面立即 `selectPage(target, false)` 无动画切数据并摆在相邻一侧 `startTx - dir*w`，随后由**同一个 `ValueAnimator`（350ms，速度权重前冲曲线 `pagerSettleCurve`）** 同速同向并排推移快照与新页，全程 `alpha=1`，结束幂等清理快照并回收 `Bitmap`
- 跟手位移改为 **1:1**（去除 0.90 折扣），跟手期页面 `alpha=1`、`scale=1`（不再变灰露底）；回弹改用单个 `swipeBounceAnim` 同步驱动页面、空态与 Dock 胶囊回到 0，被新手势打断时停在当前位置继续；`selectPage` 与 `swipeAnimating` 交接互斥清理
- Dock 胶囊：`refreshNavAppearance(true)` 让新胶囊从当前最显眼旧胶囊的实际屏幕位置（`translationX` 偏移差）以 `alpha=1, scale=1` 滑入归位（340ms），旧胶囊 190ms 原地淡出；横滑跟手时 `updateSwipeDockPill` 按比例平滑位移胶囊

### 2. 数据加载与切换零闪屏、列表滚动提速
- 新增 `pageCache`（`ConcurrentHashMap<String, PageSnapshot>`）与相邻列表页首页快照后台预取：`selectPage` 命中缓存时 `applyPageSnapshotUi` **同帧完成列数与数据切换**；未命中且列数/页面变化时先清空旧 items 防跨列闪排
- 列表每次 `reload`（含打字防抖搜索）彻底移除 `grid.setAlpha(0.84f)` 闪暗，保持 `alpha=1`；`CardAdapter` 使用预查好的 `extraCounts` 缓存，避免 `getView` 主线程逐卡查 `countExtraQsos`
- `reload` 末尾恢复位置传入 `memTop[index]`；`loading` 标志在异常/过期代次回调中保证复位，`loadMore` 增加 `loading` 并发守卫

### 3. 动效引擎与渲染性能优化
- `Motion.pop` / `confirmPulse` 改为 `runScaleCurve`（`ValueAnimator` + 正弦起伏曲线，正弦指数形状先缓后收）从当前缩放平滑插值，首帧零瞬跳；统一 `tag_motion_scale_anim` 缩放动画槽（`cancelScaleAnim` 同时取消 `v.animate()` 残留），不与按压缩放互相打架，结束精确落 1；动画关闭同步落目标值
- `Motion.animationsEnabled`：非测试模式下缓存 `Settings.Global` 动画倍率 400ms（测试 `testAnimatorScale` 非空立即生效不走缓存）
- `GlassDrawable`：缓存 `fillShader`（基底线性渐变）、`rimShader`（高光边线性渐变，含 bounds/colors 变化自动重建）和单位半径 `glowUnitShader`（矩阵 `setScale + postTranslate` 缩放定位 + `alpha` 调透明度），`draw`/`drawGlow` 不再每帧 `new LinearGradient`/`RadialGradient`/`int[]`/`float[]`
- `AuroraBackdrop`：10 秒慢呼吸 `invalidate` 节流到约 30fps；`WaveAccentView`：脉冲仅在 `kind==EMBLEM && isShown() && getWindowVisibility()==VISIBLE && animationsEnabled` 时运行，新增 `onWindowVisibilityChanged` 与 `onVisibilityAggregated(false)` 立即停脉冲（抽出 `stopPulse()`），退后台不再空转耗电

### 4. 大图查看器、缩略图与全项目 Bug 修复
- `ZoomImageView`：`setPhoto` 切换即安全回收旧 Bitmap（`b==null` 显式 `setImageDrawable(null)`），新增 `recycleBitmap()` 供页面销毁调用；双击放大改为 `animateMatrixTo` 260ms 9 矩阵值平滑插值；未放大状态横向橡皮筋拖动（0.55 阻尼），超阈值回调 `OnPhotoSwipeListener.onHorizontalFling(dir)`
- `ImageViewerActivity`：新增 `decodeGen` 代次控制，过期解码结果立即 `recycle`；`decode` 增加文件存在与非空前置检查及 `Throwable` 兜底；读取失败（文件被删/损坏）清空照片并设 `counter` 为「图片读取失败」，不残留上一张照片；`showImageInfoDialog` 由 `db.all()` 全表加载改为 `SELECT id FROM cards WHERE front=? OR back=? LIMIT 1` + `db.get(cid)` 精确定位；`onDestroy` 关闭弹窗并释放当前位图
- `ThumbLoader`：磁盘目录升级 `thumbs_v2`，文件名改 MD5（消除 `hashCode()` 碰撞串图），缓存 key 含 `lastModified` 与 `length`（同路径换图必刷新），写盘先写 `.tmp` 后原子重命名（防并发读到半截文件）；`decode` 整体异常兜底；新增 `shutdown()` 关闭 2 线程池与 `Handler` 消息，`MainActivity` / `CardDetailActivity` / `EditCardActivity` 均在 `onDestroy` 调用 `thumbs.shutdown()`（修复每次进出页面与深色模式切换永久泄漏线程池）
- **编辑页导入未完成的保存竞态（重要数据安全修复）**：`EditCardActivity` 新增 `pendingImports` 与 `pendingSaveAfterImport`；照片正在后台导入时点 `save()` 不再立即带空照片入库并 `finish()`（避免 `onDestroy` 误删未引用新图），而是提示后挂起自动续存，待全部导入成功后自动执行 `save()` 并在照片格触发 `Motion.confirmPulse`；任一导入失败取消自动保存交由用户确认；`onDestroy` 对 `sessionImports` 同步块拷贝后清理
- `SettingsPanel`：新增 `uiAlive()` 与 `dismissQuietly()`，全部后台导入/导出（备份、ADIF 等）UI 回调开头检查 Activity 未销毁且弹窗安全关闭，消除旋转/退出后 `BadTokenException` 与窗口泄漏
- `MainActivity`：`onDestroy` 统一取消 `swipeCommitAnim`/`swipeBounceAnim`、`handler` 全部消息（含搜索防抖 `pendingSearch`）并关闭 `thumbs`

### 5. 测试与版本
- 新增 **10 项**专项测试，覆盖：MD5 文件名区分 `"Aa"`/`"BB"` 同哈希碰撞与缓存 key 随 mtime 改变、三页面 `onDestroy` 线程池 shutdown；`GlassDrawable` 三次 Shader 复用 `assertSame`；`Motion` 首帧无瞬跳、终态归 1、按压与脉冲叠加收敛及 `pagerSettleCurve` 单调与惯性起步；`ZoomImageView` 位图回收与左右滑动回调方向；大图切到已删文件后旧图清除与 Bitmap 回收；`EditCardActivity` 导入未完成点保存自动续存、入库带 `frontPath` 且销毁后照片文件保留；横滑 1:1 跟手 alpha=1、松手快照层挂载与同幅滑入、交接后快照移除、邻页 `pageCache` 预取与列表无 0.84 闪暗；Dock 胶囊无瞬移滑行归位；Activity 销毁后异步导出无异常；窗口/聚合不可见时徽标脉冲停止与恢复
- 全量 **83 tests** 全部通过；`versionCode=48`、`versionName=1.0.1` 不变，`keystore/debug.keystore` 调试签名，未 commit、未 push GitHub

## [1.0.1（测试版 20261227-08）]（未发布，versionCode 仍为 48，版本名仍为 1.0.1）

日期：2026-12-27

### 设置页深色模式开关（外观主题）
- 新增 `ThemeMode` 主题偏好类：支持「跟随系统（SYSTEM=0）」「浅色模式（LIGHT=1）」「深色模式（DARK=2）」三档，持久化在独立 `SharedPreferences("qsl_theme")`；`SYSTEM` 档不包装 Context，保留 Android 系统深色开关变化时的原生配置热更新
- 新增公共基类 `BasePage extends Activity`（统一 `attachBaseContext` 中调用 `ThemeMode.wrapContext(base)` 覆盖 `uiMode`），7 个具体 Activity 全部改继承 `BasePage`（类名与 `AndroidManifest.xml` 声明不变，保持纯框架 `Activity` 架构兼容 `values-night` 与 `QslDialogTheme`）：
  - `Palette` 与 `GlassDrawable`（读取 `uiMode & 0x30`）自动取深浅色令牌
  - 弹窗统一走 `Ui.dialog(Activity)`，`QslDialogTheme` 与 `Palette` 同步深浅
  - `Ui.applySystemBars` 自动同步状态栏/导航栏底色与 `LIGHT_STATUS_BAR` / `LIGHT_NAVIGATION_BAR` 深色图标标志
  - 大图查看器 `ImageViewerActivity` 本体保留 `Theme.QslCard.Viewer` 纯黑看图画布，右上角图片详情弹窗跟随所选主题

### 设置页「外观」交互与无感切换
- `SettingsPanel` 顶部新增「外观」玻璃分组：左侧「外观主题」+ 右侧 `themeNowBadge` 实时状态胶囊文字（均设 `setSingleLine(true)` 防小屏挤压折行），下方三段等宽柔光分段器（沿用编辑页 `styleTab` 视觉：`solidCard` 浮起底 + 主色粗体字 / 透明底 + 次色字），底部 `themeHint` 显示当前模式与系统状态说明
- 点击分段 `applyThemeMode`：已选档早退只刷新；未选档立即持久化、刷新选中态、触发 `Motion.confirmPulse` 确认反馈
- 仅当 `ThemeMode.needsRecreate`（目标有效深浅色 != 当前 Activity 有效深浅色）为真时才 `recreate()`，并用 `QslThemeSwitchWindowAnim`（纯淡入淡出 210ms/150ms，无缩放位移）与 `targetWindowBg` 预刷窗口底色消除闪白
- `MainActivity` 新增 `onSaveInstanceState` 保存 `main_page` 与 `settings_scroll`，`onCreate` 恢复 `selectPage(startPage, false)` 并在首次 `OnGlobalLayoutListener` 后恢复滚动位置，重建后仍停留在「设置」页原位置

### 测试与版本
- 新增 3 项自动化测试覆盖外观开关分段 UI/持久化、`uiMode` 跨 Activity 与系统栏标志注入、按需 `recreate` 分支与主页页码/滚动恢复；测试 `@Before`/`@After` 重置 `ThemeMode.SYSTEM` 保证用例互不污染
- 全量 **73 tests** 通过；`versionCode=48`、`versionName=1.0.1` 不变，`keystore/debug.keystore` 调试签名，未提交、未推送 GitHub

## [1.0.1（测试版 20261227-07）]（未发布，versionCode 仍为 48，版本名仍为 1.0.1）

日期：2026-12-27

### 1. 键盘收起不再卡在搜索态（Bug 修复）
- 新增系统输入法显隐全局监听（`ViewTreeObserver.OnGlobalLayoutListener` 结合可见窗口高度差阈值判定键盘弹出/收起）：手势下滑收起键盘、键盘上收起键收起键盘时自动触发 `onImeVisibility(false)`，若搜索框仍持有焦点则只执行 `hideKeyboardOnly()`（收起软键盘、`search.clearFocus()`、隐藏「取消」），**完整保留搜索词与 `query` 过滤结果**，不再卡在输入编辑态
- `onBackPressed()` 改为分层返回：搜索聚焦时第一次返回只收键盘保词；键盘已收起但有搜索过滤词时第二次返回调 `clearSearchImmediate()` 清空过滤；无过滤时第三次正常退出 Activity
- 用户主动点搜索栏「取消」（`exitSearch()`）仍清空搜索词、取消防抖立即 `reload` 并收起键盘退出输入态

### 2. 主页面左右横滑切换
- 主页内容容器升级为内部类 `SwipePagerFrameLayout`，在来卡（0）、去卡（1）、设置（2）三页间支持连续跟手横滑（`0.90` 跟手系数，边缘不可翻方向 `0.24` 橡皮筋阻尼，视图带极轻微缩放与透明度层次，空态 `emptyView` 与 `listPage` 同步变换不脱节）
- Dock 当前选中胶囊按相邻 Tab 中心间距与拖动进度联动位移；松手按「位移 ≥ 宽度 20%」或「甩动速度 ≥ 1100dp/s 且方向一致」判定翻页或 `Motion.SPRING` 弹簧回弹
- 翻页动画为两阶段连续同向推移（145ms 加速推出淡至全透明后同步 `selectPage(target, false)` 切数据，随后新内容从同方向 30% 屏宽处 290ms 丝滑淡入归位），`swipeAnimating` 防连滑，动画关闭时同步切页并精确落准全部终态
- 排除保护：底部 Dock 安全区、`searchRow`、`filterScroll`（保留横向筛选胶囊滚动）、`selectBar` 起手位置，以及 `selecting` / `search.hasFocus()` 状态下均禁止翻页；`onTouchEvent` 同步校验 `excludedStart` 等状态与 `wasActive`，彻底修复排除区空白缝隙误翻页问题

### 3. 大图右上角图片详细数据
- `IconDrawable` 新增 `INFO = 7` 纯 Java 线性信息图标；`ImageViewerActivity` 右上角新增与返回按钮同款玻璃圆角信息按钮（`Gravity.TOP | END`、44dp、contentDescription「图片详情」）
- 新增 `buildInfoContent(Palette, String)` 两组柔光分组卡片 + 最大高度 58% 屏高的 `ScrollView`（开启上下 `22dp` 柔和边缘渐隐）与长按可复制字段值：
  - **图片信息**：文件名、像素宽高与百万像素（MP）、文件大小（B/KB/MB）、MIME/后缀格式、画面比例（最大公约数约分）、EXIF 拍摄机型与拍摄时间（非 JPEG/无 EXIF 自动隐藏）
  - **关联卡片与通联**：自动用当前图片绝对路径匹配 `QslDb.all()` 的 `frontPath` / `backPath`，展示正/反面照片、呼号、来卡/去卡与类别、波段与模式（含子模式）、频率（MHz）、UTC 日期与通联时间、收发 RST、网格与 QTH、发射功率、去卡回卡状态与首次寄出日期、备注；未匹配时显示友好提示仅展示文件信息
- `show(i, dir)` 入口立即同步 `index = target`，确保大图解码期间打开详情展示的也是当前目标图片的数据；`onDestroy` 自动关闭残留弹窗防 Window 泄漏

### 4. 动效细节精美优化
- `Motion` 新增 `confirmPulse(View)`（轻抬 1.07 倍后 `SPRING` 收拢确认）、`resetVisualState(View)`（统一精确归位）与 `staggerChildrenIn(ViewGroup, ...)`（420ms `EASE_OUT` 上浮缩放错落浮现）
- 详情页非 `src_has` 一镜到底的首次进入播放子卡片错落入场与底部操作条滑入，状态变更或二次 `render()` 走静态精确归位不重播；底部主按钮标记寄出/回卡及「改状态」单选后触发 `confirmPulse`
- 大图查看器顶部返回与详情按钮 0/40ms 错落下滑淡入；首开照片 360ms 上浮推进淡入，左右切图附带 `scale 0.96→1` 推进感与底部页码胶囊 10dp 方向微位移滚轮动效；关闭动画分支全部调用 `Motion.resetVisualState` 精确归零
- 主页 `reload` 数据刷新在默认非横滑状态下为列表加 170ms（alpha 0.84→1）柔和淡入，关闭动画时强制 `alpha=1`

### 5. 隐私政策优化（删除个人 QRZ）
- 协议 `AGREEMENT` 常量删除 `QRZ：https://www.qrz.com/db/BH6TJU`，改为「作者：BH6TJU，邮箱：laowangbenzun@qq.com。」（关于页独立「QRZ 主页」链接按钮未动）
- 「二、数据与隐私」由 4 条扩为 5 条更完整清晰的本地存储与分享边界说明（含零第三方 SDK、备份 zip / ADIF 分享前自查呼号地址敏感信息等）；修正第五节「未经营者许可」错别字为「未经作者许可」；更新日期改为 `2026年12月27日`（保留「同意并继续」「不同意」按钮不变）

### 测试与版本
- 新增 5 项 Robolectric 专项回归测试，全量 **70 tests** 通过；`QSL_DEBUG=1 bash build.sh` 编译打包通过
- `versionCode=48`、`versionName=1.0.1` 保持不变，固定 `keystore/debug.keystore` 调试签名；未提交、未推送 GitHub

## [1.0.1（测试版 20261227-06）]（未发布，versionCode 仍为 48，版本名仍为 1.0.1）

日期：2026-12-27

### 搜索、筛选与列表卡片细节
- 搜索框右侧新增一键清空 `IconDrawable.CLOSE` 矢量「×」（文字非空时出现，右侧 `42dp` 热区 `ACTION_UP` 立即清空文字与 `query` 并取消防抖即时 `reload`，无需等“取消”按钮出现）；`updateSearchClearIcon` 随文本变化自动显隐
- 激活筛选胶囊描边由旧硬编码蓝改为 `p.accent` 半透明色，`chipReset`（重置）补 `GlassDrawable.tonal` 柔光胶囊底与最小宽度；`countText` 上下间距收紧
- 去卡横卡新增左侧 `4dp×32dp` 圆角状态色竖条 `statusBar`（`p.ok` / `p.warn` / `p.info` 与右侧状态胶囊同源），右侧状态胶囊统一 `minWidth = 54dp`；网格卡不再绘制 `WaveAccentView` 水印孤点/弧线（电波徽章保留给空状态主视觉）
- 无照片来卡左上新增 `bandPill` 频段柔光胶囊（`p.accentSoft` 底 + `p.accent` 粗体文字），与右上类别胶囊构成双锚点

### 多选体验与防遮挡修复
- 多选栏 `selectBar` 移至原搜索行下方位置并改为 `GlassDrawable.soft` 圆角玻璃横条：内含「取消」柔光胶囊、加粗居中的「已选 N 张」、直接可见的「全选」次胶囊（全选后文案变为「全选 ✓」）与蓝色渐变「操作」主胶囊（`IconDrawable.CHEVRON_DOWN` 矢量下拉箭头替代易缺字形的 `▾` 字符）
- 进入多选时同步隐藏 `searchRow`、`filterScroll`、`countText`、`fab`，退出多选全部恢复，消除列表上下跳动与重复计数；`selectPage` 切换底部 Tab 时自动清理多选状态并恢复布局
- **防遮挡修复**：原 `selDot`（左上 `10..32dp`）在多选去卡行上覆盖呼号首字母和状态竖条、在无照片来卡上覆盖 `bandPill`。现多选去卡行的 `selDot` 改为左侧独立槽位 `CENTER_VERTICAL`（`leftMargin=12dp`），文字 `tlp.leftMargin` 让位至 `44dp`，`statusBar` 暂隐；多选无照片来卡时 `bandPill` 暂隐让位勾选圆圈（波段仍保留在 `meta` 摘要中）

### 动效、详情快捷操作与输入细节
- Dock 切换 `refreshNavAppearance(true)`：新选中 `navPills[i]` 带方向性 `translationX`（左右 ±30dp）与 `scaleX`（0.72→1）的 `Motion.SPRING` 回弹过渡，非选中胶囊与关闭动画分支显式归零 `translationX`/`scaleX`
- 详情页 `root` 外层新增底部悬浮玻璃操作条 `bottomBar`（位于 `ScrollView` 之外不遮挡滚动区，支持 `onResume` 自动刷新）：
  - 去卡：左「改状态」（`Ui.dialog` 三选一单选 → `db.setState`），右主按钮按当前状态显示「标记已寄出」/「标记已回卡」（`db.setState` 保留首次寄出 `sentAt`）/「编辑卡片」
  - 来卡：有正/反面照片显示左「看大图」（打开 `ImageViewerActivity`）+ 右主按钮「编辑卡片」；无照片显示全宽「编辑卡片」
- 详情页 Hero 胶囊增加左侧同色系 `6dp` 实心圆点 `compoundDrawable`（`GradientDrawable.OVAL`）
- 编辑页 `etCallsign` 追加 `InputFilter.AllCaps`（拼接保留原有 filters），输入与粘贴当场转大写

### 测试、签名与版本
- `HyperUiMotionTest` 新增 3 项测试（搜索清空热区/筛选重置/多选玻璃条与防重叠几何断言、详情底部状态推进与 `sentAt` 保留与改状态弹窗与 Hero 色点断言、呼号即时全大写与 Dock 胶囊弹簧终态断言），`tearDown` 兜底恢复 `Consent.setAgreed`
- 全量 `OK (65 tests)` 通过；`versionCode=48`、`versionName=1.0.1` 不变，使用 `keystore/debug.keystore` 固定调试签名；未向 GitHub 执行任何写操作

## [1.0.1（测试版 20261226-05）]（未发布，versionCode 仍为 48，版本名仍为 1.0.1）

### HyperOS 4 柔光玻璃与视觉体系
- 新增 `GlassDrawable`：柔光半透明圆角底、顶部渐变 rim 高光、细玻璃描边、按压局部光晕升起与消散、`accent` 渐变主按钮与 `tonal` 柔和胶囊；圆角轮廓裁剪与投影跟随
- 新增 `AuroraBackdrop`：背景极光径向柔光池（浅色蓝/青/淡紫、深色夜幕蓝紫）缓慢呼吸流动与指尖触控光流跟随（`MotionEvent` 追踪、抬起淡出，遵循动画开关）；新增 `WaveAccentView` 电波纹理徽章与无照片卡片水印
- `Palette` 扩充玻璃与状态色板并做 WCAG 对比度调校：浅色 `sub=#5F6B80`、`accent=#1B66DE`、`ok=#137044`、`warn=#9E5A00`（小字在卡面/软底上均达到 AA 级对比度），深色保持高对比可读；编辑页状态提示文字改用 `p.ok/p.warn/p.accent`

### 页面与动效升级
- 主页：悬浮圆角玻璃 Dock（纯 Java `NavIcon` 线性图标 + 选中胶囊 + 图标弹跳）、放大镜柔光搜索胶囊与软底「多选」胶囊、圆角筛选 chips；来卡双列卡片圆角照片与加深底部遮罩（`scrim` 112dp）提升白字可读性，去卡柔和三色状态胶囊，蓝色渐变圆角方形 `+` FAB；`Motion.bindGridItemMotion` 绑定卡片按压动效且不吞 `OnItemClickListener`
- 编辑页：5 张 `Ui.glassCard` 分组卡与「来卡 / 去卡」分段选择器；输入框/选择器统一 `fieldDrawable`（聚焦蓝边、默认柔光描边）、右侧 `IconDrawable.CHEVRON_RIGHT` 箭头与照片槽相机 `IconDrawable`；`IconDrawable`（`BACK/SEARCH/ADD/CHEVRON_RIGHT/CAMERA`）纯 Java 绘制替代 XML vector（无第三方依赖、避免部分系统/测试环境矢量 XML 加载失败）
- 详情页与次级页面：Hero 大卡（大字号加粗呼号、单行类别/状态胶囊、摘要参数）、正反面照片玻璃相框、细分隔线参数行与多 QSO 胶囊卡；点击卡片 `Motion.morphFromRect` 一镜到底展开（返回平滑过渡，`onResume` 重绘不重播）；`About/Agreement/Log/ImageViewer` 全面接入玻璃主题与 `Theme.QslCard` / `Theme.QslCard.Viewer`；弹窗/Activity 过渡曲线动画（`res/anim/hyper_*`、`res/interpolator/hyper_*`）并保留系统动画时长缩放开关
- `Motion`：弹簧回弹按压、光点追踪、分段与页面切换过渡；所有动画读取 `ValueAnimator.getDurationScale`（API 26+）与系统无障碍开关，`testAnimatorScale` 测试钩子保证自动化断言确定

### 修复（本次开发与真机视觉自检中抓出的真实 bug）
- **弹窗白底白字**：API 34 上弹窗标题 ID 为内部 `alertTitle` 而非 `android.R.id.title`，且 `ListView` 的 `CheckedTextView`/`setItems` 文本项在窗口 attach 后的布局阶段才生成，原主题默认字色为 `0xFFF0F0F3`/`0xFFFFFFFF`，在白色玻璃弹窗上不可读。现多路查找标题并显式染 `p.text`，列表内所有文本项（单选/多选/`setItems`/自定义行文本）统一染 `p.text`；采用「按视图 tag 仅染一次 + `OnGlobalLayoutListener` 补染新子项、detach 移除」保证零重绘循环、不占 `OnShowListener`、不改按钮 `OnClickListener`；同时清除按钮 `backgroundTintList` 染色，补齐 `.create()` 后手动 `show()` 路径按钮样式，按钮胶囊统一间距并右对齐，主题补 `colorControlNormal` 对比色
- **Dock 未选中图标隐形**：原 `NavIcon` 放在 `navPills[index]` 内部导致未选中页 `pill.setAlpha(0)` 把图标一起隐藏；现拆分为 `iconBox` 内独立胶囊底层 + 图标层，图标常显并按选中态切换 `p.sub`/`p.accent`
- **按压与列表交互**：`Motion.pressFeedback` 去掉末尾重复 `attachGlowTracking` 覆盖监听器，保证缩放/回弹与光点追踪同时生效；`attachGlowTracking` 守卫已有 `tag_motion_bound` 视图；GridView item 根不设 `clickable`，滚动中立即松手复位；极光背景 `onMeasure` 补齐呼吸启动判定
- **细节体验**：来卡 `meta` 摘要优先展示「合卡×N」（多 QSO 时替代频率防止挤掉合卡数），普通卡保持「波段 · 模式 · 频率」完整露出；编辑页并排字段行统一 `12dp` 上间距、联系方式类型加 hint、多 QSO 提示文案精简、详情胶囊 `setSingleLine`；首页根与表单根 `requestFocus` 防启动自动弹键盘；删除 `res/values-v26/styles.xml` 覆盖避免 API 26+ 浅色模式丢失窗口背景与动画样式（导航栏浅色标志由 `Ui.applySystemBars` 按 SDK≥26 代码设置）

### 测试与构建
- 新增 `tests/src/com/laowangbenzun/qslcard/HyperUiMotionTest.java`（11 个测试方法，覆盖色板对比度、玻璃按压与光晕、列表点击兼容、极光呼吸与触控光流、弹窗样式与回调保留、Dock 分页与图标常显、编辑页分组与保存、详情 Hero 与一镜到底收尾、关于/日志/协议页、弹窗标题与单选/setItems 文本着色防白字）
- `tests/run-tests.sh` 全量 62 项测试通过；`versionCode=48`、`versionName=1.0.1` 不变；`QSL_DEBUG=1` 固定 `keystore/debug.keystore` 签名，可覆盖安装历史测试版；未 commit、未推送 GitHub

## [1.0.1（测试版 20261226-04）]（未发布，versionCode 仍为 48，版本名仍为 1.0.1）

### 新增（多 QSO 合卡）
- 支持一张实体卡确认多条通联：新增 `QsoItem` 与数据库 v9 子表 `card_qsos`（保存第 2..N 条通联明细），主卡自身字段仍为第 1 条通联；旧库从 v8 升级自动建表，原有卡片与照片不受影响
- 编辑页新增「其它确认的通联（多 QSO 合卡）」区块与「＋ 添加一条通联明细」，弹窗支持日期、UTC 时间、波段/频率（频率自动识别波段）、模式/子模式、双向 RST、网格与功率录入校验，支持点选修改与单独删除
- 详情页新增「本卡确认的通联（共 N 条）」汇总列表；主列表卡片摘要显示「合卡×N」角标
- 主列表多选新增「合并为合卡（同呼号同方向）」：严格校验同呼号同方向；按 `isSameQso` 去重收编各卡主通联与附加明细；寄出/回卡状态取并集并保留最早寄出时间；主卡可借用副卡照片（引用保护不误删），若副卡含主卡未引用的不同照片则拒绝合并

### 联动与兼容
- 列表按波段/模式筛选（`page` / `count`）同时检索附加明细；`findMatchingPendingOutgoing` / `existsOutgoingForSameQso` 识别合卡明细（严格遵循呼号＋波段＋UTC 时间差 ≤30 分钟规则）
- 删除卡片在事务内同步清理其 `card_qsos` 明细；`restoreAll(cards, extras)` 仅恢复本次有效卡片 ID 对应的明细，自动忽略孤儿明细行
- 完整备份 zip 新增 `extra_qsos.csv`（带 UTF-8 BOM），导出/恢复往返完整保留合卡明细；导入不含该文件的旧备份正常兼容，明细为空
- ADIF 导出将一张合卡展开为多条 `<EOR>` 分隔的标准 QSO 记录，附加明细复用主卡的呼号、`QSL_SENT`/`QSL_RCVD`/`QSLSDATE`、`APP_QSLCR_CARDTYPE` 方向标记与本方信息；ADIF 导入查重识别已有合卡的附加明细，命中时视为已覆盖不重复建卡


## [1.0.1（测试版 20261226-03）]（未发布，versionCode 仍为 48，版本名仍为 1.0.1）

### 新增
- 新增 ADIF 3.1 导出（设置 → 数据 →「导出 ADIF（.adi 通联日志）」）：支持全部 / 仅来卡 / 仅去卡范围，规范映射 UTC 日期与 `TIME_ON`、`BAND`/`FREQ`、`MODE`/`SUBMODE`（`USB`/`LSB` 自动规范为 `SSB` + `SUBMODE`）、双向 `RST`、`GRIDSQUARE`、`QTH`、`MY_CALLSIGN`、`MY_GRIDSQUARE`、`TX_PWR`、`COMMENT`
- 纸质 QSL 状态按 `CARD` 介质规范写出（`QSL_SENT` Y/Q、`QSL_RCVD` Y、`QSLSDATE`），导出完成报告提示缺 UTC 时间或模式的条数
- 新增 ADIF 导入（设置 → 数据 →「导入 ADIF（.adi 通联日志）」）：手写纯 Java ADIF 3.x 解析器，自动识别 UTF-8/UTF-16 BOM 与 gzip 压缩流，支持中文字符长度、缺 `<EOH>`、尾缺 `<EOR>` 与坏标签容错恢复
- 导入提供三种策略：自动按 QSL 标记分流（无标记跳过）、全部作为来卡、全部作为去卡；单事务写入，按“同一次通联”去重（含文件内部去重），只补空字段、状态只前进不倒退、保留原寄出时间与照片，且不因导入连锁生成另一方向卡片


## [1.0.1（测试版 20261226-02）]（未发布，versionCode 仍为 48，版本名仍为 1.0.1）

### 修复
- 彻底取消按呼号合并/覆盖去卡：启动不再自动合并同呼号去卡；新建同呼号去卡不再覆盖旧记录；设置页移除按呼号合并入口
- 修复去卡标记已回卡时覆盖原寄出时间 `sent_at` 的问题；已寄出的去卡现在保留真实寄出时间
- 修复收到来卡时误把同呼号旧日期未回卡去卡直接标为已回卡的问题：现在只标记“同一次通联”（呼号＋兼容波段＋同日或 UTC 时间相差不超过 30 分钟）的去卡，其余同呼号记录保持不变

### 新增
- 新增通联参数记录：UTC 时间（`HH:mm`，不伪造默认时间）、发出/收到信号报告（RST）、对方网格、对方地点 QTH、本方呼号、本方网格、子模式与发射功率，详情页同步展示并附本地时间对照
- 编辑页支持频率与波段自动联动（输入频率自动识别波段，切换波段自动给出参考频率），仅作录入辅助不限制保存
- 设置页新增“我的默认呼号”和“我的默认网格”，新建卡片自动带入
- 数据库升级为 v8（旧版升级自动补齐新列，原有数据与照片不变）；备份 CSV 同步读写全部新字段，并兼容旧版备份
