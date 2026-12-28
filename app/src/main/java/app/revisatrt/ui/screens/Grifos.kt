package app.revisatrt.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.revisatrt.data.Grifo

/** Cores disponíveis para grifar (tons de marca-texto). */
object CoresGrifo {
    val lista = listOf(
        "Amarelo" to Color(0xFFFFF176),
        "Verde" to Color(0xFFAED581),
        "Azul" to Color(0xFF81D4FA),
        "Rosa" to Color(0xFFF48FB1),
        "Laranja" to Color(0xFFFFB74D),
        "Lilás" to Color(0xFFCE93D8),
    )

    fun cor(i: Int) = lista[i.coerceIn(0, lista.lastIndex)].second
    fun nome(i: Int) = lista[i.coerceIn(0, lista.lastIndex)].first
}

/**
 * Distribui os grifos pelos parágrafos exibidos. Se o texto da lei mudou (atualização da base),
 * reencontra o trecho pelo conteúdo; grifo cujo trecho não existe mais não é mostrado.
 */
fun posicionarGrifos(paragrafos: List<String>, grifos: List<Grifo>): Map<Int, List<Grifo>> {
    val textos = paragrafos.map { semMarcador(it) }
    val resultado = mutableMapOf<Int, MutableList<Grifo>>()
    for (g in grifos) {
        val noLugar = g.paragrafo in textos.indices && g.fim <= textos[g.paragrafo].length &&
            g.inicio < g.fim && textos[g.paragrafo].substring(g.inicio, g.fim) == g.trecho
        val posicionado = if (noLugar) g else {
            val p = textos.indices.firstOrNull { g.trecho.isNotEmpty() && textos[it].contains(g.trecho) } ?: continue
            val i = textos[p].indexOf(g.trecho)
            g.copy(paragrafo = p, inicio = i, fim = i + g.trecho.length)
        }
        resultado.getOrPut(posicionado.paragrafo) { mutableListOf() }.add(posicionado)
    }
    return resultado
}

/** Trecho selecionado agora, num parágrafo grifável. */
class Selecao(val paragrafo: Int, val inicio: Int, val fim: Int, val trecho: String, val limpar: () -> Unit)

/**
 * Menu que aparece ao selecionar texto da lei: Copiar + cores + Remover grifo.
 * Substitui o menu padrão do Android só dentro dos parágrafos grifáveis.
 */
class BarraGrifo : TextToolbar {
    var area by mutableStateOf<Rect?>(null)
        private set
    private var copiar: (() -> Unit)? = null
    var selecao by mutableStateOf<Selecao?>(null)

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {
        // sem trecho selecionado (ex.: logo depois de grifar) não há o que mostrar
        if (selecao == null) { area = null; return }
        area = rect
        copiar = onCopyRequested
    }

    override fun hide() { area = null }

    override val status: TextToolbarStatus get() = if (area != null) TextToolbarStatus.Shown else TextToolbarStatus.Hidden

    fun copiarSelecao() { copiar?.invoke(); fechar() }

    fun fechar() {
        selecao?.limpar?.invoke()
        selecao = null
        area = null
    }
}

/** Parágrafo do texto da lei que aceita seleção para grifar (e copiar). */
@Composable
fun ParagrafoGrifavel(indice: Int, p: String, grifos: List<Grifo>, barra: BarraGrifo, modifier: Modifier = Modifier) {
    val a = aparencia(p)
    val anotado = anotar(a.texto, "", Color.Transparent, a.negrito, grifos)
    var selecao by remember(a.texto) { mutableStateOf(TextRange.Zero) }
    CompositionLocalProvider(LocalTextToolbar provides barra) {
        BasicTextField(
            value = TextFieldValue(anotado, selecao),
            onValueChange = { v ->
                selecao = v.selection
                if (v.selection.collapsed) {
                    if (barra.selecao?.paragrafo == indice) barra.selecao = null
                } else {
                    barra.selecao = Selecao(
                        indice, v.selection.min, v.selection.max, a.texto.substring(v.selection.min, v.selection.max),
                    ) { selecao = TextRange(selecao.max) }
                }
            },
            readOnly = true,
            textStyle = a.estilo,
            modifier = modifier.padding(top = a.topo),
        )
    }
}

/** Desenha o menu de grifo acima da seleção. */
@Composable
fun MenuGrifo(barra: BarraGrifo, grifos: List<Grifo>, aoGrifar: (Selecao, Int) -> Unit, aoRemover: (List<Grifo>) -> Unit) {
    val area = barra.area ?: return
    val sel = barra.selecao
    val sobrepostos = if (sel == null) emptyList() else
        grifos.filter { it.paragrafo == sel.paragrafo && it.inicio < sel.fim && sel.inicio < it.fim }
    val posicao = object : PopupPositionProvider {
        override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
            val x = (area.center.x - popupContentSize.width / 2).toInt().coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
            val acima = area.top.toInt() - popupContentSize.height - 24
            val y = if (acima > 0) acima else (area.bottom.toInt() + 24).coerceAtMost(windowSize.height - popupContentSize.height)
            return IntOffset(x, y)
        }
    }
    Popup(popupPositionProvider = posicao, onDismissRequest = { barra.hide() }, properties = PopupProperties(focusable = false)) {
        Surface(shape = RoundedCornerShape(24.dp), shadowElevation = 6.dp, tonalElevation = 3.dp) {
            Row(
                Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TextButton(onClick = { barra.copiarSelecao() }) { Text("Copiar") }
                if (sel != null) {
                    CoresGrifo.lista.forEachIndexed { i, (nome, cor) ->
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(cor)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                .semantics { contentDescription = "Grifar em $nome" }
                                .clickable { aoGrifar(sel, i); barra.fechar() },
                        )
                    }
                    if (sobrepostos.isNotEmpty()) {
                        TextButton(onClick = { aoRemover(sobrepostos); barra.fechar() }) { Text("Remover") }
                    }
                }
            }
        }
    }
}
