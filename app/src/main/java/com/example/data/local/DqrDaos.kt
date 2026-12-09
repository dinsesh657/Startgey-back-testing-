package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DatasetDao {
    @Query("SELECT * FROM datasets ORDER BY isBundled DESC, createdAtMs DESC")
    fun observeAll(): Flow<List<DatasetEntity>>

    @Query("SELECT * FROM datasets ORDER BY isBundled DESC, createdAtMs DESC")
    suspend fun getAllOnce(): List<DatasetEntity>

    @Query("SELECT * FROM datasets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DatasetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DatasetEntity)

    @Query("DELETE FROM datasets WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface StrategyRuleDao {
    @Query("SELECT * FROM strategy_rules")
    fun observeAll(): Flow<List<StrategyRuleEntity>>

    @Query("SELECT * FROM strategy_rules WHERE strategyId = :strategyId LIMIT 1")
    suspend fun getById(strategyId: String): StrategyRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: StrategyRuleEntity)

    @Query("DELETE FROM strategy_rules WHERE strategyId = :strategyId")
    suspend fun deleteById(strategyId: String)
}

@Dao
interface BacktestRunDao {
    @Query("SELECT * FROM backtest_runs ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<BacktestRunEntity>>

    @Query("SELECT * FROM backtest_runs WHERE strategyId = :strategyId ORDER BY timestampMs DESC")
    fun observeByStrategy(strategyId: String): Flow<List<BacktestRunEntity>>

    @Query("SELECT * FROM backtest_runs WHERE runId = :runId LIMIT 1")
    suspend fun getById(runId: String): BacktestRunEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(runs: List<BacktestRunEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(run: BacktestRunEntity)

    @Query("DELETE FROM backtest_runs WHERE runId = :runId")
    suspend fun deleteById(runId: String)

    @Query("DELETE FROM backtest_runs")
    suspend fun clearAll()
}

@Dao
interface BacktestJobDao {
    @Query("SELECT * FROM backtest_jobs ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<BacktestJobEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(job: BacktestJobEntity)

    @Query("SELECT * FROM backtest_jobs WHERE statusName IN ('PAUSED', 'RUNNING', 'QUEUED') ORDER BY updatedAtMs DESC LIMIT 1")
    suspend fun getActiveOrPausedJob(): BacktestJobEntity?
}

@Dao
interface AiReportDao {
    @Query("SELECT * FROM ai_reports ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<AiReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(report: AiReportEntity)
}
