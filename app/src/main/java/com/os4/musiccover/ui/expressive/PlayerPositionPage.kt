package com.os4.musiccover.ui.expressive

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.os4.musiccover.R
import com.os4.musiccover.PlayerPlacement
import kotlin.math.*

@Composable
internal fun PositionLinks(cardGap: Int, pillGap: Int, openCard: () -> Unit, openPill: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stack = maxWidth < 280.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale
        if (stack) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                PositionLink(false, cardGap, Modifier.fillMaxWidth(), openCard)
                PositionLink(true, pillGap, Modifier.fillMaxWidth(), openPill)
            }
        } else {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                PositionLink(false, cardGap, Modifier.weight(1f).fillMaxHeight(), openCard)
                PositionLink(true, pillGap, Modifier.weight(1f).fillMaxHeight(), openPill)
            }
        }
    }
}

@Composable
private fun PositionLink(pill: Boolean, gap: Int, modifier: Modifier, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = if (pill) colors.tertiary else colors.primary
    val onInk = if (pill) colors.onTertiary else colors.onPrimary
    Surface(onClick = open, modifier = modifier, shape = RoundedCornerShape(6.dp),
        color = if (pill) colors.tertiaryContainer.copy(alpha = .55f) else colors.secondaryContainer.copy(alpha = .65f)) {
        Column(Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Canvas(Modifier.size(52.dp, 30.dp)) {
                    val u = size.width / 52f
                    val h = if (pill) 18*u else 30*u
                    val mid = size.height/2
                    val start = if (pill) 17*u else 6*u
                    val r = if (pill) h/2 else 8*u
                    drawRoundRect(ink, Offset(0f,mid-h/2), Size(size.width,h), CornerRadius(r))
                    if (pill) {
                        drawCircle(onInk,5.5f*u,Offset(9*u,mid))
                        drawCircle(ink,1.8f*u,Offset(9*u,mid))
                    }
                    fun bar(y: Float, length: Float, opacity: Float) = drawLine(onInk.copy(alpha = opacity),
                        Offset(start,y*u), Offset(start+length*u,y*u), 2*u, StrokeCap.Round)
                    bar(if (pill) 13f else 9f, if (pill) 16f else 20f, 1f)
                    bar(if (pill) 17f else 14f, if (pill) 10f else 13f, .65f)
                    if (!pill) {
                        bar(23f,39f,.45f)
                        bar(23f,14f,1f)
                        drawCircle(onInk,2.2f*u,Offset(20*u,23*u))
                    }
                    val play = Offset((if (pill) 43 else 40)*u,(if (pill) 15 else 12)*u)
                    drawCircle(onInk,5.6f*u,play)
                    drawPath(Path().apply {
                        moveTo(play.x-1.5f*u,play.y-2.6f*u)
                        lineTo(play.x+2.7f*u,play.y)
                        lineTo(play.x-1.5f*u,play.y+2.6f*u)
                        close()
                    },ink)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            Text(str(if (pill) R.string.music_pill_position else R.string.music_player_position),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
            Text(if (gap < 0) str(R.string.music_position_auto) else str(R.string.music_position_margin,gap),
                style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun PlayerPositionPage(options: LockOptions, pill: Boolean, edit: (Int) -> Unit, back: () -> Unit,
                                check: Int, failed: Boolean, retry: () -> Unit) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val c = MaterialTheme.colorScheme
    val screen = remember(config) {
        context.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds
    }
    val sample = remember(screen) {
        val w = min(screen.width(), screen.height())
        val h = max(screen.width(), screen.height())
        val dp = min(context.resources.displayMetrics.density, h / 850f)
        val base = (h * .26f).roundToInt()
        val sensor = (h * .69f).roundToInt()
        val card = (176 * dp).roundToInt()
        val end = sensor + (76 * dp).roundToInt()
        PlayerPlacement().apply {
            measure(w, h, dp, base, card, base, sensor, end, h - (104 * dp).roundToInt(),
                (24 * dp).roundToInt(), sensor - card - (10 * dp).roundToInt(), true)
            if (belowTarget() >= sensorBottom) automatic = (belowTarget() + last) / 2
            shortcutTop = h - (89 * dp).roundToInt()
            notifyTop = shortcutTop
        }
    }
    val uiDensity = androidx.compose.ui.platform.LocalDensity.current
    val manualInset = WindowInsets.tappableElement.union(WindowInsets.displayCutout).getBottom(uiDensity)
    val gestureInset = WindowInsets.navigationBars.union(WindowInsets.mandatorySystemGestures).getBottom(uiDensity)
    val samplePill = remember(sample, manualInset) {
        with(sample) {
            PlayerPlacement().also {
                it.measurePill(width, height, density, sensorTop, sensorBottom, manualInset,
                    first + card + ceil(10*density).toInt(),
                    height - max((89*density).roundToInt(), manualInset + (60*density).roundToInt()))
            }
        }
    }
    var actual by remember(screen) { mutableStateOf<PlayerPlacement?>(null) }
    var actualPill by remember(screen) { mutableStateOf<PlayerPlacement?>(null) }
    LaunchedEffect(check, screen) {
        val report = requestSystemUi(context, placementOnly = true).split(';', limit = 2)
        fun parse(raw: String) = PlayerPlacement.decode(raw)?.takeIf {
            it.width == screen.width() && it.height == screen.height()
        }
        actual = parse(report.first())
        actualPill = report.getOrNull(1)?.let(::parse)
    }
    val measured = actual != null && actualPill != null
    val player = if (measured) actual!! else sample
    val capsule = if (measured) actualPill!! else samplePill
    val p = if (pill) capsule else player
    val gap = if (pill) options.pillGap else options.playerGap
    var drag by remember(p, gap) { mutableStateOf<Int?>(null) }
    val preference = drag ?: gap
    val cardGap = if (pill) options.playerGap else preference
    val pillGap = if (pill) preference else options.pillGap
    val cardY = player.top(cardGap)
    val noNotifications = measured && player.notifyTop < 0
    val pillY = player.previewPillTop(capsule, pillGap, pill)
    val pillFirst = if (drag != null) pill else options.pillFirst && pillGap >= 0
    val positions = remember(player, capsule, cardY, pillY, cardGap, pillFirst) {
        PlayerPlacement.Arrangement().apply {
            resolve(player, cardY, pillY, cardGap >= 0 && player.above(), pillFirst)
        }
    }
    val y = if (pill) positions.pill else positions.player
    val split = pill && p.below() // Older SystemUI reports had two separate ranges.
    val lower = split && y >= p.belowFirst
    val upperTarget = if (split) p.last else p.aboveTarget()
    val lowerTarget = if (split) p.belowFirst else p.last
    val automatic = preference < 0
    val adjustable = p.above() || p.below()
    val from = if (lower) p.belowFirst else p.first
    val to = if (lower) p.belowLast else p.last
    val minDp = p.margin(to)
    val maxDp = p.margin(from)
    val shown = p.margin(p.top(preference))
    val atUpper = shown >= p.margin(upperTarget)
    val title = str(R.string.music_position_bottom)
    val commit by rememberUpdatedState { drag?.let(edit); drag = null }

    Scaffold(containerColor = c.surface, topBar = {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.music_back)) }
            Text(str(if (pill) R.string.music_pill_position else R.string.music_player_position),
                Modifier.weight(1f).padding(horizontal = 8.dp)
                .semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (failed) TextButton(onClick = retry) { Text(str(R.string.music_retry)) }
        }
    }) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val previewHeight = (maxHeight - 290.dp).coerceIn(306.dp, 550.dp)
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                PositionPreview(player, capsule, pill, positions, drag != null, measured, previewHeight,
                    { drag = it }, { commit() }, { drag = null })
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    @Composable fun option(label: Int, selected: Boolean, enabled: Boolean, value: Int) {
                        Row(Modifier.weight(1f).heightIn(min = 52.dp)
                            .clip(if (selected) CircleShape else RoundedCornerShape(16.dp))
                            .background(if (selected) c.primary else c.surfaceContainerHigh)
                            .selectable(selected, enabled = enabled, role = Role.RadioButton) { edit(value) }
                            .padding(horizontal = 4.dp), horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically) {
                            if (selected) Icon(Icons.Rounded.Check, null, Modifier.padding(end = 4.dp).size(18.dp), tint = c.onPrimary)
                            Text(str(label), color = when {
                                selected -> c.onPrimary
                                enabled -> c.onSurface
                                else -> c.onSurface.copy(alpha = .38f)
                            }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                    option(R.string.music_position_auto, automatic, true, -1)
                    option(when {
                        p.sensorTop == 0 -> R.string.music_position_custom
                        upperTarget + p.card > p.sensorTop -> R.string.music_position_high
                        else -> R.string.music_position_above
                    }, !automatic && p.above() && (if (split) !lower else atUpper),
                        p.above(), p.margin(upperTarget))
                    if (p.sensorTop > 0) option(
                        if (lowerTarget < p.sensorBottom) R.string.music_position_low else R.string.music_position_below,
                        !automatic && (if (split) lower else !atUpper && shown <= p.margin(lowerTarget)),
                        adjustable, p.margin(lowerTarget))
                }
                Spacer(Modifier.height(12.dp))
                Surface(shape = RoundedCornerShape(26.dp), color = c.surfaceContainer) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(title, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold)
                            Surface(shape = CircleShape, color = c.primaryContainer) {
                                Text("$shown dp", Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                                    color = c.onPrimaryContainer, style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                        val canSlide = adjustable && maxDp > minDp
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            @Composable fun step(delta: Int) {
                                val next = if (delta > 0) max(shown + delta,minDp) else min(shown + delta,maxDp)
                                FilledTonalIconButton(onClick = { edit(next) },
                                    enabled = canSlide && drag == null && next in minDp..maxDp) {
                                    val up = delta > 0
                                    Icon(if (up) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                        when {
                                            abs(next-shown) > 1 -> str(R.string.music_position_margin,next)
                                            up -> str(R.string.music_position_up)
                                            else -> str(R.string.music_position_down)
                                        })
                                }
                            }
                            step(-1)
                            Slider(value = if (canSlide) shown.coerceIn(minDp,maxDp).toFloat() else 0f,
                                onValueChange = { drag = it.roundToInt() },
                                valueRange = if (canSlide) minDp.toFloat()..maxDp.toFloat() else 0f..1f,
                                enabled = canSlide, onValueChangeFinished = { commit() },
                                modifier = Modifier.weight(1f).semantics { contentDescription = title })
                            step(1)
                        }
                    val effective = p.margin(y)
                    if (effective != shown) {
                        Text(str(R.string.music_position_effective, effective), style = MaterialTheme.typography.labelLarge,
                            color = c.primary)
                    }
                    Text(str(when {
                            !adjustable -> R.string.music_position_none
                            pill && measured && !automatic && shown != preference -> R.string.music_pill_limited
                            positions.pill > pillY -> R.string.music_pill_shifted_down
                            positions.pill != pillY -> R.string.music_position_raised
                            positions.player != cardY -> R.string.music_position_pushed
                            pill && y < p.sensorBottom && y + p.card > p.sensorTop -> R.string.music_pill_overlap
                            pill && !automatic && y + p.card > p.height - gestureInset -> R.string.music_pill_gesture
                            pill -> R.string.music_pill_drag
                            y < p.sensorBottom && y + p.card > p.sensorTop -> R.string.music_position_overlap
                            positions.raised >= 0 -> R.string.music_position_raised
                            p.sensorTop == 0 -> R.string.music_position_no_sensor
                            else -> R.string.music_position_drag
                        }), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                    }
                }
                if (pill && noNotifications) Text(str(R.string.music_position_simulated),
                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                if (!measured) Text(str(R.string.music_position_sample), Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PositionPreview(player: PlayerPlacement, capsule: PlayerPlacement, pill: Boolean,
                            positions: PlayerPlacement.Arrangement, dragging: Boolean, measured: Boolean, height: Dp,
                            onDrag: (Int) -> Unit, onEnd: () -> Unit, onCancel: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val p = if (pill) capsule else player
    val top = if (pill) positions.pill else positions.player
    val motion = spring<Float>(1f, if (dragging) 1600f else 450f)
    val cardY by animateFloatAsState(positions.player.toFloat(), motion, label = "player top")
    val pillY by animateFloatAsState(positions.pill.toFloat(), motion, label = "pill top")
    val artEnd by animateFloatAsState(positions.artBottom.toFloat(), motion, label = "art bottom")
    val displayed = if (pill) pillY else cardY
    val current by rememberUpdatedState(top)
    val enabled = p.above() || p.below()
    BoxWithConstraints(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(34.dp))
        .background(c.surfaceContainerLow)) {
        val ratio = p.width.toFloat() / p.height
        val h = minOf(maxHeight - 30.dp, (maxWidth - 150.dp).coerceAtLeast(80.dp) / ratio)
        val w = h * ratio
        val left = (maxWidth - w) / 2
        val start = (maxHeight - h) / 2
        val center = start + h * ((displayed + p.card / 2f) / p.height)
        val fp = start + h * ((p.sensorTop + p.sensorBottom) * .5f / p.height)
        val badge = str(if (measured) R.string.music_position_device else R.string.music_position_estimate)
        Canvas(Modifier.matchParentSize()) {
            val step = 16.dp.toPx()
            for (i in 1..(size.width / step).toInt()) for (j in 1..(size.height / step).toInt())
                drawCircle(c.primary.copy(alpha = .12f), .85.dp.toPx(), Offset(i*step,j*step))
            val edge = left.toPx()
            drawLine(c.primary,Offset(size.width-edge,center.toPx()),Offset(size.width-26.dp.toPx(),center.toPx()),1.5.dp.toPx())
            if (p.sensorTop > 0) drawLine(c.secondary,Offset(27.dp.toPx(),fp.toPx()),Offset(edge,fp.toPx()),1.dp.toPx())
        }
        Surface(Modifier.padding(start = 10.dp, top = 14.dp).widthIn(max = left - 12.dp),
            shape = RoundedCornerShape(16.dp), color = c.secondaryContainer) {
            Text(badge, Modifier.padding(horizontal = 9.dp, vertical = 5.dp), color = c.onSecondaryContainer,
                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        if (p.sensorTop > 0) Text(str(R.string.music_position_sensor),
            Modifier.offset(y = fp - 24.dp).width(left), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            color = c.secondary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        val cardLabel = str(if (pill) R.string.music_position_pill else R.string.music_position_card)
        Box(Modifier.align(Alignment.Center).size(w,h).clip(RoundedCornerShape(w * .14f))
            .border(3.dp,Color(0xff282538),RoundedCornerShape(w * .14f))) {
            PlayerIllustration(player, cardY, !pill && dragging, artEnd, positions.raised)
            if (p.sensorTop > 0) {
                val sensorSize = h * ((p.sensorBottom-p.sensorTop).toFloat()/p.height)
                Box(Modifier.align(Alignment.TopCenter).offset(y = fp-start-sensorSize/2)
                    .size(sensorSize).background(Color(0xffffdcca), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Fingerprint, str(R.string.music_position_sensor),
                        Modifier.fillMaxSize(.72f), tint = Color(0xff422038))
                }
            }
            if (positions.pill >= 0) PillIllustration(capsule, pillY, pill && dragging)
            // The gesture handle remains above content at the lowest manual position.
            Canvas(Modifier.fillMaxSize()) {
                val unit = size.width / 400f
                drawRoundRect(Color.White, Offset(size.width*.39f, size.height-13*unit),
                    Size(size.width*.22f, 4*unit), CornerRadius(2*unit))
            }
        }
        Box(Modifier.align(Alignment.TopEnd).offset(x = (-10).dp,y = center-20.dp)
            .size(40.dp).background(c.primary,CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.UnfoldMore, cardLabel, tint = c.onPrimary)
        }
        if (enabled) Box(Modifier.matchParentSize().pointerInput(p,h) {
            val factor = p.height / h.toPx()
            var origin = 0f
            detectVerticalDragGestures(onDragStart = { origin = current.toFloat() },
                onDragEnd = onEnd, onDragCancel = onCancel) { change, delta ->
                change.consume()
                origin = (origin + factor * delta).coerceIn(
                    (if (p.above()) p.first else p.belowFirst).toFloat(),
                    (if (p.below()) p.belowLast else p.last).toFloat())
                onDrag(p.margin(p.top(p.margin(origin.roundToInt()))))
            }
        })
    }
}

@Composable
private fun PillIllustration(p: PlayerPlacement, top: Float, dragging: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        val scale = size.height / p.height
        val h = p.card * scale
        val w = min(size.width * .72f, h * 3.6f)
        val x = (size.width - w) / 2
        val y = top * scale
        val ink = Color(0xff39234a)
        val peach = Color(0xffffbc9c)
        val at = Offset(x,y)
        val box = Size(w,h)
        drawRoundRect(peach, at, box, CornerRadius(h/2))
        drawRoundRect(Color.White, at, box, CornerRadius(h/2), style = Stroke(h * if (dragging) .085f else .035f))
        val disc = Offset(x+.51f*h,y+h/2)
        drawCircle(ink,h*.355f,disc)
        drawCircle(peach,h*.12f,disc)
        drawRoundRect(ink, Offset(x+h,y+h*.30f), Size(w-2.05f*h,h*.14f), CornerRadius(h*.07f))
        drawRoundRect(ink.copy(.62f), Offset(x+h,y+h*.56f), Size((w-2.05f*h)*.68f,h*.11f), CornerRadius(h*.06f))
        val play = Offset(x+w-.51f*h,y+h/2)
        drawCircle(ink,h*.34f,play)
        for (dx in listOf(-.09f,.09f)) drawLine(peach, play+Offset(dx*h,-.12f*h),
            play+Offset(dx*h,.12f*h),.075f*h,StrokeCap.Round)
    }
}

@Composable
private fun PlayerIllustration(p: PlayerPlacement, y: Float, dragging: Boolean, artEnd: Float, raised: Int) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val unit = w / 400f
        val lavender = Color(0xffe3d6ff)
        val violet = Color(0xffad94ff)
        val peach = Color(0xffffae86)
        val ink = Color(0xff221d39)
        drawRect(Brush.linearGradient(listOf(Color(0xff44356a), Color(0xff211e39), Color(0xff46365c))))
        drawCircle(Color(0xff171224), 6*unit, Offset(w/2, 19*unit))
        fun capsule(x: Float, dy: Float, width: Float, height: Float, color: Color) {
            drawRoundRect(color,Offset(x,dy),Size(width,height),CornerRadius(height/2))
        }
        val text = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = lavender.toArgb()
            textSize = min(65*unit, h*.093f)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        }
        drawContext.canvas.nativeCanvas.drawText("10:08",w*.085f,h*.151f,text)
        capsule(w*.09f,h*.173f,w*.22f,6*unit,lavender.copy(alpha=.75f))
        capsule(w*.335f,h*.173f,w*.09f,6*unit,lavender.copy(alpha=.55f))
        val a = max(h*.20f,p.artTop*h/p.height)
        val row = if (raised >= 0) raised else p.shortcutTop
        val b = artEnd * h / p.height
        if (row >= 0) {
            val rh = 60 * p.density * h / p.height
            val cy = row * h / p.height + rh / 2
            if (p.shortcutTop >= 0) for (side in listOf(.12f, .88f)) {
                drawCircle(lavender, rh*.39f, Offset(w*side,cy))
                drawCircle(ink,rh*.12f,Offset(w*side,cy))
            }
        }
        val edge = min(w*.78f,b-a)
        if (edge > unit*12) {
            val at = Offset(w*.5f,(a+b)/2)
            val r = edge*.49f
            // A small album illustration scales with the available cover band.
            drawCircle(Brush.radialGradient(listOf(violet.copy(.42f),Color.Transparent),at,r*1.35f),r*1.35f,at)
            for (i in 0..11) rotate(30f*i+8f,at) {
                drawOval(if (i%2==0) violet else Color(0xffc9afff),
                    Offset(at.x-r*.24f,at.y-r),Size(r*.48f,r*1.13f))
            }
            drawCircle(ink,r*.63f,at)
            for (i in 0..3) drawCircle(lavender.copy(.23f),r*(.39f+i*.055f),at,style=Stroke(r*.009f))
            drawCircle(peach,r*.31f,at)
            drawCircle(ink,r*.068f,at)
            rotate(-18f,at) {
                drawRoundRect(peach, Offset(at.x+r*.60f,at.y-r*.64f),Size(r*.095f,r*.95f),CornerRadius(r*.06f))
                drawCircle(peach,r*.13f,Offset(at.x+r*.62f,at.y+r*.29f))
            }
        }
        val top = y*h/p.height
        val ch = p.card*h/p.height
        val card = Size(w*.91f,ch)
        val corner = CornerRadius(min(w*.09f,ch*.22f))
        val start = Offset(w*.045f,top)
        drawRoundRect(Color(0xff624d8e),start,card,corner)
        drawRoundRect(if(dragging) Color.White else lavender,start,card,corner,
            style = Stroke(if(dragging) 5*unit else 2.6f*unit))
        capsule(w*.43f,top+ch*.084f,w*.14f,4*unit,lavender.copy(.8f))
        drawCircle(peach, min(w*.026f,ch*.07f), Offset(w*.138f,top+ch*.23f))
        capsule(w*.124f,top+ch*.395f,w*.415f,ch*.072f,Color.White)
        capsule(w*.124f,top+ch*.535f,w*.265f,ch*.049f,lavender.copy(.8f))
        val play = Offset(w*.786f,top+ch*.447f)
        val button = min(w*.092f,ch*.205f)
        drawCircle(lavender,button,play)
        for (dx in listOf(-.18f,.18f))
            capsule(play.x+button*(dx-.075f),play.y-.36f*button,button*.16f,button*.72f,ink)
        val track = top+ch*.795f
        capsule(.13f*w,track-unit*2,.74f*w,unit*4,lavender.copy(.42f))
        val wave = Path().apply {
            moveTo(.13f*w,track)
            for (i in 1..80) lineTo(w*(.13f+.34f*i/80),track+sin(i*PI/10).toFloat()*ch*.024f)
        }
        drawPath(wave,Color.White,style = Stroke(3*unit,cap=StrokeCap.Round))
        capsule(w*.47f,track-ch*.064f,5*unit,ch*.128f,Color.White)
    }
}
