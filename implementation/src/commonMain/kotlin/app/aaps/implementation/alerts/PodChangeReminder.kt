package app.aaps.implementation.alerts

import app.aaps.core.data.model.TE
import app.aaps.core.data.pump.defs.PumpType
import app.aaps.core.data.time.T
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationManager
import app.aaps.core.interfaces.resources.TextResolver
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.LongNonKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.implementation.ImplementationStrings
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone

/**
 * Tells the user early when an Omnipod 5 will expire at night or while they are usually out, so that
 * the pod can be changed at a better time before.
 *
 * It is only a reminder. It reads the time of the last pod change from the treatments and never talks
 * to the pump, so the alarms of the pod and of the driver stay as they are. The same record reaches a
 * client, so the reminder works there too.
 *
 * The life of the pod starts a few minutes before that record is written, so the real expiry is a
 * little earlier than the time calculated here. The text says "about" for this reason.
 */
@Inject
class PodChangeReminder(
    private val aapsLogger: AAPSLogger,
    private val persistenceLayer: PersistenceLayer,
    private val preferences: Preferences,
    private val dateUtil: DateUtil,
    private val rh: TextResolver,
    private val notificationManager: NotificationManager
) {

    /** Never throws: the caller also runs the pump checks, and a reminder must not stop them. */
    suspend fun check() {
        try {
            remindIfNeeded()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            aapsLogger.error(LTag.CORE, "Pod change reminder failed", e)
        }
    }

    private suspend fun remindIfNeeded() {
        val podChange = persistenceLayer.getLastTherapyRecordUpToNow(TE.Type.CANNULA_CHANGE)
            ?.takeIf { it.ids.pumpType == PumpType.OMNIPOD_5 }
        val remindedFor = preferences.get(LongNonKey.PodChangeRemindedFor)
        val enabled = preferences.get(BooleanKey.AlertPodChangeEarly)
        // The pod was changed, or the reminder was switched off, so the old card is no longer true
        if (remindedFor != 0L && (!enabled || podChange?.timestamp != remindedFor)) {
            notificationManager.dismiss(NotificationId.POD_CHANGE_EARLY)
            preferences.put(LongNonKey.PodChangeRemindedFor, 0L)
        }
        if (!enabled || podChange == null || podChange.timestamp == remindedFor) return

        val expiresAt = podChange.timestamp + POD_LIFE
        val plan = PodChangePlanner.plan(expiresAt, usualHours(), TimeZone.currentSystemDefault()) ?: return
        if (dateUtil.now() !in plan.remindAt until plan.changeBy) return

        val text = when (plan.reason) {
            PodChangePlanner.Reason.NIGHT -> ImplementationStrings.pod_change_early_night
            PodChangePlanner.Reason.OUT   -> ImplementationStrings.pod_change_early_out
        }
        notificationManager.post(
            id = NotificationId.POD_CHANGE_EARLY,
            text = rh.gs(
                text,
                dateUtil.dayNameString(expiresAt, DAY_FORMAT), dateUtil.timeString(expiresAt),
                dateUtil.dayNameString(plan.changeBy, DAY_FORMAT), dateUtil.timeString(plan.changeBy)
            ),
            date = dateUtil.now(),
            validTo = expiresAt
        )
        preferences.put(LongNonKey.PodChangeRemindedFor, podChange.timestamp)
    }

    private fun usualHours() = PodChangePlanner.UsualHours(
        nightFrom = preferences.get(IntKey.PodChangeNightFrom),
        nightTo = preferences.get(IntKey.PodChangeNightTo),
        outDays = when (preferences.get(IntKey.PodChangeOutDays)) {
            1    -> DayOfWeek.entries.toSet() - DayOfWeek.SATURDAY - DayOfWeek.SUNDAY
            2    -> DayOfWeek.entries.toSet() - DayOfWeek.SUNDAY
            3    -> DayOfWeek.entries.toSet()
            else -> emptySet()
        },
        outFrom = preferences.get(IntKey.PodChangeOutFrom),
        outTo = preferences.get(IntKey.PodChangeOutTo)
    )

    companion object {

        /** The nominal life of a pod. It is the "Pod expires" time of the pod screen; the pod stops 8 hours later. */
        val POD_LIFE = T.hours(72).msecs()
        private const val DAY_FORMAT = "EEEE"
    }
}
