package app.pessoal.rotina

import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.notification.Condition
import android.service.notification.ZenPolicy
import androidx.annotation.RequiresApi
import app.pessoal.rotina.core.AppData
import app.pessoal.rotina.core.Category
import app.pessoal.rotina.core.QuietRule
import app.pessoal.rotina.core.QuietRule.People
import app.pessoal.rotina.core.allActivities
import app.pessoal.rotina.core.quietNow
import app.pessoal.rotina.ui.QuietControl
import java.time.Instant

/**
 * Uma regra de Não Perturbe por atividade. O sistema soma as nossas às da pessoa, então
 * desligar a do Prumo nunca desliga um Não Perturbe que ela mesma ligou.
 */
class Quiet(private val app: PrumoApplication) : QuietControl {
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val prefs = app.getSharedPreferences("silencio", Context.MODE_PRIVATE)
    private var channelsPass = false

    override val allowed: Boolean get() = manager.isNotificationPolicyAccessGranted
    override val picksPeople = true
    override fun openSystem() = ask()

    override fun ask() {
        val flag = Intent.FLAG_ACTIVITY_NEW_TASK
        // A tela só do Prumo não existe em todo aparelho; a lista de apps, sim.
        try { app.startActivity(Intent("android.settings.NOTIFICATION_POLICY_ACCESS_DETAIL_SETTINGS", Uri.parse("package:${app.packageName}")).addFlags(flag)) }
        catch (_: Exception) {
            try { app.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(flag)) } catch (_: ActivityNotFoundException) {}
        }
    }

    fun sync(data: AppData, now: Instant) {
        if (Build.VERSION.SDK_INT < 29 || !allowed) return
        // Os avisos da rotina passam pelo silêncio que o próprio Prumo ligou.
        if (!channelsPass) { app.notifier.createChannels(); channelsPass = true }
        val chosen = data.allActivities.filter { it.id in data.quiet }.associateBy { it.id }
        prefs.all.keys.filter { it !in chosen }.forEach { id ->
            prefs.getString(id, null)?.let { manager.removeAutomaticZenRule(it.substringBefore('|')) }
            prefs.edit().remove(id).apply()
        }
        val active = data.quietNow(now)?.activity?.id
        chosen.forEach { (id, activity) ->
            val rule = ruleFor(activity, data.quiet.getValue(id)) ?: return@forEach
            manager.setAutomaticZenRuleState(rule, Condition(uri(id), "", if (id == active) Condition.STATE_TRUE else Condition.STATE_FALSE))
        }
    }

    /** Cria ou atualiza só quando muda aqui: o que a pessoa ajustar nas telas do sistema fica como ela deixou. */
    @RequiresApi(29)
    private fun ruleFor(a: Category, rule: QuietRule): String? {
        val definition = "${a.label}|$rule"
        val saved = prefs.getString(a.id, null)
        val known = saved?.substringBefore('|')?.takeIf { manager.getAutomaticZenRule(it) != null }
        if (known != null && saved.substringAfter('|') == definition) return known
        val id = if (known != null) { manager.updateAutomaticZenRule(known, build(a, rule)); known } else manager.addAutomaticZenRule(build(a, rule))
        prefs.edit().putString(a.id, "$id|$definition").apply()
        return id
    }

    @RequiresApi(29)
    private fun build(a: Category, rule: QuietRule): AutomaticZenRule {
        val policy = ZenPolicy.Builder().allowAlarms(true).allowMedia(true).allowReminders(false).allowEvents(false)
            .allowCalls(rule.calls.audience).allowMessages(rule.messages.audience).allowRepeatCallers(rule.repeatCallers)
            .apply { if (Build.VERSION.SDK_INT >= 30) allowConversations(ZenPolicy.CONVERSATION_SENDERS_NONE) }.build()
        val name = "Prumo: ${a.label}"
        val screen = ComponentName(app, MainActivity::class.java)
        if (Build.VERSION.SDK_INT < 35) return AutomaticZenRule(name, null, screen, uri(a.id), policy, NotificationManager.INTERRUPTION_FILTER_PRIORITY, true)
        return AutomaticZenRule.Builder(name, uri(a.id)).setConfigurationActivity(screen).setZenPolicy(policy)
            .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY).setIconResId(R.drawable.ic_prumo)
            .setTriggerDescription("Enquanto o timer de ${a.label} corre").setManualInvocationAllowed(false).build()
    }

    @get:RequiresApi(29)
    private val People.audience get() = when (this) {
        People.NONE -> ZenPolicy.PEOPLE_TYPE_NONE
        People.STARRED -> ZenPolicy.PEOPLE_TYPE_STARRED
        People.CONTACTS -> ZenPolicy.PEOPLE_TYPE_CONTACTS
        People.ANYONE -> ZenPolicy.PEOPLE_TYPE_ANYONE
    }

    private fun uri(id: String): Uri = Uri.Builder().scheme("condition").authority(app.packageName).appendPath(id).build()
}
