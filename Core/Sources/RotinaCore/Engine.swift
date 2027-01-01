import Foundation

/// Um período silenciado: por qual atividade, com que regra e até quando.
public struct QuietSpan: Equatable, Sendable {
    public var activity: Category
    public var rule: QuietRule
    public var until: Date
}

public extension AppData {
    // MARK: Consultas

    /// Blocos valendo neste dia, já com o horário trocado se algum foi adiado.
    /// Para editar a rotina use `blocks`, que guarda o horário original.
    func blocks(on key: DayKey, _ clock: DayClock) -> [RoutineBlock] {
        let wd = clock.weekday(key)
        let log = days[key]
        if log?.off == true { return [] }
        return blocks.map { b in
            guard let m = log?.moves[b.id] else { return b }
            var b = b
            b.startMinute = m
            return b
        }.filter { b in
            guard b.isActive, b.weekdays.contains(wd), log?.removed.contains(b.id) != true else { return false }
            guard let created = b.createdAt else { return true }
            return clock.date(key, minute: b.startMinute).addingTimeInterval(Double(b.durationMinutes) * 60) > created
        }
            // No mesmo horário, o mais curto por último: é ele que ganha o destaque (o café, não o expediente).
            .sorted { (DayClock.order($0.startMinute), -$0.durationMinutes, $0.title) < (DayClock.order($1.startMinute), -$1.durationMinutes, $1.title) }
    }

    func log(_ key: DayKey) -> DayLog { days[key] ?? DayLog() }

    func status(_ id: UUID, on key: DayKey) -> BlockStatus? { days[key]?.status[id] }

    /// Bloco pendente que está acontecendo agora (o que começou por último vence).
    func currentBlock(_ now: Date, _ clock: DayClock) -> RoutineBlock? {
        let key = clock.key(for: now)
        return blocks(on: key, clock).last {
            let start = clock.date(key, minute: $0.startMinute)
            return status($0.id, on: key) == nil && start <= now
                && now < start.addingTimeInterval(Double($0.durationMinutes) * 60)
        }
    }

    func nextBlock(_ now: Date, _ clock: DayClock) -> RoutineBlock? {
        let key = clock.key(for: now)
        return blocks(on: key, clock).first {
            status($0.id, on: key) == nil && clock.date(key, minute: $0.startMinute) > now
        }
    }

    /// O que acontece junto com o que está em destaque: "com Café da manhã". Tomar café trabalhando é normal.
    func alongside(_ now: Date, _ clock: DayClock) -> String? {
        let key = clock.key(for: now)
        let pending = blocks(on: key, clock).filter { status($0.id, on: key) == nil }
        let others: [RoutineBlock]
        let main = session == nil ? currentBlock(now, clock)?.id : session?.blockID
        if session != nil || main != nil {
            others = pending.filter { b in
                let start = clock.date(key, minute: b.startMinute)
                return b.id != main && start <= now && now < start.addingTimeInterval(Double(b.durationMinutes) * 60)
            }
        } else if let next = nextBlock(now, clock) {
            others = pending.filter { $0.id != next.id && $0.startMinute == next.startMinute }
        } else {
            return nil
        }
        guard let first = others.first else { return nil }
        return "com \(first.title)" + (others.count > 1 ? " e mais \(others.count - 1)" : "")
    }

    /// Tarefas abertas com prazo hoje ou vencidas, importantes primeiro.
    func tasksForToday(_ key: DayKey) -> [WorkTask] {
        tasks.filter { $0.doneAt == nil && ($0.dueDay.map { $0 <= key } ?? false) }.sorted(by: Self.taskOrder)
    }

    static func taskOrder(_ a: WorkTask, _ b: WorkTask) -> Bool {
        if a.important != b.important { return a.important }
        let da = a.dueDay ?? "9999", db = b.dueDay ?? "9999"
        if da != db { return da < db }
        let ma = a.dueMinute ?? 9999, mb = b.dueMinute ?? 9999
        if ma != mb { return ma < mb }
        return a.createdAt < b.createdAt
    }

    // MARK: Ações

    /// Atualiza o plano de hoje. Dias passados ficam congelados.
    mutating func refreshPlan(_ now: Date, _ clock: DayClock) {
        guard onboarded else { return }
        let key = clock.key(for: now)
        days[key, default: DayLog()].plannedIDs = blocks(on: key, clock).map(\.id)
        days[key]!.waterGoalMl = settings.waterGoalMl
    }

    mutating func setStatus(_ id: UUID, _ status: BlockStatus?, on key: DayKey) {
        days[key, default: DayLog()].status[id] = status
        days[key]!.snoozes[id] = nil
    }

    mutating func toggleStep(_ id: UUID, _ index: Int, on key: DayKey) {
        var set = days[key]?.stepsDone[id] ?? []
        if set.remove(index) == nil { set.insert(index) }
        days[key, default: DayLog()].stepsDone[id] = set
    }

    mutating func addWater(_ ml: Int, _ now: Date, _ clock: DayClock) {
        guard ml > 0 else { return }
        days[clock.key(for: now), default: DayLog()].water.append(WaterEntry(ml: ml, at: now))
    }

    mutating func undoWater(_ now: Date, _ clock: DayClock) {
        _ = days[clock.key(for: now)]?.water.popLast()
    }

    /// Atrasadas que podem mudar de dia. As que se repetem ficam: o dia e a hora delas são os das próximas vezes.
    func movable(_ today: DayKey) -> [WorkTask] { tasks.filter { $0.doneAt == nil && $0.repeats == nil && ($0.dueDay ?? today) < today } }

    /// As atrasadas passam para hoje, sem a hora que já passou.
    mutating func bringForward(_ today: DayKey) {
        let late = Set(movable(today).map(\.id))
        for i in tasks.indices where late.contains(tasks[i].id) {
            tasks[i].dueDay = today
            tasks[i].dueMinute = nil
        }
    }

    /// Desfaz a mudança de dia ou a exclusão destas tarefas. Quem foi concluída nesse meio-tempo continua concluída.
    mutating func restore(_ before: [WorkTask]) {
        for task in before {
            if let i = tasks.firstIndex(where: { $0.id == task.id }) {
                tasks[i].dueDay = task.dueDay
                tasks[i].dueMinute = task.dueMinute
            } else {
                tasks.append(task)
            }
        }
    }

    mutating func addTask(_ title: String, due: DayKey?, _ now: Date) {
        let t = title.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty else { return }
        tasks.append(WorkTask(title: t, dueDay: due, createdAt: now))
    }

    mutating func snooze(_ id: UUID, minutes: Int, on key: DayKey, _ now: Date) {
        days[key, default: DayLog()].snoozes[id] = now.addingTimeInterval(Double(minutes) * 60)
    }

    // MARK: Quando o dia sai do plano

    /// Adia só neste dia. O que já passou da hora conta a partir de agora.
    mutating func postpone(_ id: UUID, by minutes: Int, on key: DayKey, _ now: Date, _ clock: DayClock) {
        if let m = postponed(id, by: minutes, on: key, now, clock) { move(id, to: m, on: key) }
    }

    mutating func move(_ id: UUID, to minute: Int?, on key: DayKey) {
        let original = blocks.first { $0.id == id }?.startMinute
        days[key, default: DayLog()].moves[id] = minute == original ? nil : minute
        days[key]!.snoozes[id] = nil
        days[key]!.status[id] = nil
    }

    /// Folga a partir de hoje. Zero dias = volta à rotina, ou desmarca a próxima folga.
    mutating func setOff(days n: Int, _ now: Date, _ clock: DayClock) {
        let today = clock.key(for: now)
        if n > 0 { return setOff(from: today, through: clock.adding(n - 1, to: today), clock) }
        guard let (first, last) = timeOff(from: today, clock) else { return }
        for key in days.keys where key >= first && key <= last { days[key]!.off = false }
    }

    /// Férias com data marcada.
    mutating func setOff(from first: DayKey, through last: DayKey, _ clock: DayClock) {
        var key = first
        while key <= last { days[key, default: DayLog()].off = true; key = clock.adding(1, to: key) }
    }

    /// A folga em andamento ou a próxima marcada: o primeiro dia, de hoje em diante, e o último.
    func timeOff(from today: DayKey, _ clock: DayClock) -> (first: DayKey, last: DayKey)? {
        guard let first = days.filter({ $0.key >= today && $0.value.off }).keys.min() else { return nil }
        var last = first
        while log(clock.adding(1, to: last)).off { last = clock.adding(1, to: last) }
        return (first, last)
    }

    // MARK: Editar a rotina

    /// `weekday` preenchido muda só aquele dia da semana: ele sai do bloco original e vira uma cópia.
    mutating func saveBlock(_ b: RoutineBlock, onlyOn weekday: Int? = nil, _ now: Date, _ clock: DayClock) {
        let today = clock.key(for: now)
        guard let i = blocks.firstIndex(where: { $0.id == b.id }) else { blocks.append(b); return }
        guard let weekday, blocks[i].weekdays.count > 1, blocks[i].weekdays.contains(weekday) else {
            // Só um horário novo desfaz o adiamento de hoje.
            if b.startMinute != blocks[i].startMinute { days[today]?.moves[b.id] = nil }
            blocks[i] = b
            return
        }
        blocks[i].weekdays.remove(weekday)
        var copy = b
        copy.id = UUID()
        copy.weekdays = [weekday]
        blocks.append(copy)
        guard clock.weekday(today) == weekday, var log = days[today] else { return }
        // O que já foi marcado hoje acompanha a cópia.
        log.status[copy.id] = log.status.removeValue(forKey: b.id)
        log.stepsDone[copy.id] = log.stepsDone.removeValue(forKey: b.id)
        log.snoozes[copy.id] = log.snoozes.removeValue(forKey: b.id)
        if log.removed.remove(b.id) != nil { log.removed.insert(copy.id) }
        let moved = log.moves.removeValue(forKey: b.id)
        if b.startMinute == blocks[i].startMinute { log.moves[copy.id] = moved }
        days[today] = log
        if session?.blockID == b.id { session?.blockID = copy.id }
    }

    mutating func deleteBlock(_ id: UUID, onlyOn weekday: Int? = nil) {
        guard let i = blocks.firstIndex(where: { $0.id == id }) else { return }
        if let weekday, blocks[i].weekdays.count > 1 { blocks[i].weekdays.remove(weekday) } else { blocks.remove(at: i) }
    }

    // MARK: Sessão (uma por vez)

    mutating func startSession(title: String, category: Category, minutes: Int, blockID: UUID? = nil,
                               _ now: Date, _ clock: DayClock) {
        // O timer que chegou ao fim vale como feito, mesmo sem o toque em Concluir.
        if let s = session { endSession(completed: s.isComplete(now), now, clock) }
        session = ActiveSession(blockID: blockID, title: title, category: category,
                                startedAt: now, plannedSeconds: Double(max(1, minutes)) * 60)
    }

    mutating func startSession(block: RoutineBlock, _ now: Date, _ clock: DayClock) {
        startSession(title: block.title, category: block.category, minutes: block.focusMinutes,
                     blockID: block.id, now, clock)
        session?.plannedSeconds = block.timerSeconds
    }

    mutating func startSession(task: WorkTask, category: Category, minutes: Int, _ now: Date, _ clock: DayClock) {
        startSession(title: task.title, category: category, minutes: minutes, now, clock)
        session?.taskID = task.id
    }

    /// Um botão só, fora do app: pausa ou continua o que está valendo, conclui o que já acabou
    /// ou começa o bloco de agora. Sem nada na hora, começa 25 min de estudo.
    mutating func quickTimer(_ now: Date, _ clock: DayClock) {
        guard onboarded else { return }
        if let s = session {
            if s.isOver(now), !s.isPaused { endSession(completed: true, now, clock) } else { togglePause(now) }
        } else if let b = currentBlock(now, clock), b.category.hasTimer {
            startSession(block: b, now, clock)
        } else {
            startSession(title: Category.estudo.label, category: .estudo, minutes: 25, now, clock)
        }
    }

    mutating func togglePause(_ now: Date) {
        guard var s = session else { return }
        if let p = s.pausedAt {
            s.pausedSeconds += now.timeIntervalSince(p)
            s.pausedAt = nil
            s.restEndsAt = nil
        } else if !s.isOver(now) {
            s.pausedAt = now
            s.restEndsAt = nil
        }
        session = s
    }

    mutating func extendSession(minutes: Int, _ now: Date) {
        guard var s = session else { return }
        // Já tinha acabado: o intervalo parado não conta como tempo feito.
        if !s.isPaused, now > s.endDate { s.pausedSeconds += now.timeIntervalSince(s.endDate) }
        s.plannedSeconds += Double(minutes) * 60
        session = s
    }

    /// Descansar perto do fim (ou depois dele) prova que o treino continua: soma 5 minutos.
    mutating func startRest(seconds: Int, _ now: Date) {
        guard let s = session, !s.isPaused else { return }
        let end = now.addingTimeInterval(Double(seconds))
        if end >= s.endDate { extendSession(minutes: 5, now) }
        session?.restEndsAt = end
    }

    /// Pausa entre rodadas de foco: para no fim da que acabou e já deixa pronta mais uma do mesmo tamanho.
    mutating func startBreak(minutes: Int = breakMinutes, _ now: Date) {
        guard var s = session, !s.isPaused, s.isOver(now) else { return }
        let round = s.round ?? s.plannedSeconds
        s.pausedAt = s.endDate
        s.restEndsAt = now.addingTimeInterval(Double(minutes) * 60)
        s.round = round
        s.plannedSeconds += round
        session = s
    }

    static let breakMinutes = 5

    /// Fecha a sessão esquecida: terminada há mais de 1 h ou deixada aberta de um dia para o outro.
    mutating func closeForgottenSession(_ now: Date, _ clock: DayClock) {
        guard let s = session else { return }
        let over = s.isOver(now)
        let otherDay = clock.key(for: s.startedAt) != clock.key(for: now)
        if over ? (otherDay || now.timeIntervalSince(s.endDate) > 3600) : (otherDay && s.isPaused) {
            endSession(completed: s.isComplete(now), now, clock)
        }
    }

    /// Encerra e registra o tempo. `completed` também marca o bloco como feito.
    mutating func endSession(completed: Bool, _ now: Date, _ clock: DayClock) {
        guard let s = session else { return }
        let key = clock.key(for: s.startedAt)
        let seconds = s.elapsed(now)
        if seconds >= 60 {
            days[key, default: DayLog()].sessions.append(
                SessionRecord(title: s.title, category: s.category, minutes: Int(seconds / 60), at: s.startedAt))
        }
        if completed, let id = s.blockID, !isStillOpen(id, key, now, clock) { setStatus(id, .done, on: key) }
        session = nil
    }

    /// Uma rodada de foco não conclui o expediente: ele só se conclui no fim, ou quando a pessoa marca.
    private func isStillOpen(_ id: UUID, _ key: DayKey, _ now: Date, _ clock: DayClock) -> Bool {
        guard let b = blocks(on: key, clock).first(where: { $0.id == id }), b.isLong else { return false }
        return now < clock.date(key, minute: b.startMinute).addingTimeInterval(Double(b.durationMinutes) * 60)
    }

    // MARK: Atividades

    var allActivities: [Category] { Category.builtIn + activities }

    /// Cria ou muda. Os blocos que já usam a atividade acompanham.
    mutating func saveActivity(_ a: Category) {
        guard !a.isBuiltIn else { return }
        if let i = activities.firstIndex(where: { $0.id == a.id }) { activities[i] = a } else { activities.append(a) }
        for i in blocks.indices where blocks[i].category.id == a.id { blocks[i].category = a }
        if session?.category.id == a.id { session?.category = a }
    }

    /// Sai da lista de escolha. Os blocos que a usam continuam como estão.
    mutating func deleteActivity(_ id: String) {
        activities.removeAll { $0.id == id }
        quiet[id] = nil
        goals[id] = nil
    }

    // MARK: Silêncio

    /// O que deveria estar silenciado agora: só com o timer correndo. Pausa e tempo esgotado devolvem o som.
    func quietNow(_ now: Date) -> QuietSpan? {
        guard let s = session, !s.isPaused, !s.isOver(now), let rule = quiet[s.category.id] else { return nil }
        return QuietSpan(activity: s.category, rule: rule, until: s.endDate)
    }

    // MARK: Progresso

    /// 0…1. Cada bloco vale 1 item e a água vale 1 item. nil = dia sem registro.
    func score(_ key: DayKey) -> Double? {
        guard let log = days[key], log.waterGoalMl > 0, !log.off else { return nil }
        let blockPoints = log.plannedIDs.reduce(0.0) { $0 + (log.status[$1]?.points ?? 0) }
        let water = min(1, Double(log.waterMl) / Double(log.waterGoalMl))
        return (blockPoints + water) / Double(log.plannedIDs.count + 1)
    }

    static var goodDay: Double { 0.7 }

    /// Dias seguidos com pelo menos 70%. Hoje só soma; não quebra enquanto não acabou.
    func streak(_ now: Date, _ clock: DayClock) -> Int {
        var key = clock.key(for: now)
        var count = (score(key) ?? 0) >= Self.goodDay ? 1 : 0
        key = clock.adding(-1, to: key)
        while days[key]?.off == true || (score(key) ?? 0) >= Self.goodDay {
            if days[key]?.off != true { count += 1 }
            key = clock.adding(-1, to: key)
        }
        return count
    }

    func minutes(_ category: Category, lastDays n: Int, _ now: Date, _ clock: DayClock) -> Int {
        let today = clock.key(for: now)
        return (0..<n).reduce(0) { sum, i in
            sum + log(clock.adding(-i, to: today)).sessions
                .filter { $0.category.id == category.id }.reduce(0) { $0 + $1.minutes }
        }
    }

    /// Foco desde segunda-feira: é o que conta para o objetivo da semana.
    func weekMinutes(_ category: Category, _ now: Date, _ clock: DayClock) -> Int {
        minutes(category, lastDays: (clock.weekday(clock.key(for: now)) + 5) % 7 + 1, now, clock)
    }

    /// Zero tira o objetivo.
    mutating func setGoal(_ minutes: Int, for category: Category) { goals[category.id] = minutes > 0 ? minutes : nil }
}

public enum Starter {
    /// Um dia de exemplo, para testes e demonstração.
    public static func blocks(wake: Int, sleep: Int, categories: Set<Category>, createdAt: Date? = nil) -> [RoutineBlock] {
        let uteis: Set<Int> = [2, 3, 4, 5, 6]
        var out: [RoutineBlock] = []
        if categories.contains(.refeicao) {
            out += [
                RoutineBlock(title: "Café da manhã", category: .refeicao, startMinute: (wake + 30) % 1440, durationMinutes: 30, reminderLead: 0),
                RoutineBlock(title: "Almoço", category: .refeicao, startMinute: 750, durationMinutes: 45, reminderLead: 0),
                RoutineBlock(title: "Lanche", category: .refeicao, startMinute: 960, durationMinutes: 20, reminderLead: 0),
                RoutineBlock(title: "Jantar", category: .refeicao, startMinute: 1170, durationMinutes: 40, reminderLead: 0),
            ]
        }
        if categories.contains(.trabalho) {
            out.append(RoutineBlock(title: "Prioridades do trabalho", category: .trabalho, weekdays: uteis, startMinute: 540, durationMinutes: 50))
        }
        if categories.contains(.treino) {
            out.append(RoutineBlock(title: "Treino", category: .treino, weekdays: [2, 4, 6], startMinute: 1080, durationMinutes: 60, reminderLead: 15))
        }
        if categories.contains(.estudo) {
            out.append(RoutineBlock(title: "Estudo", category: .estudo, weekdays: uteis, startMinute: 1230, durationMinutes: 50))
        }
        if categories.contains(.pessoal) {
            out.append(RoutineBlock(title: "Preparar o amanhã", category: .pessoal, startMinute: (sleep - 45 + 1440) % 1440, durationMinutes: 15))
        }
        for i in out.indices { out[i].createdAt = createdAt }
        return out
    }
    /// O que a conversa inicial oferece, já com um palpite de dias e horários.
    public static func suggestions(wake: Int, sleep: Int) -> [RoutineBlock] {
        let uteis: Set<Int> = [2, 3, 4, 5, 6]
        func at(_ m: Int) -> Int { (m + 1440) % 1440 }
        func own(_ id: String, _ label: String, _ icon: String, _ color: String, timer: Bool = true) -> Category {
            Category(id: id, label: label, icon: icon, color: color, hasTimer: timer)
        }
        func b(_ title: String, _ c: Category, _ start: Int, _ minutes: Int, _ days: Set<Int> = Set(1...7), lead: Int = 5) -> RoutineBlock {
            RoutineBlock(title: title, category: c, weekdays: days, startMinute: at(start), durationMinutes: minutes, reminderLead: lead)
        }
        return [
            b("Trabalho", .trabalho, 540, 540, uteis),
            b("Estudo", .estudo, 1230, 50, uteis),
            b("Treino", .treino, 1080, 60, [2, 4, 6], lead: 15),
            b("Café da manhã", .refeicao, wake + 30, 30, lead: 0),
            b("Almoço", .refeicao, 750, 45, lead: 0),
            b("Lanche", .refeicao, 960, 20, lead: 0),
            b("Jantar", .refeicao, 1170, 40, lead: 0),
            b("Preparar o amanhã", .pessoal, sleep - 45, 15),
            b("Deslocamento", own("deslocamento", "Deslocamento", "carro", "azul", timer: false), 510, 30, uteis),
            b("Casa", own("casa", "Casa", "casa", "marrom"), 600, 60, [7]),
            b("Compras", own("compras", "Compras", "compras", "amarelo"), 660, 60, [7]),
            b("Leitura", own("leitura", "Leitura", "leitura", "roxo"), sleep - 75, 30),
            b("Meditação", own("meditacao", "Meditação", "mente", "menta"), wake + 10, 10, lead: 0),
            b("Banho", own("banho", "Banho", "banho", "menta", timer: false), wake + 15, 15, lead: 0),
            b("Remédio", own("remedio", "Remédio", "remedio", "vermelho", timer: false), wake + 30, 5, lead: 0),
            b("Família", own("familia", "Família", "familia", "rosa", timer: false), 1140, 60),
            b("Pet", own("pet", "Pet", "pet", "marrom", timer: false), wake + 15, 20, lead: 0),
            b("Lazer", own("lazer", "Lazer", "jogo", "roxo", timer: false), 1290, 60),
        ]
    }

    /// O que já vem marcado na conversa.
    public static let usual: Set<String> = ["Trabalho", "Estudo", "Treino", "Café da manhã", "Almoço", "Jantar"]

    /// Um palpite para algo que só a pessoa conhece.
    public static func custom(_ activity: Category) -> RoutineBlock {
        RoutineBlock(title: activity.label, category: activity, startMinute: 1140, durationMinutes: 30)
    }

    public static func question(_ b: RoutineBlock) -> String {
        switch b.title {
        case "Trabalho": "Quando você trabalha?"
        case "Estudo": "Quando você estuda?"
        case "Treino": "Quando você treina?"
        default: "\(b.title): quando é?"
        }
    }

    /// Um assunto da conversa. O mesmo nome em horários diferentes é um assunto só.
    public struct Topic: Equatable, Sendable {
        public var title: String
        public var blocks: [RoutineBlock]
        public var chosen: Bool

        public init(title: String, blocks: [RoutineBlock], chosen: Bool) {
            self.title = title; self.blocks = blocks; self.chosen = chosen
        }
    }

    /// Na primeira vez, os palpites. Depois, a rotina que já existe vem marcada, e o resto fica como sugestão.
    public static func topics(_ d: AppData) -> [Topic] {
        var out: [Topic] = []
        for b in d.blocks.sorted(by: { DayClock.order($0.startMinute) < DayClock.order($1.startMinute) }) {
            if let i = out.firstIndex(where: { $0.title == b.title }) { out[i].blocks.append(b) } else { out.append(.init(title: b.title, blocks: [b], chosen: true)) }
        }
        for var b in suggestions(wake: d.settings.wakeMinute, sleep: d.settings.sleepMinute) where !out.contains(where: { $0.title == b.title }) {
            if let own = d.activities.first(where: { $0.id == b.category.id }) { b.category = own }
            out.append(.init(title: b.title, blocks: [b], chosen: !d.onboarded && usual.contains(b.title)))
        }
        return out
    }

    /// Junta as respostas: guarda as atividades novas e começa a rotina. O que já existia mantém o histórico.
    public static func apply(_ blocks: [RoutineBlock], _ settings: Settings, to d: inout AppData, _ now: Date) {
        d.settings = settings
        let old = d.blocks
        d.blocks = blocks.map { b in
            guard let before = old.first(where: { $0.id == b.id }) else { var b = b; b.createdAt = now; return b }
            // Horário novo vale já hoje, mesmo que o bloco estivesse adiado.
            if before.startMinute != b.startMinute { for key in d.days.keys { d.days[key]!.moves[b.id] = nil } }
            return b
        }
        for b in blocks { d.saveActivity(b.category) }
        d.onboarded = true
    }
}
