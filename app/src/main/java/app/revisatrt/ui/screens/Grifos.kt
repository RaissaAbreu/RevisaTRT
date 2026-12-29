package app.revisatrt.ui.screens

import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.unit.dp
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
 * Guarda a seleção atual no texto da lei. Também substitui o menu flutuante do Android
 * (que piscava ao abrir junto com a seleção) por nada: as ações ficam na barra fixa [BarraAcoesGrifo].
 */
class BarraGrifo : TextToolbar {
    var selecao by mutableStateOf<Selecao?>(null)

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) = Unit

    override fun hide() = Unit

    override val status: TextToolbarStatus get() = TextToolbarStatus.Hidden

    fun fechar() {
        selecao?.limpar?.invoke()
        selecao = null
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

/** Barra fixa no rodapé enquanto há texto selecionado: Copiar, cores, Remover e fechar. */
@Composable
fun BarraAcoesGrifo(
    barra: BarraGrifo, grifos: List<Grifo>, modifier: Modifier = Modifier,
    aoCopiar: (String) -> Unit, aoGrifar: (Selecao, Int) -> Unit, aoRemover: (List<Grifo>) -> Unit,
) {
    val sel = barra.selecao ?: return
    val sobrepostos = grifos.filter { it.paragrafo == sel.paragrafo && it.inicio < sel.fim && sel.inicio < it.fim }
    Surface(
        modifier.padding(12.dp),
        shape = RoundedCornerShape(24.dp), shadowElevation = 8.dp, tonalElevation = 4.dp,
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "“${sel.trecho}”", style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 6.dp),
                )
                IconButton(onClick = { barra.fechar() }) { Icon(Icons.Filled.Close, "Fechar") }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(onClick = { aoCopiar(sel.trecho); barra.fechar() }) { Text("Copiar") }
                CoresGrifo.lista.forEachIndexed { i, (nome, cor) ->
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(cor)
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
