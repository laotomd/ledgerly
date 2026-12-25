import SwiftUI

enum Theme {
    static let bg = Color(red: 0xF4 / 255, green: 0xF1 / 255, blue: 0xEA / 255)
    static let ink = Color(red: 0x26 / 255, green: 0x26 / 255, blue: 0x24 / 255)
    static let muted = Color(red: 0x7B / 255, green: 0x7A / 255, blue: 0x73 / 255)
    static let accent = Color(red: 0xD9 / 255, green: 0x77 / 255, blue: 0x57 / 255)
}

let catNames = ["餐饮", "交通", "住宿", "办公", "通讯", "娱乐", "医疗", "购物", "其他"]
let catColors: [String: Color] = [
    "餐饮": Color(red: 0xD9 / 255, green: 0x77 / 255, blue: 0x57 / 255),
    "交通": Color(red: 0x6A / 255, green: 0x9B / 255, blue: 0xCC / 255),
    "住宿": Color(red: 0x9B / 255, green: 0x87 / 255, blue: 0xC7 / 255),
    "办公": Color(red: 0x78 / 255, green: 0x8C / 255, blue: 0x5D / 255),
    "通讯": Color(red: 0xD4 / 255, green: 0xA8 / 255, blue: 0x43 / 255),
    "娱乐": Color(red: 0xC9 / 255, green: 0x7A / 255, blue: 0x9A / 255),
    "医疗": Color(red: 0xB8 / 255, green: 0x5C / 255, blue: 0x5C / 255),
    "购物": Color(red: 0x8A / 255, green: 0x99 / 255, blue: 0xA8 / 255),
    "其他": Color(red: 0xB1 / 255, green: 0xAD / 255, blue: 0xA1 / 255)
]

func fmtMoney(_ v: Double) -> String { String(format: "¥%.2f", v) }
func todayStr() -> String {
    let f = DateFormatter(); f.dateFormat = "yyyy-MM-dd"; f.locale = Locale(identifier: "en_US_POSIX")
    return f.string(from: Date())
}
