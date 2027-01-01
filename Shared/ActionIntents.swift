import AppIntents
import Foundation
import RotinaCore

// Botões da Ilha, da tela bloqueada e dos widgets. Por serem LiveActivityIntent,
// o iOS executa perform() no processo do app, que é o único que grava dados.

struct LogWaterIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Registrar água"
    static var description = IntentDescription("Soma um copo de água à meta de hoje.")

    @Parameter(title: "Quantidade (ml)", inclusiveRange: (10, 3000))
    var ml: Int?

    init() {}

    func perform() async throws -> some IntentResult & ProvidesDialog {
        #if MAIN_APP
        let text = await Actions.logWater(ml)
        return .result(dialog: "\(text)")
        #else
        return .result(dialog: "")
        #endif
    }
}

struct SessionIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Controlar sessão"
    static var isDiscoverable = false

    @Parameter(title: "Ação") var action: String

    init() {}
    init(_ action: SessionAction) { self.action = action.rawValue }

    func perform() async throws -> some IntentResult {
        #if MAIN_APP
        if let a = SessionAction(rawValue: action) { await Actions.session(a) }
        #endif
        return .result()
    }
}

/// Na Ilha, pausar e continuar são ações distintas: se o iOS atrasar a entrega e a
/// pessoa tocar de novo, o segundo toque não desfaz o primeiro.
enum SessionAction: String { case togglePause, pause, resume, finish, extend, rest, pauseRound }

struct StartBlockIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Iniciar bloco"
    static var isDiscoverable = false

    @Parameter(title: "Bloco") var blockID: String

    init() {}
    init(_ id: String) { blockID = id }

    func perform() async throws -> some IntentResult {
        #if MAIN_APP
        if let id = UUID(uuidString: blockID) { await Actions.start(id) }
        #endif
        return .result()
    }
}

struct CompleteBlockIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Marcar como feito"
    static var isDiscoverable = false

    @Parameter(title: "Bloco") var blockID: String

    init() {}
    init(_ id: String) { blockID = id }

    func perform() async throws -> some IntentResult {
        #if MAIN_APP
        if let id = UUID(uuidString: blockID) { await Actions.complete(id) }
        #endif
        return .result()
    }
}

/// O botão de timer da Central de Controle, da tela bloqueada e do botão de Ação.
struct QuickTimerIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Iniciar ou pausar o timer"
    static var description = IntentDescription("Começa o bloco de agora, ou 25 minutos de estudo. Com um timer valendo, pausa e continua.")

    init() {}

    func perform() async throws -> some IntentResult {
        #if MAIN_APP
        await Actions.quickTimer()
        #endif
        return .result()
    }
}
