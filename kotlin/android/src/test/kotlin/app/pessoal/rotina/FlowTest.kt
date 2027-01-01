package app.pessoal.rotina

import android.app.Application
import android.app.NotificationManager
import android.os.Bundle
import android.speech.SpeechRecognizer
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import app.pessoal.rotina.core.AppData
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.DayLog
import app.pessoal.rotina.core.score
import app.pessoal.rotina.ui.shortWeekday
import androidx.compose.ui.test.hasContentDescription
import app.pessoal.rotina.core.RoutineBlock
import app.pessoal.rotina.core.QuietRule
import app.pessoal.rotina.core.WorkTask
import app.pessoal.rotina.core.holiday
import app.pessoal.rotina.ui.NEWS_EDITION
import app.pessoal.rotina.core.itemsText
import app.pessoal.rotina.core.log
import app.pessoal.rotina.core.setLoad
import app.pessoal.rotina.core.startSession
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSpeechRecognizer
import org.robolectric.annotation.GraphicsMode

/** Usa o app como a pessoa usaria: só toca e digita no que está na tela. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h892dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FlowTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val app get() = RuntimeEnvironment.getApplication() as PrumoApplication
    private val data get() = app.store.data

    @Before fun `novidades ja vistas`() = seen(NEWS_EDITION)
    private fun seen(edition: Int) { app.getSharedPreferences("app", 0).edit().putInt("novidades", edition).commit() }

    private fun text(t: String) = ui.onNodeWithText(t)
    private fun button(t: String) = ui.onNodeWithContentDescription(t)
    private fun SemanticsNodeInteraction.tap() { performClick(); ui.waitForIdle() }
    private fun shot(name: String) {
        val file = File("build/telas").apply { mkdirs() }.resolve("fluxo-$name.png")
        file.outputStream().use { ui.onNode(isRoot()).captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Duas da tarde, qualquer que seja a hora do teste. */
    private fun afternoon(test: () -> Unit) {
        val old = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("GMT%+d".format(14 - Instant.now().atZone(ZoneOffset.UTC).hour)))
        try { test() } finally { TimeZone.setDefault(old) }
    }

    @Test fun `quando o dia atrasa`() {
        afternoon {
            fun block(title: String, hour: Int, c: Category) = RoutineBlock(title = title, category = c, startMinute = hour * 60, durationMinutes = 60)
            app.store.apply { _, _ -> AppData(onboarded = true, blocks = listOf(block("Estudo", 8, Category.ESTUDO), block("Treino", 18, Category.TREINO), block("Jantar", 19, Category.REFEICAO))) }
            ActivityScenario.launch(MainActivity::class.java).use {
                val today = app.store.today
                text("Encaixar no resto do dia").performScrollTo().tap()
                shot("encaixar")
                text("Encaixar").tap()
                val study = data.log(today).moves.getValue(data.blocks[0].id)
                assertTrue("$study", study in 14 * 60..15 * 60 + 5)
                ui.onNodeWithText("Encaixar no resto do dia").assertDoesNotExist()

                text("Treino").performScrollTo().tap()
                text("+30 min").tap()
                text("Jantar vem logo depois").assertIsDisplayed()
                shot("empurrar")
                text("Empurrar também").tap()
                assertEquals(listOf(18 * 60 + 30, 19 * 60 + 30), data.blocks.drop(1).map { data.log(today).moves[it.id] })
                // Agora o jantar é o último: muda sem perguntar.
                text("Jantar").performScrollTo().tap()
                text("+1 h").tap()
                assertEquals(20 * 60 + 30, data.log(today).moves[data.blocks[2].id])
            }
        }
    }

    @Test fun `corrigir ontem`() {
        val study = RoutineBlock(title = "Estudo", category = Category.ESTUDO, startMinute = 600, durationMinutes = 60)
        app.store.apply { now, clock -> AppData(onboarded = true, blocks = listOf(study), days = mapOf(clock.adding(-1, clock.key(now)) to DayLog(plannedIDs = listOf(study.id), waterGoalMl = 500))) }
        ActivityScenario.launch(MainActivity::class.java).use {
            val yesterday = app.store.clock.adding(-1, app.store.today)
            ui.onNode(hasText("Resumo") and hasClickAction()).tap()
            ui.onNode(hasContentDescription(": 0 por cento", substring = true) and !hasContentDescription(shortWeekday(app.store.clock.weekday(app.store.today)), substring = true)).tap()
            button("Estudo").tap()
            button("Somar um copo").tap()
            button("Somar um copo").tap()
            text("100% do dia, um dia bom").assertIsDisplayed()
            shot("ontem")
            assertEquals(1.0, data.score(yesterday)!!, 0.0)
            text("Escrever sobre este dia").performScrollTo().tap()
            ui.onNode(hasSetTextAction()).performTextInput("Rendeu bem")
            text("Pronto").tap()
            assertEquals("Rendeu bem", data.log(yesterday).note)
            text("Rendeu bem").assertIsDisplayed()
        }
    }

    @Test fun `tarefas atrasadas`() {
        app.store.apply { now, clock ->
            val late = clock.adding(-2, clock.key(now))
            AppData(onboarded = true, tasks = listOf(WorkTask(title = "Conta de luz", dueDay = late, dueMinute = 600, createdAt = now), WorkTask(title = "Vacina", dueDay = late, createdAt = now)))
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.onNode(hasText("Tarefas") and hasClickAction()).tap()
            shot("atrasadas")
            text("Passar para hoje").tap()
            assertEquals(setOf(app.store.today), data.tasks.map { it.dueDay }.toSet())
            text("2 tarefas passaram para hoje.").assertIsDisplayed()
            text("Desfazer").tap()
            assertEquals(listOf(600, null), data.tasks.map { it.dueMinute })
            text("Atrasadas").assertIsDisplayed()
        }
    }

    @Test fun `novidades uma vez so`() {
        seen(0)
        app.store.apply { _, _ -> AppData(onboarded = true) }
        ActivityScenario.launch(MainActivity::class.java).use {
            text("Tarefas com itens").assertIsDisplayed()
            text("Continuar").assertIsDisplayed().tap()
            ui.onNodeWithText("Tarefas com itens").assertDoesNotExist()
        }
        ActivityScenario.launch(MainActivity::class.java).use { ui.waitForIdle(); ui.onNodeWithText("Tarefas com itens").assertDoesNotExist() }
    }

    /** Só existe o que tocar quando hoje ou amanhã é feriado; a regra é testada no núcleo. */
    @Test fun `feriado sem trabalho`() = afternoon {
        val work = RoutineBlock(title = "Expediente", category = Category.TRABALHO, startMinute = 23 * 60, durationMinutes = 30)
        app.store.apply { _, _ -> AppData(onboarded = true, blocks = listOf(work)) }
        val name = holiday(app.store.today)
        ActivityScenario.launch(MainActivity::class.java).use {
            if (name == null) { ui.onNodeWithText("tirar o trabalho de hoje", substring = true).assertDoesNotExist(); return@use }
            text("$name: tirar o trabalho de hoje").tap()
            assertEquals(setOf(work.id), data.log(app.store.today).removed)
            shot("feriado")
            text("Desfazer").tap()
            assertEquals(emptySet<Any>(), data.log(app.store.today).removed)
        }
    }

    @Test fun `pausa e mais uma rodada`() {
        app.store.apply { now, clock -> AppData(onboarded = true).startSession("Inglês", Category.ESTUDO, 25, now.minusSeconds(1600), clock) }
        app.router.focus(true)
        ActivityScenario.launch(MainActivity::class.java).use {
            button("Pausa de 5 minutos e mais uma rodada").tap()
            text("Pausa").assertIsDisplayed()
            shot("pausa")
            text("Continuar").tap()
            text("Pausar").assertIsDisplayed()
            assertEquals(3000, data.session!!.plannedSeconds.toInt())
            assertNull(data.session!!.restEndsAt)
        }
    }

    @Test fun `timer de uma tarefa`() {
        app.store.apply { now, clock -> AppData(onboarded = true, tasks = listOf(WorkTask(title = "Relatório", dueDay = clock.key(now), createdAt = now))) }
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.onNode(hasText("Tarefas") and hasClickAction()).tap()
            text("Relatório").tap()
            ui.onNode(hasText("Anotações") and hasSetTextAction()).performTextInput("Pedir os números")
            ui.onNode(hasText("Adicionar item") and hasSetTextAction()).performTextInput("Gráficos")
            text("Iniciar timer").performScrollTo().tap()
            text("50 min").tap()
            shot("tarefa-tempo")
            text("Iniciar").tap()
            assertEquals(data.tasks.single().id, data.session!!.taskID)
            assertEquals(Category.TRABALHO, data.session!!.category)
            text("Pedir os números").performScrollTo().assertIsDisplayed()
            button("Gráficos").performScrollTo().tap()
            assertEquals("1 de 1", data.tasks.single().itemsText)
            button("Relatório").performScrollTo().tap()
            shot("tarefa-timer")
            assertNotNull(data.tasks.single().doneAt)
            assertNotNull(data.session)
        }
    }

    @Test fun `carga do treino`() {
        val block = RoutineBlock(title = "Treino", category = Category.TREINO, startMinute = 0, durationMinutes = 60, steps = listOf("Aquecer 5 min", "Supino 4x10"))
        app.store.apply { now, clock ->
            AppData(onboarded = true, blocks = listOf(block)).setLoad("supino", 40_000, clock.adding(-3, clock.key(now))).startSession(block.title, block.category, 60, now, clock, block.id)
        }
        ActivityScenario.launch<MainActivity>(Intent(Intent.ACTION_VIEW, Uri.parse("prumo://abrir/foco"), app, MainActivity::class.java)).use {
            text("40 kg").performScrollTo().tap()
            text("+2,5").tap()
            shot("carga")
            text("Usar").tap()
            assertEquals(mapOf("supino" to 42_500), data.log(app.store.today).loads)
            text("42,5 kg").tap()
            text("Tirar").tap()
            assertEquals(emptyMap<String, Int>(), data.log(app.store.today).loads)
            text("40 kg").assertIsDisplayed()
        }
    }

    @Test fun `texto de outro app vira tarefa`() {
        app.store.apply { _, _ -> AppData(onboarded = true) }
        val send = Intent(Intent.ACTION_SEND, null, app, MainActivity::class.java).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Mercado:\n- leite\n- pão\n- ovos\n")
        ActivityScenario.launch<MainActivity>(send).use {
            text("3 itens").assertIsDisplayed()
            shot("compartilhar")
            text("Adicionar").tap()
            assertEquals("Mercado" to listOf("Leite", "Pão", "Ovos"), data.tasks.single().let { t -> t.title to t.items!!.map { it.text } })
        }
        assertEquals("Artigo https://exemplo.com/a", taskText("Artigo", "https://exemplo.com/a"))
        assertEquals("Ligar para o banco amanhã", taskText("", "Ligar para\n o banco amanhã"))
    }

    @Test fun `primeiro dia de uso`() = afternoon {
        shadowOf(app as Application).grantPermissions("android.permission.POST_NOTIFICATIONS")
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(true)
        ActivityScenario.launch(MainActivity::class.java).use {
            // Montar a rotina
            text("O que entra na sua rotina?").assertIsDisplayed()
            shot("conversa-1")
            text("Treino").performScrollTo().tap()
            text("Pet").performScrollTo().tap()
            text("Outra atividade").performScrollTo().tap()
            ui.onNode(hasSetTextAction()).performTextInput("Violão")
            button("música").performScrollTo().tap()
            text("Salvar").tap()
            text("Violão").performScrollTo().assertIsDisplayed()
            text("Continuar").tap()
            text("Meu copo").tap()
            text("300 ml").performScrollTo().tap()
            shot("conversa-2")
            text("Continuar").tap()
            text("Quando você trabalha?").assertIsDisplayed()
            shot("conversa-3")
            text("Continuar").tap()
            text("Quando você estuda?").assertIsDisplayed()
            text("Continuar").tap()
            text("A que horas você come?").assertIsDisplayed()
            shot("conversa-4")
            text("Continuar").tap()
            text("Pet: quando é?").assertIsDisplayed()
            text("Continuar").tap()
            text("+ Outro horário").tap()
            text("Ícone, cor e timer").tap()
            button("menta").performScrollTo().tap()
            shot("conversa-5")
            text("Salvar").tap()
            shot("conversa-6")
            text("Continuar").tap()
            text("Seu dia ficou assim").assertIsDisplayed()
            shot("conversa-7")
            text("Continuar").tap()
            shot("inicio")
            text("Começar").tap()
            assertEquals(listOf("Trabalho", "Estudo", "Café da manhã", "Almoço", "Jantar", "Pet", "Violão", "Violão"), data.blocks.map { it.title })
            assertEquals(listOf("musica"), data.activities.filter { it.label == "Violão" }.map { it.icon })
            assertEquals("menta", data.blocks.last().category.color)
            assertEquals(300, data.settings.cupMl)

            // Água na barra
            button("Registrar 300 mililitros de água").tap()
            assertEquals(300, data.log(app.store.today).waterMl)
            shot("hoje")

            // Tarefa nova, marcar e editar
            text("Tarefas").tap()
            button("Nova tarefa").tap()
            ui.onNode(hasSetTextAction()).performTextInput("Pagar a conta")
            text("Amanhã").tap()
            text("Adicionar").tap()
            assertEquals(app.store.clock.adding(1, app.store.today), data.tasks.single().dueDay)
            shot("tarefas")
            text("Pagar a conta").tap()
            text("Importante").tap()
            button("Fechar").tap()
            text("Descartar as alterações?").assertIsDisplayed()
            text("Cancelar").tap()
            text("Salvar").tap()
            assertTrue(data.tasks.single().important)
            button("Pagar a conta").tap()
            assertNotNull(data.tasks.single().doneAt)

            // Bloco novo e mudança em um dia só
            text("Rotina").tap()
            button("Novo bloco").tap()
            ui.onNode(hasText("Nome") and hasSetTextAction()).performTextInput("Leitura")
            shot("editor")
            text("Salvar").tap()
            val leitura = data.blocks.last()
            assertEquals("Leitura", leitura.title)
            shot("rotina")
            text("Almoço").performScrollTo().tap()
            ui.onNode(hasText("Nome") and hasSetTextAction()).performTextReplacement("Almoço fora")
            text("Salvar").tap()
            ui.onNode(hasText("Só ", substring = true) and hasClickAction()).tap()
            assertEquals(setOf(1), data.blocks.filter { it.title.startsWith("Almoço") }.map { it.weekdays.size }.filter { it == 1 }.toSet())
            assertEquals(6, data.blocks.first { it.title == "Almoço" }.weekdays.size)

            // Foco livre: pausar, continuar e concluir
            text("Hoje").tap()
            // Até o fim da tela: o botão pode estar atrás da barra, conforme o que o dia mostra (um feriado, por exemplo).
            repeat(3) { ui.onNode(hasScrollAction() and hasAnyDescendant(hasText("Tirar folga"))).performTouchInput { swipeUp(centerY, top + 1) }; ui.waitForIdle() }
            ui.onAllNodesWithText("Foco livre")[0].tap()
            text("50 min").tap()
            text("Iniciar").tap()
            assertEquals(3000.0, data.session!!.plannedSeconds, 0.0)
            shot("timer")

            // Silenciar esta atividade: pede a permissão uma vez e depois vale sozinho
            text("Silenciar em Estudo").tap()
            assertEquals(setOf("estudo"), data.quiet.keys)
            assertTrue(shadowOf(app as Application).nextStartedActivity.action!!.contains("NOTIFICATION_POLICY"))
            text("Silenciar em Estudo").assertIsDisplayed()
            shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationPolicyAccessGranted(true)
            app.store.refresh(); app.router.resumed++
            ui.waitForIdle()
            text("Não Perturbe ligado").assertIsDisplayed()
            shot("timer-silencio")
            text("Pausar").tap()
            assertTrue(data.session!!.isPaused)
            text("Continuar").tap()
            button("Minimizar").tap()
            button("Pausar").tap() // na barra
            assertTrue(data.session!!.isPaused)
            app.router.focus(true)
            ui.waitForIdle()
            text("Concluir").tap()
            assertNull(data.session)

            // Rever a rotina: tirar uma atividade não mexe nas outras
            text("Resumo").tap()
            val before = data
            text("Mão que uso").performScrollTo(); text("Rever minha rotina").tap()
            button("Fechar").tap()
            text("Mão que uso").performScrollTo(); text("Rever minha rotina").tap()
            text("Pet").performScrollTo().tap()
            text("Continuar").tap()
            text("Continuar").tap()
            text("Usar os palpites e revisar").tap()
            shot("rever")
            text("Salvar rotina").tap()
            assertEquals(before.blocks.filter { it.title != "Pet" }.toSet(), data.blocks.toSet())
            assertEquals(before.tasks, data.tasks)

            // Mudar falando: o que foi dito muda, o resto fica. O Android encerra a cada pausa, e o Prumo segue ouvindo.
            shadowOf(app as Application).grantPermissions("android.permission.RECORD_AUDIO")
            ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
            text("Rotina").tap()
            button("Mudar falando").tap()
            text("Conte o seu dia").assertIsDisplayed()
            text("Falar").tap()
            fun hear(text: String, final: Boolean) {
                val results = Bundle().apply { putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text)) }
                shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()).run { if (final) triggerOnResults(results) else triggerOnPartialResults(results) }
                ui.waitForIdle()
            }
            hear("trabalho das 10", false); hear("trabalho das 10 às 19", true); hear("natação terça às 7", true)
            shot("contar")
            text("Parar").tap()
            assertEquals("trabalho das 10 às 19 natação terça às 7", app.router.story)
            text("Conferir").tap()
            text("Seu dia ficou assim").assertIsDisplayed()
            shot("contar-conferir")
            text("Salvar rotina").tap()
            data.blocks.first { it.title == "Trabalho" }.let { assertEquals(listOf(600, 540), listOf(it.startMinute, it.durationMinutes)) }
            assertEquals(setOf(3), data.blocks.first { it.title == "Natação" }.weekdays)
            assertEquals(before.blocks.size, data.blocks.size) // saiu o Pet, entrou a natação

            // Tarefa com o dia no próprio texto
            text("Tarefas").tap()
            button("Nova tarefa").tap()
            ui.onNode(hasSetTextAction()).performTextInput("Dentista amanhã às 15h, urgente")
            text("Importante · Amanhã · 15:00").assertIsDisplayed()
            text("Adicionar").tap()
            data.tasks.last().let { assertEquals(listOf("Dentista", app.store.clock.adding(1, app.store.today), 900, true), listOf(it.title, it.dueDay, it.dueMinute, it.important)) }

            // Uma que se repete: concluir cria a próxima, desfazer a tira
            button("Nova tarefa").tap()
            ui.onNode(hasSetTextAction()).performTextInput("Regar as plantas todo dia")
            text("Hoje · Todo dia").assertIsDisplayed()
            text("Adicionar").tap()
            button("Regar as plantas").tap()
            assertEquals(listOf<String?>(app.store.today, app.store.clock.adding(1, app.store.today)), data.tasks.filter { it.title == "Regar as plantas" }.map { it.dueDay })
            text("Concluída. Volta amanhã.").assertIsDisplayed()
            text("Desfazer").tap()
            assertEquals(1, data.tasks.count { it.title == "Regar as plantas" })
            text("Resumo").tap()

            // Ajustes
            text("Mão que uso").performScrollTo() // até o fim, para a barra do agora não cobrir
            text("Foco por atividade").tap()
            button("Silenciar em Trabalho").tap()
            ui.onNode(hasText("Estudo") and hasText("Favoritos podem ligar") and hasClickAction()).tap()
            text("Quem pode ligar").tap()
            text("Contatos").tap()
            assertEquals(QuietRule.People.CONTACTS, data.quiet["estudo"]!!.calls)
            shot("foco-quem")
            text("Pronto").tap()
            text("Contatos podem ligar").assertIsDisplayed()
            assertEquals(setOf("estudo", "trabalho"), data.quiet.keys)
            shot("foco-por-atividade")
            app.router.sheet = null
            ui.waitForIdle()
            text("Avisos").tap()
            text("Água").tap()
            assertEquals(false, data.settings.waterReminders)
            shot("ajustes")
        }
    }
}
