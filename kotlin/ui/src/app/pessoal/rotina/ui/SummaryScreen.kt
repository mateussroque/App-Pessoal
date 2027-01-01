@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package app.pessoal.rotina.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.pessoal.rotina.core.APP_NAME
import app.pessoal.rotina.core.durationText
import app.pessoal.rotina.core.hhmm
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.DayClock
import app.pessoal.rotina.core.SyncFile
import app.pessoal.rotina.core.GOOD_DAY
import app.pessoal.rotina.core.Settings
import app.pessoal.rotina.core.litros
import app.pessoal.rotina.core.log
import app.pessoal.rotina.core.goalOptions
import app.pessoal.rotina.core.goalText
import app.pessoal.rotina.core.setGoal
import app.pessoal.rotina.core.weekMinutes
import app.pessoal.rotina.core.score
import app.pessoal.rotina.core.streak
import app.pessoal.rotina.core.toJson
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
fun SummaryScreen(inner: PaddingValues) {
    val store = LocalStore.current
    val router = LocalRouter.current
    val host = LocalHost.current
    val left = store.data.settings.leftHanded
    Page("Resumo", inner) {
        Week()
        Section { NavCell(Icons.Rhythm, "Ver as últimas 4 semanas", null, 0, 1) { router.sheet = Sheet.Settings(SettingsPage.MONTH) } }
        Section("Foco nesta semana", footer = "Toque em uma atividade para escolher um objetivo. A semana vai de segunda a domingo.") {
            val now = store.time()
            // As de fábrica sempre; as criadas, quando já têm tempo ou objetivo.
            val shown = listOf(Category.ESTUDO, Category.TREINO, Category.TRABALHO) +
                store.data.activities.filter { it.id in store.data.goals || store.data.weekMinutes(it, now, store.clock) > 0 }
            shown.forEachIndexed { i, c -> GoalCell(c, store.data.weekMinutes(c, now, store.clock), i, shown.size) }
        }
        var activities by remember { mutableStateOf(false) }
        if (activities) ActivitiesDialog(null, onDismiss = { activities = false })
        Section("Ajustes") {
            val rows = 7 + (if (host.quiet != null) 1 else 0) + (if (host.sync != null) 1 else 0)
            @Composable fun link(i: Int, icon: ImageVector, text: String, open: () -> Unit) = NavCell(icon, text, null, i, rows, open)
            link(0, Icons.Tasks, "Rever minha rotina") { router.reviewing = true }
            link(1, Icons.Drop, "Horários e água") { router.sheet = Sheet.Settings(SettingsPage.HOURS) }
            link(2, Icons.activity("estrela"), "Minhas atividades") { activities = true }
            link(3, Icons.Bell, "Avisos") { router.sheet = Sheet.Settings(SettingsPage.ALERTS) }
            if (host.quiet != null) link(4, Icons.Quiet, "Foco por atividade") { router.sheet = Sheet.Settings(SettingsPage.QUIET) }
            val end = rows - if (host.sync != null) 1 else 0
            link(end - 3, Icons.Settings, integrationsTitle(host)) { router.sheet = Sheet.Settings(SettingsPage.INTEGRATIONS) }
            if (host.sync != null) link(rows - 3, Icons.Sync, "Sincronizar aparelhos") { router.sheet = Sheet.Settings(SettingsPage.SYNC) }
            link(rows - 2, Icons.Backup, "Backup") { router.sheet = Sheet.Settings(SettingsPage.BACKUP) }
            Cell(rows - 1, rows, onClick = { store.set { copy(leftHanded = !leftHanded) } }, clickLabel = "Trocar") {
                Icon(Icons.Hand, null, tint = colors.primary)
                Text("Mão que uso", Modifier.weight(1f), style = type.bodyLarge)
                Text(if (left) "Esquerda" else "Direita", style = type.titleMedium, color = colors.primary)
                Icon(Icons.Swap, null, tint = colors.primary)
            }
        }
        Section { NavCell(Icons.News, "Novidades", null, 0, 1) { router.sheet = Sheet.Settings(SettingsPage.NEWS) } }
    }
}

@Composable
private fun GoalCell(c: Category, minutes: Int, index: Int, count: Int) {
    val store = LocalStore.current
    val goal = store.data.goals[c.id] ?: 0
    var choosing by remember { mutableStateOf(false) }
    Cell(index, count, onClick = { choosing = true }, clickLabel = "Escolher um objetivo") {
        CategoryIcon(c)
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(c.label, Modifier.weight(1f), style = type.titleMedium)
                if (goal in 1..minutes) Icon(Icons.CheckCircle, "Objetivo cumprido", Modifier.size(20.dp), tint = accents.good)
                Text(goalText(minutes, goal), style = type.bodyLarge.tabular(), color = colors.onSurfaceVariant)
            }
            if (goal > 0) ProgressLine(minutes.toFloat() / goal, accents.of(c))
        }
    }
    if (choosing) OptionsDialog("${c.label}: objetivo por semana", null,
        (goalOptions + goal).filter { it > 0 }.distinct().sorted().map { m -> durationText(m) to { store.apply { _, _ -> setGoal(m, c) } } } +
            if (goal > 0) listOf("Sem objetivo" to { store.apply { _, _ -> setGoal(0, c) } }) else emptyList()) { choosing = false }
}

@Composable
private fun Week() {
    val store = LocalStore.current
    val data = store.data
    val days = (6 downTo 0).map { store.clock.adding(-it, store.today) }
    val good = days.count { (data.score(it) ?: 0.0) >= GOOD_DAY }
    val streak = data.streak(Instant.now(), store.clock)
    val first = good == 0 && days.count { data.score(it) != null } < 2
    Section(footer = "Um dia é bom quando você cumpre 70% dos blocos e da água. Folga não quebra a sequência.") {
        Column(Modifier.fillMaxWidth().background(accents.card, segment(0, 1)).padding(20.dp), Arrangement.spacedBy(18.dp)) {
            Column {
                Text(if (first) "Dia 1" else if (good == 1) "1 dia bom" else "$good dias bons", style = type.displaySmall)
                Text(if (first) "Sua semana começa hoje" else if (streak > 1) "$streak seguidos" else "nos últimos 7 dias", style = type.bodyLarge, color = colors.onSurfaceVariant)
            }
            Row {
                days.forEach { day ->
                    val score = data.score(day)
                    val isGood = (score ?: 0.0) >= GOOD_DAY
                    val off = data.log(day).off
                    val name = shortWeekday(store.clock.weekday(day))
                    val text = "$name: ${score?.let { "${(it * 100).toInt()} por cento" } ?: if (off) "folga" else "sem registro"}"
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).pastDay(day, score != null && day != store.today, text), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                        Box(Modifier.size(36.dp), Alignment.Center) {
                            Ring(score?.toFloat() ?: 0f, if (isGood) accents.good else colors.primary, Modifier.size(36.dp), 5.dp)
                            if (off) Icon(Icons.NightFill, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                            if (isGood) Icon(Icons.Check, null, Modifier.size(18.dp), tint = accents.good)
                        }
                        Text(name, style = type.labelMedium, color = if (day == store.today) colors.primary else colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private fun Store.set(change: Settings.() -> Settings) = apply { _, _ -> copy(settings = settings.change()) }

private fun integrationsTitle(host: Host) = when {
    host.shortcuts.isNotEmpty() -> "No computador"
    host.calendar != null -> "Notificação fixa e agenda"
    else -> "Notificação fixa"
}

@Composable
fun SettingsSheet(page: SettingsPage) {
    val store = LocalStore.current
    val host = LocalHost.current
    val router = LocalRouter.current
    val scope = rememberCoroutineScope()
    val s = store.data.settings
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        when (page) {
            SettingsPage.HOURS -> {
                SheetTitle("Horários e água")
                Section("Meu dia") {
                    TimeCell("Acordo", s.wakeMinute, 0, 2) { store.set { copy(wakeMinute = maxOf(DayClock.CUTOFF_MINUTE, it)) } }
                    TimeCell("Durmo", s.sleepMinute, 1, 2) { store.set { copy(sleepMinute = it) } }
                }
                Section("Água") {
                    GoalCell(s.waterGoalMl, 0, 2) { store.set { copy(waterGoalMl = it) } }
                    CupCell(s.cupMl, 1, 2) { store.set { copy(cupMl = it) } }
                }
            }
            SettingsPage.ALERTS -> {
                SheetTitle("Avisos")
                Section {
                    SwitchCell("Blocos da rotina", s.blockReminders, 0, 3) { store.set { copy(blockReminders = it) } }
                    SwitchCell("Perguntar se fiz, ao terminar", s.followUps, 1, 3) { store.set { copy(followUps = it) } }
                    SwitchCell("Resumo de manhã e à noite", s.dailySummaries, 2, 3) { store.set { copy(dailySummaries = it) } }
                }
                Section(footer = "Conta a partir do último copo e para quando você bate a meta.") {
                    val rows = if (s.waterReminders) 2 else 1
                    SwitchCell("Água", s.waterReminders, 0, rows) { store.set { copy(waterReminders = it) } }
                    if (s.waterReminders) PickCell("Depois de", listOf(45, 60, 90, 120, 180), s.waterEveryMinutes, { "$it min" }, 1, 2) {
                        store.set { copy(waterEveryMinutes = it) }
                    }
                }
            }
            SettingsPage.QUIET -> {
                SheetTitle("Foco por atividade")
                host.quiet?.let { QuietSettings(it) }
            }
            SettingsPage.INTEGRATIONS -> {
                SheetTitle(integrationsTitle(host))
                host.startup?.let { startup ->
                    Section(footer = "Fica recolhido ao lado do relógio. Os avisos só chegam com o $APP_NAME aberto.") {
                        SwitchCell("Abrir com o Windows", startup.on) { startup.turn(it) }
                    }
                }
                host.mini?.let { mini ->
                    Section(footer = "Com o $APP_NAME fechado ou minimizado, o timer fica numa janelinha por cima dos outros programas. Arraste para onde quiser.") {
                        SwitchCell("Timer sempre à vista", mini.on) { mini.turn(it) }
                    }
                }
                host.anywhere?.let { key ->
                    Section(footer = "Ctrl + Alt + P abre o $APP_NAME em uma tarefa nova, esteja você onde estiver.") {
                        SwitchCell("Nova tarefa de qualquer programa", key.on) {
                            key.turn(it)
                            if (it && !key.on) router.say("Outro programa já usa Ctrl + Alt + P.")
                        }
                    }
                }
                if (host.shortcuts.isNotEmpty()) Section("Atalhos do teclado") {
                    host.shortcuts.forEachIndexed { i, (keys, what) ->
                        Cell(i, host.shortcuts.size) {
                            Text(what, Modifier.weight(1f), style = type.bodyLarge)
                            Text(keys, style = type.titleMedium, color = colors.primary)
                        }
                    }
                } else Section(footer = "Mostra o bloco atual ou o próximo, sem som. O timer aparece mesmo com isto desligado.") {
                    SwitchCell("Rotina sempre à vista", s.islandDay) { store.set { copy(islandDay = it) } }
                }
                host.calendar?.let { calendar ->
                    Section(footer = "Seus compromissos aparecem em Hoje. O app só lê, nunca altera.") {
                        SwitchCell("Agenda do ${host.device}", s.calendarEnabled) { on ->
                            scope.launch {
                                val ok = on && calendar.allow()
                                store.set { copy(calendarEnabled = ok) }
                                if (on && !ok) router.say("Permita o acesso à agenda nos ajustes do ${host.device}.")
                            }
                        }
                    }
                }
            }
            SettingsPage.MONTH -> {
                SheetTitle("Últimas 4 semanas")
                MonthPage()
            }
            SettingsPage.NEWS -> Unit // tem botão fixo: App.kt
            SettingsPage.SYNC -> {
                SheetTitle("Sincronizar aparelhos")
                host.sync?.let { SyncSettings(it) }
            }
            SettingsPage.BACKUP -> {
                SheetTitle("Backup")
                Section(footer = "${if (host.sync?.isOn == true) "" else "Seus dados ficam só neste ${host.device}. "}Apagar o app apaga tudo; guarde um backup de vez em quando. O arquivo também abre no Prumo do iPhone.") {
                    Cell(0, 2, onClick = { host.saveBackup(store, router) }) { Icon(Icons.Upload, null, tint = colors.primary); Text("Salvar backup", style = type.bodyLarge) }
                    Cell(1, 2, onClick = { host.openBackup(router) }) { Icon(Icons.Download, null, tint = colors.primary); Text("Restaurar backup", style = type.bodyLarge) }
                }
                val copies = remember { store.copies() }
                if (copies.isNotEmpty()) Section("Voltar para como estava", footer = "O app guarda sozinho como cada dia terminou, nos últimos 7 dias de uso.") {
                    copies.forEachIndexed { i, day ->
                        Cell(i, copies.size, onClick = { router.backup = store.copy(day) }) { Icon(Icons.Undo, null, tint = colors.primary); Text(LocalDate.parse(day).text("EEEE, d 'de' MMMM"), style = type.bodyLarge) }
                    }
                }
            }
        }
    }
}

/** Uma pasta da própria pessoa faz a ponte: cada aparelho escreve o seu arquivo e lê os dos outros. */
@Composable
private fun SyncSettings(sync: Sync) {
    val host = LocalHost.current
    val store = LocalStore.current
    val scope = rememberCoroutineScope()
    var choice by remember { mutableStateOf<Pair<String, List<SyncFile>>?>(null) }
    fun chosen(folder: String) {
        scope.launch {
            val found = sync.look(folder) ?: return@launch
            // Só pergunta quando há duas rotinas para escolher.
            if (store.data.onboarded && found.any { it.data.onboarded }) choice = folder to found else sync.start(folder, found, keep = false)
        }
    }
    if (!sync.isOn) {
        Section("Onde", "Escolha a mesma pasta em todos os aparelhos, no iCloud Drive, OneDrive ou outra nuvem sua. O Prumo cria nela uma pasta \u201cPrumo\u201d. Não há servidor nem conta do Prumo: os arquivos ficam na sua nuvem.${host.folderTip?.let { "\n\n$it" }.orEmpty()}") {
            val places = host.cloudFolders
            places.forEachIndexed { i, (name, path) -> NavCell(Icons.Cloud, "Usar o $name", null, i, places.size + 1) { chosen(path) } }
            NavCell(Icons.Folder, if (places.isEmpty()) "Escolher a pasta" else "Outra pasta", null, places.size, places.size + 1) { host.pickFolder(::chosen) }
        }
    } else {
        Section {
            Cell(0, 2) {
                Icon(if (sync.problem == null) Icons.Sync else Icons.Cloud, null, tint = if (sync.problem == null) colors.primary else colors.error)
                Texts(if (sync.problem != null) "Sem sincronizar agora" else sync.last?.let { "Em dia às ${hhmm(store.clock.minute(it))}" } ?: "Sincronizando",
                    if (sync.others.isEmpty()) "Nenhum outro aparelho por enquanto" else "Com ${sync.others.joinToString(", ")}")
            }
            Cell(1, 2, onClick = { scope.launch { sync.stop() } }) { Text("Parar de sincronizar", style = type.bodyLarge, color = colors.error) }
        }
        Text("As mudanças levam o tempo da sua nuvem, em geral menos de um minuto. O timer em andamento e os avisos continuam sendo de cada aparelho.",
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = type.bodySmall, color = colors.onSurfaceVariant)
    }
    sync.problem?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = type.bodyMedium, color = colors.error) }
    choice?.let { (folder, found) ->
        fun join(keep: Boolean) { scope.launch { sync.start(folder, found, keep) } }
        OptionsDialog("Já existe uma rotina nessa pasta", "Ela veio de ${found.map { it.name }.distinct().joinToString(", ")}. O que fazer com a deste ${host.device}?", listOf(
            "Usar a da pasta" to { join(false) },
            "Juntar as duas" to { join(true) },
        )) { choice = null }
    }
}

@Composable
fun SheetTitle(text: String) = Text(text, Modifier.padding(start = 4.dp), style = type.headlineMedium)

/** Arquivo escolhido: confirma antes de substituir os dados. */
@Composable
fun RestoreDialog() {
    val store = LocalStore.current
    val router = LocalRouter.current
    var failed by remember { mutableStateOf(false) }
    val json = router.backup
    if (json != null) {
        if (json.isBlank()) { SideEffect { router.backup = null; failed = true } }
        else OptionsDialog("Substituir tudo pelo backup?", "O que está no app agora será trocado. Dá para desfazer em seguida.", listOf("Substituir" to {
            val before = store.data
            if (store.restore(json)) router.say("Backup restaurado.") { store.apply { _, _ -> before } } else failed = true
        }), destructive = true) { router.backup = null }
    }
    if (failed) OptionsDialog("Não consegui abrir esse backup", "Escolha o arquivo prumo-backup.json salvo pelo app.", emptyList()) { failed = false }
}
