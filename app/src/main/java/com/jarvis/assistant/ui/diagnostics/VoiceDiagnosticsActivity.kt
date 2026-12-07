package com.jarvis.assistant.ui.diagnostics

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.jarvis.assistant.BuildConfig
import com.jarvis.assistant.JarvisApp
import com.jarvis.assistant.R
import com.jarvis.assistant.audio.WakeWordManager
import com.jarvis.assistant.audio.diagnostics.VoiceDiagnosticsReportBuilder
import com.jarvis.assistant.audio.diagnostics.VoicePipelineDiagnostics
import com.jarvis.assistant.background.JarvisConversationService
import com.jarvis.assistant.databinding.ActivityVoiceDiagnosticsBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Dedicated Voice Diagnostics Screen.
 * Displays real-time status of:
 * - Microphone permission & hardware state
 * - Vosk wake-word engine state
 * - Gemini Live WebSocket connection & protocol state
 * - Network connectivity
 * - End-to-end response latency
 * - Human-readable error messages with one-click diagnostic error copy
 * - Live structured request telemetry logs
 */
class VoiceDiagnosticsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityVoiceDiagnosticsBinding
    private val uiHandler = Handler(Looper.getMainLooper())
    private var resetCopyErrorRunnable: Runnable? = null
    private var resetCopyLogsRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        com.jarvis.assistant.util.ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityVoiceDiagnosticsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.jarvis.assistant.util.ThemeManager.applyDynamicBackground(binding.root)

        setupUI()
        observeDiagnostics()
    }

    override fun onDestroy() {
        resetCopyErrorRunnable?.let { uiHandler.removeCallbacks(it) }
        resetCopyLogsRunnable?.let { uiHandler.removeCallbacks(it) }
        super.onDestroy()
    }

    private fun setupUI() {
        binding.btnBack.setOnClickListener { finish() }

        binding.btnCopyError.setOnClickListener {
            copyDetectedErrorReport()
        }

        binding.btnCopyLogs.setOnClickListener {
            copyTelemetryLogsReport()
        }

        binding.btnClearLogs.setOnClickListener {
            VoicePipelineDiagnostics.clearLogs()
            JarvisApp.instance.preferences.clearCrashTrace()
            updateErrorCardState()
        }

        binding.btnTestRetry.setOnClickListener {
            VoicePipelineDiagnostics.addLog(
                VoicePipelineDiagnostics.currentTurnId,
                "DIAGNOSTIC_TEST",
                "User triggered manual pipeline test & reconnection retry."
            )
            val intent = Intent(this, JarvisConversationService::class.java).apply {
                action = JarvisConversationService.ACTION_START_CONVERSATION
            }
            ContextCompat.startForegroundService(this, intent)
        }

        checkSystemPermissions()
        checkNetworkStatus()
        updateErrorCardState()
    }

    private fun checkSystemPermissions() {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasMic) {
            binding.tvMicPermission.text = "GRANTED"
            binding.tvMicPermission.setTextColor(Color.rgb(0, 230, 118))
        } else {
            binding.tvMicPermission.text = "DENIED"
            binding.tvMicPermission.setTextColor(Color.rgb(255, 64, 129))
        }
    }

    private fun checkNetworkStatus() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(network)

        val isConnected = caps != null && (
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            )

        if (isConnected) {
            val typeStr = when {
                caps!!.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "CONNECTED • WI-FI"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CONNECTED • CELLULAR"
                else -> "CONNECTED"
            }
            binding.tvNetworkStatus.text = typeStr
            binding.tvNetworkStatus.setTextColor(Color.rgb(0, 230, 118))
        } else {
            binding.tvNetworkStatus.text = "INTERNET UNAVAILABLE"
            binding.tvNetworkStatus.setTextColor(Color.rgb(255, 64, 129))
        }
    }

    private fun observeDiagnostics() {
        // Observe Mic / Conversation Session
        lifecycleScope.launch {
            JarvisConversationService.isSessionOn.collectLatest { sessionOn ->
                if (sessionOn) {
                    binding.tvMicStatus.text = "ACTIVE STREAMING • 16kHz"
                    binding.tvMicStatus.setTextColor(Color.rgb(0, 230, 118))
                } else {
                    binding.tvMicStatus.text = "STANDBY MONITORING"
                    binding.tvMicStatus.setTextColor(Color.rgb(0, 229, 255))
                }
            }
        }

        // Observe Vosk Wake Word State
        lifecycleScope.launch {
            WakeWordManager.currentState.collectLatest { cycleState ->
                binding.tvWakeWordStatus.text = cycleState.name
                binding.tvWakeWordStatus.setTextColor(Color.rgb(0, 229, 255))
            }
        }

        // Observe Gemini Connection Status
        lifecycleScope.launch {
            JarvisConversationService.connectionStatus.collectLatest { status ->
                binding.tvGeminiStatus.text = status.uppercase()
                when {
                    status.contains("LIVE", ignoreCase = true) -> {
                        binding.tvGeminiStatus.setTextColor(Color.rgb(0, 230, 118))
                    }
                    status.contains("ERROR", ignoreCase = true) ||
                        status.contains("FAIL", ignoreCase = true) -> {
                        binding.tvGeminiStatus.setTextColor(Color.rgb(255, 64, 129))
                    }
                    else -> {
                        binding.tvGeminiStatus.setTextColor(Color.rgb(0, 229, 255))
                    }
                }
                updateErrorCardState()
            }
        }

        // Observe Latency
        lifecycleScope.launch {
            VoicePipelineDiagnostics.lastLatencyMs.collectLatest { ms ->
                binding.tvLatency.text = if (ms > 0) "${ms} ms" else "N/A"
            }
        }

        // Observe Last Error
        lifecycleScope.launch {
            VoicePipelineDiagnostics.lastError.collectLatest {
                updateErrorCardState()
            }
        }

        // Observe Structured Logs
        lifecycleScope.launch {
            VoicePipelineDiagnostics.diagnosticLogs.collectLatest { logs ->
                val crashTrace = JarvisApp.instance.preferences.lastCrashTrace
                val crashSection = if (crashTrace.isNotBlank()) {
                    "=== LAST CRASH TRACE ===\n$crashTrace\n\n=== PIPELINE LOGS ===\n"
                } else {
                    ""
                }
                if (logs.isEmpty()) {
                    binding.tvLogs.text = if (crashSection.isNotBlank()) {
                        crashSection + "Waiting for voice pipeline events..."
                    } else {
                        "Waiting for voice pipeline events..."
                    }
                } else {
                    val sb = StringBuilder(crashSection)
                    for (entry in logs.take(20)) {
                        sb.append("[${entry.formattedTime}] [${entry.requestId}] [${entry.stage}]\n${entry.message}\n\n")
                    }
                    binding.tvLogs.text = sb.toString().trimEnd()
                }
                binding.btnCopyLogs.visibility =
                    if (crashTrace.isNotBlank() || logs.isNotEmpty()) View.VISIBLE else View.GONE
                updateErrorCardState()
            }
        }
    }

    private fun updateErrorCardState() {
        val lastError = VoicePipelineDiagnostics.lastError.value
        val crashTrace = JarvisApp.instance.preferences.lastCrashTrace
        val connectionStatus = JarvisConversationService.connectionStatus.value
        val logs = VoicePipelineDiagnostics.diagnosticLogs.value

        val hasError = VoiceDiagnosticsReportBuilder.hasDetectedError(
            lastError = lastError,
            lastCrashTrace = crashTrace,
            connectionStatus = connectionStatus,
            logs = logs
        )
        val displayText = VoiceDiagnosticsReportBuilder.resolveDisplayErrorText(
            lastError = lastError,
            lastCrashTrace = crashTrace,
            connectionStatus = connectionStatus,
            logs = logs
        )

        binding.tvLastError.text = displayText
        if (hasError) {
            binding.tvLastError.setTextColor(Color.rgb(255, 64, 129))
            binding.layoutLastErrorCard.setBackgroundResource(R.drawable.bg_jarvis_error_card)
            binding.btnCopyError.visibility = View.VISIBLE
        } else {
            binding.tvLastError.setTextColor(Color.rgb(180, 200, 230))
            binding.layoutLastErrorCard.setBackgroundResource(R.drawable.bg_jarvis_card)
            binding.btnCopyError.visibility = View.GONE
        }
    }

    private fun copyDetectedErrorReport() {
        val snapshot = VoiceDiagnosticsReportBuilder.PipelineSnapshot(
            appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT})",
            micPermission = binding.tvMicPermission.text?.toString().orEmpty(),
            micHardware = binding.tvMicStatus.text?.toString().orEmpty(),
            wakeWordStatus = binding.tvWakeWordStatus.text?.toString().orEmpty(),
            geminiStatus = binding.tvGeminiStatus.text?.toString().orEmpty(),
            networkStatus = binding.tvNetworkStatus.text?.toString().orEmpty(),
            latency = binding.tvLatency.text?.toString().orEmpty()
        )
        val report = VoiceDiagnosticsReportBuilder.buildErrorReport(
            snapshot = snapshot,
            lastError = VoicePipelineDiagnostics.lastError.value,
            lastErrorCode = VoicePipelineDiagnostics.lastErrorCode.value,
            lastCrashTrace = JarvisApp.instance.preferences.lastCrashTrace,
            logs = VoicePipelineDiagnostics.diagnosticLogs.value
        )

        copyTextToClipboard("Zara Voice Error Report", report, "Diagnostic error report copied")
        binding.tvCopyErrorLabel.text = "COPIED"
        resetCopyErrorRunnable?.let { uiHandler.removeCallbacks(it) }
        val resetTask = Runnable {
            if (!isFinishing && !isDestroyed) {
                binding.tvCopyErrorLabel.text = "COPY ERROR"
            }
        }
        resetCopyErrorRunnable = resetTask
        uiHandler.postDelayed(resetTask, 1800L)
    }

    private fun copyTelemetryLogsReport() {
        val report = VoiceDiagnosticsReportBuilder.buildLogsReport(
            lastCrashTrace = JarvisApp.instance.preferences.lastCrashTrace,
            logs = VoicePipelineDiagnostics.diagnosticLogs.value
        )
        copyTextToClipboard("Zara Voice Telemetry Logs", report, "Telemetry logs copied")
        binding.tvCopyLogsLabel.text = "COPIED"
        resetCopyLogsRunnable?.let { uiHandler.removeCallbacks(it) }
        val resetTask = Runnable {
            if (!isFinishing && !isDestroyed) {
                binding.tvCopyLogsLabel.text = "COPY LOGS"
            }
        }
        resetCopyLogsRunnable = resetTask
        uiHandler.postDelayed(resetTask, 1800L)
    }

    private fun copyTextToClipboard(label: String, text: String, toastMessage: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(this, toastMessage, Toast.LENGTH_SHORT).show()
    }
}
