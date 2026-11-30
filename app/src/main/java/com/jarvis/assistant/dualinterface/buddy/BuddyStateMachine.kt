package com.jarvis.assistant.dualinterface.buddy

import com.jarvis.assistant.data.model.ConversationState

/**
 * ZARA AI Living Buddy 2.0 — Reactive State Machine & Power Management
 *
 * Implements 13 expressive mascot emotional states and 3 power efficiency tiers:
 * ACTIVE (60fps) -> IDLE (30fps) -> DEEP REST (Parked / 0-frame render).
 */
class BuddyStateMachine {

    enum class State(val displayName: String) {
        NORMAL("Normal"),
        HAPPY("Happy"),
        EXCITED("Excited"),
        CURIOUS("Curious"),
        THINKING("Thinking"),
        LISTENING("Listening"),
        SPEAKING("Speaking"),
        SLEEPY("Sleepy"),
        SLEEPING("Sleeping"),
        DIZZY("Dizzy"),
        ANGRY("Angry"),
        SURPRISED("Surprised"),
        ERROR("Error");

        companion object {
            fun fromZaraState(convState: ConversationState): State {
                return when (convState) {
                    ConversationState.IDLE -> NORMAL
                    ConversationState.LISTENING -> LISTENING
                    ConversationState.THINKING -> THINKING
                    ConversationState.SPEAKING -> SPEAKING
                }
            }
        }
    }

    enum class PowerMode {
        ACTIVE,     // Full 60/120fps animation during touch, dragging, voice turns
        IDLE,       // Gentle 30fps breathing and periodic blinking
        DEEP_REST   // Frame loop parked; 0 CPU consumption when visually static
    }

    var currentState: State = State.NORMAL
        private set

    var previousState: State = State.NORMAL
        private set

    var powerMode: PowerMode = PowerMode.ACTIVE
        private set

    var stateTimeMs: Long = System.currentTimeMillis()
        private set

    // Temporary emotion overrides (e.g., Happy jump after tap, Dizzy after shake)
    private var temporaryStateEndTime: Long = 0L

    var onStateChangedListener: ((from: State, to: State) -> Unit)? = null
    var onPowerModeChangedListener: ((mode: PowerMode) -> Unit)? = null

    fun transitionTo(newState: State, durationMs: Long = 0L) {
        if (currentState == newState && durationMs == 0L) return

        val from = currentState
        previousState = from
        currentState = newState
        stateTimeMs = System.currentTimeMillis()

        if (durationMs > 0L) {
            temporaryStateEndTime = stateTimeMs + durationMs
        } else {
            temporaryStateEndTime = 0L
        }

        // State changes immediately wake to ACTIVE mode
        setPowerMode(PowerMode.ACTIVE)
        onStateChangedListener?.invoke(from, newState)
    }

    fun setPowerMode(newMode: PowerMode) {
        if (powerMode == newMode) return
        powerMode = newMode
        onPowerModeChangedListener?.invoke(newMode)
    }

    fun update() {
        val now = System.currentTimeMillis()

        // Check if temporary emotion expired
        if (temporaryStateEndTime > 0L && now >= temporaryStateEndTime) {
            temporaryStateEndTime = 0L
            val returnState = if (currentState == State.DIZZY || currentState == State.ANGRY || currentState == State.HAPPY || currentState == State.SURPRISED) {
                State.NORMAL
            } else {
                previousState
            }
            transitionTo(returnState)
        }
    }

    fun isInteractionActive(): Boolean {
        return currentState == State.LISTENING ||
                currentState == State.SPEAKING ||
                currentState == State.THINKING ||
                currentState == State.HAPPY ||
                currentState == State.EXCITED ||
                currentState == State.DIZZY ||
                currentState == State.ANGRY
    }
}
