package app.aaps.ui.widget.glance

import app.aaps.core.data.iob.InMemoryGlucoseValue
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.aps.AutosensDataStore
import app.aaps.core.interfaces.iob.GlucoseStatusProvider
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.interfaces.overview.LastBgData
import app.aaps.core.interfaces.overview.graph.BgDataPoint
import app.aaps.core.interfaces.overview.graph.BgRange
import app.aaps.core.interfaces.overview.graph.OverviewDataCache
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.TrendCalculator
import app.aaps.shared.tests.generatedTextResolver
import app.aaps.ui.UiStringsValues
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.junit.jupiter.MockitoSettings
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.whenever
import org.mockito.quality.Strictness

@ExtendWith(MockitoExtension::class)
@MockitoSettings(strictness = Strictness.LENIENT)
class KoalaWidgetStateLoaderTest {

    @Mock lateinit var cache: OverviewDataCache
    @Mock lateinit var profileUtil: ProfileUtil
    @Mock lateinit var lastBgData: LastBgData
    @Mock lateinit var trendCalculator: TrendCalculator
    @Mock lateinit var iobCobCalculator: IobCobCalculator
    @Mock lateinit var ads: AutosensDataStore
    @Mock lateinit var glucoseStatusProvider: GlucoseStatusProvider
    @Mock lateinit var dateUtil: DateUtil

    private val rh = generatedTextResolver("ui" to UiStringsValues::textOf)
    private lateinit var loader: KoalaWidgetStateLoader

    private val timestamp = 1_700_000_000_000L

    @BeforeEach
    fun setUp() {
        whenever(cache.bucketedDataFlow).thenReturn(MutableStateFlow(emptyList<BgDataPoint>()))
        whenever(profileUtil.units).thenReturn(GlucoseUnit.MGDL)
        whenever(profileUtil.fromMgdlToStringInUnits(anyOrNull(), any())).thenReturn("62")
        whenever(lastBgData.lastBg()).thenReturn(InMemoryGlucoseValue(timestamp = timestamp, value = 62.0))
        whenever(lastBgData.isActualBg()).thenReturn(true)
        whenever(iobCobCalculator.ads).thenReturn(ads)
        whenever(trendCalculator.getTrendArrow(any())).thenReturn(TrendArrow.SINGLE_DOWN)
        whenever(dateUtil.timeString(timestamp)).thenReturn("14:32")
        loader = KoalaWidgetStateLoader({ cache }, profileUtil, lastBgData, trendCalculator, iobCobCalculator, glucoseStatusProvider, dateUtil, rh)
    }

    @Test
    fun `nothing without a reading`() {
        whenever(lastBgData.lastBg()).thenReturn(null)

        assertThat(loader.loadState()).isNull()
    }

    @Test
    fun `a low reading is low and keeps its clock time`() {
        whenever(lastBgData.isLow()).thenReturn(true)

        val state = loader.loadState()!!

        assertThat(state.range).isEqualTo(BgRange.LOW)
        assertThat(state.isOutdated).isFalse()
        assertThat(state.trendArrow).isEqualTo(TrendArrow.SINGLE_DOWN)
        assertThat(state.timeText).isEqualTo("14:32")
        assertThat(state.curve.mgdl.last()).isEqualTo(62f)
    }

    /** The arrow of an old reading says where BG was going then, not now. */
    @Test
    fun `an old reading has no arrow and no delta and says that it is old`() {
        whenever(lastBgData.isActualBg()).thenReturn(false)

        val state = loader.loadState()!!

        assertThat(state.isOutdated).isTrue()
        assertThat(state.trendArrow).isNull()
        assertThat(state.deltaText).isNull()
        assertThat(state.rangeText).isEqualTo("old reading")
        assertThat(state.spoken).isEqualTo("Glucose: 62, old reading, 14:32")
    }
}
