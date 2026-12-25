import SwiftUI
import UIKit

/// 头像裁剪：双指缩放 + 拖动，圆形预览，确认输出 256px 方形 JPEG
struct AvatarCropView: View {
    let image: UIImage
    var onCancel: () -> Void
    var onConfirm: (Data) -> Void
    @State private var scale: CGFloat = 1
    @State private var lastScale: CGFloat = 1
    @State private var offset: CGSize = .zero
    @State private var lastOffset: CGSize = .zero
    private let frameSize: CGFloat = 300

    var body: some View {
        ZStack {
            Theme.bg.ignoresSafeArea()
            VStack(spacing: 24) {
            Text("调整头像").font(.system(size: 18, weight: .bold)).foregroundColor(Theme.ink)
            ZStack {
                Color.black.opacity(0.85)
                Image(uiImage: image)
                    .resizable().scaledToFill()
                    .frame(width: frameSize, height: frameSize)
                    .scaleEffect(scale)
                    .offset(offset)
                    .gesture(
                        SimultaneousGesture(
                            MagnificationGesture()
                                .onChanged { v in scale = min(max(lastScale * v, 1), 5) }
                                .onEnded { _ in lastScale = scale },
                            DragGesture()
                                .onChanged { v in
                                    offset = CGSize(width: lastOffset.width + v.translation.width,
                                                    height: lastOffset.height + v.translation.height)
                                }
                                .onEnded { _ in lastOffset = offset }
                        )
                    )
                Circle().stroke(Color.white, lineWidth: 2)
                    .frame(width: frameSize, height: frameSize)
                    .allowsHitTesting(false)
            }
            .frame(width: frameSize, height: frameSize)
            .clipShape(Circle())
            Text("双指缩放，拖动调整位置").font(.system(size: 13)).foregroundColor(Theme.muted)
            HStack(spacing: 16) {
                Button("取消") { onCancel() }
                    .frame(maxWidth: .infinity).frame(height: 50)
                    .background(Color.white).foregroundColor(Theme.ink).clipShape(Capsule())
                Button("确认") { onConfirm(render()) }
                    .frame(maxWidth: .infinity).frame(height: 50)
                    .background(Theme.accent).foregroundColor(.white).clipShape(Capsule())
            }
            .padding(.horizontal, 28)
            }
            .padding(.vertical, 28)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Theme.bg)
        .modifier(SheetBackground())
        .presentationDetents([.large])
    }

    private func render() -> Data {
        // 按预览的缩放/偏移在原图上裁出方形区域
        let baseScale = max(frameSize / image.size.width, frameSize / image.size.height)
        let displayScale = baseScale * scale
        let cropSide = frameSize / displayScale
        let centerX = image.size.width / 2 - offset.width / displayScale
        let centerY = image.size.height / 2 - offset.height / displayScale
        let rect = CGRect(x: centerX - cropSide / 2, y: centerY - cropSide / 2,
                          width: cropSide, height: cropSide)
        let renderer = UIGraphicsImageRenderer(size: CGSize(width: 256, height: 256))
        let out = renderer.image { _ in
            let s = 256 / cropSide
            image.draw(in: CGRect(x: -rect.origin.x * s, y: -rect.origin.y * s,
                                  width: image.size.width * s, height: image.size.height * s))
        }
        return out.jpegData(compressionQuality: 0.85) ?? Data()
    }
}

struct SheetBackground: ViewModifier {
    func body(content: Content) -> some View {
        if #available(iOS 16.4, *) {
            content.presentationBackground(Theme.bg)
        } else {
            content
        }
    }
}
