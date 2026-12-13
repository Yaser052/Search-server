package com.globalstratumhunter.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    CoinEntity::class,
    PoolEntity::class,
    EndpointEntity::class,
    SourceEntity::class,
    BenchmarkEntity::class,
    DiscoveryHistoryEntity::class,
    EndpointHistoryEntity::class
  ],
  version = 1,
  exportSchema = false
)
abstract class StratumHunterDatabase : RoomDatabase() {
  abstract fun coinDao(): CoinDao
  abstract fun poolDao(): PoolDao
  abstract fun endpointDao(): EndpointDao
  abstract fun sourceDao(): SourceDao
  abstract fun benchmarkDao(): BenchmarkDao
  abstract fun discoveryHistoryDao(): DiscoveryHistoryDao
  abstract fun endpointHistoryDao(): EndpointHistoryDao

  companion object {
    @Volatile
    private var INSTANCE: StratumHunterDatabase? = null

    fun getInstance(context: Context): StratumHunterDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          StratumHunterDatabase::class.java,
          "global_stratum_hunter.db"
        ).build().also { INSTANCE = it }
      }
    }
  }
}
