import Foundation

public struct PlannedNotification: Equatable, Sendable {
    public enum Kind: String, Sendable {
        case block, meal, check, followUp, water, task, morning, evening, sessionEnd, roundEnd, restEnd, stepEnd, paused, signature, renew
    }
    public var kind: Kind
    public var date: Date
    public var title: String
    public var body: String
    public var target: UUID?
    public var day: DayKey
    /// Início da sessão a que o aviso se refere: um aviso antigo não pode mexer na sessão atual.
    public var session: Date?
    /// Chega sem som.
    public var quiet = false

    public var id: String { "\(kind.rawValue)|\(target?.uuidString ?? "-")|\(Int(date.timeIntervalSince1970))" }
}

/// O iOS guarda no máximo 64 notificações locais por app. Em vez de lembretes
/// repetidos (que tocariam mesmo com o item já feito), o app recalcula a fila
/// inteira a cada ação e agenda só as próximas.
public enum ReminderPlanner {
    public static let limit = 60

    public static func plan(_ data: AppData, _ clock: DayClock, now: Date,
                            signatureExpiry: Date? = nil, limit: Int = limit) -> [PlannedNotification] {
        guard data.onboarded else { return [] }
        let today = clock.key(for: now)
        var main: [PlannedNotification] = []
        var water: [PlannedNotification] = []

        for offset in 0..<7 {
            let key = clock.adding(offset, to: today)
            main += blockReminders(data, clock, key)
            main += taskReminders(data, clock, key)
            main += summaries(data, clock, key, isToday: offset == 0)
            water += waterReminders(data, clock, key, isToday: offset == 0)
        }
        main += snoozed(data, today)
        main += session(data, today, clock)
        main = main.filter { $0.date > now }

        // Água cede a vez quando outro aviso toca a menos de 10 minutos.
        // Durante o timer também: a água está na tela dele.
        let focusEnd = data.session.flatMap { $0.isPaused ? nil : $0.endDate } ?? now
        water = water.filter { w in w.date > max(now, focusEnd) && !main.contains { abs($0.date.timeIntervalSince(w.date)) < 600 } }

        var reserved: [PlannedNotification] = []
        if let exp = signatureExpiry {
            let expDay = clock.key(for: exp)
            // Véspera às 19:00 e manhã do dia. Horários fixos: mexer no app não empurra o aviso.
            let dates = [clock.date(clock.adding(-1, to: expDay), minute: 19 * 60), clock.date(expDay, minute: 9 * 60)]
            for date in dates where date > now && date < exp {
                reserved.append(.init(kind: .signature, date: date, title: "Renove o app no computador",
                                      body: "A assinatura gratuita vence em breve. Conecte o iPhone ao PC para não perder o acesso.",
                                      target: nil, day: clock.key(for: date)))
            }
        }

        let sorted = (main + water).sorted { ($0.date, $0.id) < ($1.date, $1.id) }
        var out = Array(sorted.prefix(max(0, limit - reserved.count - 1)))
        if let last = out.last {
            out.append(.init(kind: .renew, date: last.date.addingTimeInterval(120), title: "Seus lembretes acabaram",
                             body: "Abra o \(AppInfo.name) para agendar os próximos.", target: nil, day: last.day))
        }
        return (out + reserved).sorted { $0.date < $1.date }
    }

    private static func kind(_ b: RoutineBlock) -> PlannedNotification.Kind {
        b.category == .refeicao ? .meal : b.category.hasTimer ? .block : .check
    }

    private static func blockReminders(_ data: AppData, _ clock: DayClock, _ key: DayKey) -> [PlannedNotification] {
        let log = data.log(key)
        return data.blocks(on: key, clock).flatMap { b -> [PlannedNotification] in
            // Em sessão ou já marcado: nada a lembrar.
            guard log.status[b.id] == nil else { return [] }
            let running = data.session.map { $0.blockID == b.id && clock.key(for: $0.startedAt) == key } ?? false
            guard !running else { return [] }
            let start = clock.date(key, minute: b.startMinute)
            var out: [PlannedNotification] = []
            if data.settings.blockReminders, var lead = b.reminderLead, log.snoozes[b.id] == nil {
                if log.moves[b.id] != nil { lead = min(lead, 5) } // adiado para daqui a pouco ainda avisa
                let when = lead == 0 ? "Agora" : "Às \(hhmm(b.startMinute))"
                let extra = b.steps.isEmpty ? "" : " · \(b.steps.prefix(3).joined(separator: ", "))"
                out.append(.init(kind: kind(b),
                                 date: start.addingTimeInterval(Double(-lead) * 60), title: b.title,
                                 body: "\(when) · \(durationText(b.durationMinutes))\(extra)", target: b.id, day: key))
            }
            // Refeição já avisa na hora; perguntar depois seria notificar duas vezes a mesma coisa.
            if data.settings.followUps, b.category.hasTimer {
                let end = start.addingTimeInterval(Double(b.durationMinutes) * 60)
                // "Feche o dia" já pergunta pelo que termina perto dele.
                let evening = eveningDate(data, clock, key)
                let covered = data.settings.dailySummaries && end > evening.addingTimeInterval(-1800)
                // Se o adiamento passou do fim, só ele toca.
                if !covered, (log.snoozes[b.id] ?? .distantPast) < end {
                    out.append(.init(kind: .followUp, date: end, title: "\(b.title): conseguiu fazer?",
                                     body: "Marque em um toque para fechar este item.", target: b.id, day: key, quiet: true))
                }
            }
            return out
        }
    }

    private static func taskReminders(_ data: AppData, _ clock: DayClock, _ key: DayKey) -> [PlannedNotification] {
        data.tasks.compactMap { t in
            guard t.doneAt == nil, t.dueDay == key, let m = t.dueMinute else { return nil }
            return .init(kind: .task, date: clock.date(key, minute: m), title: t.title,
                         body: t.important ? "Tarefa importante com prazo agora" : "Tarefa com prazo agora",
                         target: t.id, day: key)
        }
    }

    private static func summaries(_ data: AppData, _ clock: DayClock, _ key: DayKey, isToday: Bool) -> [PlannedNotification] {
        guard data.settings.dailySummaries else { return [] }
        func evening(_ title: String, _ body: String) -> PlannedNotification {
            .init(kind: .evening, date: eveningDate(data, clock, key), title: title, body: body.trimmingCharacters(in: .whitespaces), target: nil, day: key)
        }
        if data.log(key).off {
            // Depois de uns dias fora, a véspera da volta merece um aviso.
            let back = (1...2).allSatisfy { data.log(clock.adding(-$0, to: key)).off } && !data.log(clock.adding(1, to: key)).off
            let next = tomorrow(data, clock, key)
            return back && !next.isEmpty ? [evening("A rotina volta amanhã", next)] : []
        }
        let blocks = data.blocks(on: key, clock)
        let tasks = data.tasksForToday(key).count
        var out: [PlannedNotification] = [
            .init(kind: .morning, date: clock.date(key, minute: data.settings.wakeMinute), title: "Bom dia! Seu dia está pronto",
                  body: (blocks.isEmpty && tasks == 0 ? "" : amount(blocks.count, tasks) + ". ")
                      + (blocks.first.map { "Primeiro: \($0.title), \(hhmm($0.startMinute))." } ?? "Dia livre.")
                      + (holiday(key, clock).map { " Hoje é feriado: \($0)." } ?? "")
                      + lastWeek(data, clock, key, isToday: isToday),
                  target: nil, day: key),
        ]
        let pending = blocks.filter { data.status($0.id, on: key) == nil }.count
        if !isToday || pending > 0 || tasks > 0 {
            out.append(evening("Feche o dia", (isToday ? "Ainda em aberto: \(amount(pending, tasks))." : "Marque o que ficou em aberto.") + tomorrow(data, clock, key)))
        } else if holiday(clock.adding(1, to: key), clock) != nil {
            out.append(evening("Tudo feito por hoje", tomorrow(data, clock, key)))
        }
        return out
    }

    /// Na segunda, uma linha sobre a semana que passou. Só da véspera em diante, para não contar uma semana pela metade.
    private static func lastWeek(_ data: AppData, _ clock: DayClock, _ key: DayKey, isToday: Bool) -> String {
        guard clock.weekday(key) == 2, isToday || data.days[clock.adding(-1, to: key)] != nil else { return "" }
        let week = (1...7).map { clock.adding(-$0, to: key) }
        let good = week.filter { (data.score($0) ?? 0) >= AppData.goodDay }.count
        let sessions = week.flatMap { data.log($0).sessions }
        let focus = sessions.reduce(0) { $0 + $1.minutes }
        let met = data.allActivities.filter { a in
            data.goals[a.id].map { goal in sessions.reduce(0) { $0 + ($1.category.id == a.id ? $1.minutes : 0) } >= goal } ?? false
        }.map(\.label)
        let parts = [good > 0 ? plural(good, "dia bom", "dias bons") : nil, focus > 0 ? "\(durationText(focus)) de foco" : nil].compactMap { $0 }
        return parts.isEmpty ? "" : " Na semana passada: \(parts.joined(separator: " e "))."
            + (met.isEmpty ? "" : " Objetivo batido: \(met.joined(separator: ", ")).")
    }

    private static func eveningDate(_ data: AppData, _ clock: DayClock, _ key: DayKey) -> Date {
        clock.date(key, minute: data.settings.sleepMinute).addingTimeInterval(-1800)
    }

    /// "2 blocos e 1 tarefa", sem dizer zero.
    private static func amount(_ blocks: Int, _ tasks: Int) -> String {
        [blocks > 0 ? plural(blocks, "bloco", "blocos") : nil, tasks > 0 ? plural(tasks, "tarefa", "tarefas") : nil].compactMap { $0 }.joined(separator: " e ")
    }

    /// Dormir sabendo como o dia seguinte começa.
    private static func tomorrow(_ data: AppData, _ clock: DayClock, _ key: DayKey) -> String {
        let next = clock.adding(1, to: key)
        if data.log(next).off { return " Amanhã é folga." }
        return (holiday(next, clock).map { " Amanhã é feriado: \($0)." } ?? "")
            + (data.blocks(on: next, clock).first.map { " Amanhã começa às \(hhmm($0.startMinute)): \($0.title)." } ?? "")
    }

    /// O intervalo conta a partir do último copo; bater a meta silencia o resto do dia.
    private static func waterReminders(_ data: AppData, _ clock: DayClock, _ key: DayKey,
                                       isToday: Bool) -> [PlannedNotification] {
        let s = data.settings
        let log = data.log(key)
        guard s.waterReminders, !log.off, s.waterEveryMinutes >= 15, log.waterMl < s.waterGoalMl else { return [] }
        let step = Double(s.waterEveryMinutes) * 60
        let wake = clock.date(key, minute: s.wakeMinute)
        let end = clock.date(key, minute: s.sleepMinute).addingTimeInterval(-3600)
        var t = max(log.water.last?.at ?? wake, wake).addingTimeInterval(step)
        var out: [PlannedNotification] = []
        while t <= end {
            out.append(.init(kind: .water, date: t, title: "Hora da água",
                             body: isToday ? "Faltam \(litros(s.waterGoalMl - log.waterMl)) para a meta de hoje."
                                 : "Meta do dia: \(litros(s.waterGoalMl)).",
                             target: nil, day: key))
            t = t.addingTimeInterval(step)
        }
        return out
    }

    private static func snoozed(_ data: AppData, _ today: DayKey) -> [PlannedNotification] {
        data.log(today).snoozes.compactMap { id, date in
            if !data.log(today).off, !data.log(today).removed.contains(id), let b = data.blocks.first(where: { $0.id == id }), data.status(id, on: today) == nil {
                guard data.session?.blockID != id else { return nil }
                return .init(kind: kind(b), date: date, title: b.title,
                             body: "Você pediu para lembrar de novo.", target: id, day: today)
            }
            if let t = data.tasks.first(where: { $0.id == id }), t.doneAt == nil {
                return .init(kind: .task, date: date, title: t.title, body: "Você pediu para lembrar de novo.", target: id, day: today)
            }
            return nil
        }
    }

    private static func session(_ data: AppData, _ today: DayKey, _ clock: DayClock) -> [PlannedNotification] {
        guard let s = data.session else { return [] }
        if let end = s.breakEndsAt {
            return [.init(kind: .paused, date: end, title: "A pausa acabou", body: "Mais \(durationText(Int((s.round ?? 0) / 60))) de \(s.title)?",
                          target: s.blockID, day: today, session: s.startedAt)]
        }
        if let p = s.pausedAt {
            return [.init(kind: .paused, date: p.addingTimeInterval(900), title: "\(s.title) está em pausa",
                          body: "Continue de onde parou ou conclua.", target: s.blockID, day: today, session: s.startedAt)]
        }
        var out: [PlannedNotification] = [
            .init(kind: s.category == .treino ? .sessionEnd : .roundEnd, date: s.endDate, title: "\(s.title): tempo concluído",
                  body: s.category == .treino ? "Conclua ou continue por mais 5 minutos." : "Conclua, faça uma pausa ou continue.", target: s.blockID, day: today, session: s.startedAt),
        ]
        if let r = s.restEndsAt, r < s.endDate {
            out.append(.init(kind: .restEnd, date: r, title: "Descanso acabou", body: "Próxima série.", target: nil, day: today, session: s.startedAt))
        }
        // O que acaba junto com o timer já tem o aviso dele.
        for (at, next) in data.stepEnds(clock) where at < s.endDate.addingTimeInterval(-5) {
            out.append(.init(kind: .stepEnd, date: at, title: next ?? "Passos concluídos", body: next == nil ? s.title : "Próximo passo de \(s.title)",
                             target: nil, day: today, session: s.startedAt))
        }
        return out
    }

    static func plural(_ n: Int, _ one: String, _ many: String) -> String { "\(n) \(n == 1 ? one : many)" }
}
