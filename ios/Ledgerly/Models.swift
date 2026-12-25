import Foundation

struct User: Codable, Identifiable, Equatable {
    let id: Int
    let username: String
    let displayName: String
    let isAdmin: Bool
    let hasAvatar: Bool
    enum CodingKeys: String, CodingKey {
        case id, username
        case displayName = "display_name"
        case isAdmin = "is_admin"
        case hasAvatar = "has_avatar"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int.self, forKey: .id) ?? 0
        username = try c.decodeIfPresent(String.self, forKey: .username) ?? ""
        displayName = try c.decodeIfPresent(String.self, forKey: .displayName) ?? username
        isAdmin = try c.decodeIfPresent(Bool.self, forKey: .isAdmin) ?? false
        hasAvatar = try c.decodeIfPresent(Bool.self, forKey: .hasAvatar) ?? false
    }
}

struct ExpenseRecord: Codable, Identifiable, Equatable {
    let id: String
    let userId: Int
    let userName: String
    var date: String
    var cat: String
    var amount: Double
    var note: String
    let hasImage: Bool
    let imgCount: Int
    enum CodingKeys: String, CodingKey {
        case id, date, cat, amount, note
        case userId = "user_id"
        case userName = "user_name"
        case hasImage = "has_image"
        case imgCount = "img_count"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? UUID().uuidString
        userId = try c.decodeIfPresent(Int.self, forKey: .userId) ?? 0
        userName = try c.decodeIfPresent(String.self, forKey: .userName) ?? ""
        date = try c.decodeIfPresent(String.self, forKey: .date) ?? ""
        cat = try c.decodeIfPresent(String.self, forKey: .cat) ?? "其他"
        amount = try c.decodeIfPresent(Double.self, forKey: .amount) ?? 0
        note = try c.decodeIfPresent(String.self, forKey: .note) ?? ""
        hasImage = try c.decodeIfPresent(Bool.self, forKey: .hasImage) ?? false
        imgCount = try c.decodeIfPresent(Int.self, forKey: .imgCount) ?? (hasImage ? 1 : 0)
    }
}

struct UpdateInfo: Codable {
    let versionCode: Int
    let versionName: String
    let notes: String?
}
