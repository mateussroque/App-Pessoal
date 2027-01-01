import Foundation

// Entende português falado ou escrito, sem internet e sem IA. Mesmas regras de kotlin/core (Fala.kt, Rotina.kt e Tarefa.kt).
// Os dois lados passam pelos casos de Tests/RotinaCoreTests/falas.json e tarefas.json.

/// O que deu para entender de uma rotina contada. Nada é salvo sem a pessoa conferir.
public struct Spoken: Equatable, Sendable {
    public var wake: Int?
    public var sleep: Int?
    public var waterMl: Int?
    public var cupMl: Int?
    public var blocks: [RoutineBlock] = []
    /// Títulos em que o dia ou o horário é palpite, porque a pessoa não disse.
    public var guessed: [String] = []
    /// Trechos que não deu para encaixar.
    public var missed: [String] = []
    /// Títulos em que a pessoa não disse os dias, a hora ou quanto dura.
    var openDays: Set<String> = [], openStart: Set<String> = [], openLength: Set<String> = []

    public init() {}
    public var isEmpty: Bool { wake == nil && sleep == nil && waterMl == nil && cupMl == nil && blocks.isEmpty }
}

/// Um jeito de dizer uma atividade. `topic` é o título dela na conversa inicial, de onde vêm ícone, cor e duração.
struct Lexeme: Equatable {
    enum Kind { case fixed, object, keep, wake, sleep, end, skip }
    var said: [String]
    var kind: Kind
    var title: String
    var topic: String

    static func fold(_ s: String) -> String { String(s.map(foldOne)) }
    static func foldOne(_ c: Character) -> Character {
        String(c).folding(options: [.diacriticInsensitive, .caseInsensitive], locale: nil).lowercased().first ?? c
    }

    static let filler: Set<String> = [
        "a", "o", "as", "os", "de", "do", "da", "dos", "das", "no", "na", "nos", "nas", "em", "um", "uma", "uns", "umas", "ao", "aos", "pra", "para",
        "pro", "pros", "pras", "por", "pelo", "pela", "com", "que", "eu", "me", "meu", "minha", "meus", "minhas", "vou", "ir", "vai", "faco", "fazer",
        "tenho", "ter", "tem", "gosto", "costumo", "comeco", "comecar", "comeca", "estou", "inicio", "iniciar", "entro", "entrar", "chego", "chegar",
        "tomo", "tomar", "sempre", "normalmente", "geralmente", "tambem", "ai", "ne", "bom", "bem", "oi", "ola", "ja", "so", "e", "eh", "ah", "hum",
        "tipo", "quero", "preciso", "gostaria", "mais", "menos", "cerca", "la", "cedo", "tarde", "hora", "horas", "dia", "dias", "semana", "rotina",
        "assim", "seguinte", "basicamente", "como", "ate", "durante", "entre", "partir", "volta", "isso", "acho", "ser", "sao", "esta", "fico",
        "ficar", "agora", "hoje", "amanha", "dura", "duracao", "levo", "levar", "busco", "buscar", "pego", "pegar", "brinco", "brincar", "cuido",
        "cuidar", "bebo", "beber", "agua", "copo", "copos", "ainda", "outra", "outro", "cada", "todo", "toda", "quando", "tudo", "sou", "aqui",
        "seria", "x", "h",
    ]
    static let nearWords: Set<String> = [
        "de", "do", "da", "que", "o", "a", "eu", "me", "ao", "dos", "das", "meu", "minha", "tomar", "chegar", "sair", "terminar", "acabar", "ir",
        "volto", "chego", "saio", "termino",
    ]
    static let notADay: Set<String> = ["via", "vez", "parte", "chamada", "fase", "etapa", "opcao", "temporada", "serie", "edicao"]
    static let dayLeads: Set<String> = [
        "de", "da", "na", "no", "nas", "nos", "as", "aos", "a", "toda", "todo", "todas", "todos", "em", "o", "os", "cada", "so", "apenas",
    ]
    static let leads: Set<String> = ["as", "das", "a", "ao", "o", "de", "da", "do", "pelas", "desde", "entre", "ate", "umas", "para", "pra"]
    static let weekdays: [String: Int] = [
        "domingo": 1, "domingos": 1, "dom": 1, "segunda": 2, "segundas": 2, "seg": 2, "terca": 3, "tercas": 3, "quarta": 4, "quartas": 4, "qua": 4,
        "quinta": 5, "quintas": 5, "qui": 5, "sexta": 6, "sextas": 6, "sex": 6, "sabado": 7, "sabados": 7, "sab": 7,
    ]

    private static func say(_ kind: Lexeme.Kind, _ topic: String, _ title: String, _ phrases: [String]) -> [Lexeme] {
        phrases.map { Lexeme(said: $0.split(separator: " ").map(String.init), kind: kind, title: title, topic: topic) }
    }
    /// Uma palavra por atividade, com o próprio nome como título.
    private static func keep(_ topic: String, _ words: [String]) -> [Lexeme] { words.flatMap { say(.keep, topic, $0, [fold($0)]) } }

    /// As frases mais longas primeiro: "café da manhã" antes de "café".
    static let all: [Lexeme] = groups.flatMap { $0 }.enumerated()
        .sorted { ($0.element.said.count, $1.offset) > ($1.element.said.count, $0.offset) }.map(\.element)

    private static let groups: [[Lexeme]] = [
        say(.wake, "", "", ["acordo", "acordar", "levanto", "levantar", "desperto", "acordando", "meu dia comeca"]),
        say(.sleep, "", "", ["durmo", "dormir", "deito", "deitar", "vou para a cama", "vou pra cama"]),
        say(.end, "", "", ["saio", "sair", "volto", "voltar", "termino", "terminar", "acabo", "acabar", "largo", "termina", "acaba"]),
        say(.skip, "Trabalho", "Casa cheguei", ["chego em casa", "chegar em casa"]),
        say(.fixed, "Café da manhã", "Café da manhã", ["cafe da manha", "cafe", "desjejum"]),
        say(.fixed, "Almoço", "Almoço", ["almoco", "almocar"]),
        say(.fixed, "Lanche", "Lanche", ["lanche", "lancho", "lanchar", "cafe da tarde", "merenda"]),
        say(.fixed, "Jantar", "Jantar", ["janto", "jantar", "janta", "ceia"]),
        say(.fixed, "Trabalho", "Trabalho", ["trabalho", "trabalhar", "trabalhando", "trampo", "expediente", "servico", "escritorio", "home office", "emprego"]),
        say(.object, "Estudo", "Estudo", ["estudo", "estudar", "estudos", "estudando"]),
        say(.fixed, "Treino", "Treino", ["treino", "treinar", "treinando", "malho", "malhar", "exercicio", "exercicios", "atividade fisica"]),
        say(.fixed, "Leitura", "Leitura", ["leitura", "leio", "ler", "lendo"]),
        say(.fixed, "Meditação", "Meditação", ["meditacao", "medito", "meditar"]),
        say(.fixed, "Banho", "Banho", ["banho"]),
        say(.fixed, "Remédio", "Remédio", ["remedio", "remedios"]),
        say(.fixed, "Família", "Família", ["familia", "filhos", "filho", "filha", "criancas"]),
        say(.fixed, "Pet", "Pet", ["pet", "cachorro", "cachorra", "gato", "gata", "passear com o cachorro", "passeio com o cachorro", "passear com a cachorra", "passeio com a cachorra"]),
        say(.fixed, "Casa", "Casa", ["arrumar a casa", "arrumo a casa", "limpar a casa", "limpo a casa", "cuidar da casa", "cuido da casa", "limpeza"]),
        say(.fixed, "Compras", "Compras", ["compras", "supermercado", "mercado"]),
        say(.fixed, "Deslocamento", "Deslocamento", ["saio de casa", "sair de casa", "volto pra casa", "volto para casa", "voltar pra casa", "voltar para casa", "deslocamento", "transito", "onibus"]),
        say(.fixed, "Lazer", "Lazer", ["lazer", "descanso", "descansar", "relaxar", "relaxo", "netflix", "televisao", "tv", "serie", "series", "assisto serie", "assistir serie", "assisto tv", "videogame", "jogar videogame", "jogo videogame"]),
        say(.fixed, "Treino", "Corrida", ["corro", "correr", "corrida"]),
        say(.fixed, "Treino", "Natação", ["nado", "nadar", "natacao"]),
        say(.fixed, "Treino", "Pedalada", ["pedalo", "pedalar", "pedalada", "bike"]),
        say(.fixed, "Treino", "Caminhada", ["caminhar", "caminhada"]),
        say(.fixed, "Treino", "Futebol", ["futebol", "jogo bola", "jogar bola", "jogo futebol", "jogar futebol"]),
        say(.fixed, "Casa", "Cozinhar", ["cozinho", "cozinhar"]),
        say(.fixed, "Pessoal", "Oração", ["oracao", "rezo", "rezar", "orar"]),
        say(.fixed, "Pessoal", "Preparar o amanhã", ["preparar o amanha", "preparo o amanha", "planejar o dia"]),
        keep("Treino", ["Academia", "Musculação", "Vôlei", "Basquete", "Pilates", "Yoga", "Ioga", "Crossfit", "Luta", "Boxe", "Dança", "Funcional", "Alongamento", "Spinning", "Tênis"]),
        keep("Estudo", ["Aula", "Aulas", "Faculdade", "Curso", "Escola", "Colégio", "Cursinho", "Universidade", "Inglês", "Espanhol", "Francês", "Alemão", "Italiano", "Japonês", "Concurso", "TCC"]),
        keep("Trabalho", ["Reunião", "Estágio", "Daily"]),
        keep("Remédio", ["Vitamina", "Vitaminas", "Creatina", "Suplemento"]),
        keep("Casa", ["Faxina", "Louça", "Roupa"]),
        keep("Pessoal", ["Terapia", "Psicóloga", "Psicólogo", "Dentista", "Igreja", "Missa", "Culto", "Diário"]),
    ]
}

/// Um horário como foi dito: "sete" pode ser da manhã ou da noite até alguém dizer.
struct SaidTime: Equatable {
    var hour: Int
    var minute: Int
    var period: String?
    var exact: Bool

    var clock: Int {
        let h = switch period {
        case "tarde": hour < 12 ? hour + 12 : hour
        case "noite": (5...11).contains(hour) ? hour + 12 : hour == 12 ? 0 : hour
        case "madrugada", "manha": hour == 12 ? 0 : hour
        default: hour
        }
        return h * 60 + minute
    }
}

struct Piece {
    enum What {
        case time(SaidTime?, SaidTime?)
        case length(Int)
        case days(Set<Int>, guess: Bool)
        case period(String)
        /// -1 antes, 0 junto, 1 depois.
        case near(Int, Lexeme)
        case water(goal: Int?, cup: Int?, cups: Int?)
        case name(Lexeme)
        case stop(hard: Bool, then: Bool)
        case word
    }
    var from: Int
    var to: Int
    var what: What

    var isStop: Bool { if case .stop = what { true } else { false } }
    var isName: Bool { if case .name = what { true } else { false } }
    var isTimed: Bool { switch what { case .time, .near: true; default: false } }
}

/// Separa o texto em horários, dias, durações e nomes. Serve para a rotina e para as tarefas.
struct Reader {
    struct Token { var text: String; var from: Int; var to: Int }

    let raw: [Character]
    let tokens: [Token]

    init(_ text: String) {
        let raw = Array(text.precomposedStringWithCanonicalMapping)
        var out: [Token] = []
        var i = 0
        func digit(_ k: Int) -> Bool { k < raw.count && raw[k].isASCII && raw[k].isNumber }
        while i < raw.count {
            var j = i + 1
            if digit(i) {
                while digit(j) { j += 1 }
                // "2,5 litros"
                if j < raw.count, raw[j] == "," || raw[j] == ".", digit(j + 1) { j += 1; while digit(j) { j += 1 } }
            } else if raw[i].isLetter {
                while j < raw.count, raw[j].isLetter { j += 1 }
            }
            if raw[i].isNewline { out.append(Token(text: "\n", from: i, to: j)) } else if !raw[i].isWhitespace {
                out.append(Token(text: String(raw[i..<j].map(Lexeme.foldOne)), from: i, to: j))
            }
            i = j
        }
        self.raw = raw
        tokens = out
    }

    func t(_ i: Int) -> String { tokens.indices.contains(i) ? tokens[i].text : "" }
    func original(_ from: Int, _ to: Int) -> String { from >= to ? "" : String(raw[tokens[from].from..<tokens[to - 1].to]) }
    private func has(_ i: Int, _ words: Set<String>) -> Bool { words.contains(t(i)) }
    private func startsWithDigit(_ i: Int) -> Bool { t(i).first.map { $0.isASCII && $0.isNumber } ?? false }

    // MARK: Números

    static let all = Set(1...7), workdays = Set(2...6)
    private static let timesAWeek: [Int: Set<Int>] = [1: [4], 2: [3, 5], 3: [2, 4, 6], 4: [2, 3, 5, 6], 5: workdays, 6: Set(2...7), 7: all]
    private static let periods: Set<String> = ["manha", "tarde", "noite", "madrugada"]
    private static let hour: Set<String> = ["h", "hs", "hr", "hrs", "hora", "horas"]
    private static let minutes: Set<String> = ["min", "mins", "minuto", "minutos"]
    private static let units = hour.union(minutes).union(["litro", "litros", "l", "ml", "copo", "copos", "vezes", "vez", "x", "dias"])
    private static let numbers: [String: Int] = {
        let list = ["zero", "um", "dois", "tres", "quatro", "cinco", "seis", "sete", "oito", "nove", "dez", "onze", "doze", "treze", "quatorze", "quinze",
                    "dezesseis", "dezessete", "dezoito", "dezenove", "vinte"]
        let base = Dictionary(uniqueKeysWithValues: list.enumerated().map { ($1, $0) })
        return base.merging(["uma": 1, "duas": 2, "catorze": 14, "trinta": 30, "quarenta": 40, "cinquenta": 50]) { a, _ in a }
    }()

    private func number(_ i: Int) -> (Double, Int)? {
        if startsWithDigit(i) { return Double(t(i).replacingOccurrences(of: ",", with: ".")).map { ($0, i + 1) } }
        guard let n = Self.numbers[t(i)] else { return nil }
        if n >= 20, n % 10 == 0, t(i + 1) == "e", let u = Self.numbers[t(i + 2)], (1...9).contains(u) { return (Double(n + u), i + 3) }
        return (Double(n), i + 1)
    }

    private func whole(_ i: Int) -> (Int, Int)? {
        guard let (n, next) = number(i), n == n.rounded(), n < 1_000_000 else { return nil }
        return (Int(n), next)
    }

    // MARK: Horários

    private func period(_ i: Int) -> (String, Int)? {
        if has(i, ["da", "de", "a", "na", "pela", "do"]), Self.periods.contains(t(i + 1)) { return (t(i + 1), i + 2) }
        if t(i) == "am" { return ("manha", i + 1) }
        if t(i) == "pm" { return ("tarde", i + 1) }
        return nil
    }

    /// Lê "9h30", "seis e meia", "meio-dia", "quinze para as sete". `strong`: a forma por si só já é um horário.
    private func clock(_ i: Int) -> (time: SaidTime, strong: Bool, next: Int)? {
        var j = i
        let hour: Int
        var minute = 0, exact = false, strong = false
        let dash = t(i + 1) == "-" ? 1 : 0
        if t(i) == "meio" && t(i + 1 + dash) == "dia" || t(i) == "meia" && t(i + 1 + dash) == "noite" {
            hour = t(i) == "meio" ? 12 : 0
            exact = true; strong = true; j = i + 2 + dash
        } else {
            guard let (n, next) = whole(i) else { return nil }
            if (1...29).contains(n), has(next, ["para", "pra", "pras", "pro"]) {
                let k = next + 1 + (has(next + 1, ["as", "a", "o"]) ? 1 : 0)
                if let base = clock(k) {
                    let total = (base.time.hour * 60 + base.time.minute - n + 1440) % 1440
                    return (SaidTime(hour: total / 60, minute: total % 60, period: base.time.period, exact: base.time.exact), true, base.next)
                }
            }
            if n > 24 {
                // "vinte e cinco" não é hora: são 20:05.
                guard (25...29).contains(n), !startsWithDigit(i) else { return nil }
                return (SaidTime(hour: 20, minute: n - 20, period: nil, exact: true), false, next)
            }
            hour = n; j = next
            exact = t(i).count == 2 && t(i).hasPrefix("0")
            if t(j) == ":", let (m, after) = whole(j + 1), m < 60 {
                minute = m; j = after; strong = true
                if has(j, Self.hour) { j += 1 }
            } else if has(j, Self.hour) {
                j += 1; strong = hour > 4
                if startsWithDigit(j), let (m, after) = whole(j), m < 60, !has(after, Self.units) { minute = m; j = after }
            }
        }
        if minute == 0, t(j) == "e" {
            if t(j + 1) == "meia", !has(j + 2, ["hora", "noite", "-"]) { minute = 30; j += 2 }
            else if let (m, after) = whole(j + 1), (1...59).contains(m), !has(after, Self.units), t(after) != ":" { minute = m; j = after }
            if minute > 0 { strong = true; if has(j, Self.minutes) { j += 1 } }
        }
        if t(j) == "em", t(j + 1) == "ponto" { j += 2 }
        var name: String?
        if let (p, after) = period(j) { name = p; j = after; strong = true }
        return (SaidTime(hour: hour % 24, minute: minute, period: name, exact: exact || hour > 12 || hour == 0), strong, j)
    }

    func time(_ i: Int) -> Piece? {
        var j = i
        if t(j) == "la", has(j + 1, ["pelas", "pra", "por", "para"]) { j += 1 }
        if t(j) == "por", t(j + 1) == "volta" { j += 2 }
        if t(j) == "a", t(j + 1) == "partir" { j += 2 }
        var lead = ""
        if has(j, Lexeme.leads) {
            lead = t(j)
            if lead == "a", raw[tokens[j].from] == "à" || raw[tokens[j].from] == "À" { lead = "as" }
            j += 1
            if ["de", "desde", "entre", "ate", "pra", "para"].contains(lead), has(j, ["as", "a", "o", "ao"]) {
                j += 1
                if lead == "para" || lead == "pra" { lead = "as" }
            }
        }
        guard let first = clock(j) else { return nil }
        if lead == "ate" { return Piece(from: i, to: first.next, what: .time(nil, first.time)) }
        var k = first.next
        let link: Bool
        if t(k) == "e" { link = lead == "entre"; k += 1 } else if has(k, ["ate", "a", "as", "ao", "-", "–"]) { link = true; k += 1 } else { link = false }
        if link {
            if has(k, ["as", "a", "o", "ao"]) { k += 1 }
            if let second = clock(k) { return Piece(from: i, to: second.next, what: .time(first.time, second.time)) }
        }
        let valid = first.strong || ["as", "das", "pelas", "ao"].contains(lead) || lead == "o" && first.time.hour == 12
        return valid ? Piece(from: i, to: first.next, what: .time(first.time, nil)) : nil
    }

    func length(_ i: Int) -> Piece? {
        var j = i
        let lead = has(j, ["por", "durante", "umas", "uns", "cerca", "com", "de"])
        if lead {
            j += 1
            if has(j, ["umas", "uns", "cerca", "volta"]) { j += 1 }
            if t(j) == "de" { j += 1 }
        }
        func piece(_ to: Int, _ minutes: Int) -> Piece { Piece(from: i, to: to, what: .length(minutes)) }
        if t(j) == "meia", t(j + 1) == "hora" { return piece(j + 2, 30) }
        if t(j) == "hora", t(j + 1) == "e", t(j + 2) == "meia" { return piece(j + 3, 90) }
        guard let (n, next) = number(j) else { return nil }
        if has(next, Self.minutes) { return (1...600).contains(n) ? piece(next + 1, Int(n)) : nil }
        guard has(next, Self.hour), n <= 16, period(next + 1) == nil else { return nil }
        // "Durmo oito horas" conta sono, não um horário.
        if !lead, n > 4, !has(i - 1, ["durmo", "dormir", "dormindo"]) { return nil }
        var minutes = Int(n * 60), k = next + 1
        let and = t(k) == "e" ? 1 : 0
        if and == 1, t(k + 1) == "meia" { minutes += 30; k += 2 }
        else if let (m, after) = whole(k + and), (1...59).contains(m), has(after, Self.minutes) || and == 0 && startsWithDigit(k) {
            minutes += m
            k = after + (has(after, Self.minutes) ? 1 : 0)
        }
        return piece(k, minutes)
    }

    // MARK: Dias

    private func skipDayWords(_ i: Int) -> Int { var j = i; while has(j, Lexeme.dayLeads) { j += 1 }; return j }

    private func day(_ i: Int, inList: Bool = false) -> (Int, Int)? {
        guard let d = Lexeme.weekdays[t(i)] ?? (inList && t(i) == "ter" ? 3 : nil) else { return nil }
        if t(i + 1) == "-", t(i + 2).hasPrefix("feira") { return (d, i + 3) }
        if t(i + 1).hasPrefix("feira") { return (d, i + 2) }
        return has(i + 1, Lexeme.notADay) ? nil : (d, i + 1)
    }

    func days(_ i: Int) -> (days: Set<Int>, guess: Bool, to: Int)? {
        if t(i) == "diariamente" { return (Self.all, false, i + 1) }
        if let (n, j) = whole(i), has(j, ["vezes", "vez", "x", "dias"]), has(j + 1, ["por", "na", "a", "da"]), t(j + 2) == "semana", let set = Self.timesAWeek[n] {
            return (set, n < 7, j + 3)
        }
        let start = skipDayWords(i)
        let every = (i..<start).contains { t($0).hasPrefix("tod") || t($0) == "cada" }
        var set: Set<Int>?, j = start
        if has(j, ["fim", "fins", "final", "finais"]), t(j + 1) == "de", t(j + 2) == "semana" { set = [1, 7]; j += 3 }
        else if t(j).hasPrefix("dia"), t(j + 1) == "de", t(j + 2) == "semana" { set = Self.workdays; j += 3 }
        else if has(j, ["dia", "dias"]), has(j + 1, ["util", "uteis"]) { set = Self.workdays; j += 2 }
        else if t(j) == "durante", t(j + 1) == "a", t(j + 2) == "semana" { set = Self.workdays; j += 3 }
        else if t(j) == "semana", has(j + 1, ["toda", "inteira"]) { set = Self.all; j += 2 }
        else if has(j, ["dia", "dias"]), every { set = Self.all; j += 1 }
        else if t(j) == "dia", t(j + 1) == "sim" {
            set = [2, 4, 6]; j += 2
            for w in [",", "e", "dia", "nao"] where t(j) == w { j += 1 }
        }
        if set == nil {
            guard var (d, next) = day(start) else { return nil }
            var found = Set<Int>(), closed = false
            while true {
                found.insert(d); j = next
                var to: (Int, Int)?
                if t(j) == "ate" { to = day(skipDayWords(j + 1), inList: true) } else if has(j, ["a", "ao"]) { to = day(skipDayWords(j + 1), inList: true) }
                if let to {
                    var x = d
                    while x != to.0 { x = x % 7 + 1; found.insert(x) }
                    j = to.1
                }
                var m = j, last = false
                if t(m) == "," { m += 1 }
                if t(m) == "e" { m += 1; last = true }
                // Depois do "e" a lista acabou: ", sábado corro" já é outra coisa.
                guard m > j, !closed || last, let more = day(skipDayWords(m), inList: true) else { break }
                closed = closed || last
                (d, next) = more
            }
            set = found
        }
        var out = set ?? []
        if has(j, ["menos", "exceto", "tirando", "fora"]), let but = days(j + 1) { out.subtract(but.days); j = but.to }
        return (out, false, j)
    }

    // MARK: O resto

    private func water(_ i: Int) -> Piece? {
        guard let (n, j) = number(i) else { return nil }
        func drop(_ k: Int) -> Int { has(k, ["de", "d"]) && t(k + 1) == "agua" ? k + 2 : k }
        func piece(_ to: Int, goal: Int? = nil, cup: Int? = nil, cups: Int? = nil) -> Piece { Piece(from: i, to: to, what: .water(goal: goal, cup: cup, cups: cups)) }
        func within(_ v: Double, _ r: ClosedRange<Double>) -> Int? { r.contains(v) ? Int(v) : nil }
        if has(j, ["litro", "litros", "l"]) {
            var ml = n * 1000, k = j + 1
            if t(k) == "e", t(k + 1) == "meio" { ml += 500; k += 2 }
            return piece(drop(k), goal: within(ml, 500...6000))
        }
        if t(j) == "e", t(j + 1) == "meio", t(j + 2).hasPrefix("litro") { return piece(drop(j + 3), goal: within((n + 0.5) * 1000, 500...6000)) }
        if t(j) == "ml" {
            let cup = t(i - 1) == "de" && has(i - 2, ["copo", "copos", "garrafa", "garrafinha"])
            return cup ? piece(drop(j + 1), cup: within(n, 50...1000)) : piece(drop(j + 1), goal: within(n, 1000...6000))
        }
        if t(j).hasPrefix("copo"), has(j + 1, ["de", "d"]), t(j + 2) == "agua", (2...20).contains(n) {
            if t(j + 3) == "de", t(j + 5) == "ml", let (ml, _) = whole(j + 4), (50...1000).contains(ml) { return piece(j + 6, cup: ml, cups: Int(n)) }
            return piece(j + 3, cups: Int(n))
        }
        return nil
    }

    private func name(_ i: Int) -> (Lexeme, Int)? {
        Lexeme.all.first { l in l.said.indices.allSatisfy { t(i + $0) == l.said[$0] } }.map { ($0, i + $0.said.count) }
    }

    private func near(_ i: Int) -> Piece? {
        var side = 0, j = i + 1
        switch t(i) {
        case "depois":
            guard has(j, ["de", "do", "da", "que", "dos", "das"]) else { return nil }
            side = 1
        case "apos": side = 1
        case "antes": side = -1
        case "quando", "ao": break
        case "assim": guard t(j) == "que" else { return nil }
        case "na", "no", "durante":
            if t(j) == "hora" { j += 1 }
            while has(j, ["do", "o", "da"]) { j += 1 }
            guard let (l, end) = name(j), l.title == "Almoço" else { return nil }
            return Piece(from: i, to: end, what: .near(0, l))
        default: return nil
        }
        for _ in 0..<4 where name(j) == nil && has(j, Lexeme.nearWords) { j += 1 }
        guard let (l, end) = name(j), side != 0 || l.kind == .wake || l.kind == .skip else { return nil }
        return Piece(from: i, to: end, what: .near(side, l))
    }

    func pieces() -> [Piece] {
        var out: [Piece] = []
        var i = 0
        while i < tokens.count {
            let p = piece(i)
            if let p { out.append(p) }
            i = p?.to ?? i + 1
        }
        return out
    }

    private func piece(_ i: Int) -> Piece? {
        let w = t(i)
        func one(_ what: Piece.What) -> Piece { Piece(from: i, to: i + 1, what: what) }
        if [".", ";", "!", "?", "\n"].contains(w) { return one(.stop(hard: true, then: false)) }
        if w == "," || w == ":" { return one(.stop(hard: false, then: false)) }
        if let p = near(i) ?? water(i) ?? length(i) ?? time(i) { return p }
        if let d = days(i) { return Piece(from: i, to: d.to, what: .days(d.days, guess: d.guess)) }
        if let (l, end) = name(i) { return Piece(from: i, to: end, what: .name(l)) }
        if w != "am", w != "pm", let (p, end) = period(i) { return Piece(from: i, to: end, what: .period(p)) }
        if w == "e" || w == "entao" { return one(.stop(hard: false, then: false)) }
        if ["depois", "dai", "seguida"].contains(w) { return one(.stop(hard: false, then: true)) }
        guard let c = w.first, c.isLetter || c.isNumber, !Lexeme.filler.contains(w) else { return nil }
        return one(.word)
    }
}

// MARK: - Rotina

/// Um trecho da fala: um nome e o que foi dito sobre ele.
private struct Part {
    var then = false
    var opens = false
    var lexeme: Lexeme?
    var other: Lexeme?
    var first = -1, last = -1
    var times: [(start: SaidTime?, end: SaidTime?)] = []
    var timeFirst = false
    var days: Set<Int>?
    var guessDays = false
    var daysFirst = false
    var length: Int?
    var period: String?
    var near: (side: Int, lexeme: Lexeme)?
    var water = false
    var from = -1, to = -1

    var named: Bool { lexeme != nil || first >= 0 }
    var told: Bool { !times.isEmpty || length != nil || near != nil || period != nil || days != nil && !daysFirst }
    mutating func word(_ p: Piece) { if first < 0 { first = p.from }; last = p.to }

    /// Quebra a fala em trechos. Quem fala não dita vírgulas, então um nome novo depois de um horário também separa.
    static func split(_ reader: Reader) -> [Part] {
        var out: [Part] = []
        var p = Part(opens: true)
        func open(then: Bool = false, hard: Bool = false) { out.append(p); p = Part(then: then, opens: hard) }
        let pieces = reader.pieces()
        for (i, piece) in pieces.enumerated() {
            switch piece.what {
            case .stop(let hard, let then):
                // "e depois" é uma separação só.
                if p.from < 0 { p = Part(then: p.then || then, opens: p.opens || hard) } else { open(then: then, hard: hard) }
                continue
            case .name(let l):
                if p.lexeme == nil, !(p.first >= 0 && p.told) { p.lexeme = l; p.first = -1; p.last = -1 }
                else if let mine = p.lexeme, !p.told { if mine.kind == .end { p.other = l } else { p.word(piece) } }
                else { open(); p.lexeme = l }
            case .word:
                if !p.named || !p.told || p.lexeme == nil && p.timeFirst || p.last == piece.from { p.word(piece) }
                // Palavra solta depois do horário só vira outra atividade se tiver o próprio horário.
                else if pieces[(i + 1)...].prefix(while: { !$0.isStop && !$0.isName }).contains(where: \.isTimed) { open(); p.word(piece) }
            case .time(let a, let b):
                if !p.times.isEmpty, p.timeFirst, p.named { open() }
                if !p.named, p.times.isEmpty { p.timeFirst = true }
                p.times.append((a, b))
            case .days(let d, let guess):
                if p.days != nil { open() }
                p.daysFirst = !p.named; p.days = d; p.guessDays = guess
            case .near(let side, let l):
                if p.named, p.near != nil || !p.times.isEmpty { open() }
                p.near = (side, l)
            case .length(let m):
                // "Das 9 às 18 com uma hora de almoço": a duração é do que vem depois.
                if p.named, p.times.contains(where: { $0.end != nil }), i + 1 < pieces.count, pieces[i + 1].isName { open() }
                if p.length == nil { p.length = m }
            case .period(let name): if p.period == nil { p.period = name }
            case .water: p.water = true
            }
            if p.from < 0 { p.from = piece.from }
            p.to = piece.to
        }
        out.append(p)
        return out.filter { $0.from >= 0 }
    }

    func title(_ reader: Reader) -> String {
        let words = first >= 0 ? reader.original(first, last) : ""
        var name = words
        if let l = lexeme {
            if l.kind == .fixed || words.isEmpty { name = l.title }
            else if l.kind == .keep, let at = (from..<to).first(where: { reader.t($0) == l.said[0] }) { name = reader.original(at, last) }
        }
        return String((name.prefix(1).uppercased() + name.dropFirst()).prefix(40))
    }
}

private struct Item {
    var title: String
    var lexeme: Lexeme?
    var then: Bool
    /// Cada horário com os próprios dias, se foram ditos: "segunda às 7 e quarta às 8".
    var slots: [(start: SaidTime, end: SaidTime?, days: Set<Int>?)] = []
    var days: Set<Int>?
    var guessDays = false
    var length: Int?
    var period: String?
    var near: (side: Int, lexeme: Lexeme)?
    var end: SaidTime?
    var topic: String { lexeme?.topic ?? "Pessoal" }

    mutating func add(_ times: [(start: SaidTime?, end: SaidTime?)], on days: Set<Int>?) {
        for t in times { if let start = t.start { slots.append((start, t.end, days)) } else { end = t.end } }
    }
}

public extension Spoken {
    /// Entende uma rotina contada em português. `settings` dá os palpites para o que faltar.
    init(hearing text: String, settings: Settings = Settings()) {
        self.init()
        let reader = Reader(text)
        var cups: Int?
        for case .water(let g, let c, let n) in reader.pieces().map(\.what) { waterMl = g ?? waterMl; cupMl = c ?? cupMl; cups = n ?? cups }
        if waterMl == nil, let cups { waterMl = cups * (cupMl ?? settings.cupMl) }

        var items: [Item] = []
        var wake: SaidTime?, sleep: SaidTime?
        var sentence: Set<Int>?
        var waiting: [(start: SaidTime?, end: SaidTime?)] = []
        var named = false, restDay = false
        for var p in Part.split(reader) {
            if p.opens { if named { sentence = nil }; named = false }
            let last = items.indices.last
            guard p.named else {
                if !p.times.isEmpty { if let last { items[last].add(p.times, on: p.days) } else { waiting = p.times } }
                else if let said = p.days {
                    if let last, items[last].days == nil, named { items[last].days = said; items[last].guessDays = p.guessDays } else { sentence = said }
                }
                if let last {
                    items[last].length = items[last].length ?? p.length
                    if items[last].near == nil, items[last].slots.isEmpty { items[last].near = p.near }
                    items[last].period = items[last].period ?? p.period
                }
                continue
            }
            if let said = p.days, p.daysFirst, !named { sentence = said }
            let first = !named
            named = true
            let times = p.times.isEmpty ? waiting : p.times
            let clock = times.first.flatMap { $0.start ?? $0.end }
            // "Tomo um café às 16h" não é o café da manhã.
            if let l = p.lexeme, l.title == "Café da manhã", l.said.count == 1, let clock, (13...23).contains(clock.hour) || clock.period == "tarde" {
                p.lexeme = Lexeme.all.first { $0.title == "Lanche" }
            }
            switch p.lexeme?.kind {
            case .wake:
                // O app tem um horário só: o dos dias de semana vale mais que o do sábado.
                if clock != nil, wake == nil || restDay { wake = clock; restDay = (p.days ?? sentence).map { !$0.isEmpty && $0.isSubset(of: [1, 7]) } ?? false }
            case .sleep: if sleep == nil { sleep = clock }
            case .skip: break
            case .end:
                if let i = items.lastIndex(where: { p.other != nil && $0.topic == p.other?.topic }) ?? last { items[i].end = clock ?? items[i].end }
            default:
                // O nome sozinho de algo conhecido vale: vira palpite. Uma palavra solta, não.
                if p.lexeme == nil, !p.told, times.isEmpty { if !p.water { missed.append(reader.original(p.from, p.to)) }; continue }
                var item = Item(title: p.title(reader), lexeme: p.lexeme, then: p.then)
                item.add(times, on: nil)
                item.days = p.days ?? sentence.flatMap { first || $0.count >= 5 || $0 == [1, 7] ? $0 : nil }
                item.guessDays = p.guessDays
                item.length = p.length; item.period = p.period; item.near = p.near
                items.append(item)
            }
            waiting = []
        }

        self.wake = wake.map { $0.exact || $0.period != nil ? $0.clock : $0.hour * 60 + $0.minute }.flatMap { $0 >= DayClock.cutoffMinute ? $0 : nil }
        self.sleep = sleep.map { $0.exact || $0.period != nil ? $0.clock : (7...11).contains($0.hour) ? $0.hour * 60 + 720 + $0.minute : $0.hour % 12 * 60 + $0.minute }
        let wakeAt = self.wake ?? settings.wakeMinute, sleepAt = self.sleep ?? settings.sleepMinute
        var placer = Placer(items: items, hints: Starter.suggestions(wake: wakeAt, sleep: sleepAt), wake: wakeAt, sleep: sleepAt)
        blocks = placer.blocks()
        for g in placer.guessed where !guessed.contains(g) { guessed.append(g) }
        func open(_ test: (Item) -> Bool) -> Set<String> { Set(Dictionary(grouping: items, by: \.title).filter { $0.value.allSatisfy(test) }.keys) }
        openDays = open { $0.days == nil && $0.slots.allSatisfy { $0.days == nil } }
        openStart = open { $0.slots.isEmpty && $0.near == nil && $0.period == nil && !$0.then }
        openLength = open { $0.length == nil && $0.end == nil && $0.slots.allSatisfy { $0.end == nil } }
    }
}

public extension Spoken {
    /// Mudando a rotina que já existe: o que a pessoa não disse fica como estava, em vez de virar palpite.
    func over(_ mine: [RoutineBlock]) -> Spoken {
        let old = Dictionary(grouping: mine) { $0.title.lowercased() }
        let new = Dictionary(grouping: blocks) { $0.title.lowercased() }
        var out = self
        out.blocks = blocks.map { b in
            let key = b.title.lowercased()
            guard let before = old[key], let said = new[key] else { return b }
            let paired = said.count == before.count
            let same = paired ? before[said.firstIndex(of: b) ?? 0] : before[0]
            var b = b
            if openDays.contains(b.title) { b.weekdays = paired ? same.weekdays : before.reduce(into: []) { $0.formUnion($1.weekdays) } }
            if openStart.contains(b.title) { b.startMinute = same.startMinute }
            if openLength.contains(b.title) { b.durationMinutes = same.durationMinutes }
            return b
        }
        out.guessed = guessed.filter { old[$0.lowercased()] == nil }
        return out
    }
}

/// Dá dia e hora a cada item, tirando as dúvidas pelo tipo da atividade e pela ordem em que a pessoa contou.
private struct Placer {
    let items: [Item]
    let hints: [RoutineBlock]
    let wake: Int, sleep: Int
    var guessed: [String] = []
    private var placed: [Int: [RoutineBlock]] = [:]

    init(items: [Item], hints: [RoutineBlock], wake: Int, sleep: Int) { self.items = items; self.hints = hints; self.wake = wake; self.sleep = sleep }

    private func hint(_ topic: String) -> RoutineBlock? { hints.first { $0.title == topic } }

    mutating func blocks() -> [RoutineBlock] {
        var cursor = -1
        var before: Set<Int>?
        // Primeiro os que têm horário: os outros podem depender deles ("depois do trabalho").
        for (i, item) in items.enumerated() where !item.slots.isEmpty {
            placed[i] = item.slots.enumerated().map { n, slot in
                let on = slot.days ?? item.days
                // Outro dia, outra ordem: "na terça às 10" não vem depois do que foi dito da segunda.
                var fresh = false
                if let on, let before, on != before { fresh = on.isDisjoint(with: before) || slot.start.hour >= 10 }
                before = on
                let (start, minutes) = span(item, slot.start, slot.end ?? (n == 0 ? item.end : nil), fresh ? -1 : cursor)
                cursor = DayClock.order(start)
                return block(item, start, minutes, on)
            }
        }
        for (i, item) in items.enumerated() where item.slots.isEmpty { placed[i] = [guess(i, item)] }
        return Self.join(items.indices.flatMap { placed[$0] ?? [] })
    }

    private func span(_ item: Item, _ from: SaidTime, _ to: SaidTime?, _ cursor: Int) -> (Int, Int) {
        var start = -1
        // "Das oito às dez da noite": o "da noite" vale para os dois.
        if let to, let p = to.period, from.period == nil, !from.exact {
            let same = SaidTime(hour: from.hour, minute: from.minute, period: p, exact: false).clock
            if DayClock.order(same) < DayClock.order(to.clock) { start = same }
        }
        if start < 0 { start = pick(item, from, cursor) }
        guard let to else { return (start, length(item)) }
        var stop = to.clock
        if to.period == nil, !to.exact {
            let am = to.hour % 12 * 60 + to.minute
            func wait(_ m: Int) -> Int { (m - start - 1 + 1440) % 1440 }
            stop = wait(am) <= wait(am + 720) ? am : am + 720
        }
        return (start, max(5, (stop - start + 1440) % 1440))
    }

    private func pick(_ item: Item, _ t: SaidTime, _ cursor: Int) -> Int {
        if t.exact || t.period != nil { return t.clock }
        let am = t.hour % 12 * 60 + t.minute, pm = am + 720
        if item.period == "manha" { return am }
        if t.hour == 12 { return item.topic == "Jantar" ? am : pm }
        switch item.topic {
        case "Café da manhã": return am
        case "Almoço": return t.hour >= 10 ? am : pm
        case "Lanche": return t.hour < 8 ? pm : am
        case "Jantar": return pm
        case "Trabalho": return t.hour >= 5 ? am : pm
        default: return t.hour < 5 || am < cursor && pm > cursor || item.period == "noite" || item.period == "tarde" ? pm : am
        }
    }

    private func length(_ item: Item) -> Int { item.length ?? hint(item.topic)?.durationMinutes ?? 30 }

    private mutating func guess(_ index: Int, _ item: Item) -> RoutineBlock {
        let minutes = length(item)
        var anchor: (Int, Int)?
        if let near = item.near?.lexeme {
            switch near.kind {
            case .wake: anchor = (wake, wake)
            case .sleep: anchor = (sleep, sleep)
            default:
                let i = items.indices.first { $0 != index && items[$0].topic == near.topic && (items[$0].title == near.title || near.kind != .fixed) }
                anchor = (i != nil ? placed[i!]?.first : hint(near.topic)).map { ($0.startMinute, $0.endMinute) }
            }
        } else if item.then, index > 0 { anchor = placed[index - 1]?.first.map { ($0.startMinute, $0.endMinute) } }
        var start: Int
        if let anchor {
            switch item.near?.side ?? 1 {
            case -1: start = anchor.0 - minutes
            case 0: start = item.near?.lexeme.kind == .skip ? anchor.1 : anchor.0
            default: start = anchor.1
            }
        } else {
            let usual = hint(item.topic)?.startMinute ?? 1140
            let (range, other): (Range<Int>, Int) = switch item.period {
            case "manha": (300..<720, 420)
            case "tarde": (720..<1080, 840)
            case "noite": (1080..<1440, 1200)
            case "madrugada": (0..<300, 240)
            default: (0..<1440, 240)
            }
            start = range.contains(usual) ? usual : other
            guessed.append(item.title)
        }
        start = (start + 1440) % 1440
        let until = item.end.map { span(item, SaidTime(hour: start / 60, minute: start % 60, period: nil, exact: true), $0, -1).1 }
        return block(item, start, until ?? minutes, item.days)
    }

    private mutating func block(_ item: Item, _ start: Int, _ minutes: Int, _ days: Set<Int>?) -> RoutineBlock {
        let hint = hint(item.topic)
        let usual = ["Trabalho", "Estudo", "Treino", "Deslocamento"].contains(item.topic) ? Reader.workdays
            : item.title == item.topic ? hint?.weekdays ?? Reader.all : Reader.all
        if days == nil && usual != Reader.all || item.guessDays { guessed.append(item.title) }
        return RoutineBlock(title: item.title, category: hint?.category ?? .pessoal, weekdays: days ?? usual, startMinute: start,
                            durationMinutes: minutes, reminderLead: hint?.reminderLead ?? 5)
    }

    /// O mesmo no mesmo horário em dias diferentes é um bloco só.
    private static func join(_ list: [RoutineBlock]) -> [RoutineBlock] {
        list.reduce(into: []) { out, b in
            if let i = out.firstIndex(where: { $0.title == b.title && $0.startMinute == b.startMinute && $0.durationMinutes == b.durationMinutes }) {
                out[i].weekdays.formUnion(b.weekdays)
            } else { out.append(b) }
        }
    }
}

public extension Starter {
    /// Leva o que foi dito para a conversa. Na primeira vez, só entra o que a pessoa contou.
    /// Depois, o que ela citou é trocado, com o mesmo bloco de antes, e o resto da rotina continua como estava.
    static func hearing(_ s: Spoken, _ topics: [Topic], review: Bool) -> [Topic] {
        guard !s.blocks.isEmpty else { return topics }
        // Se a pessoa mudou o nome ou a cor de "Casa", a fala usa a dela.
        let own = Dictionary(topics.flatMap(\.blocks).map { ($0.category.id, $0.category) }, uniquingKeysWith: { a, _ in a })
        var said: [(key: String, blocks: [RoutineBlock])] = []
        for var b in s.blocks {
            b.category = own[b.category.id] ?? b.category
            let key = b.title.lowercased()
            if let i = said.firstIndex(where: { $0.key == key }) { said[i].blocks.append(b) } else { said.append((key, [b])) }
        }
        var out = topics
        for i in out.indices {
            guard let n = said.firstIndex(where: { $0.key == out[i].title.lowercased() }) else {
                if !review { out[i].chosen = false }
                continue
            }
            let old = out[i].blocks
            out[i].chosen = true
            out[i].blocks = said.remove(at: n).blocks.enumerated().map { k, b in
                var new = k < old.count ? old[k] : b
                new.title = out[i].title; new.category = k < old.count ? old[k].category : old[0].category
                new.weekdays = b.weekdays; new.startMinute = b.startMinute; new.durationMinutes = b.durationMinutes
                return new
            }
        }
        return out + said.map { Topic(title: $0.blocks[0].title, blocks: $0.blocks, chosen: true) }
    }
}

/// O texto que vai se formando enquanto a pessoa fala. Alguns aparelhos recomeçam do zero depois de uma pausa: o que já foi dito fica.
public struct Dictation: Sendable {
    private var kept: String
    private var live = ""
    public init(_ text: String = "") { kept = text }
    public var text: String { [kept, live].map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }.joined(separator: " ") }

    public mutating func hear(_ now: String) -> String {
        if now.count * 2 < live.count { keep() }
        live = now
        return text
    }

    public mutating func keep() { kept = text; live = "" }
}

/// "Todo dia", "Seg a sex", "Seg, qua e sex".
public func weekdaysText(_ days: Set<Int>) -> String {
    let names = ["dom", "seg", "ter", "qua", "qui", "sex", "sáb"]
    if days.count == 7 { return "Todo dia" }
    if days == Set(2...6) { return "Seg a sex" }
    let list = [2, 3, 4, 5, 6, 7, 1].filter(days.contains).map { names[$0 - 1] }
    let text = list.dropLast().joined(separator: ", ") + (list.count > 1 ? " e " : "") + (list.last ?? "")
    return text.prefix(1).uppercased() + text.dropFirst()
}

// MARK: - Tarefas

/// "Ligar pro dentista amanhã às 15h": o que fazer, separado de quando.
public struct SpokenTask: Equatable, Sendable {
    public var title: String
    public var day: DayKey?
    public var minute: Int?
    public var important = false
    public var repeats: TaskRepeat?
    public var items: [String] = []

    init(title: String, day: DayKey? = nil, minute: Int? = nil, important: Bool = false, repeats: TaskRepeat? = nil) {
        self.title = title; self.day = day; self.minute = minute; self.important = important; self.repeats = repeats
    }

    /// Um pedaço do texto que diz quando, e o que ele quer dizer.
    private struct When { var to: Int; var day: DayKey?; var minute: Int?; var time: SaidTime?; var repeats: TaskRepeat? }

    public init(hearing text: String, today: DayKey, nowMinute: Int, _ clock: DayClock) {
        let r = Reader(text)
        var used = Array(repeating: false, count: r.tokens.count)
        var time: SaidTime?
        var i = 0
        self.init(title: "")
        while i < r.tokens.count {
            let again = repeats == nil ? Self.again(r, i, today, clock, undated: day == nil) : nil
            guard let found = again ?? (day == nil ? Self.date(r, i, today, clock) : nil) ?? (minute == nil && time == nil ? Self.hour(r, i, day != nil || repeats != nil) : nil) else {
                // "Sexta e sábado" são dois dias: uma tarefa só tem um, então fica no nome.
                if let many = r.days(i), many.days.count > 1 { i = many.to } else { i += 1 }
                continue
            }
            // "até sexta", "para amanhã": a ligação vai junto.
            let from = i > 0 && !used[i - 1] && ["ate", "para", "pra", "pro", "em", "na", "no", "de"].contains(r.t(i - 1)) ? i - 1 : i
            for k in from..<found.to { used[k] = true }
            day = found.day ?? day; minute = found.minute ?? minute; time = found.time ?? time; repeats = found.repeats ?? repeats
            i = found.to
        }
        var left = r.tokens.indices.filter { !used[$0] }
        let edges: Set<String> = [",", "-", "–", ";", ":", "e", "."], flags: Set<String> = ["urgente", "importante", "!"]
        func trim() {
            while let k = left.last, edges.contains(r.t(k)) { left.removeLast() }
            while let k = left.first, edges.contains(r.t(k)) { left.removeFirst() }
        }
        trim()
        while left.count > 1, flags.contains(r.t(left[left.count - 1])) { important = true; left.removeLast(); trim() }
        while left.count > 1, flags.contains(r.t(left[0])) { important = true; left.removeFirst(); trim() }
        func capital(_ s: String) -> String { let s = s.trimmingCharacters(in: .whitespacesAndNewlines); return s.prefix(1).uppercased() + s.dropFirst() }
        guard !left.isEmpty else { self.init(title: capital(text)); return }

        var words = ""
        for (n, k) in left.enumerated() {
            if n > 0 { words += left[n - 1] == k - 1 ? String(r.raw[r.tokens[k - 1].to..<r.tokens[k].from]) : " " }
            words += String(r.raw[r.tokens[k].from..<r.tokens[k].to])
        }
        title = capital(words)
        if let split = splitItems(title) { title = split.title; items = split.items }
        if let t = time {
            // Quem anota "às 4" quer dizer 16h; e "às 9", se já passou das 9 hoje, é outro dia.
            minute = t.exact || t.period != nil ? t.clock : t.hour == 12 ? 720 + t.minute : (t.hour < 7 ? t.hour + 12 : t.hour) * 60 + t.minute
        }
        if repeats == Self.everyWeek { repeats = TaskRepeat(days: [clock.weekday(day ?? today)]) }
        if day == nil, let repeats {
            // "Toda semana" vale para o dia dito ou, sem ele, para o de hoje.
            let first = minute.map { DayClock.order($0) > DayClock.order(nowMinute) } ?? true ? 0 : 1
            day = repeats.days.isEmpty ? today : (first..<first + 7).map { clock.adding($0, to: today) }.first { repeats.days.contains(clock.weekday($0)) }
        }
        if day == nil, let minute { day = DayClock.order(minute) > DayClock.order(nowMinute) ? today : clock.adding(1, to: today) }
    }

    private static let everyWeek = TaskRepeat()
    private static let plural: Set<String> = ["segundas", "tercas", "quartas", "quintas", "sextas", "sabados", "domingos", "uteis", "diariamente"]

    /// "Todo dia 5", "toda segunda", "todo mês": só com uma palavra que diga que repete.
    private static func again(_ r: Reader, _ i: Int, _ today: DayKey, _ clock: DayClock, undated: Bool) -> When? {
        switch r.t(i) {
        case "mensalmente": return When(to: i + 1, repeats: .monthly)
        case "anualmente": return When(to: i + 1, repeats: .yearly)
        case "semanalmente": return When(to: i + 1, repeats: everyWeek)
        default: break
        }
        let every = r.t(i).hasPrefix("tod") || r.t(i) == "cada"
        if every {
            let k = ["os", "as"].contains(r.t(i + 1)) ? i + 2 : i + 1
            switch r.t(k) {
            case "mes", "meses": return When(to: k + 1, repeats: .monthly)
            case "ano", "anos": return When(to: k + 1, repeats: .yearly)
            case "semana", "semanas": return When(to: k + 1, repeats: everyWeek)
            default: break
            }
            if undated, r.t(k) == "dia", Int(r.t(k + 1)) != nil, let d = date(r, k, today, clock) {
                return When(to: d.to, day: d.day, repeats: d.to > k + 2 ? .yearly : .monthly)
            }
        }
        guard let said = r.days(i), !said.days.isEmpty, every || (i..<said.to).contains(where: { plural.contains(r.t($0)) }) else { return nil }
        return When(to: said.to, repeats: TaskRepeat(days: said.days))
    }

    private static let months = ["janeiro", "fevereiro", "marco", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"]

    private static func date(_ r: Reader, _ i: Int, _ today: DayKey, _ clock: DayClock) -> When? {
        func number(_ k: Int) -> Int? { Int(r.t(k)) }
        func next(_ weekday: Int) -> DayKey { (1...7).map { clock.adding($0, to: today) }.first { clock.weekday($0) == weekday } ?? today }
        func key(_ y: Int, _ m: Int, _ d: Int) -> DayKey? {
            let c = DateComponents(calendar: clock.calendar, timeZone: clock.calendar.timeZone, year: y, month: m, day: d)
            return c.isValidDate ? String(format: "%04d-%02d-%02d", y, m, d) : nil
        }
        let year = Int(today.prefix(4)) ?? 0, month = Int(today.dropFirst(5).prefix(2)) ?? 1
        func of(_ d: Int, _ m: Int?, _ y: Int? = nil) -> DayKey? {
            if let y { return key(y < 100 ? 2000 + y : y, m ?? month, d) }
            guard let now = key(year, m ?? month, d) else { return nil }
            if now >= today { return now }
            if let m { return key(year + 1, m, d) }
            return month == 12 ? key(year + 1, 1, d) : key(year, month + 1, d)
        }

        if r.t(i) == "hoje" { return When(to: i + 1, day: today) }
        if r.t(i) == "depois", r.t(i + 1) == "de", r.t(i + 2) == "amanha" { return When(to: i + 3, day: clock.adding(2, to: today)) }
        if r.t(i) == "amanha" { return When(to: i + 1, day: clock.adding(1, to: today)) }
        if r.t(i) == "semana", r.t(i + 1) == "que", r.t(i + 2) == "vem" { return When(to: i + 3, day: next(2)) }
        if r.t(i) == "proxima", r.t(i + 1) == "semana" { return When(to: i + 2, day: next(2)) }
        let ahead = r.t(i) == "em" ? i + 1 : r.t(i) == "daqui" && r.t(i + 1) == "a" ? i + 2 : -1
        if ahead > 0, let n = number(ahead), (1...365).contains(n) {
            if r.t(ahead + 1).hasPrefix("dia") { return When(to: ahead + 2, day: clock.adding(n, to: today)) }
            if r.t(ahead + 1).hasPrefix("semana") { return When(to: ahead + 2, day: clock.adding(7 * n, to: today)) }
        }
        // "dia 5", "dia 5 de março", "5 de março", "5/3", "5/3/2027"
        let named = r.t(i) == "dia", k = named ? i + 1 : i
        if let n = number(k), (1...31).contains(n) {
            if r.t(k + 1) == "de", let m = months.firstIndex(of: r.t(k + 2)) { return of(n, m + 1).map { When(to: k + 3, day: $0) } }
            if r.t(k + 1) == "/", let m = number(k + 2) {
                let y = r.t(k + 3) == "/" ? number(k + 4) : nil
                return of(n, m, y).map { When(to: y != nil ? k + 5 : k + 3, day: $0) }
            }
            if named { return of(n, nil).map { When(to: k + 1, day: $0) } }
        }
        let coming: Set<String> = ["proxima", "proximo"]
        let lead = ["na", "no"].contains(r.t(i)) && coming.contains(r.t(i + 1)) ? i + 2 : coming.contains(r.t(i)) ? i + 1 : i
        guard let said = r.days(lead), said.days.count == 1, let weekday = said.days.first else { return nil }
        // "Segunda" sozinha é o que a pessoa quer fazer, não quando.
        if i == 0, said.to == r.tokens.count { return nil }
        return When(to: r.t(said.to) == "que" && r.t(said.to + 1) == "vem" ? said.to + 2 : said.to, day: next(weekday))
    }

    private static func hour(_ r: Reader, _ i: Int, _ dated: Bool) -> When? {
        guard r.length(i) == nil else { return nil }
        if let p = r.time(i), case .time(let a, let b) = p.what { return When(to: p.to, time: a ?? b) }
        // "À noite" só marca hora junto de um dia: "aula da noite" é nome.
        guard ["a", "de", "pela"].contains(r.t(i)), dated || r.t(i) == "a" else { return nil }
        switch r.t(i + 1) {
        case "manha": return When(to: i + 2, minute: 540)
        case "tarde": return When(to: i + 2, minute: 900)
        case "noite": return When(to: i + 2, minute: 1200)
        default: return nil
        }
    }
}
