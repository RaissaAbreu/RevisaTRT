package app.revisatrt.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import app.revisatrt.data.Grifo
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.revisatrt.ui.LocalRepo
import app.revisatrt.ui.Nav
import java.text.Normalizer

/** Texto para a área de transferência: sem as marcas de título usadas na formatação. */
fun textoParaCopiar(texto: String): String =
    paragrafosLei(texto).joinToString("\n\n") { it.removePrefix("### ").removePrefix("## ") }

/** Divide o texto da lei em parágrafos (linhas em branco ou quebras simples). */
fun paragrafosLei(texto: String): List<String> =
    texto.split("\n").map { it.trim() }.filter { it.isNotEmpty() }

/** Minúscula e sem acento, caractere a caractere (mantém os índices do texto original). */
fun dobrar(s: String): String = buildString(s.length) {
    for (c in s) append(Normalizer.normalize(c.toString(), Normalizer.Form.NFD).firstOrNull()?.lowercaseChar() ?: c)
}

private enum class TipoParagrafo { NORMA, ARTIGO, OBSERVACAO, ESTRUTURA, TEXTO }

private fun tipo(p: String) = when {
    p.startsWith("## ") -> TipoParagrafo.NORMA
    p.startsWith("### ") -> TipoParagrafo.ARTIGO
    p.startsWith("Observação:") -> TipoParagrafo.OBSERVACAO
    p.length < 60 && p == p.uppercase() && p.any { it.isLetter() } -> TipoParagrafo.ESTRUTURA
    else -> TipoParagrafo.TEXTO
}

/** Parágrafo comum de texto (caput, inciso, alínea, §), que pode ser agrupado num bloco. */
internal fun ehTextoComum(p: String) = tipo(p) == TipoParagrafo.TEXTO

internal fun semMarcador(p: String) = p.removePrefix("### ").removePrefix("## ")

/** Monta o texto com negrito no rótulo, destaque da busca e grifos. */
internal fun anotar(
    texto: String, termo: String, fundoBusca: Color, inicioNegrito: Int = 0,
    grifos: List<Grifo> = emptyList(),
): AnnotatedString = buildAnnotatedString {
    append(texto)
    if (inicioNegrito > 0) addStyle(SpanStyle(fontWeight = FontWeight.Bold), 0, inicioNegrito)
    for (g in grifos) {
        val i = g.inicio.coerceIn(0, texto.length)
        val f = g.fim.coerceIn(i, texto.length)
        // cor do texto própria de cada grifo (branco nas cores escuras), legível também no tema escuro
        addStyle(SpanStyle(background = CoresGrifo.cor(g.cor), color = CoresGrifo.texto(g.cor)), i, f)
    }
    if (termo.isNotEmpty()) {
        val d = dobrar(texto)
        var i = d.indexOf(termo)
        while (i >= 0) {
            addStyle(SpanStyle(background = fundoBusca), i, i + termo.length)
            i = d.indexOf(termo, i + termo.length)
        }
    }
}

/** Tamanho do rótulo de dispositivo no início do parágrafo ("Art. 5º", "§ 1º", "I –"), para deixar em negrito. */
private val rotulo = Regex("^(Art\\.\\s*[\\d.]*\\d(?:-[A-Z])?[º°]?\\.?|§\\s*\\d+º?|Parágrafo único\\.?|[IVXLC]+\\s*[–-])")

/** Como cada tipo de parágrafo aparece: texto exibido, estilo, recuo e rótulo em negrito. */
internal data class Aparencia(val texto: String, val estilo: TextStyle, val topo: Dp, val negrito: Int)

@Composable
internal fun aparencia(p: String): Aparencia {
    val t = MaterialTheme.typography
    val c = MaterialTheme.colorScheme
    return when (tipo(p)) {
        TipoParagrafo.NORMA -> Aparencia(semMarcador(p), t.titleMedium.copy(fontWeight = FontWeight.Bold, color = c.primary), 8.dp, 0)
        TipoParagrafo.ARTIGO -> Aparencia(semMarcador(p), t.titleSmall.copy(fontWeight = FontWeight.Bold, color = c.onSurface), 4.dp, 0)
        TipoParagrafo.OBSERVACAO -> Aparencia(p, t.bodySmall.copy(fontStyle = FontStyle.Italic, color = c.onSurfaceVariant), 0.dp, 0)
        TipoParagrafo.ESTRUTURA -> Aparencia(p, t.labelLarge.copy(color = c.secondary), 4.dp, 0)
        TipoParagrafo.TEXTO -> Aparencia(p, t.bodyMedium.copy(color = c.onSurface), 0.dp, rotulo.find(p)?.value?.length ?: 0)
    }
}

/** Parágrafo só para leitura (leitor, prévia). [grifos] já posicionados neste parágrafo. */
@Composable
fun ParagrafoLei(p: String, termo: String = "", modifier: Modifier = Modifier, grifos: List<Grifo> = emptyList()) {
    val a = aparencia(p)
    Text(
        anotar(a.texto, termo, MaterialTheme.colorScheme.tertiaryContainer, a.negrito, grifos),
        style = a.estilo, modifier = modifier.padding(top = a.topo),
    )
}

@Composable
fun TextoLeiTela(id: Long, nav: Nav) {
    val repo = LocalRepo.current
    val ponto by repo.dao.ponto(id).collectAsStateWithLifecycle(null)
    val p = ponto ?: return
    val paragrafos = remember(p.textoLei) { paragrafosLei(p.textoLei) }
    val grifos by remember(id) { repo.dao.grifosDo(id) }.collectAsStateWithLifecycle(emptyList())
    val grifosPos = remember(paragrafos, grifos) { posicionarGrifos(paragrafos, grifos) }
    val dobrados = remember(paragrafos) { paragrafos.map { dobrar(semMarcador(it)) } }
    var busca by rememberSaveable { mutableStateOf("") }
    val termo = dobrar(busca.trim())
    val achados = remember(termo, dobrados) {
        if (termo.length < 2) emptyList() else dobrados.indices.filter { termo in dobrados[it] }
    }
    var atual by remember { mutableIntStateOf(0) }
    val lista = rememberLazyListState()
    LaunchedEffect(achados, atual) {
        if (achados.isNotEmpty()) lista.animateScrollToItem(achados[atual.coerceIn(0, achados.lastIndex)])
    }

    val area = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val escopo = rememberCoroutineScope()
    TelaBase(
        titulo = "Texto da lei", subtitulo = p.titulo, voltar = nav::voltar, snackbar = snackbar,
        acoes = {
            TextButton(onClick = {
                area.setText(AnnotatedString(textoParaCopiar(p.textoLei)))
                escopo.launch { snackbar.showSnackbar("Texto da lei copiado") }
            }) { Text("Copiar tudo") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = busca, onValueChange = { busca = it; atual = 0 },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Buscar no texto (ex.: art. 33)") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = { if (busca.isNotEmpty()) IconButton(onClick = { busca = "" }) { Icon(Icons.Filled.Clear, "Limpar") } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    shape = MaterialTheme.shapes.extraLarge,
                )
                if (termo.length >= 2) {
                    Text(
                        if (achados.isEmpty()) "0" else "${atual + 1}/${achados.size}",
                        style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp),
                    )
                    IconButton(enabled = achados.isNotEmpty(), onClick = { atual = (atual - 1 + achados.size) % achados.size }) {
                        Icon(Icons.Filled.KeyboardArrowUp, "Anterior")
                    }
                    IconButton(enabled = achados.isNotEmpty(), onClick = { atual = (atual + 1) % achados.size }) {
                        Icon(Icons.Filled.KeyboardArrowDown, "Próximo")
                    }
                }
            }
            SelectionContainer {
                LazyColumn(
                    state = lista,
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(paragrafos) { i, par -> ParagrafoLei(par, if (termo.length >= 2) termo else "", grifos = grifosPos[i].orEmpty()) }
                }
            }
        }
    }
}
