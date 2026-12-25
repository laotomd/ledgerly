package com.laotom.ledgerly

import androidx.compose.ui.graphics.Color
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.round

val CAT_NAMES = listOf("餐饮", "交通", "住宿", "办公", "通讯", "娱乐", "医疗", "购物", "其他")
val CAT_COLORS = mapOf(
    "餐饮" to Color(0xFFD97757), "交通" to Color(0xFF6A9BCC), "住宿" to Color(0xFF9B87C7),
    "办公" to Color(0xFF788C5D), "通讯" to Color(0xFFD4A843), "娱乐" to Color(0xFFC97A9A),
    "医疗" to Color(0xFFB85C5C), "购物" to Color(0xFF8A99A8), "其他" to Color(0xFFB1ADA1)
)
private val CAT_KEYS = mapOf(
    "餐饮" to listOf("餐", "饭", "外卖", "美团", "饿了么", "咖啡", "奶茶", "火锅", "烧烤", "早餐", "午餐", "晚餐", "食", "星巴克", "瑞幸", "麦当劳", "肯德基", "聚餐", "请客"),
    "交通" to listOf("打车", "滴滴", "出租", "地铁", "公交", "高铁", "火车", "机票", "航班", "加油", "停车", "高速", "过路", "12306", "携程", "哈啰", "交通", "曹操", "高德"),
    "住宿" to listOf("酒店", "住宿", "宾馆", "民宿", "房费", "入住", "旅馆", "汉庭", "如家", "亚朵"),
    "办公" to listOf("办公", "文具", "打印", "复印", "纸", "耗材", "键盘", "鼠标", "显示器", "快递", "顺丰", "京东", "软件", "会员", "订阅"),
    "通讯" to listOf("话费", "流量", "宽带", "通讯", "充值", "电信", "移动", "联通"),
    "娱乐" to listOf("电影", "KTV", "游戏", "演出", "门票", "娱乐", "团建"),
    "医疗" to listOf("医院", "药", "挂号", "诊", "医疗", "体检"),
    "购物" to listOf("购物", "淘宝", "天猫", "拼多多", "超市", "商场", "礼品", "礼物"),
    "其他" to emptyList()
)

fun fmtMoney(v: Double): String = "¥" + String.format("%.2f", v)
fun todayStr(): String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

fun parseDate(t: String): String? {
    Regex("""(20\d{2})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})""").find(t)?.let {
        return "%s-%02d-%02d".format(it.groupValues[1], it.groupValues[2].toInt(), it.groupValues[3].toInt())
    }
    Regex("""(\d{1,2})\s*月\s*(\d{1,2})\s*[日号]""").find(t)?.let {
        return "%d-%02d-%02d".format(LocalDate.now().year, it.groupValues[1].toInt(), it.groupValues[2].toInt())
    }
    val rel = listOf("大前天" to 3L, "前天" to 2L, "昨天" to 1L, "昨日" to 1L, "今天" to 0L, "今日" to 0L)
    for ((k, d) in rel) if (t.contains(k))
        return LocalDate.now().minusDays(d).format(DateTimeFormatter.ISO_LOCAL_DATE)
    return null
}

fun parseAmount(raw: String): Double? {
    // 支付截图常显示负数金额（-96.00 / -¥96 / ¥-96 / -96元），取绝对值报销
    var t = raw
    t = Regex("""[-−–－]\s*[¥￥]\s*(\d)""").replace(t, "¥$1")
    t = Regex("""[¥￥]\s*[-−–－]\s*(\d)""").replace(t, "¥$1")
    t = Regex("""[-−–－]\s*(\d+\.\d{2})""").replace(t, "$1")
    t = Regex("""[-−–－]\s*(\d+(?:\.\d{1,2})?)\s*(元|块)""").replace(t, "$1$2")
    Regex("""(?:价税合计|小写)[^\d¥￥]{0,12}[¥￥]?\s*(\d+(?:\.\d{1,2})?)""").find(t)
        ?.let { return it.groupValues[1].toDouble() }
    Regex("""(\d+(?:\.\d{1,2})?)\s*(?:元|块|rmb|RMB)""").find(t)
        ?.let { return it.groupValues[1].toDouble() }
    val yens = Regex("""[¥￥]\s*(\d+(?:\.\d{1,2})?)""").findAll(t)
        .map { it.groupValues[1].toDouble() }.toList()
    if (yens.isNotEmpty()) return yens.max()
    Regex("""(?:实付|实付款|合计|总计|支付金额|订单金额|金额|付款|应付|共计|消费)[^\d\-]{0,8}(\d+(?:\.\d{1,2})?)""")
        .find(t)?.let { return it.groupValues[1].toDouble() }
    val nums = Regex("""(?<![\d.\-:])(\d{1,6}\.\d{2})(?![\d])""").findAll(t)
        .map { it.groupValues[1].toDouble() }.toList()
    return nums.maxOrNull()
}

fun parseCat(t: String): String {
    var best = "其他"; var sc = 0
    for (c in CAT_NAMES) {
        val s = CAT_KEYS[c]!!.count { t.lowercase().contains(it.lowercase()) }
        if (s > sc) { sc = s; best = c }
    }
    return best
}

fun parseKm(t: String): Double? {
    if (!t.contains("公里")) return null
    if (!Regex("开始导航|高德|预计|元起|分钟|小时").containsMatchIn(t)) return null
    return Regex("""(\d+(?:\.\d+)?)\s*公里""").find(t)?.groupValues?.get(1)?.toDouble()
}

fun parseDescAmount(desc: String): Double? {
    parseAmount(desc)?.let { return it }
    return Regex("""(\d+(?:\.\d{1,2})?)\s*$""").find(desc)?.groupValues?.get(1)?.toDouble()
}

data class Parsed(val date: String, val amount: Double, val cat: String, val note: String)

/** 与网页版 addEntry 完全一致的规则：同批截图合并一行求和；描述金额为准；导航公里×1元；来回只算一次（描述金额） */
fun parseBatch(desc: String, texts: List<String>): Parsed {
    val firstText = texts.firstOrNull() ?: ""
    var date = parseDate(desc) ?: parseDate(firstText) ?: todayStr()
    var cat = parseCat(desc).takeIf { it != "其他" } ?: parseCat(firstText)
    var amount = parseDescAmount(desc) ?: parseKm(firstText) ?: parseAmount(firstText) ?: 0.0
    var navKm: List<Double>? = null
    if (texts.size > 1 && parseDescAmount(desc) == null) {
        val kms = texts.map { parseKm(it) }
        if (kms.all { it != null }) {
            navKm = kms.filterNotNull()
            amount = round(navKm.sum() * 100) / 100
            cat = "交通"
        } else {
            amount = round(texts.sumOf { parseKm(it) ?: parseAmount(it) ?: 0.0 } * 100) / 100
        }
        date = parseDate(desc) ?: parseDate(firstText) ?: date
        if (parseCat(desc) == "其他") cat = parseCat(firstText)
        if (navKm != null) cat = "交通"
    }
    val note = when {
        desc.isNotEmpty() -> desc
        navKm != null -> "里程报销 ${navKm.joinToString("+") { trimNum(it) }}=${trimNum(amount)}公里"
        else -> firstText.lines().firstOrNull { it.trim().length > 3 }?.trim()?.take(30) ?: ""
    }
    return Parsed(date, amount, cat, note)
}

fun trimNum(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
