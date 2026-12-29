package app.revisatrt

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.geometry.Offset
import app.revisatrt.data.Grifo
import app.revisatrt.ui.screens.BarraGrifo
import app.revisatrt.ui.screens.BarraAcoesGrifo
import app.revisatrt.ui.screens.BlocoGrifavel
import app.revisatrt.ui.screens.Bloco
import app.revisatrt.ui.screens.agruparBlocos
import app.revisatrt.ui.screens.Selecao
import app.revisatrt.ui.screens.posicionarGrifos
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [27], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class GrifosTest {
    @get:Rule
    val regra = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val art = "Art. 129 - Todo empregado terá direito anualmente ao gozo de um período de férias, sem prejuízo da remuneração."

    @Test
    fun selecionarEGrifar() {
        val barra = BarraGrifo()
        var grifado: Pair<Selecao, Int>? = null
        regra.setContent {
            Column {
                BlocoGrifavel(0, Bloco(listOf(0)), listOf(art), emptyMap(), barra)
                BarraAcoesGrifo(barra, emptyList(), aoCopiar = {}, aoGrifar = { s, cor -> grifado = s to cor }, aoRemover = {})
            }
        }
        // toque longo sobre "empregado": o Android seleciona a palavra e abre o menu de texto (o nosso)
        val campo = regra.onNode(hasText(art, substring = true))
        campo.performTouchInput { longClick(Offset(width * 0.32f, height / 6f)) }
        regra.waitForIdle()
        val sel = barra.selecao
        assertNotNull("o toque longo deveria selecionar um trecho", sel)
        regra.onNodeWithContentDescription("Grifar em Verde").assertExists()
        // a barra continua na tela (no aparelho, o menu flutuante antigo piscava e sumia)
        regra.mainClock.advanceTimeBy(1_500)
        regra.waitForIdle()
        regra.onNodeWithContentDescription("Grifar em Verde").assertExists()
        regra.onNodeWithText("Copiar").assertExists()
        captureScreenRoboImage("../docs/capturas/14-menu-grifo.png")
        regra.onNodeWithContentDescription("Grifar em Verde").performClick()
        regra.waitForIdle()

        assertNotNull(grifado)
        val (selGrifada, cor) = grifado!!
        val s = selGrifada.segmentos.single()
        // o trecho grifado é exatamente o que está nessa posição do texto
        assertEquals(art.substring(s.inicio, s.fim), s.trecho)
        assertTrue("trecho inesperado: ${s.trecho}", s.trecho.isNotBlank() && s.trecho in art)
        assertEquals(1, cor) // Verde
        assertTrue(barra.selecao == null) // barra fechada
        regra.onNodeWithContentDescription("Grifar em Verde").assertDoesNotExist()
    }

    @Test
    fun selecionarCaputEIncisosJuntos() {
        val pars = listOf(
            "Art. 130 - Após cada período de 12 (doze) meses de vigência do contrato de trabalho, o empregado terá direito a férias, na seguinte proporção:",
            "I - 30 (trinta) dias corridos, quando não houver faltado ao serviço mais de 5 (cinco) vezes;",
            "II - 24 (vinte e quatro) dias corridos, quando houver tido de 6 (seis) a 14 (quatorze) faltas;",
            "Art. 131 - Não será considerada falta ao serviço, para os efeitos do artigo anterior, a ausência do empregado:",
        )
        val blocos = agruparBlocos(pars)
        assertEquals(listOf(Bloco(listOf(0, 1, 2)), Bloco(listOf(3))), blocos) // Art. 130 + incisos; Art. 131
        val barra = BarraGrifo()
        var copiado: String? = null
        var grifado: Selecao? = null
        regra.setContent {
            Column {
                BlocoGrifavel(0, blocos[0], pars, emptyMap(), barra)
                BarraAcoesGrifo(barra, emptyList(), aoCopiar = { copiado = it }, aoGrifar = { s, _ -> grifado = s }, aoRemover = {})
            }
        }
        // segura o dedo no caput e arrasta até o inciso II
        regra.onNode(hasText("Art. 130", substring = true)).performTouchInput {
            down(Offset(width * 0.3f, height * 0.05f))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 200)
            moveTo(Offset(width * 0.6f, height * 0.93f))
            up()
        }
        regra.waitForIdle()
        val sel = barra.selecao
        assertNotNull("deveria haver seleção", sel)
        assertTrue("a seleção deveria atravessar parágrafos: ${sel!!.segmentos.map { it.paragrafo }}", sel.segmentos.size >= 2)
        captureScreenRoboImage("../docs/capturas/17-selecao-caput-e-incisos.png")

        regra.onNodeWithText("Copiar").performClick()
        regra.waitForIdle()
        assertTrue("copiado: $copiado", copiado!!.contains("\nI - 30 (trinta) dias corridos"))
        assertTrue(copiado!!.contains("proporção:"))

        // de novo, agora grifando: um grifo por parágrafo selecionado
        regra.onNode(hasText("Art. 130", substring = true)).performTouchInput {
            down(Offset(width * 0.3f, height * 0.05f))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 200)
            moveTo(Offset(width * 0.6f, height * 0.93f))
            up()
        }
        regra.waitForIdle()
        regra.onNodeWithContentDescription("Grifar em Amarelo").performClick()
        regra.waitForIdle()
        val segs = grifado!!.segmentos
        assertTrue(segs.size >= 2)
        segs.forEach { assertEquals(pars[it.paragrafo].substring(it.inicio, it.fim), it.trecho) }
    }

    @Test
    fun doisToquesNoGrifoApagam() {
        val barra = BarraGrifo()
        val g = Grifo(id = 7, pontoId = 1, paragrafo = 0, inicio = 0, fim = 25, trecho = art.substring(0, 25), cor = 0)
        var apagados: List<Grifo>? = null
        regra.setContent {
            Column {
                BlocoGrifavel(0, Bloco(listOf(0)), listOf(art), mapOf(0 to listOf(g)), barra,
                    aoTocarDuasVezesNoGrifo = { apagados = it })
            }
        }
        val campo = regra.onNode(hasText(art, substring = true))
        // fora do grifo (fim do texto, 2ª linha): não apaga
        campo.performTouchInput { doubleClick(Offset(width * 0.7f, height * 0.75f)) }
        regra.waitForIdle()
        assertEquals(null, apagados)
        barra.fechar()
        regra.mainClock.advanceTimeBy(1_000)
        // sobre o grifo ("Art. 129 - Todo empregado", começo da 1ª linha): apaga
        campo.performTouchInput { doubleClick(Offset(width * 0.12f, height * 0.25f)) }
        regra.waitForIdle()
        assertEquals(listOf(g), apagados)
        assertEquals("depois de apagar, nada fica selecionado", null, barra.selecao)
    }

    @Test
    fun grifoAcompanhaOTextoQuandoABaseMuda() {
        val g = Grifo(pontoId = 1, paragrafo = 1, inicio = 9, fim = 16, trecho = "período", cor = 0)
        // texto igual: fica onde estava
        val pars = listOf("## CLT", "Art. 130 período aquisitivo")
        assertEquals(9, posicionarGrifos(pars, listOf(g))[1]!!.single().inicio)
        // a base ganhou um parágrafo antes: o grifo é reencontrado pelo trecho
        val novos = listOf("## CLT", "Art. 129 - novo", "Art. 130 período aquisitivo")
        val pos = posicionarGrifos(novos, listOf(g))
        assertEquals(9, pos[2]!!.single().inicio)
        // trecho não existe mais: não aparece
        assertTrue(posicionarGrifos(listOf("## CLT", "texto todo diferente"), listOf(g)).isEmpty())
    }
}
