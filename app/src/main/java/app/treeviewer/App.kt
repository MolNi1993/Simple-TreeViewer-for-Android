package app.treeviewer

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Lang.init(this)
        DebugLog.init(this)
        DebugLog.i("Application started")
        createChannels(this)
    }

    companion object {
        const val CH_PROGRESS = "progress"
        const val CH_DONE = "done"

        /** Legt die Benachrichtigungskanäle an bzw. benennt sie in der aktuellen App-Sprache neu. */
        fun createChannels(context: Context) {
            val c = Lang.localized(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(CH_PROGRESS, c.getString(R.string.channel_progress), NotificationManager.IMPORTANCE_LOW).apply {
                    description = c.getString(R.string.channel_progress_desc)
                    setShowBadge(false)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(CH_DONE, c.getString(R.string.channel_done), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = c.getString(R.string.channel_done_desc)
                }
            )
        }
    }
}
