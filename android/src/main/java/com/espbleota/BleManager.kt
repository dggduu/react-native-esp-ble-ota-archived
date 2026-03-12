package com.espbleota

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log

class BleManager(private val context: Context) {
    private val adapter: BluetoothAdapter? by lazy {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        manager.adapter
    }

    @SuppressLint("MissingPermission")
    fun scan(callback: (List<Map<String, Any>>) -> Unit) {
        val scanner = adapter?.bluetoothLeScanner
        if (adapter == null || !adapter!!.isEnabled || scanner == null) {
            callback(emptyList())
            return
        }

        // Key 是 MAC 地址
        val results = HashMap<String, Map<String, Any>>()

        val scanCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device
                val address = device.address ?: return
                val scanRecord = result.scanRecord

                val existingData = results[address] ?: emptyMap()

                // 解析当前包的 UUIDs
                val currentUuids = scanRecord?.serviceUuids?.map { it.toString() } ?: emptyList()
                val combinedUuids = ((existingData["uuids"] as? List<*>)?.map { it.toString() } ?: emptyList())
                    .toMutableSet().apply { addAll(currentUuids) }.toList()

                // 解析当前包的厂商数据
                val manufacturerDataMap = ((existingData["manufacturerData"] as? Map<*, *>)
                    ?.mapKeys { it.key.toString() }
                    ?.mapValues { it.value.toString() } ?: emptyMap()).toMutableMap()

                scanRecord?.manufacturerSpecificData?.let { manuData ->
                    for (i in 0 until manuData.size()) {
                        val key = manuData.keyAt(i).toString()
                        val value = manuData.valueAt(i)
                        manufacturerDataMap[key] = Base64.encodeToString(value, Base64.NO_WRAP)
                    }
                }

                results[address] = mapOf(
                    "name" to (device.name ?: existingData["name"] ?: "Unknown"),
                    "address" to address,
                    "rssi" to result.rssi,
                    "uuids" to combinedUuids,
                    "manufacturerData" to manufacturerDataMap
                )
            }
        }

        try {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setLegacy(false) // 支持蓝牙 5.0 扩展广播
                .build()

            scanner.startScan(null, settings, scanCallback)

            // 扫描 3 秒后停止并返回给 JS
            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    scanner.stopScan(scanCallback)
                } catch (e: Exception) {}
                callback(results.values.toList())
            }, 3000)
        } catch (e: SecurityException) {
            Log.e("BleManager", "Permission denied: ${e.message}")
            callback(emptyList())
        }
    }
}
