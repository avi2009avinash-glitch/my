package com.avinash.mydevice

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BtReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(c: Context, intent: Intent) {
        val d = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
        val on = when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> true
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
            else -> return
        }
        val name = Bt.name(c, d)
        Bt.prefs(c).edit().putBoolean("on_" + d.address, on).apply()
        Bt.addHistory(c, "devices", "$name ${if (on) "connected" else "disconnected"} - ${Bt.now()}")
        if (on) {
            Bt.lowBatteryCheck(c, d)
        } else {
            Bt.saveLocation(c)
            val loc = Bt.prefs(c).getString("lastLoc", null)
            if (loc != null) Bt.addHistory(c, "locations", "$name - ${Bt.now()}|$loc")
            Bt.notify(
                c, d.address.hashCode(), "$name disconnected",
                if (loc != null) "Marandhutteengala? Thottu map paarunga" else "Marandhutteengala?",
                loc?.let { Bt.mapIntent(it, name) }
            )
        }
        DeviceWidget.refresh(c)
    }
}
