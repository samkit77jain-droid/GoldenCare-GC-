package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.AlarmScheduleStore
import com.example.alarm.CareDoseAlarmScheduler
import com.example.data.LOCAL_GUEST_UID
import com.example.local.LocalCareDatabase
import com.example.local.LocalCareDoseDataSource
import com.example.model.Caretaker
import com.example.model.DoseLog
import com.example.model.DoseStatus
import com.example.model.Medication
import com.example.model.PatientProfile
import com.example.model.buildDoseLogId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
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

    @Test
    fun `local room data source works completely without sign in`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, LocalCareDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val source = LocalCareDoseDataSource(db.localCareDao())
            val patientId = source.ensureDefaultPatient(LOCAL_GUEST_UID, "Dada Ji").getOrThrow()
            assertTrue(patientId.isNotBlank())

            val medId = source.saveMedication(
                LOCAL_GUEST_UID,
                Medication(
                    patientId = patientId,
                    name = "Metformin",
                    dosage = "500 mg",
                    scheduleTimes = listOf("08:00", "20:00")
                )
            ).getOrThrow()

            source.saveCaretaker(
                LOCAL_GUEST_UID,
                Caretaker(
                    patientId = patientId,
                    name = "Rohan",
                    relationship = "Son",
                    phoneNumber = "+919876543210",
                    primaryContact = true
                )
            ).getOrThrow()

            source.upsertDoseLog(
                LOCAL_GUEST_UID,
                DoseLog(
                    patientId = patientId,
                    medicationId = medId,
                    medicationName = "Metformin",
                    dosage = "500 mg",
                    dateKey = "2026-12-06",
                    scheduledTime = "08:00",
                    status = DoseStatus.TAKEN.name
                )
            ).getOrThrow()

            assertEquals("Dada Ji", source.observePatients(LOCAL_GUEST_UID).first().first().patientName)
            assertEquals("Metformin", source.observeMedications(LOCAL_GUEST_UID).first().first().name)
            assertEquals("Rohan", source.observeCaretakers(LOCAL_GUEST_UID).first().first().name)
            assertEquals(DoseStatus.TAKEN.name, source.observeDoseLogs(LOCAL_GUEST_UID).first().first().status)
        } finally {
            db.close()
        }
    }

    @Test
    fun `main activity launches and enters offline mode cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.auth.GuestSessionPrefs.setGuestMode(context, false)
        androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertEquals("Goldencare", activity.title)
            }
        }
    }

    @Test
    fun `phone number sanitizer blocks ussd and dialer control characters`() {
        assertEquals("+919876543210", CareDoseAlarmScheduler.sanitizePhoneNumber("+91 98765-43210"))
        assertEquals("9876543210", CareDoseAlarmScheduler.sanitizePhoneNumber("(987) 654-3210"))
        assertEquals("", CareDoseAlarmScheduler.sanitizePhoneNumber("*#21#"))
        assertEquals("", CareDoseAlarmScheduler.sanitizePhoneNumber("+919876543210;123"))
        assertEquals("", CareDoseAlarmScheduler.sanitizePhoneNumber("12"))
    }

    @Test
    fun `alarm schedule store clearAll wipes cached patient and caretaker records`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AlarmScheduleStore.saveState(
            context,
            "user_1",
            listOf(PatientProfile(id = "pat_1", userId = "user_1", patientName = "Asha")),
            emptyList(),
            listOf(Caretaker(id = "ct_1", userId = "user_1", patientId = "pat_1", name = "Rohan", phoneNumber = "+919876543210"))
        )
        assertEquals("Asha", AlarmScheduleStore.loadState(context)?.patients?.firstOrNull()?.patientName)
        AlarmScheduleStore.clearAll(context)
        assertEquals(null, AlarmScheduleStore.loadState(context))
    }

    @Test
    fun `local room data source prevents cross-user deletion`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, LocalCareDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val source = LocalCareDoseDataSource(db.localCareDao())
            val patientId = source.ensureDefaultPatient(LOCAL_GUEST_UID, "Meera").getOrThrow()
            source.deletePatient("other_user_id", patientId).getOrThrow()
            assertEquals("Meera", source.observePatients(LOCAL_GUEST_UID).first().first().patientName)
        } finally {
            db.close()
        }
    }
}
