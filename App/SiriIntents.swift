import AppIntents
import RotinaCore

enum FocusKind: String, AppEnum {
    case estudo, treino, trabalho, pessoal
    static var typeDisplayRepresentation: TypeDisplayRepresentation = "Tipo"
    static var caseDisplayRepresentations: [FocusKind: DisplayRepresentation] = [
        .estudo: "Estudo", .treino: "Treino", .trabalho: "Trabalho", .pessoal: "Pessoal",
    ]
    var category: RotinaCore.Category { RotinaCore.Category.builtIn.first { $0.id == rawValue }! }
}

struct StartFocusIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Iniciar foco"
    static var description = IntentDescription("Começa um timer e mostra na Ilha Dinâmica.")

    @Parameter(title: "Tipo", default: .estudo) var kind: FocusKind
    @Parameter(title: "Minutos", default: 25, inclusiveRange: (1, 240)) var minutes: Int

    @MainActor
    func perform() async throws -> some IntentResult & ProvidesDialog {
        let c = kind.category, m = minutes
        await Store.shared.apply { d, now, clock in
            // Se for a hora de um bloco desse tipo, a sessão já vale por ele.
            let block = d.currentBlock(now, clock).flatMap { $0.category == c ? $0 : nil }
            d.startSession(title: block?.title ?? c.label, category: c, minutes: m, blockID: block?.id, now, clock)
        }.value
        return .result(dialog: "\(c.label) por \(m) minutos. Valendo!")
    }
}

struct StartDayIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Começar meu dia"
    static var description = IntentDescription("Mostra a rotina na Ilha Dinâmica e atualiza os lembretes. Ideal para uma automação ao desligar o alarme.")

    @MainActor
    func perform() async throws -> some IntentResult & ProvidesDialog {
        await Store.shared.apply { d, _, _ in d.settings.islandDay = true }.value
        return .result(dialog: "\(nextText())")
    }
}

struct WhatsNextIntent: AppIntent {
    static var title: LocalizedStringResource = "O que vem agora"
    static var description = IntentDescription("Diz o bloco atual ou o próximo da rotina.")

    @MainActor
    func perform() async throws -> some IntentResult & ProvidesDialog { .result(dialog: "\(nextText())") }
}

struct AddTaskIntent: AppIntent {
    static var title: LocalizedStringResource = "Adicionar tarefa"
    static var description = IntentDescription("Cria uma tarefa. Entende o dia e a hora: \u{201C}dentista sexta às 15h\u{201D}.")

    @Parameter(title: "Tarefa", requestValueDialog: "Qual é a tarefa?") var name: String

    @MainActor
    func perform() async throws -> some IntentResult & ProvidesDialog {
        let text = name
        let store = Store.shared
        let told = SpokenTask(hearing: text, today: store.today, nowMinute: store.clock.minute(of: Date()), store.clock)
        guard !told.title.isEmpty else { return .result(dialog: "Não entendi a tarefa.") }
        await store.apply { d, now, _ in
            d.addTask(told.title, due: told.day ?? store.today, now)
            d.tasks[d.tasks.count - 1].dueMinute = told.minute
            d.tasks[d.tasks.count - 1].important = told.important
            d.tasks[d.tasks.count - 1].repeats = told.repeats
            d.tasks[d.tasks.count - 1].items = told.items.isEmpty ? nil : told.items.map { TaskItem(text: $0) }
        }.value
        let day = store.clock.midnight(told.day ?? store.today).formatted(.dateTime.weekday(.wide).day().month(.wide).locale(ptBR))
        let when = (told.day ?? store.today) == store.today ? "hoje" : day
        let time = told.minute.map { ", às \(hhmm($0))" } ?? ""
        let again = told.repeats.map { ". Repete: \($0.text.lowercased())" } ?? ""
        return .result(dialog: "Tarefa para \(when)\(time): \(told.title)\(again).")
    }
}

struct DoneIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Terminei"
    static var description = IntentDescription("Conclui o timer ou marca como feito o bloco de agora.")

    @MainActor
    func perform() async throws -> some IntentResult & ProvidesDialog {
        let store = Store.shared
        if let s = store.data.session {
            await Actions.session(.finish)
            // O timer não conclui a tarefa, nem uma rodada conclui o expediente.
            let done = s.taskID == nil && (s.blockID.map { store.data.status($0, on: store.clock.key(for: s.startedAt)) != nil } ?? true)
            return .result(dialog: "\(s.title): \(done ? "concluído" : "timer concluído"). \(nextText())")
        }
        guard let b = store.data.currentBlock(Date(), store.clock) else { return .result(dialog: "Nada em andamento. \(nextText())") }
        await Actions.complete(b.id)
        return .result(dialog: "\(b.title): feito. \(nextText())")
    }
}

struct DayNoteIntent: AppIntent {
    static var title: LocalizedStringResource = "Anotar meu dia"
    static var description = IntentDescription("Guarda uma linha sobre o dia. Se já houver uma nota, continua nela.")

    @Parameter(title: "Nota", requestValueDialog: "Como foi o dia?") var text: String

    @MainActor
    func perform() async throws -> some IntentResult & ProvidesDialog {
        let new = text
        await Store.shared.apply { d, now, clock in
            let key = clock.key(for: now), old = d.log(key).note
            d.setNote(old.isEmpty ? new : old + "\n" + new, on: key)
        }.value
        return .result(dialog: "Anotado.")
    }
}

@MainActor
private func nextText() -> String {
    let store = Store.shared, now = Date()
    let also = store.data.alongside(now, store.clock).map { " \($0)" } ?? ""
    if let b = store.data.currentBlock(now, store.clock) { return "Agora: \(b.title)\(also), até \(hhmm((b.startMinute + b.durationMinutes) % 1440))." }
    if let b = store.data.nextBlock(now, store.clock) { return "Próximo: \(b.title)\(also), às \(hhmm(b.startMinute))." }
    return "Nada mais na rotina de hoje."
}

struct RotinaShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(intent: LogWaterIntent(),
                    phrases: ["Registrar água no \(.applicationName)", "Bebi água no \(.applicationName)"],
                    shortTitle: "Registrar água", systemImageName: "drop.fill")
        AppShortcut(intent: StartFocusIntent(),
                    phrases: ["Iniciar foco no \(.applicationName)", "Iniciar \(\.$kind) no \(.applicationName)"],
                    shortTitle: "Iniciar foco", systemImageName: "timer")
        AppShortcut(intent: WhatsNextIntent(),
                    phrases: ["O que vem agora no \(.applicationName)", "Próximo bloco no \(.applicationName)"],
                    shortTitle: "O que vem agora", systemImageName: "calendar.day.timeline.left")
        AppShortcut(intent: AddTaskIntent(),
                    phrases: ["Adicionar tarefa no \(.applicationName)", "Nova tarefa no \(.applicationName)"],
                    shortTitle: "Adicionar tarefa", systemImageName: "checklist")
        AppShortcut(intent: StartDayIntent(),
                    phrases: ["Começar meu dia no \(.applicationName)"],
                    shortTitle: "Começar meu dia", systemImageName: "sun.max.fill")
        AppShortcut(intent: DoneIntent(),
                    phrases: ["Terminei no \(.applicationName)", "Concluir no \(.applicationName)"],
                    shortTitle: "Terminei", systemImageName: "checkmark.circle.fill")
        AppShortcut(intent: DayNoteIntent(),
                    phrases: ["Anotar meu dia no \(.applicationName)"],
                    shortTitle: "Anotar meu dia", systemImageName: "square.and.pencil")
    }
}
