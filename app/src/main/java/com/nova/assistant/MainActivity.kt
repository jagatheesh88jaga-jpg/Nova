package com.nova.assistant

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Setup only. Once both permissions are on, it starts NOVA and closes itself. */
class MainActivity : Activity() {

    private val closeTask = Runnable { finish() }

    override fun onResume() {
        super.onResume()
        if (hasMic() && hasAccessibility()) startNova() else showSetup()
    }

    override fun onPause() {
        window.decorView.removeCallbacks(closeTask)
        super.onPause()
    }

    private fun hasMic() =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun hasAccessibility(): Boolean {
        val mine = ComponentName(this, MyAccessibilityService::class.java)
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return enabled.orEmpty().split(':').any { ComponentName.unflattenFromString(it) == mine }
    }

    private fun startNova() {
        try {
            startForegroundService(Intent(this, VoiceService::class.java))
            Toast.makeText(this, "NOVA on", Toast.LENGTH_SHORT).show()
            window.decorView.postDelayed(closeTask, 1000)
        } catch (e: Exception) {
            Log.e("NOVA", "Start failed: ${e.javaClass.simpleName}")
            Toast.makeText(this, "NOVA start ஆகல.", Toast.LENGTH_LONG).show()
        }
    }

    private fun showSetup() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        fun text(value: String) = layout.addView(TextView(this).apply {
            this.text = value
            textSize = 16f
            setPadding(0, 16, 0, 16)
        })
        fun button(label: String, onClick: () -> Unit) = layout.addView(Button(this).apply {
            text = label
            setOnClickListener { onClick() }
        })

        text("NOVA setup")
        text("1. Microphone: ${if (hasMic()) "✓" else "✗"}")
        button("Allow microphone and notification") {
            val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
            requestPermissions(wanted.toTypedArray(), 1)
        }
        text("2. Accessibility: ${if (hasAccessibility()) "✓" else "✗"}\n" + getString(R.string.accessibility_description))
        button("Open Accessibility settings") { open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        text("Accessibility switch greyed out? Open App info, tap ⋮, choose \"Allow restricted settings\".")
        button("Open App info") {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        text("Your speech is processed by the phone's speech recognition service, which may send audio online.")

        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(layout)
        })
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Settings-ஐ கையால் திறங்க.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (!hasMic() && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            Toast.makeText(this, "App info > Permissions-ல mic allow பண்ணுங்க.", Toast.LENGTH_LONG).show()
        }
    }
}
