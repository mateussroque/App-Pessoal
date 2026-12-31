import XCTest
@testable import RotinaCore

/// Mesmos casos de AjusteTest.kt.
final class AdjustTests: XCTestCase {
    private let clock = DayClock(timeZone: TimeZone(identifier: "America/Sao_Paulo")!)
    private let day = "2026-12-28"
    private func at(_ hhmm: Int) -> Date { clock.date(day, minute: hhmm / 100 * 60 + hhmm % 100) }
    private static func block(_ title: String, _ start: Int, _ minutes: Int, _ c: RotinaCore.Category = .estudo) -> RoutineBlock {
        RoutineBlock(title: title, category: c, startMinute: start / 100 * 60 + start % 100, durationMinutes: minutes)
    }
    private let work = block("Trabalho", 900, 540, .trabalho), lunch = block("Almoço", 1200, 60, .refeicao), call = block("Reunião", 1000, 30, .trabalho)
    private let gym = block("Treino", 1815, 60, .treino), music = block("Música", 1815, 60)
    private let dinner = block("Jantar", 1930, 40, .refeicao), study = block("Estudo", 2100, 50)
    private func data(_ blocks: [RoutineBlock]? = nil) -> AppData {
        var d = AppData()
        d.onboarded = true
        d.blocks = blocks ?? [work, lunch, call, gym, music, dinner, study]
        return d
    }

    func testPushesOnlyWhatIsNeeded() {
        var d = data()
        XCTAssertEqual(shiftsText(d.pushed(by: gym.id, to: 19 * 60 + 15, on: day, clock)), "Música às 19:15\nJantar às 20:15")
        XCTAssertEqual(d.pushed(by: lunch.id, to: 13 * 60, on: day, clock), [], "o expediente fica no lugar")
        XCTAssertEqual(d.pushed(by: gym.id, to: 18 * 60, on: day, clock), [], "mais cedo não empurra ninguém")
        let late = d.pushed(by: gym.id, to: 23 * 60, on: day, clock)
        XCTAssertEqual(shiftsText(late), "Música às 23:00\nJantar às 00:00\nEstudo às 00:40")
        d.setStatus(dinner.id, .done, on: day)
        XCTAssertEqual(shiftsText(d.pushed(by: gym.id, to: 19 * 60 + 15, on: day, clock)), "Música às 19:15")
        d.move(late, on: day)
        XCTAssertEqual(d.log(day).moves[dinner.id], 0)
    }

    func testFindsAFreeTime() {
        let d = data()
        XCTAssertEqual(d.freeMinute(50, after: 18 * 60, on: day, clock), 20 * 60 + 10)
        XCTAssertEqual(d.freeMinute(15, after: 17 * 60, on: day, clock), 18 * 60)
        XCTAssertEqual(d.freeMinute(30, after: 20 * 60, on: day, clock, busy: [20 * 60...20 * 60 + 40]), 21 * 60 + 50)
        XCTAssertNil(d.freeMinute(120, after: 18 * 60, on: day, clock))
    }

    func testAnEventThroughTheNightTakesOnlyTodaysPart() {
        let yesterday = clock.adding(-1, to: day), tomorrow = clock.adding(1, to: day)
        XCTAssertEqual(clock.busy(clock.date(yesterday, minute: 22 * 60), clock.date(day, minute: 12 * 60), on: day), 240...720)
        XCTAssertEqual(clock.busy(clock.date(day, minute: 22 * 60), clock.date(tomorrow, minute: 12 * 60), on: day), 22 * 60...28 * 60)
        XCTAssertEqual(clock.busy(clock.date(day, minute: 60), clock.date(day, minute: 120), on: day), 60...120) // 01:00 da madrugada ainda é hoje
        XCTAssertNil(clock.busy(clock.date(tomorrow, minute: 600), clock.date(tomorrow, minute: 660), on: day))
        // 03:57: não sobra dia, e o horário não pode dar a volta para a manhã que já passou.
        var d = data()
        d.settings.sleepMinute = 239
        XCTAssertNil(d.freeMinute(30, after: 1677 + 5, on: day, clock))
    }

    func testFitsWhatWasMissed() {
        var d = data()
        XCTAssertEqual(d.fitMissed(at(1920), clock).first?.minute, 20 * 60 + 10)
        XCTAssertEqual(shiftsText(d.fitMissed(at(1310), clock)), "Reunião às 13:15")
        d.move(d.fitMissed(at(1310), clock), on: day)
        XCTAssertEqual(d.fitMissed(at(1311), clock), [])
        let two = data([Self.block("A", 800, 60), Self.block("B", 900, 60), Self.block("C", 1500, 60)])
        XCTAssertEqual(shiftsText(two.fitMissed(at(1300), clock)), "A às 13:05\nB às 16:00")
    }
}
