package com.example.data

import android.util.Log
import com.example.ui.theme.AppPrefs
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MwalimuMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        val uid = Firebase.auth.currentUser?.uid ?: return
        if (!AppPrefs.loadNotificationsEnabled(applicationContext)) return
        serviceScope.launch {
            runCatching {
                ChatRepository(applicationContext).registerFcmToken(token)
            }.onFailure { err ->
                Log.w(TAG, "Unable to sync refreshed FCM token for $uid: ${err.message}")
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        if (!AppPrefs.loadNotificationsEnabled(applicationContext)) return
        val data = message.data
        val conversationId = data["conversationId"] ?: data["conversation_id"] ?: return
        val title = message.notification?.title?.takeIf { it.isNotBlank() }
            ?: data["title"]?.takeIf { it.isNotBlank() }
            ?: "Mwalimu Q&A Zanzibar"
        val body = message.notification?.body?.takeIf { it.isNotBlank() }
            ?: data["body"]?.takeIf { it.isNotBlank() }
            ?: "New message"
        NotificationHelper.showMessageNotification(
            context = applicationContext,
            conversationId = conversationId,
            title = title,
            body = body
        )
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "MwalimuFCM"
    }
}
