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
        XCTAssertEqual(today(at(9, 31)).map(\.kind), [.roundEnd])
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
        d.blocks = Starter.blocks(wake: 390, sleep: 1350, categories: Set(Category.builtIn))
        d.settings.waterEveryMinutes = 30
        let expiry = at(9).addingTimeInterval(6 * 86_400)
        let plan = ReminderPlanner.plan(d, clock, now: at(9), signatureExpiry: expiry)
        XCTAssertLessThanOrEqual(plan.count, 60)
        XCTAssertEqual(plan.filter { $0.kind == .signature }.map(\.date), [clock.date("2027-01-02", minute: 19 * 60)])
        XCTAssertEqual(plan.filter { $0.kind == .renew }.count, 1)
        XCTAssertEqual(Set(plan.map(\.id)).count, plan.count)
        XCTAssertTrue(plan.allSatisfy { $0.date > at(9) })
    }

    func testSignatureWarningDoesNotDrift() {
        let expiry = at(20)
        func dates(_ now: Date) -> [Date] {
            ReminderPlanner.plan(base(), clock, now: now, signatureExpiry: expiry).filter { $0.kind == .signature }.map(\.date)
        }
        XCTAssertEqual(dates(at(8)), [at(9)])
        XCTAssertEqual(dates(at(8, 59)), [at(9)])
        XCTAssertTrue(dates(at(10)).isEmpty, "o resto do dia fica com a faixa em Hoje")
    }

    func testPausedSessionRemindsOnce() {
        var d = base()
        d.startSession(title: "Foco", category: .estudo, minutes: 25, at(10), clock)
        d.startRest(seconds: 60, at(10, 1))
        XCTAssertEqual(ReminderPlanner.plan(d, clock, now: at(10, 1)).map(\.kind), [.restEnd, .roundEnd, .renew])
        d.togglePause(at(10, 5))
        let n = ReminderPlanner.plan(d, clock, now: at(10, 6)).filter { $0.kind != .renew }
        XCTAssertEqual(n.map(\.kind), [.paused])
        XCTAssertEqual(n.first?.date, at(10, 20))
        XCTAssertEqual(n.first?.session, at(10))
    }

    // MARK: Quando o dia sai do plano

    func testPostponeOnlyToday() {
        var d = base()
        let a = RoutineBlock(title: "Treino", category: .treino, startMinute: 1080, durationMinutes: 60, reminderLead: 15)
        d.blocks = [a]
        d.postpone(a.id, by: 30, on: day, at(9), clock)
        XCTAssertEqual(d.blocks(on: day, clock)[0].startMinute, 1110, "ainda não começou: soma ao horário")
        d.postpone(a.id, by: 30, on: day, at(19, 2), clock)
        XCTAssertEqual(d.blocks(on: day, clock)[0].startMinute, 19 * 60 + 35, "já passou: conta a partir de agora")
        XCTAssertEqual(ReminderPlanner.plan(d, clock, now: at(19, 2)).first?.date, at(19, 30))
        XCTAssertEqual(d.blocks(on: "2026-12-29", clock)[0].startMinute, 1080)
        XCTAssertEqual(d.blocks[0].startMinute, 1080, "a rotina da semana não muda")
        d.postpone(a.id, by: 600, on: day, at(22), clock)
        XCTAssertEqual(d.blocks(on: day, clock)[0].startMinute, 235, "não passa da virada do dia")
        d.move(a.id, to: 1080, on: day)
        XCTAssertTrue(d.log(day).moves.isEmpty)
    }

    func testDayOffIsSilentAndKeepsStreak() {
        var d = base()
        d.settings.waterReminders = true
        d.settings.dailySummaries = true
        d.blocks = [RoutineBlock(title: "A", category: .refeicao, startMinute: 1200, durationMinutes: 30)]
        for i in 1...2 {
            let t = at(9).addingTimeInterval(Double(-i - 1) * 86_400)
            d.refreshPlan(t, clock)
            d.addWater(2000, t, clock)
            d.setStatus(d.blocks[0].id, .done, on: clock.key(for: t))
        }
        d.setOff(days: 1, at(9).addingTimeInterval(-86_400), clock) // ontem
        d.setOff(days: 1, at(9), clock)
        d.refreshPlan(at(9), clock)
        XCTAssertTrue(d.blocks(on: day, clock).isEmpty)
        XCTAssertTrue(ReminderPlanner.plan(d, clock, now: at(9)).allSatisfy { $0.day != day })
        XCTAssertNil(d.score(day))
        XCTAssertEqual(d.streak(at(9), clock), 2)
        d.setOff(days: 0, at(10), clock)
        XCTAssertEqual(d.blocks(on: day, clock).count, 1)
    }

    func testEditOneWeekdayOnly() {
        var d = base()
        let a = RoutineBlock(title: "Almoço", category: .refeicao, startMinute: 750, durationMinutes: 45)
        d.blocks = [a]
        d.setStatus(a.id, .done, on: day)
        var edited = a
        edited.startMinute = 780
        d.saveBlock(edited, onlyOn: 2, at(14), clock)
        XCTAssertEqual(d.blocks(on: day, clock).map(\.startMinute), [780])
        XCTAssertEqual(d.blocks(on: "2026-12-29", clock).map(\.startMinute), [750])
        XCTAssertEqual(d.status(d.blocks(on: day, clock)[0].id, on: day), .done, "a marcação de hoje acompanha")
        d.deleteBlock(a.id, onlyOn: 3)
        XCTAssertTrue(d.blocks(on: "2026-12-29", clock).isEmpty)
        XCTAssertEqual(d.blocks(on: "2026-12-30", clock).count, 1)
    }

    func testEditKeepsTodaysPostponement() {
        var d = base()
        let a = RoutineBlock(title: "Treino", category: .treino, startMinute: 1080, durationMinutes: 60)
        d.blocks = [a]
        d.refreshPlan(at(9), clock)
        d.move(a.id, to: 1140, on: day)
        var edited = a
        edited.steps = ["Supino"]
        var all = d, one = d, later = d
        all.saveBlock(edited, at(9), clock)
        XCTAssertEqual(all.blocks(on: day, clock).map(\.startMinute), [1140])
        one.saveBlock(edited, onlyOn: 2, at(9), clock)
        XCTAssertEqual(one.blocks(on: day, clock).map(\.startMinute), [1140])
        edited.startMinute = 1020
        later.saveBlock(edited, at(9), clock)
        XCTAssertEqual(later.blocks(on: day, clock).map(\.startMinute), [1020], "horário novo vale já hoje")
    }

    func testTwoThingsAtTheSameTime() {
        var d = base()
        let coffee = RoutineBlock(title: "Café da manhã", category: .refeicao, startMinute: 540, durationMinutes: 30)
        let work = RoutineBlock(title: "Trabalho", category: .trabalho, startMinute: 540, durationMinutes: 50)
        d.blocks = [work, coffee]
        XCTAssertEqual(d.nextBlock(at(8), clock)?.title, "Trabalho")
        XCTAssertEqual(d.alongside(at(8), clock), "com Café da manhã")
        XCTAssertEqual(d.currentBlock(at(9, 10), clock)?.title, "Café da manhã", "o mais curto fica em destaque")
        XCTAssertEqual(d.alongside(at(9, 10), clock), "com Trabalho")
        XCTAssertNil(d.alongside(at(9, 40), clock), "o café já acabou")
        d.startSession(block: work, at(9, 5), clock)
        XCTAssertEqual(d.alongside(at(9, 10), clock), "com Café da manhã", "o timer não esconde o café")
        d.setStatus(coffee.id, .done, on: day)
        XCTAssertNil(d.alongside(at(9, 10), clock))
    }

    func testOwnActivities() throws {
        var d = base()
        var piano = Category(id: "p", label: "Piano", icon: "musica", color: "roxo")
        d.saveActivity(piano)
        d.blocks = [RoutineBlock(title: "Piano", category: piano, startMinute: 600, durationMinutes: 30),
                    RoutineBlock(title: "Almoço", category: .refeicao, startMinute: 750, durationMinutes: 45)]
        d.startSession(block: d.blocks[0], at(10), clock)
        piano.label = "Teclado"; piano.color = "menta"
        d.saveActivity(piano)
        XCTAssertEqual(d.activities, [piano])
        XCTAssertEqual(d.blocks[0].category, piano, "os blocos acompanham")
        XCTAssertEqual(d.session?.category.label, "Teclado")
        d.endSession(completed: true, at(10, 31), clock)
        XCTAssertEqual(d.minutes(piano, lastDays: 7, at(11), clock), 30)
        let raw = try JSONEncoder().encode(d)
        XCTAssertEqual(try JSONDecoder().decode(AppData.self, from: raw), d)
        XCTAssertTrue(String(decoding: raw, as: UTF8.self).contains(#""category":"refeicao""#), "as de fábrica continuam gravadas pelo nome")
        d.deleteActivity("p")
        XCTAssertEqual(d.blocks[0].category.label, "Teclado", "apagar da lista não mexe na rotina")
        var tampered = d
        tampered.saveActivity(.treino)
        XCTAssertEqual(tampered, d, "as de fábrica não mudam")
    }

    func testLongBlockTakesFocusRounds() {
        var d = base()
        let work = RoutineBlock(title: "Trabalho", category: .trabalho, startMinute: 540, durationMinutes: 540)
        d.blocks = [work]
        XCTAssertEqual(work.endMinute, 1080)
        d.startSession(block: work, at(9), clock)
        XCTAssertEqual(d.session?.plannedSeconds, 3000, "50 min de foco, não 9 horas")
        d.endSession(completed: true, at(10), clock)
        XCTAssertNil(d.status(work.id, on: day), "o expediente continua")
        XCTAssertEqual(d.minutes(.trabalho, lastDays: 1, at(10), clock), 50)
        d.startSession(block: work, at(17, 30), clock)
        d.endSession(completed: true, at(18, 25), clock)
        XCTAssertEqual(d.status(work.id, on: day), .done, "a última rodada fecha o dia de trabalho")
    }

    func testDayPlanShowsFreeTimeAndWhatHappensTogether() {
        let work = RoutineBlock(title: "Trabalho", category: .trabalho, startMinute: 540, durationMinutes: 540)
        let coffee = RoutineBlock(title: "Café", category: .refeicao, startMinute: 540, durationMinutes: 30)
        let lunch = RoutineBlock(title: "Almoço", category: .refeicao, startMinute: 750, durationMinutes: 45)
        let read = RoutineBlock(title: "Leitura", category: .estudo, startMinute: 10, durationMinutes: 20)
        XCTAssertEqual(DaySlot.plan([read, lunch, coffee, work], wake: 510, sleep: 40), [
            .free(start: 510, minutes: 30), .block(work, during: nil), .block(coffee, during: "Trabalho"),
            .block(lunch, during: "Trabalho"), .free(start: 1080, minutes: 370), .block(read, during: nil),
        ])
        XCTAssertEqual(DaySlot.plan([], wake: 420, sleep: 1380), [.free(start: 420, minutes: 960)])
    }

    func testInterviewBuildsTheRoutine() {
        let all = Starter.suggestions(wake: 510, sleep: 40)
        XCTAssertEqual(Set(all.map(\.title)).count, all.count)
        XCTAssertTrue(Starter.usual.isSubset(of: all.map(\.title)))
        for b in all {
            XCTAssertTrue((0..<1440).contains(b.startMinute), b.title)
            XCTAssertTrue(Category.icons.contains(b.category.icon) && Category.colors.contains(b.category.color), b.title)
        }
        var d = AppData()
        let own = Starter.custom(Category(label: "Violão"))
        Starter.apply([all[0], own, all.first { $0.title == "Pet" }!], Settings(), to: &d, at(8))
        XCTAssertTrue(d.onboarded)
        XCTAssertEqual(d.activities.map(\.label), ["Violão", "Pet"])
        XCTAssertEqual(d.blocks.map(\.createdAt), [at(8), at(8), at(8)])
        XCTAssertEqual(Starter.question(all[0]), "Quando você trabalha?")
        XCTAssertEqual(Starter.question(own), "Violão: quando é?")

        let first = Starter.topics(AppData())
        XCTAssertEqual(Set(first.filter(\.chosen).map(\.title)), Starter.usual)
        // Rever depois: o que existe vem marcado e continua o mesmo bloco.
        d.move(own.id, to: 1200, on: day)
        d.setStatus(own.id, .done, on: day)
        let again = Starter.topics(d)
        XCTAssertEqual(Set(again.filter(\.chosen).map(\.title)), ["Trabalho", "Violão", "Pet"])
        XCTAssertEqual(again.count, first.count + 1)
        var kept = again.filter(\.chosen).flatMap(\.blocks)
        kept[kept.firstIndex { $0.id == own.id }!].startMinute = 600
        Starter.apply(kept, d.settings, to: &d, at(9))
        XCTAssertEqual(d.blocks.first { $0.id == own.id }?.createdAt, at(8))
        XCTAssertEqual(d.status(own.id, on: day), .done)
        XCTAssertEqual(d.blocks(on: day, clock).first { $0.id == own.id }?.startMinute, 600)
        XCTAssertEqual(d.activities.count, 2)
    }

    func testCheckOnlyActivityHasItsOwnReminder() {
        var d = base()
        d.blocks = [RoutineBlock(title: "Remédio", category: Category(label: "Remédio", hasTimer: false), startMinute: 600, durationMinutes: 5, reminderLead: 0)]
        let kinds = ReminderPlanner.plan(d, clock, now: at(9)).filter { $0.day == day && $0.title == "Remédio" }.map(\.kind)
        XCTAssertEqual(kinds, [.check], "sem timer: só marcar, e sem perguntar de novo depois")
    }

    func testNextHourNeverSuggestsThePast() {
        XCTAssertEqual(clock.nextHour(after: at(14, 10)), 900)
        XCTAssertEqual(clock.nextHour(after: at(23, 10)), 0)
        XCTAssertEqual(clock.nextHour(after: at(1, 20)), 120)
        XCTAssertNil(clock.nextHour(after: at(3, 20)), "às 04:00 já é outro dia")
    }

    func testFinishedTimerCountsWhenNextStarts() {
        var d = base()
        let a = RoutineBlock(title: "Treino", category: .treino, startMinute: 1080, durationMinutes: 60)
        let b = RoutineBlock(title: "Estudo", category: .estudo, startMinute: 1230, durationMinutes: 50)
        d.blocks = [a, b]
        d.startSession(block: a, at(18), clock)
        d.startSession(block: b, at(19, 30), clock)
        XCTAssertEqual(d.status(a.id, on: day), .done)
    }

    func testForgottenSessionCloses() {
        var d = base()
        let a = RoutineBlock(title: "Estudo", category: .estudo, startMinute: 1200, durationMinutes: 60)
        d.blocks = [a]
        d.startSession(block: a, at(20), clock)
        d.closeForgottenSession(at(21, 30), clock)
        XCTAssertNotNil(d.session, "logo após o fim ainda dá para continuar")
        d.closeForgottenSession(at(22, 1), clock)
        XCTAssertNil(d.session)
        XCTAssertEqual(d.status(a.id, on: day), .done)

        d = base()
        d.blocks = [a]
        d.startSession(block: a, at(20), clock)
        d.togglePause(at(20, 10))
        d.closeForgottenSession(at(23), clock)
        XCTAssertNotNil(d.session)
        d.closeForgottenSession(at(20).addingTimeInterval(43_200), clock)
        XCTAssertNil(d.session)
        XCTAssertNil(d.status(a.id, on: day), "pausado não vale como feito")
        XCTAssertEqual(d.log(day).sessions.map(\.minutes), [10])
    }

    func testRestNearTheEndExtends() {
        var d = base()
        d.startSession(title: "Treino", category: .treino, minutes: 60, at(18), clock)
        d.startRest(seconds: 90, at(18, 30))
        XCTAssertEqual(d.session!.endDate, at(19))
        d.startRest(seconds: 90, at(18, 59))
        XCTAssertEqual(d.session!.endDate, at(19, 5))
        d.startRest(seconds: 60, at(19, 20))
        XCTAssertEqual(d.session!.endDate, at(19, 25))
        XCTAssertEqual(d.session!.restEndsAt, at(19, 21))
    }

    func testBreakBetweenRounds() {
        var d = base()
        d.startSession(title: "Inglês", category: .estudo, minutes: 25, at(10), clock)
        d.startBreak(at(10, 20))
        XCTAssertNil(d.session?.pausedAt, "só depois que a rodada acaba")
        d.startBreak(at(10, 27))
        XCTAssertEqual(d.session?.breakEndsAt, at(10, 32))
        XCTAssertEqual(d.session?.remaining(at(10, 30)), 25 * 60)
        let n = ReminderPlanner.plan(d, clock, now: at(10, 28)).first { $0.kind == .paused }
        XCTAssertEqual(n?.date, at(10, 32))
        XCTAssertEqual(n?.body, "Mais 25 min de Inglês?")
        d.togglePause(at(10, 32))
        XCTAssertNil(d.session?.restEndsAt)
        XCTAssertEqual(d.session?.endDate, at(10, 57))
        d.startBreak(at(10, 57))
        XCTAssertEqual(d.session?.remaining(at(11)), 25 * 60, "a rodada não cresce")
        d.endSession(completed: true, at(11), clock)
        XCTAssertEqual(d.log(day).sessions.map(\.minutes), [50], "a pausa não conta como foco")

        // Largado no meio da segunda rodada: a primeira já cumpriu o bloco.
        do {
            let b = RoutineBlock(title: "Trabalho", category: .trabalho, startMinute: 780, durationMinutes: 50)
            var x = base()
            x.blocks = [b]
            x.startSession(block: b, at(13), clock)
            x.startBreak(at(13, 50))
            x.togglePause(at(13, 55))
            x.startSession(title: "Inglês", category: .estudo, minutes: 25, at(14), clock)
            XCTAssertEqual(x.status(b.id, on: day), .done)
        }

        // Esquecido na pausa: a rodada inteira já vale.
        let b = RoutineBlock(title: "Inglês", category: .estudo, startMinute: 720, durationMinutes: 30)
        d.blocks = [b]
        d.startSession(block: b, at(12), clock)
        d.startBreak(d.session!.endDate)
        d.closeForgottenSession(at(12).addingTimeInterval(86400), clock)
        XCTAssertEqual(d.status(b.id, on: day), .done)
    }

    func testEveningSaysHowTomorrowStarts() {
        func body(_ d: AppData) -> String? { ReminderPlanner.plan(d, clock, now: at(9)).first { $0.kind == .evening && $0.day == day }?.body }
        var d = AppData()
        d.onboarded = true
        d.blocks = [RoutineBlock(title: "Café", category: .refeicao, startMinute: 420, durationMinutes: 20)]
        XCTAssertEqual(body(d), "Ainda em aberto: 1 bloco. Amanhã começa às 07:00: Café.")
        d.days[clock.adding(1, to: day), default: DayLog()].off = true
        XCTAssertEqual(body(d), "Ainda em aberto: 1 bloco. Amanhã é folga.")
        d.setStatus(d.blocks[0].id, .done, on: day)
        XCTAssertNil(body(d))
    }

    func testEveningIsNotNoisy() {
        var d = AppData()
        d.onboarded = true
        d.blocks = Starter.blocks(wake: 390, sleep: 1350, categories: Set(Category.builtIn))
        let n = ReminderPlanner.plan(d, clock, now: at(21, 30)).filter { $0.day == day && $0.kind != .renew }
        XCTAssertEqual(n.map(\.kind), [.block, .evening])
        d.startSession(title: "Foco", category: .estudo, minutes: 180, at(9), clock)
        XCTAssertFalse(ReminderPlanner.plan(d, clock, now: at(9)).contains { $0.kind == .water && $0.date < at(12) })
    }

    func testWidgetDoesNotClaimWhatItCannotKnow() {
        var d = base()
        d.blocks = [RoutineBlock(title: "A", category: .estudo, startMinute: 600, durationMinutes: 60)]
        let s = WidgetSnapshot(d, clock, now: at(9))
        XCTAssertEqual(s.missed(at(12), clock), 1)
        XCTAssertFalse(s.isExpired(at(12), clock))
        XCTAssertTrue(s.isExpired(at(9).addingTimeInterval(2 * 86_400), clock))
    }

    func testWeekWidget() {
        var d = base()
        d.setGoal(300, for: .estudo)
        let sunday = clock.adding(-1, to: day)
        let evening = clock.date(sunday, minute: 1200)
        d.days[sunday, default: DayLog()].sessions = [SessionRecord(title: "Inglês", category: .estudo, minutes: 90, at: evening)]
        let s = WidgetSnapshot(d, clock, now: evening)
        XCTAssertEqual(s.week?.count, 7)
        XCTAssertEqual(s.week?.last?.id, sunday)
        XCTAssertEqual(s.weekGoals(evening, clock).map(\.minutes), [90])
        XCTAssertEqual(s.weekGoals(at(10), clock).map(\.minutes), [0], "segunda recomeça")
    }

    // MARK: Silêncio

    func testQuietFollowsTheTimer() {
        var d = base()
        d.quiet["trabalho"] = QuietRule(calls: .contacts)
        d.startSession(title: "Estudo", category: .estudo, minutes: 50, at(9), clock)
        XCTAssertNil(d.quietNow(at(9)), "estudo não foi escolhido")
        d.startSession(title: "Relatório", category: .trabalho, minutes: 50, at(10), clock)
        XCTAssertEqual(d.quietNow(at(10)), QuietSpan(activity: .trabalho, rule: QuietRule(calls: .contacts), until: at(10, 50)))
        d.togglePause(at(10, 10))
        XCTAssertNil(d.quietNow(at(10, 12)), "na pausa o som volta")
        d.togglePause(at(10, 20))
        XCTAssertEqual(d.quietNow(at(10, 20))?.until, at(11), "a pausa empurra o fim")
        XCTAssertNil(d.quietNow(at(11)), "acabou o tempo")
        d.endSession(completed: true, at(11), clock)
        XCTAssertNil(d.quietNow(at(11)))
    }

    func testQuietSurvivesBackupAndLeavesWithTheActivity() throws {
        var d = base()
        let piano = RotinaCore.Category(id: "p", label: "Piano")
        d.saveActivity(piano)
        d.quiet = ["p": QuietRule(calls: .none, messages: .starred, repeatCallers: false), "estudo": QuietRule()]
        XCTAssertEqual(try JSONDecoder().decode(AppData.self, from: JSONEncoder().encode(d)), d)
        d.deleteActivity("p")
        XCTAssertEqual(d.quiet, ["estudo": QuietRule()])
    }

    // MARK: Persistência

    func testRoundTripAndOlderBackup() throws {
        var d = base()
        d.blocks = Starter.blocks(wake: 390, sleep: 1350, categories: [.treino])
        d.setStatus(d.blocks[0].id, .done, on: day)
        d.toggleStep(d.blocks[0].id, 1, on: day)
        d.addWater(250, at(9), clock)
        d.move(d.blocks[0].id, to: 700, on: day)
        d.setOff(days: 2, at(9), clock)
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

    func testOverdueTasksMoveToToday() {
        var d = base()
        let yesterday = clock.adding(-1, to: day), tomorrow = clock.adding(1, to: day)
        d.tasks = [WorkTask(title: "Atrasada", dueDay: yesterday, dueMinute: 600, createdAt: at(8)), WorkTask(title: "Feita", dueDay: yesterday, doneAt: at(8), createdAt: at(8)),
                   WorkTask(title: "Amanhã", dueDay: tomorrow, dueMinute: 600, createdAt: at(8)), WorkTask(title: "Sem data", createdAt: at(8))]
        let before = d
        d.bringForward(day)
        XCTAssertEqual(d.tasks.map(\.dueDay), [day, yesterday, tomorrow, nil])
        XCTAssertEqual(d.tasks.map(\.dueMinute), [nil, nil, 600, nil])

        d.tasks[0].doneAt = at(9)
        d.restore(before.movable(day))
        XCTAssertEqual(d.tasks[0].dueDay, yesterday)
        XCTAssertEqual(d.tasks[0].dueMinute, 600)
        XCTAssertEqual(d.tasks[0].doneAt, at(9), "concluir nesse meio-tempo continua valendo")
        let gone = d.tasks.removeLast()
        d.restore([gone]); d.restore([gone])
        XCTAssertEqual(d.tasks.map(\.id), before.tasks.map(\.id), "a apagada volta uma vez só")

        var rent = WorkTask(title: "Aluguel", dueDay: yesterday, dueMinute: 480, createdAt: at(8))
        rent.repeats = .monthly
        d.tasks = [rent]
        d.bringForward(day)
        XCTAssertEqual(d.tasks, [rent], "a repetida guarda o dia do mês e a hora")
    }

    func testSnapshotTasks() throws {
        var d = base()
        let today = clock.key(for: at(9)), tomorrow = clock.adding(1, to: today)
        d.tasks = [WorkTask(title: "Amanhã", dueDay: tomorrow, createdAt: at(8)), WorkTask(title: "Hoje", dueDay: today, createdAt: at(8)), WorkTask(title: "Sem data", createdAt: at(8))]
        let s = WidgetSnapshot(d, clock, now: at(9))
        XCTAssertEqual(s.openTasks(at(9), clock).map(\.title), ["Hoje"])
        XCTAssertEqual(s.openTasks(at(9).addingTimeInterval(86_400), clock).map(\.title), ["Hoje", "Amanhã"])
        var old = try JSONSerialization.jsonObject(with: JSONEncoder().encode(s)) as! [String: Any]
        old["tasks"] = nil
        XCTAssertEqual(try JSONDecoder().decode(WidgetSnapshot.self, from: JSONSerialization.data(withJSONObject: old)).openTasks(at(9), clock), [])
    }

    func testOneButtonTimer() {
        var d = AppData()
        d.quickTimer(at(10), clock)
        XCTAssertNil(d.session, "antes de montar a rotina, nada")
        d.onboarded = true
        let b = RoutineBlock(title: "Treino", category: .treino, startMinute: 600, durationMinutes: 60)
        let meal = RoutineBlock(title: "Almoço", category: .refeicao, startMinute: 720, durationMinutes: 30)
        d.blocks = [b, meal]
        d.quickTimer(at(10, 5), clock)
        XCTAssertEqual(d.session?.blockID, b.id, "o bloco de agora")
        d.quickTimer(at(10, 15), clock)
        XCTAssertEqual(d.session?.isPaused, true)
        d.quickTimer(at(10, 20), clock)
        XCTAssertEqual(d.session?.isPaused, false)
        d.quickTimer(at(11, 30), clock)
        XCTAssertNil(d.session, "o que já acabou se conclui")
        XCTAssertEqual(d.status(b.id, on: day), .done)
        d.quickTimer(at(12, 10), clock)
        XCTAssertEqual(d.session?.title, "Estudo", "refeição não tem timer: foco livre")
        XCTAssertNil(d.session?.blockID)
    }
}
