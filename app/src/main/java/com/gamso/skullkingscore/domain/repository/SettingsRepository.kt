package com.gamso.skullkingscore.domain.repository

import com.gamso.skullkingscore.core.ExpansionCard
import com.gamso.skullkingscore.core.HouseRules
import com.gamso.skullkingscore.core.ScoringMode
import kotlinx.coroutines.flow.StateFlow

data class AppSettings(
    /** Screen kept on while a game is in progress. */
    val keepScreenOn: Boolean = true,
    /** A new game starts with the scoring mode and expansion of the previous one. */
    val rememberSetup: Boolean = true,
    /** Setup of the last game created, kept even when [rememberSetup] is off. */
    val lastSetup: SavedSetup? = null,
    val autoBackup: Boolean = false,
    /** Backup folder chosen by the user (tree URI from the folder picker). */
    val backupFolder: String? = null,
    val lastBackupAt: Long? = null,
    val lastBackupFailed: Boolean = false,
    /** The sets of custom rules saved on the phone, [CustomRuleSet.MAX] at most. */
    val ruleSets: List<CustomRuleSet> = emptyList(),
)

/**
 * Setup of a new game: scoring mode, expansion cards and rules.
 *
 * @property rulesId the set of custom rules chosen, `null` for the official rules
 */
data class SavedSetup(
    val mode: ScoringMode,
    val expansionEnabled: Boolean,
    val cards: Set<ExpansionCard>,
    val rulesId: String? = null,
)

/**
 * A set of custom rules: a name, the official rule points it turns off, and the expansion cards it plays with
 * ([expansion] empty: without the expansion).
 */
data class CustomRuleSet(
    val id: String,
    val name: String,
    val rules: HouseRules,
    val expansion: Set<ExpansionCard> = emptySet(),
) {
    companion object {
        /** Number of sets that can be saved. */
        const val MAX = 3
    }
}

interface SettingsRepository {
    val settings: StateFlow<AppSettings>

    fun update(transform: (AppSettings) -> AppSettings)
}
