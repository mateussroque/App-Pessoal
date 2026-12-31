import XCTest
@testable import RotinaCore

/// Mesmos casos de RepeteTest.kt.
final class RepeatTests: XCTestCase {
    private let clock = DayClock(timeZone: TimeZone(identifier: "America/Sao_Paulo")!)
    private func task(_ due: DayKey, _ repeats: TaskRepeat) -> WorkTask {
        WorkTask(id: UUID(uuidString: "00000000-0000-4000-8000-0000000000FF")!, title: "Pagar", dueDay: due, dueMinute: 540, repeats: repeats, createdAt: clock.date("2026-01-01", minute: 600))
    }
    private func next(_ due: DayKey, _ today: DayKey, _ repeats: TaskRepeat) -> DayKey? {
        task(due, repeats).next(today, clock, clock.date(today, minute: 600))?.dueDay
    }

    func testWhenItComesBack() {
        XCTAssertEqual(next("2026-12-28", "2026-12-28", .daily), "2026-12-29")
        XCTAssertEqual(next("2026-12-20", "2026-12-28", .daily), "2026-12-29") // atrasada: uma só
        XCTAssertEqual(next("2027-01-01", "2026-12-31", .workdays), "2027-01-04")
        XCTAssertEqual(next("2026-12-31", "2026-12-28", TaskRepeat(days: [5])), "2027-01-07") // feita antes da hora
        XCTAssertEqual(next("2026-12-05", "2026-12-28", .monthly), "2027-01-05")
        XCTAssertEqual(next("2026-12-28", "2026-12-28", .yearly), "2027-12-28")
        // Dia 31: fevereiro tem 28 e março volta ao 31.
        var t = task("2027-01-31", .monthly), days: [DayKey?] = []
        for _ in 0..<3 { t = t.next(t.dueDay!, clock, t.createdAt)!; days.append(t.dueDay) }
        XCTAssertEqual(days, ["2027-02-28", "2027-03-31", "2027-04-30"])
        XCTAssertEqual(next("2027-02-28", "2027-02-28", .monthly), "2027-03-28")
    }

    func testDoneCreatesTheNextAndUndoRemovesIt() {
        let now = clock.date("2026-12-28", minute: 600), t = task("2026-12-28", .daily)
        var d = AppData()
        d.tasks = [t]
        d.setTask(t.id, done: true, now, clock)
        XCTAssertEqual(d.tasks.map(\.dueDay), ["2026-12-28", "2026-12-29"])
        XCTAssertEqual(d.tasks[1].id.uuidString, "00000000-0000-4000-8000-000000000100")
        var again = d
        again.setTask(t.id, done: true, now, clock)
        XCTAssertEqual(again, d)
        again.setTask(t.id, done: false, now, clock)
        XCTAssertEqual(again.tasks, [t])
        // As concluídas antigas saem, para a lista não crescer para sempre.
        d.setTask(d.tasks[1].id, done: true, clock.date("2027-03-10", minute: 600), clock)
        XCTAssertEqual(d.tasks.count, 2)
        var weekly = task("2026-12-28", TaskRepeat(days: [2]))
        weekly.setDay("2026-12-30", clock)
        XCTAssertEqual(weekly.repeats, TaskRepeat(days: [4]))
    }
}
