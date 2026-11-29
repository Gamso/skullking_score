package com.gamso.skullkingscore.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.gamso.skullkingscore.R
import com.gamso.skullkingscore.core.BonusType
import com.gamso.skullkingscore.core.ExpansionCard
import com.gamso.skullkingscore.core.HouseRules
import com.gamso.skullkingscore.core.Pirate
import com.gamso.skullkingscore.core.RuleGroup
import com.gamso.skullkingscore.core.RulePoint
import com.gamso.skullkingscore.core.RuleSet
import com.gamso.skullkingscore.core.ScoringMode
import com.gamso.skullkingscore.core.SeaMonster
import com.gamso.skullkingscore.core.WinningCard

@StringRes
fun ScoringMode.labelRes(): Int = when (this) {
    ScoringMode.CLASSIC -> R.string.mode_classic
    ScoringMode.RASCAL -> R.string.mode_rascal
    ScoringMode.CANNONBALL -> R.string.mode_cannonball
}

@StringRes
fun ScoringMode.shortLabelRes(): Int = when (this) {
    ScoringMode.CLASSIC -> R.string.mode_classic_short
    ScoringMode.RASCAL -> R.string.mode_rascal_short
    ScoringMode.CANNONBALL -> R.string.mode_cannonball_short
}

@StringRes
fun ScoringMode.descriptionRes(): Int = when (this) {
    ScoringMode.CLASSIC -> R.string.mode_classic_desc
    ScoringMode.RASCAL -> R.string.mode_rascal_desc
    ScoringMode.CANNONBALL -> R.string.mode_cannonball_desc
}

@StringRes
fun SeaMonster.labelRes(): Int = when (this) {
    SeaMonster.KRAKEN -> R.string.monster_kraken
    SeaMonster.WHITE_WHALE -> R.string.monster_white_whale
    SeaMonster.SPOTTED_RAY -> R.string.monster_spotted_ray
}

@StringRes
fun ExpansionCard.labelRes(): Int = when (this) {
    ExpansionCard.SEVENS -> R.string.card_sevens
    ExpansionCard.EIGHTS -> R.string.card_eights
    ExpansionCard.ZERO_FOURTEEN -> R.string.card_zero_fourteen
    ExpansionCard.WILD_15 -> R.string.card_wild_15
    ExpansionCard.MARY_THORNE -> R.string.card_mary_thorne
    ExpansionCard.FIRST_MATE_CON -> R.string.card_first_mate_con
    ExpansionCard.DAVY_JONES_CHEST -> R.string.card_davy_jones
    ExpansionCard.PLANK -> R.string.card_plank
    ExpansionCard.SPOTTED_RAY -> R.string.card_spotted_ray
    ExpansionCard.LAST_SALVO -> R.string.card_last_salvo
}

@StringRes
fun BonusType.labelRes(): Int = when (this) {
    BonusType.COLORED_14 -> R.string.bonus_colored_14
    BonusType.BLACK_14 -> R.string.bonus_black_14
    BonusType.MERMAID_BY_PIRATE -> R.string.bonus_mermaid_by_pirate
    BonusType.PIRATE_BY_SKULL_KING -> R.string.bonus_pirate_by_skull_king
    BonusType.SKULL_KING_BY_MERMAID -> R.string.bonus_skull_king_by_mermaid
    BonusType.CON_CAPTURED -> R.string.bonus_con_captured
    BonusType.LOOT -> R.string.bonus_loot
    BonusType.DAVY_JONES -> R.string.bonus_davy_jones
    BonusType.EIGHT -> R.string.bonus_eight
    BonusType.SEVEN -> R.string.bonus_seven
}

/** Emoji of the creature; the ray has none (see [com.gamso.skullkingscore.ui.components.MonsterIcon]). */
fun SeaMonster.emoji(): String? = when (this) {
    SeaMonster.KRAKEN -> "🐙"
    SeaMonster.WHITE_WHALE -> "🐳"
    SeaMonster.SPOTTED_RAY -> null
}

@StringRes
fun WinningCard.labelRes(): Int = when (this) {
    WinningCard.MERMAID -> R.string.win_mermaid
    WinningCard.SKULL_KING -> R.string.win_skull_king
    WinningCard.FIRST_MATE -> R.string.win_first_mate
    WinningCard.PIRATE -> R.string.win_pirate
    WinningCard.OTHER -> R.string.win_other
}

@StringRes
fun Pirate.labelRes(): Int = when (this) {
    Pirate.ROSIE -> R.string.pirate_rosie
    Pirate.RASCAL -> R.string.pirate_rascal
    Pirate.WILL -> R.string.pirate_will
    Pirate.JUANITA -> R.string.pirate_juanita
    Pirate.HARRY -> R.string.pirate_harry
    Pirate.TIGRESS -> R.string.pirate_tigress
    Pirate.MARY_THORNE -> R.string.pirate_mary_thorne
}

/** Full name of the pirate, as printed on the card ("Harry le Géant"). */
@StringRes
fun Pirate.fullLabelRes(): Int = when (this) {
    Pirate.ROSIE -> R.string.pirate_rosie_full
    Pirate.RASCAL -> R.string.pirate_rascal_full
    Pirate.WILL -> R.string.pirate_will_full
    Pirate.JUANITA -> R.string.pirate_juanita_full
    Pirate.HARRY -> R.string.pirate_harry_full
    Pirate.TIGRESS -> R.string.pirate_tigress_full
    Pirate.MARY_THORNE -> R.string.pirate_mary_thorne_full
}

@StringRes
fun RuleGroup.titleRes(): Int = when (this) {
    RuleGroup.CLASSIC -> R.string.rules_group_classic
    RuleGroup.RASCAL -> R.string.rules_group_rascal
    RuleGroup.CAPTURES -> R.string.rules_group_captures
    RuleGroup.LOOT -> R.string.rules_group_loot
    RuleGroup.RASCAL_WAGER -> R.string.rules_group_wager
}

/** Label of an official rule point. A capture bonus shows its card and its value: "Black 14 (+20)". */
@Composable
fun ruleLabel(point: RulePoint): String {
    point.bonus?.takeIf { point.group == RuleGroup.CAPTURES }?.let { type ->
        val value = RuleSet.DEFAULT_BONUS_VALUES.getValue(type)
        return stringResource(type.labelRes()) + " (" + (if (value > 0) "+$value" else "−${-value}") + ")"
    }
    return stringResource(
        when (point) {
            RulePoint.CLASSIC_MISS_PENALTY -> R.string.rule_classic_miss_penalty
            RulePoint.CLASSIC_ZERO_MISS_PENALTY -> R.string.rule_classic_zero_miss_penalty
            RulePoint.CLASSIC_BONUS_ONLY_ON_SUCCESS -> R.string.rule_classic_bonus_only_on_success
            RulePoint.RASCAL_GLANCING_POINTS -> R.string.rule_rascal_glancing_points
            RulePoint.RASCAL_GLANCING_HALF_BONUS -> R.string.rule_rascal_glancing_half_bonus
            RulePoint.LOOT_ALLIANCE -> R.string.rule_loot_alliance
            RulePoint.LOOT_BOTH_BIDS -> R.string.rule_loot_both_bids
            RulePoint.RASCAL_WAGER_WIN -> R.string.rule_rascal_wager_win
            RulePoint.RASCAL_WAGER_LOSS -> R.string.rule_rascal_wager_loss
            else -> error("No label for $point")
        },
    )
}

/** The official rule points [rules] turns off, in one line, or "same as the official rules". */
@Composable
fun rulesSummary(rules: HouseRules, mode: ScoringMode? = null): String {
    val off = RulePoint.entries.filter { !rules.isOn(it) && (mode == null || it.appliesTo(mode)) }
    if (off.isEmpty()) return stringResource(R.string.rules_summary_official)
    return stringResource(R.string.rules_summary_off, off.map { ruleLabel(it) }.joinToString(" · "))
}
