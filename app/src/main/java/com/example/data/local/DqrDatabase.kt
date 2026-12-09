package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DatasetEntity::class,
        StrategyRuleEntity::class,
        BacktestRunEntity::class,
        BacktestJobEntity::class,
        AiReportEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class DqrDatabase : RoomDatabase() {
    abstract fun datasetDao(): DatasetDao
    abstract fun strategyRuleDao(): StrategyRuleDao
    abstract fun backtestRunDao(): BacktestRunDao
    abstract fun backtestJobDao(): BacktestJobDao
    abstract fun aiReportDao(): AiReportDao

    companion object {
        @Volatile
        private var INSTANCE: DqrDatabase? = null

        fun getInstance(context: Context): DqrDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DqrDatabase::class.java,
                    "dqr_strategy_intelligence.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
