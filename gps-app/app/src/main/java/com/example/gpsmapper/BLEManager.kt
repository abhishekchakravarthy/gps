package com.example.gpsmapper

import android.Manifest
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.util.Log
import androidx.core.app.ActivityCompat
import java.util.*

class BLEManager(
    private val context: Context,
    var onDeviceFound: (ScanResult) -> Unit, // Pass the full ScanResult
    private val onConnectionStateChanged: (Boolean) -> Unit,
    private val onGpsDataReceived: (String) -> Unit,
    private val onError: (String) -> Unit
) {

    companion object {
        private const val TAG = "BLEManager"
        // Using the same UUIDs from the reference project
        private val SERVICE_UUID: UUID = UUID.fromString("4fafc201-1fb5-459e-8fcc-c5c9c331914b")
        private val CHARACTERISTIC_UUID: UUID = UUID.fromString("beb5483e-36e1-4688-b7f5-ea07361b26a8")
        private val CLIENT_CHARACTERISTIC_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothManager.adapter
    }

    private val bleScanner by lazy { bluetoothAdapter?.bluetoothLeScanner }
    private var bluetoothGatt: BluetoothGatt? = null
    private var isScanning = false
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private val handler = Handler(Looper.getMainLooper())

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            super.onScanResult(callbackType, result)
            onDeviceFound(result)
        }

        override fun onScanFailed(errorCode: Int) {
            super.onScanFailed(errorCode)
            onError("Scan failed with error code: $errorCode")
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val deviceAddress = gatt.device.address
            if (status == BluetoothGatt.GATT_SUCCESS) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    Log.d(TAG, "Successfully connected to $deviceAddress")
                    bluetoothGatt = gatt
                    handler.post { gatt.discoverServices() }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    Log.d(TAG, "Successfully disconnected from $deviceAddress")
                    gatt.close()
                    onConnectionStateChanged(false)
                }
            } else {
                Log.w(TAG, "Error $status encountered for $deviceAddress! Disconnecting...")
                gatt.close()
                onError("GATT Error: $status")
                onConnectionStateChanged(false)
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val service = gatt.getService(SERVICE_UUID)
                val characteristic = service?.getCharacteristic(CHARACTERISTIC_UUID)
                if (characteristic != null) {
                    writeCharacteristic = characteristic
                    gatt.setCharacteristicNotification(characteristic, true)
                    val descriptor = characteristic.getDescriptor(CLIENT_CHARACTERISTIC_CONFIG)
                    descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    gatt.writeDescriptor(descriptor)
                    onConnectionStateChanged(true)
                } else {
                    onError("GPS characteristic not found")
                }
            } else {
                onError("Service discovery failed with status: $status")
            }
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (characteristic.uuid == CHARACTERISTIC_UUID) {
                val receivedData = characteristic.value.toString(Charsets.UTF_8)
                Log.d(TAG, "📨 Received from ESP32: $receivedData")
                onGpsDataReceived(receivedData)
            }
        }
    }

    fun startScan() {
        if (isScanning) return
        
        // Create scan filter for ESP32 devices
        val scanFilter = ScanFilter.Builder()
            .setDeviceName("ESP32-GPS-Tracker")
            .build()
        
        val scanSettings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        
        // Start scan with filter for ESP32 devices
        bleScanner?.startScan(listOf(scanFilter), scanSettings, scanCallback)
        isScanning = true
    }

    fun stopScan() {
        if (!isScanning) return
        bleScanner?.stopScan(scanCallback)
        isScanning = false
    }

    fun connect(device: BluetoothDevice) {
        Log.d(TAG, "BLEManager: Attempting to connect to device: ${device.name} (${device.address})")
        val gatt = device.connectGatt(context, false, gattCallback)
        Log.d(TAG, "BLEManager: connectGatt returned: $gatt")
    }

    fun disconnect() {
        bluetoothGatt?.disconnect()
    }

    fun sendMessage(message: String) {
        if (bluetoothGatt != null && writeCharacteristic != null) {
            writeCharacteristic?.value = message.toByteArray()
            val success = bluetoothGatt?.writeCharacteristic(writeCharacteristic) ?: false
            Log.d(TAG, "Sending message: $message, Success: $success")
        } else {
            Log.e(TAG, "Cannot send message - not connected or characteristic not found")
        }
    }
    
    fun isConnected(): Boolean {
        return bluetoothGatt != null
    }
}
