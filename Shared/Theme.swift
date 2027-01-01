import RotinaCore
import SwiftUI

extension RotinaCore.Category {
    var symbol: String { Self.symbols[icon] ?? "star.fill" }
    var tint: Color { Self.tints[color] ?? .purple }

    static let symbols = [
        "estrela": "star.fill", "livro": "book.fill", "leitura": "books.vertical.fill", "escola": "graduationcap.fill", "maleta": "briefcase.fill",
        "codigo": "laptopcomputer", "haltere": "dumbbell.fill", "corrida": "figure.run", "bicicleta": "bicycle", "mente": "figure.mind.and.body",
        "talher": "fork.knife", "cafe": "cup.and.saucer.fill", "coracao": "heart.fill", "familia": "figure.2.and.child.holdinghands", "pessoas": "person.2.fill",
        "ajuda": "hands.sparkles.fill", "pet": "pawprint.fill", "planta": "leaf.fill", "casa": "house.fill", "cama": "bed.double.fill",
        "banho": "shower.fill", "remedio": "pills.fill", "compras": "cart.fill", "dinheiro": "creditcard.fill", "carro": "car.fill",
        "telefone": "phone.fill", "musica": "music.note", "jogo": "gamecontroller.fill", "tela": "tv.fill", "arte": "paintbrush.fill",
    ]
    static let tints: [String: Color] = [
        "indigo": .indigo, "roxo": .purple, "rosa": .pink, "vermelho": .red, "laranja": .orange,
        "amarelo": .yellow, "verde": .green, "menta": .mint, "azul": .blue, "marrom": .brown,
    ]
}

extension Color {
    static let agua = Color.cyan
    /// Índigo da marca para texto e ícones.
    static let prumo = adaptive(light: (0.31, 0.28, 0.78), dark: (0.62, 0.59, 1))
    /// Fundo de botão: escuro o bastante para o texto branco nos dois temas.
    static let prumoFill = adaptive(light: (0.31, 0.28, 0.78), dark: (0.42, 0.38, 0.92))

    private static func adaptive(light l: (Double, Double, Double), dark d: (Double, Double, Double)) -> Color {
        Color(uiColor: UIColor { t in
            let c = t.userInterfaceStyle == .dark ? d : l
            return UIColor(red: c.0, green: c.1, blue: c.2, alpha: 1)
        })
    }
}

extension Date {
    var hhmm: String { formatted(.dateTime.hour(.twoDigits(amPM: .omitted)).minute(.twoDigits).locale(Locale(identifier: "pt_BR"))) }
}

func clockText(_ seconds: Double) -> String {
    let s = max(0, Int(seconds.rounded(.up)))
    return s >= 3600 ? String(format: "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
        : String(format: "%d:%02d", s / 60, s % 60)
}
