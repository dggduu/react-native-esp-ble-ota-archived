package com.espbleota

import android.annotation.SuppressLint
import android.bluetooth.*
import android.util.Log
import com.facebook.react.bridge.*
import com.facebook.react.modules.core.DeviceEventManagerModule
import com.espressif.bleota.android.*
import com.espressif.bleota.android.message.*
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class EspBleOtaModule(reactContext: ReactApplicationContext) : NativeEspBleOtaSpec(reactContext) {
    private var client: BleOTAClient? = null
    private val finished = AtomicBoolean(false)

    // 进度统计变量
    private var sentBytes = 0
    private var totalBytes = 0
    private var lastUpdateTimestamp = 0L

    companion object {
        const val NAME = "EspBleOta"
        private const val TAG = "EspBleOtaModule"
        private const val PROGRESS_EVENT = "BleOtaProgress"
        private const val STATUS_EVENT = "BleOtaStatus"
        private const val UPDATE_INTERVAL_MS = 100L // 限制 RN 事件频率，每 100ms 更新一次
    }

    override fun getName() = NAME

    override fun scanDevices(promise: Promise) {
        BleManager(reactApplicationContext).scan {
            promise.resolve(Arguments.makeNativeArray(it))
        }
    }

    override fun connect(address: String, promise: Promise) {
        try {
            val device = BluetoothAdapter.getDefaultAdapter().getRemoteDevice(address)
            promise.resolve(device != null)
        } catch (e: Exception) { promise.resolve(false) }
    }

    @SuppressLint("MissingPermission")
    override fun startOta(address: String, firmwarePath: String, useForeground: Boolean, enableCrc: Boolean, promise: Promise) {
        val file = File(firmwarePath)
        if (!file.exists()) {
            return promise.reject("ERR", "File not found: $firmwarePath")
        }

        // 初始化进度数据
        totalBytes = file.length().toInt()
        sentBytes = 0
        lastUpdateTimestamp = 0L
        finished.set(false)

        val device = BluetoothAdapter.getDefaultAdapter().getRemoteDevice(address)
        client?.close()

        val binData = file.readBytes()
        client = BleOTAClient(reactApplicationContext, device, binData)

        client!!.connect(object : BleOTAClient.GattCallback() {

            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                super.onConnectionStateChange(gatt, status, newState)
                val map = Arguments.createMap()
                if (newState == BluetoothGatt.STATE_CONNECTED) {
                    map.putString("status", "Connected")
                } else if (newState == BluetoothGatt.STATE_DISCONNECTED) {
                    map.putString("status", "Disconnected")
                }
                sendEvent(STATUS_EVENT, map)
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                super.onServicesDiscovered(gatt, status)
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    if (client?.recvFwChar != null && client?.commandChar != null) {
                        Log.d(TAG, "Services ready, auto-triggering OTA")
                        client?.ota()
                    } else {
                        onError(1001)
                    }
                } else {
                    onError(status)
                }
            }

            override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
                super.onCharacteristicWrite(gatt, characteristic, status)

                if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid.toString().contains("8020")) {
                    sentBytes += characteristic.value.size
                    throttledProgressUpdate()
                }
            }

            override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                super.onCharacteristicChanged(gatt, characteristic)

                if (characteristic.uuid.toString().contains("8021")) {
                    val progressFromDevice = characteristic.value[0].toInt() and 0xff
                    val map = Arguments.createMap()
                    map.putInt("progress", progressFromDevice)
                    map.putInt("sentBytes", sentBytes)
                    map.putInt("totalBytes", totalBytes)
                    sendEvent(PROGRESS_EVENT, map)
                }
            }

            override fun onOTA(msg: BleOTAMessage) {
                super.onOTA(msg)
                when (msg) {
                    is StartCommandAckMessage -> {
                        val map = Arguments.createMap()
                        map.putString("status", if (msg.status == CommandAckMessage.STATUS_ACCEPT) "StartAccepted" else "Refused")
                        sendEvent(STATUS_EVENT, map)
                    }
                    is EndCommandAckMessage -> {
                        if (msg.status == CommandAckMessage.STATUS_ACCEPT) {
                            // 结束时强制发一个 100%
                            val map = Arguments.createMap()
                            map.putInt("progress", 100)
                            sendEvent(PROGRESS_EVENT, map)

                            if (finished.compareAndSet(false, true)) {
                                promise.resolve(true)
                            }
                        }
                    }
                }
            }

            override fun onError(code: Int) {
                super.onError(code)
                if (finished.compareAndSet(false, true)) {
                    promise.reject("OTA_ERR", "Error Code: $code")
                }
            }
        })
    }

    /**
     * 节流进度更新，避免高频发包导致 RN 桥接阻塞
     */
    private fun throttledProgressUpdate() {
        val now = System.currentTimeMillis()
        if (now - lastUpdateTimestamp > UPDATE_INTERVAL_MS || sentBytes == totalBytes) {
            lastUpdateTimestamp = now
            val progress = if (totalBytes > 0) (sentBytes.toLong() * 100 / totalBytes).toInt() else 0

            val map = Arguments.createMap()
            map.putInt("progress", progress.coerceAtMost(100))
            map.putInt("sentBytes", sentBytes)
            map.putInt("totalBytes", totalBytes)
            sendEvent(PROGRESS_EVENT, map)
        }
    }

    override fun disconnect() {
        client?.close()
        client = null
    }

    override fun addListener(e: String) {}
    override fun removeListeners(c: Double) {}

    private fun sendEvent(name: String, params: WritableMap) {
        reactApplicationContext
            .getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter::class.java)
            .emit(name, params)
    }
}
