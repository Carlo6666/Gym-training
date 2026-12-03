package it.kore.training.health

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import it.kore.training.MainActivity
import it.kore.training.R

/**
 * Tiene viva la registrazione di un'attività (contapassi e GPS) con lo schermo spento.
 * Non legge niente da solo: i sensori restano in [PhoneSensorProvider]; il servizio mostra solo
 * la notifica fissa obbligatoria e termina appena l'attività finisce o viene annullata.
 */
class ActivityRecordService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val gps = intent?.getBooleanExtra(EXTRA_GPS, false) == true
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Attività in corso", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_kore)
            .setContentTitle("KORE sta registrando l'attività")
            .setContentText(if (gps) "Passi, distanza e percorso. Tocca per aprire." else "Passi e tempo. Tocca per aprire.")
            .setOngoing(true)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 29) {
            var t = 0
            if (gps && HealthPermissionManager.hasFineLocation(this)) t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            if (Build.VERSION.SDK_INT >= 34 && HealthPermissionManager.hasActivityRecognition(this)) t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            t
        } else 0
        try {
            ServiceCompat.startForeground(this, NOTIF_ID, n, type)
        } catch (_: Exception) {
            // senza i permessi necessari Android rifiuta il servizio: la registrazione continua finché KORE è aperta
            stopSelf()
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL = "kore_activity"
        private const val NOTIF_ID = 4201
        private const val EXTRA_GPS = "gps"

        fun start(ctx: Context, gps: Boolean) {
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, ActivityRecordService::class.java).putExtra(EXTRA_GPS, gps))
            } catch (_: Exception) { }
        }

        fun stop(ctx: Context) {
            try { ctx.stopService(Intent(ctx, ActivityRecordService::class.java)) } catch (_: Exception) { }
        }
    }
}
