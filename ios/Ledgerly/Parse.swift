import Foundation

private func regexFirst(_ pattern: String, _ text: String) -> [String]? {
    guard let re = try? NSRegularExpression(pattern: pattern) else { return nil }
    let range = NSRange(text.startIndex..., in: text)
    guard let m = re.firstMatch(in: text, range: range) else { return nil }
    return (0..<m.numberOfRanges).map { i in
        guard let r = Range(m.range(at: i), in: text) else { return "" }
        return String(text[r])
    }
}
private func regexAll(_ pattern: String, _ text: String) -> [[String]] {
    guard let re = try? NSRegularExpression(pattern: pattern) else { return [] }
    let range = NSRange(text.startIndex..., in: text)
    return re.matches(in: text, range: range).map { m in
        (0..<m.numberOfRanges).map { i in
            guard let r = Range(m.range(at: i), in: text) else { return "" }
            return String(text[r])
        }
    }
}
private func regexReplace(_ pattern: String, _ text: String, _ template: String) -> String {
    guard let re = try? NSRegularExpression(pattern: pattern) else { return text }
    return re.stringByReplacingMatches(in: text, range: NSRange(text.startIndex..., in: text), withTemplate: template)
}

private let catKeys: [String: [String]] = [
    "餐饮": ["餐", "饭", "外卖", "美团", "饿了么", "咖啡", "奶茶", "火锅", "烧烤", "早餐", "午餐", "晚餐", "食", "星巴克", "瑞幸", "麦当劳", "肯德基", "聚餐", "请客"],
    "交通": ["打车", "滴滴", "出租", "地铁", "公交", "高铁", "火车", "机票", "航班", "加油", "停车", "高速", "过路", "12306", "携程", "哈啰", "交通", "曹操", "高德"],
    "住宿": ["酒店", "住宿", "宾馆", "民宿", "房费", "入住", "旅馆", "汉庭", "如家", "亚朵"],
    "办公": ["办公", "文具", "打印", "复印", "纸", "耗材", "键盘", "鼠标", "显示器", "快递", "顺丰", "京东", "软件", "会员", "订阅"],
    "通讯": ["话费", "流量", "宽带", "通讯", "充值", "电信", "移动", "联通"],
    "娱乐": ["电影", "KTV", "游戏", "演出", "门票", "娱乐", "团建"],
    "医疗": ["医院", "药", "挂号", "诊", "医疗", "体检"],
    "购物": ["购物", "淘宝", "天猫", "拼多多", "超市", "商场", "礼品", "礼物"],
    "其他": []
]

func parseDate(_ t: String) -> String? {
    if let g = regexFirst(#"(20\d{2})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})"#, t) {
        return String(format: "%@-%02d-%02d", g[1], Int(g[2]) ?? 1, Int(g[3]) ?? 1)
    }
    if let g = regexFirst(#"(\d{1,2})\s*月\s*(\d{1,2})\s*[日号]"#, t) {
        let year = Calendar.current.component(.year, from: Date())
        return String(format: "%d-%02d-%02d", year, Int(g[1]) ?? 1, Int(g[2]) ?? 1)
    }
    let rel: [(String, Int)] = [("大前天", 3), ("前天", 2), ("昨天", 1), ("昨日", 1), ("今天", 0), ("今日", 0)]
    for (k, d) in rel where t.contains(k) {
        let date = Calendar.current.date(byAdding: .day, value: -d, to: Date()) ?? Date()
        let f = DateFormatter(); f.dateFormat = "yyyy-MM-dd"; f.locale = Locale(identifier: "en_US_POSIX")
        return f.string(from: date)
    }
    return nil
}

func parseAmount(_ raw: String) -> Double? {
    // 支付截图常显示负数金额（-96.00 / -¥96 / ¥-96 / -96元），取绝对值报销
    var t = raw
    t = regexReplace(#"[-−–－]\s*[¥￥]\s*(\d)"#, t, "¥$1")
    t = regexReplace(#"[¥￥]\s*[-−–－]\s*(\d)"#, t, "¥$1")
    t = regexReplace(#"[-−–－]\s*(\d+\.\d{2})"#, t, "$1")
    t = regexReplace(#"[-−–－]\s*(\d+(?:\.\d{1,2})?)\s*(元|块)"#, t, "$1$2")
    if let g = regexFirst(#"(?:价税合计|小写)[^\d¥￥]{0,12}[¥￥]?\s*(\d+(?:\.\d{1,2})?)"#, t) {
        return Double(g[1])
    }
    if let g = regexFirst(#"(\d+(?:\.\d{1,2})?)\s*(?:元|块|rmb|RMB)"#, t) {
        return Double(g[1])
    }
    let yens = regexAll(#"[¥￥]\s*(\d+(?:\.\d{1,2})?)"#, t).compactMap { Double($0[1]) }
    if let m = yens.max() { return m }
    if let g = regexFirst(#"(?:实付|实付款|合计|总计|支付金额|订单金额|金额|付款|应付|共计|消费)[^\d\-]{0,8}(\d+(?:\.\d{1,2})?)"#, t) {
        return Double(g[1])
    }
    let nums = regexAll(#"(?<![\d.\-:])(\d{1,6}\.\d{2})(?![\d])"#, t).compactMap { Double($0[1]) }
    return nums.max()
}

func parseCat(_ t: String) -> String {
    var best = "其他"; var sc = 0
    for c in catNames {
        let s = (catKeys[c] ?? []).filter { t.lowercased().contains($0.lowercased()) }.count
        if s > sc { sc = s; best = c }
    }
    return best
}

/// 高德导航截图：左下角选中路线公里数，1 元/公里
func parseKm(_ t: String) -> Double? {
    guard t.contains("公里") else { return nil }
    guard regexFirst("开始导航|高德|预计|元起|分钟|小时", t) != nil else { return nil }
    guard let g = regexFirst(#"(\d+(?:\.\d+)?)\s*公里"#, t) else { return nil }
    return Double(g[1])
}

func parseDescAmount(_ desc: String) -> Double? {
    if let a = parseAmount(desc) { return a }
    if let g = regexFirst(#"(\d+(?:\.\d{1,2})?)\s*$"#, desc) { return Double(g[1]) }
    return nil
}

struct Parsed { let date: String; let amount: Double; let cat: String; let note: String }

func trimNum(_ v: Double) -> String {
    v == v.rounded() ? String(Int(v)) : String(v)
}

/// 与安卓/网页一致：同批截图合并一行求和；描述金额为准（来回只算一次）；导航公里×1元
func parseBatch(desc: String, texts: [String]) -> Parsed {
    let firstText = texts.first ?? ""
    var date = parseDate(desc) ?? parseDate(firstText) ?? todayStr()
    var cat = parseCat(desc) != "其他" ? parseCat(desc) : parseCat(firstText)
    var amount = parseDescAmount(desc) ?? parseKm(firstText) ?? parseAmount(firstText) ?? 0
    var navKm: [Double]? = nil
    if texts.count > 1 && parseDescAmount(desc) == nil {
        let kms = texts.map { parseKm($0) }
        if kms.allSatisfy({ $0 != nil }) {
            navKm = kms.compactMap { $0 }
            amount = (navKm!.reduce(0, +) * 100).rounded() / 100
            cat = "交通"
        } else {
            amount = (texts.reduce(0) { $0 + (parseKm($1) ?? parseAmount($1) ?? 0) } * 100).rounded() / 100
        }
        date = parseDate(desc) ?? parseDate(firstText) ?? date
        if parseCat(desc) == "其他" { cat = parseCat(firstText) }
        if navKm != nil { cat = "交通" }
    }
    let note: String
    if !desc.isEmpty {
        note = desc
    } else if let navKm {
        note = "里程报销 \(navKm.map(trimNum).joined(separator: "+"))=\(trimNum(amount))公里"
    } else {
        note = String(firstText.split(separator: "\n").first { $0.trimmingCharacters(in: .whitespaces).count > 3 }?
            .trimmingCharacters(in: .whitespaces).prefix(30) ?? "")
    }
    return Parsed(date: date, amount: amount, cat: cat, note: note)
}
