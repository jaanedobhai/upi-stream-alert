package com.upialert.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class UPINotificationListenerService : NotificationListenerService() {

    companion object {
        private const val TAG = "UPINotificationService"
        const val ACTION_NEW_DONATION = "com.upialert.app.ACTION_NEW_DONATION"
        const val ACTION_DIAGNOSTIC_UPDATE = "com.upialert.app.ACTION_DIAGNOSTIC_UPDATE"
        const val EXTRA_USERNAME = "extra_username"
        const val EXTRA_AMOUNT = "extra_amount"
        const val EXTRA_APP = "extra_app"
        const val EXTRA_STATUS = "extra_status"
        const val EXTRA_RAW_LOG = "extra_raw_log"

        private const val CHANNEL_ID = "upi_listener_fg_channel"
        private const val NOTIFICATION_ID = 1001

        private val recentPayments = mutableMapOf<String, Long>()

        @Volatile
        var isListenerConnected: Boolean = false
    }

    private val serviceScope = CoroutineScope(Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        startForegroundSafely()
        Log.d(TAG, "UPINotificationListenerService Created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafely()
        return START_STICKY
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isListenerConnected = true
        startForegroundSafely()
        saveDiagnostic("OS Listener Bound ✅", "Ready to receive BHIM & UPI notifications.")
        Log.d(TAG, "onListenerConnected: OS successfully bound listener")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isListenerConnected = false
        saveDiagnostic("Listener Disconnected ⚠️", "Requesting OS rebind...")
        Log.w(TAG, "onListenerDisconnected: requesting rebind")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                requestRebind(ComponentName(this, UPINotificationListenerService::class.java))
            } catch (e: Exception) {
                Log.e(TAG, "requestRebind failed", e)
            }
        }
    }

    private fun startForegroundSafely() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "UPI Alert Service Active",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps UPI Alert listener active in the background for live streaming"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("UPI StreamAlert is Active")
            .setContentText("Listening for live UPI payment notifications...")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()

        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        } catch (e: Exception) {
            Log.e(TAG, "Foreground start exception: ", e)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val packageName = sbn.packageName ?: return
        if (packageName == applicationContext.packageName) return

        val notification = sbn.notification ?: return
        val extras = notification.extras ?: Bundle.EMPTY

        val title = extras.getCharSequence("android.title")?.toString() ?: ""
        val bigTitle = extras.getCharSequence("android.title.big")?.toString() ?: ""
        val text = extras.getCharSequence("android.text")?.toString() ?: ""
        val bigText = extras.getCharSequence("android.bigText")?.toString() ?: ""
        val subText = extras.getCharSequence("android.subText")?.toString() ?: ""
        val infoText = extras.getCharSequence("android.infoText")?.toString() ?: ""
        val summaryText = extras.getCharSequence("android.summaryText")?.toString() ?: ""
        val tickerText = notification.tickerText?.toString() ?: ""

        val textLinesList = mutableListOf<String>()
        try {
            val lines = extras.getCharSequenceArray("android.textLines")
            if (lines != null) {
                for (line in lines) {
                    val str = line?.toString()?.trim()
                    if (!str.isNullOrEmpty()) textLinesList.add(str)
                }
            }
        } catch (_: Exception) {}

        val messagingTexts = mutableListOf<String>()
        try {
            @Suppress("DEPRECATION")
            val messages = extras.getParcelableArray("android.messages")
            if (messages != null) {
                for (msg in messages) {
                    if (msg is Bundle) {
                        val msgText = msg.getCharSequence("text")?.toString()?.trim()
                        if (!msgText.isNullOrEmpty()) messagingTexts.add(msgText)
                    }
                }
            }
        } catch (_: Exception) {}

        val allParts = (listOf(title, bigTitle, text, bigText, subText, infoText, summaryText, tickerText) +
            textLinesList + messagingTexts)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val fullContent = allParts.joinToString(" ")
        val lowerPkg = packageName.lowercase(Locale.ROOT)
        val lowerContent = fullContent.lowercase(Locale.ROOT)
        val isUpiOrBankPkg = lowerPkg.contains("npci") || lowerPkg.contains("bhim") ||
            lowerPkg.contains("paisa") || lowerPkg.contains("gpay") ||
            lowerPkg.contains("phonepe") || lowerPkg.contains("paytm") ||
            lowerPkg.contains("cred") || lowerPkg.contains("upi") ||
            lowerPkg.contains("amazon") || lowerPkg.contains("sms") ||
            lowerPkg.contains("mms") || lowerPkg.contains("messaging") ||
            lowerPkg.contains("bank")

        // Detect Android 15/16 Sensitive Notification Redaction
        val isRedacted = lowerContent.contains("sensitive notification content hidden") ||
            lowerContent.contains("sensitive content hidden") ||
            lowerContent.contains("notification content hidden") ||
            (isUpiOrBankPkg && fullContent.isBlank())

        if (isRedacted) {
            saveDiagnostic(
                "Android 16 Privacy Redacted ⚠️",
                "Pkg: $packageName — OS hid notification text. Enable 'Allow restricted settings' & disable Sensitive Notification hiding."
            )
            Log.w(TAG, "Redacted notification from $packageName: $fullContent")
            return
        }

        if (fullContent.isBlank()) return

        Log.d(TAG, "Intercepted [$packageName]: $fullContent")

        val parseResult = UPIParser.parseNotification(packageName, title.ifBlank { bigTitle }, fullContent)
        if (parseResult != null && parseResult.amount > 0) {
            val appDisplayName = getAppDisplayName(packageName)
            val dedupeKey = "${parseResult.username.lowercase(Locale.ROOT)}_${parseResult.amount.toInt()}"
            val currentTime = System.currentTimeMillis()

            // Deduplication (10 seconds)
            val lastSeen = recentPayments[dedupeKey] ?: 0L
            if (currentTime - lastSeen < 10000) {
                Log.d(TAG, "Duplicate donation ignored: $dedupeKey")
                return
            }
            recentPayments[dedupeKey] = currentTime

            val donation = DonationModel(
                username = parseResult.username,
                amount = parseResult.amount,
                currency = "INR",
                sourceApp = appDisplayName,
                rawText = fullContent
            )

            saveDiagnostic(
                "Parsed $appDisplayName ✅",
                "${donation.username} • ₹${donation.amount.toInt()}"
            )
            Log.d(TAG, "🎉 PARSED UPI DONATION: ${donation.username} donated ₹${donation.amount} via ${donation.sourceApp}")

            // 1. Immediately persist locally
            AlertHistoryManager.addAlert(applicationContext, donation)

            // 2. Send to Cloud Relay asynchronously
            serviceScope.launch {
                val prefs = getSharedPreferences("upi_alert_prefs", Context.MODE_PRIVATE)
                val serverUrl = prefs.getString("server_url", "https://ntfy.sh/upi_alert_jaanedobhai_live")
                    ?: "https://ntfy.sh/upi_alert_jaanedobhai_live"
                val apiToken = prefs.getString("api_token", "upi_stream_secret_123")
                    ?: "upi_stream_secret_123"

                val success = NetworkClient.sendAlert(applicationContext, donation, serverUrl, apiToken)
                donation.status = if (success) "Sent ✅" else "Failed ❌"

                AlertHistoryManager.updateAlertStatus(applicationContext, donation.id, donation.status)

                val intent = Intent(ACTION_NEW_DONATION).apply {
                    putExtra(EXTRA_USERNAME, donation.username)
                    putExtra(EXTRA_AMOUNT, donation.amount)
                    putExtra(EXTRA_APP, donation.sourceApp)
                    putExtra(EXTRA_STATUS, donation.status)
                    setPackage(applicationContext.packageName)
                }
                sendBroadcast(intent)
            }
        } else if (isUpiOrBankPkg) {
            val preview = if (fullContent.length > 90) fullContent.substring(0, 90) + "..." else fullContent
            saveDiagnostic("Ignored [$packageName]", preview)
        }
    }

    private fun saveDiagnostic(status: String, detail: String) {
        try {
            val timeStr = SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(Date())
            getSharedPreferences("upi_alert_prefs", Context.MODE_PRIVATE).edit()
                .putString("diag_status", status)
                .putString("diag_detail", "$timeStr — $detail")
                .apply()

            val intent = Intent(ACTION_DIAGNOSTIC_UPDATE).apply {
                setPackage(applicationContext.packageName)
            }
            sendBroadcast(intent)
        } catch (_: Exception) {}
    }

    private fun getAppDisplayName(pkg: String): String {
        val lower = pkg.lowercase(Locale.ROOT)
        return when {
            lower.contains("npci") || lower.contains("bhim") -> "BHIM UPI"
            lower.contains("paisa") || lower.contains("gpay") -> "Google Pay"
            lower.contains("phonepe") -> "PhonePe"
            lower.contains("paytm") -> "Paytm"
            lower.contains("cred") -> "CRED"
            lower.contains("amazon") -> "Amazon Pay"
            lower.contains("sms") || lower.contains("mms") || lower.contains("messaging") -> "Bank SMS"
            else -> "UPI App"
        }
    }
}
