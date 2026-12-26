package dev.appgym.data.repo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.appgym.app
import kotlinx.coroutines.launch

/** Resultado de [UpdateInstaller] y, ya con la versión nueva en marcha, el aviso de que se ha actualizado. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.app
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return app.updates.installer.onResult(intent)
        val pending = goAsync()
        app.scope.launch {
            try {
                app.updates.pending() // Borra el APK que se acaba de instalar.
                app.updateNotice.show()
            } finally {
                pending.finish()
            }
        }
    }
}
