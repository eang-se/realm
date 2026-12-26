# 之境 (Towards the Realm)

> 一款以现代 Android 原生架构重写的多功能个人轻量聚合应用，集美图瀑布流浏览、每日言音、轻游戏与实用离线工具于一体。

- **包名**：`org.eang.realm`
- **当前版本**：`3.2.0`
- **系统要求**：Android 6.0 (API 23) 及以上
- **在线用户协议与隐私政策**：<https://project.eang.fun/realm/legal.html>
- **发布与更新源**：<https://project.eang.fun/realm/update.json>

## 核心模块

- **一图**：双列瀑布流美图浏览，支持单/双列切换、全屏左右滑动与双指缩放查看、本地收藏、一键原图保存，内置 30+ 精选公开图源，并对中国大陆无法直连的境外图源显式标注「需代理」。
- **言音**：每日一言碎语、今日诗词与随机短文阅读（含离线兜底）、基于原生 `AudioTrack` 的离线白噪音/环境声合成器（雨声、壁炉、海浪、风林、夜虫）及在线音乐入口。
- **弋游**：内置四款原生离线小游戏（五子棋 AI/双人、2048、扫雷、贪吃蛇），重点适配 **B Games (`cubk.cn/games`)** 沉浸游戏容器（全屏隐藏系统栏、常亮、可拖动悬浮球控制横竖屏/顶部栏隐藏/切换游戏），并收录多款移动端轻量 H5 小游戏。
- **纷繁 & 函启**：内置原生浏览器（支持 HTML5 全屏播放、文件上传、书签与罗盘导航）、Pixiv 作品直达（PID）与自定义快捷入口。
- **工具箱**：8 项原生离线实用工具——单位换算、随机决策、科学表达式计算器、编码哈希与文本统计（Base64 / URL / MD5 / SHA-256）、进制转换与 RGB/HEX 调色板、日期间隔与推算、专注番茄钟、本地图库。
- **原生下载与缓存管理**：自研 OkHttp 流式下载引擎（零依赖系统 DownloadManager，支持进度/网速实时追踪、断点重下与内建 APK 安装）及细粒度缓存清理（图片磁盘/内存缓存、WebView 缓存、Cookie、临时文件与缓存上限配置）。
- **设计系统与隐私保护**：统一「澄雾瓷白 / 静夜星海」浅深色视觉主题，支持独立应用密码锁；全部个人偏好、收藏、书签与下载记录均仅存储在设备本地。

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
