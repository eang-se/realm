# 之境 (Towards the Realm)

> 一款以现代 Android 原生架构重写的多功能个人轻量聚合应用，集美图瀑布流浏览、每日言音、轻游戏与实用离线工具于一体。

- **包名**：`org.eang.realm`
- **当前版本**：`3.3.0`
- **系统要求**：Android 6.0 (API 23) 及以上
- **在线用户协议与隐私政策**：<https://project.eang.fun/realm/legal.html>（应用内实时同步 `legal.json`）
- **发布与更新源**：<https://project.eang.fun/realm/update.json>（支持启动自动检查更新）

## 核心模块

- **一图**：双列瀑布流美图浏览，同图源单标签 + 独立频道分类键，接入 12 组高速多元高质量图源（小鸟 4K 壁纸、Alcy、必应超清、Wallhaven 4K、芝加哥艺术馆名画、NASA 深空影像、Unsplash 摄影、LoliAPI、搏天 4K、Nekosia、Pixiv 精选、Yande.re 画集），境外图源显式标注「需代理」，缩略图秒开 + 原图保存。
- **弋游（首页核心优先）**：内置四款原生离线小游戏（五子棋、2048、扫雷、贪吃蛇）；深度直启 **B Games (`cubk.cn/games`)** 独立 WASM/GameMaker/x86/Flash 运行时引擎（跳过网页商城套壳，内置可开关半透明虚拟手柄与原生退出桥接）；所有在线游戏均已剔除登录墙与 APP 下载诱导。
- **独立本地图库**：独立首页入口与管理界面，支持总数与空间统计、正倒序排列、全屏滑动查看与快捷清理。
- **纷繁（原生 AGE 番剧）**：彻底重构为原生 Android 客户端，支持原生搜索、周一～周日追番表、番剧详情/线路选集，以及纯净直链播放器（剥离原站广告与顶栏）。
- **言音**：每日一言碎语、今日诗词与随机短文阅读、离线 `AudioTrack` 环境声合成器与免登声光交互乐器。
- **函启 & 工具箱**：7 项纯离线实用工具 + 精选免登录、免下载 APP 的在线识图/创作/计算工具导航。
- **原生下载、缓存管理与设计系统**：自研 OkHttp 流式下载引擎与细粒度缓存清理；采用「玉岫宣白 / 玄墨鎏金」新现代东方极简设计体系，支持自动检查更新与云端协议实时同步。

## 技术栈

- **语言**：Kotlin + Android ViewBinding
- **UI**：Material Components for Android (`1.12.0`)、Edge-to-Edge 系统栏适配、`StaggeredGridLayoutManager`、`ViewPager2`
- **网络与图片**：OkHttp `4.12.0`、Kotlin Coroutines `1.9.0`、Coil `2.7.0`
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
   gradle :app:assembleRelease
   ```

## 出品与致谢

- **原出品与监督方**：BkI.OL（BkI工作室一光计划）
- **运营主体**：未镜共鸣（Nev:Mir.Net）企划
- **开发方**：游帜希言团队
- **主要贡献者**：Eang\_、YU\_Skou

## 开源许可

本项目以 [MIT License](LICENSE) 开源，供学习与交流使用。软件内聚合的第三方公开接口、图片与在线游戏内容，其版权均归各自原作者及提供方所有。
