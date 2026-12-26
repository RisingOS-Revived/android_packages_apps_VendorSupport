/*
 * Copyright (c) 2026 Rising Revived Android Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.settings.utils

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.storage.StorageManager
import android.text.SpannableString
import android.text.Spanned
import android.text.format.Formatter
import android.text.style.LineHeightSpan
import android.util.AttributeSet
import android.util.Log
import android.view.View
import android.widget.TextView
import com.android.settings.R
import com.android.settingslib.deviceinfo.PrivateStorageInfo
import com.android.settingslib.deviceinfo.StorageManagerVolumeProvider
import com.android.settingslib.widget.LayoutPreference
import java.text.NumberFormat
import kotlin.math.roundToInt

/** Battery and storage cards of the Rising Style. Same data as [SystemStatsPreference]. */
class HomeStatsPreference(context: Context, attrs: AttributeSet) : LayoutPreference(context, attrs) {

    companion object {
        private const val TAG = "HomeStatsPreference"
        private const val NO_VALUE = "--"
    }

    private val batteryNumber: TextView = findViewById(R.id.home_battery_number)
    private val batteryUnit: TextView = findViewById(R.id.home_battery_unit)
    private val batteryBar: HomeBarView = findViewById(R.id.home_battery_bar)
    private val batteryState: TextView = findViewById(R.id.home_battery_start)
    private val batteryTemperature: TextView = findViewById(R.id.home_battery_end)
    private val storageNumber: TextView = findViewById(R.id.home_storage_number)
    private val storageUnit: TextView = findViewById(R.id.home_storage_unit)
    private val storageBar: HomeBarView = findViewById(R.id.home_storage_bar)
    private val storageUsed: TextView = findViewById(R.id.home_storage_start)
    private val storageTotal: TextView = findViewById(R.id.home_storage_end)

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (Intent.ACTION_BATTERY_CHANGED == intent.action) {
                updateBatteryInfo(intent)
            }
        }
    }

    init {
        findViewById<View>(R.id.home_battery_card).setOnClickListener {
            context.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
        }
        findViewById<View>(R.id.home_storage_card).setOnClickListener {
            context.startActivity(
                Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
            )
        }
        updateStorageInfo()
    }

    /** From 0 (empty) to 1 (real value). Both bars always move together. */
    fun setBarFill(fill: Float) {
        batteryBar.fill = fill
        storageBar.fill = fill
    }

    /** The room of the number has always the same height, whatever the font of the system is. */
    private fun number(text: CharSequence) = SpannableString(text).apply {
        val height = context.resources.getDimensionPixelSize(R.dimen.home_card_number_line)
        setSpan(LineHeightSpan.Standard(height), 0, length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
    }

    private fun updateBatteryInfo(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val percentage = level * 100 / scale.toFloat()
        val temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)

        batteryNumber.text = number(
            NumberFormat.getIntegerInstance().format(percentage.roundToInt())
        )
        batteryUnit.text = "%"
        batteryBar.value = percentage / 100
        batteryTemperature.text = String.format("%.1f °C", temperature)
        batteryState.text = context.getString(
            when (status) {
                BatteryManager.BATTERY_STATUS_FULL -> R.string.home_battery_full
                BatteryManager.BATTERY_STATUS_CHARGING -> R.string.home_battery_charging
                else -> R.string.home_battery_discharging
            }
        )
    }

    private fun updateStorageInfo() {
        try {
            val storageManager = context.getSystemService(StorageManager::class.java)
            val info = PrivateStorageInfo.getPrivateStorageInfo(
                StorageManagerVolumeProvider(storageManager)
            )
            val used = info.totalBytes - info.freeBytes
            val free = Formatter.formatBytes(
                context.resources, info.freeBytes, Formatter.FLAG_SHORTER
            )

            storageNumber.text = number(free.value)
            storageUnit.text = context.getString(R.string.home_storage_free, free.units)
            storageBar.value = used.toFloat() / info.totalBytes
            storageUsed.text = context.getString(
                R.string.home_storage_used, Formatter.formatShortFileSize(context, used)
            )
            storageTotal.text = context.getString(
                R.string.home_storage_total,
                Formatter.formatShortFileSize(context, info.totalBytes)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error calculating storage info", e)
            storageNumber.text = number(NO_VALUE)
            storageUnit.text = ""
            storageBar.value = 0f
            storageUsed.text = NO_VALUE
            storageTotal.text = NO_VALUE
        }
    }

    override fun onAttached() {
        super.onAttached()
        context.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    override fun onDetached() {
        super.onDetached()
        try {
            context.unregisterReceiver(batteryReceiver)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Battery receiver not registered", e)
        }
    }
}
