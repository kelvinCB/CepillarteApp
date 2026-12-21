package com.kelvincb.cepillarte.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.kelvincb.cepillarte.MainActivity
import com.kelvincb.cepillarte.R
import java.time.ZoneId

/** Programa las dos alarmas diarias y, cuando una suena, insiste hasta que completas la rutina. */
object Alarms {
    const val ACTION_SLOT = "com.kelvincb.cepillarte.ALARMA"
    const val ACTION_NAG = "com.kelvincb.cepillarte.INSISTIR"

    private const val CHANNEL_ID = "alarma_cepillado"
    private const val NOTIFICATION_ID = 21
    private const val REQUEST_SLOT = 1
    private const val REQUEST_NAG = 2
    private const val REQUEST_OPEN = 3
    private const val REQUEST_TEST = 4

    /** Programa la próxima alarma de la mañana o de la noche, o cancela todo si está apagada. */
    fun scheduleNext(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val store = AlarmStore(context)
        val config = store.config()
        val alarms = context.getSystemService(AlarmManager::class.java)
        val slot = broadcast(context, ACTION_SLOT, REQUEST_SLOT)
        alarms.cancel(slot)
        if (!config.enabled) {
            cancelNag(context)
            store.markDone()
            dismiss(context)
            return
        }
        val at = nextSlotEpochMs(nowMs, ZoneId.systemDefault(), config.slots) ?: return
        setExact(context, alarms, at, slot)
    }

    /** Una alarma de prueba dentro de un minuto. Funciona igual que una real. */
    fun scheduleTest(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        setExact(context, alarms, nowMs + 60_000L, broadcast(context, ACTION_SLOT, REQUEST_TEST))
    }

    fun scheduleNag(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        setExact(context, alarms, nowMs + NAG_INTERVAL_MS, broadcast(context, ACTION_NAG, REQUEST_NAG))
    }

    fun cancelNag(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(broadcast(context, ACTION_NAG, REQUEST_NAG))
    }

    /** Lo que pasa al completar la rutina con un turno pendiente. */
    fun completed(context: Context) {
        AlarmStore(context).markDone()
        cancelNag(context)
        dismiss(context)
    }

    /** Suena: notificación de alarma a pantalla completa que abre la app en modo alarma. */
    fun ring(context: Context) {
        ensureChannel(context)
        val open = openApp(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.alarm_title))
            .setContentText(context.getString(R.string.alarm_text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .build()
        runCatching { context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification) }
    }

    fun dismiss(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun canUseFullScreen(context: Context): Boolean =
        Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_OPEN,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_FROM_ALARM, true),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.alarm_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.alarm_channel_description)
            enableVibration(true)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
            )
        }
        manager.createNotificationChannel(channel)
    }

    private fun setExact(context: Context, alarms: AlarmManager, atMs: Long, operation: PendingIntent) {
        if (canScheduleExact(context)) {
            // Una alarma de reloj es exacta, despierta al teléfono y muestra el icono de alarma.
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(atMs, openApp(context)), operation)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, operation)
        }
    }

    private fun broadcast(context: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, AlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

/** Recibe las alarmas y vuelve a programarlas tras reiniciar el teléfono o cambiar la hora. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = AlarmStore(context)
        val now = System.currentTimeMillis()
        when (intent.action) {
            Alarms.ACTION_SLOT -> {
                Alarms.scheduleNext(context, now)
                if (!store.config().enabled) return
                store.markDue(now)
                Alarms.ring(context)
                Alarms.scheduleNag(context, now)
            }
            Alarms.ACTION_NAG -> {
                if (!store.isDue(now)) {
                    Alarms.dismiss(context)
                    return
                }
                Alarms.ring(context)
                Alarms.scheduleNag(context, now)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                Alarms.scheduleNext(context, now)
                // Reiniciar el teléfono no te salva de un cepillado pendiente.
                if (store.isDue(now)) {
                    Alarms.ring(context)
                    Alarms.scheduleNag(context, now)
                }
            }
        }
    }
}
