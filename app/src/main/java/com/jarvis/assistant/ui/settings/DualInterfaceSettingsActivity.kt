package com.jarvis.assistant.ui.settings

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.jarvis.assistant.databinding.ActivityDualInterfaceSettingsBinding
import com.jarvis.assistant.dualinterface.BuddyCharacter
import com.jarvis.assistant.dualinterface.BuddyState
import com.jarvis.assistant.dualinterface.DeviceCompatibilityManager
import com.jarvis.assistant.dualinterface.InterfaceSettingsManager
import com.jarvis.assistant.dualinterface.LivingBuddyController
import com.jarvis.assistant.dualinterface.ZaraInterfaceStateManager
import com.jarvis.assistant.dualinterface.buddy.BuddyStateMachine
import com.jarvis.assistant.util.ThemeManager

/**
 * ZARA AI — Dual Interface Settings Activity
 *
 * Provides independent configuration, live previews, and hardware compatibility telemetry
 * for Living Buddy and Vivo Origin Island.
 */
class DualInterfaceSettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDualInterfaceSettingsBinding
    private lateinit var settings: InterfaceSettingsManager

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        binding = ActivityDualInterfaceSettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ThemeManager.applyDynamicBackground(binding.root)

        settings = InterfaceSettingsManager(this)

        setupUI()
        setupListeners()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionBanner()
        updateSyncSummary()
    }

    private fun setupUI() {
        // Back Button
        binding.btnBack.setOnClickListener { finish() }

        // Living Buddy Master Switch
        binding.switchLivingBuddy.isChecked = settings.isLivingBuddyEnabled

        // Overlay Permission Check
        updatePermissionBanner()

        // Configure Preview Mascot View
        binding.buddyPreviewView.character = settings.buddyCharacter
        binding.buddyPreviewView.currentState = BuddyState.IDLE
        binding.buddyPreviewView.animationIntensity = "full"
        binding.buddyPreviewView.isBatterySaverActive = false
        binding.tvPreviewStateLabel.text = "Preview: ${settings.buddyCharacter.displayName} • IDLE"

        // Mascot Character Selection
        when (settings.buddyCharacter) {
            BuddyCharacter.AETHERIA -> binding.chipCharAetheria.isChecked = true
            BuddyCharacter.NOVA -> binding.chipCharNova.isChecked = true
            BuddyCharacter.COSMO -> binding.chipCharCosmo.isChecked = true
            BuddyCharacter.LUMI -> binding.chipCharLumi.isChecked = true
            BuddyCharacter.SPARK -> binding.chipCharSpark.isChecked = true
        }

        // Mascot Size Selection
        when (settings.buddySize.lowercase()) {
            "small" -> binding.chipSizeSmall.isChecked = true
            "large" -> binding.chipSizeLarge.isChecked = true
            else -> binding.chipSizeMedium.isChecked = true
        }

        // Toggles
        binding.switchRememberPosition.isChecked = settings.buddyRememberPosition
        binding.switchBatterySaver.isChecked = settings.buddyBatterySaver

        // Origin Island Settings
        binding.switchOriginIsland.isChecked = settings.isOriginIslandEnabled
        binding.switchIslandTaskProgress.isChecked = settings.isIslandShowTaskProgress
        binding.switchIslandMusic.isChecked = settings.isIslandMusicEnabled

        // Hardware Compatibility Inspection
        val report = DeviceCompatibilityManager.inspect(this)
        binding.tvIslandBadge.text = report.islandStatus.label
        binding.tvIslandBadge.setTextColor(report.islandStatus.badgeColor)
        binding.tvIslandDeviceDetails.text = "${report.manufacturer} ${report.model} • Android ${report.androidVersion}"
        binding.tvIslandSubtitle.text = report.detailsEnglish

        updateSyncSummary()
    }

    private fun setupListeners() {
        // Living Buddy Master Switch
        binding.switchLivingBuddy.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked && !settings.hasOverlayPermission()) {
                binding.switchLivingBuddy.isChecked = false
                showOverlayPermissionDialog()
                return@setOnCheckedChangeListener
            }
            settings.isLivingBuddyEnabled = isChecked
            settings.buddyIsHiddenByUser = false
            ZaraInterfaceStateManager.syncInterfaces(this)
            updateSyncSummary()
        }

        // Grant Overlay Permission Button
        binding.btnGrantOverlayPermission.setOnClickListener {
            LivingBuddyController.getInstance(this).requestOverlayPermission(this)
        }

        // Expression Preview Chips
        binding.chipGroupExpressions.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener
            val (state, label) = when (checkedId) {
                binding.chipStateListening.id -> Pair(BuddyStateMachine.State.LISTENING, "Listening (Attentive Aura)")
                binding.chipStateThinking.id -> Pair(BuddyStateMachine.State.THINKING, "Thinking (Orbiting Star)")
                binding.chipStateSpeaking.id -> Pair(BuddyStateMachine.State.SPEAKING, "Speaking (Soundwave Reactive)")
                binding.chipStateHappy.id -> Pair(BuddyStateMachine.State.HAPPY, "Happy (^ ‿ ^)")
                binding.chipStateExcited.id -> Pair(BuddyStateMachine.State.EXCITED, "Excited (Awesome! ✨)")
                binding.chipStateCurious.id -> Pair(BuddyStateMachine.State.CURIOUS, "Curious (?)")
                binding.chipStateSleepy.id -> Pair(BuddyStateMachine.State.SLEEPY, "Sleepy (Yawning)")
                binding.chipStateSleeping.id -> Pair(BuddyStateMachine.State.SLEEPING, "Sleeping (Deep Rest)")
                binding.chipStateDizzy.id -> Pair(BuddyStateMachine.State.DIZZY, "Dizzy (Shaken @ _ @)")
                binding.chipStateAngry.id -> Pair(BuddyStateMachine.State.ANGRY, "Angry (Too Many Taps >_<)")
                binding.chipStateSurprised.id -> Pair(BuddyStateMachine.State.SURPRISED, "Surprised (Oh! O_O)")
                binding.chipStateError.id -> Pair(BuddyStateMachine.State.ERROR, "Error (Something Went Wrong)")
                else -> Pair(BuddyStateMachine.State.NORMAL, "Idle (Gentle Breathing)")
            }
            binding.buddyPreviewView.stateMachine.transitionTo(state)
            binding.buddyPreviewView.audioLevel = if (state == BuddyStateMachine.State.SPEAKING) 0.75f else 0f
            binding.tvPreviewStateLabel.text = "Preview: ${settings.buddyCharacter.displayName} • $label"
        }

        // Character Selection Chips
        binding.chipGroupCharacters.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener
            val selected = when (checkedId) {
                binding.chipCharNova.id -> BuddyCharacter.NOVA
                binding.chipCharCosmo.id -> BuddyCharacter.COSMO
                binding.chipCharLumi.id -> BuddyCharacter.LUMI
                binding.chipCharSpark.id -> BuddyCharacter.SPARK
                else -> BuddyCharacter.AETHERIA
            }
            settings.buddyCharacter = selected
            binding.buddyPreviewView.character = selected
            LivingBuddyController.getInstance(this).updateCharacter(selected)
            binding.tvPreviewStateLabel.text = "Preview: ${selected.displayName} • ${binding.buddyPreviewView.currentState.displayName}"
        }

        // Size Selection Chips
        binding.chipGroupSize.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener
            val size = when (checkedId) {
                binding.chipSizeSmall.id -> "small"
                binding.chipSizeLarge.id -> "large"
                else -> "medium"
            }
            settings.buddySize = size
            LivingBuddyController.getInstance(this).updateSize(size)
        }

        // Remember Position & Battery Saver
        binding.switchRememberPosition.setOnCheckedChangeListener { _, isChecked ->
            settings.buddyRememberPosition = isChecked
        }

        binding.switchBatterySaver.setOnCheckedChangeListener { _, isChecked ->
            settings.buddyBatterySaver = isChecked
            binding.buddyPreviewView.isBatterySaverActive = isChecked
        }

        // Reset Buddy Button
        binding.btnResetBuddy.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle("Reset Living Buddy")
                .setMessage("Reset all Living Buddy configurations back to original defaults?")
                .setPositiveButton("Reset") { _, _ ->
                    settings.resetBuddySettings()
                    LivingBuddyController.getInstance(this).hideBuddy()
                    setupUI()
                    Toast.makeText(this, "Buddy settings reset to defaults.", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        // Origin Island Master Switch
        binding.switchOriginIsland.setOnCheckedChangeListener { _, isChecked ->
            settings.isOriginIslandEnabled = isChecked
            ZaraInterfaceStateManager.syncInterfaces(this)
            updateSyncSummary()
        }

        binding.switchIslandTaskProgress.setOnCheckedChangeListener { _, isChecked ->
            settings.isIslandShowTaskProgress = isChecked
        }

        binding.switchIslandMusic.setOnCheckedChangeListener { _, isChecked ->
            settings.isIslandMusicEnabled = isChecked
        }

        // Reset Island Button
        binding.btnResetIsland.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle("Reset Origin Island")
                .setMessage("Reset all Vivo Origin Island settings back to defaults?")
                .setPositiveButton("Reset") { _, _ ->
                    settings.resetIslandSettings()
                    ZaraInterfaceStateManager.syncInterfaces(this)
                    setupUI()
                    Toast.makeText(this, "Origin Island settings reset to defaults.", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun updatePermissionBanner() {
        val hasOverlay = settings.hasOverlayPermission()
        if (settings.isLivingBuddyEnabled && !hasOverlay) {
            binding.layoutOverlayPermissionWarning.visibility = View.VISIBLE
        } else {
            binding.layoutOverlayPermissionWarning.visibility = View.GONE
        }
    }

    private fun updateSyncSummary() {
        val buddyOn = settings.isLivingBuddyEnabled
        val islandOn = settings.isOriginIslandEnabled

        val summary = when {
            buddyOn && islandOn ->
                "✓ Dual Mode Active: Living Buddy & Origin Island are both operating simultaneously from a shared ZARA AI engine."
            buddyOn && !islandOn ->
                "Living Buddy is Active. Origin Island is Disabled."
            !buddyOn && islandOn ->
                "Origin Island is Active. Living Buddy is Disabled."
            else ->
                "Both interfaces are currently Disabled. ZARA AI will run in background / in-app only."
        }
        binding.tvDualSyncSummary.text = summary
    }

    private fun showOverlayPermissionDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Display Over Other Apps Permission")
            .setMessage("Living Buddy requires permission to display floating mascot animations across your other apps. Would you like to enable it now?")
            .setPositiveButton("Grant Permission") { _, _ ->
                LivingBuddyController.getInstance(this).requestOverlayPermission(this)
            }
            .setNegativeButton("Later", null)
            .show()
    }
}
