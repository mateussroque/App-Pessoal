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
}

extension Date {
    var hhmm: String { formatted(.dateTime.hour(.twoDigits(amPM: .omitted)).minute(.twoDigits).locale(Locale(identifier: "pt_BR"))) }
}

func clockText(_ seconds: Double) -> String {
    let s = max(0, Int(seconds.rounded(.up)))
    return s >= 3600 ? String(format: "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
        : String(format: "%d:%02d", s / 60, s % 60)
}
