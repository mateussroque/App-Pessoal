package app.pessoal.rotina

import android.app.Application
import android.app.NotificationManager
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
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import app.pessoal.rotina.core.log
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Usa o app como a pessoa usaria: só toca e digita no que está na tela. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h892dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FlowTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val app get() = RuntimeEnvironment.getApplication() as PrumoApplication
    private val data get() = app.store.data

    private fun text(t: String) = ui.onNodeWithText(t)
    private fun button(t: String) = ui.onNodeWithContentDescription(t)
    private fun SemanticsNodeInteraction.tap() { performClick(); ui.waitForIdle() }
    private fun shot(name: String) {
        val file = File("build/telas").apply { mkdirs() }.resolve("fluxo-$name.png")
        file.outputStream().use { ui.onNode(isRoot()).captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `primeiro dia de uso`() {
        shadowOf(app as Application).grantPermissions("android.permission.POST_NOTIFICATIONS")
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(true)
        ActivityScenario.launch(MainActivity::class.java).use {
            // Montar a rotina
            text("O que entra na sua rotina?").assertIsDisplayed()
            text("Pessoal").tap()
            text("Continuar").tap()
            button("Aumentar: Meu copo: 250 ml").tap()
            text("Continuar").tap()
            shot("inicio")
            text("Começar").tap()
            assertEquals(7, data.blocks.size)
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
            text("Almoço").tap()
            ui.onNode(hasText("Nome") and hasSetTextAction()).performTextReplacement("Almoço fora")
            text("Salvar").tap()
            ui.onNode(hasText("Só ", substring = true) and hasClickAction()).tap()
            assertEquals(setOf(1), data.blocks.filter { it.title.startsWith("Almoço") }.map { it.weekdays.size }.filter { it == 1 }.toSet())
            assertEquals(6, data.blocks.first { it.title == "Almoço" }.weekdays.size)

            // Foco livre: pausar, continuar e concluir
            text("Hoje").tap()
            ui.onAllNodesWithText("Foco livre")[0].performScrollTo().tap()
            text("50 min").tap()
            text("Iniciar").tap()
            assertEquals(3000.0, data.session!!.plannedSeconds, 0.0)
            shot("timer")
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

            // Ajustes
            text("Resumo").tap()
            text("Avisos").performScrollTo().tap()
            text("Água").tap()
            assertEquals(false, data.settings.waterReminders)
            shot("ajustes")
        }
    }
}
