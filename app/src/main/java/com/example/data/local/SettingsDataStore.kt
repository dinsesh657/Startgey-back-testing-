package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.BacktestConfig
import com.example.domain.model.MarketRegimeConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "dqr_settings")

data class AppSettings(
    val backtestConfig: BacktestConfig = BacktestConfig(),
    val regimeConfig: MarketRegimeConfig = MarketRegimeConfig(),
    val autoRerunOnImport: Boolean = true,
    val defaultHindiReport: Boolean = true
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val INITIAL_CAPITAL = doublePreferencesKey("initial_capital")
        val POSITION_SIZE_PCT = doublePreferencesKey("position_size_pct")
        val COMMISSION_BPS = doublePreferencesKey("commission_bps")
        val SLIPPAGE_BPS = doublePreferencesKey("slippage_bps")
        val SPREAD_BPS = doublePreferencesKey("spread_bps")
        val FUNDING_BPS_DAY = doublePreferencesKey("funding_bps_day")
        val USE_SL_TP = booleanPreferencesKey("use_sl_tp")
        val ALLOW_SHORT = booleanPreferencesKey("allow_short")
        val ADX_STRONG = doublePreferencesKey("adx_strong")
        val ADX_WEAK = doublePreferencesKey("adx_weak")
        val HIGH_VOL_PCT = doublePreferencesKey("high_vol_pct")
        val LOW_VOL_PCT = doublePreferencesKey("low_vol_pct")
        val BREAKOUT_LOOKBACK = intPreferencesKey("breakout_lookback")
        val AUTO_RERUN_IMPORT = booleanPreferencesKey("auto_rerun_import")
        val HINDI_REPORT = booleanPreferencesKey("hindi_report")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            backtestConfig = BacktestConfig(
                initialCapital = prefs[Keys.INITIAL_CAPITAL] ?: 100_000.0,
                positionSizePct = prefs[Keys.POSITION_SIZE_PCT] ?: 25.0,
                commissionBps = prefs[Keys.COMMISSION_BPS] ?: 5.0,
                slippageBps = prefs[Keys.SLIPPAGE_BPS] ?: 3.0,
                spreadBps = prefs[Keys.SPREAD_BPS] ?: 2.0,
                fundingBpsPerDay = prefs[Keys.FUNDING_BPS_DAY] ?: 1.5,
                useStopLossTakeProfit = prefs[Keys.USE_SL_TP] ?: true,
                allowShorting = prefs[Keys.ALLOW_SHORT] ?: true
            ),
            regimeConfig = MarketRegimeConfig(
                adxStrongThreshold = prefs[Keys.ADX_STRONG] ?: 25.0,
                adxWeakThreshold = prefs[Keys.ADX_WEAK] ?: 18.0,
                highVolPercentile = prefs[Keys.HIGH_VOL_PCT] ?: 0.75,
                lowVolPercentile = prefs[Keys.LOW_VOL_PCT] ?: 0.25,
                breakoutLookback = prefs[Keys.BREAKOUT_LOOKBACK] ?: 20
            ),
            autoRerunOnImport = prefs[Keys.AUTO_RERUN_IMPORT] ?: true,
            defaultHindiReport = prefs[Keys.HINDI_REPORT] ?: true
        )
    }

    suspend fun updateSettings(settings: AppSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.INITIAL_CAPITAL] = settings.backtestConfig.initialCapital
            prefs[Keys.POSITION_SIZE_PCT] = settings.backtestConfig.positionSizePct
            prefs[Keys.COMMISSION_BPS] = settings.backtestConfig.commissionBps
            prefs[Keys.SLIPPAGE_BPS] = settings.backtestConfig.slippageBps
            prefs[Keys.SPREAD_BPS] = settings.backtestConfig.spreadBps
            prefs[Keys.FUNDING_BPS_DAY] = settings.backtestConfig.fundingBpsPerDay
            prefs[Keys.USE_SL_TP] = settings.backtestConfig.useStopLossTakeProfit
            prefs[Keys.ALLOW_SHORT] = settings.backtestConfig.allowShorting
            prefs[Keys.ADX_STRONG] = settings.regimeConfig.adxStrongThreshold
            prefs[Keys.ADX_WEAK] = settings.regimeConfig.adxWeakThreshold
            prefs[Keys.HIGH_VOL_PCT] = settings.regimeConfig.highVolPercentile
            prefs[Keys.LOW_VOL_PCT] = settings.regimeConfig.lowVolPercentile
            prefs[Keys.BREAKOUT_LOOKBACK] = settings.regimeConfig.breakoutLookback
            prefs[Keys.AUTO_RERUN_IMPORT] = settings.autoRerunOnImport
            prefs[Keys.HINDI_REPORT] = settings.defaultHindiReport
        }
    }
}
