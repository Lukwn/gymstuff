package dev.appgym.data.repo

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

/** Permiso para usar Drive. El token no se guarda ni se escribe en el log. */
interface DriveAuth {
    suspend fun authorize(): DriveGrant
    fun result(data: Intent?): DriveGrant
    suspend fun forget(token: String)
}

sealed interface DriveGrant {
    data class Token(val value: String) : DriveGrant {
        override fun toString() = "Token"
    }

    /** Hay que enseñar la pantalla de Google. */
    data class NeedsUser(val intent: IntentSender) : DriveGrant
}

/** Solo los ficheros que crea la propia app. */
private const val SCOPE = "https://www.googleapis.com/auth/drive.file"

class GoogleDriveAuth(context: Context) : DriveAuth {
    private val client = Identity.getAuthorizationClient(context)

    override suspend fun authorize(): DriveGrant = try {
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()
        grant(client.authorize(request).await())
    } catch (e: ApiException) {
        throw failure(e)
    }

    override fun result(data: Intent?): DriveGrant {
        if (data == null) throw DriveException(DriveError.CANCELED)
        return try {
            grant(client.getAuthorizationResultFromIntent(data))
        } catch (e: ApiException) {
            throw failure(e)
        }
    }

    override suspend fun forget(token: String) {
        try {
            client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
        } catch (e: ApiException) {
            throw failure(e)
        }
    }

    private fun grant(result: AuthorizationResult): DriveGrant {
        if (result.hasResolution()) return DriveGrant.NeedsUser(result.pendingIntent!!.intentSender)
        // El usuario puede desmarcar el permiso en la pantalla de Google.
        if (SCOPE !in result.grantedScopes) throw DriveException(DriveError.PERMISSION)
        return DriveGrant.Token(result.accessToken ?: throw DriveException(DriveError.OTHER))
    }

    private fun failure(e: ApiException): DriveException {
        val error = when {
            e.statusCode == CommonStatusCodes.NETWORK_ERROR || e.statusCode == CommonStatusCodes.TIMEOUT -> DriveError.OFFLINE
            e.statusCode == CommonStatusCodes.DEVELOPER_ERROR || "UNREGISTERED_ON_API_CONSOLE" in e.message.orEmpty() ->
                DriveError.UNREGISTERED
            e.statusCode == CommonStatusCodes.API_NOT_CONNECTED || e.statusCode == ConnectionResult.SERVICE_MISSING ||
                e.statusCode == ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED ||
                e.statusCode == ConnectionResult.SERVICE_DISABLED -> DriveError.NO_PLAY_SERVICES
            e.statusCode == CommonStatusCodes.CANCELED -> DriveError.CANCELED
            else -> DriveError.OTHER
        }
        return DriveException(error, e)
    }
}
