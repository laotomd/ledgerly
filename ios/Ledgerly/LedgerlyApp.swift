import SwiftUI
import UIKit

@main
struct LedgerlyApp: App {
    var body: some Scene {
        WindowGroup {
            RootView()
        }
    }
}

struct RootView: View {
    @State private var me: User? = nil
    @State private var showSplash = true
    @State private var checked = false

    var body: some View {
        ZStack {
            if let me {
                HomeView(me: me, onLogout: {
                    withAnimation(.easeInOut(duration: 0.4)) { self.me = nil }
                })
                .transition(.scale(scale: 0.94).combined(with: .opacity))
            } else if checked {
                AuthView(onLogin: { user in
                    withAnimation(.easeInOut(duration: 0.4)) { me = user }
                })
                .transition(.scale(scale: 0.94).combined(with: .opacity))
            }
            if showSplash {
                SplashView()
                    .transition(.opacity)
                    .zIndex(1)
            }
        }
        .task {
            let start = Date()
            if let user = try? await APIClient.shared.me() {
                me = user
            }
            checked = true
            let elapsed = Date().timeIntervalSince(start)
            if elapsed < 0.9 {
                try? await Task.sleep(nanoseconds: UInt64((0.9 - elapsed) * 1_000_000_000))
            }
            withAnimation(.easeOut(duration: 0.45)) { showSplash = false }
        }
    }
}

struct SplashView: View {
    @State private var scale: CGFloat = 0.85
    @State private var opacity: Double = 0
    var body: some View {
        ZStack {
            Theme.accent.ignoresSafeArea()
            VStack(spacing: 18) {
                Image("LogoWhite").resizable().scaledToFit()
                    .frame(width: 96, height: 96)
                Text("Ledgerly")
                    .font(.system(size: 38, weight: .semibold, design: .serif))
                    .tracking(1.5)
                    .foregroundColor(.white)
                Rectangle().fill(Color.white.opacity(0.55))
                    .frame(width: 30, height: 1)
                Text("报销可视化")
                    .font(.system(size: 15, weight: .light, design: .serif))
                    .tracking(10)
                    .offset(x: 5)
                    .foregroundColor(.white.opacity(0.92))
            }
            .scaleEffect(scale)
            .opacity(opacity)
        }
        .onAppear {
            withAnimation(.easeOut(duration: 0.5)) { scale = 1; opacity = 1 }
        }
    }
}
