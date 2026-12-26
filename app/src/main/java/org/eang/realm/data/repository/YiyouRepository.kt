package org.eang.realm.data.repository

import org.eang.realm.data.model.GameCategory
import org.eang.realm.data.model.GameItem

/**
 * Zero-login, zero-app-download game catalog.
 * B Games entries launch directly into their standalone WASM/GameMaker/x86/Flash runtime portals
 * (bypassing the cubk.cn web storefront) with native virtual gamepad support and fallback URL.
 */
object YiyouRepository {

    const val ROUTE_GOMOKU = "native://gomoku"
    const val ROUTE_2048 = "native://2048"
    const val ROUTE_MINESWEEPER = "native://minesweeper"
    const val ROUTE_SNAKE = "native://snake"

    private fun bgame(
        id: String,
        title: String,
        subtitle: String,
        extPath: String,
        r2Path: String,
        cacheName: String,
        lang: String = "cn",
        preferLandscape: Boolean = true,
        needsGamepad: Boolean = false,
        extraParams: String = "",
        badge: String = "B Games 直启"
    ): GameItem {
        val sep = if (extPath.contains("?")) "&" else "?"
        val directUrl = buildString {
            append("https://cubk.cn/games/")
            append(extPath)
            append(sep)
            append("game=../../")
            append(r2Path)
            append("&cache=")
            append(cacheName)
            append("&lang=")
            append(lang)
            if (extraParams.isNotBlank()) append("&").append(extraParams)
        }
        return GameItem(
            id = "cubk_$id",
            title = title,
            subtitle = subtitle,
            category = GameCategory.CUBK,
            url = directUrl,
            fallbackUrl = "https://cubk.cn/games/$id",
            badge = badge,
            preferLandscape = preferLandscape,
            needsGamepad = needsGamepad
        )
    }

    val games: List<GameItem> = listOf(
        // 4 款本地原生离线游戏
        GameItem("native_gomoku", "五子棋", "人机攻防 AI 与双人同屏 · 支持悔棋", GameCategory.NATIVE, nativeRoute = ROUTE_GOMOKU, badge = "原生离线"),
        GameItem("native_2048", "2048", "指尖滑动合成 · 撤回与最高分", GameCategory.NATIVE, nativeRoute = ROUTE_2048, badge = "原生离线"),
        GameItem("native_minesweeper", "扫雷", "三档难度 · 安全首击与标旗切换", GameCategory.NATIVE, nativeRoute = ROUTE_MINESWEEPER, badge = "原生离线"),
        GameItem("native_snake", "贪吃蛇", "滑动与方向键双控 · 流畅触屏", GameCategory.NATIVE, nativeRoute = ROUTE_SNAKE, badge = "原生离线"),

        // B Games 原生直启引擎专区（跳过商城套壳，直通 WASM / GM / x86 / Flash 运行时）
        bgame("pvz", "植物大战僵尸", "经典塔防策略 · 触屏直玩 WASM 引擎", "games/pvz/", "r2/pvz/", "pvz-files", lang = "en", needsGamepad = false, badge = "WASM 直启"),
        bgame("slaythespire", "杀戮尖塔", "Roguelike 卡牌构筑神作 · 触控友好", "games/slaythespire/", "r2/slaythespire/", "slaythespire-files", needsGamepad = false, badge = "直启"),
        bgame("undertale", "传说之下 Undertale", "经典像素 RPG · 内置虚拟手柄支持", "games/undertale/", "r2/undertale/", "gm-files-undertale", lang = "en", needsGamepad = true, badge = "GM 手柄"),
        bgame("deltarune", "三角符文 Deltarune", "Undertale 续作章节合集 · 虚拟手柄", "games/deltarune/", "r2/deltarune/", "gm-files-deltarune", needsGamepad = true, extraParams = "dlc=ch1,ch2", badge = "GM 手柄"),
        bgame("katanazero", "武士零 Katana ZERO", "高速霓虹像素动作 · 虚拟手柄适配", "games/katanazero/", "r2/katanazero/", "gm-files-katanazero", needsGamepad = true, badge = "GM 手柄"),
        bgame("lunanights", "东方月神夜", "像素银河恶魔城动作 · 虚拟手柄", "games/lunanights/", "r2/lunanights/", "gm-files-lunanights", needsGamepad = true, badge = "GM 手柄"),
        bgame("plagueinc", "瘟疫公司：物竞天择", "全球策略模拟经典 · 触屏直控", "games/plagueinc/", "r2/plagueinc/", "plagueinc-files", needsGamepad = false, badge = "直启"),
        bgame("rebel", "反叛公司：局势升级", "高策略区域治理模拟 · 触屏直控", "games/rebel/", "r2/rebel/", "rebel-files", needsGamepad = false, badge = "直启"),
        bgame("buckshot", "恶魔轮盘", "高张力心理博弈回合游戏", "games/buckshot/", "r2/buckshot/", "buckshot-files", needsGamepad = false, badge = "直启"),
        bgame("mystia", "东方夜雀食堂", "治愈系东方同人居酒屋经营", "games/mystia/", "r2/mystia/", "mystia-files", needsGamepad = true, badge = "直启"),
        bgame("papers", "请出示文件", "经典边境检查官叙事策略", "games/papers/", "r2/papers/", "papers-files", needsGamepad = false, badge = "直启"),
        bgame("papasburgeria", "老爹汉堡店", "经典时间管理模拟经营 · Flash 运行时", "games/flash/?id=papasburgeria", "r2/papasburgeria/", "flash-papasburgeria", needsGamepad = false, badge = "Flash 直启"),
        bgame("mindustry", "像素工厂 Mindustry", "自动化产线与塔防沙盒", "games/mindustry/", "r2/mindustry/", "mindustry-files", needsGamepad = false, badge = "直启"),
        bgame("rustedwarfare", "铁锈战争", "即时战略 RTS 经典触控版", "games/rustedwarfare/", "r2/rustedwarfare/", "rustedwarfare-files", needsGamepad = false, badge = "直启"),
        bgame("ra2", "红色警戒 2", "经典 RTS · x86 虚拟机引擎直启", "games/j86s/?id=ra2", "r2/ra2/", "j86s-ra2", needsGamepad = false, badge = "x86 虚拟机"),
        bgame("th06", "东方红魔乡", "经典弹幕射击 · 虚拟手柄兼容", "games/j86s/?id=th06", "r2/th06/", "j86s-th06", needsGamepad = true, badge = "x86 手柄"),
        bgame("oneshot", "一次机会 OneShot", "打破第四面墙解谜冒险 · 虚拟手柄", "games/oneshot/", "r2/oneshot/", "oneshot-files", needsGamepad = true, badge = "直启"),
        bgame("ddlcp", "心跳文学部 Plus", "经典视觉小说 · 触屏直读", "games/ddlcp/", "r2/ddlcp/", "ddlcp-files", needsGamepad = false, badge = "视觉小说"),
        bgame("needy", "主播女孩重度依赖", "多结局养成文字冒险", "games/needy/", "r2/needy/", "needy-files", needsGamepad = false, badge = "视觉小说"),
        bgame("noexistence", "不/存在的你，和我", "超现实视觉短篇互动作品", "games/noexistence/", "r2/noexistence/", "noexistence-files", needsGamepad = false, badge = "视觉小说"),
        GameItem("cubk_senren", "千恋＊万花", "柚子社和风恋爱视觉小说（KrKr 引擎）", GameCategory.CUBK, url = "https://cubk.cn/games/senren", fallbackUrl = "https://cubk.cn/games/senren", badge = "KrKr", preferLandscape = true),
        GameItem("cubk_sanoba", "魔女的夜宴 FHD", "柚子社高清视觉小说（KrKr 引擎）", GameCategory.CUBK, url = "https://cubk.cn/games/sanoba", fallbackUrl = "https://cubk.cn/games/sanoba", badge = "KrKr", preferLandscape = true),
        GameItem("cubk_library", "B Games 完整目录", "浏览全部 41 款游戏与本地存档管理", GameCategory.CUBK, url = "https://cubk.cn/games/library", fallbackUrl = "https://cubk.cn/games/library", badge = "全部 41 款"),

        // 免登录纯 H5 触屏休闲益智（已剔除一切登录墙与 APP 下载诱导站）
        GameItem("life_restart", "人生重开模拟器", "天赋分配与随机人生轨迹 · 开源免登", GameCategory.CASUAL, url = "https://liuxingbaoyu.github.io/lifeRestart/view/", badge = "文字模拟"),
        GameItem("sandspiel", "沙盒元素 Sandspiel", "指尖落沙、火焰、流体与植物物理沙盒", GameCategory.CASUAL, url = "https://sandspiel.club/", badge = "物理沙盒"),
        GameItem("little_alchemy", "小小炼金术 2", "组合元素创造 700+ 万物的休闲解谜", GameCategory.CASUAL, url = "https://littlealchemy2.com/", badge = "元素合成"),
        GameItem("tatham_puzzles", "40 款经典逻辑谜题", "数独 · 桥梁 · 扫雷 · 迷宫开源极简合集", GameCategory.CASUAL, url = "https://www.chiark.greenend.org.uk/~sgtatham/puzzles/js/", badge = "益智合集"),
        GameItem("wordle", "Wordle 无限猜词", "经典英文单词逻辑推理 · 免登畅玩", GameCategory.CASUAL, url = "https://www.wordleunlimited.com/", badge = "猜词"),
        GameItem("cupcake_2048", "甜点 2048", "纸杯蛋糕视觉主题 2048", GameCategory.CASUAL, url = "https://2048cupcakes.com/", badge = "休闲"),
        GameItem("bubble_shooter", "泡泡龙经典版", "竖屏触控消除泡泡 · 即点即玩", GameCategory.CASUAL, url = "https://www.bubbleshooter.net/", badge = "消除"),
        GameItem("chrome_dino", "经典小恐龙跑酷", "轻触跳跃越障挑战高分", GameCategory.CASUAL, url = "https://chromedino.com/", badge = "跑酷"),

        // 创意互动与怀旧街机（全部免登录、无下载诱导）
        GameItem("mikutap", "Mikutap 初音乐器", "触屏律动与声光交互电子演奏", GameCategory.ARCADE, url = "https://aidn.jp/mikutap/", badge = "声光音游"),
        GameItem("fc_71", "FC 红白机怀旧厅", "魂斗罗 · 超级玛丽 · 坦克大战在线直玩", GameCategory.ARCADE, url = "http://fc.my71.top/", badge = "FC 怀旧"),
        GameItem("bruno_truck", "3D 越野卡车沙盒", "物理驱动 WebGL 开放驾驶探索", GameCategory.ARCADE, url = "https://bruno-simon.com/", badge = "3D 沙盒", preferLandscape = true)
    )
}
