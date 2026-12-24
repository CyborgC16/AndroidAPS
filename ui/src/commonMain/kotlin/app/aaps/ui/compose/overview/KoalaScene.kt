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
import androidx.compose.ui.graphics.PathEffect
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
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin

/** How the koala feels, from the BG. */
internal enum class KoalaMood(val speed: Float, val sun: Color) {

    /** BG is low: sad face, slow steps. */
    LOW(speed = 0.55f, sun = Color(0xFFE58A72)),
    IN_RANGE(speed = 0.85f, sun = Color(0xFFF3D987)),

    /** BG is high: open mouth, fast steps. */
    HIGH(speed = 1.2f, sun = Color(0xFFE9A13B)),

    /** The reading is old: the koala sleeps and nothing moves, so the picture never looks live when it is not. */
    ASLEEP(speed = 0f, sun = Color(0xFFD3D5C8))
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
            // Long pauses, for example after the app was in the background, must not make the koala jump
            val passed = (now - last).coerceAtMost(MAX_FRAME_MILLIS)
            last = now
            if (motion?.scaleFactor != 0f) seconds.floatValue += passed / 1000f * currentSpeed
        }
    }
    return seconds
}

/**
 * A koala walks on a branch that follows the BG. The right end of the branch, below the koala, is the current BG.
 *
 * It is only a picture, the numbers are beside it. A new [curve] moves in smoothly.
 *
 * @param seconds Time of the animation, from [rememberSceneClock]
 */
@Composable
internal fun KoalaScene(
    curve: KoalaCurve,
    mood: KoalaMood,
    colors: FilledColors,
    seconds: () -> Float,
    modifier: Modifier = Modifier
) {
    val layout = SceneLayout.CARD
    val shapes = remember { KoalaShapes() }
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

/** Only the koala, standing. It moves its head with [seconds], from [rememberSceneClock]. */
@Composable
internal fun KoalaPortrait(mood: KoalaMood, seconds: () -> Float, modifier: Modifier = Modifier) {
    val shapes = remember { KoalaShapes() }
    Canvas(modifier = modifier) {
        val unit = size.minDimension / PORTRAIT_SIZE
        withTransform({
            scale(unit, unit, Offset.Zero)
            translate(PORTRAIT_FEET.x, PORTRAIT_FEET.y)
        }) { drawKoala(shapes, mood, time = seconds(), stride = 0f) }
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
internal fun DrawScope.drawStillKoalaScene(layout: SceneLayout, unit: Float, curve: KoalaCurve, mood: KoalaMood, colors: FilledColors, time: Float) {
    scale(scale = unit, pivot = Offset.Zero) {
        drawScene(
            layout = layout,
            heights = curve.mgdl.map(layout::sceneY),
            sceneHeight = size.height / unit,
            curve = curve,
            mood = mood,
            colors = colors,
            time = time,
            shapes = KoalaShapes()
        )
    }
}

/**
 * Where the parts of the scene are, in scene units. The koala has the same size in every layout.
 *
 * @property width Width of the scene
 * @property highestY Height of the line for the highest BG that is shown
 * @property lowestY Height of the line for the lowest BG that is shown
 * @property hasSun False where the numbers need the place of the sun
 */
internal class SceneLayout(val width: Float, val highestY: Float, private val lowestY: Float, val hasSun: Boolean = true) {

    /** The koala, and with it the current BG. */
    val koalaX = width - KOALA_ROOM
    val stepWidth = (koalaX - LINE_START) / KOALA_CURVE_STEPS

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
    curve: KoalaCurve,
    mood: KoalaMood,
    colors: FilledColors,
    time: Float,
    shapes: KoalaShapes
) {
    val koalaX = layout.koalaX
    val asleep = mood == KoalaMood.ASLEEP
    val walked = time * WALK_SPEED
    if (layout.hasSun) drawCircle(mood.sun, radius = 17f, center = Offset(layout.width - 38f, 34f))
    drawForest(layout, sceneHeight, walked, colors, shapes)

    val now = heights.last()
    // Below the branch, so a gap in the readings shows as a thin line where the branch is missing
    drawPath(layout.smoothPath(heights, 0, heights.lastIndex), BARK_EDGE, alpha = 0.5f, style = Stroke(1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    var start = 0
    while (start < heights.lastIndex) {
        if (!curve.measured[start]) {
            start++
            continue
        }
        var end = start
        while (end < heights.lastIndex && curve.measured[end + 1]) end++
        if (end > start) drawBranch(layout.smoothPath(heights, start, end))
        start = end + 1
    }
    // The koala always has a piece of branch to stand on, also with the first reading after a gap
    if (!curve.measured[heights.lastIndex - 1]) drawBranch(layout.smoothPath(heights, heights.lastIndex - 2, heights.lastIndex))

    val branchWidth = koalaX - LINE_START
    val twigCount = (branchWidth / TWIG_GAP).roundToInt().coerceAtLeast(1)
    repeat(twigCount) { index ->
        val x = LINE_START + (index * branchWidth / twigCount - walked).mod(branchWidth)
        val y = layout.heightAt(heights, x)
        val up = index % 2 == 0
        // Close to the numbers a twig is smaller, so its leaves do not cover them
        val size = if (up) ((y - layout.highestY + 8f) / 28f).coerceIn(0.35f, 1f) else 1f
        if (curve.measured[layout.stepAt(x).roundToInt()]) withTransform({
            translate(x, y + if (up) -4f else 4f)
            rotate(if (asleep) 0f else sin(time * 1.6f + index) * 5f, Offset.Zero)
            scale(size, size, Offset.Zero)
        }) {
            drawPath(if (up) shapes.twigUp else shapes.twigDown, BARK_EDGE, style = Stroke(2f, cap = StrokeCap.Round))
            drawPath(if (up) shapes.leavesUp else shapes.leavesDown, colors.leaf)
        }
    }

    if (!asleep) {
        curve.predictions.forEach { drawCircle(colors.accent, radius = 2.2f, center = Offset(layout.stepX(KOALA_CURVE_STEPS + it.steps), layout.sceneY(it.mgdl)), alpha = 0.6f) }
        drawFallingLeaves(koalaX, sceneHeight, time, colors.leaf, shapes)
    }

    val slope = (atan2(now - heights[heights.lastIndex - 2], 2 * layout.stepWidth) * DEGREES).coerceIn(-MAX_SLOPE, MAX_SLOPE)
    val stride = time * STRIDE_SPEED
    val bounce = if (asleep) 0f else abs(sin(stride)) * 1.6f
    withTransform({
        // Asleep it lies on the branch, with its legs hanging down
        translate(koalaX - 14f, now - 5f - bounce + if (asleep) 8f else 0f)
        rotate(slope * 0.7f + if (asleep) 0f else sin(stride) * 1.6f, Offset.Zero)
        scale(KOALA_SCALE, KOALA_SCALE, Offset.Zero)
    }) { drawKoala(shapes, mood, time, stride) }

    if (asleep) {
        repeat(3) { index ->
            translate(koalaX + 36f + index * 14f, now - 74f - index * 5f) { drawPath(shapes.snore, colors.accent, style = Stroke(2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        }
    }
}

/** Two rows of firs and some tall trunks. The far ones move slower than the near ones. */
private fun DrawScope.drawForest(layout: SceneLayout, sceneHeight: Float, walked: Float, colors: FilledColors, shapes: KoalaShapes) {
    // A low scene, as in a small widget, gets lower trees
    val treeSize = (sceneHeight / CARD_HEIGHT).coerceAtMost(1f)
    fun row(trees: Path, tileWidth: Float, speed: Float, color: Color) {
        val first = -(walked * speed).mod(tileWidth)
        repeat(ceil((layout.width - first) / tileWidth).toInt()) { index ->
            withTransform({
                translate(first + index * tileWidth, sceneHeight)
                scale(1f, treeSize, Offset.Zero)
            }) { drawPath(trees, color) }
        }
    }
    row(shapes.farTrees, FAR_TILE, speed = 0.18f, color = colors.track)
    val trunkCount = ceil((layout.width + TRUNK_WIDTH) / TRUNK_GAP).toInt()
    repeat(trunkCount) { index ->
        val x = (index * TRUNK_GAP + 60f - walked * 0.35f).mod(trunkCount * TRUNK_GAP) - TRUNK_WIDTH / 2
        // Faint behind the numbers, so they stay easy to read
        val alpha = if (x < NUMBERS_END) 0.55f else 1f
        withTransform({
            translate(x, 0f)
            scale(1f, sceneHeight / CARD_HEIGHT, Offset.Zero)
        }) {
            drawPath(shapes.trunk, colors.track, alpha = alpha)
            drawPath(shapes.trunkMarks, colors.shade, alpha = alpha, style = Stroke(2.5f, cap = StrokeCap.Round))
        }
    }
    row(shapes.nearTrees, NEAR_TILE, speed = 0.6f, color = colors.shade)
}

private fun DrawScope.drawBranch(path: Path) {
    drawPath(path, BARK_EDGE, style = Stroke(13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, BARK, style = Stroke(10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    translate(0f, -2.5f) { drawPath(path, BARK_LIGHT, style = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = BARK_MARKS)) }
}

private fun DrawScope.drawFallingLeaves(koalaX: Float, sceneHeight: Float, time: Float, color: Color, shapes: KoalaShapes) {
    repeat(FALLING_LEAVES) { index ->
        val fallen = (time * 0.11f + index * 0.27f).mod(1f)
        withTransform({
            translate(koalaX - 78f + index * 46f + sin(time * 1.3f + index) * 14f, fallen * (sceneHeight + 20f) - 10f)
            rotate(sin(time * 1.7f + index) * 50f, Offset.Zero)
        }) { drawPath(shapes.fallingLeaf, color, alpha = 0.75f) }
    }
}

private fun DrawScope.drawKoala(shapes: KoalaShapes, mood: KoalaMood, time: Float, stride: Float) {
    val asleep = mood == KoalaMood.ASLEEP
    fun leg(x: Float, phase: Float, fur: Color) = withTransform({
        translate(x, -15f)
        rotate(sin(stride + phase) * 24f, Offset.Zero)
    }) {
        drawLimb(Offset(0f, -3f), Offset(0f, 12f), fur)
        drawPath(shapes.claws, OUTLINE, style = Stroke(1.3f, cap = StrokeCap.Round))
    }
    if (!asleep) {
        leg(x = -8f, phase = 3f, fur = FUR_SHADE)
        leg(x = 17f, phase = 0f, fur = FUR_SHADE)
    }
    drawOval(FUR, topLeft = Offset(-26f, -39f), size = Size(48f, 32f))
    drawPath(shapes.belly, LIGHT_FUR)
    drawOval(OUTLINE, topLeft = Offset(-26f, -39f), size = Size(48f, 32f), style = Stroke(1.5f))
    drawPath(shapes.tail, LIGHT_FUR, style = Stroke(4f, cap = StrokeCap.Round))
    if (asleep) {
        drawLimb(Offset(-12f, -14f), Offset(-12f, 8f), FUR)
        drawLimb(Offset(8f, -14f), Offset(8f, 7f), FUR)
        withTransform({
            translate(-1f, 9f)
            rotate(10f, HEAD_TURN)
        }) { drawHead(shapes, mood, time) }
    } else {
        leg(x = -15f, phase = 0f, fur = FUR)
        leg(x = 11f, phase = 3f, fur = FUR)
        rotate(sin(time * 1.5f) * 4f, HEAD_TURN) { drawHead(shapes, mood, time) }
    }
}

private fun DrawScope.drawLimb(from: Offset, to: Offset, fur: Color) {
    drawLine(OUTLINE, from, to, 12f, StrokeCap.Round)
    drawLine(fur, from, to, 9.4f, StrokeCap.Round)
}

private fun DrawScope.drawHead(shapes: KoalaShapes, mood: KoalaMood, time: Float) {
    for (x in EARS_X) translate(x, 0f) {
        drawPath(shapes.ear, FUR)
        drawPath(shapes.ear, OUTLINE, style = Stroke(1.5f, join = StrokeJoin.Round))
        drawCircle(INNER_EAR, radius = 5.4f, center = Offset(0f, -54.5f))
    }
    drawPath(shapes.head, FUR)
    drawPath(shapes.chin, LIGHT_FUR)
    drawPath(shapes.head, OUTLINE, style = Stroke(1.5f))
    val open = when {
        mood == KoalaMood.ASLEEP                    -> 0.15f
        time.mod(BLINK_EVERY) > BLINK_EVERY - 0.14f -> 0.1f
        else                                        -> 1f
    }
    for (x in EYES_X) withTransform({
        translate(x, -41f)
        scale(1f, open, Offset.Zero)
    }) {
        drawCircle(EYE, radius = 2.7f, center = Offset.Zero)
        drawCircle(Color.White, radius = 0.9f, center = Offset(-0.8f, -0.9f))
    }
    if (mood == KoalaMood.LOW) drawPath(shapes.sadBrows, OUTLINE, style = Stroke(1.7f, cap = StrokeCap.Round))
    for (x in CHEEKS_X) drawOval(CHEEK, topLeft = Offset(x - 2.8f, -37.4f), size = Size(5.6f, 3.8f), alpha = 0.6f)
    drawOval(NOSE, topLeft = Offset(20.6f, -44.5f), size = Size(8.8f, 12f))
    drawOval(NOSE_SHINE, topLeft = Offset(22.3f, -42.9f), size = Size(2.6f, 3.8f))
    val mouth = when (mood) {
        KoalaMood.LOW  -> shapes.sadMouth
        KoalaMood.HIGH -> shapes.openMouth
        else           -> shapes.smile
    }
    translate(25f, -32f) { drawPath(mouth, NOSE, style = Stroke(1.4f, cap = StrokeCap.Round)) }
    // All is well: time for a eucalyptus leaf
    if (mood == KoalaMood.IN_RANGE) translate(29f, -29.5f) {
        drawPath(shapes.snack, SNACK)
        drawPath(shapes.snack, SNACK_EDGE, style = Stroke(1f))
        drawPath(shapes.snackVein, SNACK_EDGE, style = Stroke(0.8f, cap = StrokeCap.Round))
    }
}

/** A soft line through the heights from step [start] to step [end]. */
private fun SceneLayout.smoothPath(heights: List<Float>, start: Int, end: Int): Path = Path().apply {
    moveTo(stepX(start.toFloat()), heights[start])
    for (i in start + 1 until end) {
        quadraticTo(stepX(i.toFloat()), heights[i], stepX(i + 0.5f), (heights[i] + heights[i + 1]) / 2)
    }
    lineTo(stepX(end.toFloat()), heights[end])
}

private fun SceneLayout.stepAt(x: Float): Float = ((x - LINE_START) / stepWidth).coerceIn(0f, KOALA_CURVE_STEPS.toFloat())

private fun SceneLayout.heightAt(heights: List<Float>, x: Float): Float {
    val step = stepAt(x)
    val index = step.toInt().coerceAtMost(heights.lastIndex - 1)
    return heights[index] + (heights[index + 1] - heights[index]) * (step - index)
}

/** The shapes of the drawing. The koala stands with its feet at 0, 0 and looks to the right. */
private class KoalaShapes {

    // Trees grow up from 0. Each row is one tile that can be repeated
    val farTrees = trees(FAR_TILE, halfWidth = 34f, heights = floatArrayOf(118f, 144f, 106f, 134f, 98f, 126f))
    val nearTrees = trees(NEAR_TILE, halfWidth = 36f, heights = floatArrayOf(66f, 92f, 54f, 82f))
    val trunk = path("M-13 -5L-10 140Q-11 205 -19 245H19Q11 205 10 140L13 -5Z")
    val trunkMarks = path("M-4 40v26M4 96v34M-3 160v22")

    val twigUp = path("M0 0Q1 -6 5 -10")
    val leavesUp = path("M5 -10Q3 -19 9 -24Q13 -16 5 -10ZM3 -6Q-6 -8 -8 -15Q0 -15 3 -6ZM5 -9Q14 -12 18 -7Q11 -3 5 -9Z")
    val twigDown = path("M0 0Q-1 7 3 12")
    val leavesDown = path("M3 12Q0 21 5 28Q11 20 3 12ZM1 7Q-8 9 -10 17Q-1 17 1 7ZM2 10Q11 11 14 19Q5 20 2 10Z")
    val fallingLeaf = path("M-5 0Q0 -5 6 0Q0 5 -5 0Z")
    val snore = path("M0 0H8L0 9H8")

    val belly = path("M-23 -15.5C-14 -7 10 -7 19 -16C10 -13 -12 -12 -23 -15.5Z")
    val tail = path("M-25 -26c-3 2 -3 6 -1 8")
    val claws = path("M1 16.5v-2.5M4 15.5v-2.3")
    val ear = path("M0 -64c4 -1 6 1 7 3c3 1 4 4 3 6c1 4 -1 7 -4 8c-3 3 -9 3 -12 0c-3 -1 -5 -4 -4 -8c-1 -3 1 -6 3 -6c1 -3 4 -4 7 -3z")
    val head = path("M25 -57C36 -57 42 -50 42 -41C42 -32 35 -26.5 25 -26.5C15 -26.5 8 -32 8 -41C8 -50 14 -57 25 -57Z")
    val chin = path("M25 -33C31 -33 36 -34 38 -31.5C35 -28 30 -27.3 25 -27.3C20 -27.3 15 -28 12 -31.5C14 -34 19 -33 25 -33Z")
    val sadBrows = path("M12.5 -45.5L17.5 -47.5M37.5 -45.5L32.5 -47.5")
    val sadMouth = path("M-3 3Q0 0 3 3")
    val openMouth = path("M-1.8 2a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0")
    val smile = path("M-4 0.5Q0 4 4 0.5")
    val snack = path("M0 0Q8 -3 15 3Q7 7 0 0Z")
    val snackVein = path("M1 0.3Q7 0.5 12 2.6")

    private fun path(data: String): Path = PathParser().parsePathString(data).toPath()

    /** Firs side by side. The first one is drawn again after the last, because its left half is outside the tile. */
    private fun trees(tileWidth: Float, halfWidth: Float, heights: FloatArray): Path = Path().apply {
        for (index in 0..heights.size) {
            val x = index * tileWidth / heights.size
            val height = heights[index % heights.size]
            moveTo(x - halfWidth, 0f)
            for ((width, part) in FIR_EDGE) lineTo(x - halfWidth * width, -height * part)
            for ((width, part) in FIR_EDGE.asReversed()) lineTo(x + halfWidth * width, -height * part)
            lineTo(x + halfWidth, 0f)
            close()
        }
    }
}

/** Shape of the scene on the card, width by height. */
internal const val SCENE_RATIO = 1.5f

/** Height of the scene on the card. The trees are drawn for it. */
private const val CARD_HEIGHT = 240f

private const val MIN_MGDL = 40f
private const val MAX_MGDL = 340f

/** Side of the square around the standing koala, and where its feet are in it. */
private const val PORTRAIT_SIZE = 86f
private val PORTRAIT_FEET = Offset(31f, 70f)

private const val LINE_START = -10f
/** From the feet of the koala to the right edge. */
private const val KOALA_ROOM = 92f
private const val KOALA_SCALE = 1.22f
/** A sudden jump of BG must not tip the koala over. */
private const val MAX_SLOPE = 30f
private const val STRIDE_SPEED = 5.5f
private const val WALK_SPEED = 26f

private const val TWIG_GAP = 41f
private const val FALLING_LEAVES = 4
private const val FAR_TILE = 360f
private const val NEAR_TILE = 240f
private const val TRUNK_GAP = 150f
private const val TRUNK_WIDTH = 40f
private const val NUMBERS_END = 215f

/** The left edge of a fir from the ground up: half width and height, as parts of the whole. */
private val FIR_EDGE = listOf(0.55f to 0.42f, 0.8f to 0.42f, 0.32f to 0.72f, 0.5f to 0.72f, 0f to 1f)

private const val BLINK_EVERY = 3.4f
private const val MOVE_MILLIS = 1500
private const val FRAME_MILLIS = 25L
private const val MAX_FRAME_MILLIS = 100L
private const val DEGREES = 180f / PI.toFloat()

private val HEAD_TURN = Offset(18f, -30f)
private val EARS_X = floatArrayOf(8f, 42f)
private val EYES_X = floatArrayOf(16f, 34f)
private val CHEEKS_X = floatArrayOf(13.5f, 36.5f)

// The colors of the koala and its branch
private val FUR = Color(0xFFA3ABA4)
private val FUR_SHADE = Color(0xFF858D87)
private val LIGHT_FUR = Color(0xFFF1EFE6)
private val OUTLINE = Color(0xFF535B55)
private val INNER_EAR = Color(0xFFF3DFD6)
private val EYE = Color(0xFF23211D)
private val CHEEK = Color(0xFFE8A493)
private val NOSE = Color(0xFF2B2A27)
private val NOSE_SHINE = Color(0xFF6F706A)
private val SNACK = Color(0xFF6D8040)
private val SNACK_EDGE = Color(0xFF3F4D24)
private val BARK = Color(0xFF7A5638)
private val BARK_EDGE = Color(0xFF4A3220)
private val BARK_LIGHT = Color(0xFFA67C55)
private val BARK_MARKS = PathEffect.dashPathEffect(floatArrayOf(16f, 11f, 7f, 14f))
