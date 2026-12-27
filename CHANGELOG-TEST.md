# 内部测试包迭代记录（归档备查）

> 本文件仅归档 1.0.1 之后、2.0 正式版发布前的内部测试包构建记录（含调试签名、版本号临时保持与过程验证说明），不在 App 关于页展示。
> 正式对外的更新日志见 `CHANGELOG.md`；所有内部测试迭代的实质功能与修复均已合并进 `[2.0]` 正式版日志。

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
