package app.pessoal.rotina.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.APP_NAME
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.Settings
import app.pessoal.rotina.core.litros
import app.pessoal.rotina.core.starterBlocks
import kotlinx.coroutines.launch

@Composable
fun Onboarding() {
    val store = LocalStore.current
    val host = LocalHost.current
    val router = LocalRouter.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(0) }
    var settings by remember { mutableStateOf(Settings()) }
    var categories by remember { mutableStateOf(Category.entries.toSet()) }
    host.OnBack(step > 0) { step-- }

    fun next() {
        if (step < 2) { step++; return }
        scope.launch {
            host.askNotifications()
            store.apply { now, _ ->
                copy(onboarded = true, settings = settings, blocks = starterBlocks(settings.wakeMinute, settings.sleepMinute, categories, now))
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(WindowInsets.safeDrawing.asPaddingValues()), horizontalAlignment = Alignment.CenterHorizontally) {
        Plumb(2 - step, Modifier.padding(top = 24.dp))
        AnimatedContent(step, Modifier.weight(1f).widthIn(max = 560.dp)) { shown ->
            // Conteúdo curto encosta embaixo, perto do polegar; se não couber, rola.
            Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                    when (shown) {
                        0 -> {
                            store.problem?.let { Text(it, color = colors.error) }
                            Title("O que entra na sua rotina?", "Vou montar uma base com horários. Você ajusta tudo depois.")
                            Section {
                                Category.entries.forEachIndexed { i, c ->
                                    val on = c in categories
                                    fun toggle() { categories = if (on) categories - c else categories + c }
                                    val name = if (c == Category.REFEICAO) "Refeições" else c.label
                                    Cell(i, Category.entries.size, onClick = ::toggle) {
                                        CategoryIcon(c)
                                        Text(name, Modifier.weight(1f), style = type.titleMedium)
                                        Check(name, on, accents.of(c), onToggle = ::toggle)
                                    }
                                }
                            }
                            TextButton({ host.openBackup(router) }, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)) { Text("Já uso o $APP_NAME: restaurar backup") }
                        }
                        1 -> {
                            Title("Seus horários e sua água", "Os avisos de água só tocam nesse intervalo.")
                            Section {
                                TimeCell("Acordo às", settings.wakeMinute, 0, 4) { settings = settings.copy(wakeMinute = maxOf(DayClock.CUTOFF_MINUTE, it)) }
                                TimeCell("Durmo às", settings.sleepMinute, 1, 4) { settings = settings.copy(sleepMinute = it) }
                                StepperCell({ "Meta de água: ${litros(it)}" }, settings.waterGoalMl, 500..6000, 100, 2, 4) { settings = settings.copy(waterGoalMl = it) }
                                StepperCell({ "Meu copo: $it ml" }, settings.cupMl, 100..1000, 50, 3, 4) { settings = settings.copy(cupMl = it) }
                            }
                        }
                        else -> {
                            Title("Avisos na hora certa", "O ${host.device} vai pedir permissão para notificações. Sem ela, os lembretes não tocam.")
                            Section {
                                Promise(0, Icons.BellFill, "Marcar, adiar ou iniciar o timer direto na notificação")
                                Promise(1, Icons.Timer, "Timer e próximo bloco sempre à vista")
                                Promise(2, Icons.Lock, "Dados guardados só neste ${host.device}")
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.widthIn(max = 560.dp).padding(16.dp, 12.dp), Arrangement.spacedBy(12.dp)) {
            if (step > 0) RoundButton(Icons.Back, "Voltar") { step-- }
            MainButton(if (step < 2) "Continuar" else "Começar", Modifier.weight(1f), onClick = ::next)
        }
    }
}

@Composable
private fun Title(title: String, text: String) = Column(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(6.dp)) {
    Text(title, style = type.headlineLarge)
    Text(text, style = type.bodyLarge, color = colors.onSurfaceVariant)
}

@Composable
private fun Promise(index: Int, icon: ImageVector, text: String) = Cell(index, 3) {
    Icon(icon, null, tint = colors.primary)
    Text(text, style = type.bodyLarge)
}
