import SwiftUI

/// A marca do app: o fio pende quando algo ficou para trás e volta ao eixo quando o dia está em ordem.
struct PlumbView: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// Itens em aberto. Zero = no prumo.
    var pending: Int

    private var angle: Double { min(26, Double(pending) * 9) }

    var body: some View {
        ZStack(alignment: .top) {
            Capsule().fill(.quaternary).frame(width: 2).padding(.top, 5) // o eixo
            VStack(spacing: -1) {
                Capsule().fill(.tint).frame(width: 3)
                Bob().fill(.tint).frame(width: 24, height: 30)
            }
            .rotationEffect(.degrees(angle), anchor: .top)
            .animation(reduceMotion ? nil : .spring(response: 0.7, dampingFraction: 0.32), value: pending)
            Circle().fill(.tint).frame(width: 9, height: 9).offset(y: -3)
        }
        .frame(width: 76, height: 88)
        .accessibilityHidden(true)
    }
}

struct Bob: Shape {
    func path(in r: CGRect) -> Path {
        var p = Path()
        p.move(to: .init(x: r.midX - r.width * 0.2, y: r.minY))
        p.addLine(to: .init(x: r.midX + r.width * 0.2, y: r.minY))
        p.addQuadCurve(to: .init(x: r.maxX, y: r.minY + r.height * 0.32), control: .init(x: r.maxX, y: r.minY))
        p.addQuadCurve(to: .init(x: r.midX, y: r.maxY), control: .init(x: r.maxX, y: r.minY + r.height * 0.62))
        p.addQuadCurve(to: .init(x: r.minX, y: r.minY + r.height * 0.32), control: .init(x: r.minX, y: r.minY + r.height * 0.62))
        p.addQuadCurve(to: .init(x: r.midX - r.width * 0.2, y: r.minY), control: .init(x: r.minX, y: r.minY))
        p.closeSubpath()
        return p
    }
}
