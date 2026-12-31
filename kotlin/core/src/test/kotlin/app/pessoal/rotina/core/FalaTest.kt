package app.pessoal.rotina.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class FalaTest {
    private val cases = Json.parseToJsonElement(File("../../Core/Tests/RotinaCoreTests/falas.json").readText()).jsonArray.map { it.jsonObject }

    private fun JsonObject.list(key: String) = this[key]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()

    @Test fun `entende as falas`() {
        val wrong = cases.mapNotNull { c ->
            val s = hearRoutine(c["fala"]!!.jsonPrimitive.content)
            val got = listOf(s.wake?.let(::hhmm), s.sleep?.let(::hhmm), s.waterMl?.toString(), s.cupMl?.toString(),
                s.blocks.map { "${it.title} ${it.weekdays.sorted().joinToString("")} ${hhmm(it.startMinute)} ${it.durationMinutes}" }, s.guessed, s.missed)
            val want = listOf(c["acordo"], c["durmo"], c["agua"], c["copo"]).map { it?.jsonPrimitive?.content } + listOf(c.list("blocos"), c.list("palpites"), c.list("sobrou"))
            if (got == want) null else "\n${c["fala"]}\n  quis $want\n  veio $got"
        }
        assertEquals(emptyList(), wrong, "${wrong.size} de ${cases.size}")
    }

    @Test fun `entende as tarefas`() {
        val list = Json.parseToJsonElement(File("../../Core/Tests/RotinaCoreTests/tarefas.json").readText()).jsonArray.map { it.jsonObject }
        val wrong = list.mapNotNull { c ->
            val got = hearTask(c["fala"]!!.jsonPrimitive.content, "2026-12-28", 600)
            val want = SpokenTask(c["tarefa"]!!.jsonPrimitive.content, c["dia"]?.jsonPrimitive?.content, c["hora"]?.jsonPrimitive?.content?.let { it.take(2).toInt() * 60 + it.takeLast(2).toInt() }, c["importante"] != null)
            if (got == want) null else "\n${c["fala"]}\n  quis $want\n  veio $got"
        }
        assertEquals(emptyList(), wrong)
    }

    @Test fun `o que foi dito entra na conversa`() {
        val said = hearRoutine("trabalho das 10 às 19 de segunda a sexta, violão às 21h")
        val first = AppData().starterTopics().hearing(said, review = false)
        assertEquals(listOf("Trabalho", "Violão"), first.filter { it.chosen }.map { it.title })
        // Rever: o bloco é o mesmo, com lembrete e passos; o que não foi citado fica.
        val old = RoutineBlock(title = "Trabalho", category = Category.TRABALHO, startMinute = 540, durationMinutes = 60, reminderLead = 30, steps = listOf("a"))
        val other = RoutineBlock(title = "Yoga", category = Category.TREINO, startMinute = 400, durationMinutes = 30, reminderLead = 5)
        val again = AppData(onboarded = true, blocks = listOf(old, other)).starterTopics().hearing(said, review = true).filter { it.chosen }
        assertEquals(listOf("Yoga", "Trabalho", "Violão"), again.map { it.title })
        assertEquals(old.copy(startMinute = 600, durationMinutes = 540, weekdays = (2..6).toSet()), again[1].blocks.single())
    }

    @Test fun `nenhuma fala derruba o app`() {
        val words = "acordo às 7 e meia das 9 a 18 , . segunda sexta de do da por hora horas : h ml copo água treino depois antes quinze para pra até meio dia meia noite todo menos violão 99 2,5 - ª 🙂 vezes semana durmo saio trabalho".split(" ")
        val random = kotlin.random.Random(7)
        repeat(20_000) {
            val text = List(random.nextInt(1, 14)) { words[random.nextInt(words.size)] }.joinToString(" ")
            hearTask(text, "2026-12-28", 600)
            hearRoutine(text).blocks.forEach { b ->
                assert(b.startMinute in 0..1439 && b.durationMinutes in 5..1440 && b.weekdays.all { it in 1..7 } && b.title.isNotBlank()) { "$text -> $b" }
            }
        }
    }
}
