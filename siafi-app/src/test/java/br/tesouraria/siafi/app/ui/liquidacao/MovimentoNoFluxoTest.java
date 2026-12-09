package br.tesouraria.siafi.app.ui.liquidacao;

import javafx.scene.Node;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.app.ui.tema.Movimento;
import br.tesouraria.siafi.app.ui.tema.OpcaoMovimento;
import br.tesouraria.siafi.core.conexao.ConexaoController;
import br.tesouraria.siafi.core.conexao.LogErros;
import br.tesouraria.siafi.core.navegacao.ExecutorSiafi;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.fluxo.EntradaDh;
import br.tesouraria.siafi.dh.fluxo.Resumo;
import br.tesouraria.siafi.dh.preenchimento.ConfirmadorOrigem;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;
import br.tesouraria.siafi.dh.regras.TipoDespesa;
import br.tesouraria.siafi.dh.ui.JanelaController;
import br.tesouraria.siafi.dh.ui.JanelaController.LinhaStatus;
import br.tesouraria.siafi.dh.ui.JanelaController.Situacao;
import br.tesouraria.siafi.dh.ui.Etapa;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class MovimentoNoFluxoTest {
    private ExecutorSiafi executor;

    @AfterEach
    void religar() {
        Movimento.definirLigado(true);
        if (executor != null) executor.close();
    }

    private static final class SessaoFalsa implements ExecutorSiafi.Sessao {
        @Override public Navegador navegador() { return null; }
        @Override public boolean viva() { return true; }
        @Override public void close() {}
    }

    private static PedidoDh pedido() {
        return new PedidoDh(new NumeroNE(2026, 333), "2026NP000555", "11222333000181", "DINO", "DESCRICAO", "01",
                List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1), new BigDecimal("1500.00"))),
                LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 6));
    }

    private final OperacoesDh operacoes = new OperacoesDh() {
        @Override public String titulo(Navegador n) { return "Pagina"; }
        @Override public Resumo conferir(Navegador n, EntradaDh e, ConfirmadorOrigem c, Consumer<String> informar) {
            return new Resumo(pedido(), TipoDespesa.SERVICO, false, false, List.of());
        }
        @Override public List<ResultadoTela> preencher(Navegador n, Resumo r, Consumer<ResultadoTela> o) { return List.of(); }
    };

    private record Montagem(LiquidacaoPane fluxo, JanelaController estado, LiquidacaoController coordenador) {}

    private Montagem montar() throws Exception {
        assumeTrue(FxTeste.disponivel());
        JanelaController estado = new JanelaController();
        LiquidacaoPane fluxo = FxTeste.naThread(() -> new LiquidacaoPane(estado));
        executor = new ExecutorSiafi(SessaoFalsa::new);
        LiquidacaoController c = new LiquidacaoController(estado,
                () -> new ConexaoController.Mensagem(true, "ok"), executor, operacoes, fluxo, Runnable::run,
                new LogErros(Path.of("target", "erros-teste.log")));
        FxTeste.naThread(() -> { fluxo.ligar(c); return null; });
        return new Montagem(fluxo, estado, c);
    }

    private static void preencherFormulario(Montagem m) throws Exception {
        FxTeste.naThread(() -> {
            PedidoStep p = m.fluxo().pedidoNo();
            p.campo("ne").setText("333");
            p.campo("cnpj").setText("11222333000181");
            p.campo("apelido").setText("DINO");
            p.campo("ateste").setText("06/10/2026");
            p.linhas().get(0).nf().set("5070");
            p.linhas().get(0).emissao().set("01/10/2026");
            p.linhas().get(0).valor().set("1.500,00");
            return null;
        });
    }

    /** Roda o roteiro conectar → conferir e devolve o que se vê no fim (depois de as animações acabarem). */
    private String roteiro(boolean animacoes) throws Exception {
        Movimento.definirLigado(animacoes);
        Montagem m = montar();
        FxTeste.naThread(() -> m.coordenador().conectar()).get();
        preencherFormulario(m);
        FxTeste.naThread(() -> m.coordenador().conferir()).get();
        Thread.sleep(700);
        Node visivel = FxTeste.naThread(() -> m.fluxo().etapas().stream().filter(Node::isVisible).findFirst().orElseThrow());
        return FxTeste.naThread(() -> m.fluxo().etapaVisivel() + "|" + m.estado().estado() + "|"
                + m.fluxo().trilho().preenchimento() + "|" + visivel.getOpacity() + "|" + visivel.getTranslateY()
                + "|" + m.fluxo().conferirNo().texto().getText().length());
    }

    @Test
    void estadoNaoEsperaAAnimacao() throws Exception {
        Movimento.definirLigado(true);
        Montagem m = montar();
        FxTeste.naThread(() -> m.coordenador().conectar()).get();
        preencherFormulario(m);
        FxTeste.naThread(() -> m.coordenador().conferir()).get();
        // Sem esperar nenhuma animação: o estado já é o final.
        assertEquals(JanelaController.Estado.COM_RESUMO, m.estado().estado());
        assertEquals(Etapa.CONFERIR, m.estado().etapaAtual());
    }

    @Test
    void semAnimacaoMesmoResultadoVisivel() throws Exception {
        String com = roteiro(true);
        executor.close();
        executor = null;
        String sem = roteiro(false);
        assertEquals(com, sem);
        assertTrue(com.startsWith("CONFERIR|COM_RESUMO|0.6666"), com);
    }

    @Test
    void popAoConcluirTelaSoComMovimentoLigado() throws Exception {
        assumeTrue(FxTeste.disponivel());
        List<LinhaStatus> pendentes = new ArrayList<>();
        List<LinhaStatus> primeiraOk = new ArrayList<>();
        for (int i = 0; i < JanelaController.TELAS.size(); i++) {
            pendentes.add(new LinhaStatus(JanelaController.TELAS.get(i), Situacao.PENDENTE));
            primeiraOk.add(new LinhaStatus(JanelaController.TELAS.get(i), i == 0 ? Situacao.OK : Situacao.PENDENTE));
        }
        Movimento.definirLigado(true);
        PreencherStep ligada = FxTeste.naThread(PreencherStep::new);
        FxTeste.naThread(() -> { ligada.atualizar(pendentes, "", "", false); ligada.atualizar(primeiraOk, "", "", false); return null; });
        assertTrue(FxTeste.naThread(() -> ligada.pontoDaTela(0).getScaleX()) < 1.0, "o pop começa menor");
        assertEquals(1.0, FxTeste.naThread(() -> ligada.pontoDaTela(1).getScaleX()), 0);
        Movimento.definirLigado(false);
        PreencherStep desligada = FxTeste.naThread(PreencherStep::new);
        FxTeste.naThread(() -> { desligada.atualizar(pendentes, "", "", false); desligada.atualizar(primeiraOk, "", "", false); return null; });
        assertEquals(1.0, FxTeste.naThread(() -> desligada.pontoDaTela(0).getScaleX()), 0);
    }

    @Test
    void paradaNaoAnima() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(true);
        Trilho trilho = FxTeste.naThread(Trilho::new);
        FxTeste.naThread(() -> { trilho.definir(Etapa.PREENCHER, false); return null; });
        Thread.sleep(600);
        FxTeste.naThread(() -> { trilho.definir(Etapa.PREENCHER, true); return null; });
        assertEquals(1.0, FxTeste.naThread(trilho::preenchimento), 1e-9);
        Node bolhaAtiva = FxTeste.naThread(() -> trilho.passo(Etapa.PREENCHER).lookup(".bolha"));
        assertEquals(1.0, FxTeste.naThread(bolhaAtiva::getScaleX), 1e-9, "a parada não ganha animação");
        assertTrue(trilho.parou());
    }

    @Test
    void caixaReduzirAnimacoesDesligaMovimento() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(true);
        javafx.scene.control.CheckBox caixa = FxTeste.naThread(OpcaoMovimento::caixa);
        assertEquals("Reduzir animações", FxTeste.naThread(caixa::getText));
        assertFalse(FxTeste.naThread(caixa::isSelected));
        FxTeste.naThread(() -> { caixa.setSelected(true); return null; });
        assertFalse(Movimento.ligado());
        FxTeste.naThread(() -> { caixa.setSelected(false); return null; });
        assertTrue(Movimento.ligado());
        Movimento.definirLigado(false);
        assertTrue(FxTeste.naThread(() -> OpcaoMovimento.caixa().isSelected()), "reflete o estado atual");
    }
}
