@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package app.pessoal.rotina.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pessoal.rotina.core.litros
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.hhmm
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

// region Tempo e texto

/** Relógio da tela, acertado com a virada de cada período. */
@Composable
fun rememberNow(everyMs: Long): State<Instant> {
    val state = remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(everyMs) {
        while (true) {
            state.value = Instant.now()
            delay(everyMs - System.currentTimeMillis() % everyMs)
        }
    }
    return state
}

private val ptBR = Locale.forLanguageTag("pt-BR")
fun LocalDate.text(pattern: String): String = DateTimeFormatter.ofPattern(pattern, ptBR).format(this).replaceFirstChar { it.uppercase() }

fun clockText(seconds: Double): String {
    val s = maxOf(0, Math.ceil(seconds).toInt())
    return if (s >= 3600) "%d:%02d:%02d".format(Locale.ROOT, s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(Locale.ROOT, s / 60, s % 60)
}

// endregion
// region Marca

/** O fio pende quando algo ficou para trás e volta ao eixo quando o dia está em ordem. */
@Composable
fun Plumb(pending: Int, modifier: Modifier = Modifier) {
    val angle by animateFloatAsState(minOf(26f, pending * 9f), MaterialTheme.motionScheme.slowSpatialSpec())
    val ink = colors.primary
    val axis = colors.outlineVariant
    Canvas(modifier.size(76.dp, 88.dp)) {
        val x = size.width / 2
        val pivot = Offset(x, 5.dp.toPx())
        drawRoundRect(axis, Offset(x - 1.dp.toPx(), pivot.y), Size(2.dp.toPx(), size.height - pivot.y), CornerRadius(1.dp.toPx()))
        rotate(-angle, pivot) {
            val top = size.height - 30.dp.toPx()
            drawLine(ink, pivot, Offset(x, top + 1), 3.dp.toPx(), StrokeCap.Round)
            val w = 24.dp.toPx()
            val h = 30.dp.toPx()
            drawPath(Path().apply {
                moveTo(x - w * .2f, top)
                lineTo(x + w * .2f, top)
                quadraticTo(x + w / 2, top, x + w / 2, top + h * .32f)
                quadraticTo(x + w / 2, top + h * .62f, x, top + h)
                quadraticTo(x - w / 2, top + h * .62f, x - w / 2, top + h * .32f)
                quadraticTo(x - w / 2, top, x - w * .2f, top)
                close()
            }, ink)
        }
        drawCircle(ink, 4.5.dp.toPx(), pivot)
    }
}

// endregion
// region Listas

/** Grupo de linhas: os cantos de fora são grandes e os de dentro, pequenos. */
@Composable
fun Section(title: String? = null, footer: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(top = 20.dp)) {
        if (title != null) Text(title, Modifier.padding(start = 16.dp, bottom = 8.dp).semantics { heading() },
            style = type.titleSmall, color = colors.onSurfaceVariant)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
        if (footer != null) Text(footer, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = type.bodySmall, color = colors.onSurfaceVariant)
    }
}

@Composable
fun segment(index: Int, count: Int): Shape {
    val top = if (index == 0) 24.dp else 6.dp
    val bottom = if (index == count - 1) 24.dp else 6.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
fun Cell(
    index: Int = 0, count: Int = 1, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, clickLabel: String? = null,
    color: Color = accents.card, content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().clip(segment(index, count)).background(color)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

@Composable
fun RowScope.Texts(title: String, detail: String? = null, muted: Boolean = false, detailColor: Color = Color.Unspecified) {
    Column(Modifier.weight(1f)) {
        Text(title, style = type.titleMedium, color = if (muted) colors.onSurfaceVariant else colors.onSurface)
        if (detail != null) Text(detail, style = type.bodyMedium, color = if (detailColor == Color.Unspecified) colors.onSurfaceVariant else detailColor)
    }
}

/** Linha com o alvo de toque do lado da mão que a pessoa usa. */
@Composable
fun RowScope.Handed(target: @Composable () -> Unit, content: @Composable RowScope.() -> Unit) {
    val left = LocalStore.current.data.settings.leftHanded
    if (left) target()
    content()
    if (!left) target()
}

@Composable
fun CategoryIcon(category: Category, size: Dp = 40.dp) {
    val color = accents.of(category)
    Box(Modifier.size(size).clip(category.shape).background(color.copy(alpha = .16f)), Alignment.Center) {
        Icon(Icons.activity(category.icon), null, Modifier.size(size * .5f), tint = color)
    }
}

/** Marcar vira a forma: de anel vazio para um selo cheio. */
@Composable
fun Check(label: String, done: Boolean, color: Color, icon: ImageVector = Icons.Check, onToggle: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(if (done) 1f else .3f, MaterialTheme.motionScheme.fastSpatialSpec())
    val alpha by animateFloatAsState(if (done) 1f else 0f, MaterialTheme.motionScheme.fastEffectsSpec())
    val ring = colors.outline
    Box(
        Modifier.size(48.dp).clip(CircleShape).toggleable(done, role = Role.Checkbox) {
            haptic.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            onToggle()
        }.semantics { contentDescription = label },
        Alignment.Center,
    ) {
        Canvas(Modifier.size(26.dp)) { drawCircle(ring.copy(alpha = 1f - alpha), size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx())) }
        Box(Modifier.scale(scale).size(32.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(color.copy(alpha = alpha)), Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = accents.card.copy(alpha = alpha))
        }
    }
}

// endregion
// region Botões

/** Texto de uma linha que encolhe para caber, em vez de ser cortado, quando a letra do sistema é grande. */
@Composable
fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val smallest = with(LocalDensity.current) { 11.dp.toSp() }
    Text(text, modifier, color, autoSize = if (smallest < style.fontSize) TextAutoSize.StepBased(smallest, style.fontSize, .5.sp) else null,
        style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
}

/** Ação principal da tela. Uma por contexto. */
@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, ButtonDefaults.shapes(), modifier.heightIn(min = 56.dp), enabled = enabled) { ButtonText(text, icon) }
}

@Composable
fun SideButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    FilledTonalButton(onClick, ButtonDefaults.shapes(), modifier.heightIn(min = 56.dp)) { ButtonText(text, icon) }
}

@Composable
fun OptionButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick, ButtonDefaults.shapes(), modifier.heightIn(min = 48.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) {
        FitText(text, type.labelLarge)
    }
}

@Composable
private fun ButtonText(text: String, icon: ImageVector?) {
    if (icon != null) Icon(icon, null, Modifier.padding(end = 8.dp).size(22.dp))
    FitText(text, type.titleMedium)
}

@Composable
fun RoundButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilledTonalIconButton(onClick, androidx.compose.material3.IconButtonDefaults.shapes(), modifier.size(56.dp).semantics { contentDescription = label }) {
        Icon(icon, null)
    }
}

/** Botões de escolha encostados, no lugar do antigo controle segmentado. */
@Composable
fun <T> Choice(options: List<T>, selected: T, text: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        options.forEach { o ->
            ToggleButton(o == selected, { if (it) onSelect(o) }, Modifier.weight(1f).heightIn(min = 48.dp),
                colors = ToggleButtonDefaults.colors(containerColor = accents.card),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) {
                FitText(text(o), type.labelLarge)
            }
        }
    }
}

// endregion
// region Campos

@Composable
fun SwitchCell(text: String, checked: Boolean, index: Int = 0, count: Int = 1, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(segment(index, count)).background(accents.card)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = type.bodyLarge)
        Switch(checked, null)
    }
}

@Composable
fun StepperCell(text: (Int) -> String, value: Int, range: IntRange, step: Int, index: Int = 0, count: Int = 1, onChange: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    // Enquanto segura, só o número na tela corre; o valor é entregue ao soltar.
    var shown by remember(value) { mutableIntStateOf(value) }
    fun move(by: Int) {
        val v = (shown + by).coerceIn(range)
        if (v != shown) { haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); shown = v }
    }
    Cell(index, count) {
        Text(text(shown), Modifier.weight(1f), style = type.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            StepButton(Icons.Remove, "Diminuir: ${text(shown)}", shown > range.first, { move(-step) }) { if (shown != value) onChange(shown) }
            StepButton(Icons.Add, "Aumentar: ${text(shown)}", shown < range.last, { move(step) }) { if (shown != value) onChange(shown) }
        }
    }
}

/** Um toque muda um passo; segurar continua mudando. */
@Composable
private fun StepButton(icon: ImageVector, label: String, enabled: Boolean, onStep: () -> Unit, onEnd: () -> Unit) {
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    var held by remember { mutableStateOf(false) }
    val step by rememberUpdatedState(onStep)
    val end by rememberUpdatedState(onEnd)
    LaunchedEffect(pressed) {
        if (pressed) {
            delay(400)
            held = true
            while (true) { step(); delay(80) }
        } else if (held) { held = false; end() }
    }
    // Nos limites o botão só parece desligado: desligar de verdade engoliria o soltar do dedo.
    FilledTonalIconButton({ if (!held) { step(); end() } }, Modifier.size(48.dp).alpha(if (enabled) 1f else .4f), interactionSource = touches) { Icon(icon, label) }
}

@Composable
fun ValueCell(text: String, value: String, index: Int = 0, count: Int = 1, onClick: () -> Unit) {
    Cell(index, count, onClick = onClick, clickLabel = "Mudar") {
        Text(text, Modifier.weight(1f), style = type.bodyLarge)
        Text(value, style = type.titleMedium, color = colors.primary)
    }
}

@Composable
fun TimeCell(text: String, minute: Int, index: Int = 0, count: Int = 1, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ValueCell(text, hhmm(minute), index, count) { open = true }
    if (open) TimeDialog(text, minute, { open = false }) { open = false; onChange(it) }
}

@Composable
fun TimeDialog(title: String, minute: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(minute / 60, minute % 60, is24Hour = true)
    // Parou em 32? Encosta em 30: na rotina, minuto quebrado só atrapalha.
    LaunchedEffect(state.minute) {
        if (state.minute % 5 == 0 || state.hour * 60 + state.minute == minute) return@LaunchedEffect
        delay(250)
        state.minute = roundTo5(state.minute)
    }
    AlertDialog(onDismiss, title = { Text(title, style = type.titleLarge) }, text = {
        Box(Modifier.fillMaxWidth(), Alignment.Center) { TimePicker(state) }
    }, confirmButton = { TextButton({ (state.hour * 60 + state.minute).let { onPick(if (it == minute) it else state.hour * 60 + roundTo5(state.minute)) } }) { Text("Usar") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } })
}

private fun roundTo5(minute: Int) = minOf(55, (minute + 2) / 5 * 5)

/** Quantidades prontas, em vez de vários toques no "+". */
@Composable
fun GoalCell(ml: Int, index: Int, count: Int, onPick: (Int) -> Unit) =
    PickCell("Meta de água", ((1000..5000 step 500) + ml).distinct().sorted(), ml, ::litros, index, count, onPick)

@Composable
fun CupCell(ml: Int, index: Int, count: Int, onPick: (Int) -> Unit) =
    PickCell("Meu copo", (listOf(150, 200, 250, 300, 350, 400, 500, 600, 750, 1000) + ml).distinct().sorted(), ml, { "$it ml" }, index, count, onPick)

/** Escolha única em lista. */
@Composable
fun <T> PickCell(text: String, options: List<T>, selected: T, label: (T) -> String, index: Int = 0, count: Int = 1, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ValueCell(text, label(selected), index, count) { open = true }
    if (open) OptionsDialog(text, null, options.map { o -> label(o) to { onPick(o) } }) { open = false }
}

/** Folha: o conteúdo rola se faltar altura e o botão principal fica sempre à vista. */
@Composable
fun ColumnScope.SheetBody(spacing: Dp, button: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(spacing), content = content)
    Box(Modifier.padding(start = 20.dp, end = 20.dp, top = spacing, bottom = 16.dp)) { button() }
}

/** Diálogo com as opções uma embaixo da outra, fáceis de acertar com o polegar. */
@Composable
fun OptionsDialog(title: String, message: String?, options: List<Pair<String, () -> Unit>>, destructive: Boolean = false, onDismiss: () -> Unit) {
    AlertDialog(onDismiss, title = { Text(title, style = type.titleLarge) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            if (message != null) Text(message, Modifier.padding(bottom = 8.dp), style = type.bodyMedium)
            options.forEach { (text, act) ->
                Button({ onDismiss(); act() }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    colors = if (destructive) ButtonDefaults.buttonColors(colors.errorContainer, colors.onErrorContainer) else ButtonDefaults.filledTonalButtonColors()) {
                    Text(text, style = type.titleMedium)
                }
            }
        }
    }, confirmButton = { TextButton(onDismiss) { Text("Cancelar") } })
}

// endregion

@Composable
fun Empty(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Box(Modifier.padding(bottom = 10.dp).size(88.dp).clip(MaterialShapes.Cookie12Sided.toShape()).background(colors.secondaryContainer), Alignment.Center) {
            Icon(icon, null, Modifier.size(38.dp), tint = colors.onSecondaryContainer)
        }
        Text(title, style = type.headlineSmall)
        Text(text, style = type.bodyLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** Anel de progresso simples, para tamanhos pequenos. */
@Composable
fun Ring(value: Float, color: Color, modifier: Modifier = Modifier, width: Dp = 4.dp, track: Color = color.copy(alpha = .22f)) {
    val v by animateFloatAsState(value.coerceIn(0f, 1f), MaterialTheme.motionScheme.defaultEffectsSpec())
    Canvas(modifier) {
        val w = width.toPx()
        val box = Size(size.width - w, size.height - w)
        drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
        if (v > 0) drawArc(color, -90f, 360f * v, false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
    }
}

/** Leva a outra tela. */
@Composable
fun NavCell(icon: ImageVector, title: String, detail: String?, index: Int = 0, count: Int = 1, onClick: () -> Unit) = Cell(index, count, onClick = onClick) {
    Icon(icon, null, tint = colors.primary)
    Texts(title, detail)
    Icon(Icons.More, null, tint = colors.onSurfaceVariant)
}
