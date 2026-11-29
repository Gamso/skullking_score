package com.gamso.skullkingscore.data.local

import androidx.room3.AutoMigration
import androidx.room3.Database
import androidx.room3.RoomDatabase

@Database(
    entities = [
        PlayerEntity::class,
        GameEntity::class,
        GamePlayerEntity::class,
        RoundEntity::class,
        PlayerRoundEntity::class,
        LootLinkEntity::class,
        DavyJonesCaptureEntity::class,
        TrickEntity::class,
    ],
    // 2: the cached score becomes a REAL (half points in Rascal scoring); Room recreates the table.
    // 3: the custom rules of each game (two columns, the existing games keep the official rules).
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class SkullKingDatabase : RoomDatabase() {
    abstract fun playerDao(): PlayerDao
    abstract fun gameDao(): GameDao

    companion object {
        const val NAME = "skullking.db"
    }
}
