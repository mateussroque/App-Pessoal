import XCTest
@testable import RotinaCore

/// Mesmos casos de HistoricoTest.kt.
final class HistoryTests: XCTestCase {
    private let clock = DayClock(timeZone: TimeZone(identifier: "America/Sao_Paulo")!)
    private let day = "2026-12-28"

    func testFixingAPastDay() {
        let study = RoutineBlock(title: "Estudo", category: .estudo, startMinute: 600, durationMinutes: 60)
        var run = RoutineBlock(title: "Corrida", category: .treino, startMinute: 420, durationMinutes: 30)
        run.isActive = false
        let later = RoutineBlock(title: "Novo", category: .estudo, startMinute: 500, durationMinutes: 30)
        var d = AppData()
        d.onboarded = true
        d.blocks = [study, run, later]
        var log = DayLog()
        log.plannedIDs = [run.id, study.id]
        log.waterGoalMl = 500
        log.moves = [run.id: 660]
        d.days = [day: log]
        XCTAssertEqual(d.pastBlocks(day).map { "\($0.title) \($0.startMinute)" }, ["Estudo 600", "Corrida 660"], "apagado da rotina continua no dia; criado depois, não")
        XCTAssertEqual(d.score(day), 0)
        d.setStatus(study.id, .done, on: day)
        d.setStatus(run.id, .done, on: day)
        d.addForgottenWater(250, on: day, clock)
        d.addForgottenWater(250, on: day, clock)
        XCTAssertEqual(d.score(day), 1)
        XCTAssertEqual(d.log(day).water.map(\.at), [1.0, 2.0].map { clock.date(day, minute: 720).addingTimeInterval($0) }, "a mesma hora no iPhone e no Kotlin: é a chave da sincronização")
        XCTAssertTrue(d.log(day).water.allSatisfy { clock.key(for: $0.at) == day })
        XCTAssertEqual(d.streak(clock.date(clock.adding(1, to: day), minute: 600), clock), 1)
        d.removeWater(on: day)
        XCTAssertEqual(d.log(day).waterMl, 250)
        d.setStatus(run.id, nil, on: day)
        d.deleteBlock(run.id)
        XCTAssertEqual(d.pastBlocks(day).map(\.title), ["Estudo", "Bloco apagado"], "ainda conta no dia, então ainda dá para marcar")
        d.setStatus(run.id, .done, on: day)
        d.addForgottenWater(250, on: day, clock)
        XCTAssertEqual(d.score(day), 1)
    }

    func testTimeOffWithDates() {
        var d = AppData()
        d.onboarded = true
        d.blocks = [RoutineBlock(title: "A", category: .refeicao, startMinute: 1200, durationMinutes: 30)]
        let now = clock.date(day, minute: 540), first = clock.adding(3, to: day), last = clock.adding(7, to: day)
        d.setOff(from: first, through: last, clock)
        let trip = d
        func run(_ today: DayKey) -> [DayKey] { d.timeOff(from: today, clock).map { [$0.first, $0.last] } ?? [] }
        XCTAssertEqual(run(day), [first, last])
        XCTAssertEqual(d.blocks(on: day, clock).count, 1)
        XCTAssertEqual(run(clock.adding(5, to: day)), [clock.adding(5, to: day), last], "no meio, só o que falta")
        // Só a véspera da volta avisa.
        let inside = ReminderPlanner.plan(d, clock, now: clock.date(clock.adding(4, to: day), minute: 540)).filter { $0.kind == .evening && $0.day <= last }
        XCTAssertEqual(inside.map { "\($0.day) \($0.body)" }, ["\(last) Amanhã começa às 20:00: A."])
        d.setOff(days: 1, now, clock)
        XCTAssertEqual(run(day), [day, day], "a folga de hoje não mexe nas férias")
        d.setOff(days: 0, now, clock)
        XCTAssertEqual(run(day), [first, last])
        XCTAssertEqual(d.blocks(on: first, clock), trip.blocks(on: first, clock))
        d.setOff(days: 0, now, clock)
        XCTAssertEqual(run(day), [])
    }

    func testHolidayWithoutWork() throws {
        XCTAssertEqual(["2026-02-16", "2026-02-17", "2026-04-03", "2026-06-04", "2027-02-09", "2027-03-26", "2027-05-27", "2026-12-25", "2026-12-24"].map { holiday($0, clock) },
                       ["Carnaval", "Carnaval", "Sexta-feira Santa", "Corpus Christi", "Carnaval", "Sexta-feira Santa", "Corpus Christi", "Natal", nil])
        let all: Set<Int> = [1, 2, 3, 4, 5, 6, 7]
        let work = RoutineBlock(title: "Trabalho", category: .trabalho, weekdays: all, startMinute: 540, durationMinutes: 480)
        let gym = RoutineBlock(title: "Treino", category: .treino, weekdays: all, startMinute: 1100, durationMinutes: 60)
        let eve = "2026-12-24", xmas = "2026-12-25"
        var d = AppData()
        d.onboarded = true
        d.blocks = [work, gym]
        func said(_ kind: PlannedNotification.Kind, _ day: DayKey) -> String? { ReminderPlanner.plan(d, clock, now: clock.date(eve, minute: 300)).first { $0.kind == kind && $0.day == day }?.body }
        XCTAssertNil(d.holidayOffer(on: eve, clock))
        XCTAssertEqual(d.holidayOffer(on: xmas, clock), HolidayOffer(name: "Natal", blocks: [work.id], removed: false))
        XCTAssertEqual(said(.evening, eve), "Ainda em aberto: 2 blocos. Amanhã é feriado: Natal. Amanhã começa às 09:00: Trabalho.")
        for b in [work, gym] { d.setStatus(b.id, .done, on: eve) }
        XCTAssertEqual(said(.evening, eve), "Amanhã é feriado: Natal. Amanhã começa às 09:00: Trabalho.", "com tudo feito, o feriado ainda é avisado")
        for b in [work, gym] { d.setStatus(b.id, nil, on: eve) }
        let before = d
        d.setRemoved([work.id], true, on: xmas)
        do {
            // Lembrete pedido antes de tirar o trabalho não toca, e mudar só a sexta não o traz de volta.
            let morning = clock.date(xmas, minute: 535)
            var x = d
            x.snooze(work.id, minutes: 10, on: xmas, morning)
            XCTAssertTrue(ReminderPlanner.plan(x, clock, now: morning).allSatisfy { $0.target != work.id || $0.day != xmas })
            var longer = work
            longer.durationMinutes = 500
            x.saveBlock(longer, onlyOn: 6, morning, clock)
            XCTAssertEqual(x.blocks(on: xmas, clock).map(\.title), ["Treino"])
        }
        XCTAssertEqual(d.blocks(on: xmas, clock).map(\.title), ["Treino"])
        XCTAssertEqual(d.blocks(on: eve, clock).count, 2, "a rotina da semana não muda")
        XCTAssertEqual(d.holidayOffer(on: xmas, clock)?.removed, true)
        XCTAssertEqual(said(.morning, xmas), "1 bloco. Primeiro: Treino, 18:20. Hoje é feriado: Natal.")
        XCTAssertEqual(try JSONDecoder().decode(AppData.self, from: JSONEncoder().encode(d)), d)
        var phone = SyncFile(device: "FONE", name: "", data: before)
        let pc = phone
        phone.change(to: d, clock.date(eve, minute: 1200))
        var other = pc
        other.merge(phone)
        XCTAssertEqual(other.data.log(xmas).removed, [work.id])
        XCTAssertFalse(other.data.log(xmas).off)
        d.setRemoved([work.id], false, on: xmas)
        XCTAssertEqual(d.blocks(on: xmas, clock).count, 2)
    }

    func testWeeklyGoal() throws {
        // 2026-12-28 é segunda.
        var d = AppData()
        func study(_ offset: Int, _ minutes: Int) {
            let key = clock.adding(offset, to: day)
            d.days[key, default: DayLog()].sessions.append(SessionRecord(title: "Estudo", category: .estudo, minutes: minutes, at: clock.date(key, minute: 600)))
        }
        study(-1, 100); study(0, 30); study(2, 45); study(2, 15)
        func week(_ offset: Int) -> Int { d.weekMinutes(.estudo, clock.date(clock.adding(offset, to: day), minute: 720), clock) }
        XCTAssertEqual([week(-1), week(0), week(2), week(6), week(7)], [100, 30, 90, 90, 0], "de segunda a domingo")
        d.setGoal(600, for: .estudo)
        XCTAssertEqual(try JSONDecoder().decode(AppData.self, from: JSONEncoder().encode(d)).goals, ["estudo": 600])
        var phone = SyncFile(device: "FONE", name: "", data: AppData()), pc = SyncFile(device: "PC", name: "", data: AppData())
        phone.change(to: d, clock.date(day, minute: 600))
        pc.merge(phone)
        XCTAssertEqual(pc.data.goals, ["estudo": 600])
        d = pc.data; d.setGoal(0, for: .estudo)
        pc.change(to: d, clock.date(day, minute: 660)); phone.merge(pc)
        XCTAssertEqual(phone.data.goals, [:])
    }

    func testTimerOnATask() throws {
        func at(_ m: Int) -> Date { clock.date(day, minute: 600 + m) }
        var task = WorkTask(title: "Relatório", dueDay: day, repeats: TaskRepeat(days: [2]), createdAt: at(0))
        task.note = "Pedir os números"
        task.items = [TaskItem(text: " Gráficos "), TaskItem(text: " ")]
        XCTAssertEqual(task.itemsText, "0 de 2")
        task = task.tidy
        XCTAssertEqual(task.items?.map(\.text), ["Gráficos"], "item em branco não fica")
        var d = AppData()
        d.onboarded = true
        d.tasks = [task]
        d.startSession(task: task, category: .trabalho, minutes: 25, at(0), clock)
        XCTAssertEqual(d.session?.taskID, task.id)
        XCTAssertEqual(try JSONDecoder().decode(AppData.self, from: JSONEncoder().encode(d)), d)
        d.endSession(completed: true, at(25), clock)
        XCTAssertEqual(d.log(day).sessions.map { "\($0.title) \($0.minutes)" }, ["Relatório 25"])
        XCTAssertNil(d.tasks[0].doneAt, "pode faltar mais uma rodada")
        d.setItem(task.items![0].id, of: task.id, done: true)
        XCTAssertEqual(d.tasks[0].itemsText, "1 de 1")
        XCTAssertNil(d.tasks[0].doneAt, "marcar os itens não conclui a tarefa")
        d.setTask(task.id, done: true, at(30), clock)
        XCTAssertEqual(d.tasks.map(\.itemsText), ["1 de 1", "0 de 1"], "a próxima vez começa do zero")
        XCTAssertEqual(d.tasks.map(\.note), ["Pedir os números", "Pedir os números"], "a próxima vez leva as anotações")
    }

    func testDayNote() throws {
        var d = AppData()
        d.setNote("  ", on: day)
        XCTAssertTrue(d.days.isEmpty, "sem texto, nada a guardar")
        d.setNote(" Rendeu bem.\n", on: day)
        d.setNote("Cansado", on: clock.adding(1, to: day))
        XCTAssertEqual(d.log(day).note, "Rendeu bem.")
        XCTAssertNil(d.score(day), "nota não é registro da rotina")
        XCTAssertEqual(d.notes(before: clock.adding(2, to: day)), [clock.adding(1, to: day), day])
        XCTAssertEqual(d.notes(before: clock.adding(1, to: day)), [day])
        XCTAssertEqual(try JSONDecoder().decode(AppData.self, from: JSONEncoder().encode(d)).log(day).note, "Rendeu bem.")
        // Cada aparelho escreveu em um dia; depois um deles apaga.
        var phone = SyncFile(device: "FONE", name: "", data: AppData()), pc = SyncFile(device: "PC", name: "", data: AppData())
        func write(_ f: inout SyncFile, _ text: String, _ key: DayKey, _ hour: Int) { var n = f.data; n.setNote(text, on: key); f.change(to: n, clock.date(day, minute: hour * 60)) }
        write(&phone, "Rendeu bem.", day, 20)
        write(&pc, "Cansado", clock.adding(1, to: day), 21)
        phone.merge(pc); pc.merge(phone)
        XCTAssertEqual(pc.data.log(day).note, "Rendeu bem.")
        XCTAssertEqual(phone.data.log(clock.adding(1, to: day)).note, "Cansado")
        write(&pc, "", day, 22)
        phone.merge(pc)
        XCTAssertEqual(phone.data.log(day).note, "")
    }
}
