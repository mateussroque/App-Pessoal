package app.pessoal.rotina.core

import java.text.Normalizer

// Mesmas regras de Core/Sources/RotinaCore/Fala.swift. Os dois passam pelos casos de Core/Tests/RotinaCoreTests/falas.json.

/** O que deu para entender de uma rotina contada em voz alta ou escrita. Nada é salvo sem a pessoa conferir. */
data class Spoken(
    val wake: Int? = null, val sleep: Int? = null, val waterMl: Int? = null, val cupMl: Int? = null,
    val blocks: List<RoutineBlock> = emptyList(),
    /** Títulos em que o dia ou o horário é palpite, porque a pessoa não disse. */
    val guessed: List<String> = emptyList(),
    /** Trechos que não deu para encaixar. */
    val missed: List<String> = emptyList(),
    /** Títulos em que a pessoa não disse os dias, a hora ou quanto dura. */
    val openDays: Set<String> = emptySet(), val openStart: Set<String> = emptySet(), val openLength: Set<String> = emptySet(),
) {
    val isEmpty get() = wake == null && sleep == null && waterMl == null && cupMl == null && blocks.isEmpty()
}

internal enum class Kind { FIXED, OBJECT, KEEP, WAKE, SLEEP, END, SKIP }

/** Um jeito de dizer uma atividade. [topic] é o título dela na conversa inicial, de onde vêm ícone, cor e duração. */
internal class Lexeme(val said: List<String>, val kind: Kind, val title: String, val topic: String)

internal class Token(val text: String, val from: Int, val to: Int)

/** Um horário como foi dito: "sete" pode ser da manhã ou da noite até alguém dizer. */
internal class SaidTime(val hour: Int, val minute: Int, val period: String?, val exact: Boolean)

internal sealed interface Piece {
    val from: Int; val to: Int
    class Time(override val from: Int, override val to: Int, val start: SaidTime?, val end: SaidTime?) : Piece
    class Length(override val from: Int, override val to: Int, val minutes: Int) : Piece
    class Days(override val from: Int, override val to: Int, val days: Set<Int>, val guess: Boolean) : Piece
    class Period(override val from: Int, override val to: Int, val name: String) : Piece
    class Near(override val from: Int, override val to: Int, val side: Int, val lexeme: Lexeme) : Piece
    class Water(override val from: Int, override val to: Int, val goal: Int?, val cup: Int?, val cups: Int?) : Piece
    class Name(override val from: Int, override val to: Int, val lexeme: Lexeme) : Piece
    class Stop(override val from: Int, override val to: Int, val hard: Boolean, val then: Boolean) : Piece
    class Word(override val from: Int, override val to: Int) : Piece
}

/** Separa o texto em horários, dias, durações e nomes. Serve para a rotina e para as tarefas. */
internal class Reader(text: String) {
    val raw: String = Normalizer.normalize(text, Normalizer.Form.NFC)
    val tokens: List<Token> = scan()

    private fun scan(): List<Token> {
        val out = mutableListOf<Token>()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            var j = i + 1
            if (c.isDigit()) {
                while (j < raw.length && raw[j].isDigit()) j++
                // "2,5 litros"
                if (j + 1 < raw.length && raw[j] in ",." && raw[j + 1].isDigit()) { j++; while (j < raw.length && raw[j].isDigit()) j++ }
            } else if (c.isLetter()) while (j < raw.length && raw[j].isLetter()) j++
            if (c == '\n' || !c.isWhitespace()) out += Token(fold(raw.substring(i, j)), i, j)
            i = j
        }
        return out
    }

    fun t(i: Int): String = tokens.getOrNull(i)?.text ?: ""
    fun original(from: Int, to: Int): String = if (from >= to) "" else raw.substring(tokens[from].from, tokens[to - 1].to)

    // Números

    private fun number(i: Int): Pair<Double, Int>? {
        val w = t(i)
        w.replace(',', '.').toDoubleOrNull()?.let { return it to i + 1 }
        val n = NUMBERS[w] ?: return null
        if (n >= 20 && n % 10 == 0 && t(i + 1) == "e") NUMBERS[t(i + 2)]?.takeIf { it in 1..9 }?.let { return (n + it).toDouble() to i + 3 }
        return n.toDouble() to i + 1
    }

    private fun whole(i: Int): Pair<Int, Int>? = number(i)?.takeIf { it.first % 1.0 == 0.0 }?.let { it.first.toInt() to it.second }

    // Horários

    private fun period(i: Int): Pair<String, Int>? {
        if (t(i) in setOf("da", "de", "a", "na", "pela", "do") && t(i + 1) in PERIODS) return t(i + 1) to i + 2
        if (t(i) == "am") return "manha" to i + 1
        if (t(i) == "pm") return "tarde" to i + 1
        return null
    }

    /** Lê "9h30", "seis e meia", "meio-dia", "quinze para as sete". O segundo valor diz se a forma por si só já é um horário. */
    private fun clock(i: Int): Triple<SaidTime, Boolean, Int>? {
        var j = i
        val hour: Int; var minute = 0; var exact = false; var strong = false
        val dash = if (t(i + 1) == "-") 1 else 0
        if (t(i) == "meio" && t(i + 1 + dash) == "dia" || t(i) == "meia" && t(i + 1 + dash) == "noite") {
            hour = if (t(i) == "meio") 12 else 0
            exact = true; strong = true; j = i + 2 + dash
        } else {
            val (n, next) = whole(i) ?: return null
            if (n in 1..29 && t(next) in setOf("para", "pra", "pras", "pro")) {
                val k = next + 1 + if (t(next + 1) in setOf("as", "a", "o")) 1 else 0
                clock(k)?.let { (base, _, end) ->
                    val total = (base.hour * 60 + base.minute - n + 1440) % 1440
                    return Triple(SaidTime(total / 60, total % 60, base.period, base.exact), true, end)
                }
            }
            // "vinte e cinco" não é hora: são 20:05.
            if (n > 24) { if (n in 25..29 && !t(i)[0].isDigit()) return Triple(SaidTime(20, n - 20, null, true), false, next); return null }
            hour = n; j = next
            exact = t(i).length == 2 && t(i)[0] == '0'
            val after = whole(j + 1)
            if (t(j) == ":" && after != null && after.first < 60) { minute = after.first; j = after.second; strong = true; if (t(j) in HOUR) j++ }
            else if (t(j) in HOUR) {
                j++; strong = hour > 4
                whole(j)?.takeIf { it.first < 60 && t(j)[0].isDigit() && t(it.second) !in UNITS }?.let { minute = it.first; j = it.second }
            }
        }
        if (minute == 0 && t(j) == "e") {
            if (t(j + 1) == "meia" && t(j + 2) !in setOf("hora", "noite", "-")) { minute = 30; j += 2 }
            else whole(j + 1)?.takeIf { it.first in 1..59 && t(it.second) !in UNITS && t(it.second) != ":" }?.let { minute = it.first; j = it.second }
            if (minute > 0) { strong = true; if (t(j) in MINUTES) j++ }
        }
        if (t(j) == "em" && t(j + 1) == "ponto") j += 2
        var name: String? = null
        period(j)?.let { name = it.first; j = it.second; strong = true }
        return Triple(SaidTime(hour % 24, minute, name, exact || hour > 12 || hour == 0), strong, j)
    }

    fun time(i: Int): Piece.Time? {
        var j = i
        if (t(j) == "la" && t(j + 1) in setOf("pelas", "pra", "por", "para")) j++
        if (t(j) == "por" && t(j + 1) == "volta") j += 2
        if (t(j) == "a" && t(j + 1) == "partir") j += 2
        var lead = ""
        if (t(j) in LEADS) {
            lead = t(j)
            if (lead == "a" && raw[tokens[j].from] in "àÀ") lead = "as"
            j++
            if (lead in setOf("de", "desde", "entre", "ate", "pra", "para") && t(j) in setOf("as", "a", "o", "ao")) { j++; if (lead == "para" || lead == "pra") lead = "as" }
        }
        val (first, strong, next) = clock(j) ?: return null
        if (lead == "ate") return Piece.Time(i, next, null, first)
        var k = next
        val link = when {
            t(k) == "e" -> lead == "entre".also { k++ }
            t(k) == "ate" -> { k++; true }
            t(k) in setOf("a", "as", "ao", "-", "–") -> { k++; true }
            else -> false
        }
        if (link) {
            if (t(k) in setOf("as", "a", "o", "ao")) k++
            clock(k)?.let { (second, _, end) -> return Piece.Time(i, end, first, second) }
        }
        val valid = strong || lead in setOf("as", "das", "pelas", "ao") || lead == "o" && first.hour == 12
        return if (valid) Piece.Time(i, next, first, null) else null
    }

    fun length(i: Int): Piece.Length? {
        var j = i
        val lead = t(j) in setOf("por", "durante", "umas", "uns", "cerca", "com", "de")
        if (lead) { j++; if (t(j) in setOf("umas", "uns", "cerca", "volta")) j++; if (t(j) == "de") j++ }
        // "durmo oito horas" conta sono, não um horário.
        val sleeping = t(i - 1) in setOf("durmo", "dormir", "dormindo")
        if (t(j) == "meia" && t(j + 1) == "hora") return Piece.Length(i, j + 2, 30)
        if (t(j) == "hora" && t(j + 1) == "e" && t(j + 2) == "meia") return Piece.Length(i, j + 3, 90)
        val (n, next) = number(j) ?: return null
        if (t(next) in MINUTES) return if (n in 1.0..600.0) Piece.Length(i, next + 1, n.toInt()) else null
        if (t(next) !in HOUR || n > 16 || period(next + 1) != null) return null
        if (!lead && !sleeping && n > 4) return null
        var minutes = (n * 60).toInt(); var k = next + 1
        val and = if (t(k) == "e") 1 else 0
        if (and == 1 && t(k + 1) == "meia") { minutes += 30; k += 2 }
        else whole(k + and)?.takeIf { it.first in 1..59 && (t(it.second) in MINUTES || and == 0 && t(k)[0].isDigit()) }?.let { minutes += it.first; k = it.second + if (t(it.second) in MINUTES) 1 else 0 }
        return Piece.Length(i, k, minutes)
    }

    // Dias

    private fun skipDayWords(i: Int): Int { var j = i; while (t(j) in DAY_LEADS) j++; return j }

    private fun day(i: Int, inList: Boolean = false): Pair<Int, Int>? {
        val d = WEEKDAYS[t(i)] ?: (3.takeIf { inList && t(i) == "ter" }) ?: return null
        var j = i + 1
        if (t(j) == "-" && t(j + 1).startsWith("feira")) j += 2 else if (t(j).startsWith("feira")) j++
        if (j == i + 1 && t(j) in NOT_A_DAY) return null
        return d to j
    }

    fun days(i: Int): Piece.Days? {
        if (t(i) == "diariamente") return Piece.Days(i, i + 1, ALL, false)
        whole(i)?.let { (n, j) ->
            if (t(j) in setOf("vezes", "vez", "x", "dias") && t(j + 1) in setOf("por", "na", "a", "da") && t(j + 2) == "semana")
                TIMES_A_WEEK[n]?.let { return Piece.Days(i, j + 3, it, n < 7) }
        }
        val start = skipDayWords(i)
        val every = (i until start).any { t(it).startsWith("tod") || t(it) == "cada" }
        var set: Set<Int>? = null; var j = start
        when {
            t(j) in setOf("fim", "fins", "final", "finais") && t(j + 1) == "de" && t(j + 2) == "semana" -> { set = setOf(1, 7); j += 3 }
            t(j).startsWith("dia") && t(j + 1) == "de" && t(j + 2) == "semana" -> { set = WORKDAYS; j += 3 }
            t(j) in setOf("dia", "dias") && t(j + 1) in setOf("util", "uteis") -> { set = WORKDAYS; j += 2 }
            t(j) == "durante" && t(j + 1) == "a" && t(j + 2) == "semana" -> { set = WORKDAYS; j += 3 }
            t(j) == "semana" && t(j + 1) in setOf("toda", "inteira") -> { set = ALL; j += 2 }
            t(j) in setOf("dia", "dias") && every -> { set = ALL; j++ }
            t(j) == "dia" && t(j + 1) == "sim" -> { set = setOf(2, 4, 6); j += 2; if (t(j) == ",") j++; if (t(j) == "e") j++; if (t(j) == "dia") j++; if (t(j) == "nao") j++ }
        }
        if (set == null) {
            val found = mutableSetOf<Int>()
            var (d, next) = day(start) ?: return null
            var closed = false
            while (true) {
                found += d; j = next
                val k = j + if (t(j) == "ate") 1 else 0
                val to = if (k > j || t(j) in setOf("a", "ao")) day(skipDayWords(k + if (k == j) 1 else 0), true) else null
                if (to != null) { var x = d; while (x != to.first) { x = x % 7 + 1; found += x }; j = to.second }
                var m = j; var last = false
                if (t(m) == ",") m++
                if (t(m) == "e") { m++; last = true }
                // Depois do "e" a lista acabou: ", sábado corro" já é outra coisa.
                val more = if (m > j && !(closed && !last)) day(skipDayWords(m), true) else null
                if (more == null) break
                closed = closed || last
                d = more.first; next = more.second
            }
            set = found
        }
        if (t(j) in setOf("menos", "exceto", "tirando", "fora")) days(j + 1)?.let { set = set.orEmpty() - it.days; j = it.to }
        return Piece.Days(i, j, set.orEmpty(), false)
    }

    // O resto

    private fun water(i: Int): Piece.Water? {
        val (n, j) = number(i) ?: return null
        val drop = { k: Int -> if (t(k) in setOf("de", "d") && t(k + 1) == "agua") k + 2 else k }
        if (t(j) in setOf("litro", "litros", "l")) {
            var ml = (n * 1000).toInt(); var k = j + 1
            if (t(k) == "e" && t(k + 1) == "meio") { ml += 500; k += 2 }
            return Piece.Water(i, drop(k), ml.takeIf { it in 500..6000 }, null, null)
        }
        if (t(j) == "e" && t(j + 1) == "meio" && t(j + 2).startsWith("litro")) return Piece.Water(i, drop(j + 3), ((n + 0.5) * 1000).toInt(), null, null)
        if (t(j) == "ml") {
            val cup = t(i - 1) == "de" && t(i - 2) in setOf("copo", "copos", "garrafa", "garrafinha")
            return if (cup) Piece.Water(i, drop(j + 1), null, n.toInt().takeIf { it in 50..1000 }, null) else Piece.Water(i, drop(j + 1), n.toInt().takeIf { it in 1000..6000 }, null, null)
        }
        if (t(j).startsWith("copo") && t(j + 1) in setOf("de", "d") && t(j + 2) == "agua" && n in 2.0..20.0) {
            val ml = if (t(j + 3) == "de" && t(j + 5) == "ml") whole(j + 4)?.first?.takeIf { it in 50..1000 } else null
            return Piece.Water(i, if (ml != null) j + 6 else j + 3, null, ml, n.toInt())
        }
        return null
    }

    private fun name(i: Int): Pair<Lexeme, Int>? = LEXICON.firstOrNull { l -> l.said.indices.all { t(i + it) == l.said[it] } }?.let { it to i + it.said.size }

    private fun near(i: Int): Piece.Near? {
        val side: Int; var j = i + 1
        when (t(i)) {
            "depois", "apos" -> { side = 1; if (t(i) == "depois" && t(j) !in setOf("de", "do", "da", "que", "dos", "das")) return null }
            "antes" -> side = -1
            "quando", "ao", "assim" -> { side = 0; if (t(i) == "assim" && t(j) != "que") return null }
            "na", "no", "durante" -> { side = 0; if (t(j) == "hora") j++; while (t(j) in setOf("do", "o", "da")) j++
                return name(j)?.takeIf { it.first.title == "Almoço" }?.let { Piece.Near(i, it.second, 0, it.first) } }
            else -> return null
        }
        repeat(4) { if (name(j) == null && t(j) in NEAR_WORDS) j++ }
        val (l, end) = name(j) ?: return null
        if (side == 0 && l.kind != Kind.WAKE && l.title != "Casa cheguei") return null
        return Piece.Near(i, end, side, l)
    }

    fun pieces(): List<Piece> {
        val out = mutableListOf<Piece>()
        var i = 0
        while (i < tokens.size) {
            val w = t(i)
            val p: Piece? = when {
                w in setOf(".", ";", "!", "?", "\n") -> Piece.Stop(i, i + 1, hard = true, then = false)
                w in setOf(",", ":") -> Piece.Stop(i, i + 1, hard = false, then = false)
                else -> near(i) ?: water(i) ?: length(i) ?: time(i) ?: days(i) ?: name(i)?.let { (l, end) -> Piece.Name(i, end, l) }
                    ?: period(i)?.takeIf { w != "am" && w != "pm" }?.let { Piece.Period(i, it.second, it.first) }
                    ?: if (w == "e") Piece.Stop(i, i + 1, hard = false, then = false)
                    else if (w in setOf("depois", "entao", "dai", "seguida")) Piece.Stop(i, i + 1, hard = false, then = w != "entao")
                    else if (w[0].isLetterOrDigit() && w !in FILLER) Piece.Word(i, i + 1) else null
            }
            if (p != null) out += p
            i = p?.to ?: (i + 1)
        }
        return out
    }

    companion object {
        val SNACK get() = LEXICON.first { it.title == "Lanche" }
        fun fold(s: String): String = s.map { Normalizer.normalize(it.toString(), Normalizer.Form.NFD)[0].lowercaseChar() }.joinToString("")
        val ALL = (1..7).toSet()
        val WORKDAYS = (2..6).toSet()
        private val TIMES_A_WEEK = mapOf(1 to setOf(4), 2 to setOf(3, 5), 3 to setOf(2, 4, 6), 4 to setOf(2, 3, 5, 6), 5 to WORKDAYS, 6 to (2..7).toSet(), 7 to ALL)
        private val PERIODS = setOf("manha", "tarde", "noite", "madrugada")
        private val HOUR = setOf("h", "hs", "hr", "hrs", "hora", "horas")
        private val MINUTES = setOf("min", "mins", "minuto", "minutos")
        private val UNITS = HOUR + MINUTES + setOf("litro", "litros", "l", "ml", "copo", "copos", "vezes", "vez", "x", "dias")
        private val LEADS = setOf("as", "das", "a", "ao", "o", "de", "da", "do", "pelas", "desde", "entre", "ate", "umas", "para", "pra")
        private val DAY_LEADS = setOf("de", "da", "na", "no", "nas", "nos", "as", "aos", "a", "toda", "todo", "todas", "todos", "em", "o", "os", "cada", "so", "apenas")
        private val WEEKDAYS = mapOf("domingo" to 1, "domingos" to 1, "dom" to 1, "segunda" to 2, "segundas" to 2, "seg" to 2, "terca" to 3, "tercas" to 3, "quarta" to 4, "quartas" to 4,
            "qua" to 4, "quinta" to 5, "quintas" to 5, "qui" to 5, "sexta" to 6, "sextas" to 6, "sex" to 6, "sabado" to 7, "sabados" to 7, "sab" to 7)
        private val NOT_A_DAY = setOf("via", "vez", "parte", "chamada", "fase", "etapa", "opcao", "temporada", "serie", "edicao")
        private val NUMBERS = listOf("zero", "um", "dois", "tres", "quatro", "cinco", "seis", "sete", "oito", "nove", "dez", "onze", "doze", "treze", "quatorze", "quinze",
            "dezesseis", "dezessete", "dezoito", "dezenove", "vinte").withIndex().associate { it.value to it.index } +
            mapOf("uma" to 1, "duas" to 2, "catorze" to 14, "trinta" to 30, "quarenta" to 40, "cinquenta" to 50)
        private val NEAR_WORDS = setOf("de", "do", "da", "que", "o", "a", "eu", "me", "ao", "dos", "das", "meu", "minha", "tomar", "chegar", "sair", "terminar", "acabar", "ir", "volto", "chego", "saio", "termino")
        /** Palavras que não dão nome a nada. */
        private val FILLER = setOf(
            "a", "o", "as", "os", "de", "do", "da", "dos", "das", "no", "na", "nos", "nas", "em", "um", "uma", "uns", "umas", "ao", "aos", "pra", "para", "pro", "pros", "pras", "por", "pelo", "pela", "com", "que",
            "eu", "me", "meu", "minha", "meus", "minhas", "vou", "ir", "vai", "faco", "fazer", "tenho", "ter", "tem", "gosto", "costumo", "comeco", "comecar", "comeca", "estou", "inicio", "iniciar", "entro", "entrar", "chego", "chegar", "tomo", "tomar",
            "sempre", "normalmente", "geralmente", "tambem", "ai", "ne", "bom", "bem", "oi", "ola", "ja", "so", "e", "eh", "ah", "hum", "tipo", "quero", "preciso", "gostaria", "mais", "menos", "cerca", "la", "cedo", "tarde",
            "hora", "horas", "dia", "dias", "semana", "rotina", "assim", "seguinte", "basicamente", "como", "ate", "durante", "entre", "partir", "volta", "isso", "acho", "ser", "sao", "esta", "fico", "ficar", "agora", "hoje", "amanha",
            "dura", "duracao", "levo", "levar", "busco", "buscar", "pego", "pegar", "brinco", "brincar", "cuido", "cuidar", "bebo", "beber", "agua", "copo", "copos", "ainda", "outra", "outro", "cada", "todo", "toda", "quando", "la", "tudo", "sou", "aqui", "seria", "x", "h",
        )

        private fun say(kind: Kind, topic: String, title: String, vararg phrases: String) = phrases.map { Lexeme(it.split(" "), kind, title, topic) }
        /** Uma palavra por atividade, com o próprio nome como título. */
        private fun keep(topic: String, vararg words: String) = words.flatMap { say(Kind.KEEP, topic, it, fold(it)) }

        private val LEXICON: List<Lexeme> = (
            say(Kind.WAKE, "", "", "acordo", "acordar", "levanto", "levantar", "desperto", "acordando", "meu dia comeca") +
            say(Kind.SLEEP, "", "", "durmo", "dormir", "deito", "deitar", "vou para a cama", "vou pra cama") +
            say(Kind.END, "", "", "saio", "sair", "volto", "voltar", "termino", "terminar", "acabo", "acabar", "largo", "termina", "acaba") +
            say(Kind.SKIP, "Trabalho", "Casa cheguei", "chego em casa", "chegar em casa") +
            say(Kind.FIXED, "Café da manhã", "Café da manhã", "cafe da manha", "cafe", "desjejum") +
            say(Kind.FIXED, "Almoço", "Almoço", "almoco", "almocar") +
            say(Kind.FIXED, "Lanche", "Lanche", "lanche", "lancho", "lanchar", "cafe da tarde", "merenda") +
            say(Kind.FIXED, "Jantar", "Jantar", "janto", "jantar", "janta", "ceia") +
            say(Kind.FIXED, "Trabalho", "Trabalho", "trabalho", "trabalhar", "trabalhando", "trampo", "expediente", "servico", "escritorio", "home office", "emprego") +
            say(Kind.OBJECT, "Estudo", "Estudo", "estudo", "estudar", "estudos", "estudando") +
            say(Kind.FIXED, "Treino", "Treino", "treino", "treinar", "treinando", "malho", "malhar", "exercicio", "exercicios", "atividade fisica") +
            say(Kind.FIXED, "Leitura", "Leitura", "leitura", "leio", "ler", "lendo") +
            say(Kind.FIXED, "Meditação", "Meditação", "meditacao", "medito", "meditar") +
            say(Kind.FIXED, "Banho", "Banho", "banho") +
            say(Kind.FIXED, "Remédio", "Remédio", "remedio", "remedios") +
            say(Kind.FIXED, "Família", "Família", "familia", "filhos", "filho", "filha", "criancas") +
            say(Kind.FIXED, "Pet", "Pet", "pet", "cachorro", "cachorra", "gato", "gata", "passear com o cachorro", "passeio com o cachorro", "passear com a cachorra", "passeio com a cachorra") +
            say(Kind.FIXED, "Casa", "Casa", "arrumar a casa", "arrumo a casa", "limpar a casa", "limpo a casa", "cuidar da casa", "cuido da casa", "limpeza") +
            say(Kind.FIXED, "Compras", "Compras", "compras", "supermercado", "mercado") +
            say(Kind.FIXED, "Deslocamento", "Deslocamento", "saio de casa", "sair de casa", "volto pra casa", "volto para casa", "voltar pra casa", "voltar para casa", "deslocamento", "transito", "onibus") +
            say(Kind.FIXED, "Lazer", "Lazer", "lazer", "descanso", "descansar", "relaxar", "relaxo", "netflix", "televisao", "tv", "serie", "series", "assisto serie", "assistir serie", "assisto tv", "videogame", "jogar videogame", "jogo videogame") +
            say(Kind.FIXED, "Treino", "Corrida", "corro", "correr", "corrida") +
            say(Kind.FIXED, "Treino", "Natação", "nado", "nadar", "natacao") +
            say(Kind.FIXED, "Treino", "Pedalada", "pedalo", "pedalar", "pedalada", "bike") +
            say(Kind.FIXED, "Treino", "Caminhada", "caminhar", "caminhada") +
            say(Kind.FIXED, "Treino", "Futebol", "futebol", "jogo bola", "jogar bola", "jogo futebol", "jogar futebol") +
            say(Kind.FIXED, "Casa", "Cozinhar", "cozinho", "cozinhar") +
            say(Kind.FIXED, "Pessoal", "Oração", "oracao", "rezo", "rezar", "orar") +
            say(Kind.FIXED, "Pessoal", "Preparar o amanhã", "preparar o amanha", "preparo o amanha", "planejar o dia") +
            keep("Treino", "Academia", "Musculação", "Vôlei", "Basquete", "Pilates", "Yoga", "Ioga", "Crossfit", "Luta", "Boxe", "Dança", "Funcional", "Alongamento", "Spinning", "Tênis") +
            keep("Estudo", "Aula", "Aulas", "Faculdade", "Curso", "Escola", "Colégio", "Cursinho", "Universidade", "Inglês", "Espanhol", "Francês", "Alemão", "Italiano", "Japonês", "Concurso", "TCC") +
            keep("Trabalho", "Reunião", "Estágio", "Daily") +
            keep("Remédio", "Vitamina", "Vitaminas", "Creatina", "Suplemento") +
            keep("Casa", "Faxina", "Louça", "Roupa") +
            keep("Pessoal", "Terapia", "Psicóloga", "Psicólogo", "Dentista", "Igreja", "Missa", "Culto", "Diário")
        ).sortedByDescending { it.said.size }
    }
}
