package app.pessoal.rotina

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.core.app.NotificationCompat
import app.pessoal.rotina.ui.Now
import app.pessoal.rotina.core.AppData
import app.pessoal.rotina.core.BlockStatus
import app.pessoal.rotina.core.BREAK_MINUTES
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.PlannedNotification
import app.pessoal.rotina.core.PlannedNotification.Kind
import app.pessoal.rotina.core.Wake
import app.pessoal.rotina.core.postpone
import app.pessoal.rotina.core.snooze
import app.pessoal.rotina.ui.SessionAction
import java.time.Instant
import java.util.UUID

/** Botões das notificações, dos widgets e dos atalhos. */
enum class Act(val label: String) {
    START("Iniciar timer"), DONE("Feito"), LATER("Adiar 30 min"), SNOOZE("Lembrar em 10 min"),
    OFF_PLAN("Fora do plano"), SKIP("Pular hoje"), WATER("Bebi um copo"),
    FINISH("Concluir"), EXTEND("Mais 5 min"), PAUSE("Pausar"), RESUME("Continuar"), REST("Descanso"), BREAK("Pausa de $BREAK_MINUTES min"),
}

class Notifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    val allowed: Boolean get() = manager.areNotificationsEnabled()

    fun createChannels() {
        fun channel(id: String, name: String, importance: Int, about: String) = NotificationChannel(id, name, importance).apply {
            description = about
            if (importance == NotificationManager.IMPORTANCE_LOW) setShowBadge(false)
            // Só tem efeito com a permissão do Não Perturbe: blocos, tarefas e o fim do timer continuam avisando.
            if (importance == NotificationManager.IMPORTANCE_HIGH && manager.isNotificationPolicyAccessGranted) setBypassDnd(true)
        }
        manager.createNotificationChannels(listOf(
            channel(ROUTINE, "Rotina e tarefas", NotificationManager.IMPORTANCE_HIGH, "Na hora de cada bloco, refeição e tarefa"),
            channel(TIMER, "Fim do timer", NotificationManager.IMPORTANCE_HIGH, "Quando o tempo ou o descanso acaba"),
            channel(WATER, "Água", NotificationManager.IMPORTANCE_DEFAULT, "Contado a partir do último copo"),
            channel(QUIET, "Perguntas sem som", NotificationManager.IMPORTANCE_LOW, "“Conseguiu fazer?” ao terminar um bloco"),
            channel(RUNNING, "Timer em andamento", NotificationManager.IMPORTANCE_LOW, "Contagem e botões, sempre à vista"),
            channel(DAY, "Rotina sempre à vista", NotificationManager.IMPORTANCE_LOW, "Bloco atual ou próximo, sem som"),
        ))
    }

    // region Avisos

    /** Um aviso por item: o de agora toma o lugar do anterior sobre a mesma coisa. */
    private fun tag(n: PlannedNotification) = n.target?.takeIf { n.session == null }?.toString() ?: if (n.session != null) "timer" else n.kind.name

    fun show(n: PlannedNotification) {
        val actions = when (n.kind) {
            Kind.BLOCK -> listOf(Act.START, Act.DONE, Act.LATER)
            Kind.MEAL -> listOf(Act.DONE, Act.OFF_PLAN, Act.SNOOZE)
            Kind.CHECK -> listOf(Act.DONE, Act.SNOOZE, Act.LATER)
            Kind.FOLLOW_UP -> listOf(Act.DONE, Act.LATER, Act.SKIP)
            Kind.WATER -> listOf(Act.WATER)
            Kind.TASK -> listOf(Act.DONE, Act.SNOOZE)
            Kind.SESSION_END -> listOf(Act.FINISH, Act.EXTEND)
            Kind.ROUND_END -> listOf(Act.FINISH, Act.BREAK, Act.EXTEND)
            Kind.PAUSED -> listOf(Act.RESUME, Act.FINISH)
            Kind.MORNING, Kind.EVENING, Kind.REST_END, Kind.STEP_END -> emptyList()
        }
        val channel = when {
            n.quiet -> QUIET
            n.kind == Kind.WATER -> WATER
            n.kind in setOf(Kind.SESSION_END, Kind.ROUND_END, Kind.REST_END, Kind.STEP_END) -> TIMER
            else -> ROUTINE
        }
        val open = when (n.kind) {
            Kind.SESSION_END, Kind.ROUND_END, Kind.REST_END, Kind.STEP_END, Kind.PAUSED -> "foco"
            Kind.TASK -> "tarefas"
            Kind.BLOCK, Kind.MEAL, Kind.CHECK, Kind.FOLLOW_UP -> "bloco/${n.day}/${n.target}"
            else -> "hoje"
        }
        val built = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_prumo).setColor(context.getColor(R.color.primary))
            .setContentTitle(n.title).setContentText(n.body)
            .setCategory(if (channel == TIMER) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setWhen(n.date.toEpochMilli()).setShowWhen(true).setAutoCancel(true)
            .setContentIntent(openApp(context, open))
            .addExtras(Bundle().apply {
                putString("kind", n.kind.name)
                putLong("date", n.date.toEpochMilli())
                putString("target", n.target?.toString())
                putString("day", n.day)
                n.session?.let { putLong("session", it.toEpochMilli()) }
            })
        actions.forEach { built.addAction(0, it.label, action(context, it, n.target, n.day, n.session, tag(n))) }
        post(tag(n), built.build())
    }

    /** Tira da central o que já foi resolvido em outro lugar. */
    fun clearSettled(data: AppData, clock: DayClock, now: Instant) {
        manager.activeNotifications.forEach { active ->
            val e = active.notification.extras
            val kind = e.getString("kind") ?: return@forEach
            val n = PlannedNotification(Kind.valueOf(kind), Instant.ofEpochMilli(e.getLong("date")), "", "",
                e.getString("target")?.let(UUID::fromString), e.getString("day").orEmpty(),
                e.getLong("session", -1).takeIf { it >= 0 }?.let(Instant::ofEpochMilli))
            if (Wake.isSettled(n, data, clock, now)) manager.cancel(active.tag, active.id)
        }
    }

    fun cancel(tag: String) = manager.cancel(tag, ID)

    // endregion
    // region Notificação fixa

    /**
     * O lugar da Ilha Dinâmica. O próprio sistema conta o tempo, então não é preciso manter o app aberto;
     * no Android 16 ou mais novo, o timer também aparece como atividade ao vivo no alto da tela.
     */
    fun showOngoing(data: AppData, clock: DayClock, now: Instant) {
        val state = Now.of(data, clock, now)
        if (!data.onboarded || !state.isSession && (!data.settings.islandDay || state.mode == Now.Mode.FREE)) return cancel(ONGOING)
        val timed = state.category?.hasTimer == true
        val actions = when (state.mode) {
            // No meio do treino, um toque errado não pode encerrar tudo.
            Now.Mode.RUNNING -> if (state.category == Category.TREINO) listOf(Act.REST, Act.PAUSE, Act.WATER) else listOf(Act.PAUSE, Act.FINISH, Act.WATER)
            Now.Mode.PAUSED -> listOf(Act.RESUME, Act.FINISH, Act.WATER)
            Now.Mode.OVER -> if (state.category == Category.TREINO) listOf(Act.FINISH, Act.EXTEND) else listOf(Act.FINISH, Act.BREAK, Act.EXTEND)
            Now.Mode.CURRENT -> listOf(if (timed) Act.START else Act.DONE, Act.WATER)
            else -> if (timed) listOf(Act.START, Act.WATER) else listOf(Act.WATER)
        }
        val built = NotificationCompat.Builder(context, if (state.isSession) RUNNING else DAY)
            .setSmallIcon(if (state.isSession) R.drawable.ic_timer else R.drawable.ic_prumo).setColor(context.getColor(R.color.primary))
            .setContentTitle(state.title).setContentText(state.detail)
            .setCategory(if (state.isSession) NotificationCompat.CATEGORY_STOPWATCH else NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setShowWhen(false)
            .setRequestPromotedOngoing(state.isSession)
            .setContentIntent(openApp(context, if (state.isSession) "foco" else "hoje"))
        if (state.countdownTo != null) built.setWhen(state.countdownTo.toEpochMilli()).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
        else if (state.isSession) built.setShortCriticalText(if (state.mode == Now.Mode.OVER) "Fim" else "Pausa")
        actions.forEach { built.addAction(0, it.label, action(context, it, state.target, clock.key(now), state.session, null)) }
        post(ONGOING, built.build())
    }

    // endregion

    @SuppressLint("MissingPermission") // sem permissão, o sistema só ignora
    private fun post(tag: String, n: Notification) = manager.notify(tag, ID, n)

    companion object {
        private const val ID = 1
        private const val ONGOING = "agora"
        private const val ROUTINE = "rotina"
        private const val TIMER = "timer"
        private const val WATER = "agua"
        private const val QUIET = "perguntas"
        private const val RUNNING = "andamento"
        private const val DAY = "dia"
        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        fun openApp(context: Context, where: String): PendingIntent = PendingIntent.getActivity(context, 0,
            Intent(Intent.ACTION_VIEW, Uri.parse("prumo://abrir/$where"), context, MainActivity::class.java), FLAGS)

        /** O endereço diferencia um botão do outro: o sistema reaproveita intenções iguais. */
        fun action(context: Context, act: Act, target: UUID? = null, day: String = "", session: Instant? = null, tag: String? = null): PendingIntent =
            PendingIntent.getBroadcast(context, 0, Intent(context, ActionReceiver::class.java).apply {
                data = Uri.parse("prumo://acao/${act.name}/$day/$target/${session?.toEpochMilli()}/$tag")
                putExtra("act", act.name)
                putExtra("day", day)
                putExtra("target", target?.toString())
                putExtra("tag", tag)
                session?.let { putExtra("session", it.toEpochMilli()) }
            }, FLAGS)
    }
}

/** Botão tocado fora do app: resolve sem abrir nada. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.prumo
        val store = app.store
        val act = Act.valueOf(intent.getStringExtra("act") ?: return)
        val target = intent.getStringExtra("target")?.let(UUID::fromString)
        val day = intent.getStringExtra("day").orEmpty().ifEmpty { store.today }
        val session = intent.getLongExtra("session", -1).takeIf { it >= 0 }?.let(Instant::ofEpochMilli)
        // Aviso de bloco de outro dia: iniciar ou adiar mexeria no de hoje.
        val stale = day != store.today && store.data.tasks.none { it.id == target } && (act == Act.START || act == Act.LATER || act == Act.SNOOZE)
        if (!stale) when (act) {
            Act.WATER -> store.water()
            Act.START -> store.data.blocks.firstOrNull { it.id == target }?.let(store::start)
            // Já começou outra sessão: conclui o bloco do aviso, não o atual.
            Act.FINISH -> if (!store.session(SessionAction.FINISH, session) && target != null) store.complete(target, day = day)
            Act.EXTEND -> store.session(SessionAction.EXTEND, session)
            Act.RESUME -> store.session(SessionAction.RESUME, session)
            Act.BREAK -> store.session(SessionAction.BREAK, session)
            Act.REST -> store.session(SessionAction.REST, session)
            Act.PAUSE -> if (store.data.session?.isPaused == false) store.session(SessionAction.TOGGLE_PAUSE, session)
            Act.DONE -> target?.let { store.complete(it, day = day) }
            Act.OFF_PLAN -> target?.let { store.complete(it, BlockStatus.OFF_PLAN, day) }
            Act.SKIP -> target?.let { store.complete(it, BlockStatus.SKIPPED, day) }
            Act.LATER -> target?.let { id -> store.apply { now, clock -> postpone(id, 30, clock.key(now), now, clock) } }
            Act.SNOOZE -> target?.let { id -> store.apply { now, clock -> snooze(id, 10, clock.key(now), now) } }
        }
        intent.getStringExtra("tag")?.let(app.notifier::cancel)
    }
}
