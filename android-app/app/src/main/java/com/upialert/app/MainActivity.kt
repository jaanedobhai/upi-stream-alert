package com.upialert.app

import android.annotation.SuppressLint
import android.Manifest
import android.app.Dialog
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.animation.PathInterpolator
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.upialert.app.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: DonationAdapter
    private val donationsList = mutableListOf<DonationModel>()
    private var isSettingsExpanded = false
    private val appleEaseOut = PathInterpolator(0.23f, 1f, 0.32f, 1f)

    private val requestPostNotificationsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            if (isNotificationServiceEnabled()) {
                startListenerService()
            }
        }

    private val donationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                UPINotificationListenerService.ACTION_NEW_DONATION -> {
                    val username = intent.getStringExtra(UPINotificationListenerService.EXTRA_USERNAME) ?: "Supporter"
                    val amount = intent.getDoubleExtra(UPINotificationListenerService.EXTRA_AMOUNT, 0.0)
                    val app = intent.getStringExtra(UPINotificationListenerService.EXTRA_APP) ?: "UPI"
                    val status = intent.getStringExtra(UPINotificationListenerService.EXTRA_STATUS) ?: "Sent ✅"

                    val donation = DonationModel(
                        username = username,
                        amount = amount,
                        sourceApp = app,
                        status = status
                    )
                    adapter.addDonation(donation)
                    updateHistoryCount()
                    updateDiagnosticsView()
                }
                UPINotificationListenerService.ACTION_DIAGNOSTIC_UPDATE -> {
                    updateDiagnosticsView()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyEdgeToEdgeInsets()
        setupRecyclerView()
        loadPreferences()
        setupListeners()
        loadHistoryFromStorage()
        requestPostNotificationsIfNeeded()
        if (isNotificationServiceEnabled()) {
            startListenerService()
        }
    }

    private fun applyEdgeToEdgeInsets() {
        val density = resources.displayMetrics.density
        val basePaddingH = (18 * density).toInt()
        val basePaddingTop = (14 * density).toInt()
        val basePaddingBottom = (18 * density).toInt()

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootScroll) { _, insets ->
            val sysBars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            binding.rootScroll.setPadding(
                sysBars.left,
                sysBars.top,
                sysBars.right,
                sysBars.bottom
            )
            binding.rootContent.setPadding(
                basePaddingH,
                basePaddingTop,
                basePaddingH,
                basePaddingBottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(binding.rootScroll)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun applyApplePressFeedback(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    v.animate()
                        .scaleX(0.97f)
                        .scaleY(0.97f)
                        .alpha(0.92f)
                        .setDuration(110L)
                        .setInterpolator(appleEaseOut)
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(160L)
                        .setInterpolator(appleEaseOut)
                        .start()
                }
            }
            false
        }
    }

    private fun requestPostNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestPostNotificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun startListenerService() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                NotificationListenerService.requestRebind(
                    ComponentName(this, UPINotificationListenerService::class.java)
                )
            }
            val serviceIntent = Intent(this, UPINotificationListenerService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
        } catch (e: Exception) {
            // Ignored if system handles binding
        }
    }

    override fun onResume() {
        super.onResume()
        checkNotificationPermission()
        checkBatteryOptimization()
        updateDiagnosticsView()
        val filter = IntentFilter().apply {
            addAction(UPINotificationListenerService.ACTION_NEW_DONATION)
            addAction(UPINotificationListenerService.ACTION_DIAGNOSTIC_UPDATE)
        }
        ContextCompat.registerReceiver(
            this,
            donationReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        loadHistoryFromStorage()
        if (isNotificationServiceEnabled()) {
            startListenerService()
        }
    }

    override fun onPause() {
        super.onPause()
        try {
            unregisterReceiver(donationReceiver)
        } catch (e: Exception) {
            // Ignored
        }
    }

    private fun setupRecyclerView() {
        adapter = DonationAdapter(donationsList)
        binding.rvDonationLogs.layoutManager = LinearLayoutManager(this)
        binding.rvDonationLogs.adapter = adapter
    }

    private fun loadHistoryFromStorage() {
        val savedList = AlertHistoryManager.getHistory(this)
        adapter.setItems(savedList)
        updateHistoryCount()
    }

    private fun updateHistoryCount() {
        val count = adapter.itemCount
        binding.tvHistoryCount.text = "$count"
        if (count == 0) {
            binding.tvEmptyHistory.visibility = View.VISIBLE
            binding.rvDonationLogs.visibility = View.GONE
        } else {
            binding.tvEmptyHistory.visibility = View.GONE
            binding.rvDonationLogs.visibility = View.VISIBLE
        }
    }

    private fun checkNotificationPermission() {
        val isGranted = isNotificationServiceEnabled()
        if (isGranted) {
            binding.cardPermission.visibility = View.GONE
            binding.tvLiveStatus.text = if (UPINotificationListenerService.isListenerConnected) {
                "Listener Active"
            } else {
                "Listener Ready"
            }
            binding.tvLiveStatus.setTextColor(ContextCompat.getColor(this, R.color.primary))
            binding.dotStatus.backgroundTintList = ContextCompat.getColorStateList(this, R.color.primary)
        } else {
            binding.cardPermission.visibility = View.VISIBLE
            binding.tvPermissionStatus.text = "⚠️ Notification Access Required for Live Alerts"
            binding.tvPermissionStatus.setTextColor(ContextCompat.getColor(this, R.color.warning))
            binding.tvLiveStatus.text = "Listener Inactive"
            binding.tvLiveStatus.setTextColor(ContextCompat.getColor(this, R.color.warning))
            binding.dotStatus.backgroundTintList = ContextCompat.getColorStateList(this, R.color.warning)
        }
    }

    private fun checkBatteryOptimization() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val ignoring = pm.isIgnoringBatteryOptimizations(packageName)
            binding.cardBatteryPermission.visibility = if (ignoring) View.GONE else View.VISIBLE
        } else {
            binding.cardBatteryPermission.visibility = View.GONE
        }
    }

    private fun updateDiagnosticsView() {
        val prefs = getSharedPreferences("upi_alert_prefs", Context.MODE_PRIVATE)
        val boundText = if (UPINotificationListenerService.isListenerConnected) "Bound ✅" else "Not Bound ⚠️"
        val diagStatus = prefs.getString("diag_status", "Waiting for UPI notification...")
        val diagDetail = prefs.getString("diag_detail", "Send a BHIM/UPI payment to verify Android 16 delivery.")
        val eventCount = prefs.getInt("diag_event_count", 0)
        val recentPkgs = prefs.getString("diag_recent_pkgs", "") ?: ""
        val pkgInfo = if (recentPkgs.isNotBlank()) " ($recentPkgs)" else ""
        binding.tvDiagStatus.text = "Listener ($boundText): $diagStatus"
        binding.tvDiagDetail.text = "$diagDetail\nEvents received by listener: $eventCount$pkgInfo"
    }

    private fun isNotificationServiceEnabled(): Boolean {
        val pkgName = packageName
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return flat != null && flat.contains(pkgName)
    }

    private fun loadPreferences() {
        val prefs = getSharedPreferences("upi_alert_prefs", Context.MODE_PRIVATE)
        binding.etServerUrl.setText(prefs.getString("server_url", "https://ntfy.sh/upi_alert_jaanedobhai_live"))
        binding.etApiToken.setText(prefs.getString("api_token", "upi_stream_secret_123"))
    }

    private fun toggleSettingsAccordion(expand: Boolean) {
        isSettingsExpanded = expand
        binding.tvSettingsChevron.animate()
            .rotation(if (expand) 180f else 0f)
            .setDuration(200L)
            .setInterpolator(appleEaseOut)
            .start()

        val panel = binding.layoutSettingsExpandable
        panel.animate().cancel()
        if (expand) {
            updateDiagnosticsView()
            panel.alpha = 0f
            panel.scaleX = 0.98f
            panel.scaleY = 0.98f
            panel.translationY = -14f
            panel.visibility = View.VISIBLE
            panel.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(200L)
                .setInterpolator(appleEaseOut)
                .start()
        } else {
            panel.animate()
                .alpha(0f)
                .scaleX(0.98f)
                .scaleY(0.98f)
                .translationY(-8f)
                .setDuration(150L)
                .setInterpolator(appleEaseOut)
                .withEndAction {
                    if (!isSettingsExpanded) {
                        panel.visibility = View.GONE
                    }
                }
                .start()
        }
    }

    private fun setupListeners() {
        applyApplePressFeedback(binding.btnGrantPermission)
        applyApplePressFeedback(binding.btnAllowBattery)
        applyApplePressFeedback(binding.btnQuickTest)
        applyApplePressFeedback(binding.btnCustomTest)
        applyApplePressFeedback(binding.btnSaveConfig)
        applyApplePressFeedback(binding.btnScanActiveNotifs)
        applyApplePressFeedback(binding.headerServerSettings)

        binding.layoutLiveStatus.setOnClickListener {
            if (!isSettingsExpanded) {
                toggleSettingsAccordion(true)
            }
        }

        binding.btnScanActiveNotifs.setOnClickListener {
            try {
                val scanIntent = Intent(this, UPINotificationListenerService::class.java).apply {
                    action = UPINotificationListenerService.ACTION_SCAN_ACTIVE
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(scanIntent)
                } else {
                    startService(scanIntent)
                }
                Toast.makeText(this, "Scanning active notifications...", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Listener not bound yet.", Toast.LENGTH_SHORT).show()
            }
        }

        // Permission Action
        binding.btnGrantPermission.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        // Battery Optimization Guidance (Opens App Info -> Battery without restricted manifest permission)
        binding.btnAllowBattery.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                    Toast.makeText(
                        this,
                        "Open Battery usage → Select Unrestricted",
                        Toast.LENGTH_LONG
                    ).show()
                } catch (e: Exception) {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
        }

        // Collapsible Accordion Toggle
        binding.headerServerSettings.setOnClickListener {
            toggleSettingsAccordion(!isSettingsExpanded)
        }

        // Save Settings Action
        binding.btnSaveConfig.setOnClickListener {
            val url = binding.etServerUrl.text.toString().trim()
            val token = binding.etApiToken.text.toString().trim()

            val prefs = getSharedPreferences("upi_alert_prefs", Context.MODE_PRIVATE)
            prefs.edit()
                .putString("server_url", url)
                .putString("api_token", token)
                .apply()

            Toast.makeText(this, "Settings Saved! ✅", Toast.LENGTH_SHORT).show()
            toggleSettingsAccordion(false)
        }

        // Quick Test Alert (₹100)
        binding.btnQuickTest.setOnClickListener {
            fireTestAlert(username = "Raju Ali Khan", amount = 100.0, sourceApp = "BHIM UPI")
        }

        // Custom Test Alert Modal
        binding.btnCustomTest.setOnClickListener {
            showCustomTestAlertDialog()
        }

        // Clear History Action
        binding.btnClearHistory.setOnClickListener {
            if (adapter.itemCount == 0) return@setOnClickListener

            AlertDialog.Builder(this)
                .setTitle("Clear Alert History")
                .setMessage("Are you sure you want to clear all alert logs from history?")
                .setPositiveButton("Clear") { _, _ ->
                    AlertHistoryManager.clearHistory(this)
                    adapter.clearAll()
                    updateHistoryCount()
                    Toast.makeText(this, "History cleared.", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun showCustomTestAlertDialog() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val contentView = layoutInflater.inflate(R.layout.dialog_custom_test_alert, null)
        dialog.setContentView(contentView)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val dialogWidth = (resources.displayMetrics.widthPixels * 0.92).toInt()
        dialog.window?.setLayout(
            dialogWidth,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        // Centered modal entrance starting from scale 0.95 (never scale(0))
        contentView.alpha = 0f
        contentView.scaleX = 0.95f
        contentView.scaleY = 0.95f

        val etName = dialog.findViewById<TextInputEditText>(R.id.etCustomName)
        val etAmount = dialog.findViewById<TextInputEditText>(R.id.etCustomAmount)
        val btnClose = dialog.findViewById<TextView>(R.id.btnDialogClose)
        val btnSend = dialog.findViewById<MaterialButton>(R.id.btnSendCustomAlert)
        applyApplePressFeedback(btnSend)

        // Amount Chips
        val chip10 = dialog.findViewById<TextView>(R.id.chipAmount10)
        val chip50 = dialog.findViewById<TextView>(R.id.chipAmount50)
        val chip100 = dialog.findViewById<TextView>(R.id.chipAmount100)
        val chip500 = dialog.findViewById<TextView>(R.id.chipAmount500)
        val chip1000 = dialog.findViewById<TextView>(R.id.chipAmount1000)

        fun selectChip(selectedChip: TextView, amount: String) {
            listOf(chip10, chip50, chip100, chip500, chip1000).forEach { chip ->
                chip.setBackgroundResource(R.drawable.bg_pill_chip)
                chip.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
            }
            selectedChip.setBackgroundResource(R.drawable.bg_amount_pill)
            selectedChip.setTextColor(ContextCompat.getColor(this, R.color.primary))
            etAmount.setText(amount)
        }

        chip10.setOnClickListener { selectChip(chip10, "10") }
        chip50.setOnClickListener { selectChip(chip50, "50") }
        chip100.setOnClickListener { selectChip(chip100, "100") }
        chip500.setOnClickListener { selectChip(chip500, "500") }
        chip1000.setOnClickListener { selectChip(chip1000, "1000") }

        // Source App Chips
        val appBhim = dialog.findViewById<TextView>(R.id.chipAppBhim)
        val appGpay = dialog.findViewById<TextView>(R.id.chipAppGpay)
        val appPhonePe = dialog.findViewById<TextView>(R.id.chipAppPhonePe)
        val appPaytm = dialog.findViewById<TextView>(R.id.chipAppPaytm)

        var selectedApp = "BHIM UPI"

        fun selectApp(selectedView: TextView, appName: String) {
            listOf(appBhim, appGpay, appPhonePe, appPaytm).forEach { view ->
                view.setBackgroundResource(R.drawable.bg_pill_chip)
                view.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
            }
            selectedView.setBackgroundResource(R.drawable.bg_amount_pill)
            selectedView.setTextColor(ContextCompat.getColor(this, R.color.primary))
            selectedApp = appName
        }

        appBhim.setOnClickListener { selectApp(appBhim, "BHIM UPI") }
        appGpay.setOnClickListener { selectApp(appGpay, "Google Pay") }
        appPhonePe.setOnClickListener { selectApp(appPhonePe, "PhonePe") }
        appPaytm.setOnClickListener { selectApp(appPaytm, "Paytm") }

        btnClose.setOnClickListener { dialog.dismiss() }

        btnSend.setOnClickListener {
            val name = etName.text.toString().trim().ifEmpty { "Raju Ali Khan" }
            val amountStr = etAmount.text.toString().trim().ifEmpty { "100" }
            val amount = amountStr.toDoubleOrNull() ?: 100.0

            dialog.dismiss()
            fireTestAlert(username = name, amount = amount, sourceApp = selectedApp)
        }

        dialog.show()
        contentView.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(220L)
            .setInterpolator(appleEaseOut)
            .start()
    }

    private fun fireTestAlert(username: String, amount: Double, sourceApp: String) {
        val prefs = getSharedPreferences("upi_alert_prefs", Context.MODE_PRIVATE)
        val url = prefs.getString("server_url", "https://ntfy.sh/upi_alert_jaanedobhai_live") ?: "https://ntfy.sh/upi_alert_jaanedobhai_live"
        val token = prefs.getString("api_token", "upi_stream_secret_123") ?: "upi_stream_secret_123"

        val testDonation = DonationModel(
            username = username,
            amount = amount,
            currency = "INR",
            sourceApp = sourceApp,
            message = ""
        )

        // 1. Immediately persist locally
        AlertHistoryManager.addAlert(this, testDonation)
        adapter.addDonation(testDonation)
        updateHistoryCount()

        // 2. Dispatch to cloud
        lifecycleScope.launch {
            Toast.makeText(this@MainActivity, "⚡ Firing Test Alert (₹${Math.round(amount)})...", Toast.LENGTH_SHORT).show()
            val success = NetworkClient.sendAlert(this@MainActivity, testDonation, url, token)
            testDonation.status = if (success) "Sent ✅" else "Failed ❌"
            AlertHistoryManager.updateAlertStatus(this@MainActivity, testDonation.id, testDonation.status)
            adapter.notifyDataSetChanged()

            if (success) {
                Toast.makeText(this@MainActivity, "Test Alert Sent! Check your overlay.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this@MainActivity, "Failed to connect to cloud endpoint.", Toast.LENGTH_LONG).show()
            }
        }
    }
}
