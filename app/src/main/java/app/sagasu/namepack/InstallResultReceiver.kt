package app.sagasu.namepack

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.sagasu.SagasuApp

/** Receives Android's answer when the "Sagasu names" helper app is installed or updated. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        (context.applicationContext as SagasuApp).namePack.onInstallResult(intent)
    }
}
