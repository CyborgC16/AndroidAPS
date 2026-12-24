package app.aaps.ui.widget.glance

import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.InterfacesStrings
import app.aaps.core.interfaces.iob.GlucoseStatusProvider
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.interfaces.overview.LastBgData
import app.aaps.core.interfaces.overview.graph.BgRange
import app.aaps.core.interfaces.overview.graph.OverviewDataCache
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.interfaces.resources.TextResolver
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.TrendCalculator
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.leftToRightText
import app.aaps.core.ui.extensions.directionToDescription
import app.aaps.ui.UiStrings
import app.aaps.ui.compose.overview.KoalaCurve
import app.aaps.ui.compose.overview.koalaCurve
import app.aaps.ui.compose.overview.word
import dev.zacsweers.metro.Inject

/**
 * What the koala widget shows. Texts are ready to draw, in the units of the user.
 *
 * With an old reading [trendArrow] and [deltaText] are null: they say where BG was going then, not now.
 *
 * @property timeText Clock time of the reading. Not "2 min ago": the launcher keeps showing the last picture
 * when the app cannot draw a new one, and then an age would be wrong while a clock time stays true
 * @property timestamp Time of the reading, picks the step of the walk that is drawn
 * @property spoken The whole widget as one sentence for a screen reader
 */
internal data class KoalaWidgetState(
    val bgText: String,
    val range: BgRange,
    val isOutdated: Boolean,
    val trendArrow: TrendArrow?,
    val rangeText: String,
    val deltaText: String?,
    val timeText: String,
    val timestamp: Long,
    val curve: KoalaCurve,
    val spoken: String
)

/** Reads the current BG for the koala widget. The cache is a provider for the same reason as in [BgGraphStateLoader]. */
@Inject
class KoalaWidgetStateLoader(
    private val cacheProvider: () -> OverviewDataCache,
    private val profileUtil: ProfileUtil,
    private val lastBgData: LastBgData,
    private val trendCalculator: TrendCalculator,
    private val iobCobCalculator: IobCobCalculator,
    private val glucoseStatusProvider: GlucoseStatusProvider,
    private val dateUtil: DateUtil,
    private val rh: TextResolver
) {

    /** Null without any reading. */
    internal fun loadState(): KoalaWidgetState? {
        val lastBg = lastBgData.lastBg() ?: return null
        val isOutdated = !lastBgData.isActualBg()
        val range = when {
            lastBgData.isLow()  -> BgRange.LOW
            lastBgData.isHigh() -> BgRange.HIGH
            else                -> BgRange.IN_RANGE
        }
        val bgText = profileUtil.fromMgdlToStringInUnits(lastBg.recalculated)
        val rangeText = rh.gs(if (isOutdated) UiStrings.a11y_bg_old_reading else range.word())
        val trendArrow = if (isOutdated) null else trendCalculator.getTrendArrow(iobCobCalculator.ads)
        val deltaText = if (isOutdated) null else glucoseStatusProvider.glucoseStatusData?.let { leftToRightText(profileUtil.fromMgdlToSignedStringInUnits(it.delta)) }
        val timeText = dateUtil.timeString(lastBg.timestamp)
        val spoken = listOfNotNull(
            rh.gs(InterfacesStrings.confirmation_line, rh.gs(CoreUiStrings.glucose), bgText),
            rangeText,
            trendArrow?.let { rh.gs(it.directionToDescription()) },
            deltaText?.let { rh.gs(UiStrings.a11y_bg_delta, it) },
            timeText
        ).joinToString(", ")
        return KoalaWidgetState(
            bgText = bgText,
            range = range,
            isOutdated = isOutdated,
            trendArrow = trendArrow,
            rangeText = rangeText,
            deltaText = deltaText,
            timeText = timeText,
            timestamp = lastBg.timestamp,
            curve = koalaCurve(
                now = lastBg.timestamp,
                current = lastBg.recalculated,
                readings = cacheProvider().bucketedDataFlow.value,
                predictions = emptyList(),
                toMgdl = { profileUtil.convertToMgdl(it, profileUtil.units) }
            ),
            spoken = spoken
        )
    }
}
