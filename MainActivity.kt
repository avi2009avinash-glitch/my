package com.avinash.mydevice

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

private const val EMAIL = "avi2009avinash@gmail.com"
private const val BG = "#050A1F"
private const val CARD = "#141B3C"

class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val finder by lazy { Finder(this) }
    private var page = "splash"
    private var query = ""
    private var list: LinearLayout? = null

    private val accent: Int
        get() = Color.parseColor(Bt.prefs(this).getString("accent", "#29A9FF"))

    private val changes = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            // Manifest receiver history-a ezhudhum; inga screen mattum update
            val connected = intent.action == BluetoothDevice.ACTION_ACL_CONNECTED
            @Suppress("DEPRECATION")
            val d = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
            handler.postDelayed({
                if (d != null) {
                    Bt.lowBatteryCheck(this@MainActivity, d)
                    if (connected) glow(Bt.name(this@MainActivity, d))
                }
                fillDevices()
                DeviceWidget.refresh(this@MainActivity)
            }, 500)
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        showSplash()
        val wanted = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 31) {
            wanted.add(Manifest.permission.BLUETOOTH_CONNECT)
            wanted.add(Manifest.permission.BLUETOOTH_SCAN)
        }
        if (Build.VERSION.SDK_INT >= 33) wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        requestPermissions(wanted.toTypedArray(), 1)
        val filter = IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED)
        filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        filter.addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(changes, filter, RECEIVER_EXPORTED)
        else registerReceiver(changes, filter)
        handler.postDelayed({ if (page == "splash") showHome() }, 2500)
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        Bt.saveLocation(this)
        fillDevices()
    }

    override fun onResume() {
        super.onResume()
        Bt.saveLocation(this)
        fillDevices()
        DeviceWidget.refresh(this)
    }

    override fun onStop() {
        super.onStop()
        finder.stopSound()
        finder.stopSignal()
        if (page == "distance") showHome()
    }

    override fun onDestroy() {
        unregisterReceiver(changes)
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (page == "home" || page == "splash") exitApp() else showHome()
    }

    // ---------- small view helpers ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(16).toFloat()
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun text(s: String, size: Float = 16f, color: Int = Color.WHITE) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun button(s: String, action: () -> Unit) = Button(this).apply {
        text = s
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = rounded(Color.parseColor("#27315F"))
        setOnClickListener { action() }
    }

    private fun LinearLayout.add(v: View, gap: Int = 10) {
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(gap)
        addView(v, lp)
    }

    private fun screen(name: String, title: String): LinearLayout {
        finder.stopSound()
        finder.stopSignal()
        page = name
        list = null
        val root = column()
        root.setPadding(dp(20), dp(32), dp(20), dp(20))
        val top = LinearLayout(this)
        top.gravity = Gravity.CENTER_VERTICAL
        top.addView(text(title, 26f, accent), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val menu = button("\u22EE") {}
        menu.contentDescription = "Menu"
        menu.setOnClickListener { showMenu(menu) }
        top.addView(menu, dp(56), dp(48))
        root.addView(top)
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor(BG))
            addView(root)
        })
        return root
    }

    // ---------- screens ----------
    private fun showSplash() {
        page = "splash"
        val image = ImageView(this)
        image.setImageResource(R.drawable.splash)
        image.scaleType = ImageView.ScaleType.FIT_CENTER
        image.setBackgroundColor(Color.parseColor("#02051A"))
        image.contentDescription = "My Device"
        image.setOnClickListener { showHome() }
        setContentView(image)
    }

    private fun showHome() {
        val root = screen("home", "My Device")
        val search = EditText(this)
        search.hint = "Search devices"
        search.setText(query)
        search.setSingleLine()
        search.setTextColor(Color.WHITE)
        search.setHintTextColor(Color.LTGRAY)
        search.background = rounded(Color.parseColor(CARD))
        search.setPadding(dp(16), dp(14), dp(16), dp(14))
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable) {
                query = s.toString()
                fillDevices()
            }
            override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
        })
        root.add(search, 16)
        val devices = column()
        list = devices
        root.add(devices)
        root.add(button("Bluetooth settings") { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }, 20)
        root.add(button("Exit app") { exitApp() })
        fillDevices()
    }

    private fun fillDevices() {
        val box = list ?: return
        box.removeAllViews()
        val found = Bt.paired(this).filter { Bt.name(this, it).contains(query, ignoreCase = true) }
        if (found.isEmpty()) box.add(text("Device illa. Permission kuduthu, Bluetooth-la pair pannunga."))
        for (d in found.sortedByDescending { Bt.connected(this, it) }) {
            val on = Bt.connected(this, d)
            val level = if (on) Bt.battery(d) else -1
            if (on) Bt.lowBatteryCheck(this, d)
            val card = column()
            card.background = rounded(Color.parseColor(CARD))
            card.setPadding(dp(16), dp(12), dp(16), dp(12))
            card.addView(text(Bt.name(this, d), 19f))
            card.addView(text(
                if (on) "\u25CF Connected" else "\u25CF Disconnected", 14f,
                Color.parseColor(if (on) "#4BE38A" else "#FF9B6B")
            ))
            card.addView(text("Battery: " + if (level >= 0) "$level%" else "Not available", 14f))
            card.add(button("Distance") { showDistance(d) }, 6)
            box.add(card, 12)
        }
    }

    private fun showDistance(d: BluetoothDevice) {
        val root = screen("distance", "Hot-Cold")
        val name = Bt.name(this, d)
        root.add(text(name, 20f), 16)
        val circle = text("Thedurom...", 28f)
        circle.gravity = Gravity.CENTER
        val shape = GradientDrawable().apply {
            this.shape = GradientDrawable.OVAL
            setColor(Color.parseColor(CARD))
            setStroke(dp(12), accent)
        }
        circle.background = shape
        val holder = LinearLayout(this)
        holder.gravity = Gravity.CENTER
        holder.addView(circle, dp(240), dp(240))
        root.add(holder, 20)
        val info = text("Signal illa na idhu maaraadhu. Meter alavu illa, estimate dhaan.", 14f, Color.LTGRAY)
        root.add(info, 16)
        if (Bt.connected(this, d)) {
            root.add(button("Find with sound") { confirmRing(d) }, 16)
        }
        root.add(button("Back") { showHome() })
        finder.startSignal(d) { rssi ->
            val (label, color) = when {
                rssi >= -55 -> "HOT\nRomba pakkam" to "#FF5A36"
                rssi >= -72 -> "WARM\nPakkam" to "#FFB02E"
                else -> "COLD\nDhooram" to "#3DA9FC"
            }
            circle.text = label
            shape.setStroke(dp(12), Color.parseColor(color))
            info.text = "Signal: $rssi dBm"
        }
    }

    private fun confirmRing(d: BluetoothDevice) {
        AlertDialog.Builder(this)
            .setTitle("Sound play pannava?")
            .setMessage("Device kaadhula illa-nu check pannunga. Volume konjam konjamaa yerum.")
            .setPositiveButton("Play") { _, _ ->
                if (finder.ring(d)) {
                    AlertDialog.Builder(this)
                        .setTitle("tick tick tick...")
                        .setPositiveButton("STOP", null)
                        .setOnDismissListener { finder.stopSound() }
                        .show()
                } else {
                    Toast.makeText(this, "Indha device-la sound play panna mudiyala", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showMenu(anchor: View) {
        val items = listOf("User name", "Device history", "Location history", "Color theme", "Feedback", "Help", "About")
        val menu = PopupMenu(this, anchor)
        items.forEach { menu.menu.add(it) }
        menu.setOnMenuItemClickListener {
            when (it.title.toString()) {
                "User name" -> showUser()
                "Device history" -> showDeviceHistory()
                "Location history" -> showLocations()
                "Color theme" -> showThemes()
                "Feedback" -> showFeedback()
                "Help" -> showInfo(
                    "Help",
                    "Distance: HOT / WARM / COLD nu kaattum.\nFind with sound: connected earbuds, headphones mattum.\nBattery: device anuppinaa mattum theriyum."
                )
                else -> showInfo("About", "My Device 1.0\nUnga Bluetooth devices oru edathula.\nContact: $EMAIL")
            }
            true
        }
        menu.show()
    }

    private fun showInfo(title: String, body: String) {
        val root = screen("info", title)
        root.add(text(body), 16)
        root.add(button("Back") { showHome() }, 20)
    }

    private fun showUser() {
        val root = screen("user", "User name")
        val input = EditText(this)
        input.hint = "Unga peyar"
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(Color.LTGRAY)
        input.setText(Bt.prefs(this).getString("user", ""))
        root.add(input, 16)
        root.add(button("Save") {
            Bt.prefs(this).edit().putString("user", input.text.toString()).apply()
            showHome()
        })
    }

    private fun showDeviceHistory() {
        val root = screen("devices", "Device history")
        val lines = Bt.history(this, "devices")
        if (lines.isEmpty()) root.add(text("Innum history illa"), 16)
        lines.forEach { root.add(text(it, 15f)) }
        root.add(button("Clear history") {
            Bt.prefs(this).edit().remove("devices").apply()
            showDeviceHistory()
        }, 20)
        root.add(button("Back") { showHome() })
    }

    private fun showLocations() {
        val root = screen("locations", "Location history")
        val lines = Bt.history(this, "locations")
        if (lines.isEmpty()) root.add(text("Disconnect aana idam inga varum"), 16)
        lines.forEach { line ->
            val label = line.substringBeforeLast("|")
            val loc = line.substringAfterLast("|")
            root.add(button(label) {
                try {
                    startActivity(Bt.mapIntent(loc, label))
                } catch (e: Exception) {
                    Toast.makeText(this, "Map app illa", Toast.LENGTH_SHORT).show()
                }
            })
        }
        root.add(button("Clear history") {
            Bt.prefs(this).edit().remove("locations").apply()
            showLocations()
        }, 20)
        root.add(button("Back") { showHome() })
    }

    private fun showThemes() {
        val root = screen("themes", "Color theme")
        listOf("Blue" to "#29A9FF", "Purple" to "#B388FF", "Green" to "#4BE38A").forEach { (label, hex) ->
            root.add(button(label) {
                Bt.prefs(this).edit().putString("accent", hex).apply()
                showHome()
            }, 16)
        }
    }

    private fun showFeedback() {
        val root = screen("feedback", "Feedback")
        val input = EditText(this)
        input.hint = "Unga feedback"
        input.minLines = 4
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(Color.LTGRAY)
        root.add(input, 16)
        root.add(button("Send to $EMAIL") {
            val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$EMAIL"))
            mail.putExtra(Intent.EXTRA_SUBJECT, "My Device feedback")
            mail.putExtra(Intent.EXTRA_TEXT, input.text.toString())
            try {
                startActivity(mail)
            } catch (e: Exception) {
                Toast.makeText(this, "Email app illa", Toast.LENGTH_SHORT).show()
            }
        })
        root.add(button("Back") { showHome() })
    }

    // ---------- effects ----------
    /** Connect aanadhum glow + mirror reflection. */
    private fun glow(name: String) {
        if (isFinishing) return
        val box = column()
        box.gravity = Gravity.CENTER
        fun orb() = text(name, 22f).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.argb(150, 255, 255, 255), accent, Color.parseColor("#3A1D8F"))
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(6), accent)
            }
        }
        val main = orb()
        val mirror = orb()
        mirror.scaleY = -1f
        mirror.alpha = 0.22f
        box.addView(main, dp(200), dp(200))
        box.addView(mirror, dp(200), dp(200))
        box.addView(text("Connected", 22f))
        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.setContentView(box)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.parseColor("#F003071C")))
        dialog.show()
        ObjectAnimator.ofFloat(main, View.ALPHA, 1f, 0.55f, 1f).apply {
            duration = 1000
            repeatCount = 2
            repeatMode = ValueAnimator.RESTART
            start()
        }
        handler.postDelayed({ if (dialog.isShowing && !isFinishing) dialog.dismiss() }, 3000)
    }

    private fun exitApp() {
        finder.stopSound()
        page = "bye"
        val bye = text("\uD83D\uDC4B\nBye! " + Bt.prefs(this).getString("user", ""), 40f)
        bye.gravity = Gravity.CENTER
        bye.setBackgroundColor(Color.parseColor(BG))
        setContentView(bye)
        handler.postDelayed({ finishAndRemoveTask() }, 1500)
    }
}
