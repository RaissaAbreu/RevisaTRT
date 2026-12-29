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
import androidx.compose.ui.geometry.Offset
import app.revisatrt.data.Grifo
import app.revisatrt.ui.screens.BarraGrifo
import app.revisatrt.ui.screens.BarraAcoesGrifo
import app.revisatrt.ui.screens.ParagrafoGrifavel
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
                ParagrafoGrifavel(0, art, emptyList(), barra)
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
        val (s, cor) = grifado!!
        // o trecho grifado é exatamente o que está nessa posição do texto
        assertEquals(art.substring(s.inicio, s.fim), s.trecho)
        assertTrue("trecho inesperado: ${s.trecho}", s.trecho.isNotBlank() && s.trecho in art)
        assertEquals(1, cor) // Verde
        assertTrue(barra.selecao == null) // barra fechada
        regra.onNodeWithContentDescription("Grifar em Verde").assertDoesNotExist()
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
