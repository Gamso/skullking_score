package com.gamso.skullkingscore.core

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/** Each official rule point a set of custom rules can turn off, and the official rules left as they are. */
class HouseRulesTest {

    private fun player(id: Long, bid: Int, tricks: Int, bonus: Bonus = Bonus.NONE, wager: Int = 0) =
        PlayerRoundInput(playerId = id, finalBid = bid, tricks = tricks, bonus = bonus, rascalWager = wager)

    private fun off(vararg points: RulePoint) = HouseRules(points.toSet())

    private fun score(
        mode: ScoringMode,
        input: PlayerRoundInput,
        rules: HouseRules = HouseRules.OFFICIAL,
        cards: Int = 5,
    ): Double = RoundScorer.scorePlayer(mode, cards, input, lootCount = 0, rules = rules).total

    private val twoPirates = Bonus(piratesBySkullKing = 2)

    @Test
    fun `the official rules turn nothing off`() {
        assertTrue(HouseRules.OFFICIAL.isOfficial)
        assertTrue(RulePoint.entries.all { HouseRules.OFFICIAL.isOn(it) })
        // A made bid with two pirates captured: 2 x 20 + 2 x 30.
        assertEquals(100.0, score(ScoringMode.CLASSIC, player(1, 2, 2, twoPirates)))
    }

    @Test
    fun `classic, a missed bid costs nothing without its penalty`() {
        assertEquals(-20.0, score(ScoringMode.CLASSIC, player(1, 3, 1)))
        assertEquals(0.0, score(ScoringMode.CLASSIC, player(1, 3, 1), off(RulePoint.CLASSIC_MISS_PENALTY)))
        // A made bid does not change.
        assertEquals(40.0, score(ScoringMode.CLASSIC, player(1, 2, 2), off(RulePoint.CLASSIC_MISS_PENALTY)))
    }

    @Test
    fun `classic, a missed zero bid costs nothing without its penalty`() {
        assertEquals(-50.0, score(ScoringMode.CLASSIC, player(1, 0, 1)))
        assertEquals(0.0, score(ScoringMode.CLASSIC, player(1, 0, 1), off(RulePoint.CLASSIC_ZERO_MISS_PENALTY)))
        // Only the zero bid: another missed bid keeps its penalty.
        assertEquals(-20.0, score(ScoringMode.CLASSIC, player(1, 3, 1), off(RulePoint.CLASSIC_ZERO_MISS_PENALTY)))
    }

    @Test
    fun `classic, the bonuses can count on a missed bid`() {
        assertEquals(-10.0, score(ScoringMode.CLASSIC, player(1, 3, 2, twoPirates)))
        assertEquals(
            50.0,
            score(ScoringMode.CLASSIC, player(1, 3, 2, twoPirates), off(RulePoint.CLASSIC_BONUS_ONLY_ON_SUCCESS)),
        )
    }

    @Test
    fun `rascal, a glancing blow can keep no bonus`() {
        // 5 cards, missed by one: 5 x 5 and half of 60.
        assertEquals(55.0, score(ScoringMode.RASCAL, player(1, 3, 2, twoPirates)))
        assertEquals(
            25.0,
            score(ScoringMode.RASCAL, player(1, 3, 2, twoPirates), off(RulePoint.RASCAL_GLANCING_HALF_BONUS)),
        )
        // A direct hit keeps all its bonuses.
        assertEquals(
            110.0,
            score(ScoringMode.RASCAL, player(1, 2, 2, twoPirates), off(RulePoint.RASCAL_GLANCING_HALF_BONUS)),
        )
    }

    @Test
    fun `rascal, without glancing blows a bid missed by one scores nothing`() {
        assertEquals(0.0, score(ScoringMode.RASCAL, player(1, 3, 2, twoPirates), off(RulePoint.RASCAL_GLANCING_POINTS)))
    }

    @Test
    fun `a point is off when its parent is off, whatever its own choice`() {
        val rules = off(RulePoint.RASCAL_GLANCING_POINTS)
        assertFalse(rules.isOn(RulePoint.RASCAL_GLANCING_HALF_BONUS))
        assertEquals(
            rules.offIn(ScoringMode.RASCAL),
            listOf(RulePoint.RASCAL_GLANCING_POINTS, RulePoint.RASCAL_GLANCING_HALF_BONUS),
        )
    }

    @Test
    fun `a capture bonus turned off stays listed but is worth nothing`() {
        val rules = off(RulePoint.BONUS_PIRATE_BY_SKULL_KING)
        val breakdown = RoundScorer.scorePlayer(ScoringMode.CLASSIC, 5, player(1, 2, 2, twoPirates), 0, rules = rules)
        assertEquals(40.0, breakdown.total)
        assertEquals(BonusLine(BonusType.PIRATE_BY_SKULL_KING, 2, 0), breakdown.bonusLines.single())
        // Another bonus still counts.
        val black = player(1, 1, 1, Bonus(black14 = 1))
        assertEquals(40.0, score(ScoringMode.CLASSIC, black, rules))
    }

    @Test
    fun `every capture bonus has its rule point`() {
        val withPoint = RulePoint.entries.mapNotNull { it.bonus }.toSet()
        assertEquals(BonusType.entries.toSet(), withPoint)
    }

    private fun lootRound(rules: HouseRules, winnerTricks: Int) = RoundScorer.scoreRound(
        mode = ScoringMode.CLASSIC,
        cardsDealt = 5,
        inputs = listOf(player(1, 1, 1), player(2, 2, winnerTricks)),
        loots = listOf(LootPair(lootPlayerId = 1, trickWinnerId = 2)),
        rules = rules,
    ).mapValues { it.value.total }

    @Test
    fun `the Loot alliance can score nothing`() {
        assertEquals(mapOf(1L to 40.0, 2L to 60.0), lootRound(HouseRules.OFFICIAL, winnerTricks = 2))
        assertEquals(mapOf(1L to 20.0, 2L to 40.0), lootRound(off(RulePoint.LOOT_ALLIANCE), winnerTricks = 2))
    }

    @Test
    fun `the Loot can score on its player's own made bid`() {
        // The winner misses: officially nobody scores the Loot.
        assertEquals(mapOf(1L to 20.0, 2L to -10.0), lootRound(HouseRules.OFFICIAL, winnerTricks = 3))
        // Custom rules: the Loot player made their bid and scores it, the winner still does not.
        assertEquals(mapOf(1L to 40.0, 2L to -10.0), lootRound(off(RulePoint.LOOT_BOTH_BIDS), winnerTricks = 3))
    }

    @Test
    fun `the Rascal wager can be lost or won without the other`() {
        val made = player(1, 2, 2, wager = 20)
        val missed = player(1, 2, 3, wager = 20)
        assertEquals(-30.0, score(ScoringMode.CLASSIC, missed))
        assertEquals(-10.0, score(ScoringMode.CLASSIC, missed, off(RulePoint.RASCAL_WAGER_LOSS)))
        assertEquals(60.0, score(ScoringMode.CLASSIC, made, off(RulePoint.RASCAL_WAGER_LOSS)))
        // No win: the wager scores nothing either way.
        assertEquals(40.0, score(ScoringMode.CLASSIC, made, off(RulePoint.RASCAL_WAGER_WIN)))
        assertEquals(-10.0, score(ScoringMode.CLASSIC, missed, off(RulePoint.RASCAL_WAGER_WIN)))
    }

    @Test
    fun `the points of a mode do nothing in another mode`() {
        val glancing = off(RulePoint.RASCAL_GLANCING_POINTS)
        assertEquals(-10.0, score(ScoringMode.CLASSIC, player(1, 3, 2), glancing))
        assertTrue(glancing.offIn(ScoringMode.CLASSIC).isEmpty())
    }

    @Test
    fun `the rules are stored by name, an unknown name is ignored`() {
        val rules = off(RulePoint.BONUS_SEVEN, RulePoint.CLASSIC_MISS_PENALTY)
        assertEquals("CLASSIC_MISS_PENALTY,BONUS_SEVEN", rules.encode())
        assertEquals(rules, HouseRules.decode(rules.encode()))
        assertEquals(HouseRules(setOf(RulePoint.BONUS_SEVEN)), HouseRules.decode("BONUS_SEVEN,REMOVED_POINT"))
        assertEquals(HouseRules.OFFICIAL, HouseRules.decode(""))
        assertEquals(HouseRules.OFFICIAL, HouseRules.decode(null))
    }
}
