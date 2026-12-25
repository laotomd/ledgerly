import SwiftUI
import UIKit
import PhotosUI

struct NetImage: View {
    let path: String
    @State private var image: UIImage? = nil
    var body: some View {
        Group {
            if let image {
                Image(uiImage: image).resizable().scaledToFill()
            } else {
                Theme.bg.overlay(ProgressView().tint(Theme.accent))
            }
        }
        .task(id: path) { image = await APIClient.shared.image(path: path) }
    }
}

struct RecordCard: View {
    let record: ExpenseRecord
    let readOnly: Bool
    let showUser: Bool
    var onEdit: () -> Void
    var onDelete: () -> Void
    var onTapImage: (Int) -> Void
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(record.date).font(.system(size: 14)).foregroundColor(Theme.muted)
                if showUser {
                    Text(record.userName).font(.system(size: 13)).foregroundColor(Theme.muted)
                }
                Spacer()
                Text(fmtMoney(record.amount)).font(.system(size: 18, weight: .bold)).foregroundColor(Theme.ink)
                if !readOnly {
                    Button { onEdit() } label: {
                        Image(systemName: "pencil").foregroundColor(Theme.muted)
                    }
                    Button { onDelete() } label: {
                        Image(systemName: "trash").foregroundColor(Theme.muted)
                    }
                }
            }
            HStack(spacing: 6) {
                Circle().fill(catColors[record.cat] ?? .gray).frame(width: 8, height: 8)
                Text(record.cat).font(.system(size: 15, weight: .semibold)).foregroundColor(Theme.ink)
                Text(record.note).font(.system(size: 15)).foregroundColor(Theme.muted).lineLimit(1)
            }
            if record.imgCount > 0 {
                HStack(spacing: 8) {
                    ForEach(1...record.imgCount, id: \.self) { n in
                        NetImage(path: "/api/records/\(record.id)/thumb?n=\(n)")
                            .frame(width: 72, height: 72)
                            .clipShape(RoundedRectangle(cornerRadius: 10))
                            .onTapGesture { onTapImage(n - 1) }
                    }
                }
            }
        }
        .padding(16)
        .background(Color.white)
        .clipShape(RoundedRectangle(cornerRadius: 20))
    }
}

struct ImageViewer: View {
    let record: ExpenseRecord
    @State var page: Int
    var onClose: () -> Void
    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            TabView(selection: $page) {
                ForEach(0..<record.imgCount, id: \.self) { i in
                    ZoomableNetImage(path: "/api/records/\(record.id)/image?n=\(i + 1)")
                        .tag(i)
                }
            }
            .tabViewStyle(.page)
            VStack {
                HStack {
                    Spacer()
                    Button { onClose() } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.system(size: 30)).foregroundColor(.white.opacity(0.9))
                    }
                    .padding()
                }
                Spacer()
                Text("\(page + 1) / \(record.imgCount)")
                    .foregroundColor(.white).padding(.bottom, 24)
            }
        }
    }
}

struct ZoomableNetImage: View {
    let path: String
    @State private var scale: CGFloat = 1
    var body: some View {
        NetImage(path: path)
            .scaledToFit()
            .scaleEffect(scale)
            .gesture(MagnificationGesture()
                .onChanged { scale = min(max($0, 1), 4) }
                .onEnded { _ in if scale < 1.1 { withAnimation { scale = 1 } } })
            .onTapGesture(count: 2) {
                withAnimation { scale = scale > 1 ? 1 : 2 }
            }
    }
}

struct EditRecordView: View {
    @State var record: ExpenseRecord
    var onDismiss: () -> Void
    var onSave: (ExpenseRecord) -> Void
    @State private var amountText: String = ""
    var body: some View {
        NavigationView {
            Form {
                TextField("日期 yyyy-MM-dd", text: $record.date)
                Picker("类别", selection: $record.cat) {
                    ForEach(catNames, id: \.self) { Text($0).tag($0) }
                }
                TextField("金额", text: $amountText).keyboardType(.decimalPad)
                TextField("说明", text: $record.note)
            }
            .navigationTitle("编辑记录")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { onDismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") {
                        record.amount = Double(amountText) ?? record.amount
                        onSave(record)
                    }
                }
            }
            .onAppear { amountText = String(format: "%.2f", record.amount) }
        }
    }
}

struct CameraPicker: UIViewControllerRepresentable {
    var onImage: (UIImage?) -> Void
    func makeUIViewController(context: Context) -> UIImagePickerController {
        let p = UIImagePickerController()
        p.sourceType = .camera
        p.delegate = context.coordinator
        p.modalPresentationStyle = .fullScreen
        p.view.backgroundColor = .black
        // 顶部主题色提示条（不拦截触摸，不挡快门/取消/翻转）
        let hint = UILabel()
        hint.text = "  拍摄报销凭证  "
        hint.font = .systemFont(ofSize: 14, weight: .semibold)
        hint.textColor = .white
        hint.backgroundColor = UIColor(red: 0xD9 / 255, green: 0x77 / 255, blue: 0x57 / 255, alpha: 0.92)
        hint.textAlignment = .center
        hint.layer.cornerRadius = 16
        hint.layer.masksToBounds = true
        hint.isUserInteractionEnabled = false
        let overlay = UIView(frame: UIScreen.main.bounds)
        overlay.backgroundColor = .clear
        overlay.isUserInteractionEnabled = false
        hint.translatesAutoresizingMaskIntoConstraints = false
        overlay.addSubview(hint)
        NSLayoutConstraint.activate([
            hint.topAnchor.constraint(equalTo: overlay.safeAreaLayoutGuide.topAnchor, constant: 14),
            hint.centerXAnchor.constraint(equalTo: overlay.centerXAnchor),
            hint.heightAnchor.constraint(equalToConstant: 32)
        ])
        p.cameraOverlayView = overlay
        return p
    }
    func updateUIViewController(_ vc: UIImagePickerController, context: Context) {}
    func makeCoordinator() -> Coordinator { Coordinator(onImage: onImage) }
    final class Coordinator: NSObject, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
        let onImage: (UIImage?) -> Void
        init(onImage: @escaping (UIImage?) -> Void) { self.onImage = onImage }
        func imagePickerController(_ picker: UIImagePickerController,
                                   didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
            onImage(info[.originalImage] as? UIImage)
            picker.dismiss(animated: true)
        }
        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            onImage(nil)
            picker.dismiss(animated: true)
        }
    }
}

struct AddRecordView: View {
    var onDismiss: () -> Void
    var onDone: () -> Void
    @State private var desc = ""
    @State private var images: [UIImage] = []
    @State private var pickerItems: [PhotosPickerItem] = []
    @State private var showCamera = false
    @State private var busy = false
    @State private var status = ""
    @State private var progress: Double = 0
    @State private var errorMsg: String? = nil
    @State private var doneCount = 0

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack {
                Text("新增报销").font(.system(size: 18, weight: .bold)).foregroundColor(Theme.ink)
                Spacer()
                Button { onDismiss() } label: {
                    Image(systemName: "xmark.circle.fill").foregroundColor(Theme.muted)
                        .font(.system(size: 24))
                }
            }
            TextField("写一句描述，如：油费来回80", text: $desc)
                .padding(14).background(Color.white)
                .clipShape(RoundedRectangle(cornerRadius: 14))
                .disabled(busy)
            HStack(spacing: 12) {
                PhotosPicker(selection: $pickerItems, maxSelectionCount: 4, matching: .images) {
                    Label("选截图", systemImage: "photo.on.rectangle")
                        .frame(maxWidth: .infinity).frame(height: 48)
                        .background(Color.white).foregroundColor(Theme.ink)
                        .clipShape(Capsule())
                }
                Button {
                    showCamera = true
                } label: {
                    Label("拍照", systemImage: "camera")
                        .frame(maxWidth: .infinity).frame(height: 48)
                        .background(Color.white).foregroundColor(Theme.ink)
                        .clipShape(Capsule())
                }
            }
            .disabled(busy)
            if !images.isEmpty {
                HStack(spacing: 8) {
                    ForEach(Array(images.enumerated()), id: \.offset) { idx, img in
                        ZStack(alignment: .topTrailing) {
                            Image(uiImage: img).resizable().scaledToFill()
                                .frame(width: 72, height: 72)
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 10)
                                        .stroke(Theme.accent, lineWidth: busy && idx == doneCount ? 3 : 0)
                                )
                            if idx < doneCount {
                                Image(systemName: "checkmark.circle.fill")
                                    .foregroundColor(Theme.accent).background(Circle().fill(.white))
                            }
                        }
                    }
                }
            }
            if busy {
                VStack(alignment: .leading, spacing: 8) {
                    ProgressView(value: progress).tint(Theme.accent)
                    Text(status).font(.system(size: 13)).foregroundColor(Theme.muted)
                }
            }
            if let errorMsg { Text(errorMsg).foregroundColor(.red).font(.system(size: 14)) }
            PrimaryButton(text: "提交", busy: busy,
                          enabled: !desc.isEmpty || !images.isEmpty) { submit() }
            Spacer()
        }
        .padding(20)
        .background(Theme.bg)
        .onChange(of: pickerItems) { items in
            Task {
                var loaded: [UIImage] = []
                for item in items {
                    if let data = try? await item.loadTransferable(type: Data.self),
                       let img = UIImage(data: data) {
                        loaded.append(img)
                    }
                }
                await MainActor.run { images = Array(loaded.prefix(4)) }
            }
        }
        .fullScreenCover(isPresented: $showCamera) {
            CameraPicker { img in
                if let img { images = Array((images + [img]).prefix(4)) }
            }
            .ignoresSafeArea()
            .background(Color.black)
        }
    }

    private func submit() {
        busy = true; errorMsg = nil; doneCount = 0
        Task {
            var texts: [String] = []
            for (i, img) in images.enumerated() {
                await MainActor.run {
                    status = "正在识别第 \(i + 1)/\(images.count) 张截图…"
                    progress = Double(i) / Double(max(images.count, 1)) * 0.8
                }
                texts.append(await ocrText(img))
                await MainActor.run { doneCount = i + 1 }
            }
            let parsed = parseBatch(desc: desc.trimmingCharacters(in: .whitespaces), texts: texts)
            await MainActor.run { status = "识别完成，正在上传…"; progress = 0.9 }
            let pairs: [(Data, Data)] = images.compactMap { img in
                guard let full = img.jpegDataScaled(maxDim: 1600, quality: 0.8),
                      let thumb = img.jpegDataScaled(maxDim: 320, quality: 0.7) else { return nil }
                return (full, thumb)
            }
            do {
                _ = try await APIClient.shared.addRecord(
                    date: parsed.date, cat: parsed.cat, amount: parsed.amount,
                    note: parsed.note, images: pairs)
                await MainActor.run {
                    status = "完成 ✓"; progress = 1
                    UINotificationFeedbackGenerator().notificationOccurred(.success)
                }
                try? await Task.sleep(nanoseconds: 400_000_000)
                await MainActor.run { busy = false; onDone() }
            } catch {
                await MainActor.run { busy = false; errorMsg = error.localizedDescription }
            }
        }
    }
}
