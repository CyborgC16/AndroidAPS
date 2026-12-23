package app.aaps.implementation.alerts

import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.IDs
import app.aaps.core.data.model.TE
import app.aaps.core.data.pump.defs.PumpType
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.resources.TextResolver
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.LongNonKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.implementation.maintenance.cloud.RecordingNotificationManager
import app.aaps.shared.tests.TestBase
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mock
import org.mockito.kotlin.any
import org.mockito.kotlin.anyVararg
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

class PodChangeReminderTest : TestBase() {

    @Mock lateinit var persistenceLayer: PersistenceLayer
    @Mock lateinit var preferences: Preferences
    @Mock lateinit var dateUtil: DateUtil
    @Mock lateinit var rh: TextResolver

    private val notifications = RecordingNotificationManager()
    private lateinit var sut: PodChangeReminder
    private val oldZone = TimeZone.getDefault()

    /** Changed on Friday at 03:00, so it expires on Monday at 03:00. The good time is Sunday until 22:00. */
    private val changedAt = at(2, 3)

    private fun at(day: Int, hour: Int): Long =
        LocalDateTime.of(2026, 1, day, hour, 0).atZone(ZoneId.of("Europe/Rome")).toInstant().toEpochMilli()

    private suspend fun lastPodChange(pumpType: PumpType?) {
        whenever(persistenceLayer.getLastTherapyRecordUpToNow(TE.Type.CANNULA_CHANGE)).thenReturn(
            TE(timestamp = changedAt, type = TE.Type.CANNULA_CHANGE, glucoseUnit = GlucoseUnit.MGDL, ids = IDs(pumpType = pumpType))
        )
    }

    @BeforeEach
    fun prepare() = runTest {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Rome"))
        whenever(preferences.get(BooleanKey.AlertPodChangeEarly)).thenReturn(true)
        whenever(preferences.get(IntKey.PodChangeNightFrom)).thenReturn(22)
        whenever(preferences.get(IntKey.PodChangeNightTo)).thenReturn(7)
        whenever(preferences.get(IntKey.PodChangeOutDays)).thenReturn(0)
        whenever(preferences.get(IntKey.PodChangeOutFrom)).thenReturn(8)
        whenever(preferences.get(IntKey.PodChangeOutTo)).thenReturn(18)
        whenever(preferences.get(LongNonKey.PodChangeRemindedFor)).thenReturn(0L)
        whenever(dateUtil.now()).thenReturn(at(4, 20))
        whenever(dateUtil.dayNameString(any(), any())).thenReturn("day")
        whenever(dateUtil.timeString(any<Long>())).thenReturn("time")
        whenever(rh.gs(any(), anyVararg())).thenReturn("text")
        lastPodChange(PumpType.OMNIPOD_5)
        sut = PodChangeReminder(aapsLogger, persistenceLayer, preferences, dateUtil, rh, notifications)
    }

    @AfterEach
    fun restoreZone() = TimeZone.setDefault(oldZone)

    private val posted get() = notifications.posted.map { it.first }

    @Test
    fun `reminds in the evening before a night expiry`() = runTest {
        sut.check()

        assertThat(posted).containsExactly(NotificationId.POD_CHANGE_EARLY)
        verify(preferences).put(LongNonKey.PodChangeRemindedFor, changedAt)
    }

    @Test
    fun `reminds once per pod`() = runTest {
        whenever(preferences.get(LongNonKey.PodChangeRemindedFor)).thenReturn(changedAt)

        sut.check()

        assertThat(posted).isEmpty()
        verify(preferences, never()).put(eq(LongNonKey.PodChangeRemindedFor), any())
    }

    @Test
    fun `is quiet before and after the good time`() = runTest {
        whenever(dateUtil.now()).thenReturn(at(4, 18))
        sut.check()
        whenever(dateUtil.now()).thenReturn(at(4, 22))
        sut.check()

        assertThat(posted).isEmpty()
    }

    @Test
    fun `is quiet when switched off`() = runTest {
        whenever(preferences.get(BooleanKey.AlertPodChangeEarly)).thenReturn(false)

        sut.check()

        assertThat(posted).isEmpty()
    }

    /** The 72 hours are true only for an Omnipod 5. */
    @Test
    fun `is quiet for another pump`() = runTest {
        lastPodChange(PumpType.DANA_I)
        sut.check()
        lastPodChange(null)
        sut.check()

        assertThat(posted).isEmpty()
    }

    @Test
    fun `a new pod clears the reminder of the old one`() = runTest {
        whenever(preferences.get(LongNonKey.PodChangeRemindedFor)).thenReturn(changedAt - 1)
        whenever(dateUtil.now()).thenReturn(changedAt + 1)

        sut.check()

        assertThat(posted).isEmpty()
        verify(preferences).put(LongNonKey.PodChangeRemindedFor, 0L)
    }

    @Test
    fun `an error does not reach the caller`() = runTest {
        whenever(persistenceLayer.getLastTherapyRecordUpToNow(TE.Type.CANNULA_CHANGE)).thenThrow(IllegalStateException("db"))

        sut.check()

        assertThat(posted).isEmpty()
    }
}
