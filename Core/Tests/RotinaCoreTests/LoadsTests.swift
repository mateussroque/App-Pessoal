import XCTest
@testable import RotinaCore

/// Mesmos casos de CargasTest.kt.
final class LoadsTests: XCTestCase {
    private let clock = DayClock(timeZone: TimeZone(identifier: "America/Sao_Paulo")!)
    private let day = "2026-12-28"

    func testExerciseName() {
        let cases: [(String, String?)] = [("Supino reto 4x10", "supino reto"), ("Remada - 3 x 12", "remada"), ("Agachamento: 5×5", "agachamento"),
                                          ("Aquecer 5 min", nil), ("4x10", nil), ("Leg press 45 4x12", "leg press 45"),
                                          ("Supino (barra) 4x10", "supino (barra)"), ("4x10 Supino", "supino")]
        for (step, name) in cases { XCTAssertEqual(exerciseName(step), name, step) }
        XCTAssertEqual("\(kgText(40_000)), \(kgText(42_500))", "40 kg, 42,5 kg")
    }

    func testLastLoadAndProgress() throws {
        let before = clock.adding(-7, to: day)
        var d = AppData()
        d.setLoad("supino", 40_000, on: before)
        d.setLoad("supino", 42_500, on: clock.adding(-2, to: day))
        d.setLoad("remada: baixa", 30_000, on: before)
        XCTAssertEqual(d.lastLoad("supino", on: day), 42_500)
        XCTAssertEqual(d.lastLoad("supino", on: clock.adding(-3, to: day)), 40_000)
        XCTAssertNil(d.lastLoad("supino", on: clock.adding(-8, to: day)))
        d.setLoad("supino", 45_000, on: day)
        XCTAssertEqual(d.loadProgress(clock.date(day, minute: 600), clock).map { "\($0.name) \(kgText($0.first)) \(kgText($0.last))" }, ["Remada: baixa 30 kg 30 kg", "Supino 40 kg 45 kg"])
        // Vai para os outros aparelhos, mesmo com dois-pontos no nome.
        var mine = SyncFile(device: "A", name: "A", data: d), other = SyncFile(device: "B", name: "B", data: AppData())
        mine.markAll(clock.date(day, minute: 600))
        other.join(mine, keep: false, clock.date(day, minute: 601))
        XCTAssertEqual(other.data.days, d.days)
        XCTAssertEqual(try JSONDecoder().decode(AppData.self, from: JSONEncoder().encode(d)), d)
        d.setLoad("supino", 0, on: day)
        XCTAssertEqual(d.lastLoad("supino", on: day), 42_500)
    }
}
