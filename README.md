# 之境 (Towards the Realm)

> 一款以现代 Android 原生架构重写的多功能个人轻量聚合应用，集美图瀑布流浏览、每日言音、轻游戏与实用离线工具于一体。

- **包名**：`org.eang.realm`
- **当前版本**：`3.6.0`
- **系统要求**：Android 6.0 (API 23) 及以上
- **在线用户协议与隐私政策**：<https://project.eang.fun/realm/legal.html>（应用内实时同步 `legal.json`）
- **发布与更新源**：<https://project.eang.fun/realm/update.json>（支持启动自动检查更新）

## 3.6.0

本版更换签名，官网 3.5.0 无法直接覆盖安装。已安装旧版的用户请下载 [GitHub Releases](https://github.com/eang-se/realm/releases) 中的共存包 `realm-3.6.0-parallel.apk`。共存版使用独立包名 `org.eang.realm.parallel`，保留旧版和原有数据，两个应用的收藏与设置各自独立。新安装可选标准包 `realm-3.6.0-release.apk`。卸载旧版会清除其应用数据。

- 首页默认使用「蔚蓝回响」。点击诗句换一首，长按可复制或分享。点右上角看大图，在「我的」选择内置封面、相册图片和主题。
- 一图、弋游、言音、函启是主频道。四个常用入口支持长按替换，也可通过右侧按钮搜索和恢复默认。最近使用在底栏上方，「我的」可以暂停或清空记录。
- 新番表读取[长门番堂](https://yuc.wiki/)的季度页面。支持本周、整季、在追和网络放送，搜索范围包括片名、题材和制作阵容。日期与时刻按来源标注。书签按季保留在本机。排期缓存六小时，可下拉刷新。刷新失败时优先显示上次可用的排期。
- 言音的碎语支持轻触、左划翻页和右划回看，旋转屏幕后保留阅读位置。首页诗词选集可离线阅读。
- 日夜主题共用封面虚化背景。Android 12 及以上使用实时模糊渲染诗句栏，弹窗背景模糊的可用性取决于设备与系统设置。
- 频道和常用入口采用双色矢量图标。最近使用、发现和收藏沿用相同的图形，随明暗主题切换。

## 3.5.0

- **全新轻雾静境视觉体系**：回归「玉岫清雾 / 玄墨月雾」深黛青矿石配色，全局卡片统一 1dp 细腻描边与轻柔雾面背景，精简冗余贴纸，新增悬浮胶囊底栏与「之境·」印章顶栏。
- **首页与个人页焕新**：全幅圆角插画封面（内置 5 张二次元原画 + 相册自选）配底部磨砂引言条；2x2 频道卡片改用矢量矿石色徽章；「我的」页新增数据概览、浅色/深色/跟随系统三段切换与封面缩略图快选条。
- **弋游与 B Games 深度打磨**：新增「继续游玩」横向快启栏、原生游戏启动详情底部面板（启动前直接配置横竖屏与手柄方案）；虚拟手柄升级为支持触感反馈的 **8 向滑动方向盘** + 多指动作键，游戏内悬浮球支持自动隐退与边缘吸附。

## 3.4.0

- 首页支持相册封面、常用入口和最近使用。发现支持多关键词查找。收藏汇总游戏、工具、图片、书签与语录。
- 弋游提供最近、收藏、B Games、离线等筛选。点击游戏查看操作说明，点击启动直接进入。通过悬浮按钮或返回键调整按键布局、透明度与方向，每个游戏独立保存偏好。在线游戏需要网络与兼容的 Android WebView。
- 工具箱切换标签时保留输入，专注计时支持重新打开后恢复。
- 图标来自 [Microsoft Fluent Emoji](https://github.com/microsoft/fluentui-emoji)，许可见 [MIT](app/src/main/res/raw/fluent_license.txt)。
- Windows 中文路径遇到测试类找不到时可执行 `gradle '-PrealmBuildDir=../../realm-test-build/app' :app:testDebugUnitTest :app:assembleRelease`，将输出重定向至上一级目录。

## 核心模块

- **一图**：双列瀑布流美图浏览，同图源单标签 + 独立频道分类键，接入 12 组高速多元高质量图源（小鸟 4K 壁纸、Alcy、必应超清、Wallhaven 4K、芝加哥艺术馆名画、NASA 深空影像、Unsplash 摄影、LoliAPI、搏天 4K、Nekosia、Pixiv 精选、Yande.re 画集），境外图源显式标注「需代理」，缩略图秒开 + 原图保存。
- **弋游（首页核心优先）**：内置四款原生离线小游戏（五子棋、2048、扫雷、贪吃蛇）；深度直启 **B Games (`cubk.cn/games`)** 独立 WASM/GameMaker/x86/Flash 运行时引擎（跳过网页商城套壳，内置可开关半透明虚拟手柄与原生游戏控制台）；所有在线游戏均已剔除登录墙与 APP 下载诱导。
- **独立本地图库**：独立首页入口与管理界面，支持总数与空间统计、正倒序排列、全屏滑动查看与快捷清理。
- **新番表**：将季度日历和制作资料整理为 Android 原生列表，提供本地在追标记，不提供选集或播放。
- **言音**：每日一言碎语、今日诗词与随机短文阅读、离线 `AudioTrack` 环境声合成器与免登声光交互乐器。
- **函启 & 工具箱**：7 项纯离线实用工具 + 精选免登录、免下载 APP 的在线识图/创作/计算工具导航。
- **原生下载、缓存管理与设计系统**：自研 OkHttp 流式下载引擎与细粒度缓存清理；采用「玉岫宣白 / 玄墨鎏金」新现代东方极简设计体系，支持自动检查更新与云端协议实时同步。

## 技术栈

- **语言**：Kotlin + Android ViewBinding
- **UI**：Material Components for Android (`1.12.0`)、Edge-to-Edge 系统栏适配、`StaggeredGridLayoutManager`、`ViewPager2`
- **网络与图片**：OkHttp `4.12.0`、Kotlin Coroutines `1.9.0`、Coil `2.7.0`、jsoup `1.18.3`
- **构建**：Android Gradle Plugin `9.1.0`、Gradle `9.3.1`、JDK 17

## 本地构建

1. 安装 JDK 17 与 Android SDK（`compileSdk = 36`、`targetSdk = 35`）。
2. 在项目根目录创建 `local.properties` 并配置 Android SDK 路径：
   ```properties
   sdk.dir=/path/to/Android/sdk
   ```
3. （可选）如需使用自定义 Release 签名，可在 `local.properties` 或环境变量中提供签名参数；未配置时自动回退为 Debug 签名：
   ```properties
   realm.storeFile=your-release.jks
   realm.storePassword=***
   realm.keyAlias=***
   realm.keyPassword=***
   ```
4. 执行构建：
   ```bash
   gradle :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
   gradle :app:assembleRelease :app:assembleParallel
   ```

## 验证清单

- 检查首次启动的协议阅读、拒绝和返回流程。协议版本较旧时，以应用内置内容为准。
- 在有记录与无记录两种状态下检查首页、小屏和深色主题，确认常用入口、最近使用栏与底部导航互不遮挡。
- 切换当季和下季，检查周一至周日与网络放送。给作品添加在追，切季后返回，再断网刷新，检查书签和缓存。
- 在碎语中连续翻页、回看并切换分类，确认复制、分享与收藏对应当前页。

## 出品与致谢

- **原出品与监督方**：BkI.OL（BkI工作室一光计划）
- **运营主体**：未镜共鸣（Nev:Mir.Net）企划
- **开发方**：游帜希言团队
- **主要贡献者**：Eang\_、YU\_Skou

## 开源许可

本项目以 [MIT License](LICENSE) 开源，供学习与交流使用。软件内聚合的第三方公开接口、图片与在线游戏内容，其版权均归各自原作者及提供方所有。
