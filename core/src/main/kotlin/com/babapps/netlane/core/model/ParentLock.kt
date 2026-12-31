package com.babapps.netlane.core.model

import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Parent lock: a PIN that guards what the parent chose (opening Netlane, turning it off, changing servers). Only a
 * salted, slow hash is kept, so the PIN can't be read back from the settings file or a backup.
 */
@Serializable
data class ParentLock(
    val salt: String,
    val hash: String,
    val asksToOpen: Boolean = true,
    val asksToTurnOff: Boolean = true,
    val asksToChange: Boolean = true,
) {
    /** The lock's own settings (its choices, turning it off) always need the PIN, or a child could just remove it. */
    fun asksFor(action: LockedAction): Boolean = when (action) {
        LockedAction.Open -> asksToOpen
        LockedAction.TurnOff -> asksToTurnOff
        LockedAction.Change -> asksToChange
        LockedAction.TurnOffOrChange -> asksToTurnOff || asksToChange
        LockedAction.LockSettings -> true
    }

    /** This lock with one choice switched; switching off the last one is refused, or the lock would guard nothing. */
    fun with(choice: LockedAction, on: Boolean): ParentLock {
        val next = when (choice) {
            LockedAction.Open -> copy(asksToOpen = on)
            LockedAction.TurnOff -> copy(asksToTurnOff = on)
            LockedAction.Change -> copy(asksToChange = on)
            else -> this
        }
        return if (next.asksToOpen || next.asksToTurnOff || next.asksToChange) next else this
    }

    fun opens(pin: String): Boolean =
        isValidPin(pin) && MessageDigest.isEqual(Base64.getDecoder().decode(hash), derive(pin, Base64.getDecoder().decode(salt)))

    companion object {
        private val PIN = Regex("^[0-9]{4,8}$")
        private const val ITERATIONS = 120_000
        private const val KEY_BITS = 256

        fun isValidPin(pin: String): Boolean = PIN.matches(pin)

        /** A lock for [pin], or null if it isn't 4 to 8 digits. */
        fun create(pin: String): ParentLock? {
            if (!isValidPin(pin)) return null
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val encoder = Base64.getEncoder()
            return ParentLock(encoder.encodeToString(salt), encoder.encodeToString(derive(pin, salt)))
        }

        private fun derive(pin: String, salt: ByteArray): ByteArray =
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)).encoded
    }
}

/**
 * What a parent lock can guard. [TurnOffOrChange] is a change that also weakens protection (auto-start off, an app
 * not routed): it asks if either guard is on.
 */
enum class LockedAction { Open, TurnOff, Change, TurnOffOrChange, LockSettings }

/** Netlane mustn't be switched off without the PIN: no Stop/Pause buttons, the tile opens the app, it restarts itself. */
val AppConfig.locksTurnOff: Boolean get() = parentLock?.asksToTurnOff == true

/** With turning off guarded, "Start with phone" is always on, so a restart can't switch Netlane off. */
val AppConfig.startsOnBoot: Boolean get() = startOnBoot || locksTurnOff

/** With turning off guarded, Netlane always comes back after Android stops it. */
val AppConfig.restartsAfterDeath: Boolean get() = autoRestart || locksTurnOff
