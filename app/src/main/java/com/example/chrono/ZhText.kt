package com.example.chrono

import android.content.Context
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text

/**
 * Pinyin (avec marques de ton) des textes chinois. Deux fichiers générés par tools/gen_pinyin.py (assets) :
 * pinyin_chars.txt (lecture par défaut de chaque caractère) et pinyin_words.txt (mots dont la lecture diffère : polyphones).
 * Recherche : mot le plus long d'abord (4, 3, 2 caractères), sinon lecture par défaut du caractère.
 */
object Pinyin {
    private var chars: Map<Char, String>? = null
    private var words: Map<String, List<String>>? = null

    @Synchronized
    private fun load(c: Context) {
        if (chars != null) return
        val cm = HashMap<Char, String>(8000)
        val wm = HashMap<String, List<String>>()
        try {
            c.applicationContext.assets.open("pinyin_chars.txt").bufferedReader(Charsets.UTF_8).useLines { ls ->
                ls.forEach { l -> val t = l.split('\t'); if (t.size == 2 && t[0].isNotEmpty()) cm[t[0][0]] = t[1] }
            }
        } catch (e: Exception) { }
        try {
            c.applicationContext.assets.open("pinyin_words.txt").bufferedReader(Charsets.UTF_8).useLines { ls ->
                ls.forEach { l -> val t = l.split('\t'); if (t.size == 2) wm[t[0]] = t[1].split(' ') }
            }
        } catch (e: Exception) { }
        words = wm; chars = cm
    }

    fun isHan(ch: Char) = ch in '一'..'鿿'

    /** Pinyin de chaque caractère de [s] (null pour ce qui n'est pas un caractère chinois). */
    fun of(c: Context, s: String): List<String?> {
        load(c)
        val cm = chars ?: emptyMap(); val wm = words ?: emptyMap()
        val out = arrayOfNulls<String>(s.length)
        var i = 0
        while (i < s.length) {
            if (!isHan(s[i])) { i++; continue }
            var done = false
            for (n in 4 downTo 2) {
                if (i + n > s.length) continue
                val w = s.substring(i, i + n)
                val py = wm[w] ?: continue
                if (py.size == n) { for (k in 0 until n) out[i + k] = py[k]; i += n; done = true; break }
            }
            if (!done) { out[i] = cm[s[i]]; i++ }
        }
        return out.toList()
    }
}

private const val ZH_PUNCT_OPEN = "（“‘《「【"
private const val ZH_PUNCT = "，。：；！？、）”’》」】…—·,.:;!?)»"

private class Cell(val text: String, val py: String?, val gap: Boolean)

/** Découpe en cellules : un caractère chinois (+ sa ponctuation qui suit) avec son pinyin ; un mot non chinois = une cellule sans pinyin. */
private fun cells(c: Context, s: String, withPy: Boolean): List<Cell> {
    val py = if (withPy) Pinyin.of(c, s) else emptyList()
    val out = ArrayList<Cell>()
    var open = ""
    var i = 0
    while (i < s.length) {
        val ch = s[i]
        if (Pinyin.isHan(ch)) {
            out.add(Cell(open + ch, if (withPy) py[i] else null, false)); open = ""; i++
        } else if (ch == ' ' || ch == '\n') {
            if (out.isNotEmpty()) { val l = out.removeAt(out.size - 1); out.add(Cell(l.text, l.py, true)) }
            i++
        } else if (ch in ZH_PUNCT_OPEN) {
            open += ch; i++
        } else {
            // mot non chinois (chiffres, lettres, unités, ponctuation) : jusqu'au prochain espace ou caractère chinois
            val st = i
            while (i < s.length && s[i] != ' ' && s[i] != '\n' && !Pinyin.isHan(s[i])) i++
            val w = s.substring(st, i)
            val onlyPunct = w.all { it in ZH_PUNCT }
            if (onlyPunct && out.isNotEmpty() && !out.last().gap) {
                val l = out.removeAt(out.size - 1); out.add(Cell(l.text + w, l.py, false))
            } else out.add(Cell(open + w, null, false)).also { open = "" }
        }
    }
    if (open.isNotEmpty()) out.add(Cell(open, null, false))
    return out
}

/**
 * Texte chinois avec le pinyin sous chaque caractère (si [Settings.pinyinOn] et mode chinois), retour à la ligne automatique.
 * Hors mode chinois ou sans pinyin : simple Text.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ZhText(
    text: String, fontSp: Float, color: Color, modifier: Modifier = Modifier,
    bold: Boolean = false, center: Boolean = false, pyColor: Color = Dim, speak: Boolean = false
) {
    val ctx0 = LocalContext.current
    val modifier = if (speak && Settings.lang == Lang.ZH)
        modifier.clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { ZhSpeech.speak(ctx0, listOf(text)) }
    else modifier
    val weight = if (bold) FontWeight.Bold else null
    if (Settings.lang != Lang.ZH || !Settings.pinyinOn) {
        Text(text, fontSize = fontSp.sp, color = color, fontWeight = weight, textAlign = if (center) TextAlign.Center else null, modifier = modifier)
        return
    }
    val ctx = LocalContext.current
    val cs = remember(text) { cells(ctx, text, true) }
    FlowRow(
        modifier,
        horizontalArrangement = if (center) Arrangement.Center else Arrangement.Start,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        cs.forEach { cell ->
            Column(Modifier.padding(end = if (cell.gap) 4.dp else 0.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(cell.text, fontSize = fontSp.sp, color = color, fontWeight = weight)
                Text(cell.py ?: " ", fontSize = (fontSp * 0.62f).sp, color = pyColor)
            }
        }
    }
}

/** Traduction (français / anglais selon le réglage) d'un bloc d'explication, en paragraphe séparé sous tout le chinois ; rien si 中文. */
@Composable
fun ZhTranslation(title: S?, body: T3?, accent: Color, modifier: Modifier = Modifier) {
    if (Settings.lang != Lang.ZH || Settings.zhTrans == 0) return
    val l = if (Settings.zhTrans == 2) Lang.EN else Lang.FR
    Column(modifier) {
        if (title != null) {
            Text(if (l == Lang.EN) title.en else title.fr, fontSize = 11.sp, color = accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        }
        if (body != null) {
            Text(body.get(l), fontSize = 10.sp, color = Dim, modifier = Modifier.padding(top = 3.dp))
        }
    }
}

/** Bouton « 朗读 » (mode chinois) : lit à voix haute tout le chinois de l'écran. Un appui sur une ligne ne lit que cette ligne. */
@Composable
fun ZhSpeakButton(lines: List<String>, accent: Color) {
    if (Settings.lang != Lang.ZH) return
    val ctx = LocalContext.current
    DisposableEffect(Unit) { onDispose { ZhSpeech.stop() } }
    Box(
        Modifier.fillMaxWidth(0.6f).height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(SurfaceBtn)
            .clickable { ZhSpeech.retry(); ZhSpeech.speak(ctx, lines) },
        contentAlignment = Alignment.Center
    ) { Text("▶ 朗读", fontSize = 12.sp, color = accent, fontWeight = FontWeight.Bold) }
}
