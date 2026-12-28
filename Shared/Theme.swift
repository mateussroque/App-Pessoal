import RotinaCore
import SwiftUI

extension RotinaCore.Category {
    var color: Color {
        switch self {
        case .estudo: .indigo
        case .treino: .orange
        case .trabalho: .blue
        case .refeicao: .green
        case .pessoal: .pink
        }
    }

    var icon: String {
        switch self {
        case .estudo: "book.fill"
        case .treino: "dumbbell.fill"
        case .trabalho: "briefcase.fill"
        case .refeicao: "fork.knife"
        case .pessoal: "heart.fill"
        }
    }
}

extension Color {
    static let agua = Color.cyan
}

extension Date {
    var hhmm: String { formatted(.dateTime.hour(.twoDigits(amPM: .omitted)).minute(.twoDigits).locale(Locale(identifier: "pt_BR"))) }
}

func clockText(_ seconds: Double) -> String {
    let s = max(0, Int(seconds.rounded(.up)))
    return s >= 3600 ? String(format: "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
        : String(format: "%d:%02d", s / 60, s % 60)
}
