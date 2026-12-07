package com.example.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.Caretaker
import com.example.model.DEFAULT_SMS_TEMPLATE
import com.example.model.EscalationChannel
import com.example.model.Medication
import com.example.model.buildDoseLogId
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class EscalationOutcome(
    val channel: EscalationChannel,
    val caretakerName: String,
    val summary: String
)

object CareDoseAlarmScheduler {
    const val CHANNEL_PATIENT = "caredose_patient_reminders"
    const val CHANNEL_CARETAKER = "caredose_caretaker_alerts"

    const val EXTRA_PATIENT_ID = "extra_patient_id"
    const val EXTRA_MED_ID = "extra_med_id"
    const val EXTRA_MED_NAME = "extra_med_name"
    const val EXTRA_DOSAGE = "extra_dosage"
    const val EXTRA_TIME_SLOT = "extra_time_slot"
    const val EXTRA_DATE_KEY = "extra_date_key"
    const val EXTRA_INSTRUCTIONS = "extra_instructions"
    const val EXTRA_NOTIFY_CARETAKER = "extra_notify_caretaker"
    const val EXTRA_ACTION_TYPE = "extra_action_type"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

    const val ACTION_TAKE = "TAKE"
    const val ACTION_SKIP = "SKIP"
    const val ACTION_SNOOZE = "SNOOZE"

    fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val patientChannel = NotificationChannel(
                CHANNEL_PATIENT,
                context.getString(R.string.channel_patient_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_patient_desc)
                enableVibration(true)
            }
            val caretakerChannel = NotificationChannel(
                CHANNEL_CARETAKER,
                context.getString(R.string.channel_caretaker_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_caretaker_desc)
                enableVibration(true)
            }
            nm.createNotificationChannel(patientChannel)
            nm.createNotificationChannel(caretakerChannel)
        }
    }

    fun rescheduleAll(
        context: Context,
        medications: List<Medication>
    ) {
        ensureNotificationChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val now = Calendar.getInstance()
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        medications.filter { it.active }.forEach { med ->
            med.scheduleTimes.forEach { timeSlot ->
                val parts = timeSlot.split(":")
                val hour = parts.getOrNull(0)?.toIntOrNull() ?: return@forEach
                val minute = parts.getOrNull(1)?.toIntOrNull() ?: return@forEach

                val triggerCal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }

                for (offset in 0..7) {
                    val candidate = (triggerCal.clone() as Calendar).apply {
                        add(Calendar.DAY_OF_YEAR, offset)
                    }
                    val isoDay = calendarDayToIso(candidate.get(Calendar.DAY_OF_WEEK))
                    if (candidate.after(now) && med.daysOfWeek.contains(isoDay)) {
                        val dateKey = dateFormat.format(candidate.time)
                        val doseKey = buildDoseLogId(med.id, dateKey, timeSlot)
                        if (!AlarmScheduleStore.isDoseResolvedLocally(context, doseKey)) {
                            scheduleSingleReminder(
                                context = context,
                                alarmManager = alarmManager,
                                triggerMillis = candidate.timeInMillis,
                                patientId = med.patientId,
                                medId = med.id,
                                medName = med.name,
                                dosage = med.dosage,
                                timeSlot = timeSlot,
                                dateKey = dateKey,
                                instructions = med.instructions,
                                notifyCaretaker = med.notifyCaretakerOnMiss
                            )
                        }
                        break
                    }
                }
            }
        }
    }

    fun scheduleSingleReminder(
        context: Context,
        alarmManager: AlarmManager,
        triggerMillis: Long,
        patientId: String,
        medId: String,
        medName: String,
        dosage: String,
        timeSlot: String,
        dateKey: String,
        instructions: String,
        notifyCaretaker: Boolean
    ) {
        val requestCode = ("rem_${medId}_${timeSlot}").hashCode()
        val intent = Intent(context, DoseReminderReceiver::class.java).apply {
            putExtra(EXTRA_PATIENT_ID, patientId)
            putExtra(EXTRA_MED_ID, medId)
            putExtra(EXTRA_MED_NAME, medName)
            putExtra(EXTRA_DOSAGE, dosage)
            putExtra(EXTRA_TIME_SLOT, timeSlot)
            putExtra(EXTRA_DATE_KEY, dateKey)
            putExtra(EXTRA_INSTRUCTIONS, instructions)
            putExtra(EXTRA_NOTIFY_CARETAKER, notifyCaretaker)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleCompat(alarmManager, triggerMillis, pi)
    }

    fun scheduleMissedDoseEscalation(
        context: Context,
        delayMinutes: Long,
        patientId: String,
        medId: String,
        medName: String,
        dosage: String,
        timeSlot: String,
        dateKey: String
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val requestCode = ("miss_${medId}_${dateKey}_${timeSlot}").hashCode()
        val intent = Intent(context, MissedDoseEscalationReceiver::class.java).apply {
            putExtra(EXTRA_PATIENT_ID, patientId)
            putExtra(EXTRA_MED_ID, medId)
            putExtra(EXTRA_MED_NAME, medName)
            putExtra(EXTRA_DOSAGE, dosage)
            putExtra(EXTRA_TIME_SLOT, timeSlot)
            putExtra(EXTRA_DATE_KEY, dateKey)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = System.currentTimeMillis() + (delayMinutes.coerceAtLeast(1L) * 60_000L)
        scheduleCompat(alarmManager, triggerAt, pi)
    }

    fun cancelMissedDoseEscalation(
        context: Context,
        medId: String,
        dateKey: String,
        timeSlot: String
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val requestCode = ("miss_${medId}_${dateKey}_${timeSlot}").hashCode()
        val intent = Intent(context, MissedDoseEscalationReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    fun postPatientDoseNotification(
        context: Context,
        patientId: String,
        patientName: String,
        medId: String,
        medName: String,
        dosage: String,
        timeSlot: String,
        dateKey: String,
        instructions: String
    ) {
        ensureNotificationChannels(context)
        if (!hasPostNotificationsPermission(context)) return

        val notificationId = ("notif_${medId}_${dateKey}_${timeSlot}").hashCode()
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val takePi = buildActionPi(context, notificationId + 1, ACTION_TAKE, patientId, medId, medName, dosage, timeSlot, dateKey, notificationId)
        val snoozePi = buildActionPi(context, notificationId + 2, ACTION_SNOOZE, patientId, medId, medName, dosage, timeSlot, dateKey, notificationId)
        val skipPi = buildActionPi(context, notificationId + 3, ACTION_SKIP, patientId, medId, medName, dosage, timeSlot, dateKey, notificationId)

        val subtitle = buildString {
            append("$patientName • $dosage at $timeSlot")
            if (instructions.isNotBlank()) append(" • $instructions")
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_PATIENT)
            .setSmallIcon(R.drawable.ic_stat_goldencare)
            .setContentTitle("Time for $medName")
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .addAction(0, "Taken", takePi)
            .addAction(0, "Snooze 10m", snoozePi)
            .addAction(0, "Skip", skipPi)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (e: Exception) {
            Log.w("CareDoseAlarm", "Unable to post notification", e)
        }
    }

    fun dispatchMissedDoseEscalation(
        context: Context,
        medId: String,
        medName: String,
        dosage: String,
        timeSlot: String,
        dateKey: String,
        patientName: String,
        autoSmsEnabled: Boolean,
        autoCallPromptEnabled: Boolean,
        customSmsTemplate: String,
        caretakers: List<Caretaker>
    ): EscalationOutcome {
        ensureNotificationChannels(context)
        val orderedCaretakers = caretakers.sortedByDescending { it.primaryContact }
        val primary = orderedCaretakers.firstOrNull()

        val smsText = formatSmsTemplate(
            template = customSmsTemplate,
            patientName = patientName,
            medicineName = medName,
            dosage = dosage,
            timeSlot = timeSlot
        )

        var channel = EscalationChannel.NOTIFICATION
        val smsRecipients = mutableListOf<String>()

        if (autoSmsEnabled && hasSendSmsPermission(context)) {
            val smsTargets = orderedCaretakers.filter { it.smsAlertsEnabled && sanitizePhoneNumber(it.phoneNumber).isNotEmpty() }
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            smsTargets.forEach { ct ->
                val cleanNumber = sanitizePhoneNumber(ct.phoneNumber)
                if (cleanNumber.isNotEmpty()) {
                    try {
                        val parts = smsManager?.divideMessage(smsText)
                        if (parts != null && parts.size > 1) {
                            smsManager.sendMultipartTextMessage(cleanNumber, null, parts, null, null)
                        } else {
                            smsManager?.sendTextMessage(cleanNumber, null, smsText, null, null)
                        }
                        smsRecipients.add(ct.name)
                        channel = EscalationChannel.SMS
                    } catch (e: Exception) {
                        Log.e("CareDoseAlarm", "Failed auto SMS to caretaker ${ct.id}", e)
                    }
                }
            }
        }

        if (hasPostNotificationsPermission(context)) {
            val notifId = ("esc_${medId}_${dateKey}_${timeSlot}").hashCode()
            val bodyText = buildString {
                append("$patientName missed $medName ($dosage) at $timeSlot. ")
                if (smsRecipients.isNotEmpty()) {
                    append("Auto SMS sent to ${smsRecipients.joinToString(", ")}.")
                } else if (primary != null) {
                    append("Tap below to call or SMS ${primary.name}.")
                } else {
                    append("Add a caretaker phone number to enable SMS/Call alerts.")
                }
            }
            val builder = NotificationCompat.Builder(context, CHANNEL_CARETAKER)
                .setSmallIcon(R.drawable.ic_stat_goldencare)
                .setContentTitle("Missed Dose Alert: $medName")
                .setContentText(bodyText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setAutoCancel(true)

            val openAppPi = PendingIntent.getActivity(
                context,
                notifId,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.setContentIntent(openAppPi)

            val primaryCleanPhone = primary?.let { sanitizePhoneNumber(it.phoneNumber) } ?: ""
            if (primary != null && primaryCleanPhone.isNotEmpty()) {
                if (autoCallPromptEnabled && primary.callAlertsEnabled) {
                    val callIntent = buildCallIntent(context, primaryCleanPhone)
                    val callPi = PendingIntent.getActivity(
                        context,
                        notifId + 1,
                        callIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    builder.addAction(0, "Call ${primary.name}", callPi)
                }
                val smsComposerIntent = buildSmsComposerIntent(primaryCleanPhone, smsText)
                val smsPi = PendingIntent.getActivity(
                    context,
                    notifId + 2,
                    smsComposerIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, "SMS ${primary.name}", smsPi)
            }

            try {
                NotificationManagerCompat.from(context).notify(notifId, builder.build())
            } catch (e: Exception) {
                Log.w("CareDoseAlarm", "Unable to post caretaker notification", e)
            }
        }

        val caretakerName = primary?.name ?: ""
        val summary = when {
            smsRecipients.isNotEmpty() ->
                "Auto SMS sent to ${smsRecipients.joinToString(", ")}"
            primary != null && autoSmsEnabled && !hasSendSmsPermission(context) ->
                "Missed dose alert posted (grant SMS permission for auto-send to ${primary.name})"
            primary != null ->
                "Missed dose alert posted for ${primary.name}"
            else ->
                "Missed dose logged (no caretaker assigned to $patientName)"
        }
        return EscalationOutcome(channel = channel, caretakerName = caretakerName, summary = summary)
    }

    fun formatSmsTemplate(
        template: String,
        patientName: String,
        medicineName: String,
        dosage: String,
        timeSlot: String
    ): String {
        val base = template.ifBlank { DEFAULT_SMS_TEMPLATE }
        return base
            .replace("{patient}", patientName.ifBlank { "Patient" })
            .replace("{medicine}", medicineName)
            .replace("{dosage}", dosage)
            .replace("{time}", timeSlot)
    }

    fun sanitizePhoneNumber(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        // Reject dialer control / USSD / MMI characters (*, #, ;, ,)
        if (trimmed.any { it == '*' || it == '#' || it == ';' || it == ',' }) return ""
        val hasLeadingPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.length !in 3..20) return ""
        return if (hasLeadingPlus) "+$digits" else digits
    }

    fun buildCallIntent(context: Context, phoneNumber: String): Intent {
        val cleanNumber = sanitizePhoneNumber(phoneNumber)
        val hasCallPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        val action = if (hasCallPerm && cleanNumber.isNotEmpty()) Intent.ACTION_CALL else Intent.ACTION_DIAL
        return Intent(action, Uri.parse("tel:${Uri.encode(cleanNumber)}")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    fun buildSmsComposerIntent(phoneNumber: String, message: String): Intent {
        val cleanNumber = sanitizePhoneNumber(phoneNumber)
        return Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(cleanNumber)}")).apply {
            putExtra("sms_body", message)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    fun hasPostNotificationsPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun hasSendSmsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasCallPhonePermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun buildActionPi(
        context: Context,
        requestCode: Int,
        actionType: String,
        patientId: String,
        medId: String,
        medName: String,
        dosage: String,
        timeSlot: String,
        dateKey: String,
        notificationId: Int
    ): PendingIntent {
        val intent = Intent(context, DoseActionReceiver::class.java).apply {
            putExtra(EXTRA_ACTION_TYPE, actionType)
            putExtra(EXTRA_PATIENT_ID, patientId)
            putExtra(EXTRA_MED_ID, medId)
            putExtra(EXTRA_MED_NAME, medName)
            putExtra(EXTRA_DOSAGE, dosage)
            putExtra(EXTRA_TIME_SLOT, timeSlot)
            putExtra(EXTRA_DATE_KEY, dateKey)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleCompat(alarmManager: AlarmManager, triggerMillis: Long, pi: PendingIntent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
        }
    }

    fun calendarDayToIso(calendarDay: Int): Long = when (calendarDay) {
        Calendar.MONDAY -> 1L
        Calendar.TUESDAY -> 2L
        Calendar.WEDNESDAY -> 3L
        Calendar.THURSDAY -> 4L
        Calendar.FRIDAY -> 5L
        Calendar.SATURDAY -> 6L
        Calendar.SUNDAY -> 7L
        else -> 1L
    }
}
