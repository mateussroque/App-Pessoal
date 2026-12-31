import ActivityKit
import Foundation
import RotinaCore

struct RotinaActivity: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        enum Mode: String, Codable { case session, current, upcoming }
        var mode: Mode
        var title: String
        var category: RotinaCore.Category
        var start: Date
        var end: Date
        var blockID: String?
        /// Segundos restantes quando a sessão está pausada.
        var pausedRemaining: Double?
        var restEnd: Date?
        var waterMl: Int
        var waterGoalMl: Int
        var cupMl: Int
        /// O que acontece junto: "com Café da manhã".
        var also: String?
        /// O passo da vez: "Aquecer 5 min, até 18:05".
        var step: String?
        /// A atividade liga o Foco: iniciar precisa abrir o app.
        var quiet: Bool?
    }

    var startedAt: Date
}
