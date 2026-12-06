# QSL 卡片记录

为业余无线电爱好者准备的 **QSL 卡片收藏册**。记录呼号、通联日期、波段、模式、频率和卡片正反面照片，同时提醒自己该寄的卡和该追的回卡。

[English](README.en.md) | 简体中文

- 全部数据保存在手机本地：**不联网、不上传、无账号、无广告**
- 来卡 / 去卡分开管理，借出与回卡状态一目了然
- 支持备份与恢复：一个 zip 带走卡片数据和照片

> 应用图标与界面围绕 QSL 卡片、电波与呼号设计，浅色与深色模式均已适配。

仓库：`QSL-card-recorder`。

## 它解决什么问题

纸质 QSL 卡攒多了以后，常见的问题是：谁的回卡还没来、哪张卡已经寄出去、哪些卡片还没拍照存档、同一个呼号是不是重复记了好几张。这个应用把这几件事放在一个列表里：

- **来卡**：别人寄给你的卡，留照片、记字段
- **去卡**：你要寄出或已寄出的卡，只关心「寄没寄、回没回」
- 两张表按呼号关联，状态可以互相带过去

## 快速上手

### 安装

从 [Releases](../../releases) 下载最新的 `QSL卡片记录-x.y.apk` 安装。

- 系统要求：Android 7.0（API 24）及以上
- 首次启动需要同意用户协议；之后可在「设置 → 其他 → 撤回同意用户协议」撤回
- 覆盖安装保留数据；卸载会删除应用内部全部卡片和照片，卸载前先导出备份

### 三个页签

| 页签 | 用途 |
| --- | --- |
| 来卡 | 收到的卡片：照片、字段、详情 |
| 去卡 | 寄卡清单：待寄出 / 待回卡 / 已回卡 |
| 设置 | 新建卡片默认值、备份、日志、协议、关于 |

### 新建一张来卡

点右下角 **+**，填呼号、通联日期、波段、模式等，需要的话加照片，点右上角「保存」。

```mermaid
flowchart TD
    A[新建来卡，填写并保存] --> B[去卡里自动出现同呼号的卡片]
    B --> C{寄出去了吗}
    C -- 还没寄 --> D[状态：待寄出]
    C -- 已寄出 --> E[状态：待回卡]
    D --> E
    E --> F{收到回卡}
    F -- 手动改成已回卡 --> G[记录完成]
    F -- 给来卡补照片 --> G
```

几个约定：

- 新建来卡时，如果去卡里还没有这个呼号，会自动建一张「待寄出」；已经有时不会重复建
- 给来卡补上照片，或把它的状态改成已回卡，去卡里同一呼号会同步
- 反过来，在去卡里改成已回卡，不会改动来卡，来卡需要自己补照片

### 卡片字段

| 字段 | 说明 |
| --- | --- |
| 呼号 | 对方呼号，保存时自动转大写；同一呼号可以有多张来卡（多次通联） |
| 通联日期 | 点开日历选择 |
| 波段 / 模式 | 波段可手填，模式从列表选，也可以自定义 |
| 频率 | 单位 MHz，可留空 |
| 卡片类别 | `OUR QSL`、`YOUR QSL`、`SWL REPORT（收听报告）`、`EYEBALL QSO（见面交换）`，可自定义或留空 |
| 联系方式 | 先选类型（电话 / 微信 / QQ / 邮箱 / 其他），再填内容 |
| 备注 | 卡片样式、回卡情况等自由记录 |

### 寄卡与回卡

去卡只有三种状态，点卡片或在批量模式里改：

| 状态 | 含义 |
| --- | --- |
| 待寄出 | 卡还没寄 |
| 待回卡 | 已寄出，等对方回卡 |
| 已回卡 | 收到回卡 |

去卡寄出满 30 天仍未回卡时，打开应用会提醒一次（每天最多一次）。

### 搜索、筛选、批量

- 搜索框支持呼号、备注、类别
- 筛选条按波段、模式、类别、状态过滤，选项只列当前页签里真实存在的值
- 排序支持日期正序 / 倒序、呼号
- 长按卡片或点「多选」进入批量模式：批量删除、批量改类别、批量改回卡状态

### 备份与恢复

「设置 → 数据 → 导出备份」生成一个 zip，位置自己选；「导入备份」覆盖式恢复，导入前会二次确认。

> 导入会先解压校验，确认是可用的备份后才替换现有数据。即便如此，也建议先导出当前备份再导入。

## 数据存在哪

所有内容在应用私有目录（`/data/data/com.laowangbenzun.qslcard/`），卸载即消失：

- `databases/qsl.db`：卡片字段
- `files/cards/`：照片原图（导入时压缩到长边 1600px）
- `cache/thumbs/`：列表缩略图

备份 zip 结构：

```
qsl-backup-xxxxxxxx-xxxxxx.zip
├── qsl-cards.csv        # 卡片字段，UTF-8 带 BOM，可用 Excel 打开
└── photos/
    ├── 12-front.jpg
    └── 12-back.jpg
```

CSV 列：`id,callsign,type,category,contact_type,contact,date,band,mode,freq,status,notes,front,back,created,updated`。

`status` 只对去卡有意义（待寄出 / 待回卡 / 已回卡），来卡留空。导入按列名读取，旧备份缺少的列按空值处理。

## 从源码构建

本仓库**没有使用 Gradle**。它是在 Android 手机上的 Ubuntu（proot，arm64）环境里用 `aapt + javac + d8 + zipalign + apksigner` 手工管线构建的，`build.sh` 就是完整构建脚本。

### 依赖

- Linux（x86_64 或 arm64 均可）
- JDK 17（`javac`、`java`）
- `aapt`、`zipalign`、`apksigner`（Debian/Ubuntu 的 `aapt`、`apksigner`、`zipalign` 包）
- Android SDK 的 `android.jar`（API 34）与 `r8.jar`（D8 用）

默认路径（可在 `build.sh` 顶部修改）：

```
/opt/android-sdk/platform-34/android-34/android.jar
/opt/android-sdk/r8.jar
```

### 获取源码

```bash
git clone https://github.com/你的用户名/QSL-card-recorder.git
cd QSL-card-recorder
```

### 构建

```bash
./build.sh
```

产物为 `build/toolbox.apk`。

### 签名

构建脚本用 `keystore/release.jks` 签名，别名 `qslcard`、密码 `qslcard2026`（见 `build.sh` 顶部的 `KS_PASS`）。这个 keystore 在 `.gitignore` 里，不会进仓库；换机器时把它一起带过去即可。

没有这个文件时会退回临时调试签名，每次构建的指纹都不同，只适合本地跑一跑。

注意两点：keystore 丢了，已安装的用户就收不到更新了；keystore 泄露，别人就能签出可信的假更新。

### 约束

- `javac` 以 `-source 8 -target 8` 编译，且 Android 的 `android.jar` 不含 `LambdaMetafactory`，**代码里不能使用 lambda 表达式**，只能用匿名内部类
- `aapt` 为 v1，只能读 API 34 及更早版本的资源表；换成更新的 `android.jar` 会导致资源编译失败
- 新增 Activity 必须同时写进 `AndroidManifest.xml`，`build.sh` 第 0 步会做检查

## 目录结构

```
AndroidManifest.xml
build.sh                       # 完整构建脚本（aapt → javac → d8 → 打包 → 对齐 → 签名）
res/                           # 图标、动画、颜色、字符串
src/com/laowangbenzun/qslcard/
├── MainActivity.java          # 来卡 / 去卡 / 设置 三个页面、搜索、筛选、批量
├── EditCardActivity.java      # 新建 / 编辑卡片
├── CardDetailActivity.java    # 卡片详情
├── ImageViewerActivity.java   # 全屏看图
├── ZoomImageView.java         # 缩放与拖动
├── QslDb.java                 # SQLite 存取
├── QslCard.java               # 数据模型
├── Backup.java                # 备份导出 / 导入
├── ImageStore.java            # 照片压缩与存储
├── ThumbLoader.java           # 列表缩略图缓存
├── ExifReader.java            # 照片方向纠正
├── SettingsPanel.java         # 设置页
├── AgreementActivity.java     # 用户协议
├── Consent.java               # 协议同意状态
├── AboutActivity.java         # 关于页
├── LogActivity.java           # 运行日志
├── Changelog.java             # 更新日志数据
├── Modes.java / Defaults.java # 模式列表、新建卡片默认值
├── Palette.java               # 浅色 / 深色配色
└── QslApp.java                # Application，崩溃日志
```

## 常见问题

**换手机怎么迁移？**
旧机导出备份，把 zip 传到新机，新机安装后导入。照片都在 zip 里。

**卸载后数据还在吗？**
不在。数据只在应用私有目录，卸载即删除，请先备份。

**为什么去卡没有照片？**
去卡是寄卡清单，只看状态，不需要照片；需要看图时看对应的来卡。

**同一呼号能记多张吗？**
来卡可以，一次通联一张；去卡按呼号合并，不会重复建。

**崩溃了怎么办？**
「设置 → 其他 → 运行日志」里可以复制日志发给我。

## 反馈

- 邮箱：laowangbenzun@qq.com
- GitHub Issues（QSL-card-recorder）：欢迎提交 Bug 与建议
- 作者：BH6TJU

## 许可证

本项目以 **GNU General Public License v3.0**（GPL-3.0）发布，完整条款见 [LICENSE](LICENSE)。

- 你可以自由使用、修改、分发本程序（遵循 GPLv3）
- 分发修改后的版本时，必须以 GPLv3 公开对应源代码
- 本程序不提供任何担保

提交 Pull Request 即表示同意以 GPLv3 授权你的贡献。
