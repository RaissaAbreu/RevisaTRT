package app.revisatrt.ui.screens

import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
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
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.revisatrt.data.Grifo

/** Cores disponíveis para grifar (tons de marca-texto). */
object CoresGrifo {
    private val escuro = Color(0xFF1C1B1F)
    private val claro = Color.White

    /**
     * Índice = número gravado no grifo (não mude a posição de uma cor que já existe:
     * os grifos feitos mudariam de cor). Rosa virou Vermelho e Lilás virou Roxo.
     * Terceiro valor: cor do texto sobre o grifo (branco nas cores escuras).
     */
    private val cores = listOf(
        Triple("Amarelo", Color(0xFFFFEE58), escuro),
        Triple("Verde", Color(0xFF81C784), escuro),
        Triple("Azul", Color(0xFF64B5F6), escuro),
        Triple("Vermelho", Color(0xFFE53935), claro),
        Triple("Laranja", Color(0xFFFFA726), escuro),
        Triple("Roxo", Color(0xFF8E24AA), claro),
        Triple("Azul escuro", Color(0xFF1A3A8A), claro),
    )

    /** Ordem na barra: amarelo, vermelho, azul, verde, roxo, laranja, azul escuro. */
    val lista: List<Pair<Int, Pair<String, Color>>> = listOf(0, 3, 2, 1, 5, 4, 6).map { it to (cores[it].first to cores[it].second) }

    private fun item(i: Int) = cores[i.coerceIn(0, cores.lastIndex)]
    fun cor(i: Int) = item(i).second
    fun nome(i: Int) = item(i).first
    fun texto(i: Int) = item(i).third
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

/** Parte da seleção que cai dentro de um parágrafo (posições relativas ao parágrafo). */
data class Segmento(val paragrafo: Int, val inicio: Int, val fim: Int, val trecho: String)

/** Seleção atual: pode atravessar vários parágrafos do mesmo bloco (caput + incisos). */
class Selecao(val bloco: Int, val segmentos: List<Segmento>, val texto: String, val limpar: () -> Unit)

/** Parágrafos exibidos juntos, como um só texto selecionável: um artigo com caput, incisos e parágrafos. */
data class Bloco(val indices: List<Int>)

private val inicioDeArtigo = Regex("^(Art\\.|Artigo\\b)")

/**
 * Agrupa os parágrafos: cada artigo ("Art. 5º ...") começa um bloco que segue com incisos, alíneas e §§
 * até o próximo artigo ou título. Títulos, observações e linhas de estrutura ficam sozinhos.
 */
fun agruparBlocos(paragrafos: List<String>): List<Bloco> {
    val blocos = mutableListOf<MutableList<Int>>()
    var aberto = false
    paragrafos.forEachIndexed { i, p ->
        if (!ehTextoComum(p)) {
            blocos += mutableListOf(i); aberto = false
        } else if (!aberto || inicioDeArtigo.containsMatchIn(p)) {
            blocos += mutableListOf(i); aberto = true
        } else {
            blocos.last() += i
        }
    }
    return blocos.map { Bloco(it) }
}

private const val SEPARADOR = "\n\n"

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

/**
 * Bloco do texto da lei (um artigo inteiro) que aceita seleção para grifar e copiar,
 * inclusive atravessando caput, incisos e parágrafos.
 */
@Composable
fun BlocoGrifavel(
    indice: Int, bloco: Bloco, paragrafos: List<String>, grifosPos: Map<Int, List<Grifo>>, barra: BarraGrifo,
    modifier: Modifier = Modifier,
    aoTocarDuasVezesNoGrifo: (List<Grifo>) -> Unit = {},
) {
    val partes = bloco.indices.map { aparencia(paragrafos[it]) }
    val inicios = remember(partes.map { it.texto }) {
        var pos = 0
        partes.map { p -> pos.also { pos += p.texto.length + SEPARADOR.length } }
    }
    val textoTodo = partes.joinToString(SEPARADOR) { it.texto }
    val anotado = buildAnnotatedString {
        partes.forEachIndexed { k, p ->
            append(anotar(p.texto, "", Color.Transparent, p.negrito, grifosPos[bloco.indices[k]].orEmpty()))
            if (k < partes.lastIndex) append(SEPARADOR) // linha em branco entre caput, incisos e §§
        }
    }
    var selecao by remember(textoTodo) { mutableStateOf(TextRange.Zero) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    // depois de apagar um grifo com dois toques, a seleção de palavra que o Android faz é descartada
    var descartarSelecao by remember { mutableStateOf(false) }
    val grifosAtuais by rememberUpdatedState(grifosPos)
    val aoApagar by rememberUpdatedState(aoTocarDuasVezesNoGrifo)

    /** Grifos sob a posição tocada (posição do texto do bloco). */
    fun grifosEm(offset: Int): List<Grifo> {
        val k = partes.indices.lastOrNull { inicios[it] <= offset } ?: return emptyList()
        val local = offset - inicios[k]
        if (local >= partes[k].texto.length) return emptyList()
        return grifosAtuais[bloco.indices[k]].orEmpty().filter { local >= it.inicio && local < it.fim }
    }

    val doisToques = Modifier.pointerInput(Unit) {
        var ultimoFim = 0L
        var ultimaPos = Offset.Zero
        awaitEachGesture {
            // observa sem consumir: o campo de texto continua recebendo os toques
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
            if (up.uptimeMillis - down.uptimeMillis > viewConfiguration.longPressTimeoutMillis) { ultimoFim = 0; return@awaitEachGesture }
            val perto = (up.position - ultimaPos).getDistance() < viewConfiguration.touchSlop * 3
            if (ultimoFim != 0L && down.uptimeMillis - ultimoFim < viewConfiguration.doubleTapTimeoutMillis && perto) {
                ultimoFim = 0
                val l = layout ?: return@awaitEachGesture
                val alvo = grifosEm(l.getOffsetForPosition(up.position))
                if (alvo.isNotEmpty()) {
                    descartarSelecao = true
                    barra.fechar()
                    aoApagar(alvo)
                }
            } else {
                ultimoFim = up.uptimeMillis
                ultimaPos = up.position
            }
        }
    }

    fun segmentos(sel: TextRange): List<Segmento> = partes.indices.mapNotNull { k ->
        val ini = inicios[k]
        val fim = ini + partes[k].texto.length
        val a = maxOf(sel.min, ini)
        val b = minOf(sel.max, fim)
        if (a < b) Segmento(bloco.indices[k], a - ini, b - ini, partes[k].texto.substring(a - ini, b - ini)) else null
    }

    CompositionLocalProvider(LocalTextToolbar provides barra) {
        BasicTextField(
            value = TextFieldValue(anotado, selecao),
            onValueChange = { v ->
                if (descartarSelecao && !v.selection.collapsed) {
                    descartarSelecao = false
                    selecao = TextRange(v.selection.max)
                    if (barra.selecao?.bloco == indice) barra.selecao = null
                    return@BasicTextField
                }
                selecao = v.selection
                val segs = if (v.selection.collapsed) emptyList() else segmentos(v.selection)
                if (segs.isEmpty()) {
                    if (barra.selecao?.bloco == indice) barra.selecao = null
                } else {
                    val copiado = textoTodo.substring(v.selection.min, v.selection.max).replace(SEPARADOR, "\n").trim()
                    barra.selecao = Selecao(indice, segs, copiado) { selecao = TextRange(selecao.max) }
                }
            },
            readOnly = true,
            textStyle = partes.first().estilo,
            onTextLayout = { layout = it },
            modifier = modifier.padding(top = partes.first().topo).then(doisToques),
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
    val sobrepostos = grifos.filter { g ->
        sel.segmentos.any { sg -> g.paragrafo == sg.paragrafo && g.inicio < sg.fim && sg.inicio < g.fim }
    }
    Surface(
        modifier.padding(12.dp),
        shape = RoundedCornerShape(24.dp), shadowElevation = 8.dp, tonalElevation = 4.dp,
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "“${sel.texto}”", style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 6.dp),
                )
                TextButton(onClick = { aoCopiar(sel.texto); barra.fechar() }) { Text("Copiar") }
                if (sobrepostos.isNotEmpty()) {
                    TextButton(onClick = { aoRemover(sobrepostos); barra.fechar() }) { Text("Remover") }
                }
                IconButton(onClick = { barra.fechar() }) { Icon(Icons.Filled.Close, "Fechar") }
            }
            // as 7 cores sozinhas na linha de baixo (cabem em telas estreitas)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CoresGrifo.lista.forEach { (i, nomeECor) ->
                    val (nome, cor) = nomeECor
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(cor)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            .semantics { contentDescription = "Grifar em $nome" }
                            .clickable { aoGrifar(sel, i); barra.fechar() },
                    )
                }
            }
        }
    }
}
