import XCTest
@testable import RotinaCore

/// Os mesmos arquivos de casos que o Kotlin usa.
final class FalaTests: XCTestCase {
    private struct Case: Decodable {
        var fala: String
        var acordo, durmo, tarefa, dia, hora: String?
        var agua, copo: Int?
        var blocos, palpites, sobrou: [String]?
        var importante: Bool?
    }

    private func cases(_ name: String) throws -> [Case] {
        let url = URL(fileURLWithPath: #filePath).deletingLastPathComponent().appendingPathComponent(name)
        return try JSONDecoder().decode([Case].self, from: Data(contentsOf: url))
    }

    func testUnderstandsRoutines() throws {
        for c in try cases("falas.json") {
            let s = Spoken(hearing: c.fala)
            XCTAssertEqual(s.wake.map(hhmm), c.acordo, c.fala)
            XCTAssertEqual(s.sleep.map(hhmm), c.durmo, c.fala)
            XCTAssertEqual(s.waterMl, c.agua, c.fala)
            XCTAssertEqual(s.cupMl, c.copo, c.fala)
            XCTAssertEqual(s.blocks.map { "\($0.title) \($0.weekdays.sorted().map(String.init).joined()) \(hhmm($0.startMinute)) \($0.durationMinutes)" }, c.blocos ?? [], c.fala)
            XCTAssertEqual(s.guessed, c.palpites ?? [], c.fala)
            XCTAssertEqual(s.missed, c.sobrou ?? [], c.fala)
        }
    }

    func testUnderstandsTasks() throws {
        let clock = DayClock(timeZone: TimeZone(identifier: "America/Sao_Paulo")!)
        for c in try cases("tarefas.json") {
            let got = SpokenTask(hearing: c.fala, today: "2026-12-28", nowMinute: 600, clock)
            XCTAssertEqual(got.title, c.tarefa, c.fala)
            XCTAssertEqual(got.day, c.dia, c.fala)
            XCTAssertEqual(got.minute.map(hhmm), c.hora, c.fala)
            XCTAssertEqual(got.important, c.importante ?? false, c.fala)
        }
    }

    func testWhatWasSaidEntersTheInterview() {
        let said = Spoken(hearing: "trabalho das 10 às 19 de segunda a sexta, violão às 21h")
        XCTAssertEqual(Starter.hearing(said, Starter.topics(AppData()), review: false).filter(\.chosen).map(\.title), ["Trabalho", "Violão"])
        // Rever: o bloco é o mesmo, com lembrete e passos; o que não foi citado fica.
        var old = RoutineBlock(title: "Trabalho", category: .trabalho, startMinute: 540, durationMinutes: 60, reminderLead: 30, steps: ["a"])
        var d = AppData()
        d.onboarded = true
        d.blocks = [old, RoutineBlock(title: "Yoga", category: .treino, startMinute: 400, durationMinutes: 30)]
        let again = Starter.hearing(said, Starter.topics(d), review: true).filter(\.chosen)
        XCTAssertEqual(again.map(\.title), ["Yoga", "Trabalho", "Violão"])
        old.startMinute = 600; old.durationMinutes = 540; old.weekdays = Set(2...6)
        XCTAssertEqual(again[1].blocks, [old])
    }

    func testNoSpeechCrashesTheApp() {
        let words = "acordo às 7 e meia das 9 a 18 , . segunda sexta de do da por hora horas : h ml copo água treino depois antes quinze para pra até meio dia meia noite todo menos violão 99 2,5 - ª 🙂 vezes semana durmo saio trabalho 99999999999999999999".split(separator: " ")
        let clock = DayClock()
        var seed: UInt64 = 7
        func random(_ n: Int) -> Int { seed = seed &* 6364136223846793005 &+ 1442695040888963407; return Int((seed >> 33) % UInt64(n)) }
        for _ in 0..<3000 {
            let text = (0...random(13)).map { _ in String(words[random(words.count)]) }.joined(separator: " ")
            _ = SpokenTask(hearing: text, today: "2026-12-28", nowMinute: 600, clock)
            for b in Spoken(hearing: text).blocks {
                XCTAssertTrue((0..<1440).contains(b.startMinute) && (5...1440).contains(b.durationMinutes) && !b.title.isEmpty, text)
            }
        }
    }
}
