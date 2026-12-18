package com.danilkinkin.buckwheat.sms

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import com.danilkinkin.buckwheat.MainActivity
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.util.numberFormat
import com.danilkinkin.buckwheat.widget.extend.ExtendWidgetReceiver
import com.danilkinkin.buckwheat.widget.minimal.MinimalWidgetReceiver
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

const val SMS_CHANNEL = "sms_expenses"

fun Context.canNotifySmsExpense(): Boolean {
    val manager = getSystemService(NotificationManager::class.java)
    return manager.areNotificationsEnabled() &&
        manager.getNotificationChannel(SMS_CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
}

@AndroidEntryPoint
class SmsNotificationListener : NotificationListenerService() {
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var spends: SpendsRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName || sbn.user != android.os.Process.myUserHandle()) return
        if (sbn.isOngoing || sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        scope.launch {
            try {
                val config = settings.smsSettings.first()
                if (config.enabledSince == null || sbn.postTime < config.enabledSince) return@launch
                if (sbn.packageName != Telephony.Sms.getDefaultSmsPackage(this@SmsNotificationListener)) return@launch

                val message = sbn.notification.latestSms(sbn.postTime) ?: return@launch
                val expense = config.match(message) ?: return@launch
                val fingerprint = message.fingerprint()
                if (!spends.addSmsExpense(expense, fingerprint)) return@launch

                notifyExpense(expense, fingerprint)
                ExtendWidgetReceiver.requestUpdateData(applicationContext)
                MinimalWidgetReceiver.requestUpdateData(applicationContext)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // Notification extras and exception messages can contain private SMS text.
                Log.w("SmsNotificationListener", "Could not process notification (${error.javaClass.simpleName})")
            }
        }
    }

    private suspend fun notifyExpense(expense: SmsExpense, fingerprint: String) {
        if (!canNotifySmsExpense()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(SMS_CHANNEL, getString(R.string.sms_alerts), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val amount = numberFormat(this, expense.amount, spends.getCurrency().first()).trim()
        val notification = Notification.Builder(this, SMS_CHANNEL)
            .setSmallIcon(R.drawable.ic_balance_wallet)
            .setContentTitle(getString(R.string.sms_success))
            .setContentText(amount)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        manager.notify(fingerprint, 1, notification)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

internal fun Notification.latestSms(postTime: Long): SmsMessage? {
    val timestamp = `when`.takeIf { it > 0 } ?: postTime
    if (extras.containsKey(Notification.EXTRA_MESSAGES)) {
        // Conversation updates repeat older texts and may include the user's own reply.
        val latest = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(this)
            ?.messages?.lastOrNull() ?: return null
        val sender = latest.person ?: return null
        val text = latest.text?.toString()?.takeUnless { it.isBlank() } ?: return null
        return SmsMessage(text, latest.timestamp.takeIf { it > 0 } ?: timestamp, sender.name.toString())
    }

    val body = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.takeIf { it.isNotBlank() }
        ?: extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.lastOrNull()
        ?: extras.getCharSequence(Notification.EXTRA_TEXT)
        ?: return null
    val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
    return SmsMessage(body.toString(), timestamp, sender)
}
