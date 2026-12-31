import XCTest
@testable import RotinaCore

/// Mesmos casos de RitmoTest.kt.
final class RhythmTests: XCTestCase {
    func testTheLastWeeks() {
        let clock = DayClock(timeZone: TimeZone(identifier: "America/Sao_Paulo")!), today = "2026-12-28"
        let gym = RoutineBlock(title: "Treino", category: .treino, startMinute: 1080, durationMinutes: 60)
        let study = RoutineBlock(title: "Estudo", category: .estudo, startMinute: 1200, durationMinutes: 50)
        let new = RoutineBlock(title: "Yoga", category: .pessoal, startMinute: 420, durationMinutes: 30)
        var d = AppData()
        d.onboarded = true
        d.blocks = [gym, study, new]
        for back in 0...9 {
            let key = clock.adding(-back, to: today)
            var log = DayLog()
            log.plannedIDs = [gym.id, study.id] + (back < 2 ? [new.id] : [])
            log.waterGoalMl = 2000
            log.off = back == 3
            if (1...4).contains(back) {
                log.status[gym.id] = .done
                log.sessions = [SessionRecord(title: "Treino", category: .treino, minutes: 40, at: clock.date(key, minute: 1140 + back * 5))]
            }
            if back != 0 { log.status[study.id] = back == 5 ? .skipped : .done }
            d.days[key] = log
        }
        let now = clock.date(today, minute: 600)
        XCTAssertEqual(d.rhythm(now, clock).map { "\($0.block.title) \($0.done)/\($0.planned) \($0.usual.map(String.init) ?? "null")" }, ["Treino 3/8 1150", "Estudo 7/8 null"])
        XCTAssertEqual([d.focusMinutes(weeksAgo: 0, now, clock), d.focusMinutes(weeksAgo: 1, now, clock)], [160, 0])
        d.blocks[0].startMinute = 1155
        XCTAssertNil(d.rhythm(now, clock).first?.usual)
    }
}
