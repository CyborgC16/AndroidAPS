package app.aaps.ui.widget

import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import app.aaps.core.interfaces.di.injectMetroMembers
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.ui.widget.glance.KoalaGlanceWidget
import dev.zacsweers.metro.Inject

/**
 * [GlanceAppWidgetReceiver] for the widget with the koala of the overview. See [Widget] for why widget
 * state is resolved inside `provideGlance` rather than injected into the receiver.
 *
 * It once showed a cat. Keep the class name: Android removes a widget from the home screen when its receiver is gone.
 */
class CatWidget : GlanceAppWidgetReceiver() {

    @Inject lateinit var aapsLogger: AAPSLogger

    override val glanceAppWidget: GlanceAppWidget = KoalaGlanceWidget()

    override fun onReceive(context: Context, intent: Intent) {
        context.injectMetroMembers(this)
        aapsLogger.debug(LTag.WIDGET, "CatWidget onReceive ${intent.action}")
        super.onReceive(context, intent)
    }
}
