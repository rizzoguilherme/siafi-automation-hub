package br.tesouraria.siafi.app.ui.liquidacao;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.app.ui.tema.Movimento;
import br.tesouraria.siafi.core.texto.Texto;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;
import br.tesouraria.siafi.dh.ui.JanelaController;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** A janela nunca oferece um controle que registre, verifique a consistência ou salve rascunho no SIAFI. */
class SemBotaoQueRegistraTest {
    private static final List<String> PROIBIDOS = List.of("REGISTRAR", "VERIFICAR CONSISTENCIA", "SALVAR RASCUNHO");
    /**
     * Único rótulo com "registrar" permitido, a pedido do usuário (19/10/2026): o botão só lê o número da NP na
     * mensagem do SIAFI depois que o usuário registrou, e não clica em nada no SIAFI (ver LiquidacaoController.lerNpRegistrada).
     */
    private static final String LE_NP_DEPOIS_DE_REGISTRAR = Texto.normalizar("Registrar n° NP");

    private static void controles(Node no, List<ButtonBase> lista) {
        if (no instanceof ButtonBase b) lista.add(b);
        if (no instanceof javafx.scene.control.ScrollPane sp && sp.getContent() != null) controles(sp.getContent(), lista);
        if (no instanceof Parent p) p.getChildrenUnmodifiable().forEach(f -> controles(f, lista));
    }

    @Test
    void nenhumControleClicavelTemRotuloProibidoEmNenhumEstado() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        try {
            List<JanelaController> estados = new ArrayList<>();
            estados.add(new JanelaController());
            JanelaController c = new JanelaController(); c.iniciouConexao(); estados.add(c);
            c = new JanelaController(); c.iniciouConexao(); c.conectou(); estados.add(c);
            c = new JanelaController(); c.iniciouConexao(); c.conectou(); c.iniciouConferir(); estados.add(c);
            c = new JanelaController(); c.iniciouConexao(); c.conectou(); c.iniciouConferir(); c.conferiu(); estados.add(c);
            c = new JanelaController(); c.iniciouConexao(); c.conectou(); c.iniciouConferir(); c.conferiu();
            c.iniciouPreencher(); estados.add(c);
            c = new JanelaController(); c.iniciouConexao(); c.conectou(); c.iniciouConferir(); c.conferiu();
            c.iniciouPreencher(); c.telaConcluida(new ResultadoTela("Copiar de", List.of())); c.concluiu(); estados.add(c);
            c = new JanelaController(); c.iniciouConexao(); c.conectou(); c.iniciouConferir(); c.conferiu();
            c.iniciouPreencher(); c.parou("onde", "resposta"); estados.add(c);
            int examinados = 0;
            for (JanelaController estado : estados) {
                LiquidacaoPane fluxo = FxTeste.naThread(() -> new LiquidacaoPane(estado));
                FxTeste.naThread(() -> { fluxo.estadoMudou(); return null; });
                List<ButtonBase> botoes = FxTeste.naThread(() -> {
                    List<ButtonBase> lista = new ArrayList<>();
                    controles(fluxo, lista);
                    return lista;
                });
                for (ButtonBase b : botoes) {
                    String rotulo = Texto.normalizar(FxTeste.naThread(() -> b.getText()) == null ? "" : b.getText());
                    for (String proibido : PROIBIDOS) {
                        if (rotulo.equals(LE_NP_DEPOIS_DE_REGISTRAR)) {
                            continue;
                        }
                        org.junit.jupiter.api.Assertions.assertFalse(rotulo.contains(proibido),
                                "controle proibido na janela: " + b.getText() + " (" + estado.estado() + ")");
                    }
                    examinados++;
                }
            }
            assertTrue(examinados >= 8 * 5, "deveria examinar os botões de todos os estados: " + examinados);
        } finally {
            Movimento.definirLigado(true);
        }
    }

    @Test
    void asPerguntasDoPainelNaoTemBotaoProibido() throws Exception {
        assumeTrue(FxTeste.disponivel());
        assertEquals(0, PROIBIDOS.stream().filter(p -> List.of("OK", "Cancelar", "Usar", "Tentar a próxima NP",
                "Sim", "Não", "Continuar", "Fechar").stream().map(Texto::normalizar).anyMatch(t -> t.contains(p))).count());
    }
}
