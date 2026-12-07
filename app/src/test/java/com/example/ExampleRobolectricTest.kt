package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.AlarmScheduleStore
import com.example.alarm.CareDoseAlarmScheduler
import com.example.model.Caretaker
import com.example.model.Medication
import com.example.model.PatientProfile
import com.example.model.buildDoseLogId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Goldencare", appName)
    }

    @Test
    fun `format sms template replaces all placeholders`() {
        val rendered = CareDoseAlarmScheduler.formatSmsTemplate(
            template = "Goldencare Alert: {patient} missed {medicine} ({dosage}) scheduled at {time}.",
            patientName = "Ramesh Sharma",
            medicineName = "Metformin",
            dosage = "500 mg",
            timeSlot = "08:00"
        )
        assertEquals(
            "Goldencare Alert: Ramesh Sharma missed Metformin (500 mg) scheduled at 08:00.",
            rendered
        )
    }

    @Test
    fun `alarm schedule store tracks multi-patient schedules and dose resolution`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val patient = PatientProfile(
            id = "pat_father",
            userId = "user_1",
            patientName = "Father",
            gracePeriodMinutes = 10L
        )
        val med = Medication(
            id = "med_1",
            userId = "user_1",
            patientId = "pat_father",
            name = "Amlodipine",
            dosage = "5 mg",
            scheduleTimes = listOf("08:00", "20:00")
        )
        val caretaker = Caretaker(
            id = "ct_1",
            userId = "user_1",
            patientId = "pat_father",
            name = "Priya",
            relationship = "Daughter",
            phoneNumber = "+919876543210",
            primaryContact = true
        )

        AlarmScheduleStore.saveState(context, "user_1", listOf(patient), listOf(med), listOf(caretaker))

        val loaded = AlarmScheduleStore.loadState(context)
        assertEquals("pat_father", loaded?.patients?.firstOrNull()?.id)
        assertEquals(1, loaded?.caretakers?.count { it.patientId == "pat_father" })
        assertEquals("Amlodipine", loaded?.medications?.firstOrNull()?.name)

        val logId = buildDoseLogId("med_1", "2026-12-06", "08:00")
        assertFalse(AlarmScheduleStore.isDoseResolvedLocally(context, logId))
        AlarmScheduleStore.markDoseResolvedLocally(context, logId)
        assertTrue(AlarmScheduleStore.isDoseResolvedLocally(context, logId))
    }
}
