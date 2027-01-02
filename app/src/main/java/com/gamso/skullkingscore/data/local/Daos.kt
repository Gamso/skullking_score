package com.gamso.skullkingscore.data.local

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlayerDao {
    @Query("SELECT * FROM players ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<PlayerEntity>>

    @Query("SELECT * FROM players")
    suspend fun getAll(): List<PlayerEntity>

    @Query("SELECT * FROM players WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): PlayerEntity?

    @Insert
    suspend fun insert(player: PlayerEntity): Long

    @Update
    suspend fun update(player: PlayerEntity)
}

@Dao
interface GameDao {
    // --- Games ---

    @Query("SELECT * FROM games ORDER BY startedAt DESC")
    fun observeGames(): Flow<List<GameEntity>>

    @Query("SELECT * FROM games WHERE status = 'IN_PROGRESS' ORDER BY startedAt DESC LIMIT 1")
    fun observeInProgress(): Flow<GameEntity?>

    @Query("SELECT * FROM games ORDER BY startedAt DESC")
    suspend fun getAllGames(): List<GameEntity>

    @Query("SELECT * FROM games WHERE id = :gameId")
    suspend fun getGame(gameId: Long): GameEntity?

    @Insert
    suspend fun insertGame(game: GameEntity): Long

    @Update
    suspend fun updateGame(game: GameEntity)

    @Query("DELETE FROM games WHERE id = :gameId")
    suspend fun deleteGame(gameId: Long)

    // --- Players of the game ---

    @Query("SELECT * FROM game_players ORDER BY seat")
    fun observeAllGamePlayers(): Flow<List<GamePlayerEntity>>

    @Query("SELECT * FROM game_players ORDER BY seat")
    suspend fun getAllGamePlayers(): List<GamePlayerEntity>

    @Query("SELECT * FROM game_players WHERE gameId = :gameId ORDER BY seat")
    suspend fun getGamePlayers(gameId: Long): List<GamePlayerEntity>

    @Insert
    suspend fun insertGamePlayers(items: List<GamePlayerEntity>)

    @Query("UPDATE game_players SET seat = :seat WHERE gameId = :gameId AND playerId = :playerId")
    suspend fun updateSeat(gameId: Long, playerId: Long, seat: Int)

    // --- Manches ---

    @Query("SELECT * FROM rounds ORDER BY gameId, number")
    suspend fun getAllRounds(): List<RoundEntity>

    @Query("SELECT * FROM rounds WHERE gameId = :gameId ORDER BY number")
    suspend fun getRounds(gameId: Long): List<RoundEntity>

    @Query("SELECT * FROM rounds WHERE id = :roundId")
    suspend fun getRound(roundId: Long): RoundEntity?

    @Insert
    suspend fun insertRound(round: RoundEntity): Long

    @Update
    suspend fun updateRound(round: RoundEntity)

    // --- Per-player entries ---

    @Query("SELECT * FROM player_rounds")
    suspend fun getAllPlayerRounds(): List<PlayerRoundEntity>

    @Query(
        "SELECT pr.* FROM player_rounds pr INNER JOIN rounds r ON r.id = pr.roundId WHERE r.gameId = :gameId",
    )
    suspend fun getPlayerRounds(gameId: Long): List<PlayerRoundEntity>

    @Query("SELECT * FROM player_rounds WHERE roundId = :roundId AND playerId = :playerId")
    suspend fun getPlayerRound(roundId: Long, playerId: Long): PlayerRoundEntity?

    @Upsert
    suspend fun upsertPlayerRound(entry: PlayerRoundEntity)

    @Insert
    suspend fun insertPlayerRounds(entries: List<PlayerRoundEntity>)

    @Query("UPDATE player_rounds SET score = :score WHERE roundId = :roundId AND playerId = :playerId")
    suspend fun updateScore(roundId: Long, playerId: Long, score: Double)

    // --- Live events ---

    @Query("SELECT * FROM loot_links ORDER BY createdAt")
    suspend fun getAllLoots(): List<LootLinkEntity>

    @Query(
        "SELECT l.* FROM loot_links l INNER JOIN rounds r ON r.id = l.roundId " +
            "WHERE r.gameId = :gameId ORDER BY l.createdAt",
    )
    suspend fun getLoots(gameId: Long): List<LootLinkEntity>

    @Insert
    suspend fun insertLoot(loot: LootLinkEntity): Long

    /** A Loot already cancelled keeps its time. [cancelledAt] `null` brings it back. */
    @Query(
        "UPDATE loot_links SET cancelledAt = :cancelledAt " +
            "WHERE id = :id AND (cancelledAt IS NULL OR :cancelledAt IS NULL)",
    )
    suspend fun cancelLoot(id: Long, cancelledAt: Long?)

    @Query("SELECT * FROM davy_jones_captures ORDER BY createdAt")
    suspend fun getAllCaptures(): List<DavyJonesCaptureEntity>

    @Query(
        "SELECT c.* FROM davy_jones_captures c INNER JOIN rounds r ON r.id = c.roundId " +
            "WHERE r.gameId = :gameId ORDER BY c.createdAt",
    )
    suspend fun getCaptures(gameId: Long): List<DavyJonesCaptureEntity>

    @Insert
    suspend fun insertCapture(capture: DavyJonesCaptureEntity): Long

    /** A capture already cancelled keeps its time. [cancelledAt] `null` brings it back. */
    @Query(
        "UPDATE davy_jones_captures SET cancelledAt = :cancelledAt " +
            "WHERE id = :id AND (cancelledAt IS NULL OR :cancelledAt IS NULL)",
    )
    suspend fun cancelCapture(id: Long, cancelledAt: Long?)

    // --- Tricks ---

    @Query("SELECT * FROM tricks ORDER BY roundId, number")
    suspend fun getAllTricks(): List<TrickEntity>

    @Query(
        "SELECT t.* FROM tricks t INNER JOIN rounds r ON r.id = t.roundId " +
            "WHERE r.gameId = :gameId ORDER BY t.roundId, t.number",
    )
    suspend fun getTricks(gameId: Long): List<TrickEntity>

    @Query("SELECT * FROM tricks WHERE roundId = :roundId AND number = :number")
    suspend fun getTrick(roundId: Long, number: Int): TrickEntity?

    @Upsert
    suspend fun upsertTrick(trick: TrickEntity)

    @Query("DELETE FROM tricks WHERE roundId = :roundId AND number = :number")
    suspend fun deleteTrick(roundId: Long, number: Int)

    @Query(
        "UPDATE loot_links SET trickWinnerId = :winnerId " +
            "WHERE roundId = :roundId AND trickNumber = :trickNumber AND cancelledAt IS NULL",
    )
    suspend fun setLootWinner(roundId: Long, trickNumber: Int, winnerId: Long)

    // --- Totaux (cache) ---

    @Query(
        "SELECT r.gameId AS gameId, pr.playerId AS playerId, SUM(pr.score) AS total " +
            "FROM player_rounds pr INNER JOIN rounds r ON r.id = pr.roundId " +
            "WHERE r.phase = 'SCORED' GROUP BY r.gameId, pr.playerId",
    )
    fun observeTotals(): Flow<List<TotalRow>>
}
