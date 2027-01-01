import XCTest
@testable import RotinaCore

final class SyncTests: XCTestCase {
    private let clock = DayClock(timeZone: TimeZone(identifier: "America/Sao_Paulo")!)
    private let day = "2026-12-28"
    private func at(_ hour: Int, _ minute: Int = 0) -> Date { clock.date(day, minute: hour * 60 + minute) }
    private func block(_ title: String, _ start: Int = 540) -> RoutineBlock { RoutineBlock(title: title, category: .trabalho, startMinute: start, durationMinutes: 60) }

    private func change(_ f: inout SyncFile, _ now: Date, _ edit: (inout AppData) -> Void) {
        var d = f.data
        edit(&d)
        d.refreshPlan(now, clock)
        f.change(to: d, now)
    }

    /// Lê o arquivo do outro como ele chega: gravado e aberto de novo.
    private func read(_ f: inout SyncFile, _ other: SyncFile, _ now: Date) throws {
        f.merge(try JSONDecoder().decode(SyncFile.self, from: JSONEncoder().encode(other)))
        change(&f, now) { _ in }
    }

    /// O que tem de ser igual em todos.
    private func shared(_ d: AppData) -> AppData {
        var d = d
        d.session = nil; d.quiet = [:]; d.settings.leftHanded = false
        d.blocks.sort { $0.id.uuidString < $1.id.uuidString }
        d.tasks.sort { $0.id.uuidString < $1.id.uuidString }
        for k in d.days.keys { d.days[k]!.plannedIDs.sort { $0.uuidString < $1.uuidString } }
        return d
    }

    /// Arquivos escritos pelo Kotlin: juntar aqui tem de dar o mesmo que lá.
    func testSameResultAsAndroidAndWindows() throws {
        let url = URL(fileURLWithPath: #filePath).deletingLastPathComponent().appendingPathComponent("sincronia.json")
        let files = try String(contentsOf: url, encoding: .utf8).split(separator: "\n").map { try JSONDecoder().decode(SyncFile.self, from: Data($0.utf8)) }
        var got = files[0]
        got.merge(files[1])
        XCTAssertEqual(got.marks, files[2].marks)
        XCTAssertEqual(got.data, files[2].data)
        // Nada mudou: gravar os mesmos dados não pode criar marcas novas.
        var again = got
        again.change(to: files[2].data, at(23))
        XCTAssertEqual(again.marks, got.marks)
    }

    func testSavingTheEditorTouchesOnlyWhatChanged() {
        let milk = TaskItem(text: "Leite"), bread = TaskItem(text: "Pão"), eggs = TaskItem(text: "Ovos"), ham = TaskItem(text: "Presunto")
        var old = WorkTask(title: "Mercado", createdAt: at(8))
        old.items = [milk, bread]
        // Enquanto o editor estava aberto, outro aparelho marcou, adicionou e mudou o dia.
        var here = old
        here.dueDay = day; here.note = "Levar sacola"; here.doneAt = at(9)
        here.items = [TaskItem(id: milk.id, text: "Leite", done: true), bread, eggs]
        var new = old
        new.title = "Feira"
        new.items = [TaskItem(id: milk.id, text: "Leite integral"), ham]
        var d = AppData()
        d.tasks = [here]
        d.saveTask(new, from: old)
        var want = here
        want.title = "Feira"
        want.items = [TaskItem(id: milk.id, text: "Leite integral", done: true), eggs, ham]
        XCTAssertEqual(d.tasks, [want])
        d.tasks = []
        d.saveTask(old, from: old)
        XCTAssertEqual(d.tasks, [])
        d.saveTask(new, from: old)
        XCTAssertEqual(d.tasks, [new], "apagada lá, o que foi escrito volta")
    }

    func testJoiningKeepsWhatOnlyThisDeviceHas() throws {
        var phone = SyncFile(device: "FONE", name: "iPhone", data: AppData())
        phone.data.onboarded = true
        phone.data.blocks = [block("Trabalho", 540), block("Yoga", 400)]
        phone.markAll(at(8))
        var pc = SyncFile(device: "PC", name: "PC", data: AppData())
        pc.data.onboarded = true
        pc.data.blocks = [block("trabalho", 480), block("Violão", 1200)]
        pc.data.settings.leftHanded = true
        pc.join(phone, keep: true, at(8))
        try read(&phone, pc, at(9)); try read(&pc, phone, at(9))
        XCTAssertEqual(phone.data.blocks.map { "\($0.title) \($0.startMinute)" }.sorted(), ["Trabalho 540", "Violão 1200", "Yoga 400"])
        XCTAssertEqual(shared(phone.data), shared(pc.data))
        XCTAssertTrue(pc.data.settings.leftHanded)
        pc.join(phone, keep: false, at(10))
        XCTAssertEqual(shared(phone.data), shared(pc.data))
    }

    /// Mesmos casos de SyncTest.kt.
    func testWhoeverStartedAloneJoinsLaterWithoutRepeating() throws {
        var phone = SyncFile(device: "FONE", name: "iPhone", data: AppData()), pc = SyncFile(device: "PC", name: "PC", data: AppData())
        phone.data.onboarded = true
        phone.data.blocks = [block("Trabalho"), block("Yoga", 400)]
        phone.markAll(at(8))
        pc.data.onboarded = true
        pc.data.blocks = [block("trabalho", 480), block("Violão", 1200)]
        pc.markAll(at(8, 5))
        let alone = phone
        phone.settle([pc], at(9))
        XCTAssertEqual(alone, phone, "quem começou primeiro espera")
        for _ in 0..<2 { pc.settle([phone, pc], at(9)); phone.settle([pc, phone], at(9)) }
        XCTAssertEqual(phone.data.blocks.map(\.title).sorted(), ["Trabalho", "Violão", "Yoga"])
        XCTAssertEqual(shared(phone.data), shared(pc.data))
        // Perdeu os dados e as marcas: o próprio arquivo da pasta traz tudo de volta.
        change(&pc, at(10)) { $0.addWater(250, at(10), clock) }
        var empty = SyncFile(device: "PC", name: "PC", data: AppData())
        empty.settle([phone, pc], at(11))
        XCTAssertEqual(shared(empty.data), shared(pc.data))
    }

    func testOldVersionGetsTheMissingPartAfterUpdating() {
        var phone = SyncFile(device: "FONE", name: "", data: AppData())
        change(&phone, at(9)) { $0.onboarded = true; $0.setLoad("supino", 20_000, on: self.day) }
        // A versão antiga leu a marca da carga, mas não sabia o que era a carga.
        var pc = SyncFile(device: "PC", name: "", data: phone.data, marks: phone.marks)
        pc.data.days[day]!.loads = [:]
        pc.merge(phone)
        XCTAssertEqual(pc.data.log(day).loads, ["supino": 20_000])
        change(&pc, at(10)) { $0.setLoad("supino", 0, on: self.day) }
        phone.merge(pc); pc.merge(phone)
        XCTAssertEqual(phone.data.log(day).loads, [:]); XCTAssertEqual(pc.data.log(day).loads, [:])
    }

    func testReviewingTheRoutineKeepsWhatArrivedMeanwhile() {
        let work = block("Trabalho"), yoga = block("Yoga", 400), violin = block("Violão", 1200)
        var opened = AppData()
        opened.onboarded = true
        opened.blocks = [work, yoga]
        var now = opened
        now.blocks[0].durationMinutes = 90
        now.blocks.append(violin)
        now.addWater(250, at(9), clock)
        var edited = opened, settings = opened.settings
        settings.wakeMinute = 360
        Starter.apply([work, block("Inglês", 1000)], settings, to: &edited, at(9, 5))
        now.replay(opened, edited)
        XCTAssertEqual(now.blocks.map { "\($0.title) \($0.durationMinutes)" }.sorted(), ["Inglês 60", "Trabalho 90", "Violão 60"])
        XCTAssertEqual([now.settings.wakeMinute, now.log(day).waterMl], [360, 250])
        now = opened
        now.replay(opened, edited)
        XCTAssertEqual(now, edited)
    }

    func testThreeDevicesAlwaysEndUpEqual() throws {
        var seed: UInt64 = 5
        func random(_ n: Int) -> Int { seed = seed &* 6364136223846793005 &+ 1442695040888963407; return Int((seed >> 33) % UInt64(n)) }
        for _ in 0..<20 {
            var all = ["A", "B", "C"].map { SyncFile(device: $0, name: $0, data: AppData()) }
            all[0].data.onboarded = true
            all[0].data.blocks = (0..<4).map { block("B\($0)", 480 + $0 * 90) }
            all[0].markAll(at(8))
            all[1].join(all[0], keep: false, at(8)); all[2].join(all[0], keep: false, at(8))
            var minute = 0
            for _ in 0..<60 {
                let i = random(3)
                minute += random(3)
                let now = at(9, minute).addingTimeInterval(Double(i) * 40 + 0.1234567) // relógios que não batem
                let id = all[i].data.blocks.isEmpty ? nil : all[i].data.blocks[random(all[i].data.blocks.count)].id
                switch random(8) {
                case 0: change(&all[i], now) { $0.addWater(250, now, clock) }
                case 1: change(&all[i], now) { $0.undoWater(now, clock) }
                case 2: change(&all[i], now) { $0.addTask("T\(minute)", due: day, now) }
                case 3: change(&all[i], now) { d in if let t = d.tasks.last { d.setTask(t.id, done: t.doneAt == nil, now, clock) } }
                case 4: if let id { let v: BlockStatus? = random(2) == 0 ? nil : .done; change(&all[i], now) { $0.setStatus(id, v, on: day) } }
                case 5: let start = random(1440); let add = random(4) > 0; change(&all[i], now) { d in if add { d.blocks.append(block("N", start)) } else if !d.blocks.isEmpty { d.blocks.removeFirst() } }
                default: try read(&all[i], all[random(3)], now)
                }
            }
            for _ in 0..<3 { for i in 0..<3 { for j in 0..<3 where i != j { try read(&all[i], all[j], at(20)) } } }
            XCTAssertEqual(shared(all[0].data), shared(all[1].data))
            XCTAssertEqual(shared(all[0].data), shared(all[2].data))
            let quiet = all.map(\.marks)
            for i in 0..<3 { for j in 0..<3 where i != j { try read(&all[i], all[j], at(21)) } }
            XCTAssertEqual(quiet, all.map(\.marks), "todos iguais: ninguém volta a escrever")
        }
    }
}
