package app.pessoal.rotina

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import app.pessoal.rotina.core.AppData
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.Wake
import app.pessoal.rotina.ui.Effects
import app.pessoal.rotina.ui.Router
import app.pessoal.rotina.ui.Store
import app.pessoal.rotina.ui.Sync
import java.io.File
import java.time.Instant

class PrumoApplication : Application() {
    val notifier by lazy { Notifier(this) }
    val quiet by lazy { Quiet(this) }
    val store by lazy { Store(File(filesDir, "rotina.json"), AndroidEffects(this)) }
    val router = Router()
    val sync by lazy { Sync(File(filesDir, "sincronia.json"), store, Build.MODEL) { TreeFolder(this, it) } }

    override fun onCreate() {
        super.onCreate()
        notifier.createChannels()
        sync // já de olho: uma mudança pela notificação ou pelo widget também conta
    }
}

val Context.prumo: PrumoApplication get() = applicationContext as PrumoApplication

/** Avisos, notificação fixa, widgets e o próximo despertador. */
class AndroidEffects(private val app: PrumoApplication) : Effects {
    private val prefs = app.getSharedPreferences("avisos", Context.MODE_PRIVATE)

    override fun deliver(data: AppData, clock: DayClock, now: Instant) {
        val since = Instant.ofEpochMilli(prefs.getLong(LAST, now.toEpochMilli()))
        Wake.due(data, clock, since, now).forEach(app.notifier::show)
        prefs.edit().putLong(LAST, now.toEpochMilli()).apply()
    }

    override fun sync(data: AppData, clock: DayClock, now: Instant) {
        app.quiet.sync(data, now)
        app.notifier.clearSettled(data, clock, now)
        app.notifier.showOngoing(data, clock, now)
        Widgets.update(app, data, clock, now)
        schedule(Wake.next(data, clock, now))
    }

    private fun schedule(at: Instant) {
        val alarms = app.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(app, 0, Intent(app, WakeReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), intent)
        }
    }

    private companion object { const val LAST = "ultima" }
}

/** Despertador, celular ligado, relógio mudado ou app atualizado: refaz tudo a partir dos dados. */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = context.prumo.store.refresh()
}
