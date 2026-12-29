package app.revisatrt

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Grifo de ponta a ponta na tela real do ponto, com o gesto de toque longo
 * (Android 8.1 no simulador: sem a lupa de seleção, que o Robolectric não desenha).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [27], qualifiers = "w411dp-h891dp-xxhdpi")
class GrifoNaTelaTest {
    @get:Rule
    val regra = createAndroidComposeRule<MainActivity>()

    private fun esperar(texto: String) = regra.waitUntil(15_000) {
        regra.onAllNodes(hasText(texto, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun grifarNaTelaDoPonto() {
        val repo = (regra.activity.application as RevisaApp).repo
        runBlocking { repo.sincronizarBase() }
        esperar("Direito do Trabalho")
        regra.onNodeWithText("Direito do Trabalho").performClick()
        esperar("Nunca revisados")
        regra.onNodeWithText("CLT, arts. 129 a 145", substring = true).performClick()
        esperar("O que a FCC cobra")
        regra.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Art. 129 - Todo empregado", substring = true))
        regra.waitForIdle()

        // toque longo sobre o texto do Art. 129
        regra.onNodeWithText("Art. 129 - Todo empregado", substring = true)
            .performTouchInput { longClick(Offset(width * 0.55f, height * 0.25f)) }
        regra.waitForIdle()
        regra.mainClock.advanceTimeBy(1_500)
        regra.waitForIdle()
        captureScreenRoboImage("../docs/capturas/15-barra-grifo-na-tela.png")
        regra.onNodeWithContentDescription("Grifar em Vermelho").performClick()
        regra.waitForIdle()

        val ponto = runBlocking { repo.dao.todosPontos().first { it.chave == "trabalho-1" } }
        val grifos = runBlocking { repo.dao.grifosDo(ponto.id).first() }
        assertEquals(1, grifos.size)
        assertEquals(3, grifos.single().cor) // Vermelho
        assertTrue("trecho deveria vir do Art. 129: ${grifos.single().trecho}",
            "Art. 129 - Todo empregado terá direito anualmente ao gozo de um período de férias, sem prejuízo da remuneração."
                .contains(grifos.single().trecho))
        regra.waitUntil(5_000) { regra.onAllNodes(hasText("Trechos grifados (1)")).fetchSemanticsNodes().isNotEmpty() }
        captureScreenRoboImage("../docs/capturas/16-grifo-feito-na-tela.png")

        // dois toques sobre o trecho grifado: o grifo some
        regra.mainClock.advanceTimeBy(1_000)
        regra.onNodeWithText("Art. 129 - Todo empregado", substring = true)
            .performTouchInput { doubleClick(Offset(width * 0.55f, height * 0.25f)) }
        regra.waitForIdle()
        regra.waitUntil(5_000) { runBlocking { repo.dao.grifosDo(ponto.id).first() }.isEmpty() }
        regra.waitUntil(5_000) { regra.onAllNodes(hasText("Grifo removido")).fetchSemanticsNodes().isNotEmpty() }
        captureScreenRoboImage("../docs/capturas/18-grifo-apagado-com-dois-toques.png")
    }
}
