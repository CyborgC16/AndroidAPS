package app.aaps.ui.widget.glance

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import app.aaps.core.interfaces.configuration.awaitInitialized
import app.aaps.ui.compose.overview.NO_BG_TEXT

/** Home screen widget with the koala of the overview card, the BG and the trend. Drawn for each widget size ([SizeMode.Exact]). */
class KoalaGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val deps = WidgetDependencies.from(context)
        // See AapsGlanceWidget: `done` alone is true during a settings import, awaitInitialized is not.
        val ready = deps.config.awaitInitialized(AWAIT_INIT_TIMEOUT_MS)
        val state = if (ready) deps.koalaWidgetStateLoader.loadState() else null
        provideContent { CatContent(state) }
    }

    private companion object {

        const val AWAIT_INIT_TIMEOUT_MS = 5_000L
    }
}

@Composable
private fun CatContent(state: KoalaWidgetState?) {
    val context = LocalContext.current
    val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
    val size = LocalSize.current
    val bitmap = remember(state, size) { KoalaBitmapRenderer(context).render(size.width.value, size.height.value, state) }
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .let { if (launchIntent != null) it.clickable(actionStartActivity(launchIntent)) else it },
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = state?.spoken ?: NO_BG_TEXT,
            contentScale = ContentScale.Fit,
            modifier = GlanceModifier.fillMaxSize()
        )
    }
}
