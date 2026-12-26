package org.eang.realm.data.repository

import org.eang.realm.data.model.GameCategory
import org.eang.realm.data.model.GameItem

object YiyouRepository {

    const val ROUTE_GOMOKU = "native://gomoku"
    const val ROUTE_2048 = "native://2048"
    const val ROUTE_MINESWEEPER = "native://minesweeper"
    const val ROUTE_SNAKE = "native://snake"

    val games: List<GameItem> = listOf(
        // 4 款本地原生离线游戏
        GameItem("native_gomoku", "五子棋", "人机攻防 AI 与双人同屏 · 支持悔棋", GameCategory.NATIVE, nativeRoute = ROUTE_GOMOKU, badge = "原生离线"),
        GameItem("native_2048", "2048", "指尖滑动合成 · 撤回与最高分", GameCategory.NATIVE, nativeRoute = ROUTE_2048, badge = "原生离线"),
        GameItem("native_minesweeper", "扫雷", "三档难度 · 安全首击与标旗切换", GameCategory.NATIVE, nativeRoute = ROUTE_MINESWEEPER, badge = "原生离线"),
        GameItem("native_snake", "贪吃蛇", "滑动与方向键双控 · 流畅触屏", GameCategory.NATIVE, nativeRoute = ROUTE_SNAKE, badge = "原生离线"),

        // cubk.cn/games (B Games 沉浸虚拟机专区)
        GameItem("cubk_portal", "B Games 完整游戏库", "cubk.cn 全部 41 款在线虚拟机游戏与存档", GameCategory.CUBK, url = "https://cubk.cn/games/library", badge = "B Games"),
        GameItem("cubk_pvz", "植物大战僵尸", "经典塔防策略原版浏览器运行", GameCategory.CUBK, url = "https://cubk.cn/games/pvz", badge = "B Games", preferLandscape = true),
        GameItem("cubk_slaythespire", "杀戮尖塔", "Roguelike 卡牌构筑神作", GameCategory.CUBK, url = "https://cubk.cn/games/slaythespire", badge = "B Games", preferLandscape = true),
        GameItem("cubk_undertale", "传说之下 Undertale", "经典像素 RPG 剧情名作", GameCategory.CUBK, url = "https://cubk.cn/games/undertale", badge = "B Games", preferLandscape = true),
        GameItem("cubk_deltarune", "三角符文 Deltarune", "Undertale 续作章节合集", GameCategory.CUBK, url = "https://cubk.cn/games/deltarune", badge = "B Games", preferLandscape = true),
        GameItem("cubk_plagueinc", "瘟疫公司：物竞天择", "全球策略模拟经典之作", GameCategory.CUBK, url = "https://cubk.cn/games/plagueinc", badge = "B Games", preferLandscape = true),
        GameItem("cubk_rebel", "反叛公司：局势升级", "高策略区域治理模拟", GameCategory.CUBK, url = "https://cubk.cn/games/rebel", badge = "B Games", preferLandscape = true),
        GameItem("cubk_buckshot", "恶魔轮盘", "高张力心理博弈回合游戏", GameCategory.CUBK, url = "https://cubk.cn/games/buckshot", badge = "B Games", preferLandscape = true),
        GameItem("cubk_mystia", "东方夜雀食堂", "治愈系东方同人居酒屋经营", GameCategory.CUBK, url = "https://cubk.cn/games/mystia", badge = "B Games", preferLandscape = true),
        GameItem("cubk_papers", "请出示文件", "经典边境检查官叙事策略", GameCategory.CUBK, url = "https://cubk.cn/games/papers", badge = "B Games", preferLandscape = true),
        GameItem("cubk_papasburgeria", "老爹汉堡店", "经典时间管理模拟经营", GameCategory.CUBK, url = "https://cubk.cn/games/papasburgeria", badge = "B Games", preferLandscape = true),
        GameItem("cubk_mindustry", "像素工厂 Mindustry", "自动化产线与塔防沙盒", GameCategory.CUBK, url = "https://cubk.cn/games/mindustry", badge = "B Games", preferLandscape = true),
        GameItem("cubk_rustedwarfare", "铁锈战争", "即时战略 RTS 经典手游/端游", GameCategory.CUBK, url = "https://cubk.cn/games/rustedwarfare", badge = "B Games", preferLandscape = true),
        GameItem("cubk_senren", "千恋＊万花", "柚子社和风恋爱视觉小说", GameCategory.CUBK, url = "https://cubk.cn/games/senren", badge = "B Games", preferLandscape = true),
        GameItem("cubk_sanoba", "魔女的夜宴 FHD", "柚子社经典高清视觉小说", GameCategory.CUBK, url = "https://cubk.cn/games/sanoba", badge = "B Games", preferLandscape = true),
        GameItem("cubk_ddlcp", "心跳文学部 Plus", "经典心理悬疑视觉小说", GameCategory.CUBK, url = "https://cubk.cn/games/ddlcp", badge = "B Games", preferLandscape = true),
        GameItem("cubk_needy", "主播女孩重度依赖", "多结局养成文字冒险", GameCategory.CUBK, url = "https://cubk.cn/games/needy", badge = "B Games", preferLandscape = true),
        GameItem("cubk_oneshot", "一次机会 OneShot", "打破第四面墙解谜冒险", GameCategory.CUBK, url = "https://cubk.cn/games/oneshot", badge = "B Games", preferLandscape = true),
        GameItem("cubk_noexistence", "不/存在的你，和我", "超现实视觉短篇互动作品", GameCategory.CUBK, url = "https://cubk.cn/games/noexistence", badge = "B Games", preferLandscape = true),

        // 手机触屏精选休闲益智 H5
        GameItem("life_restart", "人生重开模拟器", "天赋分配与随机人生轨迹", GameCategory.CASUAL, url = "https://liuxingbaoyu.github.io/lifeRestart/view/", badge = "文字模拟"),
        GameItem("little_alchemy", "小小炼金术 2", "组合元素创造万物的休闲解谜", GameCategory.CASUAL, url = "https://littlealchemy2.com/", badge = "元素合成"),
        GameItem("sandspiel", "沙盒元素 Sandspiel", "指尖落沙、火焰与流体物理沙盒", GameCategory.CASUAL, url = "https://sandspiel.club/", badge = "物理沙盒"),
        GameItem("wordle", "Wordle 无限猜词", "经典英文单词逻辑推理", GameCategory.CASUAL, url = "https://www.wordleunlimited.com/", badge = "猜词"),
        GameItem("bubble_shooter", "泡泡龙经典版", "竖屏触控消除泡泡", GameCategory.CASUAL, url = "https://www.bubbleshooter.net/", badge = "消除"),
        GameItem("cupcake_2048", "甜点 2048", "萌系纸杯蛋糕视觉版 2048", GameCategory.CASUAL, url = "https://2048cupcakes.com/", badge = "休闲"),
        GameItem("tatham_puzzles", "40 款逻辑谜题合集", "数独 · 桥梁 · 扫雷 · 迷宫极简合集", GameCategory.CASUAL, url = "https://www.chiark.greenend.org.uk/~sgtatham/puzzles/js/", badge = "益智合集"),
        GameItem("chrome_dino", "经典小恐龙跑酷", "轻触跳跃越障挑战高分", GameCategory.CASUAL, url = "https://chromedino.com/", badge = "跑酷"),

        // 街机与创意互动
        GameItem("mikutap", "Mikutap 初音乐器", "触屏律动与声光交互演奏", GameCategory.ARCADE, url = "https://aidn.jp/mikutap/", badge = "音游"),
        GameItem("fc_71", "71-FC 怀旧游戏机", "魂斗罗 · 超级玛丽 · 坦克大战合集", GameCategory.ARCADE, url = "http://fc.my71.top/", badge = "FC 合集"),
        GameItem("netease_cg", "网易云游戏", "云端即点即玩热门端手游", GameCategory.ARCADE, url = "https://cg.163.com/", badge = "云游戏"),
        GameItem("temple_run_h5", "神庙逃亡 H5", "经典无尽跑酷触屏版", GameCategory.ARCADE, url = "http://play.7724.com/olgames/mdtw/?from=wap", badge = "跑酷"),
        GameItem("bruno_truck", "3D 越野卡车沙盒", "物理驱动 WebGL 驾驶探索", GameCategory.ARCADE, url = "https://bruno-simon.com/", badge = "3D 沙盒", preferLandscape = true),
        GameItem("h5_4399", "4399 怀旧小游戏", "海量经典网页小游戏入口", GameCategory.ARCADE, url = "https://www.4399.com/flash/", badge = "合集")
    )
}
