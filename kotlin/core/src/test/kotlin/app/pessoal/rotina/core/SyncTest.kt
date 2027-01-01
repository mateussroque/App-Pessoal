package app.pessoal.rotina.core

import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SyncTest {
    private val clock = DayClock(ZoneId.of("America/Sao_Paulo"))
    private val day = "2026-12-28"
    private fun at(hour: Int, minute: Int = 0): Instant = clock.date(day, hour * 60 + minute)
    private fun block(title: String, start: Int = 540) = RoutineBlock(title = title, category = Category.TRABALHO, startMinute = start, durationMinutes = 60)

    /** Um aparelho com o próprio arquivo, como na vida real. */
    private inner class Device(val id: String, data: AppData, start: Boolean = false) {
        var file = SyncFile(id, id, data, if (start) markAll(data, id, at(8)) else emptyMap())
        val data get() = file.data
        fun change(now: Instant, edit: AppData.() -> AppData) {
            val new = data.edit().refreshPlan(now, clock)
            file = file.copy(data = new, marks = mark(data, new, file.marks, id, now))
        }
        fun read(other: SyncFile, now: Instant) { file = merge(file, syncFileFromJson(other.toJson())); change(now) { this } }
    }

    private fun AppData.shared() = SyncFile("", "", this).let { copy(session = null, quiet = emptyMap(), settings = settings.copy(leftHanded = false),
        blocks = blocks.sortedBy { it.id }, tasks = tasks.sortedBy { it.id }, activities = activities.sortedBy { it.id },
        days = days.mapValues { (_, d) -> d.copy(plannedIDs = d.plannedIDs.sorted()) }) }

    @Test fun `mudanças em aparelhos diferentes se somam`() {
        val work = block("Trabalho"); val lunch = block("Almoço", 750)
        val phone = Device("FONE", AppData(onboarded = true, blocks = listOf(work, lunch)).refreshPlan(at(8), clock), start = true)
        val pc = Device("PC", AppData()).apply { file = join(file, phone.file, keep = false, now = at(8)) }
        assertEquals(phone.data.shared(), pc.data.shared())

        phone.change(at(9)) { addWater(250, at(9), clock).setStatus(work.id, BlockStatus.DONE, day) }
        pc.change(at(9, 1)) { addWater(300, at(9, 1), clock).addTask("Relatório", day, at(9, 1)).copy(settings = settings.copy(leftHanded = true, wakeMinute = 360)) }
        pc.change(at(9, 2)) { copy(blocks = blocks.filter { it.id != lunch.id }) }
        phone.read(pc.file, at(9, 3)); pc.read(phone.file, at(9, 3)); phone.read(pc.file, at(9, 4))
        assertEquals(phone.data.shared(), pc.data.shared())
        assertEquals(550, phone.data.log(day).waterMl)
        assertEquals(listOf("Trabalho"), phone.data.blocks.map { it.title })
        assertEquals(BlockStatus.DONE, pc.data.status(work.id, day))
        assertEquals(360, phone.data.settings.wakeMinute)
        assertTrue(pc.data.settings.leftHanded && !phone.data.settings.leftHanded, "a mão usada é de cada aparelho")
    }

    @Test fun `na mesma parte vale a mudança mais recente, e apagar também é mudança`() {
        val work = block("Trabalho")
        val phone = Device("FONE", AppData(onboarded = true, blocks = listOf(work)), start = true)
        val pc = Device("PC", AppData()).apply { file = join(file, phone.file, keep = false, now = at(8)) }
        phone.change(at(9)) { copy(blocks = blocks.map { it.copy(startMinute = 600) }) }
        pc.change(at(10)) { copy(blocks = blocks.map { it.copy(startMinute = 660) }) }
        val before = phone.file
        phone.read(pc.file, at(11)); pc.read(before, at(11))
        assertEquals(listOf(660, 660), listOf(phone, pc).map { it.data.blocks.single().startMinute })
        phone.change(at(12)) { copy(blocks = emptyList()) }
        pc.read(phone.file, at(12))
        assertEquals(emptyList(), pc.data.blocks)
        pc.read(before, at(13)) // um arquivo velho não ressuscita o que foi apagado
        assertEquals(emptyList(), pc.data.blocks)
    }

    @Test fun `entrar juntando não duplica o que tem o mesmo nome`() {
        val phone = Device("FONE", AppData(onboarded = true, blocks = listOf(block("Trabalho", 540), block("Yoga", 400))), start = true)
        val pc = Device("PC", AppData(onboarded = true, blocks = listOf(block("trabalho", 480), block("Violão", 1200)))).apply { file = join(file, phone.file, keep = true, now = at(8)) }
        phone.read(pc.file, at(9)); pc.read(phone.file, at(9))
        assertEquals(listOf("Trabalho 540", "Violão 1200", "Yoga 400"), phone.data.blocks.map { "${it.title} ${it.startMinute}" }.sorted())
        assertEquals(phone.data.shared(), pc.data.shared())
    }

    @Test fun `quem começou sem ver o outro se junta depois, sem repetir`() {
        val phone = Device("FONE", AppData(onboarded = true, blocks = listOf(block("Trabalho"), block("Yoga", 400))), start = true)
        val pc = Device("PC", AppData(onboarded = true, blocks = listOf(block("trabalho", 480), block("Violão", 1200))))
        pc.file = pc.file.copy(marks = markAll(pc.data, "PC", at(8, 5)))
        val alone = phone.file
        phone.file = settle(phone.file, listOf(pc.file), at(9))
        assertEquals(alone, phone.file, "quem começou primeiro espera")
        repeat(2) { pc.file = settle(pc.file, listOf(phone.file, pc.file), at(9)); phone.file = settle(phone.file, listOf(pc.file, phone.file), at(9)) }
        assertEquals(listOf("Trabalho", "Violão", "Yoga"), phone.data.blocks.map { it.title }.sorted())
        assertEquals(phone.data.shared(), pc.data.shared())
        // Perdeu os dados e as marcas: o próprio arquivo da pasta traz tudo de volta.
        pc.change(at(10)) { addWater(250, at(10), clock) }
        assertEquals(pc.data.shared(), settle(SyncFile("PC", "PC", AppData()), listOf(phone.file, pc.file), at(11)).data.shared())
        assertEquals("Trabalho, Violão, Yoga", folderRoutine(listOf(phone.file, SyncFile("X", "X", AppData())))!!.data.blocks.map { it.title }.sorted().joinToString())
    }

    @Test fun `versão antiga recebe a parte que faltava depois de atualizar`() {
        val phone = Device("FONE", AppData()); val pc = Device("PC", AppData())
        phone.change(at(9)) { copy(onboarded = true).setLoad("supino", 20_000, day) }
        // A versão antiga leu a marca da carga, mas não sabia o que era a carga.
        pc.file = phone.file.copy(device = "PC", data = phone.data.copy(days = phone.data.days.mapValues { it.value.copy(loads = emptyMap()) }))
        pc.read(phone.file, at(9, 1))
        assertEquals(mapOf("supino" to 20_000), pc.data.log(day).loads)
        pc.change(at(10)) { setLoad("supino", 0, day) }
        phone.read(pc.file, at(10, 1)); pc.read(phone.file, at(10, 2))
        assertTrue(phone.data.log(day).loads.isEmpty() && pc.data.log(day).loads.isEmpty())
    }

    @Test fun `rever a rotina não apaga o que chegou de outro aparelho`() {
        val work = block("Trabalho"); val yoga = block("Yoga", 400); val violin = block("Violão", 1200)
        val opened = AppData(onboarded = true, blocks = listOf(work, yoga))
        val arrived = opened.copy(blocks = listOf(work.copy(durationMinutes = 90), yoga, violin)).addWater(250, at(9), clock)
        val saved = arrived.replay(opened, opened.startRoutine(listOf(work, block("Inglês", 1000)), opened.settings.copy(wakeMinute = 360), at(9, 5)))
        assertEquals(listOf("Inglês 60", "Trabalho 90", "Violão 60"), saved.blocks.map { "${it.title} ${it.durationMinutes}" }.sorted())
        assertEquals(listOf(360, 250), listOf(saved.settings.wakeMinute, saved.log(day).waterMl))
        assertEquals(opened.copy(blocks = listOf(yoga)), opened.replay(opened, opened.copy(blocks = listOf(yoga))))
    }

    @Test fun `cada item da tarefa é uma parte`() {
        val milk = TaskItem(text = "Leite"); val bread = TaskItem(text = "Pão"); val eggs = TaskItem(text = "Ovos")
        val task = WorkTask(title = "Mercado", createdAt = at(8), note = "Levar sacola", items = listOf(milk, bread))
        val phone = Device("FONE", AppData(onboarded = true, tasks = listOf(task)), start = true)
        val pc = Device("PC", AppData()).apply { file = join(file, phone.file, keep = false, now = at(8)) }
        phone.change(at(9)) { setItem(milk.id, task.id, true).let { it.saveTask(it.tasks[0].copy(items = it.tasks[0].items!! + eggs), it.tasks[0]) } }
        pc.change(at(9, 1)) { setItem(bread.id, task.id, true).let { it.saveTask(it.tasks[0].copy(title = "Feira"), it.tasks[0]) } }
        phone.read(pc.file, at(9, 2)); pc.read(phone.file, at(9, 2))
        assertEquals(listOf(milk.copy(done = true), bread.copy(done = true), eggs), phone.data.tasks.single().items)
        assertEquals("Feira" to "Levar sacola", phone.data.tasks.single().let { it.title to it.note })
        assertEquals(phone.data, pc.data)
    }

    @Test fun `app antigo não apaga a anotação nem os itens`() {
        val task = WorkTask(title = "Mercado", createdAt = at(8), note = "Levar sacola", items = listOf(TaskItem(text = "Leite", done = true)))
        val phone = Device("FONE", AppData(onboarded = true, tasks = listOf(task)), start = true)
        // Leu as marcas sem conhecer os campos e mexeu na tarefa.
        val pc = Device("PC", phone.data.copy(tasks = listOf(task.copy(note = null, items = null, important = true))))
        pc.file = pc.file.copy(marks = phone.file.marks + ("tarefa:${task.id.toString().uppercase()}" to "${at(9).toEpochMilli()}-PC"))
        phone.read(pc.file, at(10)); pc.read(phone.file, at(10))
        assertEquals(task.copy(important = true), phone.data.tasks.single())
        assertEquals(phone.data, pc.data)
    }

    @Test fun `salvar o editor mexe só no que mudou`() {
        val milk = TaskItem(text = "Leite"); val bread = TaskItem(text = "Pão"); val eggs = TaskItem(text = "Ovos"); val ham = TaskItem(text = "Presunto")
        val old = WorkTask(title = "Mercado", createdAt = at(8), items = listOf(milk, bread))
        // Enquanto o editor estava aberto, outro aparelho marcou, renomeou, adicionou e mudou o dia.
        val here = old.copy(dueDay = day, note = "Levar sacola", doneAt = at(9), items = listOf(milk.copy(done = true), bread, eggs))
        val new = old.copy(title = "Feira", items = listOf(milk.copy(text = "Leite integral"), ham))
        assertEquals(here.copy(title = "Feira", items = listOf(milk.copy(text = "Leite integral", done = true), eggs, ham)),
            AppData(tasks = listOf(here)).saveTask(new, old).tasks.single())
        assertEquals(listOf(new), AppData().saveTask(new, old).tasks, "apagada lá, o que foi escrito volta")
        assertEquals(emptyList(), AppData().saveTask(old, old).tasks)
    }

    @Test fun `três aparelhos sempre terminam iguais`() {
        val random = Random(11)
        repeat(60) {
            val first = AppData(onboarded = true, blocks = List(4) { block("B$it", 480 + it * 90) })
            val all = listOf(Device("A", first, start = true), Device("B", AppData()), Device("C", AppData()))
            all.drop(1).forEach { d -> d.file = join(d.file, all[0].file, keep = false, now = at(8)) }
            var minute = 0
            repeat(60) {
                val d = all[random.nextInt(3)]
                minute += random.nextInt(3)
                // Relógios que não batem.
                val now = at(9, minute % 60).plusSeconds(minute / 60 * 3600L + d.id[0].code * 40L)
                val id = d.data.blocks.randomOrNull(random)?.id
                when (random.nextInt(13)) {
                    0 -> d.change(now) { addWater(250, now, clock) }
                    1 -> d.change(now) { undoWater(now, clock) }
                    2 -> d.change(now) { addTask("T$minute", day, now) }
                    3 -> d.change(now) { tasks.randomOrNull(random)?.let { setTask(it.id, it.doneAt == null, now, clock) } ?: this }
                    4 -> if (id != null) d.change(now) { setStatus(id, BlockStatus.entries.random(random).takeIf { random.nextBoolean() }, day) }
                    5 -> d.change(now) { copy(blocks = if (random.nextInt(4) > 0) blocks + block("N$minute", random.nextInt(1440)) else blocks.drop(1)) }
                    6 -> if (id != null) d.change(now) { copy(blocks = blocks.map { if (it.id == id) it.copy(startMinute = random.nextInt(1440)) else it }) }
                    7 -> d.change(now) { tasks.randomOrNull(random)?.let { t -> saveTask(t.copy(note = "N$minute".takeIf { random.nextBoolean() }, items = t.items.orEmpty() + TaskItem(text = "I$minute")), t) } ?: this }
                    8 -> d.change(now) { tasks.filter { it.items != null }.randomOrNull(random)?.let { t -> t.items!!.random(random).let { setItem(it.id, t.id, !it.done) } } ?: this }
                    9 -> d.change(now) { tasks.randomOrNull(random)?.let { t -> if (random.nextInt(3) == 0) copy(tasks = tasks - t) else saveTask(t.copy(items = t.items?.drop(1)?.ifEmpty { null }), t) } ?: this }
                    else -> d.read(all.random(random).file, now)
                }
            }
            repeat(3) { for (d in all) for (o in all) if (o !== d) d.read(o.file, at(20)) }
            assertEquals(all[0].data.shared(), all[1].data.shared())
            assertEquals(all[0].data.shared(), all[2].data.shared())
            // Todos iguais: ler de novo não muda nem uma marca, senão os aparelhos ficariam escrevendo para sempre.
            val quiet = all.map { it.file.marks }
            for (d in all) for (o in all) if (o !== d) d.read(o.file, at(21))
            assertEquals(quiet, all.map { it.file.marks })
        }
    }

    /** O iPhone lê este arquivo e precisa chegar ao mesmo resultado. */
    @Test fun `caso em comum com o iPhone`() {
        val parts = File("../../Core/Tests/RotinaCoreTests/sincronia.json").readLines().filter { it.isNotBlank() }
        val (a, b, both) = parts.map(::syncFileFromJson)
        assertEquals(both.copy(marks = emptyMap()), merge(a, b).copy(marks = emptyMap()))
        assertEquals(both.marks, merge(a, b).marks)
    }

    /** Refaz o arquivo acima: SINCRONIA=1 ./gradlew :core:test --tests '*SyncTest*' */
    @Test fun gera() {
        if (System.getenv("SINCRONIA") == null) return
        val violin = Category("VIOLAO", "Violão", "musica", "menta")
        val work = block("Trabalho"); val lunch = block("Almoço", 750); val play = block("Violão", 1200).copy(category = violin, steps = listOf("Escalas", "Música"))
        val phone = Device("FONE0001", AppData(onboarded = true, blocks = listOf(work, lunch, play), activities = listOf(violin)).refreshPlan(at(8), clock), start = true)
        val pc = Device("PC000001", AppData(settings = Settings(leftHanded = true))).apply { file = join(file, phone.file, keep = false, now = at(8)) }
        phone.change(at(9)) { addWater(250, at(9), clock).setStatus(work.id, BlockStatus.DONE, day).toggleStep(play.id, 1, day) }
        val milk = TaskItem(text = "Leite"); val bread = TaskItem(text = "Pão")
        val market = WorkTask(title = "Mercado", createdAt = at(8, 30), note = "Levar sacola", items = listOf(milk, bread))
        phone.change(at(9, 5)) { copy(tasks = tasks + market) }
        pc.read(phone.file, at(9, 6))
        phone.change(at(9, 7)) { setItem(milk.id, market.id, true) }
        pc.change(at(9, 8)) { setItem(bread.id, market.id, true).let { it.saveTask(market.copy(items = market.items!! + TaskItem(text = "Ovos")), market) } }
        phone.change(at(10)) { startSession("Foco", Category.ESTUDO, 25, at(10), clock) }
        phone.change(at(10, 25)) { endSession(true, at(10, 25), clock) }
        pc.change(at(9, 1)) { addWater(300, at(9, 1), clock).addTask("Relatório", day, at(9, 1)).copy(blocks = blocks.filter { it.id != lunch.id }) }
        pc.change(at(9, 30)) { postpone(play.id, 60, day, at(9, 30), clock) }
        File("../../Core/Tests/RotinaCoreTests/sincronia.json").writeText(listOf(phone.file, pc.file, merge(phone.file, pc.file)).joinToString("\n") { it.toJson() } + "\n")
    }
}
