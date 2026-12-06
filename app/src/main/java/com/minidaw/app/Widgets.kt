package com.minidaw.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.log10
import kotlin.math.max

@Composable
fun Btn(text: String, on: Boolean, modifier: Modifier = Modifier, onColor: Color = Pal.orange, offColor: Color = Pal.btn, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(2.dp)).background(if (on) onColor else offColor).clickable { if (Help.on && text != "?") Help.show(Help.describe(text)) else onClick() }, contentAlignment = Alignment.Center) {
        Text(text, fontSize = 10.sp, color = if (on) Color.Black else Pal.text, maxLines = 1, overflow = TextOverflow.Clip)
    }
}

@Composable
fun Chooser(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, color: Color = Pal.btn) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Box(Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(2.dp)).background(color).clickable { open = true }.padding(horizontal = 5.dp), contentAlignment = Alignment.CenterStart) {
            Text(options.getOrElse(selected) { "-" }, fontSize = 10.sp, color = Pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, s -> DropdownMenuItem(text = { Text(s, fontSize = 12.sp) }, onClick = { open = false; onSelect(i) }) }
        }
    }
}

@Composable
fun HSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, color: Color = Pal.orange, bipolar: Boolean = false, default: Float? = null) {
    val cur by rememberUpdatedState(onChange)
    Canvas(
        modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { default?.let { d -> cur(d) } }, onTap = { cur((it.x / size.width).coerceIn(0f, 1f)) }) }
            .pointerInput(Unit) { detectDragGestures(onDragStart = { cur((it.x / size.width).coerceIn(0f, 1f)) }) { ch, _ -> ch.consume(); cur((ch.position.x / size.width).coerceIn(0f, 1f)) } }
    ) {
        val v = value.coerceIn(0f, 1f)
        drawRect(Pal.panel2, size = size)
        if (bipolar) { val c = size.width / 2; val x = v * size.width; drawRect(color, Offset(minOf(c, x), 0f), Size(kotlin.math.abs(x - c), size.height)) }
        else drawRect(color, size = Size(size.width * v, size.height))
        drawRect(Color.White.copy(alpha = 0.85f), Offset((size.width * v - 1f).coerceAtLeast(0f), 0f), Size(2f, size.height))
    }
}

/** Ручной ввод значения параметра: диапазон и шаги в реальных единицах, дополнительные кнопки (÷2, ×2 ...). */
class NumEdit(val value: Float, val lo: Float, val hi: Float, val unit: String = "", val decimals: Int = 1, val step: Float = 1f,
              val fine: Float = step / 10f, val extra: List<Pair<String, (Float) -> Float>> = emptyList(), val onValue: (Float) -> Unit)

private fun fmtNum(v: Float, d: Int): String = String.format(java.util.Locale.US, "%.${d}f", v)
private fun fmtStep(v: Float): String = if (v >= 1f && v == v.toInt().toFloat()) v.toInt().toString() else String.format(java.util.Locale.US, "%.3f", v).trimEnd('0').trimEnd('.')

@Composable
fun NumEditDialog(title: String, e: NumEdit, onClose: () -> Unit) {
    var txt by remember { mutableStateOf(fmtNum(e.value, e.decimals)) }
    var cur by remember { mutableFloatStateOf(e.value) }
    fun apply(v: Float) { val c = v.coerceIn(e.lo, e.hi); cur = c; txt = fmtNum(c, e.decimals); e.onValue(c) }
    AlertDialog(onDismissRequest = onClose, title = { Text(title, fontSize = 15.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(txt, { txt = it }, singleLine = true, textStyle = TextStyle(fontSize = 18.sp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = { Text("${fmtNum(e.lo, e.decimals)} … ${fmtNum(e.hi, e.decimals)} ${e.unit}", fontSize = 11.sp) })
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((label, d) in listOf("−" + fmtStep(e.step) to -e.step, "−" + fmtStep(e.fine) to -e.fine, "+" + fmtStep(e.fine) to e.fine, "+" + fmtStep(e.step) to e.step))
                        OutlinedButton({ apply(cur + d) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.weight(1f).height(40.dp)) { Text(label, fontSize = 12.sp) }
                }
                if (e.extra.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((label, f) in e.extra) OutlinedButton({ apply(f(cur)) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.weight(1f).height(40.dp)) { Text(label, fontSize = 13.sp) }
                }
            }
        },
        confirmButton = { TextButton({ txt.replace(',', '.').trim().toFloatOrNull()?.let { apply(it) }; onClose() }) { Text("OK") } },
        dismissButton = { TextButton(onClose) { Text(L("Закрыть", "Close")) } })
}

@Composable
fun ParamRow(name: String, value: Float, text: String, onChange: (Float) -> Unit, color: Color = Pal.orange, default: Float? = null, bipolar: Boolean = false, edit: NumEdit? = null) {
    var open by remember { mutableStateOf(false) }
    if (open && edit != null) NumEditDialog(name, edit) { open = false }
    Row(Modifier.fillMaxWidth().height(if (edit != null) 24.dp else 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, fontSize = 10.sp, color = Pal.dim, modifier = Modifier.width(74.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        HSlider(value, onChange, Modifier.weight(1f).height(12.dp), color, bipolar, default)
        if (edit != null) Box(Modifier.padding(start = 4.dp).width(58.dp).height(20.dp).background(Pal.field, RoundedCornerShape(2.dp)).clickable { open = true }, contentAlignment = Alignment.Center) {
            Text(text, fontSize = 10.sp, color = Pal.text, maxLines = 1) }
        else Text(text, fontSize = 10.sp, color = Pal.text, modifier = Modifier.width(46.dp).padding(start = 4.dp), maxLines = 1)
    }
}

fun meterPos(lin: Float): Float = ((20f * log10(max(lin, 1e-5f)) + 60f) / 66f).coerceIn(0f, 1f)

@Composable
fun VFader(value: Float, onChange: (Float) -> Unit, ui: UiState, meterIdx: Int, modifier: Modifier = Modifier, color: Color = Pal.text) {
    val cur by rememberUpdatedState(onChange)
    Canvas(
        modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { cur(0.85f) }, onTap = { cur((1f - it.y / size.height).coerceIn(0f, 1f)) }) }
            .pointerInput(Unit) { detectDragGestures(onDragStart = { cur((1f - it.y / size.height).coerceIn(0f, 1f)) }) { ch, _ -> ch.consume(); cur((1f - ch.position.y / size.height).coerceIn(0f, 1f)) } }
    ) {
        ui.tick  // перерисовка при каждом опросе (без рекомпозиции)
        val w = size.width; val h = size.height; val mw = w * 0.22f
        drawRect(Pal.panel2, size = size)
        for (ch in 0..1) {
            val p = meterPos(ui.meters[meterIdx + ch]); val x = w * 0.08f + ch * (mw + 2f)
            drawRect(Color(0xFF111111), Offset(x, 0f), Size(mw, h))
            val top = h * (1f - p)
            drawRect(if (p > 0.92f) Pal.red else if (p > 0.75f) Pal.yellow else Pal.green, Offset(x, top), Size(mw, h - top))
        }
        val fx = w * 0.08f + 2 * (mw + 2f) + 3f
        drawRect(Color(0xFF111111), Offset(fx + (w - fx) / 2 - 1f, 2f), Size(2f, h - 4f))
        val y = h * (1f - value.coerceIn(0f, 1f))
        drawRect(color, Offset(fx, (y - 5f).coerceIn(0f, h - 10f)), Size(w - fx - 2f, 10f))
        drawRect(Color.Black, Offset(fx, (y - 0.5f).coerceIn(0f, h)), Size(w - fx - 2f, 1f))
        val zero = h * (1f - 0.85f); drawRect(Pal.dim, Offset(w - 4f, zero), Size(4f, 1f))
    }
}

fun faderDb(v: Float): String {
    val db = if (v <= 0.002f) -90f else if (v >= 0.85f) (v - 0.85f) / 0.15f * 6f else 60f * (v / 0.85f - 1f)
    return if (db <= -60f) "-inf" else String.format("%.1f", db)
}
