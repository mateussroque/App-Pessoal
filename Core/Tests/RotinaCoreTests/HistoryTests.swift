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
}
