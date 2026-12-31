import AppIntents
import RotinaCore
import SwiftUI
import UIKit

/// O iOS não deixa um app ligar o Foco; o app Atalhos, sim. Cada atividade tem um atalho da pessoa,
/// "Prumo Trabalho", que o Prumo chama ao iniciar o timer e que volta para cá em seguida.
/// O atalho pergunta ao Prumo até quando (`FocusEndIntent`), então o Foco se desliga sozinho.
@MainActor @Observable
final class FocusMode {
    static let shared = FocusMode()

    struct Request: Codable, Equatable {
        var activity: String
        var label: String
        var until: Date
    }

    /// O último Foco que o atalho confirmou.
    private(set) var current: Request? = UserDefaults.standard.data(forKey: key).flatMap { try? JSONDecoder().decode(Request.self, from: $0) } {
        didSet { UserDefaults.standard.set(try? JSONEncoder().encode(current), forKey: Self.key) }
    }
    var message: String?
    /// Um Foco ligado pelo Prumo que sobrou de um timer encerrado fora do app.
    var leftover: Request?

    @ObservationIgnored private var sent: Sent?
    private struct Sent {
        let id = UUID()
        var request: Request
        var purpose: Purpose
    }
    private enum Purpose { case start, stop, test }
    private static let key = "foco"
    private var store: Store { .shared }

    static func shortcut(_ label: String) -> String { "\(AppInfo.name) \(label)" }

    func covers(_ s: ActiveSession) -> Bool {
        guard let c = current, c.activity == s.category.id else { return false }
        return abs(c.until.timeIntervalSince(s.endDate)) < 60
    }

    /// Até quando o Foco vale. Sem timer correndo, um minuto: é assim que ele se desliga.
    var end: Date {
        let soon = Date().addingTimeInterval(60)
        guard sent?.purpose != .test, let span = store.data.quietNow(Date()) else { return soon }
        return max(soon, span.until)
    }

    /// Depois de um toque que mexeu no timer, com o app aberto.
    func follow() {
        Task {
            await store.settle() // antes de trocar de app, a Ilha já mostra o timer
            if let s = store.data.session, let span = store.data.quietNow(Date()) {
                if !covers(s) { await run(.init(activity: span.activity.id, label: span.activity.label, until: span.until), .start) }
            } else if let old = remaining { await stop(old) }
        }
    }

    func test(_ a: RotinaCore.Category) { Task { await run(.init(activity: a.id, label: a.label, until: Date()), .test) } }

    func stop(_ old: Request) async {
        current = nil
        await run(old, .stop)
    }

    /// O app voltou para a frente.
    func opened() {
        let waiting = sent?.id
        Task {
            try? await Task.sleep(for: .seconds(1)) // a resposta do atalho chega junto
            if sent?.id == waiting { sent = nil } // voltou sem resposta; um pedido feito depois segue valendo
            if sent != nil { return }
            if let c = current, c.until <= Date() { current = nil }
            leftover = remaining
        }
    }

    func keepLeftover() { current = nil; leftover = nil }

    private var remaining: Request? {
        guard let c = current, c.until.timeIntervalSinceNow > 90, store.data.session?.category.id != c.activity else { return nil }
        return c
    }

    private func run(_ request: Request, _ purpose: Purpose) async {
        // Vindo da Ilha ou de um aviso, o app ainda está abrindo.
        for _ in 0..<30 where UIApplication.shared.applicationState != .active { try? await Task.sleep(for: .milliseconds(100)) }
        guard UIApplication.shared.applicationState == .active else { return }
        var c = URLComponents()
        c.scheme = "shortcuts"; c.host = "x-callback-url"; c.path = "/run-shortcut"
        c.queryItems = [.init(name: "name", value: Self.shortcut(request.label))]
            + ["success", "cancel", "error"].map { .init(name: "x-\($0)", value: "rotinapessoal://atalho/\($0)") }
        c.percentEncodedQuery = c.percentEncodedQuery?.replacingOccurrences(of: "+", with: "%2B")
        guard let url = c.url else { return }
        sent = Sent(request: request, purpose: purpose)
        if await !UIApplication.shared.open(url) {
            sent = nil
            message = "Não consegui abrir o app Atalhos. Confira se ele está instalado."
        }
    }

    /// A volta do app Atalhos.
    func answered(_ result: String) {
        guard let done = sent else { return }
        let request = done.request
        sent = nil
        switch (result, done.purpose) {
        case ("success", .start): current = request
        case ("success", .test):
            store.apply { d, _, _ in if d.quiet[request.activity] == nil { d.quiet[request.activity] = QuietRule() } }
            message = "Funcionou. O Foco ligou e se desliga em um minuto. Daqui em diante, ele liga junto com o timer de \(request.label)."
        case ("error", _):
            message = "O atalho “\(Self.shortcut(request.label))” não rodou. Confira se ele existe no app Atalhos com esse nome exato."
        default: break
        }
    }
}

/// A peça que entra no atalho da pessoa, antes de "Definir Foco".
struct FocusEndIntent: AppIntent {
    static var title: LocalizedStringResource = "Fim do foco"
    static var description = IntentDescription("Diz até quando vai o timer que está correndo no Prumo. Use na ação de definir o Foco.")

    @MainActor
    func perform() async throws -> some IntentResult & ReturnsValue<Date> { .result(value: FocusMode.shared.end) }
}

/// Avisos do Foco. Vão na tela que estiver por cima: a folha aberta ou, sem folha, o app.
struct FocusAlerts: ViewModifier {
    var isTop: Bool
    private let focus = FocusMode.shared

    func body(content: Content) -> some View {
        content
            .alert("Foco", isPresented: Binding(get: { isTop && focus.message != nil }, set: { if !$0 { focus.message = nil } })) {
                Button("OK", role: .cancel) {}
            } message: { Text(focus.message ?? "") }
            .alert("O Foco continua ligado", isPresented: Binding(get: { isTop && focus.leftover != nil }, set: { if !$0 { focus.leftover = nil } }), presenting: focus.leftover) { old in
                Button("Desligar") { Task { await focus.stop(old) } }
                Button("Deixar", role: .cancel) { focus.keepLeftover() }
            } message: { old in Text("O timer de \(old.label) terminou antes, e o Foco iria até \(old.until.hhmm).") }
    }
}
