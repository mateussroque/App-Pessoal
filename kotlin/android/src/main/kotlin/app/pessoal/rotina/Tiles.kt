package app.pessoal.rotina

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.pessoal.rotina.core.AppData
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.litros
import app.pessoal.rotina.core.log
import app.pessoal.rotina.core.quickTimer
import app.pessoal.rotina.ui.Now
import app.pessoal.rotina.ui.Store
import java.time.Instant

/** Botões das Configurações rápidas. Valem também com a tela bloqueada. */
abstract class PrumoTile : TileService() {
    data class Look(val label: String, val detail: String, val on: Boolean)

    protected abstract fun look(data: AppData, clock: DayClock, now: Instant): Look
    protected abstract fun act(store: Store)

    override fun onStartListening() = show()

    override fun onClick() {
        if (prumo.store.data.onboarded) act(prumo.store)
        show()
    }

    private fun show() {
        val tile = qsTile ?: return
        val store = prumo.store
        val look = if (store.data.onboarded) look(store.data, store.clock, Instant.now()) else null
        tile.state = if (look == null) Tile.STATE_UNAVAILABLE else if (look.on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (look != null) {
            tile.label = look.label
            if (Build.VERSION.SDK_INT >= 29) tile.subtitle = look.detail
        }
        tile.updateTile()
    }
}

class WaterTile : PrumoTile() {
    override fun act(store: Store) { store.water() }
    override fun look(data: AppData, clock: DayClock, now: Instant) = water(data, clock, now)

    companion object {
        fun water(data: AppData, clock: DayClock, now: Instant): Look {
            val drunk = data.log(clock.key(now)).waterMl
            val goal = data.settings.waterGoalMl
            return Look("Beber água", "${litros(drunk)} de ${litros(goal)}", drunk >= goal)
        }
    }
}

class TimerTile : PrumoTile() {
    override fun act(store: Store) { store.apply { now, clock -> quickTimer(now, clock) } }
    override fun look(data: AppData, clock: DayClock, now: Instant) = timer(data, clock, now)

    companion object {
        fun timer(data: AppData, clock: DayClock, now: Instant): Look {
            val n = Now.of(data, clock, now)
            return if (n.isSession) Look(n.title, n.detail, n.mode == Now.Mode.RUNNING) else Look("Timer", "Iniciar", false)
        }
    }
}
