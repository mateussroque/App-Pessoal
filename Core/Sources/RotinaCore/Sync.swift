import Foundation

// Mesmas regras de kotlin/core (Sync.kt). Caso em comum: Tests/RotinaCoreTests/sincronia.json.

/// O que um aparelho deixa na pasta para os outros lerem. Cada um escreve só o próprio arquivo, então dois nunca brigam pelo mesmo.
public struct SyncFile: Codable, Equatable, Sendable {
    public var device: String
    public var name: String
    public var data: AppData
    /// Quando cada parte dos dados mudou pela última vez e em qual aparelho. Uma marca sem a parte significa que ela foi apagada.
    public var marks: [String: String]

    public init(device: String, name: String, data: AppData, marks: [String: String] = [:]) {
        self.device = device; self.name = name; self.data = data; self.marks = marks
    }

    /// Tudo o que este aparelho tem, com a marca de agora: é ele que começa a sincronização.
    public mutating func markAll(_ now: Date) { marks = data.parts().mapValues { _ in "\(ms(now))-\(device)" } }

    /// Marca o que mudou para `new`. O relógio de um aparelho pode estar atrasado: a marca nova sempre passa a que ele já conhecia.
    public mutating func change(to new: AppData, _ now: Date) {
        let old = data
        data = new
        // Só os dias mexidos: o histórico inteiro não precisa ser comparado a cada toque.
        let touched = Set(old.days.keys).union(new.days.keys).filter { old.days[$0] != new.days[$0] }
        let a = old.parts(old.days.filter { touched.contains($0.key) }), b = new.parts(new.days.filter { touched.contains($0.key) })
        for key in Set(a.keys).union(b.keys) where a[key] != b[key] {
            let known = marks[key].flatMap { Int64($0.prefix { $0 != "-" }) } ?? 0
            marks[key] = "\(max(ms(now), known + 1))-\(device)"
        }
    }

    /// Junta outra cópia. Em cada parte vale a mudança mais recente. A ordem em que os aparelhos se leem não muda o resultado.
    public mutating func merge(_ theirs: SyncFile) {
        let a = data.parts(), b = theirs.data.parts()
        var parts = a
        for key in Set(b.keys).union(theirs.marks.keys) {
            let ours = marks[key] ?? "", other = theirs.marks[key] ?? ""
            if other > ours { marks[key] = other; parts[key] = b[key] }
            // Mesma marca e só o outro tem a parte: uma versão antiga do app leu a marca sem conhecer a parte.
            else if ours == other, a[key] == nil { parts[key] = b[key] }
        }
        if parts != a { data = AppData(parts, mine: data) }
    }

    /// Este aparelho entra numa sincronização que já existe. Com `keep`, o que só ele tem vai junto; o que tem o mesmo nome fica como está na pasta.
    /// Sem `keep`, fica igual aos outros.
    public mutating func join(_ folder: SyncFile, keep: Bool, _ now: Date) {
        guard keep else {
            data = AppData(folder.data.parts(), mine: data)
            marks = folder.marks
            return
        }
        let names = Set(folder.data.blocks.map { $0.title.lowercased() })
        data.blocks.removeAll { names.contains($0.title.lowercased()) }
        let own = data.parts().keys
        marks = [:]
        merge(folder)
        for key in own where folder.marks[key] == nil { marks[key] = "\(ms(now))-\(device)" }
    }

    /// Quando começou a rotina que está neste arquivo. Arquivos da mesma sincronização têm a mesma origem. nil = ainda não há rotina.
    public var origin: String? { data.onboarded ? marks["pronto"] : nil }

    /// A rotina que já está na pasta: a que começou primeiro. nil = nenhuma.
    public static func routine(in files: [SyncFile]) -> SyncFile? {
        guard let first = files.compactMap(\.origin).min() else { return nil }
        let same = files.filter { $0.origin == first }
        return same.dropFirst().reduce(into: same[0]) { $0.merge($1) }
    }

    /// Fica como deve ser depois de ler a pasta. Se dois começaram separados, sem ver o arquivo um do outro, quem começou depois
    /// se junta ao primeiro, sem repetir o que tem o mesmo nome; o primeiro espera. `others` pode trazer o arquivo deste próprio aparelho.
    public mutating func settle(_ others: [SyncFile], _ now: Date) {
        let own = origin
        if let folder = Self.routine(in: others), let first = folder.origin, own.map({ first < $0 }) ?? true { join(folder, keep: true, now) }
        else { for f in others where f.origin == own { merge(f) } }
    }

    /// Esquece marcas antigas de dias passados: depois de quatro meses, todos os aparelhos já leram.
    public mutating func prune(today: DayKey, _ clock: DayClock) {
        let limit = "dia:" + clock.adding(-120, to: today)
        marks = marks.filter { !$0.key.hasPrefix("dia:") || $0.key >= limit }
    }
}

private func ms(_ d: Date) -> Int64 { Int64((d.timeIntervalSince1970 * 1000).rounded()) }

public extension AppData {
    /// Aplica aqui só o que mudou de `before` para `after`: o que outro aparelho trouxe enquanto a pessoa editava fica.
    mutating func replay(_ before: AppData, _ after: AppData) {
        guard self != before else { self = after; return }
        let a = before.parts(), b = after.parts()
        var mine = parts()
        for key in Set(a.keys).union(b.keys) where a[key] != b[key] { mine[key] = b[key] }
        self = AppData(mine, mine: self)
    }
}

/// Uma parte independente dos dados.
private enum Part: Equatable {
    case yes, int(Int), text(String), block(RoutineBlock), task(WorkTask), activity(Category), plan(Set<UUID>, Int)
    case status(BlockStatus), steps(Set<Int>), snooze(Date), water(WaterEntry), session(SessionRecord), order([UUID])

    /// Datas com precisão de milésimo, a mesma do Android e do Windows.
    static func == (a: Part, b: Part) -> Bool {
        switch (a, b) {
        case (.yes, .yes): true
        case (.int(let x), .int(let y)): x == y
        case (.text(let x), .text(let y)): x == y
        case (.block(let x), .block(let y)): x == y || x.rounded == y.rounded
        case (.task(let x), .task(let y)): x == y || x.rounded == y.rounded
        case (.activity(let x), .activity(let y)): x == y
        case (.order(let x), .order(let y)): x == y
        case (.plan(let x, let g), .plan(let y, let h)): x == y && g == h
        case (.status(let x), .status(let y)): x == y
        case (.steps(let x), .steps(let y)): x == y
        case (.snooze(let x), .snooze(let y)): ms(x) == ms(y)
        case (.water(let x), .water(let y)): x.ml == y.ml && ms(x.at) == ms(y.at)
        case (.session(let x), .session(let y)): x.title == y.title && x.category == y.category && x.minutes == y.minutes && ms(x.at) == ms(y.at)
        default: false
        }
    }
}

private extension Date { var rounded: Date { Date(timeIntervalSince1970: Double(ms(self)) / 1000) } }
private extension RoutineBlock { var rounded: RoutineBlock { var b = self; b.createdAt = createdAt?.rounded; return b } }
private extension WorkTask { var rounded: WorkTask { var t = self; t.createdAt = createdAt.rounded; t.doneAt = doneAt?.rounded; return t } }

private extension AppData {
    /// Os dados em partes, para juntar mudanças feitas em aparelhos diferentes: marcar o almoço num e beber água no outro.
    /// Ficam de fora o que é de cada aparelho: timer em andamento, avisos, mão usada e quem pode interromper.
    func parts(_ only: [DayKey: DayLog]? = nil) -> [String: Part] {
        var out: [String: Part] = [
            "acordar": .int(settings.wakeMinute), "dormir": .int(settings.sleepMinute), "meta": .int(settings.waterGoalMl),
            "copo": .int(settings.cupMl), "intervalo": .int(settings.waterEveryMinutes), "descanso": .int(settings.restSeconds),
        ]
        if onboarded { out["pronto"] = .yes }
        for b in blocks { out["bloco:\(b.id.uuidString)"] = .block(b) }
        for t in tasks {
            // A anotação e cada item à parte: marcar o leite num aparelho e o pão no outro vale para os dois.
            // Também protege do app antigo, que não conhece esses campos e os perderia ao mexer na tarefa.
            let id = t.id.uuidString, items = t.items ?? []
            var bare = t
            bare.note = nil; bare.items = nil
            out["tarefa:\(id)"] = .task(bare)
            if let note = t.note { out["nota:\(id)"] = .text(note) }
            if !items.isEmpty { out["itens:\(id)"] = .order(items.map(\.id)) }
            for i in items {
                out["item:\(id):\(i.id.uuidString)"] = .text(i.text)
                if i.done { out["marcado:\(id):\(i.id.uuidString)"] = .yes }
            }
        }
        for a in activities { out["atividade:\(a.id)"] = .activity(a) }
        for (id, v) in goals { out["objetivo:\(id)"] = .int(v) }
        for (day, log) in only ?? days {
            let p = "dia:\(day):"
            // A ordem do plano não importa: sem isto, dois aparelhos ficariam trocando a mesma lista.
            out[p + "plano"] = .plan(Set(log.plannedIDs), log.waterGoalMl)
            if log.off { out[p + "folga"] = .yes }
            for id in log.removed { out[p + "fora:\(id.uuidString)"] = .yes }
            if !log.note.isEmpty { out[p + "nota"] = .text(log.note) }
            for (id, v) in log.status { out[p + "feito:\(id.uuidString)"] = .status(v) }
            for (id, v) in log.stepsDone { out[p + "passos:\(id.uuidString)"] = .steps(v) }
            for (id, v) in log.snoozes { out[p + "adiado:\(id.uuidString)"] = .snooze(v) }
            for (id, v) in log.moves { out[p + "mudou:\(id.uuidString)"] = .int(v) }
            for (name, v) in log.loads { out[p + "carga:\(name)"] = .int(v) }
            for w in log.water { out[p + "agua:\(ms(w.at))"] = .water(w) }
            for s in log.sessions { out[p + "sessao:\(ms(s.at))"] = .session(s) }
        }
        return out
    }

    /// Monta os dados de volta. O que é só deste aparelho, e a ordem das listas, vem de `mine`.
    init(_ parts: [String: Part], mine: AppData) {
        self = mine
        onboarded = parts["pronto"] != nil
        func int(_ key: String, _ old: Int) -> Int { if case .int(let v)? = parts[key] { v } else { old } }
        settings.wakeMinute = int("acordar", settings.wakeMinute); settings.sleepMinute = int("dormir", settings.sleepMinute)
        settings.waterGoalMl = int("meta", settings.waterGoalMl); settings.cupMl = int("copo", settings.cupMl)
        settings.waterEveryMinutes = int("intervalo", settings.waterEveryMinutes); settings.restSeconds = int("descanso", settings.restSeconds)
        blocks = []; tasks = []; activities = []; days = [:]; goals = [:]
        var items: [String: [TaskItem]] = [:]
        for (key, part) in parts {
            let path = key.split(separator: ":", maxSplits: 3).map(String.init)
            switch part {
            case .block(let b): blocks.append(b)
            case .task(let t): tasks.append(t)
            case .activity(let a): activities.append(a)
            default: break
            }
            if path[0] == "item", case .text(let text) = part, let id = UUID(uuidString: path[2]) {
                items[path[1], default: []].append(TaskItem(id: id, text: text, done: parts["marcado:\(path[1]):\(path[2])"] != nil))
            }
            if path[0] == "objetivo", case .int(let v) = part { goals[path[1]] = v }
            guard path[0] == "dia" else { continue }
            var log = days[path[1]] ?? DayLog()
            let id = path.count > 3 ? UUID(uuidString: path[3]) : nil
            switch part {
            case .plan(let ids, let goal):
                let order = Self.order(mine.days[path[1]]?.plannedIDs ?? [])
                log.plannedIDs = ids.sorted { (order[$0] ?? .max, $0.uuidString) < (order[$1] ?? .max, $1.uuidString) }
                log.waterGoalMl = goal
            case .yes: if path[2] == "folga" { log.off = true } else if path[2] == "fora", let id { log.removed.insert(id) }
            case .text(let v): log.note = v
            case .status(let v): if let id { log.status[id] = v }
            case .steps(let v): if let id { log.stepsDone[id] = v }
            case .snooze(let v): if let id { log.snoozes[id] = v }
            case .int(let v): if path[2] == "carga" { log.loads[path[3]] = v } else if let id { log.moves[id] = v }
            case .water(let v): log.water.append(v)
            case .session(let v): log.sessions.append(v)
            case .block, .task, .activity, .order: break
            }
            days[path[1]] = log
        }
        for i in tasks.indices {
            let id = tasks[i].id.uuidString
            if case .text(let v)? = parts["nota:\(id)"] { tasks[i].note = v }
            guard let list = items[id] else { continue }
            // Item criado em outro aparelho ao mesmo tempo que um daqui: fica no fim.
            var order: [UUID: Int] = [:]
            if case .order(let ids)? = parts["itens:\(id)"] { order = Self.order(ids) }
            tasks[i].items = list.sorted { (order[$0.id] ?? .max, $0.id.uuidString) < (order[$1.id] ?? .max, $1.id.uuidString) }
        }
        for day in days.keys {
            days[day]!.water.sort { $0.at < $1.at }
            days[day]!.sessions.sort { $0.at < $1.at }
        }
        let b = Self.order(mine.blocks.map(\.id)), t = Self.order(mine.tasks.map(\.id)), a = Self.order(mine.activities.map(\.id))
        blocks.sort { (b[$0.id] ?? .max, DayClock.order($0.startMinute), $0.id.uuidString) < (b[$1.id] ?? .max, DayClock.order($1.startMinute), $1.id.uuidString) }
        tasks.sort { (t[$0.id] ?? .max, $0.createdAt, $0.id.uuidString) < (t[$1.id] ?? .max, $1.createdAt, $1.id.uuidString) }
        activities.sort { (a[$0.id] ?? .max, $0.id) < (a[$1.id] ?? .max, $1.id) }
    }

    static func order<T: Hashable>(_ list: [T]) -> [T: Int] { Dictionary(list.enumerated().map { ($1, $0) }, uniquingKeysWith: { a, _ in a }) }
}
