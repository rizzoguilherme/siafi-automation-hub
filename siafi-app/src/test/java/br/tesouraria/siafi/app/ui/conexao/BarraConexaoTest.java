package br.tesouraria.siafi.app.ui.conexao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.core.conexao.ConexaoController.Mensagem;
import br.tesouraria.siafi.core.conexao.EstadoDoChrome;
import br.tesouraria.siafi.core.conexao.EstadoDoChrome.Chrome;
import br.tesouraria.siafi.core.conexao.EstadoDoChrome.Siafi;
import br.tesouraria.siafi.core.conexao.UltimaUg;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BarraConexaoTest {
    private EstadoDoChrome estado = EstadoDoChrome.FECHADO;
    private int leituras;
    private Supplier<Mensagem> abridor = () -> new Mensagem(true, "aberto");
    private final Deque<Runnable> fila = new ArrayDeque<>();

    @AfterEach
    void limpar() {
        UltimaUg.esquecer();
    }

    @BeforeEach
    void comJavaFx() {
        assumeTrue(FxTeste.disponivel(), "JavaFX sem tela indisponivel");
    }

    private BarraConexao nova() throws Exception {
        return FxTeste.naThread(() -> new BarraConexao(() -> { leituras++; return estado; }, () -> abridor.get(),
                fila::add, Runnable::run));
    }

    /** Roda, na thread da janela, o que a barra mandou para o fundo. */
    private void rodarFila() throws Exception {
        FxTeste.naThread(() -> {
            while (!fila.isEmpty()) fila.poll().run();
            return null;
        });
    }

    private void ler(BarraConexao barra) throws Exception {
        FxTeste.naThread(() -> { barra.atualizar(); return null; });
        rodarFila();
    }

    private static String textos(BarraConexao b) throws Exception {
        return FxTeste.naThread(() -> b.chrome().getText() + " | " + b.siafi().getText() + " | " + b.ug().getText());
    }

    @Test
    void mostraCadaEstadoDoChromeEDoSiafi() throws Exception {
        BarraConexao barra = nova();
        assertEquals("Chrome fechado | SIAFI fechado | UG ainda não lida", textos(barra));
        estado = new EstadoDoChrome(Chrome.ABERTO, Siafi.NO_LOGIN);
        ler(barra);
        assertEquals("Chrome aberto | SIAFI esperando o login | UG ainda não lida", textos(barra));
        estado = new EstadoDoChrome(Chrome.PORTA_DE_OUTRO_PROGRAMA, Siafi.FECHADO);
        ler(barra);
        assertTrue(textos(barra).startsWith("Chrome bloqueado por outro programa"), textos(barra));
    }

    @Test
    void mostraAUltimaUgLidaEAEsqueceQuandoOSiafiFecha() throws Exception {
        BarraConexao barra = nova();
        estado = new EstadoDoChrome(Chrome.ABERTO, Siafi.ABERTO);
        UltimaUg.lida("167777");
        ler(barra);
        assertTrue(textos(barra).contains("UG 167777 (lida às "), textos(barra));
        estado = new EstadoDoChrome(Chrome.ABERTO, Siafi.NO_LOGIN);
        ler(barra);
        assertTrue(textos(barra).endsWith("UG ainda não lida"), textos(barra));
    }

    @Test
    void naoEmpilhaLeiturasEnquantoUmaNaoVolta() throws Exception {
        BarraConexao barra = nova();
        FxTeste.naThread(() -> { barra.atualizar(); barra.atualizar(); barra.atualizar(); return null; });
        assertEquals(1, fila.size());
        rodarFila();
        assertEquals(1, leituras);
    }

    @Test
    void abrirChromeTravaOBotaoMostraAMensagemEASomeQuandoOSiafiAbre() throws Exception {
        BarraConexao barra = nova();
        FxTeste.naThread(() -> { barra.abrirChrome().fire(); barra.abrirChrome().fire(); return null; });
        assertEquals(1, fila.size(), "o segundo clique não abre outro Chrome");
        assertTrue(FxTeste.naThread(() -> barra.abrindoProperty().get() && barra.abrirChrome().isDisable()));
        rodarFila();
        assertFalse(FxTeste.naThread(() -> barra.abrirChrome().isDisable()));
        assertEquals(BarraConexao.TEXTO_CHROME_ABERTO, FxTeste.naThread(() -> barra.mensagem().getText()));
        estado = new EstadoDoChrome(Chrome.ABERTO, Siafi.ABERTO);
        ler(barra);
        assertFalse(FxTeste.naThread(() -> barra.mensagem().isManaged()));
    }

    @Test
    void falhaAoAbrirFicaNaTelaMesmoDepoisDaProximaLeitura() throws Exception {
        abridor = () -> new Mensagem(false, "Chrome não encontrado.");
        BarraConexao barra = nova();
        FxTeste.naThread(() -> { barra.abrirChrome().fire(); return null; });
        rodarFila();
        ler(barra);
        assertEquals("PAROU: Chrome não encontrado.", FxTeste.naThread(() -> barra.mensagem().getText()));
        assertTrue(FxTeste.naThread(() -> barra.mensagem().getStyleClass().contains("estado-parou")));
    }

    @Test
    void erroNaLeituraNaoTravaABarra() throws Exception {
        BarraConexao barra = FxTeste.naThread(() -> new BarraConexao(() -> { throw new IllegalStateException("x"); },
                () -> abridor.get(), fila::add, Runnable::run));
        ler(barra);
        FxTeste.naThread(() -> { barra.atualizar(); return null; });
        assertEquals(1, fila.size(), "a leitura seguinte ainda acontece");
    }
}
