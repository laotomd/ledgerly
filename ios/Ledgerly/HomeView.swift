import SwiftUI
import UIKit
import PhotosUI

struct HomeView: View {
    let me: User
    var onLogout: () -> Void
    @State private var records: [ExpenseRecord] = []
    @State private var users: [User] = []
    @State private var scopeSel = "me"
    @State private var month = "all"
    @State private var loading = true
    @State private var showAdd = false
    @State private var editRecord: ExpenseRecord? = nil
    @State private var deleteRecord: ExpenseRecord? = nil
    @State private var viewer: (ExpenseRecord, Int)? = nil
    @State private var avatarVer = 0
    @State private var avatarItem: PhotosPickerItem? = nil
    @State private var showAvatarPicker = false
    @State private var cropImage: UIImage? = nil
    @State private var showChangePassword = false
    @State private var showNameEdit = false
    @State private var myName: String? = nil
    @State private var shareURL: URL? = nil
    @State private var exporting = false
    @State private var toast: String? = nil

    private var months: [String] {
        Array(Set(records.map { String($0.date.prefix(7)) })).sorted(by: >)
    }
    private var filtered: [ExpenseRecord] {
        month == "all" ? records : records.filter { $0.date.hasPrefix(month) }
    }
    private var total: Double { filtered.reduce(0) { $0 + $1.amount } }
    private var scopeLabel: String {
        switch scopeSel {
        case "me": return myName ?? me.displayName
        case "all": return "全部员工"
        default: return users.first { "\($0.id)" == scopeSel }?.displayName ?? "员工"
        }
    }
    private var title: String {
        "报销汇总 · \(scopeLabel) · \(month == "all" ? "全部月份" : month)"
    }
    private var readOnly: Bool { scopeSel != "me" }

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            Theme.bg.ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    header
                    monthChips
                    if me.isAdmin { scopeChips }
                    summaryCard
                    Text("明细").font(.system(size: 18, weight: .bold)).foregroundColor(Theme.ink)
                    if loading {
                        ProgressView().tint(Theme.accent)
                            .frame(maxWidth: .infinity).padding(.vertical, 40)
                    } else if filtered.isEmpty {
                        VStack(spacing: 8) {
                            Text("还没有报销记录").font(.system(size: 16, weight: .semibold))
                                .foregroundColor(Theme.ink)
                            Text("点右下角 + 上传截图或写一句描述")
                                .font(.system(size: 13)).foregroundColor(Theme.muted)
                        }
                        .frame(maxWidth: .infinity).padding(.vertical, 32)
                        .background(Color.white).clipShape(RoundedRectangle(cornerRadius: 20))
                    } else {
                        ForEach(filtered) { r in
                            RecordCard(record: r, readOnly: readOnly, showUser: scopeSel == "all",
                                       onEdit: { editRecord = r },
                                       onDelete: { deleteRecord = r },
                                       onTapImage: { viewer = (r, $0) })
                        }
                        HStack {
                            Text("合计 · \(filtered.count) 笔")
                                .font(.system(size: 16, weight: .bold)).foregroundColor(Theme.ink)
                            Spacer()
                            Text(fmtMoney(total)).font(.system(size: 18, weight: .bold))
                                .foregroundColor(Theme.accent)
                        }
                        .padding(.trailing, 72)
                    }
                    Spacer(minLength: 80)
                }
                .padding(16)
            }
            .refreshable { await reload() }
            if !readOnly {
                Button { showAdd = true } label: {
                    Image(systemName: "plus")
                        .font(.system(size: 24, weight: .bold)).foregroundColor(.white)
                        .frame(width: 60, height: 60)
                        .background(Theme.ink).clipShape(Circle())
                        .shadow(color: .black.opacity(0.2), radius: 8, y: 4)
                }
                .padding(20)
            }
            if let toast {
                Text(toast).font(.system(size: 14)).foregroundColor(.white)
                    .padding(.horizontal, 16).padding(.vertical, 10)
                    .background(Theme.ink.opacity(0.9)).clipShape(Capsule())
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottom)
                    .padding(.bottom, 96)
            }
        }
        .task { await reload(); if me.isAdmin { users = (try? await APIClient.shared.users()) ?? [] } }
        .onChange(of: scopeSel) { _ in Task { loading = true; await reload() } }
        .sheet(isPresented: $showAdd) {
            AddRecordView(onDismiss: { showAdd = false },
                          onDone: { showAdd = false; Task { await reload() } })
        }
        .sheet(item: $editRecord) { r in
            EditRecordView(record: r, onDismiss: { editRecord = nil }, onSave: { updated in
                editRecord = nil
                Task { try? await APIClient.shared.updateRecord(updated); await reload() }
            })
        }
        .sheet(isPresented: $showNameEdit) {
            NameEditView(current: myName ?? me.displayName,
                         onDismiss: { showNameEdit = false },
                         onDone: { name in
                             myName = name
                             showNameEdit = false
                             showToast("用户名已更新")
                         })
        }
        .sheet(isPresented: $showChangePassword) {
            ChangePasswordView(onDismiss: { showChangePassword = false },
                               onDone: { showChangePassword = false; showToast("密码已修改") })
        }
        .sheet(item: Binding(get: { cropImage.map { IdentifiableImage(image: $0) } },
                             set: { cropImage = $0?.image })) { item in
            AvatarCropView(image: item.image, onCancel: { cropImage = nil }, onConfirm: { data in
                cropImage = nil
                Task {
                    _ = try? await APIClient.shared.uploadAvatar(jpeg: data)
                    avatarVer += 1
                    showToast("头像已更新")
                }
            })
        }
        .fullScreenCover(item: Binding(
            get: { viewer.map { ViewerItem(record: $0.0, page: $0.1) } },
            set: { if $0 == nil { viewer = nil } })) { item in
            ImageViewer(record: item.record, page: item.page, onClose: { viewer = nil })
        }
        .sheet(item: Binding(get: { shareURL.map { ShareItem(url: $0) } },
                             set: { shareURL = $0?.url })) { item in
            ShareSheet(url: item.url)
        }
        .alert("删除这条记录？", isPresented: Binding(
            get: { deleteRecord != nil }, set: { if !$0 { deleteRecord = nil } })) {
            Button("取消", role: .cancel) { deleteRecord = nil }
            Button("删除", role: .destructive) {
                if let r = deleteRecord {
                    deleteRecord = nil
                    Task { try? await APIClient.shared.deleteRecord(id: r.id); await reload() }
                }
            }
        } message: {
            Text("凭证截图会一并删除，无法恢复。")
        }
        .photosPicker(isPresented: $showAvatarPicker, selection: $avatarItem, matching: .images)
        .onChange(of: avatarItem) { item in
            guard let item else { return }
            Task {
                if let data = try? await item.loadTransferable(type: Data.self),
                   let img = UIImage(data: data) {
                    await MainActor.run { cropImage = img }
                }
            }
        }
    }

    private var header: some View {
        HStack(spacing: 10) {
            Image("Logo").resizable().scaledToFit().frame(width: 34, height: 34)
                .clipShape(RoundedRectangle(cornerRadius: 9))
            Text("Ledgerly").font(.system(size: 23, weight: .semibold, design: .serif)).tracking(0.5).foregroundColor(Theme.ink)
            Spacer()
            Menu {
                Section("导出格式") {
                    ForEach(ExportFormat.allCases, id: \.self) { f in
                        Button { export(f) } label: {
                            Label(f.rawValue, systemImage: "arrow.down.circle")
                        }
                    }
                }
            } label: {
                HStack(spacing: 4) {
                    if exporting { ProgressView().tint(Theme.ink) }
                    else { Image(systemName: "arrow.down") }
                    Text("导出").font(.system(size: 15, weight: .semibold))
                }
                .foregroundColor(Theme.ink)
                .padding(.horizontal, 14).frame(height: 38)
                .background(Color.white).clipShape(Capsule())
            }
            Menu {
                Section {
                    Label("\(myName ?? me.displayName) @\(me.username)", systemImage: "person.circle")
                }
                Button { showAvatarPicker = true } label: {
                    Label("更换头像", systemImage: "person.crop.circle")
                }
                Button { showNameEdit = true } label: {
                    Label("用户名设置", systemImage: "person.text.rectangle")
                }
                Button { showChangePassword = true } label: {
                    Label("修改密码", systemImage: "lock")
                }
                Button { checkVersion() } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "arrow.down.circle")
                        Text("系统版本")
                        Text("v2.14").foregroundColor(.secondary)
                        Text("检查更新 ›").foregroundColor(Theme.accent)
                    }
                    .font(.system(size: 15))
                    .lineLimit(1)
                    .fixedSize(horizontal: true, vertical: false)
                }
                Button(role: .destructive) {
                    Task { await APIClient.shared.logout(); await MainActor.run { onLogout() } }
                } label: {
                    Label("退出登录", systemImage: "rectangle.portrait.and.arrow.right")
                }
            } label: {
                if me.hasAvatar || avatarVer > 0 {
                    NetImage(path: "/api/avatar/\(me.id)?v=\(avatarVer)")
                        .frame(width: 38, height: 38).clipShape(Circle())
                } else {
                    Circle().fill(Theme.accent).frame(width: 38, height: 38)
                        .overlay(Text(String((myName ?? me.displayName).prefix(1)))
                            .foregroundColor(.white).font(.system(size: 16, weight: .bold)))
                }
            }
        }
    }

    private var monthChips: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                chip("全部月份", month == "all") { month = "all" }
                ForEach(months, id: \.self) { m in chip(m, month == m) { month = m } }
            }
        }
    }

    private var scopeChips: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                chip("我的报销", scopeSel == "me") { scopeSel = "me" }
                chip("全部员工", scopeSel == "all") { scopeSel = "all" }
                ForEach(users.filter { $0.id != me.id }) { u in
                    chip(u.displayName, scopeSel == "\(u.id)") { scopeSel = "\(u.id)" }
                }
            }
        }
    }

    private func chip(_ label: String, _ selected: Bool, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label).font(.system(size: 14, weight: selected ? .bold : .regular))
                .foregroundColor(selected ? .white : Theme.ink)
                .padding(.horizontal, 16).frame(height: 38)
                .background(selected ? Theme.ink : Color.white)
                .clipShape(Capsule())
        }
    }

    private var summaryCard: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text(title).font(.system(size: 18, weight: .bold)).foregroundColor(Theme.ink)
            HStack(spacing: 12) {
                kpi("总金额", fmtMoney(total), Theme.accent)
                kpi("单笔均值", fmtMoney(filtered.isEmpty ? 0 : total / Double(filtered.count)), Theme.ink)
            }
            Text("类别占比").font(.system(size: 14)).foregroundColor(Theme.muted)
            if filtered.isEmpty {
                Text("暂无数据").foregroundColor(Theme.muted)
                    .frame(maxWidth: .infinity).padding(.vertical, 24)
            } else {
                HStack(spacing: 20) {
                    DoughnutView(records: filtered, total: total)
                        .frame(width: 170, height: 170)
                    VStack(alignment: .leading, spacing: 8) {
                        ForEach(Array(catBreakdown.enumerated()), id: \.offset) { _, pair in
                            let cat = pair.0; let amt = pair.1
                            HStack(spacing: 6) {
                                Circle().fill(catColors[cat] ?? .gray).frame(width: 8, height: 8)
                                Text(cat).font(.system(size: 14)).foregroundColor(Theme.ink)
                                Text("\(fmtMoney(amt)) · \(total > 0 ? Int((amt / total * 100).rounded()) : 0)%")
                                    .font(.system(size: 13)).foregroundColor(Theme.muted)
                            }
                        }
                    }
                    Spacer()
                }
            }
            Text("支出趋势").font(.system(size: 14)).foregroundColor(Theme.muted)
            if filtered.isEmpty {
                Text("暂无数据").foregroundColor(Theme.muted)
                    .frame(maxWidth: .infinity).padding(.vertical, 16)
            } else {
                TrendBars(records: filtered, month: month)
            }
        }
        .padding(18)
        .background(Color.white)
        .clipShape(RoundedRectangle(cornerRadius: 24))
    }

    private var catBreakdown: [(String, Double)] {
        Dictionary(grouping: filtered, by: \.cat)
            .map { ($0.key, $0.value.reduce(0) { $0 + $1.amount }) }
            .filter { $0.1 > 0 }
            .sorted { $0.1 > $1.1 }
    }

    private func kpi(_ label: String, _ value: String, _ color: Color) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label).font(.system(size: 13)).foregroundColor(Theme.muted)
            Text(value).font(.system(size: 22, weight: .bold)).foregroundColor(color)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .background(Theme.bg)
        .clipShape(RoundedRectangle(cornerRadius: 16))
    }

    private func reload() async {
        let list = (try? await APIClient.shared.records(scope: scopeSel)) ?? []
        await MainActor.run { records = list; loading = false }
    }

    private func export(_ format: ExportFormat) {
        exporting = true
        Task {
            let exporter = Exporter(title: title, records: filtered)
            let url = await exporter.fileURL(format: format)
            await MainActor.run {
                exporting = false
                if let url { shareURL = url } else { showToast("导出失败") }
            }
        }
    }

    private func checkVersion() {
        Task {
            if let info = try? await APIClient.shared.appVersion() {
                showToast("当前 iOS v2.14 · 服务器最新 v\(info.versionName)")
            } else {
                showToast("检查更新失败")
            }
        }
    }

    private func showToast(_ msg: String) {
        toast = msg
        DispatchQueue.main.asyncAfter(deadline: .now() + 2) { toast = nil }
    }
}

struct DoughnutView: View {
    let records: [ExpenseRecord]
    let total: Double
    var body: some View {
        ZStack {
            if total > 0 {
                ForEach(Array(segments.enumerated()), id: \.offset) { _, seg in
                    Circle()
                        .trim(from: seg.from, to: seg.to)
                        .stroke(catColors[seg.cat] ?? .gray,
                                style: StrokeStyle(lineWidth: 30))
                        .rotationEffect(.degrees(-90))
                        .padding(15)
                }
            } else {
                Circle().stroke(Theme.bg, lineWidth: 30).padding(15)
            }
            VStack(spacing: 2) {
                Text(fmtMoney(total)).font(.system(size: 17, weight: .bold)).foregroundColor(Theme.ink)
                Text("总金额").font(.system(size: 12)).foregroundColor(Theme.muted)
            }
        }
    }
    private var segments: [(cat: String, from: CGFloat, to: CGFloat)] {
        let byCat = Dictionary(grouping: records, by: \.cat)
            .map { ($0.key, $0.value.reduce(0) { $0 + $1.amount }) }
            .filter { $0.1 > 0 }.sorted { $0.1 > $1.1 }
        var acc: CGFloat = 0
        return byCat.map { cat, amt in
            let frac = total > 0 ? CGFloat(amt / total) : 0
            defer { acc += frac }
            return (cat, acc, acc + frac)
        }
    }
}

struct TrendBars: View {
    let records: [ExpenseRecord]
    let month: String
    var body: some View {
        let groups: [(String, Double)] = {
            if month == "all" {
                return Dictionary(grouping: records) { String($0.date.prefix(7)) }
                    .map { ($0.key, $0.value.reduce(0) { $0 + $1.amount }) }
                    .sorted { $0.0 < $1.0 }
            }
            return Dictionary(grouping: records) { String($0.date.suffix(2)) }
                .map { ($0.key, $0.value.reduce(0) { $0 + $1.amount }) }
                .sorted { $0.0 < $1.0 }
        }()
        let maxV = groups.map(\.1).max() ?? 1
        return HStack(alignment: .bottom, spacing: 10) {
            ForEach(Array(groups.enumerated()), id: \.offset) { _, pair in
                let label = pair.0; let value = pair.1
                VStack(spacing: 6) {
                    Text(trimNum(value)).font(.system(size: 11)).foregroundColor(Theme.muted)
                    RoundedRectangle(cornerRadius: 6)
                        .fill(Theme.accent)
                        .frame(height: max(8, CGFloat(value / maxV) * 90))
                    Text(label).font(.system(size: 11)).foregroundColor(Theme.muted)
                }
                .frame(maxWidth: .infinity)
            }
        }
        .frame(height: 140)
    }
}

struct NameEditView: View {
    let current: String
    var onDismiss: () -> Void
    var onDone: (String) -> Void
    @State private var name = ""
    @State private var busy = false
    @State private var errorMsg: String? = nil
    var body: some View {
        ZStack {
            Theme.bg.ignoresSafeArea()
            VStack(spacing: 16) {
                Text("用户名设置").font(.system(size: 18, weight: .bold)).foregroundColor(Theme.ink)
                PillField(text: $name, placeholder: "用户名（1-30 个字符）", icon: "person.text.rectangle")
                Text("这是报销汇总和明细里显示的名字").font(.system(size: 13)).foregroundColor(Theme.muted)
                if let errorMsg { Text(errorMsg).foregroundColor(.red).font(.system(size: 14)) }
                PrimaryButton(text: "保存", busy: busy,
                              enabled: !name.trimmingCharacters(in: .whitespaces).isEmpty) {
                    let trimmed = name.trimmingCharacters(in: .whitespaces)
                    guard trimmed.count <= 30 else { errorMsg = "用户名最多 30 个字符"; return }
                    busy = true; errorMsg = nil
                    Task {
                        do {
                            let u = try await APIClient.shared.updateProfile(displayName: trimmed)
                            await MainActor.run { busy = false; onDone(u.displayName) }
                        } catch {
                            await MainActor.run { busy = false; errorMsg = error.localizedDescription }
                        }
                    }
                }
                Button("取消") { onDismiss() }.foregroundColor(Theme.muted)
                Spacer()
            }
            .padding(24)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Theme.bg)
        .modifier(SheetBackground())
        .presentationDetents([.large])
        .onAppear { name = current }
    }
}

struct ChangePasswordView: View {
    var onDismiss: () -> Void
    var onDone: () -> Void
    @State private var old = ""
    @State private var new = ""
    @State private var confirm = ""
    @State private var busy = false
    @State private var errorMsg: String? = nil
    var body: some View {
        VStack(spacing: 16) {
            Text("修改密码").font(.system(size: 18, weight: .bold)).foregroundColor(Theme.ink)
            PillField(text: $old, placeholder: "旧密码", icon: "lock", isPassword: true)
            PillField(text: $new, placeholder: "新密码（至少 8 位）", icon: "lock", isPassword: true)
            PillField(text: $confirm, placeholder: "确认新密码", icon: "lock", isPassword: true)
            if let errorMsg { Text(errorMsg).foregroundColor(.red).font(.system(size: 14)) }
            PrimaryButton(text: "确认修改", busy: busy,
                          enabled: !old.isEmpty && !new.isEmpty) {
                guard new.count >= 8 else { errorMsg = "新密码至少 8 位"; return }
                guard new == confirm else { errorMsg = "两次密码不一致"; return }
                busy = true; errorMsg = nil
                Task {
                    do {
                        try await APIClient.shared.changePassword(old: old, new: new)
                        await MainActor.run { busy = false; onDone() }
                    } catch {
                        await MainActor.run { busy = false; errorMsg = error.localizedDescription }
                    }
                }
            }
            Button("取消") { onDismiss() }.foregroundColor(Theme.muted)
            Spacer()
        }
        .padding(24)
        .background(Theme.bg)
    }
}

struct IdentifiableImage: Identifiable { let image: UIImage; var id: ObjectIdentifier { ObjectIdentifier(image) } }
struct ViewerItem: Identifiable { let record: ExpenseRecord; let page: Int; var id: String { record.id } }
struct ShareItem: Identifiable { let url: URL; var id: String { url.path } }

struct ShareSheet: UIViewControllerRepresentable {
    let url: URL
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: [url], applicationActivities: nil)
    }
    func updateUIViewController(_ vc: UIActivityViewController, context: Context) {}
}
