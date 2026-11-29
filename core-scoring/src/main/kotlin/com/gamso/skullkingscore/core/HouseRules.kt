package com.gamso.skullkingscore.core

/** The rules a point belongs to: the editor shows them in this order, one section each. */
enum class RuleGroup { CLASSIC, RASCAL, CAPTURES, LOOT, RASCAL_WAGER }

/**
 * A point of the official scoring rules (2021 edition) that a set of custom rules can turn off. No value can be
 * changed: a point applies as the rules say, or not at all. The core of each mode (made bid in Classic, direct hit,
 * clean miss and cannonball in Rascal) is not a point: it always applies.
 *
 * @property group the rules the point belongs to
 * @property parent the point this one only makes sense with: it has no effect when [parent] is off
 * @property bonus the capture bonus this point turns off, for the points of [RuleGroup.CAPTURES]
 */
enum class RulePoint(val group: RuleGroup, val parent: RulePoint? = null, val bonus: BonusType? = null) {
    /** Classic: a missed bid (1 trick or more) costs 10 per trick of difference. Off, it scores 0. */
    CLASSIC_MISS_PENALTY(RuleGroup.CLASSIC),

    /** Classic: a missed zero bid costs 10 × N. Off, it scores 0. */
    CLASSIC_ZERO_MISS_PENALTY(RuleGroup.CLASSIC),

    /** Classic: the bonuses only count when the bid is made. Off, they count on a missed bid too. */
    CLASSIC_BONUS_ONLY_ON_SUCCESS(RuleGroup.CLASSIC),

    /** Rascal: a bid missed by one (glancing blow) scores 5 × N. Off, it scores nothing, like a clean miss. */
    RASCAL_GLANCING_POINTS(RuleGroup.RASCAL),

    /** Rascal: a glancing blow keeps half of the bonuses. Off, it keeps none. */
    RASCAL_GLANCING_HALF_BONUS(RuleGroup.RASCAL, parent = RASCAL_GLANCING_POINTS),

    BONUS_COLORED_14(RuleGroup.CAPTURES, bonus = BonusType.COLORED_14),
    BONUS_BLACK_14(RuleGroup.CAPTURES, bonus = BonusType.BLACK_14),
    BONUS_MERMAID_BY_PIRATE(RuleGroup.CAPTURES, bonus = BonusType.MERMAID_BY_PIRATE),
    BONUS_PIRATE_BY_SKULL_KING(RuleGroup.CAPTURES, bonus = BonusType.PIRATE_BY_SKULL_KING),
    BONUS_SKULL_KING_BY_MERMAID(RuleGroup.CAPTURES, bonus = BonusType.SKULL_KING_BY_MERMAID),
    BONUS_CON_CAPTURED(RuleGroup.CAPTURES, bonus = BonusType.CON_CAPTURED),
    BONUS_DAVY_JONES(RuleGroup.CAPTURES, bonus = BonusType.DAVY_JONES),
    BONUS_EIGHT(RuleGroup.CAPTURES, bonus = BonusType.EIGHT),
    BONUS_SEVEN(RuleGroup.CAPTURES, bonus = BonusType.SEVEN),

    /** Loot: the alliance scores +20 for each of its two players. Off, a Loot scores nothing. */
    LOOT_ALLIANCE(RuleGroup.LOOT, bonus = BonusType.LOOT),

    /**
     * Loot: the alliance only scores when both players make their bid. Off, each player of the alliance scores it
     * when their own bid is made.
     */
    LOOT_BOTH_BIDS(RuleGroup.LOOT, parent = LOOT_ALLIANCE),

    /** Rascal of Roatan: the wager is won when the bid is made. Off, the wager scores nothing. */
    RASCAL_WAGER_WIN(RuleGroup.RASCAL_WAGER),

    /** Rascal of Roatan: the wager is lost when the bid is missed. Off, a missed bid does not lose it. */
    RASCAL_WAGER_LOSS(RuleGroup.RASCAL_WAGER, parent = RASCAL_WAGER_WIN),
    ;

    /** The modes in which the point changes something. */
    fun appliesTo(mode: ScoringMode): Boolean = when (group) {
        RuleGroup.CLASSIC -> mode == ScoringMode.CLASSIC
        RuleGroup.RASCAL -> mode != ScoringMode.CLASSIC
        else -> true
    }
}

/**
 * The scoring rules of a game: the official ones, minus the points turned off. A point whose parent is off is off
 * too, whatever its own choice: two choices never contradict each other.
 */
data class HouseRules(val disabled: Set<RulePoint> = emptySet()) {

    val isOfficial: Boolean get() = disabled.isEmpty()

    fun isOn(point: RulePoint): Boolean = point !in disabled && (point.parent?.let { isOn(it) } ?: true)

    /** True if the capture bonus of [type] scores. */
    fun counts(type: BonusType): Boolean = RulePoint.entries.firstOrNull { it.bonus == type }?.let { isOn(it) } ?: true

    /** The points turned off that change something in [mode], parents first. */
    fun offIn(mode: ScoringMode): List<RulePoint> = RulePoint.entries.filter { it.appliesTo(mode) && !isOn(it) }

    /** Stored as the names of the points turned off, comma-separated: an unknown name is ignored. */
    fun encode(): String = disabled.sortedBy { it.ordinal }.joinToString(",") { it.name }

    companion object {
        val OFFICIAL = HouseRules()

        fun decode(text: String?): HouseRules = HouseRules(
            text.orEmpty().split(',')
                .mapNotNull { name -> RulePoint.entries.firstOrNull { it.name == name.trim() } }
                .toSet(),
        )
    }
}
