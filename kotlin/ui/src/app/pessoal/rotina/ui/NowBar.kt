@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package app.pessoal.rotina.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.ActiveSession
import app.pessoal.rotina.core.addWater
import app.pessoal.rotina.core.alongside
import app.pessoal.rotina.core.currentBlock
import app.pessoal.rotina.core.hhmm
import app.pessoal.rotina.core.litros
import app.pessoal.rotina.core.log
import app.pessoal.rotina.core.nextBlock
import app.pessoal.rotina.core.undoWater
import java.time.Duration
import java.time.Instant

/** Presente em todas as abas: o que está acontecendo, a ação principal e a água, sempre no polegar. */
@Composable
fun NowBar(modifier: Modifier = Modifier) {
    val store = LocalStore.current
    val router = LocalRouter.current
    val data = store.data
    val now by rememberNow(if (data.session == null) 20_000 else 1000)
    val s = data.session
    val current = if (s == null) data.currentBlock(now, store.clock) else null
    val block = current ?: if (s == null) data.nextBlock(now, store.clock) else null
    val also = data.alongside(now, store.clock)?.let { " · $it" }.orEmpty()
    val category = s?.category ?: current?.category
    val fill by animateColorAsState(
        category?.let { accents.of(it).copy(alpha = .16f) } ?: colors.secondaryContainer, MaterialTheme.motionScheme.defaultEffectsSpec())

    Surface(modifier.fillMaxWidth(), RoundedCornerShape(28.dp), color = colors.surfaceContainerHigh, shadowElevation = 3.dp) {
        Row(Modifier.background(fill).heightIn(min = 68.dp).padding(horizontal = 10.dp, vertical = 6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Handed(target = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        s != null && s.isOver(now) -> Action(Icons.Check, "Concluir ${s.title}") { store.session(SessionAction.FINISH) }
                        s != null -> Action(if (s.isPaused) Icons.Play else Icons.Pause, if (s.isPaused) "Continuar" else "Pausar") { store.session(SessionAction.TOGGLE_PAUSE) }
                        block == null -> Action(Icons.Play, "Escolher foco livre") { router.focus(false) }
                        block.category.hasTimer -> Action(Icons.Play, "Iniciar ${block.title}") { store.start(block); router.focus(true) }
                        // Refeição futura não se marca por engano.
                        current != null -> Action(Icons.Check, "Marcar ${block.title} como feito") { store.complete(block.id) }
                    }
                    WaterButton()
                }
            }) {
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = "Abrir os detalhes") {
                        if (s == null && block != null) router.sheet = Sheet.Block(block.id, store.today) else router.focus(s != null)
                    }.heightIn(min = 56.dp).padding(start = 6.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    if (s != null) Box(contentAlignment = Alignment.Center) {
                        Ring((s.elapsed(now) / s.plannedSeconds).toFloat(), accents.of(s.category), Modifier.size(40.dp))
                        Icon(Icons.activity(s.category.icon), null, Modifier.size(18.dp), tint = accents.of(s.category))
                    } else if (block != null) CategoryIcon(block.category)
                    else Box(Modifier.size(40.dp), Alignment.Center) { Icon(Icons.Timer, null, tint = colors.primary) }
                    Column {
                        Text(s?.title ?: block?.title ?: "Foco livre", style = type.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        FitText(when {
                            s != null -> s.statusText(now, also)
                            current != null -> "${if (also.isEmpty()) "Agora, até" else "Até"} ${hhmm((current.startMinute + current.durationMinutes) % 1440)}$also"
                            block != null -> "${if (also.isEmpty()) "Próximo, às" else "Às"} ${hhmm(block.startMinute)}$also"
                            data.log(store.today).off -> "Hoje é folga"
                            else -> "Nada mais na rotina de hoje"
                        }, if (s != null) type.bodyMedium.tabular() else type.bodyMedium, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** O timer fora da janela do app. [drag] move a janelinha; o toque abre o timer inteiro. */
@Composable
fun MiniTimer(store: Store, drag: Modifier = Modifier, onOpen: () -> Unit) {
    val s = store.data.session ?: return
    val now by rememberNow(1000)
    val color = accents.of(s.category)
    Surface(Modifier.padding(8.dp).fillMaxWidth(), RoundedCornerShape(28.dp), color = colors.surfaceContainerHigh, shadowElevation = 4.dp) {
        Row(Modifier.background(color.copy(alpha = .16f)).padding(horizontal = 8.dp, vertical = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Row(drag.weight(1f).clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = "Abrir o timer", onClick = onOpen).heightIn(min = 48.dp).padding(start = 4.dp),
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center) {
                    Ring((s.elapsed(now) / s.plannedSeconds).toFloat(), color, Modifier.size(36.dp))
                    Icon(Icons.activity(s.category.icon), null, Modifier.size(16.dp), tint = color)
                }
                Column {
                    Text(s.title, style = type.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    FitText(s.statusText(now, ""), type.bodyMedium.tabular(), color = colors.onSurfaceVariant)
                }
            }
            if (s.isOver(now)) Action(Icons.Check, "Concluir ${s.title}") { store.session(SessionAction.FINISH) }
            else Action(if (s.isPaused) Icons.Play else Icons.Pause, if (s.isPaused) "Continuar" else "Pausar") { store.session(SessionAction.TOGGLE_PAUSE) }
        }
    }
}

private fun ActiveSession.statusText(now: Instant, also: String): String {
    val left = clockText(remaining(now))
    val rest = restEndsAt?.takeIf { it > now }
    return when {
        isPaused && rest != null -> "Pausa, ${clockText(Duration.between(now, rest).toMillis() / 1000.0)}"
        isPaused -> "Pausado, $left"
        isOver(now) -> "Tempo concluído"
        rest != null -> "Descanso, ${clockText(Duration.between(now, rest).toMillis() / 1000.0)}"
        else -> left + also
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, onClick: () -> Unit) {
    FilledIconButton(onClick, IconButtonDefaults.shapes(), Modifier.size(48.dp).semantics { contentDescription = label }) { Icon(icon, null) }
}

/** Toque soma um copo; segurar abre outras quantidades e desfazer. */
@Composable
fun WaterButton() {
    val store = LocalStore.current
    val haptic = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    val cup = store.data.settings.cupMl
    val goal = store.data.settings.waterGoalMl
    val log = store.data.log(store.today)
    fun add(ml: Int) { haptic.performHapticFeedback(HapticFeedbackType.Confirm); store.apply { now, clock -> addWater(ml, now, clock) } }
    Box {
        Box(
            Modifier.size(48.dp).clip(CircleShape)
                .combinedClickable(onLongClickLabel = "Outras quantidades", onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menu = true },
                    role = Role.Button) { add(cup) }
                .semantics { contentDescription = "Registrar $cup mililitros de água"; stateDescription = "${litros(log.waterMl)} de ${litros(goal)}" },
            Alignment.Center,
        ) {
            Ring(log.waterMl.toFloat() / maxOf(1, goal), accents.water, Modifier.size(42.dp))
            Icon(Icons.Drop, null, Modifier.size(20.dp), tint = accents.water)
        }
        DropdownMenu(menu, { menu = false }) {
            listOf(200, 350, 500, 750).filter { it != cup }.forEach { ml ->
                DropdownMenuItem({ Text("Somar $ml ml") }, { menu = false; add(ml) }, leadingIcon = { Icon(Icons.Drop, null) })
            }
            if (log.water.isNotEmpty()) DropdownMenuItem({ Text("Desfazer último copo") }, {
                menu = false; store.apply { now, clock -> undoWater(now, clock) }
            }, leadingIcon = { Icon(Icons.Undo, null) })
        }
    }
}
