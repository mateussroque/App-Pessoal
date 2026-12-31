import XCTest
@testable import RotinaCore

/// Mesmos casos de PassosTest.kt.
final class StepsTests: XCTestCase {
    private let clock = DayClock(timeZone: TimeZone(identifier: "America/Sao_Paulo")!)
    private let day = "2026-12-28"
    private func at(_ minute: Int, _ second: Int = 0) -> Date { clock.date(day, minute: 7 * 60 + minute).addingTimeInterval(Double(second)) }
    private let block = RoutineBlock(title: "Manhã", category: .treino, startMinute: 420, durationMinutes: 15,
                                     steps: ["Alongar 5 min", "Banho 10 min", "Arrumar a mochila", "Café 90 s"])
    private var started: AppData {
        var d = AppData()
        d.onboarded = true
        d.blocks = [block]
        d.settings.waterReminders = false
        d.settings.dailySummaries = false
        d.startSession(block: block, at(0), clock)
        return d
    }
    private func step(_ d: AppData, _ minute: Int, _ second: Int = 0) -> String? {
        d.stepClock(at(minute, second), clock).map { "\($0.text) \($0.remaining.map { String(Int($0)) } ?? "null")" }
    }

    func testStepOnTheIsland() {
        var d = started
        XCTAssertEqual(d.stepLine(at(4), clock), "Alongar 5 min, até 07:05")
        d.advanceSteps(at(15, 20), clock)
        XCTAssertEqual(d.stepLine(at(15, 20), clock), "Arrumar a mochila, até 07:16")
    }

    func testTimeInTheStepText() {
        let cases: [(String, Int?)] = [
            ("Alongar 5 min", 300), ("Prancha 30s", 30), ("10 minutos de leitura", 600), ("Yoga 1h", 3600), ("Pausa 45 seg", 45),
            ("Supino 4x10", nil), ("Prancha 3x30s", nil), ("Prancha 3 x 30 s", nil), ("Correr 5 km", nil), ("Ver 2 séries", nil), ("Bater 0 min", nil),
            ("Descanso 1,5 min", nil), ("Sentar 20 MIN", 1200),
            ("Ligar às 18h", nil), ("Ligar às 2h", nil), ("Remédio 8h", nil), ("Caminhada de 1h", 3600), ("Caminhar 1h30", 5400), ("Caminhar 1h30min", 5400),
            ("Yoga 1 h e 15 min", 4500), ("Prancha 1 min 30 s", 90), ("Prancha 1min30", 90), ("Ler 30 min 2 capítulos", 1800)]
        for (text, seconds) in cases { XCTAssertEqual(stepSeconds(text), seconds, text) }
    }

    func testOneStepAtATime() {
        XCTAssertEqual(started.session!.plannedSeconds, 990, "a soma dos passos passa do bloco")
        XCTAssertEqual(step(started, 4), "Alongar 5 min 60")
        var early = started
        early.tapStep(0, at(4), clock)
        XCTAssertEqual(step(early, 4), "Banho 10 min 600")
        XCTAssertEqual(step(early, 14), "Banho 10 min 0")
        var alone = started
        alone.advanceSteps(at(15, 20), clock)
        XCTAssertEqual(alone.log(day).stepsDone[block.id], [0, 1])
        XCTAssertEqual(step(alone, 15, 20), "Arrumar a mochila null")
        alone.tapStep(2, at(16), clock)
        XCTAssertEqual(step(alone, 16), "Café 90 s 90")
        var paused = started
        paused.togglePause(at(2))
        paused.advanceSteps(at(9), clock)
        XCTAssertEqual(step(paused, 9), "Alongar 5 min 180")
        paused.togglePause(at(9))
        XCTAssertEqual(step(paused, 9), "Alongar 5 min 180")
    }

    func testTellsWhenTheStepChanges() {
        func plan(_ d: AppData, _ minute: Int) -> [String] {
            ReminderPlanner.plan(d, clock, now: at(minute)).filter { $0.kind == .stepEnd }.map { "\($0.title) \(Int($0.date.timeIntervalSince(at(0))))" }
        }
        XCTAssertEqual(plan(started, 0), ["Banho 10 min 300", "Arrumar a mochila 900"])
        var early = started
        early.tapStep(0, at(4), clock)
        XCTAssertEqual(plan(early, 4), ["Arrumar a mochila 840"])
        early.togglePause(at(5))
        XCTAssertEqual(plan(early, 5), [])
    }
}
