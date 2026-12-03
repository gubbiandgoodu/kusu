package com.example.data.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.db.MedicineEntity
import com.example.data.db.VaccinationEntity
import java.util.Calendar

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Kusu Reminder"
        val message = intent.getStringExtra(EXTRA_MESSAGE) ?: "Check your baby's schedule in Kusu."
        val notifId = intent.getIntExtra(EXTRA_ID, System.currentTimeMillis().toInt())

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ReminderScheduler.ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    companion object {
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_MESSAGE = "extra_message"
        const val EXTRA_ID = "extra_id"
    }
}

class ReminderScheduler(private val context: Context) {

    init {
        ensureChannel(context)
    }

    fun scheduleVaccinationReminder(vaccine: VaccinationEntity, globalEnabled: Boolean) {
        val requestCode = VACCINE_OFFSET + vaccine.id.toInt()
        if (!globalEnabled || !vaccine.reminderEnabled || vaccine.isCompleted || vaccine.nextDueDateMillis == null) {
            cancelAlarm(requestCode)
            return
        }
        // Schedule at 9:00 AM on the due date (or 1 day prior if already in future)
        val cal = Calendar.getInstance().apply {
            timeInMillis = vaccine.nextDueDateMillis
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        if (cal.timeInMillis <= System.currentTimeMillis()) return

        scheduleAlarm(
            requestCode = requestCode,
            triggerAtMillis = cal.timeInMillis,
            title = "Vaccination Due: ${vaccine.vaccineName}",
            message = "${vaccine.doseNumber} is scheduled for today${if (vaccine.centreOrDoctor.isNotBlank()) " at ${vaccine.centreOrDoctor}" else ""}."
        )
    }

    fun cancelVaccinationReminder(vaccineId: Long) {
        cancelAlarm(VACCINE_OFFSET + vaccineId.toInt())
    }

    fun scheduleMedicineReminder(medicine: MedicineEntity, globalEnabled: Boolean) {
        val requestCode = MEDICINE_OFFSET + medicine.id.toInt()
        val minutes = medicine.reminderTimeMinutes
        if (!globalEnabled || !medicine.reminderEnabled || !medicine.isActive || minutes == null) {
            cancelAlarm(requestCode)
            return
        }
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, (minutes / 60).coerceIn(0, 23))
            set(Calendar.MINUTE, (minutes % 60).coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        if (medicine.endDateMillis != null && cal.timeInMillis > medicine.endDateMillis + 86_400_000L) {
            cancelAlarm(requestCode)
            return
        }
        scheduleAlarm(
            requestCode = requestCode,
            triggerAtMillis = cal.timeInMillis,
            title = "Medicine Reminder: ${medicine.name}",
            message = "Dosage: ${medicine.dosage} (${medicine.frequency})"
        )
    }

    fun cancelMedicineReminder(medicineId: Long) {
        cancelAlarm(MEDICINE_OFFSET + medicineId.toInt())
    }

    private fun scheduleAlarm(requestCode: Int, triggerAtMillis: Long, title: String, message: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_TITLE, title)
            putExtra(ReminderReceiver.EXTRA_MESSAGE, message)
            putExtra(ReminderReceiver.EXTRA_ID, requestCode)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }

    private fun cancelAlarm(requestCode: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    companion object {
        const val CHANNEL_ID = "balya_reminders"
        private const val VACCINE_OFFSET = 10_000
        private const val MEDICINE_OFFSET = 20_000

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Kusu Care Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Upcoming vaccinations and scheduled medication reminders"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}
