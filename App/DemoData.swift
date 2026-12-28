#if DEBUG
import Foundation
import RotinaCore

/// Dados fictícios para os testes de interface (`-uiDemo`). Não entra na versão instalada.
@MainActor
enum DemoData {
    static func seedIfAsked() {
        guard ProcessInfo.processInfo.arguments.contains("-uiDemo") else { return }
        Store.shared.apply { d, now, clock in
            let m = clock.minute(of: now)
            func t(_ delta: Int) -> Int { ((m + delta) / 5 * 5 + 1440) % 1440 }
            d = AppData()
            d.onboarded = true
            d.blocks = [
                RoutineBlock(title: "Café da manhã", category: .refeicao, startMinute: t(-180), durationMinutes: 30),
                RoutineBlock(title: "Prioridades do trabalho", category: .trabalho, startMinute: t(-120), durationMinutes: 50),
                RoutineBlock(title: "Estudo", category: .estudo, startMinute: t(-10), durationMinutes: 50, steps: ["Revisar anotações", "Resolver exercícios"]),
                RoutineBlock(title: "Almoço", category: .refeicao, startMinute: t(60), durationMinutes: 45),
                RoutineBlock(title: "Treino A", category: .treino, startMinute: t(120), durationMinutes: 60, steps: ["Supino 4x10", "Remada 4x10", "Ombro 3x12"]),
            ]
            let key = clock.key(for: now)
            d.setStatus(d.blocks[0].id, .done, on: key)
            d.setStatus(d.blocks[1].id, .done, on: key)
            d.addWater(500, now, clock)
            d.addWater(250, now, clock)
            d.addTask("Enviar relatório semanal", due: key, now)
            d.tasks[0].important = true
            d.addTask("Responder e-mails pendentes", due: key, now)
            d.addTask("Organizar apresentação", due: clock.adding(1, to: key), now)
        }
    }
}
#endif
