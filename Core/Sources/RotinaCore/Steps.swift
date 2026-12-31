import Foundation

// Passos com tempo próprio. Mesmas regras de kotlin/core (Passos.kt).

/// "Alongar 5 min" = 300. "Prancha 3x 30 s" não: são séries, e quem conta é a pessoa.
public func stepSeconds(_ step: String) -> Int? {
    for m in step.matches(of: #/(\d{1,3})\s*(horas?|h|minutos?|min|segundos?|seg|s)(?!\p{L})/#.ignoresCase()) {
        if let before = step[..<m.range.lowerBound].last(where: { !$0.isWhitespace }), before.isNumber || "xX×.,:".contains(before) { continue }
        guard let n = Int(m.1), n > 0 else { continue }
        switch m.2.lowercased().first { case "h": return n * 3600; case "m": return n * 60; default: return n }
    }
    return nil
}

/// O passo da vez no timer. `remaining` e `total` só existem quando ele tem tempo próprio.
public struct StepClock: Equatable, Sendable {
    public var index: Int
    public var text: String
    public var remaining: Double?
    public var total: Int?
}

extension AppData {
    private func timedSteps(_ clock: DayClock) -> (ActiveSession, [String], Set<Int>)? {
        guard let s = session, let id = s.blockID, let steps = blocks.first(where: { $0.id == id })?.steps, steps.contains(where: { stepSeconds($0) != nil }) else { return nil }
        return (s, steps, log(clock.key(for: s.startedAt)).stepsDone[id] ?? [])
    }

    /// nil = sem passos com tempo, ou todos feitos.
    public func stepClock(_ now: Date, _ clock: DayClock) -> StepClock? {
        guard let (s, steps, done) = timedSteps(clock), let i = steps.indices.first(where: { !done.contains($0) }) else { return nil }
        let total = stepSeconds(steps[i])
        return StepClock(index: i, text: steps[i], remaining: total.map { max(0, Double($0) + (s.stepFrom ?? 0) - s.elapsed(now)) }, total: total)
    }

    /// Marca ou desmarca um passo durante o timer. O tempo do próximo começa agora.
    public mutating func tapStep(_ index: Int, _ now: Date, _ clock: DayClock) {
        guard let s = session, let id = s.blockID else { return }
        let before = stepClock(now, clock)?.index
        toggleStep(id, index, on: clock.key(for: s.startedAt))
        if stepClock(now, clock)?.index != before { session!.stepFrom = s.elapsed(now) }
    }

    /// O passo cujo tempo acabou se marca sozinho e passa a vez.
    public mutating func advanceSteps(_ now: Date, _ clock: DayClock) {
        while let step = stepClock(now, clock), let total = step.total, step.remaining == 0, let s = session, let id = s.blockID {
            toggleStep(id, step.index, on: clock.key(for: s.startedAt))
            session!.stepFrom = (s.stepFrom ?? 0) + Double(total)
        }
    }

    /// Quando cada passo com tempo acaba, até chegar em um sem tempo, que espera o toque. O texto é o do passo seguinte.
    func stepEnds(_ clock: DayClock) -> [(Date, String?)] {
        guard let (s, steps, done) = timedSteps(clock) else { return [] }
        let left = steps.indices.filter { !done.contains($0) }
        var at = s.stepFrom ?? 0, out: [(Date, String?)] = []
        for (n, i) in left.enumerated() {
            guard let seconds = stepSeconds(steps[i]) else { break }
            at += Double(seconds)
            out.append((s.startedAt.addingTimeInterval(s.pausedSeconds + at), n + 1 < left.count ? steps[left[n + 1]] : nil))
        }
        return out
    }
}

public extension RoutineBlock {
    /// O timer do bloco cobre pelo menos a soma dos passos.
    var timerSeconds: Double { Double(max(focusMinutes * 60, steps.reduce(0) { $0 + (stepSeconds($1) ?? 0) })) }
}
