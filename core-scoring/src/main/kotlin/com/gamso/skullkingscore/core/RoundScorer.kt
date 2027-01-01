package com.gamso.skullkingscore.core

import kotlin.math.abs

/** Data of a player for a round, as the calculation consumes it. */
data class PlayerRoundInput(
    val playerId: Long,
    /** Final bid, after a possible correction (Harry the Giant). */
    val finalBid: Int,
    val tricks: Int,
    val bonus: Bonus = Bonus.NONE,
    /** Rascal of Roatan wager: 0, 10 or 20. */
    val rascalWager: Int = 0,
    /** Cannonball mode: the player wagers "all or nothing" on their bid. */
    val cannonball: Boolean = false,
    /** Number of sea monsters destroyed by this player's Davy Jones' Locker (derived from events). */
    val davyJonesDestroyed: Int = 0,
) {
    val isExact: Boolean get() = tricks == finalBid
}

/** A Loot: [lootPlayerId] played the card, [trickWinnerId] won the trick. */
data class LootPair(val lootPlayerId: Long, val trickWinnerId: Long)

data class BonusLine(val type: BonusType, val count: Int, val points: Int)

/** Calculation detail of a player for a round (shown when tapping the scoreboard). */
data class ScoreBreakdown(
    val playerId: Long,
    val success: Boolean,
    val base: Int,
    /** All bonus lines entered, even if they do not count. */
    val bonusLines: List<BonusLine>,
    /** Bonus actually added to the score: half of an odd bonus keeps its half point (2.5). */
    val bonusApplied: Double,
    /** Gain (+) or loss (-) of the Rascal of Roatan wager. */
    val rascalPoints: Int,
    val total: Double,
) {
    val bonusEntered: Int get() = bonusLines.sumOf { it.points }

    /** True if bonuses were entered but do not count, or only half of them (missed bid). */
    val bonusDiscarded: Boolean get() = bonusLines.any { it.count != 0 } && bonusApplied != bonusEntered.toDouble()

    /** Points of [line] actually added to the score: none on a missed bid, half on a Rascal bid missed by one. */
    fun appliedPoints(line: BonusLine): Double = when {
        bonusEntered != 0 -> line.points * bonusApplied / bonusEntered
        success -> line.points.toDouble()
        else -> 0.0
    }
}

object RoundScorer {
    private const val PERCENT = 100.0

    /**
     * Computes the scores of all players of a round. The result does not depend on the order
     * of the players nor of the Loots.
     *
     * @param rules the official rules, minus the points a set of custom rules turns off
     */
    fun scoreRound(
        mode: ScoringMode,
        cardsDealt: Int,
        inputs: List<PlayerRoundInput>,
        loots: List<LootPair> = emptyList(),
        ruleSet: RuleSet = RuleSet(),
        rules: HouseRules = HouseRules.OFFICIAL,
    ): Map<Long, ScoreBreakdown> {
        val byId = inputs.associateBy { it.playerId }
        // A Loot won by its own player forms no alliance (official rules): it scores nothing.
        val alliances = loots.filter { it.lootPlayerId != it.trickWinnerId }
        val bothBids = rules.isOn(RulePoint.LOOT_BOTH_BIDS) || !rules.isOn(RulePoint.LOOT_ALLIANCE)
        return inputs.associate { input ->
            // Official: the Loot scores when both linked players make their bid (exactly). Custom rules can let
            // each player of the alliance score it on their own made bid.
            val lootCount = if (!input.isExact) {
                0
            } else {
                alliances.count { loot ->
                    val partner = when (input.playerId) {
                        loot.lootPlayerId -> loot.trickWinnerId
                        loot.trickWinnerId -> loot.lootPlayerId
                        else -> null
                    }
                    partner != null && (!bothBids || byId[partner]?.isExact == true)
                }
            }
            input.playerId to scorePlayer(mode, cardsDealt, input, lootCount, ruleSet, rules)
        }
    }

    fun scorePlayer(
        mode: ScoringMode,
        cardsDealt: Int,
        input: PlayerRoundInput,
        lootCount: Int,
        ruleSet: RuleSet = RuleSet(),
        rules: HouseRules = HouseRules.OFFICIAL,
    ): ScoreBreakdown {
        val diff = abs(input.tricks - input.finalBid)
        val lines = bonusLines(input, lootCount, ruleSet, rules)
        val round = PlayerRound(cardsDealt, input.finalBid, diff, lines, ruleSet, rules)

        val (base, applied) = when (mode) {
            ScoringMode.CLASSIC -> round.classic()
            ScoringMode.RASCAL -> round.rascal()
            ScoringMode.CANNONBALL -> if (input.cannonball) round.cannonball() else round.rascal()
        }
        val rascal = wager(input.rascalWager, diff, rules)

        return ScoreBreakdown(
            playerId = input.playerId,
            success = diff == 0,
            base = base,
            bonusLines = lines,
            bonusApplied = applied,
            rascalPoints = rascal,
            total = base + applied + rascal,
        )
    }

    /** The Rascal wager is the only term applied even when the bid is missed. */
    private fun wager(wager: Int, diff: Int, rules: HouseRules): Int = when {
        wager == 0 || !rules.isOn(RulePoint.RASCAL_WAGER_WIN) -> 0
        diff == 0 -> wager
        rules.isOn(RulePoint.RASCAL_WAGER_LOSS) -> -wager
        else -> 0
    }

    /** What a player's round needs to be scored: base points and the bonuses applied, in each mode. */
    private class PlayerRound(
        val n: Int,
        val bid: Int,
        val diff: Int,
        lines: List<BonusLine>,
        val values: RuleSet,
        val rules: HouseRules,
    ) {
        val full: Double = lines.sumOf { it.points }.toDouble()
        val withoutLoot: Double = full - lines.filter { it.type == BonusType.LOOT }.sumOf { it.points }

        /** The penalty of a missed bid, or nothing when custom rules turn [point] off. */
        private fun penalty(point: RulePoint, points: Int): Int = if (rules.isOn(point)) -points else 0

        fun classic(): Pair<Int, Double> {
            // Official: no bonus on a missed bid. Custom rules can keep them.
            val missedBonus = if (rules.isOn(RulePoint.CLASSIC_BONUS_ONLY_ON_SUCCESS)) 0.0 else full
            return when {
                bid == 0 && diff == 0 -> values.zeroBidPerCard * n to full
                bid == 0 -> penalty(RulePoint.CLASSIC_ZERO_MISS_PENALTY, values.zeroBidPerCard * n) to missedBonus
                diff == 0 -> values.exactPerTrick * bid to full
                else -> penalty(RulePoint.CLASSIC_MISS_PENALTY, values.missPerTrick * diff) to missedBonus
            }
        }

        fun rascal(): Pair<Int, Double> = when (diff) {
            0 -> values.rascalExactPerCard * n to full

            // Gap of 1: 50% of the bonuses, Loots excluded (they require an exact bid). Custom rules can drop the
            // half of the bonuses, or the whole glancing blow.
            1 -> when {
                !rules.isOn(RulePoint.RASCAL_GLANCING_POINTS) -> 0 to 0.0
                !rules.isOn(RulePoint.RASCAL_GLANCING_HALF_BONUS) -> values.rascalOffByOnePerCard * n to 0.0
                else -> values.rascalOffByOnePerCard * n to withoutLoot * values.rascalOffByOneBonusPercent / PERCENT
            }

            else -> 0 to 0.0
        }

        /** A cannonball is all or nothing. */
        fun cannonball(): Pair<Int, Double> = if (diff == 0) values.cannonballPerCard * n to full else 0 to 0.0
    }

    /** A capture bonus turned off by custom rules stays listed (it was captured) but is worth 0. */
    private fun bonusLines(
        input: PlayerRoundInput,
        lootCount: Int,
        values: RuleSet,
        rules: HouseRules,
    ): List<BonusLine> {
        val b = input.bonus
        val raw = listOf(
            BonusType.COLORED_14 to b.colored14,
            BonusType.BLACK_14 to b.black14,
            BonusType.MERMAID_BY_PIRATE to b.mermaidsByPirate,
            BonusType.PIRATE_BY_SKULL_KING to b.piratesBySkullKing,
            BonusType.SKULL_KING_BY_MERMAID to b.skullKingByMermaid,
            BonusType.CON_CAPTURED to b.conCaptured,
            BonusType.LOOT to lootCount,
            BonusType.DAVY_JONES to input.davyJonesDestroyed,
            BonusType.EIGHT to b.eights,
            BonusType.SEVEN to b.sevens,
        )
        return raw.filter { it.second != 0 }
            .map { (type, count) ->
                BonusLine(type, count, if (rules.counts(type)) count * values.valueOf(type) else 0)
            }
    }
}
