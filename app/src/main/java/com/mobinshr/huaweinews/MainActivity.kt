package com.mobinshr.huaweinews

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        window.statusBarColor = getColor(R.color.navy_950)
        window.navigationBarColor = getColor(R.color.navy_950)

        findViewById<Button>(R.id.buttonOpenChannel).setOnClickListener {
            openChannel()
        }
        findViewById<Button>(R.id.buttonRefresh).setOnClickListener {
            Toast.makeText(this, getString(R.string.refresh_not_ready), Toast.LENGTH_SHORT).show()
        }
    }

    private fun openChannel() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(NewsSource.CHANNEL_URL))
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_browser_found, Toast.LENGTH_SHORT).show()
        }
    }
}
