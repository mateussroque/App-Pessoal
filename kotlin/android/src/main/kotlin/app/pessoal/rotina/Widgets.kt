package app.pessoal.rotina

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import app.pessoal.rotina.core.AppData
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.litros
import app.pessoal.rotina.core.log
import java.time.Duration
import java.time.Instant

/** Bloco atual ou próximo, com a ação e a água. */
class NowWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = context.prumo.store.refresh()
}

/** Água do dia em um toque. */
class WaterWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = context.prumo.store.refresh()
}

object Widgets {
    fun update(context: Context, data: AppData, clock: DayClock, now: Instant) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        fun put(type: Class<*>, build: () -> RemoteViews) {
            val name = ComponentName(context, type)
            if (manager.getAppWidgetIds(name).isNotEmpty()) manager.updateAppWidget(name, build())
        }
        put(NowWidget::class.java) { nowViews(context, data, clock, now) }
        put(WaterWidget::class.java) { waterViews(context, data, clock, now) }
    }

    fun nowViews(context: Context, data: AppData, clock: DayClock, now: Instant) = RemoteViews(context.packageName, R.layout.widget_now).apply {
        val state = if (data.onboarded) Now.of(data, clock, now) else Now(Now.Mode.FREE, "Prumo", "Abra o app para montar sua rotina")
        setTextViewText(R.id.title, state.title)
        setTextViewText(R.id.detail, state.detail)
        setImageViewResource(R.id.icon, state.category?.drawable ?: R.drawable.ic_prumo)
        val counting = state.countdownTo
        setViewVisibility(R.id.clock, if (counting != null) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.detail, if (counting != null) View.GONE else View.VISIBLE)
        if (counting != null) {
            setChronometerCountDown(R.id.clock, true)
            setChronometer(R.id.clock, SystemClock.elapsedRealtime() + Duration.between(now, counting).toMillis(), null, true)
        } else setChronometer(R.id.clock, 0, null, false)

        val timed = state.category?.hasTimer == true
        val act = when (state.mode) {
            Now.Mode.RUNNING -> Act.PAUSE
            Now.Mode.PAUSED -> Act.RESUME
            Now.Mode.OVER -> Act.FINISH
            Now.Mode.CURRENT -> if (timed) Act.START else Act.DONE
            Now.Mode.NEXT -> if (timed) Act.START else null
            Now.Mode.FREE -> null
        }
        setViewVisibility(R.id.action, if (act == null) View.GONE else View.VISIBLE)
        if (act != null) {
            setImageViewResource(R.id.action, when (act) { Act.PAUSE -> R.drawable.ic_pause; Act.FINISH, Act.DONE -> R.drawable.ic_check; else -> R.drawable.ic_play })
            setContentDescription(R.id.action, "${act.label}: ${state.title}")
            setOnClickPendingIntent(R.id.action, Notifier.action(context, act, state.target, clock.key(now), state.session, "widget"))
        }
        setContentDescription(R.id.water, "Registrar ${data.settings.cupMl} mililitros de água")
        setOnClickPendingIntent(R.id.water, water(context))
        setOnClickPendingIntent(R.id.root, Notifier.openApp(context, if (state.isSession) "foco" else "hoje"))
    }

    fun waterViews(context: Context, data: AppData, clock: DayClock, now: Instant) = RemoteViews(context.packageName, R.layout.widget_water).apply {
        val drunk = data.log(clock.key(now)).waterMl
        setTextViewText(R.id.amount, litros(drunk))
        setTextViewText(R.id.goal, "de ${litros(data.settings.waterGoalMl)}")
        setProgressBar(R.id.progress, data.settings.waterGoalMl, minOf(drunk, data.settings.waterGoalMl), false)
        setTextViewText(R.id.add, "+${data.settings.cupMl} ml")
        setOnClickPendingIntent(R.id.add, water(context))
        setOnClickPendingIntent(R.id.root, Notifier.openApp(context, "hoje"))
    }

    private fun water(context: Context): PendingIntent = Notifier.action(context, Act.WATER, tag = "widget")

    private val Category.drawable: Int get() = when (icon) {
        "livro" -> R.drawable.ic_at_livro
        "haltere" -> R.drawable.ic_at_haltere
        "maleta" -> R.drawable.ic_at_maleta
        "talher" -> R.drawable.ic_at_talher
        "coracao" -> R.drawable.ic_at_coracao
        "leitura" -> R.drawable.ic_at_leitura
        "escola" -> R.drawable.ic_at_escola
        "codigo" -> R.drawable.ic_at_codigo
        "corrida" -> R.drawable.ic_at_corrida
        "bicicleta" -> R.drawable.ic_at_bicicleta
        "mente" -> R.drawable.ic_at_mente
        "cafe" -> R.drawable.ic_at_cafe
        "familia" -> R.drawable.ic_at_familia
        "pessoas" -> R.drawable.ic_at_pessoas
        "ajuda" -> R.drawable.ic_at_ajuda
        "pet" -> R.drawable.ic_at_pet
        "planta" -> R.drawable.ic_at_planta
        "casa" -> R.drawable.ic_at_casa
        "cama" -> R.drawable.ic_at_cama
        "banho" -> R.drawable.ic_at_banho
        "remedio" -> R.drawable.ic_at_remedio
        "compras" -> R.drawable.ic_at_compras
        "dinheiro" -> R.drawable.ic_at_dinheiro
        "carro" -> R.drawable.ic_at_carro
        "telefone" -> R.drawable.ic_at_telefone
        "musica" -> R.drawable.ic_at_musica
        "jogo" -> R.drawable.ic_at_jogo
        "tela" -> R.drawable.ic_at_tela
        "arte" -> R.drawable.ic_at_arte
        else -> R.drawable.ic_at_estrela
    }
}
