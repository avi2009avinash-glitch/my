package com.avinash.mydevice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Bt {
    fun prefs(c: Context) = c.getSharedPreferences("mydevice", Context.MODE_PRIVATE)

    fun allowed(c: Context) = Build.VERSION.SDK_INT < 31 ||
        c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun paired(c: Context): List<BluetoothDevice> {
        if (!allowed(c)) return emptyList()
        val adapter = c.getSystemService(BluetoothManager::class.java).adapter ?: return emptyList()
        return adapter.bondedDevices?.toList() ?: emptyList()
    }

    fun name(c: Context, d: BluetoothDevice): String =
        if (allowed(c)) d.name ?: d.address else d.address

    // Hidden Android methods: some phones may not allow them.
    fun connected(c: Context, d: BluetoothDevice): Boolean = try {
        d.javaClass.getMethod("isConnected").invoke(d) as Boolean
    } catch (e: Exception) {
        prefs(c).getBoolean("on_" + d.address, false)
    }

    fun battery(d: BluetoothDevice): Int = try {
        d.javaClass.getMethod("getBatteryLevel").invoke(d) as Int
    } catch (e: Exception) {
        -1
    }

    fun history(c: Context, key: String): List<String> =
        (prefs(c).getString(key, "") ?: "").split("\n").filter { it.isNotEmpty() }

    fun addHistory(c: Context, key: String, line: String) {
        val list = (listOf(line) + history(c, key)).take(50)
        prefs(c).edit().putString(key, list.joinToString("\n")).apply()
    }

    fun now(): String = SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(Date())

    fun saveLocation(c: Context) {
        try {
            val lm = c.getSystemService(LocationManager::class.java)
            val best = lm.getProviders(true)
                .mapNotNull { lm.getLastKnownLocation(it) }
                .maxByOrNull { it.time } ?: return
            prefs(c).edit().putString("lastLoc", "${best.latitude},${best.longitude}").apply()
        } catch (e: SecurityException) {
            // Permission illa: pazhaya idam appadiye irukkum
        }
    }

    fun mapIntent(loc: String, label: String) =
        Intent(Intent.ACTION_VIEW, Uri.parse("geo:$loc?q=$loc(${Uri.encode(label)})"))

    fun notify(c: Context, id: Int, title: String, text: String, open: Intent? = null) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel("alerts", "Device alerts", NotificationManager.IMPORTANCE_HIGH)
        channel.setSound(
            Uri.parse("android.resource://${c.packageName}/${R.raw.tick}"),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
        )
        nm.createNotificationChannel(channel)
        val tap = PendingIntent.getActivity(
            c, id, open ?: Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val note = Notification.Builder(c, "alerts")
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        nm.notify(id, note)
    }

    fun lowBatteryCheck(c: Context, d: BluetoothDevice) {
        val level = battery(d)
        val key = "low_" + d.address
        if (level in 0..20) {
            if (!prefs(c).getBoolean(key, false)) {
                notify(c, d.address.hashCode() + 1, "Low battery", "${name(c, d)}: $level%")
                prefs(c).edit().putBoolean(key, true).apply()
            }
        } else if (level > 20) {
            prefs(c).edit().putBoolean(key, false).apply()
        }
    }
}
