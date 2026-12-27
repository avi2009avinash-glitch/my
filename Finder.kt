package com.avinash.mydevice

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper

/** Hot-cold signal (BLE RSSI) and find sound. */
class Finder(private val c: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private val audio = c.getSystemService(AudioManager::class.java)
    private var gatt: BluetoothGatt? = null
    private var scan: ScanCallback? = null
    private var player: MediaPlayer? = null
    private var oldVolume = -1

    fun startSignal(d: BluetoothDevice, onRssi: (Int) -> Unit) {
        stopSignal()
        try {
            val callback = object : ScanCallback() {
                override fun onScanResult(type: Int, r: ScanResult) {
                    if (r.device.address == d.address || r.scanRecord?.deviceName == Bt.name(c, d)) {
                        handler.post { onRssi(r.rssi) }
                    }
                }
            }
            c.getSystemService(BluetoothManager::class.java).adapter.bluetoothLeScanner?.startScan(callback)
            scan = callback
            gatt = d.connectGatt(c, false, object : BluetoothGattCallback() {
                override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) {
                    if (state == BluetoothProfile.STATE_CONNECTED) poll(g)
                }

                override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) {
                    if (status == BluetoothGatt.GATT_SUCCESS) handler.post { onRssi(rssi) }
                }
            }, BluetoothDevice.TRANSPORT_LE)
        } catch (e: SecurityException) {
            stopSignal()
        }
    }

    private fun poll(g: BluetoothGatt) {
        handler.post(object : Runnable {
            override fun run() {
                if (gatt !== g) return
                try {
                    g.readRemoteRssi()
                } catch (e: SecurityException) {
                    return
                }
                handler.postDelayed(this, 1000)
            }
        })
    }

    fun stopSignal() {
        try {
            scan?.let {
                c.getSystemService(BluetoothManager::class.java).adapter.bluetoothLeScanner?.stopScan(it)
            }
            gatt?.close()
        } catch (e: SecurityException) {
            // permission poiduchu
        }
        scan = null
        gatt = null
    }

    /** Plays only when this device is a connected audio output. */
    fun ring(d: BluetoothDevice): Boolean {
        stopSound()
        val output = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
            (it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) &&
                ((Build.VERSION.SDK_INT >= 28 && it.address == d.address) ||
                    it.productName.toString() == Bt.name(c, d))
        } ?: return false
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
        val p = MediaPlayer.create(c, R.raw.tick, attrs, audio.generateAudioSessionId()) ?: return false
        if (Build.VERSION.SDK_INT >= 28) p.setPreferredDevice(output)
        p.isLooping = true
        oldVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        var volume = max / 4
        player = p
        handler.post(object : Runnable {
            override fun run() {
                if (player !== p) return
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0)
                volume = minOf(max, volume + maxOf(1, max / 8))
                handler.postDelayed(this, 1000)
            }
        })
        p.start()
        return true
    }

    fun stopSound() {
        player?.release()
        player = null
        if (oldVolume >= 0) audio.setStreamVolume(AudioManager.STREAM_MUSIC, oldVolume, 0)
        oldVolume = -1
    }
}
