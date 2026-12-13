package com.globalstratumhunter.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CoinDao {
  @Query("SELECT * FROM coins ORDER BY symbol ASC")
  fun observeAll(): Flow<List<CoinEntity>>

  @Query("SELECT * FROM coins")
  suspend fun getAllOnce(): List<CoinEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(coins: List<CoinEntity>)

  @Query("DELETE FROM coins")
  suspend fun clearAll()
}

@Dao
interface PoolDao {
  @Query("SELECT * FROM mining_pools ORDER BY name ASC")
  fun observeAll(): Flow<List<PoolEntity>>

  @Query("SELECT * FROM mining_pools")
  suspend fun getAllOnce(): List<PoolEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(pools: List<PoolEntity>)

  @Query("DELETE FROM mining_pools")
  suspend fun clearAll()
}

@Dao
interface EndpointDao {
  @Query("SELECT * FROM stratum_endpoints ORDER BY discoveryDate DESC")
  fun observeAll(): Flow<List<EndpointEntity>>

  @Query("SELECT * FROM stratum_endpoints WHERE isFavorite = 1 ORDER BY lastVerifiedDate DESC")
  fun observeFavorites(): Flow<List<EndpointEntity>>

  @Query("SELECT * FROM stratum_endpoints")
  suspend fun getAllOnce(): List<EndpointEntity>

  @Query("SELECT * FROM stratum_endpoints WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): EndpointEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(endpoint: EndpointEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(endpoints: List<EndpointEntity>)

  @Query("UPDATE stratum_endpoints SET isFavorite = :favorite WHERE id = :id")
  suspend fun setFavorite(id: String, favorite: Boolean)

  @Query("DELETE FROM stratum_endpoints")
  suspend fun clearAll()
}

@Dao
interface SourceDao {
  @Query("SELECT * FROM discovery_sources ORDER BY reliabilityScore DESC, name ASC")
  fun observeAll(): Flow<List<SourceEntity>>

  @Query("SELECT * FROM discovery_sources")
  suspend fun getAllOnce(): List<SourceEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(sources: List<SourceEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(source: SourceEntity)

  @Query("DELETE FROM discovery_sources")
  suspend fun clearAll()
}

@Dao
interface BenchmarkDao {
  @Query("SELECT * FROM benchmarks ORDER BY timestamp DESC")
  fun observeAll(): Flow<List<BenchmarkEntity>>

  @Query("SELECT * FROM benchmarks WHERE endpointId = :endpointId ORDER BY timestamp DESC LIMIT 1")
  suspend fun getLatestForEndpoint(endpointId: String): BenchmarkEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(benchmark: BenchmarkEntity)

  @Query("DELETE FROM benchmarks")
  suspend fun clearAll()
}

@Dao
interface DiscoveryHistoryDao {
  @Query("SELECT * FROM discovery_history ORDER BY startedAt DESC")
  fun observeAll(): Flow<List<DiscoveryHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(record: DiscoveryHistoryEntity)

  @Query("DELETE FROM discovery_history")
  suspend fun clearAll()
}

@Dao
interface EndpointHistoryDao {
  @Query("SELECT * FROM endpoint_history ORDER BY timestamp DESC LIMIT 500")
  fun observeRecent(): Flow<List<EndpointHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(record: EndpointHistoryEntity)

  @Query("DELETE FROM endpoint_history")
  suspend fun clearAll()
}
