#if DEBUG
import Foundation
import RotinaCore

/// Dados fictícios para os testes de interface. Não entram na versão instalada.
@MainActor
enum DemoData {
    static func seedIfAsked() {
        let args = ProcessInfo.processInfo.arguments
        if args.contains("-uiDemo") { relative() }
        if args.contains("-uiDia") { realisticDay() }
        if args.contains("-uiSoon") { soon() }
        if args.contains("-uiFim") {
            Store.shared.apply { d, now, clock in d.startSession(title: "Inglês", category: .estudo, minutes: 25, now.addingTimeInterval(-1600), clock) }
        }
        if args.contains("-uiCopias") { Store.shared.pretendCopies() }
        if args.contains("-uiFoco") { Store.shared.apply { d, _, _ in d.quiet["estudo"] = QuietRule() } }
    }

    /// Uma pasta com a rotina de outro aparelho, no lugar da nuvem.
    static let cloud: URL? = {
        guard ProcessInfo.processInfo.arguments.contains("-uiNuvem") else { return nil }
        let root = URL.documentsDirectory.appendingPathComponent("nuvem"), dir = root.appendingPathComponent(AppInfo.name)
        try? FileManager.default.removeItem(at: root)
        var pc = SyncFile(device: "PC000001", name: "PC", data: Store.shared.data)
        pc.data.blocks.append(RoutineBlock(title: "Violão", category: .estudo, startMinute: 1200, durationMinutes: 45))
        pc.markAll(Date())
        do {
            try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
            try JSONEncoder().encode(pc).write(to: dir.appendingPathComponent("prumo-PC000001.json"))
        } catch { assertionFailure("\(error)") }
        return root
    }()

    /// Blocos em volta do horário atual.
    private static func relative() {
        Store.shared.apply { d, now, clock in
            let m = clock.minute(of: now)
            func t(_ delta: Int) -> Int { ((m + delta) / 5 * 5 + 1440) % 1440 }
            d = AppData()
            d.onboarded = true
            d.blocks = [
                RoutineBlock(title: "Café da manhã", category: .refeicao, startMinute: t(-180), durationMinutes: 30),
                RoutineBlock(title: "Prioridades do trabalho", category: .trabalho, startMinute: t(-120), durationMinutes: 50),
                RoutineBlock(title: "Estudo", category: .estudo, startMinute: t(-10), durationMinutes: 50, steps: ["Revisar anotações 10 min", "Resolver exercícios 30 min"]),
                RoutineBlock(title: "Almoço", category: .refeicao, startMinute: t(60), durationMinutes: 45),
                RoutineBlock(title: "Treino A", category: .treino, startMinute: t(120), durationMinutes: 60, steps: ["Supino 4x10", "Remada 4x10", "Ombro 3x12"]),
            ]
            let key = clock.key(for: now)
            d.setStatus(d.blocks[0].id, .done, on: key)
            d.setStatus(d.blocks[1].id, .done, on: key)
            d.addWater(500, now, clock)
            d.addWater(250, now, clock)
            tasks(&d, now, clock)
        }
    }

    /// Dia comum com seis dias de histórico. O teste escolhe a hora pelo fuso (variável TZ).
    private static func realisticDay() {
        Store.shared.apply { d, now, clock in
            d = AppData()
            d.onboarded = true
            d.blocks = Starter.blocks(wake: 390, sleep: 1350, categories: Set(RotinaCore.Category.builtIn))
            for i in d.blocks.indices {
                d.blocks[i].weekdays = Set(1...7)
                if d.blocks[i].category == .treino { d.blocks[i].steps = ["Aquecer 5 min", "Supino 4x10", "Remada 4x10"] }
            }
            let today = clock.key(for: now)
            for back in (0...6).reversed() {
                let key = clock.adding(-back, to: today)
                let blocks = d.blocks(on: key, clock)
                d.refreshPlan(clock.date(key, minute: 720), clock)
                for (i, b) in blocks.enumerated() {
                    let start = clock.date(key, minute: b.startMinute)
                    guard start.addingTimeInterval(Double(b.durationMinutes) * 60) <= now, b.title != "Lanche", (i + back) % 4 != 0 || back == 0 else { continue }
                    d.setStatus(b.id, .done, on: key)
                    if b.category.hasTimer { d.days[key]!.sessions.append(SessionRecord(title: b.title, category: b.category, minutes: b.durationMinutes, at: b.category == .treino ? start.addingTimeInterval(70 * 60) : start)) }
                }
                for cup in 0..<(back == 4 ? 4 : 7) {
                    let at = clock.date(key, minute: 420 + cup * 120)
                    if at <= now { d.addWater(250, at, clock) }
                }
            }
            d.setGoal(300, for: .estudo); d.setGoal(180, for: .treino)
            d.setNote("Treino mais leve, joelho incomodando. Estudo rendeu.", on: clock.adding(-1, to: today))
            d.setNote("Reunião atrasou tudo, mas almocei na hora.", on: clock.adding(-4, to: today))
            tasks(&d, now, clock)
        }
    }

    /// Um lembrete no próximo minuto, para testar a notificação de verdade.
    private static func soon() {
        Store.shared.apply { d, now, clock in
            d = AppData()
            d.onboarded = true
            d.settings.waterReminders = false
            d.settings.dailySummaries = false
            let next = clock.minute(of: now.addingTimeInterval(75))
            d.blocks = [RoutineBlock(title: "Alongar", category: .pessoal, startMinute: next, durationMinutes: 10, reminderLead: 0)]
        }
    }

    private static func tasks(_ d: inout AppData, _ now: Date, _ clock: DayClock) {
        let key = clock.key(for: now)
        d.addTask("Enviar relatório semanal", due: key, now)
        d.tasks[0].important = true
        d.tasks[0].repeats = TaskRepeat(days: [clock.weekday(key)])
        d.addTask("Responder e-mails pendentes", due: key, now)
        d.addTask("Organizar apresentação", due: clock.adding(1, to: key), now)
        d.tasks[d.tasks.count - 1].items = [TaskItem(text: "Roteiro", done: true), TaskItem(text: "Slides"), TaskItem(text: "Ensaiar em voz alta")]
    }
}
#endif
