import SwiftUI
import UIKit
import Combine

let termsText = """
Ledgerly 报销可视化用户协议

1. 本服务用于记录、统计和导出个人或团队的报销凭证与金额。您应确保录入内容真实、合法，并对自己账号下的全部操作负责。
2. 请妥善保管账号与密码；因您保管不当造成的损失由您自行承担。发现账号异常时请及时修改密码并联系管理员。
3. 您上传的截图、发票等凭证仅用于报销记录展示与导出，未经您同意不会用于其他用途。
4. 不得利用本服务从事违法违规活动，不得干扰服务正常运行或尝试未授权访问他人数据。
5. 服务可能因维护、升级等原因暂时中断，我们会尽量提前通知。因不可抗力造成的数据损失，我们将在合理范围内协助恢复。
6. 继续使用本服务即表示您同意本协议。协议如有更新，将在应用内提示。
"""

let privacyText = """
Ledgerly 报销可视化隐私政策

1. 我们收集的信息：注册邮箱、显示名、您录入的报销记录（日期、类别、金额、说明）及上传的凭证图片。
2. 使用目的：账号登录与安全验证、报销统计展示、文件导出，以及必要的服务维护。
3. 验证码邮件通过邮件服务商 Resend 发送，仅用于注册与找回密码验证。
4. 我们不会出售您的个人信息。除提供服务所必需（如邮件发送）外，不会向第三方共享您的数据。
5. 数据存储于服务提供方服务器，并采取访问控制与备份措施。您可以联系管理员导出或删除您的账号数据。
6. 如对隐私有疑问，请联系管理员。继续使用即表示您同意本政策。
"""

enum AuthPage { case login, register, forgot }

struct AuthView: View {
    var onLogin: (User) -> Void
    @State private var page: AuthPage = .login
    var body: some View {
        ZStack {
            Theme.bg.ignoresSafeArea()
            Group {
                switch page {
                case .login:
                    LoginView(onLogin: onLogin,
                              goRegister: { withAnimation(.easeInOut(duration: 0.35)) { page = .register } },
                              goForgot: { withAnimation(.easeInOut(duration: 0.35)) { page = .forgot } })
                case .register:
                    RegisterView(onLogin: onLogin,
                                 goBack: { withAnimation(.easeInOut(duration: 0.35)) { page = .login } })
                case .forgot:
                    ForgotView(goBack: { withAnimation(.easeInOut(duration: 0.35)) { page = .login } })
                }
            }
            .transition(.scale(scale: 0.94).combined(with: .opacity))
        }
    }
}

struct AuthHeader: View {
    let title: String
    var body: some View {
        VStack(spacing: 20) {
            ZStack {
                Circle().fill(Color.white).frame(width: 104, height: 104)
                    .shadow(color: .black.opacity(0.08), radius: 12, y: 4)
                Image("Logo").resizable().scaledToFit().frame(width: 64, height: 64)
                    .clipShape(RoundedRectangle(cornerRadius: 18))
            }
            Text(title).font(.system(size: 25, weight: .semibold, design: .serif)).tracking(1).foregroundColor(Theme.ink)
        }
    }
}

struct PillField: View {
    @Binding var text: String
    let placeholder: String
    let icon: String
    var isPassword = false
    var keyboard: UIKeyboardType = .default
    @State private var visible = false
    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: icon).foregroundColor(Theme.muted)
            Group {
                if isPassword && !visible {
                    SecureField(placeholder, text: $text)
                } else {
                    TextField(placeholder, text: $text)
                        .keyboardType(keyboard)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                }
            }
            .foregroundColor(Theme.ink)
            if isPassword {
                Button { visible.toggle() } label: {
                    Image(systemName: visible ? "eye" : "eye.slash").foregroundColor(Theme.muted)
                }
            }
        }
        .padding(.horizontal, 18)
        .frame(height: 56)
        .background(Color.white)
        .clipShape(Capsule())
    }
}

struct PrimaryButton: View {
    let text: String
    var busy = false
    var enabled = true
    var action: () -> Void
    @State private var pressed = false
    var body: some View {
        Button {
            let gen = UIImpactFeedbackGenerator(style: .light); gen.impactOccurred()
            action()
        } label: {
            HStack(spacing: 8) {
                if busy { ProgressView().tint(.white) }
                Text(busy ? "处理中…" : text).font(.system(size: 17, weight: .bold))
            }
            .frame(maxWidth: .infinity).frame(height: 54)
            .background(Theme.accent.opacity(enabled && !busy ? 1 : 0.45))
            .foregroundColor(.white)
            .clipShape(Capsule())
            .scaleEffect(pressed ? 0.96 : 1)
        }
        .disabled(!enabled || busy)
        .simultaneousGesture(DragGesture(minimumDistance: 0)
            .onChanged { _ in withAnimation(.easeOut(duration: 0.12)) { pressed = true } }
            .onEnded { _ in withAnimation(.easeOut(duration: 0.12)) { pressed = false } })
    }
}

struct AgreementRow: View {
    @Binding var agreed: Bool
    @State private var sheet: String? = nil
    var body: some View {
        HStack(spacing: 2) {
            Button { agreed.toggle() } label: {
                Image(systemName: agreed ? "checkmark.circle.fill" : "circle")
                    .foregroundColor(agreed ? Theme.accent : Theme.muted)
                    .font(.system(size: 18))
            }
            Text("阅读并同意").foregroundColor(Theme.muted).font(.system(size: 13))
            Button("《用户协议》") { sheet = termsText }
                .foregroundColor(Theme.accent).font(.system(size: 13))
            Text("和").foregroundColor(Theme.muted).font(.system(size: 13))
            Button("《隐私政策》") { sheet = privacyText }
                .foregroundColor(Theme.accent).font(.system(size: 13))
        }
        .sheet(item: Binding(get: { sheet.map { IdentifiableText(text: $0) } },
                             set: { sheet = $0?.text })) { item in
            VStack(alignment: .leading, spacing: 12) {
                ScrollView { Text(item.text).font(.system(size: 14)).foregroundColor(Theme.ink) }
                PrimaryButton(text: "知道了") { sheet = nil }
            }
            .padding(20).background(Theme.bg)
        }
    }
}

struct IdentifiableText: Identifiable { let text: String; var id: String { String(text.prefix(20)) } }

struct LoginView: View {
    var onLogin: (User) -> Void
    var goRegister: () -> Void
    var goForgot: () -> Void
    @State private var username = ""
    @State private var password = ""
    @State private var agreed = false
    @State private var busy = false
    @State private var errorMsg: String? = nil
    @State private var shake: CGFloat = 0

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                Spacer(minLength: 60)
                AuthHeader(title: "欢迎使用 Ledgerly")
                Spacer(minLength: 12)
                PillField(text: $username, placeholder: "请输入账号或邮箱", icon: "person")
                ZStack(alignment: .trailing) {
                    PillField(text: $password, placeholder: "请输入密码", icon: "lock", isPassword: true)
                    Button("忘记？") { goForgot() }
                        .font(.system(size: 14)).foregroundColor(Theme.muted)
                        .padding(.trailing, 52)
                }
                if let errorMsg {
                    Text(errorMsg).foregroundColor(.red).font(.system(size: 14))
                }
                PrimaryButton(text: "登录", busy: busy,
                              enabled: !username.isEmpty && !password.isEmpty) { login() }
                    .offset(x: shake)
                Button("注册账号") { goRegister() }
                    .foregroundColor(Theme.muted).font(.system(size: 15))
                    .padding(.top, 4)
                Spacer(minLength: 40)
                AgreementRow(agreed: $agreed)
            }
            .padding(.horizontal, 28)
        }
    }

    private func login() {
        guard agreed else { errorMsg = "请先阅读并同意《用户协议》和《隐私政策》"; doShake(); return }
        busy = true; errorMsg = nil
        Task {
            do {
                let user = try await APIClient.shared.login(username: username.trimmingCharacters(in: .whitespaces),
                                                            password: password)
                UINotificationFeedbackGenerator().notificationOccurred(.success)
                await MainActor.run { busy = false; onLogin(user) }
            } catch {
                UINotificationFeedbackGenerator().notificationOccurred(.error)
                await MainActor.run { busy = false; errorMsg = error.localizedDescription; doShake() }
            }
        }
    }
    private func doShake() {
        withAnimation(.default.repeatCount(3, autoreverses: true).speed(6)) { shake = 8 }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { shake = 0 }
    }
}

struct CodeField: View {
    @Binding var code: String
    var email: String
    @State private var countdown = 0
    @State private var sending = false
    @State private var errorMsg: String? = nil
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 10) {
                PillField(text: $code, placeholder: "邮箱验证码", icon: "number", keyboard: .numberPad)
                Button(countdown > 0 ? "\(countdown)s" : "获取验证码") { send() }
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(.white)
                    .padding(.horizontal, 14).frame(height: 56)
                    .background(Theme.accent.opacity(countdown > 0 || sending ? 0.45 : 1))
                    .clipShape(Capsule())
                    .disabled(countdown > 0 || sending)
            }
            if let errorMsg { Text(errorMsg).foregroundColor(.red).font(.system(size: 13)) }
        }
        .onReceive(Timer.publish(every: 1, on: .main, in: .common).autoconnect()) { _ in
            if countdown > 0 { countdown -= 1 }
        }
    }
    private func send() {
        let e = email.trimmingCharacters(in: .whitespaces)
        guard e.contains("@") else { errorMsg = "请先填写正确的邮箱"; return }
        sending = true; errorMsg = nil
        Task {
            do {
                try await APIClient.shared.sendCode(email: e)
                await MainActor.run { sending = false; countdown = 60 }
            } catch {
                await MainActor.run { sending = false; errorMsg = error.localizedDescription }
            }
        }
    }
}

struct RegisterView: View {
    var onLogin: (User) -> Void
    var goBack: () -> Void
    @State private var email = ""
    @State private var code = ""
    @State private var displayName = ""
    @State private var password = ""
    @State private var confirm = ""
    @State private var agreed = false
    @State private var busy = false
    @State private var errorMsg: String? = nil

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                Spacer(minLength: 40)
                AuthHeader(title: "注册 Ledgerly")
                Spacer(minLength: 8)
                PillField(text: $email, placeholder: "请输入邮箱", icon: "envelope", keyboard: .emailAddress)
                CodeField(code: $code, email: email)
                PillField(text: $displayName, placeholder: "显示名（可选）", icon: "person")
                PillField(text: $password, placeholder: "设置密码（至少 8 位）", icon: "lock", isPassword: true)
                PillField(text: $confirm, placeholder: "确认密码", icon: "lock", isPassword: true)
                if let errorMsg { Text(errorMsg).foregroundColor(.red).font(.system(size: 14)) }
                PrimaryButton(text: "注册", busy: busy,
                              enabled: !email.isEmpty && !code.isEmpty && !password.isEmpty) { register() }
                Button("已有账号，去登录") { goBack() }
                    .foregroundColor(Theme.muted).font(.system(size: 15))
                Spacer(minLength: 24)
                AgreementRow(agreed: $agreed)
            }
            .padding(.horizontal, 28)
        }
    }
    private func register() {
        guard agreed else { errorMsg = "请先阅读并同意《用户协议》和《隐私政策》"; return }
        guard password.count >= 8 else { errorMsg = "密码至少 8 位"; return }
        guard password == confirm else { errorMsg = "两次密码不一致"; return }
        busy = true; errorMsg = nil
        Task {
            do {
                let user = try await APIClient.shared.register(
                    email: email.trimmingCharacters(in: .whitespaces), code: code,
                    password: password, displayName: displayName)
                await MainActor.run { busy = false; onLogin(user) }
            } catch {
                await MainActor.run { busy = false; errorMsg = error.localizedDescription }
            }
        }
    }
}

struct ForgotView: View {
    var goBack: () -> Void
    @State private var email = ""
    @State private var code = ""
    @State private var newPassword = ""
    @State private var confirm = ""
    @State private var busy = false
    @State private var errorMsg: String? = nil
    @State private var done = false

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                Spacer(minLength: 40)
                AuthHeader(title: "找回密码")
                Spacer(minLength: 8)
                PillField(text: $email, placeholder: "请输入注册邮箱", icon: "envelope", keyboard: .emailAddress)
                CodeField(code: $code, email: email)
                PillField(text: $newPassword, placeholder: "新密码（至少 8 位）", icon: "lock", isPassword: true)
                PillField(text: $confirm, placeholder: "确认新密码", icon: "lock", isPassword: true)
                if let errorMsg { Text(errorMsg).foregroundColor(.red).font(.system(size: 14)) }
                if done { Text("密码已重置，请重新登录").foregroundColor(.green).font(.system(size: 14)) }
                PrimaryButton(text: "重置密码", busy: busy,
                              enabled: !email.isEmpty && !code.isEmpty && !newPassword.isEmpty) { reset() }
                Button("返回登录") { goBack() }
                    .foregroundColor(Theme.muted).font(.system(size: 15))
            }
            .padding(.horizontal, 28)
        }
    }
    private func reset() {
        guard newPassword.count >= 8 else { errorMsg = "密码至少 8 位"; return }
        guard newPassword == confirm else { errorMsg = "两次密码不一致"; return }
        busy = true; errorMsg = nil
        Task {
            do {
                try await APIClient.shared.resetPassword(
                    email: email.trimmingCharacters(in: .whitespaces), code: code, newPassword: newPassword)
                await MainActor.run { busy = false; done = true }
                try? await Task.sleep(nanoseconds: 800_000_000)
                await MainActor.run { goBack() }
            } catch {
                await MainActor.run { busy = false; errorMsg = error.localizedDescription }
            }
        }
    }
}
