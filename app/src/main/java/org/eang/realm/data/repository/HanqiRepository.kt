package org.eang.realm.data.repository

import org.eang.realm.data.model.HanqiCategory
import org.eang.realm.data.model.HanqiTool

/**
 * Curated zero-login, zero-app-download utility hub.
 * Every web tool here works directly in mobile WebView without forcing account registration or app installs.
 */
object HanqiRepository {

    const val ROUTE_NATIVE_UNIT = "native://unit_converter"
    const val ROUTE_NATIVE_RANDOM = "native://randomizer"
    const val ROUTE_NATIVE_PIXIV = "native://pixiv_dl"

    val builtInTools: List<HanqiTool> = listOf(
        // 识图与图片处理（免登录）
        HanqiTool(
            id = "pixiv_pid",
            title = "Pixiv 作品直达",
            description = "免登输入 PID 直接预览与保存原图",
            url = "",
            category = HanqiCategory.IMAGE,
            nativeRoute = ROUTE_NATIVE_PIXIV
        ),
        HanqiTool(
            id = "trace_moe",
            title = "番剧识图 trace.moe",
            description = "上传截图免登定位番剧名与精确时间点",
            url = "https://trace.moe/",
            category = HanqiCategory.IMAGE
        ),
        HanqiTool(
            id = "saucenao",
            title = "SauceNAO 溯源",
            description = "二次元插画原作者与出处检索",
            url = "https://saucenao.com/",
            category = HanqiCategory.IMAGE
        ),
        HanqiTool(
            id = "ascii2d",
            title = "Ascii2D 识图",
            description = "色合与特征点双引擎二次元识图",
            url = "https://ascii2d.net/",
            category = HanqiCategory.IMAGE
        ),
        HanqiTool(
            id = "tinypng",
            title = "TinyPNG 图片压缩",
            description = "无损感 PNG/JPG/WebP/AVIF 在线瘦身",
            url = "https://tinypng.com/",
            category = HanqiCategory.IMAGE
        ),
        HanqiTool(
            id = "sogou_shitu",
            title = "搜狗识图",
            description = "国内直连以图搜图与相似图片检索",
            url = "https://pic.sogou.com/pic/index.jsp?v=5",
            category = HanqiCategory.IMAGE
        ),

        // 创作与效率（免登录）
        HanqiTool(
            id = "photopea",
            title = "Photopea 在线修图",
            description = "专业图层修图与 PSD/Sketch/Figma 编辑",
            url = "https://www.photopea.com/",
            category = HanqiCategory.CREATIVE
        ),
        HanqiTool(
            id = "cyberchef",
            title = "CyberChef 编解码工坊",
            description = "GCHQ 开源加解密、格式解析与数据管道",
            url = "https://gchq.github.io/CyberChef/",
            category = HanqiCategory.CREATIVE
        ),
        HanqiTool(
            id = "autodraw",
            title = "AutoDraw 随手画板",
            description = "Google AI 辅助手绘联想与矢量简笔画",
            url = "https://www.autodraw.com",
            category = HanqiCategory.CREATIVE
        ),
        HanqiTool(
            id = "vaporwave",
            title = "蒸汽波滤镜生成",
            description = "复古蒸汽波、故障风与像素艺术处理",
            url = "https://lab.magiconch.com/vaporwave/?from=home",
            category = HanqiCategory.CREATIVE
        ),
        HanqiTool(
            id = "charat",
            title = "CHARAT 二次元捏脸",
            description = "免登制作 Q 版与日系动漫头像",
            url = "https://charat.me/en/",
            category = HanqiCategory.CREATIVE
        ),
        HanqiTool(
            id = "quickref",
            title = "QuickRef 速查手册",
            description = "编程、正则、Linux、Git 一页速查卡",
            url = "https://quickref.me/",
            category = HanqiCategory.CREATIVE
        ),

        // 数学与计算（免登录）
        HanqiTool(
            id = "desmos_graph",
            title = "Desmos 函数绘图",
            description = "交互式二维函数图像与滑块参数可视化",
            url = "https://www.desmos.com/calculator?lang=zh-CN",
            category = HanqiCategory.MATH
        ),
        HanqiTool(
            id = "desmos_sci",
            title = "Desmos 科学计算器",
            description = "高精度科学表达式与三角统计运算",
            url = "https://www.desmos.com/scientific?lang=zh-CN",
            category = HanqiCategory.MATH
        ),
        HanqiTool(
            id = "native_unit",
            title = "离线单位换算",
            description = "长度、质量、温度、存储零流量换算",
            url = "",
            category = HanqiCategory.MATH,
            nativeRoute = ROUTE_NATIVE_UNIT
        ),
        HanqiTool(
            id = "numberempire",
            title = "数字帝国",
            description = "免登微积分求导、方程求解与矩阵计算",
            url = "https://zh.numberempire.com/",
            category = HanqiCategory.MATH
        ),
        HanqiTool(
            id = "convertworld",
            title = "全球单位换算",
            description = "ConvertWorld 全品类度量与汇率参考",
            url = "https://www.convertworld.com/zh-hans/",
            category = HanqiCategory.MATH
        ),
        HanqiTool(
            id = "native_random",
            title = "随机数与决策",
            description = "离线区间抽号、抛硬币与随机决策",
            url = "",
            category = HanqiCategory.MATH,
            nativeRoute = ROUTE_NATIVE_RANDOM
        ),

        // 辞典与学习（免登录）
        HanqiTool(
            id = "wantwords",
            title = "清华反向词典",
            description = "输入意思反查精准词语与成语（WantWords）",
            url = "https://wantwords.net/",
            category = HanqiCategory.STUDY
        ),
        HanqiTool(
            id = "zdic",
            title = "汉典",
            description = "权威汉字释义、笔顺、古籍与说文解字",
            url = "https://www.zdic.net/",
            category = HanqiCategory.STUDY
        ),
        HanqiTool(
            id = "caniuse",
            title = "Can I Use",
            description = "Web/CSS/JS 前端特性浏览器兼容性速查",
            url = "https://caniuse.com/",
            category = HanqiCategory.STUDY
        ),
        HanqiTool(
            id = "moegirl",
            title = "萌娘百科",
            description = "ACG 作品、角色与二次元文化百科",
            url = "https://mzh.moegirl.org.cn/Mainpage",
            category = HanqiCategory.STUDY
        )
    )
}
