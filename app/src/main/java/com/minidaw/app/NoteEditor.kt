package com.minidaw.app

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.changedToUp
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val LOW = 24      // C1
private const val HIGH = 96     // C7
private val ROW_PX = 13.dp
private val BEAT_W = 44.dp
private val black = setOf(1, 3, 6, 8, 10)
private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

/** Пиано-ролл: тап по пустому — добавить ноту; потянуть ноту — переместить; потянуть её правый край — изменить длину; долгое нажатие — удалить. Без предварительного тапа. */
@Composable
fun PianoRoll(ui: UiState, t: TrackUi, s: Int, readOnly: Boolean, modifier: Modifier = Modifier) {
    val clip = t.clips[s]; val len = max(0.25f, clip.lenBeats)
    val notes = remember(t.id, s, clip.info[1], clip.code) { mutableStateListOf<FloatArray>().also { l ->
        val buf = FloatArray(512 * 4); val n = Native.getNotes(t.id, s, buf); for (i in 0 until n) l.add(floatArrayOf(buf[i * 4], buf[i * 4 + 1], buf[i * 4 + 2], buf[i * 4 + 3])) } }
    val dens = LocalDensity.current; val rowPx = with(dens) { ROW_PX.toPx() }; val beatPx = with(dens) { BEAT_W.toPx() }
    var sel by remember(t.id, s) { mutableIntStateOf(-1) }
    var gridIdx by remember { mutableIntStateOf(2) }; val gridSteps = floatArrayOf(1f, 0.5f, 0.25f, 0.125f); val grid = gridSteps[gridIdx]
    var saved by remember(t.id, s, clip.info[1], clip.code) { mutableStateOf(listOf<FloatArray>()) }
    var lastLen by remember { mutableFloatStateOf(0.5f) }
    val mask = remember(ui.keyScale, ui.keyRoot) { Native.theoryScaleMask(ui.keyScale, ui.keyRoot) }
    fun inKey(p: Int): Boolean = ((mask shr (((p % 12) + 12) % 12)) and 1) == 1
    fun snapPitch(p: Int): Int {
        val q = p.coerceIn(LOW, HIGH - 1); if (!ui.scaleLock) return q
        var d = 0; while (d < 7) { if (inKey(q + d) && q + d < HIGH) return q + d; if (inKey(q - d) && q - d >= LOW) return q - d; d++ }
        return q
    }
    fun push(list: List<FloatArray>) { val f = FloatArray(list.size * 4); list.forEachIndexed { i, n -> for (k in 0..3) f[i * 4 + k] = n[k] }; Native.setClipNotes(t.id, s, f, list.size, len) }
    fun commit() {
        if (readOnly) return
        val after = notes.map { it.copyOf() }; val before = saved
        push(after)
        if (before.map { it.toList() } != after.map { it.toList() }) ui.hist.record("c:${t.id}:$s:notes", "${t.name} ${s + 1}: Notes",
            { push(before); notes.clear(); notes.addAll(before.map { it.copyOf() }); sel = -1 }, { push(after); notes.clear(); notes.addAll(after.map { it.copyOf() }); sel = -1 })
        saved = after
    }
    LaunchedEffect(t.id, s, clip.info[1], clip.code) { if (saved.isEmpty()) saved = notes.map { it.copyOf() } }
    fun hit(x: Float, y: Float): Int {
        val b = x / beatPx; val p = HIGH - 1 - floor(y / rowPx).toInt(); val tol = 6f / beatPx
        return notes.indices.lastOrNull { val n = notes[it]; n[2].toInt() == p && b >= n[0] - tol * 0.3f && b <= n[0] + n[1] + tol } ?: -1
    }
    val vs = rememberScrollState(((HIGH - 72) * with(dens) { ROW_PX.toPx() }).toInt())
    Column(modifier.background(Pal.bg)) {
    Row(Modifier.fillMaxWidth().height(24.dp).padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("Key", fontSize = 10.sp, color = Pal.dim)
        Chooser(NOTE_NAMES.toList(), ui.keyRoot, { ui.keyRoot = it }, Modifier.width(52.dp))
        Chooser(ui.scaleNames, ui.keyScale, { ui.keyScale = it }, Modifier.width(150.dp))
        Btn("LOCK", ui.scaleLock, Modifier.width(44.dp).height(22.dp), Pal.green) { ui.scaleLock = !ui.scaleLock }
        Text("Grid", fontSize = 10.sp, color = Pal.dim)
        Chooser(listOf("1/4", "1/8", "1/16", "1/32"), gridIdx, { gridIdx = it }, Modifier.width(54.dp))
        if (!readOnly && sel in notes.indices) {
            Btn("Del", false, Modifier.width(34.dp).height(22.dp), Pal.red) { notes.removeAt(sel); sel = -1; commit() }
            Btn("Dup", false, Modifier.width(34.dp).height(22.dp), Pal.green) { val n = notes[sel]; val st = (n[0] + n[1]).coerceAtMost(len - 0.25f); if (notes.size < 512) { notes.add(floatArrayOf(st, min(n[1], len - st), n[2], n[3])); sel = notes.size - 1; commit() } }
            Btn("V−", false, Modifier.width(30.dp).height(22.dp)) { val n = notes[sel]; notes[sel] = floatArrayOf(n[0], n[1], n[2], (n[3] - 10f).coerceIn(1f, 127f)); commit() }
            Text("${notes[sel][3].toInt()}", fontSize = 10.sp, color = Pal.text, modifier = Modifier.width(24.dp))
            Btn("V+", false, Modifier.width(30.dp).height(22.dp)) { val n = notes[sel]; notes[sel] = floatArrayOf(n[0], n[1], n[2], (n[3] + 10f).coerceIn(1f, 127f)); commit() }
        }
        Btn("FIT", false, Modifier.width(34.dp).height(22.dp)) {
            if (!readOnly) { for (i in notes.indices) { val nn = notes[i]; notes[i] = floatArrayOf(nn[0], nn[1], snapPitch(nn[2].toInt()).toFloat(), nn[3]) }; commit() }
        }
    }
    Row(Modifier.weight(1f).fillMaxWidth()) {
        Column(Modifier.width(26.dp).verticalScroll(vs)) {   // клавиши
            for (p in HIGH - 1 downTo LOW) Box(Modifier.fillMaxWidth().height(ROW_PX).background(if (p % 12 == ui.keyRoot) Pal.orange else if (p % 12 in black) Color(0xFF05070B) else if (inKey(p)) Color(0xFFCDEBF2) else Color(0xFF6E7B80)).border(0.5.dp, Pal.line), contentAlignment = Alignment.CenterEnd) {
                if (p % 12 == 0 || p % 12 == ui.keyRoot) Text(NOTE_NAMES[p % 12] + "${p / 12 - 1}", fontSize = 7.sp, color = Color.Black)
            }
        }
        Box(Modifier.weight(1f).horizontalScroll(rememberScrollState()).verticalScroll(vs)) {
            Canvas(Modifier.width(BEAT_W * len).height(ROW_PX * (HIGH - LOW))
                .pointerInput(t.id, s, readOnly, grid) {
                    if (readOnly) return@pointerInput
                    val slop = viewConfiguration.touchSlop; val longMs = viewConfiguration.longPressTimeoutMillis
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val i = hit(down.position.x, down.position.y)
                        if (i < 0) {   // пустое место: тап = новая нота, перетаскивание отдаётся прокрутке
                            sel = -1
                            val up = waitForUpOrCancellation()
                            if (up != null && notes.size < 512) {
                                val st = (floor(up.position.x / beatPx / grid) * grid).coerceIn(0f, len - grid); val p = snapPitch(HIGH - 1 - floor(up.position.y / rowPx).toInt())
                                notes.add(floatArrayOf(st, min(lastLen, len - st), p.toFloat(), 100f)); sel = notes.size - 1; commit()
                            }
                            return@awaitEachGesture
                        }
                        sel = i
                        val n0 = notes[i].copyOf(); val noteEndX = (n0[0] + n0[1]) * beatPx
                        val zone = (n0[1] * beatPx * 0.45f).coerceIn(10.dp.toPx(), 20.dp.toPx())
                        val resize = down.position.x > noteEndX - zone
                        var moved = false
                        val pre = withTimeoutOrNull(longMs) {
                            var res = 0
                            while (res == 0) {
                                val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull 3
                                if (c.changedToUp()) res = 1 else if ((c.position - down.position).getDistance() > slop) { moved = true; res = 2 }
                            }
                            res
                        }
                        when {
                            pre == null -> { notes.removeAt(i); sel = -1; commit(); while (true) { val e = awaitPointerEvent(); if (e.changes.all { it.changedToUp() || !it.pressed }) break } }   // долгое нажатие: удалить
                            pre == 2 -> {
                                drag(down.id) { ch ->
                                    ch.consume()
                                    val dxB = (ch.position.x - down.position.x) / beatPx
                                    if (resize) {
                                        val nl = (Math.round((n0[1] + dxB) / grid) * grid).coerceIn(grid, len - n0[0]); notes[i] = floatArrayOf(n0[0], nl, n0[2], n0[3]); lastLen = nl
                                    } else {
                                        val nb = (Math.round((n0[0] + dxB) / grid) * grid).coerceIn(0f, len - n0[1])
                                        val np = snapPitch(n0[2].toInt() - Math.round((ch.position.y - down.position.y) / rowPx))
                                        notes[i] = floatArrayOf(nb, n0[1], np.toFloat(), n0[3])
                                    }
                                }
                                commit()
                            }
                        }
                    }
                }) {
                for (p in LOW until HIGH) { val y = (HIGH - 1 - p) * rowPx
                    if (!inKey(p)) drawRect(Color(0xFF0C1119), Offset(0f, y), Size(size.width, rowPx)) else if (p % 12 == ui.keyRoot) drawRect(Pal.orange.copy(alpha = 0.14f), Offset(0f, y), Size(size.width, rowPx))
                    if (p % 12 == 0) drawLine(Pal.line, Offset(0f, y + rowPx), Offset(size.width, y + rowPx), 1f) }
                var b = 0f; while (b <= len) { drawLine(if (b % 4f == 0f) Pal.line else Pal.line.copy(alpha = 0.35f), Offset(b * beatPx, 0f), Offset(b * beatPx, size.height), 1f); b += 1f }
                for ((ni, n) in notes.withIndex()) { val a = (0.45f + n[3] / 127f * 0.55f).coerceIn(0f, 1f)
                    val nx = n[0] * beatPx; val ny = (HIGH - 1 - n[2]) * rowPx + 1f; val nw = max(3f, n[1] * beatPx - 1f)
                    drawRect((if (readOnly) Pal.green else Pal.orange).copy(alpha = a), Offset(nx, ny), Size(nw, rowPx - 2f))
                    if (!readOnly) { val hw = min(6f, nw * 0.3f); drawRect(Color.White.copy(alpha = 0.35f), Offset(nx + nw - hw, ny), Size(hw, rowPx - 2f)) }
                    if (ni == sel) drawRect(Color.White, Offset(nx, ny), Size(nw, rowPx - 2f), style = androidx.compose.ui.graphics.drawscope.Stroke(2f)) }
                if (t.playing == s) { val pr = ui.snap[Native.SNAP_HDR + t.id * Native.SNAP_TRK + 4]; ui.tick; drawLine(Pal.red, Offset(pr * size.width, 0f), Offset(pr * size.width, size.height), 2f) }
            }
        }
    }
    }
}
