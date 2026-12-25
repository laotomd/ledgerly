import Foundation
import UIKit

struct ApiError: LocalizedError {
    let code: Int
    let message: String
    var errorDescription: String? { message }
}

/// 与安卓版一致：Cookie 会话（sid）+ X-CSRF 头。sid 持久化在 UserDefaults。
final class APIClient {
    static let shared = APIClient()
    static let base = "https://your-server.example.com"
    private let session: URLSession
    private var sid: String? {
        get { UserDefaults.standard.string(forKey: "sid") }
        set { UserDefaults.standard.set(newValue, forKey: "sid") }
    }
    private init() {
        let cfg = URLSessionConfiguration.default
        cfg.timeoutIntervalForRequest = 60
        cfg.httpCookieStorage = nil
        session = URLSession(configuration: cfg)
    }

    private func makeRequest(_ path: String, method: String = "GET") -> URLRequest {
        var r = URLRequest(url: URL(string: Self.base + path)!)
        r.httpMethod = method
        r.setValue("1", forHTTPHeaderField: "X-CSRF")
        if let sid, !sid.isEmpty { r.setValue("sid=\(sid)", forHTTPHeaderField: "Cookie") }
        return r
    }

    private func captureCookie(_ resp: HTTPURLResponse) {
        guard let setCookie = resp.value(forHTTPHeaderField: "Set-Cookie") else { return }
        for part in setCookie.split(separator: ";") {
            let kv = part.trimmingCharacters(in: .whitespaces)
            if kv.hasPrefix("sid=") {
                let v = String(kv.dropFirst(4))
                sid = v.isEmpty ? nil : v
            }
        }
    }

    private func exec(_ req: URLRequest) async throws -> Data {
        let (data, resp) = try await session.data(for: req)
        guard let http = resp as? HTTPURLResponse else { throw ApiError(code: 0, message: "网络错误") }
        captureCookie(http)
        if !(200..<300).contains(http.statusCode) {
            var msg = "请求失败（\(http.statusCode)）"
            if let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
                if let d = obj["detail"] as? String { msg = d }
                else if obj["detail"] != nil { msg = "输入内容不合法" }
            }
            throw ApiError(code: http.statusCode, message: msg)
        }
        return data
    }

    private func postJSON(_ path: String, _ body: [String: Any], method: String = "POST") async throws -> Data {
        var r = makeRequest(path, method: method)
        r.setValue("application/json", forHTTPHeaderField: "Content-Type")
        r.httpBody = try JSONSerialization.data(withJSONObject: body)
        return try await exec(r)
    }

    func login(username: String, password: String) async throws -> User {
        let d = try await postJSON("/api/login", ["username": username, "password": password])
        return try JSONDecoder().decode(User.self, from: d)
    }
    func sendCode(email: String) async throws {
        _ = try await postJSON("/api/auth/send-code", ["email": email])
    }
    func register(email: String, code: String, password: String, displayName: String) async throws -> User {
        let d = try await postJSON("/api/auth/register",
            ["email": email, "code": code, "password": password, "display_name": displayName])
        return try JSONDecoder().decode(User.self, from: d)
    }
    func resetPassword(email: String, code: String, newPassword: String) async throws {
        _ = try await postJSON("/api/auth/reset-password",
            ["email": email, "code": code, "new_password": newPassword])
    }
    func me() async throws -> User {
        try JSONDecoder().decode(User.self, from: try await exec(makeRequest("/api/me")))
    }
    func logout() async {
        _ = try? await exec(makeRequest("/api/logout", method: "POST"))
        sid = nil
    }
    func updateProfile(displayName: String) async throws -> User {
        let d = try await postJSON("/api/profile", ["display_name": displayName])
        return try JSONDecoder().decode(User.self, from: d)
    }
    func changePassword(old: String, new: String) async throws {
        _ = try await postJSON("/api/password", ["old": old, "new": new])
    }
    func users() async throws -> [User] {
        try JSONDecoder().decode([User].self, from: try await exec(makeRequest("/api/users")))
    }
    func records(scope: String) async throws -> [ExpenseRecord] {
        try JSONDecoder().decode([ExpenseRecord].self,
            from: try await exec(makeRequest("/api/records?scope=\(scope)")))
    }
    func appVersion() async throws -> UpdateInfo {
        try JSONDecoder().decode(UpdateInfo.self, from: try await exec(makeRequest("/api/app-version")))
    }

    private func multipart(_ path: String, fields: [(String, String)],
                           files: [(String, String, Data)]) async throws -> Data {
        let boundary = "Ledgerly-\(UUID().uuidString)"
        var body = Data()
        for (k, v) in fields {
            body.append("--\(boundary)\r\nContent-Disposition: form-data; name=\"\(k)\"\r\n\r\n\(v)\r\n".data(using: .utf8)!)
        }
        for (k, filename, data) in files {
            body.append("--\(boundary)\r\nContent-Disposition: form-data; name=\"\(k)\"; filename=\"\(filename)\"\r\nContent-Type: image/jpeg\r\n\r\n".data(using: .utf8)!)
            body.append(data)
            body.append("\r\n".data(using: .utf8)!)
        }
        body.append("--\(boundary)--\r\n".data(using: .utf8)!)
        var r = makeRequest(path, method: "POST")
        r.setValue("multipart/form-data; boundary=\(boundary)", forHTTPHeaderField: "Content-Type")
        r.httpBody = body
        return try await exec(r)
    }

    func uploadAvatar(jpeg: Data) async throws -> User {
        let d = try await multipart("/api/avatar", fields: [], files: [("avatar", "avatar.jpg", jpeg)])
        return try JSONDecoder().decode(User.self, from: d)
    }

    /// images: (full, thumb) JPEG 数据，最多 4 张，字段 image/thumb, image2/thumb2...
    func addRecord(date: String, cat: String, amount: Double, note: String,
                   images: [(Data, Data)]) async throws -> ExpenseRecord {
        var files: [(String, String, Data)] = []
        for (i, pair) in images.prefix(4).enumerated() {
            let suf = i == 0 ? "" : "\(i + 1)"
            files.append(("image\(suf)", "v.jpg", pair.0))
            files.append(("thumb\(suf)", "t.jpg", pair.1))
        }
        let d = try await multipart("/api/records",
            fields: [("date", date), ("cat", cat), ("amount", "\(amount)"), ("note", note)],
            files: files)
        return try JSONDecoder().decode(ExpenseRecord.self, from: d)
    }

    func updateRecord(_ r: ExpenseRecord) async throws {
        _ = try await postJSON("/api/records/\(r.id)",
            ["date": r.date, "cat": r.cat, "amount": r.amount, "note": r.note], method: "PUT")
    }
    func deleteRecord(id: String) async throws {
        _ = try await exec(makeRequest("/api/records/\(id)", method: "DELETE"))
    }
    func image(path: String) async -> UIImage? {
        guard let d = try? await exec(makeRequest(path)) else { return nil }
        return UIImage(data: d)
    }
}

extension UIImage {
    func jpegDataScaled(maxDim: CGFloat, quality: CGFloat) -> Data? {
        let m = max(size.width, size.height)
        var img = self
        if m > maxDim {
            let s = maxDim / m
            let newSize = CGSize(width: size.width * s, height: size.height * s)
            let renderer = UIGraphicsImageRenderer(size: newSize)
            img = renderer.image { _ in draw(in: CGRect(origin: .zero, size: newSize)) }
        }
        return img.jpegData(compressionQuality: quality)
    }
}
