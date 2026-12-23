package app.aaps.ui.widget

import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import app.aaps.core.interfaces.di.injectMetroMembers
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.ui.widget.glance.CatGlanceWidget
import dev.zacsweers.metro.Inject

/**
 * [GlanceAppWidgetReceiver] for the widget with the kitten of the overview. See [Widget] for why widget
 * state is resolved inside `provideGlance` rather than injected into the receiver.
 */
class CatWidget : GlanceAppWidgetReceiver() {

    @Inject lateinit var aapsLogger: AAPSLogger

    override val glanceAppWidget: GlanceAppWidget = CatGlanceWidget()

    override fun onReceive(context: Context, intent: Intent) {
        context.injectMetroMembers(this)
        aapsLogger.debug(LTag.WIDGET, "CatWidget onReceive ${intent.action}")
        super.onReceive(context, intent)
    }
}
