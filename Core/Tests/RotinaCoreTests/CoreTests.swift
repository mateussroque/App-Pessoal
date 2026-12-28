import XCTest
@testable import RotinaCore

final class CoreTests: XCTestCase {
    let clock = DayClock(timeZone: TimeZone(identifier: "America/Sao_Paulo")!)
    let day = "2026-12-28" // segunda-feira

    func at(_ h: Int, _ m: Int = 0) -> Date { clock.date(day, minute: h * 60 + m) }

    func base() -> AppData {
        var d = AppData()
        d.onboarded = true
        d.settings.dailySummaries = false
        d.settings.waterReminders = false
        d.settings.followUps = false
        return d
    }

    // MARK: Dia lógico

    func testDayTurnsAtFour() {
        XCTAssertEqual(clock.key(for: at(23, 59)), day)
        XCTAssertEqual(clock.key(for: at(2)), day, "02:00 ainda pertence ao dia anterior")
        XCTAssertEqual(clock.key(for: at(2).addingTimeInterval(2 * 3600)), "2026-12-29")
        XCTAssertGreaterThan(at(0, 30), at(23))
        XCTAssertEqual(clock.weekday(day), 2)
        XCTAssertEqual(clock.adding(4, to: day), "2027-01-01")
    }

    func testLateBlockSortsLast() {
        var d = base()
        d.blocks = [RoutineBlock(title: "Leitura", category: .pessoal, startMinute: 30, durationMinutes: 20),
                    RoutineBlock(title: "Jantar", category: .refeicao, startMinute: 1200, durationMinutes: 30)]
        XCTAssertEqual(d.blocks(on: day, clock).map(\.title), ["Jantar", "Leitura"])
    }

    // MARK: Blocos

    func testCurrentAndNext() {
        var d = base()
        let a = RoutineBlock(title: "A", category: .estudo, startMinute: 600, durationMinutes: 60)
        let b = RoutineBlock(title: "B", category: .treino, startMinute: 720, durationMinutes: 60)
        let sabado = RoutineBlock(title: "C", category: .treino, weekdays: [7], startMinute: 610, durationMinutes: 60)
        d.blocks = [b, a, sabado]
        XCTAssertEqual(d.currentBlock(at(10, 30), clock)?.title, "A")
        XCTAssertEqual(d.nextBlock(at(10, 30), clock)?.title, "B")
        XCTAssertNil(d.currentBlock(at(11), clock))
        d.setStatus(a.id, .done, on: day)
        XCTAssertNil(d.currentBlock(at(10, 30), clock))
    }

    func testLitros() {
        XCTAssertEqual([250, 1000, 1500, 1750, 2000, 10000].map(litros), ["250 ml", "1 L", "1,5 L", "1,75 L", "2 L", "10 L"])
    }

    func testBlocksCreatedLateStartNextTime() {
        var d = base()
        d.blocks = Starter.blocks(wake: 390, sleep: 1350, categories: [.refeicao], createdAt: at(17))
        XCTAssertEqual(d.blocks(on: day, clock).map(\.title), ["Jantar"])
        XCTAssertEqual(d.blocks(on: "2026-12-29", clock).count, 4)
    }

    // MARK: Sessão

    func testSessionPauseExtendAndFinish() {
        var d = base()
        let b = RoutineBlock(title: "Estudo", category: .estudo, startMinute: 600, durationMinutes: 50)
        d.blocks = [b]
        d.startSession(block: b, at(10), clock)
        d.togglePause(at(10, 10))
        XCTAssertEqual(d.session!.remaining(at(10, 30)), 40 * 60)
        d.togglePause(at(10, 30))
        XCTAssertEqual(d.session!.endDate, at(11, 10))
        XCTAssertTrue(d.session!.isOver(at(12)))
        d.extendSession(minutes: 5, at(12))
        XCTAssertEqual(d.session!.endDate, at(12, 5), "continuar depois do fim conta a partir de agora")
        d.endSession(completed: true, at(15), clock)
        XCTAssertNil(d.session)
        XCTAssertEqual(d.log(day).sessions.first?.minutes, 55, "esquecer ligado não infla o tempo")
        XCTAssertEqual(d.status(b.id, on: day), .done)
    }

    func testNewSessionLogsPreviousWithoutCompleting() {
        var d = base()
        let b = RoutineBlock(title: "Estudo", category: .estudo, startMinute: 600, durationMinutes: 50)
        d.blocks = [b]
        d.startSession(block: b, at(10), clock)
        d.startSession(title: "Foco", category: .trabalho, minutes: 25, at(10, 20), clock)
        XCTAssertEqual(d.log(day).sessions.first?.minutes, 20)
        XCTAssertNil(d.status(b.id, on: day))
        XCTAssertEqual(d.session?.title, "Foco")
    }

    func testShortSessionIsNotLogged() {
        var d = base()
        d.startSession(title: "Foco", category: .trabalho, minutes: 25, at(10), clock)
        d.endSession(completed: false, at(10).addingTimeInterval(30), clock)
        XCTAssertTrue(d.log(day).sessions.isEmpty)
    }

    // MARK: Progresso

    func testScoreKeepsHistoryAfterRoutineChanges() {
        var d = base()
        let a = RoutineBlock(title: "A", category: .refeicao, startMinute: 600, durationMinutes: 30)
        let b = RoutineBlock(title: "B", category: .refeicao, startMinute: 700, durationMinutes: 30)
        d.blocks = [a, b]
        d.refreshPlan(at(9), clock)
        d.setStatus(a.id, .done, on: day)
        d.setStatus(b.id, .offPlan, on: day)
        d.addWater(1000, at(9), clock)
        XCTAssertEqual(d.score(day)!, (1 + 0.5 + 0.5) / 3, accuracy: 0.001)
        d.blocks = []
        d.refreshPlan(at(9).addingTimeInterval(86_400), clock)
        XCTAssertEqual(d.score(day)!, 2.0 / 3, accuracy: 0.001)
    }

    func testStreakIgnoresUnfinishedToday() {
        var d = base()
        for i in 0..<4 {
            let t = at(9).addingTimeInterval(Double(-i) * 86_400)
            d.refreshPlan(t, clock)
            if i == 1 || i == 2 { d.addWater(2000, t, clock) }
        }
        XCTAssertEqual(d.streak(at(9), clock), 2)
        d.addWater(2000, at(10), clock)
        XCTAssertEqual(d.streak(at(11), clock), 3)
    }

    // MARK: Lembretes

    func testDoneAndRunningBlocksAreSilent() {
        var d = base()
        d.settings.followUps = true
        let a = RoutineBlock(title: "A", category: .estudo, startMinute: 600, durationMinutes: 60, reminderLead: 10)
        d.blocks = [a]
        func today(_ now: Date) -> [PlannedNotification] {
            ReminderPlanner.plan(d, clock, now: now).filter { $0.day == day && $0.kind != .renew }
        }
        XCTAssertEqual(today(at(9)).map(\.date), [at(9, 50), at(11)])
        d.startSession(block: a, at(9, 30), clock)
        XCTAssertEqual(today(at(9, 31)).map(\.kind), [.sessionEnd])
        d.endSession(completed: true, at(10), clock)
        XCTAssertTrue(today(at(10, 1)).isEmpty)
    }

    func testMealNotifiesOnlyOnce() {
        var d = base()
        d.settings.followUps = true
        d.blocks = [RoutineBlock(title: "Almoço", category: .refeicao, startMinute: 720, durationMinutes: 30, reminderLead: 0)]
        XCTAssertEqual(ReminderPlanner.plan(d, clock, now: at(9)).filter { $0.day == day }.map(\.kind), [.meal])
    }

    func testSnoozeReplacesReminder() {
        var d = base()
        let a = RoutineBlock(title: "Almoço", category: .refeicao, startMinute: 720, durationMinutes: 30, reminderLead: 0)
        d.blocks = [a]
        d.snooze(a.id, minutes: 10, on: day, at(12))
        let n = ReminderPlanner.plan(d, clock, now: at(12, 1)).filter { $0.day == day }
        XCTAssertEqual(n.map(\.date), [at(12, 10)])
        XCTAssertEqual(n.first?.kind, .meal)
    }

    func testWaterCountsFromLastDrinkAndStopsAtGoal() {
        var d = base()
        d.settings.waterReminders = true
        d.addWater(250, at(10, 10), clock)
        func water() -> [PlannedNotification] {
            ReminderPlanner.plan(d, clock, now: at(10, 11)).filter { $0.kind == .water && $0.day == day }
        }
        XCTAssertEqual(water().first?.date, at(11, 40))
        XCTAssertLessThanOrEqual(water().last!.date, at(21, 30))
        d.addWater(1750, at(10, 11), clock)
        XCTAssertTrue(water().isEmpty)
    }

    func testWaterYieldsToOtherReminders() {
        var d = base()
        d.settings.waterReminders = true
        d.blocks = [RoutineBlock(title: "Café", category: .refeicao, startMinute: 485, durationMinutes: 30, reminderLead: 0)]
        let n = ReminderPlanner.plan(d, clock, now: at(7)).filter { $0.day == day }
        XCTAssertFalse(n.contains { $0.kind == .water && $0.date == at(8) })
        XCTAssertTrue(n.contains { $0.kind == .water && $0.date == at(9, 30) })
    }

    func testPlanRespectsSystemLimitAndKeepsReserved() {
        var d = AppData()
        d.onboarded = true
        d.blocks = Starter.blocks(wake: 390, sleep: 1350, categories: Set(Category.allCases))
        d.settings.waterEveryMinutes = 30
        let expiry = at(9).addingTimeInterval(6 * 86_400)
        let plan = ReminderPlanner.plan(d, clock, now: at(9), signatureExpiry: expiry)
        XCTAssertLessThanOrEqual(plan.count, 60)
        XCTAssertEqual(plan.filter { $0.kind == .signature }.map(\.date), [expiry.addingTimeInterval(-86_400)])
        XCTAssertEqual(plan.filter { $0.kind == .renew }.count, 1)
        XCTAssertEqual(Set(plan.map(\.id)).count, plan.count)
        XCTAssertTrue(plan.allSatisfy { $0.date > at(9) })
    }

    func testPausedSessionDoesNotRing() {
        var d = base()
        d.startSession(title: "Foco", category: .estudo, minutes: 25, at(10), clock)
        d.startRest(seconds: 60, at(10, 1))
        XCTAssertEqual(ReminderPlanner.plan(d, clock, now: at(10, 1)).map(\.kind), [.restEnd, .sessionEnd, .renew])
        d.togglePause(at(10, 5))
        XCTAssertTrue(ReminderPlanner.plan(d, clock, now: at(10, 6)).isEmpty)
    }

    // MARK: Persistência

    func testRoundTripAndOlderBackup() throws {
        var d = base()
        d.blocks = Starter.blocks(wake: 390, sleep: 1350, categories: [.treino])
        d.setStatus(d.blocks[0].id, .done, on: day)
        d.toggleStep(d.blocks[0].id, 1, on: day)
        d.addWater(250, at(9), clock)
        XCTAssertEqual(try JSONDecoder().decode(AppData.self, from: JSONEncoder().encode(d)), d)

        let old = #"{"onboarded":true,"blocks":[],"settings":{"cupMl":300}}"#
        let decoded = try JSONDecoder().decode(AppData.self, from: Data(old.utf8))
        XCTAssertEqual(decoded.settings.cupMl, 300)
        XCTAssertEqual(decoded.settings.waterGoalMl, 2000)
        XCTAssertThrowsError(try JSONDecoder().decode(AppData.self, from: Data("{}".utf8)))
    }

    func testSnapshotResetsWaterNextDay() {
        var d = base()
        d.blocks = [RoutineBlock(title: "A", category: .estudo, startMinute: 600, durationMinutes: 60)]
        d.addWater(500, at(9), clock)
        let s = WidgetSnapshot(d, clock, now: at(9))
        XCTAssertEqual(s.water(at(20), clock), 500)
        XCTAssertEqual(s.water(at(9).addingTimeInterval(86_400), clock), 0)
        XCTAssertEqual(s.upcoming(at(12)).count, 1, "sobra só o de amanhã")
    }
}
