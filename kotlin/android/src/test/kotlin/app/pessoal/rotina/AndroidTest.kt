package app.pessoal.rotina

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.service.notification.ZenPolicy
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import app.pessoal.rotina.core.AppData
import app.pessoal.rotina.core.BlockStatus
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.QuietRule
import app.pessoal.rotina.core.RoutineBlock
import app.pessoal.rotina.core.Settings
import app.pessoal.rotina.core.WorkTask
import app.pessoal.rotina.core.log
import app.pessoal.rotina.core.postpone
import app.pessoal.rotina.core.startSession
import app.pessoal.rotina.core.status
import app.pessoal.rotina.core.tasksForToday
import app.pessoal.rotina.ui.SessionAction
import app.pessoal.rotina.ui.Store
import app.pessoal.rotina.ui.demoDay
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h892dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AndroidTest {
    private val app get() = RuntimeEnvironment.getApplication() as PrumoApplication
    private val manager get() = app.getSystemService(NotificationManager::class.java)
    private val store get() = app.store
    private val calm = Settings(waterReminders = false, dailySummaries = false, followUps = false)

    @Before fun permissions() {
        shadowOf(app as Application).grantPermissions("android.permission.POST_NOTIFICATIONS")
        shadowOf(manager).setNotificationsEnabled(true)
    }

    /** Bloco que começou agora há pouco, com o aviso ainda por entregar. */
    private fun startingNow(category: Category): RoutineBlock {
        val clock = store.clock
        val start = clock.minute(Instant.now().minusSeconds(60))
        val b = RoutineBlock(title = "Alongar", category = category, startMinute = start, durationMinutes = 30, reminderLead = 0)
        store.apply { _, _ -> AppData(onboarded = true, blocks = listOf(b), settings = calm) }
        app.getSharedPreferences("avisos", Context.MODE_PRIVATE).edit().putLong("ultima", System.currentTimeMillis() - 300_000).commit()
        return b
    }

    private fun shown(tag: String): Notification? = manager.activeNotifications.firstOrNull { it.tag == tag }?.notification
    private fun Notification.press(label: String) {
        actions.first { it.title == label }.actionIntent.send()
        ShadowLooper.idleMainLooper()
    }

    @Test fun `aviso toca e o botao resolve`() {
        val b = startingNow(Category.REFEICAO)
        app.sendBroadcast(Intent(app, WakeReceiver::class.java))
        ShadowLooper.idleMainLooper()
        val n = shown(b.id.toString())
        assertNotNull("o aviso tem que aparecer", n)
        assertEquals("Alongar", n!!.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(listOf("Feito", "Fora do plano", "Lembrar em 10 min"), n.actions.map { it.title.toString() })
        n.press("Feito")
        assertEquals(BlockStatus.DONE, store.data.status(b.id, store.today))
        assertNull("some da central", shown(b.id.toString()))
        store.refresh()
        assertNull("e não volta", shown(b.id.toString()))
    }

    @Test fun `iniciar pausar e concluir sem abrir o app`() {
        val b = startingNow(Category.ESTUDO)
        store.refresh()
        shown(b.id.toString())!!.press("Iniciar timer")
        val running = shown("agora")!!
        assertTrue(running.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals(store.data.session!!.endDate.toEpochMilli(), running.`when`)
        assertNull("o aviso do bloco sai", shown(b.id.toString()))
        running.press("Pausar")
        assertTrue(store.data.session!!.isPaused)
        shown("agora")!!.press("Continuar")
        assertEquals(false, store.data.session!!.isPaused)
        shown("agora")!!.press("Bebi um copo")
        assertEquals(250, store.data.log(store.today).waterMl)
        shown("agora")!!.press("Concluir")
        assertNull(store.data.session)
        assertEquals(BlockStatus.DONE, store.data.status(b.id, store.today))
    }

    @Test fun `uma regra de nao perturbe por atividade`() {
        fun rules() = manager.automaticZenRules.values.associateBy { it.name }
        val b = startingNow(Category.ESTUDO)
        store.apply { _, _ -> copy(quiet = mapOf("estudo" to QuietRule())) }
        shadowOf(manager).setNotificationPolicyAccessGranted(true)
        assertTrue("sem permissão, não tentou", rules().isEmpty())
        store.start(b)
        assertEquals(setOf("Prumo: Estudo"), rules().keys)
        assertEquals(ZenPolicy.PEOPLE_TYPE_STARRED, rules().getValue("Prumo: Estudo").zenPolicy!!.priorityCallSenders)
        store.apply { _, _ -> copy(quiet = mapOf("estudo" to QuietRule(calls = QuietRule.People.NONE), "treino" to QuietRule())) }
        assertEquals(setOf("Prumo: Estudo", "Prumo: Treino"), rules().keys)
        assertEquals(ZenPolicy.PEOPLE_TYPE_NONE, rules().getValue("Prumo: Estudo").zenPolicy!!.priorityCallSenders)
        store.apply { _, _ -> copy(quiet = emptyMap()) }
        assertTrue(rules().isEmpty())
    }

    @Test fun `botao antigo nao mexe na sessao nova`() {
        val b = startingNow(Category.ESTUDO)
        store.start(b)
        val old = shown("agora")!!
        store.session(SessionAction.FINISH)
        Thread.sleep(5)
        store.start(b)
        old.press("Pausar")
        assertEquals(false, store.data.session!!.isPaused)
    }

    @Test fun `treino tem descanso e nao tem concluir no meio`() {
        val b = startingNow(Category.TREINO)
        store.start(b)
        val n = shown("agora")!!
        assertEquals(listOf("Descanso", "Pausar", "Bebi um copo"), n.actions.map { it.title.toString() })
        n.press("Descanso")
        assertNotNull(store.data.session!!.restEndsAt)
        shown("agora")!!.press("Pausar")
        assertEquals(listOf("Continuar", "Concluir", "Bebi um copo"), shown("agora")!!.actions.map { it.title.toString() })
    }

    @Test fun `fim da rodada oferece pausa`() {
        store.apply { now, clock -> AppData(onboarded = true, settings = calm).startSession("Inglês", Category.ESTUDO, 25, now.minusSeconds(1560), clock) }
        app.getSharedPreferences("avisos", Context.MODE_PRIVATE).edit().putLong("ultima", System.currentTimeMillis() - 300_000).commit()
        app.sendBroadcast(Intent(app, WakeReceiver::class.java))
        ShadowLooper.idleMainLooper()
        val n = shown("timer")!!
        assertEquals(listOf("Concluir", "Pausa de 5 min", "Mais 5 min"), n.actions.map { it.title.toString() })
        n.press("Pausa de 5 min")
        assertNotNull(store.data.session!!.breakEndsAt)
        assertEquals(listOf("Continuar", "Concluir", "Bebi um copo"), shown("agora")!!.actions.map { it.title.toString() })
    }

    @Test fun `aviso de ontem nao mexe em hoje`() {
        val b = startingNow(Category.ESTUDO)
        val yesterday = store.clock.adding(-1, store.today)
        for (act in listOf(Act.LATER, Act.SNOOZE, Act.START)) Notifier.action(app, act, b.id, yesterday).send()
        ShadowLooper.idleMainLooper()
        assertNull(store.data.session)
        assertTrue(store.data.log(store.today).moves.isEmpty() && store.data.log(store.today).snoozes.isEmpty())

        val task = WorkTask(title = "Pagar", dueDay = yesterday, dueMinute = 1380, createdAt = store.time())
        store.apply { _, _ -> copy(tasks = listOf(task)) }
        Notifier.action(app, Act.SNOOZE, task.id, yesterday).send()
        ShadowLooper.idleMainLooper()
        assertTrue("tarefa pode ser lembrada de novo", task.id in store.data.log(store.today).snoozes)
    }

    @Test fun `adiar no app tira o aviso velho da central`() {
        val b = startingNow(Category.ESTUDO)
        store.refresh()
        assertNotNull(shown(b.id.toString()))
        store.apply { now, clock -> postpone(b.id, 30, clock.key(now), now, clock) }
        assertNull(shown(b.id.toString()))
    }

    @Test fun `fica um despertador marcado para o proximo`() {
        startingNow(Category.PESSOAL)
        store.refresh()
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
        assertEquals(1, alarms.size)
        assertTrue(alarms.first().triggerAtMs > System.currentTimeMillis())
        assertTrue("no fim do bloco, para trocar o que aparece", alarms.first().triggerAtMs <= System.currentTimeMillis() + 31 * 60_000)
    }

    @Test fun `dados sobrevivem ao fechar`() {
        startingNow(Category.PESSOAL)
        val again = Store(File(app.filesDir, "rotina.json"), AndroidEffects(app))
        assertEquals(store.data, again.data)
    }

    // region Imagens

    private val out = File("build/telas").apply { mkdirs() }

    private fun View.save(name: String) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap))
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `atalho do icone registra agua`() {
        store.apply { now, clock -> demoDay(now, clock) }
        val before = store.data.log(store.today).waterMl
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("prumo://abrir/agua"), app, MainActivity::class.java)
        ActivityScenario.launch<MainActivity>(intent).use {
            assertEquals(before + 250, store.data.log(store.today).waterMl)
            it.recreate()
            assertEquals("girar a tela não soma de novo", before + 250, store.data.log(store.today).waterMl)
        }
    }

    @Test fun `botoes das configuracoes rapidas`() {
        val water = org.robolectric.Robolectric.setupService(WaterTile::class.java)
        store.apply { _, _ -> AppData(settings = calm) }
        water.onStartListening()
        assertEquals("antes de montar a rotina, apagado", android.service.quicksettings.Tile.STATE_UNAVAILABLE, water.qsTile.state)
        water.onClick()
        assertEquals(0, store.data.log(store.today).waterMl)

        startingNow(Category.TREINO)
        water.onClick()
        assertEquals("250 ml de 2 L", water.qsTile.subtitle)
        val timer = org.robolectric.Robolectric.setupService(TimerTile::class.java)
        timer.onClick()
        assertEquals("Alongar", timer.qsTile.label)
        assertEquals(android.service.quicksettings.Tile.STATE_ACTIVE, timer.qsTile.state)
        timer.onClick()
        assertTrue(store.data.session!!.isPaused)
        assertEquals(android.service.quicksettings.Tile.STATE_INACTIVE, timer.qsTile.state)
        store.session(SessionAction.FINISH)
    }

    @Test fun `widgets desenham`() {
        store.apply { now, clock -> demoDay(now, clock) }
        fun shot(name: String, w: Int, h: Int, views: android.widget.RemoteViews): ViewGroup {
            val frame = FrameLayout(app)
            frame.addView(views.apply(app, frame))
            frame.measure(View.MeasureSpec.makeMeasureSpec(w * 2, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h * 2, View.MeasureSpec.EXACTLY))
            frame.layout(0, 0, w * 2, h * 2)
            frame.save(name)
            return frame
        }
        store.start(store.data.blocks[5])
        shot("widget-timer", 330, 72, Widgets.nowViews(app, store.data, store.clock, Instant.now()))
        store.session(SessionAction.FINISH)
        shot("widget-agora", 330, 72, Widgets.nowViews(app, store.data, store.clock, Instant.now()))
        val water = shot("widget-agua", 160, 160, Widgets.waterViews(app, store.data, store.clock, Instant.now()))
        assertEquals("+250 ml", water.findViewById<TextView>(R.id.add).text.toString())

        val week = shot("widget-semana", 330, 160, Widgets.weekViews(app, store.data, store.clock, Instant.now(), 160))
        assertEquals(7, week.findViewById<ViewGroup>(R.id.days).childCount)
        assertEquals(2, week.findViewById<ViewGroup>(R.id.list).childCount)

        val open = store.data.tasksForToday(store.today)
        val tasks = shot("widget-tarefas", 330, 160, Widgets.taskViews(app, store.data, store.clock, Instant.now(), 160))
        val list = tasks.findViewById<ViewGroup>(R.id.list)
        assertEquals(open.take(2).map { it.title }, (0 until list.childCount).map { list.getChildAt(it).findViewById<TextView>(R.id.name).text.toString() })
        list.getChildAt(0).performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertNotNull("concluída pelo widget", store.data.tasks.first { it.id == open[0].id }.doneAt)
        shot("widget-tarefas-vazio", 330, 160, Widgets.taskViews(app, AppData(onboarded = true), store.clock, Instant.now(), 160))
    }
    // endregion
}
