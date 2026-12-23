package app.aaps.ui.compose.overview

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import app.aaps.core.ui.compose.FilledColors
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sin

/** How the cat feels, from the BG. */
internal enum class CatMood(val speed: Float) {

    /** BG is low: sad face, slow steps. */
    LOW(speed = 0.6f),
    IN_RANGE(speed = 1f),

    /** BG is high: open mouth, fast steps. */
    HIGH(speed = 1.35f),

    /** The reading is old: the cat sleeps and nothing moves, so the picture never looks live when it is not. */
    ASLEEP(speed = 0f)
}

/**
 * Seconds for the moving parts of the overview, counted faster or slower by [speed]. Stands still while not
 * [running], and when the user turned animations off in the system settings.
 *
 * Read the value only while drawing. It changes about 30 times a second.
 */
@Composable
internal fun rememberSceneClock(running: Boolean, speed: Float = 1f): State<Float> {
    val seconds = remember { mutableFloatStateOf(0f) }
    val currentSpeed by rememberUpdatedState(speed)
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        val motion = currentCoroutineContext()[MotionDurationScale]
        var last = withInfiniteAnimationFrameMillis { it }
        while (true) {
            // Half of the frames is smooth enough here and saves battery
            delay(FRAME_MILLIS)
            val now = withInfiniteAnimationFrameMillis { it }
            // Long pauses, for example after the app was in the background, must not make the cat jump
            val passed = (now - last).coerceAtMost(MAX_FRAME_MILLIS)
            last = now
            if (motion?.scaleFactor != 0f) seconds.floatValue += passed / 1000f * currentSpeed
        }
    }
    return seconds
}

/**
 * The kitten of the house walks on the BG line. The right end of the line, below the cat, is the current BG.
 *
 * It is only a picture, the numbers are beside it. A new [curve] moves in smoothly.
 *
 * @param seconds Time of the animation, from [rememberSceneClock]
 */
@Composable
internal fun CatScene(
    curve: CatCurve,
    mood: CatMood,
    colors: FilledColors,
    seconds: () -> Float,
    modifier: Modifier = Modifier
) {
    val layout = SceneLayout.CARD
    val shapes = remember { CatShapes() }
    var from by remember { mutableStateOf(curve.mgdl) }
    var to by remember { mutableStateOf(curve.mgdl) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(curve.mgdl) {
        if (curve.mgdl == to) return@LaunchedEffect
        from = between(from, to, progress.value)
        to = curve.mgdl
        progress.snapTo(0f)
        progress.animateTo(1f, tween(MOVE_MILLIS))
    }
    Canvas(modifier = modifier) {
        val unit = size.width / layout.width
        scale(scale = unit, pivot = Offset.Zero) {
            drawScene(
                layout = layout,
                heights = between(from, to, progress.value).map(layout::sceneY),
                sceneHeight = size.height / unit,
                curve = curve,
                mood = mood,
                colors = colors,
                time = seconds(),
                shapes = shapes
            )
        }
    }
}

/** Only the kitten, standing. It moves its tail and its head with [seconds], from [rememberSceneClock]. */
@Composable
internal fun CatPortrait(mood: CatMood, seconds: () -> Float, modifier: Modifier = Modifier) {
    val shapes = remember { CatShapes() }
    Canvas(modifier = modifier) {
        val unit = size.minDimension / PORTRAIT_SIZE
        withTransform({
            scale(unit, unit, Offset.Zero)
            translate(PORTRAIT_FEET.x, PORTRAIT_FEET.y)
        }) { drawCat(shapes, mood, time = seconds(), stride = 0f) }
    }
}

private fun between(from: List<Float>, to: List<Float>, part: Float): List<Float> =
    from.zip(to) { a, b -> a + (b - a) * part }

/**
 * One still picture of the scene, for places that cannot run an animation, like a home screen widget.
 *
 * @param unit Size of one scene unit in pixels
 * @param time Picks the moment of the walk that is drawn, in seconds
 */
internal fun DrawScope.drawStillCatScene(layout: SceneLayout, unit: Float, curve: CatCurve, mood: CatMood, colors: FilledColors, time: Float) {
    scale(scale = unit, pivot = Offset.Zero) {
        drawScene(
            layout = layout,
            heights = curve.mgdl.map(layout::sceneY),
            sceneHeight = size.height / unit,
            curve = curve,
            mood = mood,
            colors = colors,
            time = time,
            shapes = CatShapes()
        )
    }
}

/**
 * Where the parts of the scene are, in scene units. The cat has the same size in every layout.
 *
 * @property width Width of the scene
 * @property highestY Height of the line for the highest BG that is shown
 * @property lowestY Height of the line for the lowest BG that is shown
 * @property hasSun False where the numbers need the place of the sun
 */
internal class SceneLayout(val width: Float, private val highestY: Float, private val lowestY: Float, val hasSun: Boolean = true) {

    /** The cat, and with it the current BG. */
    val catX = width - CAT_ROOM
    val stepWidth = (catX - LINE_START) / CAT_CURVE_STEPS

    /** Height on the scene for a BG value. Very low and very high values stay on the scene. */
    fun sceneY(mgdl: Float): Float =
        lowestY - (mgdl.coerceIn(MIN_MGDL, MAX_MGDL) - MIN_MGDL) / (MAX_MGDL - MIN_MGDL) * (lowestY - highestY)

    fun stepX(step: Float): Float = LINE_START + step * stepWidth

    companion object {

        /** The card on the overview. The line is below the numbers, so it does not run through them. */
        val CARD = SceneLayout(width = 360f, highestY = 108f, lowestY = 226f)
    }
}

private fun DrawScope.drawScene(
    layout: SceneLayout,
    heights: List<Float>,
    sceneHeight: Float,
    curve: CatCurve,
    mood: CatMood,
    colors: FilledColors,
    time: Float,
    shapes: CatShapes
) {
    val catX = layout.catX
    if (layout.hasSun) drawCircle(SUN, radius = 15f, center = Offset(layout.width - 26f, 28f))
    drawCloud(time, shapes)

    val now = heights.last()
    val hill = layout.smoothPath(heights, 0, heights.lastIndex)
    hill.lineTo(layout.width, now)
    hill.lineTo(layout.width, sceneHeight)
    hill.lineTo(LINE_START, sceneHeight)
    hill.close()
    drawPath(hill, colors.track)

    // The line is drawn only where there are readings
    var start = 0
    while (start < heights.lastIndex) {
        if (!curve.measured[start]) {
            start++
            continue
        }
        var end = start
        while (end < heights.lastIndex && curve.measured[end + 1]) end++
        if (end > start) drawPath(layout.smoothPath(heights, start, end), colors.accent, style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        start = end + 1
    }

    val grassWidth = catX - LINE_START
    val grassCount = (grassWidth / GRASS_GAP).roundToInt().coerceAtLeast(1)
    repeat(grassCount) { index ->
        val x = LINE_START + (index * grassWidth / grassCount - time * GRASS_SPEED).mod(grassWidth)
        translate(x, layout.heightAt(heights, x) - 1f) { drawPath(shapes.grass, GRASS, style = Stroke(2.5f, cap = StrokeCap.Round)) }
    }

    if (mood != CatMood.ASLEEP) {
        curve.predictions.forEach { drawCircle(colors.accent, radius = 2f, center = Offset(layout.stepX(CAT_CURVE_STEPS + it.steps), layout.sceneY(it.mgdl)), alpha = 0.45f) }
    }

    val slope = (atan2(now - heights[heights.lastIndex - 2], 2 * layout.stepWidth) * DEGREES).coerceIn(-MAX_SLOPE, MAX_SLOPE)
    val stride = time * STRIDE_SPEED
    val bounce = if (mood == CatMood.ASLEEP) 0f else abs(sin(stride)) * 2f
    withTransform({
        translate(catX - 6f, now - 2f - bounce)
        rotate(slope * 0.7f, Offset.Zero)
        scale(CAT_SCALE, CAT_SCALE, Offset.Zero)
    }) { drawCat(shapes, mood, time, stride) }

    if (mood == CatMood.ASLEEP) {
        repeat(3) { index ->
            translate(catX + 34f + index * 14f, now - 82f - index * 5f) { drawPath(shapes.snore, colors.accent, style = Stroke(2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        }
    }
}

private fun DrawScope.drawCloud(time: Float, shapes: CatShapes) {
    val x = (CLOUD_START - time * CLOUD_SPEED).mod(CLOUD_WAY) - CLOUD_WIDTH
    withTransform({
        translate(x, 50f)
        scale(0.6f, 0.6f, Offset.Zero)
        // Faint behind the numbers, so they stay easy to read
    }) { drawPath(shapes.cloud, Color.White, alpha = if (x < NUMBERS_END) 0.35f else 0.95f) }
}

private fun DrawScope.drawCat(shapes: CatShapes, mood: CatMood, time: Float, stride: Float) {
    val asleep = mood == CatMood.ASLEEP
    rotate(if (asleep) 0f else sin(time * 3f) * 9f, Offset(-20f, -27f)) {
        drawPath(shapes.tail, TAIL, style = Stroke(7f, cap = StrokeCap.Round))
    }
    fun leg(x: Float, phase: Float, fur: Color) = withTransform({
        translate(x, -15f)
        rotate(if (asleep) 0f else sin(stride + phase) * 26f, Offset.Zero)
    }) {
        drawLine(OUTLINE, Offset.Zero, Offset(0f, 13f), 8.6f, StrokeCap.Round)
        drawLine(fur, Offset.Zero, Offset(0f, 13f), 6f, StrokeCap.Round)
        // The hind legs have a dark mark on the heel
        if (x < 0f) drawPath(shapes.heel, EARS, style = Stroke(2.6f, cap = StrokeCap.Round))
    }
    leg(x = -9f, phase = 3f, fur = FUR_SHADE)
    leg(x = 17f, phase = 0f, fur = FUR_SHADE)
    drawOval(FUR, topLeft = Offset(-23f, -36.5f), size = Size(44f, 25f))
    drawPath(shapes.bodyPatches, PATCH)
    drawOval(OUTLINE, topLeft = Offset(-23f, -36.5f), size = Size(44f, 25f), style = Stroke(1.4f))
    leg(x = -14f, phase = 0f, fur = FUR)
    leg(x = 12f, phase = 3f, fur = FUR)
    rotate(if (asleep) 14f else sin(time * 1.7f) * 4f, Offset(15f, -30f)) { drawHead(shapes, mood, time) }
}

private fun DrawScope.drawHead(shapes: CatShapes, mood: CatMood, time: Float) {
    drawPath(shapes.ears, EARS)
    drawPath(shapes.ears, EARS, style = Stroke(2f, join = StrokeJoin.Round))
    drawPath(shapes.innerEars, INNER_EAR)
    drawCircle(FUR, radius = 14f, center = HEAD)
    drawPath(shapes.headPatches, PATCH)
    drawCircle(OUTLINE, radius = 14f, center = HEAD, style = Stroke(1.4f))
    drawPath(shapes.noseMarks, EARS, style = Stroke(2f, cap = StrokeCap.Round))
    val open = when {
        mood == CatMood.ASLEEP                -> 0.15f
        time.mod(BLINK_EVERY) > BLINK_EVERY - 0.14f -> 0.1f
        else                                  -> 1f
    }
    for (x in EYES_X) withTransform({
        translate(x, -42f)
        scale(1f, open, Offset.Zero)
    }) {
        drawCircle(EYE_EDGE, radius = 3.3f, center = Offset.Zero)
        drawCircle(IRIS, radius = 2.5f, center = Offset.Zero)
        drawOval(PUPIL, topLeft = Offset(-1.3f, -2f), size = Size(2.6f, 4f))
        drawCircle(Color.White, radius = 0.8f, center = Offset(-0.9f, -1f))
    }
    for (x in CHEEKS_X) drawCircle(CHEEK, radius = 2.2f, center = Offset(x, -36f), alpha = 0.55f)
    drawPath(shapes.nose, NOSE)
    val mouth = when (mood) {
        CatMood.LOW  -> shapes.sadMouth
        CatMood.HIGH -> shapes.openMouth
        else         -> shapes.smile
    }
    translate(25f, -34.5f) { drawPath(mouth, EYE_EDGE, style = Stroke(1.3f, cap = StrokeCap.Round)) }
    drawPath(shapes.whiskers, OUTLINE, style = Stroke(0.8f, cap = StrokeCap.Round))
}

/** A soft line through the heights from step [start] to step [end]. */
private fun SceneLayout.smoothPath(heights: List<Float>, start: Int, end: Int): Path = Path().apply {
    moveTo(stepX(start.toFloat()), heights[start])
    for (i in start + 1 until end) {
        quadraticTo(stepX(i.toFloat()), heights[i], stepX(i + 0.5f), (heights[i] + heights[i + 1]) / 2)
    }
    lineTo(stepX(end.toFloat()), heights[end])
}

private fun SceneLayout.heightAt(heights: List<Float>, x: Float): Float {
    val step = ((x - LINE_START) / stepWidth).coerceIn(0f, heights.lastIndex.toFloat())
    val index = step.toInt().coerceAtMost(heights.lastIndex - 1)
    return heights[index] + (heights[index + 1] - heights[index]) * (step - index)
}

/** The shapes of the drawing. The cat stands with its feet at 0, 0 and looks to the right. */
private class CatShapes {

    val cloud = path("M0 0a11 11 0 0 1 3 -21a17 17 0 0 1 32 -4a13 13 0 0 1 14 25z")
    val grass = path("M-4 0L-6 -7M0 0V-9M4 0L6 -7")
    val snore = path("M0 0H8L0 9H8")
    val tail = path("M-20 -27C-27 -36 -30 -48 -26 -60C-25 -63 -23 -65 -20 -66")
    val heel = path("M-2.2 9.5Q-3 13 -1 15.5")
    val bodyPatches = path(
        "M-21.8 -26C-18 -35 -10 -36.7 -4.5 -36C-3 -31 -5 -27 -9 -25C-14 -22.5 -20 -22.5 -21.8 -26Z" +
            "M2 -36.1C8 -35.8 13 -33.5 16 -30.5C14 -27 8 -27 5 -29C3 -31 2 -33.5 2 -36.1Z"
    )
    val ears = path("M12.6 -47L11.5 -62L22.5 -54ZM37.4 -47L38.5 -62L27.5 -54Z")
    val innerEars = path("M14.8 -50L14 -57.5L19.5 -53.5ZM35.2 -50L36 -57.5L30.5 -53.5Z")
    val headPatches = path(
        "M11.8 -45C12.5 -50 16.5 -54 22.5 -54.8C23.4 -50 22.6 -44.5 20 -39.5C16 -38 12.5 -40 11.8 -45Z" +
            "M38.2 -45C37.5 -50 33.5 -54 27.5 -54.8C26.6 -50 27.4 -44.5 30 -39.5C34 -38 37.5 -40 38.2 -45Z"
    )
    val noseMarks = path("M21.4 -40.5Q22.8 -38.5 22.9 -36.5M28.6 -40.5Q27.2 -38.5 27.1 -36.5")
    val nose = path("M22.6 -37.2H27.4L25 -34Z")
    val whiskers = path("M13 -37L5.5 -38.5M13 -34.8L6 -33.8M37 -37L44.5 -38.5M37 -34.8L44 -33.8")
    val sadMouth = path("M0 0V1.5M-3 4Q0 1 3 4")
    val openMouth = path("M0 0V1.5M-1.6 3.5a1.6 1.8 0 1 0 3.2 0a1.6 1.8 0 1 0 -3.2 0")
    val smile = path("M0 0V1.5Q-1 4 -3.6 2.8M0 1.5Q1 4 3.6 2.8")

    private fun path(data: String): Path = PathParser().parsePathString(data).toPath()
}

/** Shape of the scene on the card, width by height. */
internal const val SCENE_RATIO = 1.5f

private const val MIN_MGDL = 40f
private const val MAX_MGDL = 340f

/** Side of the square around the standing cat, and where its feet are in it. */
private const val PORTRAIT_SIZE = 82f
private val PORTRAIT_FEET = Offset(34f, 75f)

private const val LINE_START = -10f
/** From the feet of the cat to the right edge. */
private const val CAT_ROOM = 92f
private const val CAT_SCALE = 1.22f
/** A sudden jump of BG must not tip the cat over. */
private const val MAX_SLOPE = 30f
private const val STRIDE_SPEED = 7f

private const val GRASS_GAP = 35f
private const val GRASS_SPEED = 26f

private const val CLOUD_START = 265f
private const val CLOUD_WAY = 420f
private const val CLOUD_WIDTH = 55f
private const val CLOUD_SPEED = 11f
private const val NUMBERS_END = 200f

private const val BLINK_EVERY = 3.4f
private const val MOVE_MILLIS = 1500
private const val FRAME_MILLIS = 25L
private const val MAX_FRAME_MILLIS = 100L
private const val DEGREES = 180f / PI.toFloat()

private val HEAD = Offset(25f, -41f)
private val EYES_X = floatArrayOf(19f, 31f)
private val CHEEKS_X = floatArrayOf(15.5f, 34.5f)

// The colors of the kitten: white with beige patches, dark ears and an almost black tail
private val FUR = Color(0xFFFFFDFA)
private val FUR_SHADE = Color(0xFFEBE4DE)
private val PATCH = Color(0xFFCBB7A3)
private val OUTLINE = Color(0xFF8D7C71)
private val EARS = Color(0xFF6E5C54)
private val INNER_EAR = Color(0xFFEEB0A8)
private val TAIL = Color(0xFF2E2523)
private val EYE_EDGE = Color(0xFF4A3B36)
private val IRIS = Color(0xFF86B3D1)
private val PUPIL = Color(0xFF1D1614)
private val CHEEK = Color(0xFFF5A9A4)
private val NOSE = Color(0xFFE88D86)
private val SUN = Color(0xFFFFD02E)
private val GRASS = Color(0xFF3F9B62)
