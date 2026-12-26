package org.eang.realm.data.repository

import org.eang.realm.data.model.HanqiCategory
import org.eang.realm.data.model.HanqiTool

object HanqiRepository {

    const val ROUTE_NATIVE_UNIT = "native://unit_converter"
    const val ROUTE_NATIVE_RANDOM = "native://randomizer"
    const val ROUTE_NATIVE_PIXIV = "native://pixiv_dl"

    val builtInTools: List<HanqiTool> = listOf(
        // 图片
        HanqiTool(
            id = "pixiv_pid",
            title = "Pixiv 作品直达",
            description = "输入作品 PID 预览与保存原图",
            url = "",
            category = HanqiCategory.IMAGE,
            nativeRoute = ROUTE_NATIVE_PIXIV
        ),
        HanqiTool(
            id = "baidu_shitu",
            title = "百度识图",
            description = "以图搜图与相似图片检索",
            url = "https://image.baidu.com/?fr=shitu",
            category = HanqiCategory.IMAGE
        ),
        HanqiTool(
            id = "sogou_shitu",
            title = "搜狗识图",
            description = "高清图源与相似画面查找",
            url = "https://pic.sogou.com/pic/index.jsp?v=5",
            category = HanqiCategory.IMAGE
        ),
        HanqiTool(
            id = "trace_moe",
            title = "番剧识图",
            description = "截图识别番剧名称与时间点",
            url = "https://trace.moe/",
            category = HanqiCategory.IMAGE
        ),
        HanqiTool(
            id = "saucenao",
            title = "SauceNAO",
            description = "二次元插画原作者溯源",
            url = "https://saucenao.com/",
            category = HanqiCategory.IMAGE
        ),
        HanqiTool(
            id = "pixivic",
            title = "Pixivic 导航",
            description = "二次元插画排行与搜索",
            url = "https://m.pixivic.com",
            category = HanqiCategory.IMAGE
        ),
        // 创作
        HanqiTool(
            id = "autodraw",
            title = "随手涂鸦",
            description = "AI 辅助手绘联想画板",
            url = "https://www.autodraw.com",
            category = HanqiCategory.CREATIVE
        ),
        HanqiTool(
            id = "vaporwave",
            title = "蒸汽波生成",
            description = "复古蒸汽波滤镜与故障风",
            url = "https://lab.magiconch.com/vaporwave/?from=home",
            category = HanqiCategory.CREATIVE
        ),
        HanqiTool(
            id = "wanxiang",
            title = "通义万相",
            description = "AI 文生图与创意绘画",
            url = "https://tongyi.aliyun.com/wanxiang/",
            category = HanqiCategory.CREATIVE
        ),
        HanqiTool(
            id = "charat",
            title = "二次元捏脸",
            description = "CHARAT 动漫角色头像制作",
            url = "https://charat.me/en/",
            category = HanqiCategory.CREATIVE
        ),
        HanqiTool(
            id = "photopea",
            title = "Photopea",
            description = "在线专业图层修图与 PSD 编辑",
            url = "https://www.photopea.com/",
            category = HanqiCategory.CREATIVE
        ),
        HanqiTool(
            id = "excalidraw",
            title = "Excalidraw",
            description = "手绘风格流程图与草图白板",
            url = "https://excalidraw.com/",
            category = HanqiCategory.CREATIVE
        ),
        // 数学
        HanqiTool(
            id = "desmos",
            title = "科学计算器",
            description = "Desmos 科学运算与函数表达式",
            url = "https://www.desmos.com/scientific?lang=zh-CN",
            category = HanqiCategory.MATH
        ),
        HanqiTool(
            id = "native_unit",
            title = "单位换算",
            description = "长度、质量、温度、存储离线换算",
            url = "",
            category = HanqiCategory.MATH,
            nativeRoute = ROUTE_NATIVE_UNIT
        ),
        HanqiTool(
            id = "convertworld",
            title = "全球单位换算",
            description = "ConvertWorld 在线全品类换算",
            url = "https://www.convertworld.com/zh-hans/",
            category = HanqiCategory.MATH
        ),
        HanqiTool(
            id = "numberempire",
            title = "数字帝国",
            description = "微积分、方程求解与矩阵计算",
            url = "https://zh.numberempire.com/",
            category = HanqiCategory.MATH
        ),
        HanqiTool(
            id = "native_random",
            title = "随机数与决策",
            description = "区间抽号、抛硬币与随机选择",
            url = "",
            category = HanqiCategory.MATH,
            nativeRoute = ROUTE_NATIVE_RANDOM
        ),
        HanqiTool(
            id = "rand91",
            title = "算法随机数",
            description = "91Maths 在线随机序列生成",
            url = "https://rand2.91maths.com/",
            category = HanqiCategory.MATH
        ),
        HanqiTool(
            id = "wolfram",
            title = "WolframAlpha",
            description = "符号计算与科学知识引擎",
            url = "https://www.wolframalpha.com/",
            category = HanqiCategory.MATH
        ),
        // 学习
        HanqiTool(
            id = "wantwords",
            title = "反向词典",
            description = "根据意思查词语（WantWords）",
            url = "https://wantwords.net/",
            category = HanqiCategory.STUDY
        ),
        HanqiTool(
            id = "kuaidui",
            title = "快对作业",
            description = "学科题库与教辅参考",
            url = "https://www.kuaiduizuoye.com/",
            category = HanqiCategory.STUDY
        ),
        HanqiTool(
            id = "zdic",
            title = "汉典",
            description = "汉字释义、诗词典故与说文解字",
            url = "https://www.zdic.net/",
            category = HanqiCategory.STUDY
        ),
        HanqiTool(
            id = "baidu_fanyi",
            title = "百度翻译",
            description = "多语种即时文本与词典翻译",
            url = "https://fanyi.baidu.com/",
            category = HanqiCategory.STUDY
        ),
        HanqiTool(
            id = "moegirl",
            title = "萌娘百科",
            description = "ACG 文化、作品与角色百科",
            url = "https://mzh.moegirl.org.cn/Mainpage",
            category = HanqiCategory.STUDY
        )
    )
}
