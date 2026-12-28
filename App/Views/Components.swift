import RotinaCore
import SwiftUI

/// Barra de ações fixa logo acima das abas: tudo que é frequente fica na área do polegar.
struct ThumbBar<Content: View>: View {
    @ViewBuilder var content: Content
    var body: some View {
        HStack(spacing: 12) { content }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
            .background(.bar)
    }
}

struct BigButtonStyle: ButtonStyle {
    var color: Color
    var filled = true
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.headline)
            .lineLimit(1)
            .minimumScaleFactor(0.75)
            .frame(maxWidth: .infinity, minHeight: 56)
            .padding(.horizontal, 10)
            .foregroundStyle(filled ? Color.white : color)
            .background(filled ? AnyShapeStyle(color.gradient) : AnyShapeStyle(color.opacity(0.16)),
                        in: .rect(cornerRadius: 18))
            .opacity(configuration.isPressed ? 0.7 : 1)
            .contentShape(.rect(cornerRadius: 18))
    }
}

struct Ring: View {
    var value: Double
    var color: Color = .orange
    var width: CGFloat = 7
    var body: some View {
        ZStack {
            Circle().stroke(color.opacity(0.18), lineWidth: width)
            Circle().trim(from: 0, to: min(1, max(0, value)))
                .stroke(color.gradient, style: .init(lineWidth: width, lineCap: .round))
                .rotationEffect(.degrees(-90))
        }
        .animation(.snappy, value: value)
    }
}

struct CategoryBadge: View {
    var category: RotinaCore.Category
    var body: some View {
        Image(systemName: category.icon)
            .font(.body.weight(.semibold))
            .foregroundStyle(category.color)
            .frame(width: 40, height: 40)
            .background(category.color.opacity(0.16), in: .rect(cornerRadius: 12))
            .accessibilityHidden(true)
    }
}

/// Linha com o alvo de toque do lado da mão que a pessoa usa.
struct HandRow<Content: View, Target: View>: View {
    @Environment(Store.self) private var store
    @ViewBuilder var content: Content
    @ViewBuilder var target: Target
    var body: some View {
        HStack(spacing: 12) {
            if store.data.settings.leftHanded { target; content } else { content; target }
        }
    }
}

struct MinutePicker: View {
    var title: String
    @Binding var minute: Int
    var body: some View {
        DatePicker(title, selection: Binding(
            get: { Calendar.current.date(bySettingHour: minute / 60, minute: minute % 60, second: 0, of: Date()) ?? Date() },
            set: {
                let c = Calendar.current.dateComponents([.hour, .minute], from: $0)
                minute = (c.hour ?? 0) * 60 + (c.minute ?? 0)
            }), displayedComponents: .hourAndMinute)
    }
}
