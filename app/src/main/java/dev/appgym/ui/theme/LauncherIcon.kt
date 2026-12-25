package dev.appgym.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import dev.appgym.data.repo.AppAccent

/** El icono del lanzador sigue al color elegido mediante un `activity-alias` por color. */
object LauncherIcon {
    private val aliases = AppAccent.entries.map { it.alias }.distinct()

    private fun component(context: Context, alias: String) =
        ComponentName(context.packageName, "dev.appgym.$alias")

    /** Activa el alias nuevo antes de desactivar los demás para no perder el acceso directo. */
    fun sync(context: Context, accent: AppAccent) {
        val target = accent.alias
        set(context, target, enabled = true)
        aliases.filter { it != target }.forEach { set(context, it, enabled = false) }
    }

    private fun isEnabled(context: Context, alias: String): Boolean =
        when (context.packageManager.getComponentEnabledSetting(component(context, alias))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> alias == AppAccent.YELLOW.alias
            else -> false
        }

    private fun set(context: Context, alias: String, enabled: Boolean) {
        if (isEnabled(context, alias) == enabled) return
        context.packageManager.setComponentEnabledSetting(
            component(context, alias),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }
}
