package br.tesouraria.siafi.app.ui.liquidacao;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.app.ui.tema.Movimento;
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
import br.tesouraria.siafi.dh.ui.Etapa;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class LiquidacaoPaneTest {
    private ExecutorSiafi executor;

    @AfterEach
    void fechar() {
        Movimento.definirLigado(true);
        try {
            if (executor != null) executor.close();
        } catch (java.util.concurrent.RejectedExecutionException jaFechado) {
            // o teste de fechar a janela já fechou o executor
        }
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
        Movimento.definirLigado(false);
        JanelaController estado = new JanelaController();
        LiquidacaoPane fluxo = FxTeste.naThread(() -> new LiquidacaoPane(estado));
        executor = new ExecutorSiafi(SessaoFalsa::new);
        LiquidacaoController c = new LiquidacaoController(estado,
                () -> new ConexaoController.Mensagem(true, "ok"), executor, operacoes, fluxo, Runnable::run,
                new LogErros(Path.of("target", "erros-teste.log")));
        FxTeste.naThread(() -> { fluxo.ligar(c); return null; });
        return new Montagem(fluxo, estado, c);
    }

    private static void sincronizar(Montagem m) throws Exception {
        FxTeste.naThread(() -> { m.fluxo().estadoMudou(); return null; });
    }

    @Test
    void digitarNeECnpjMostraASugestaoDaOrigemEUsarPreencheOCampoNaJanelaMontada() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        var dhs = new br.tesouraria.siafi.dh.dados.InMemoryDhLancadaRepository();
        dhs.informarNp(dhs.registrarPreenchida(pedido()), "2026NP000777");
        JanelaController estado = new JanelaController();
        LiquidacaoPane fluxo = FxTeste.naThread(() -> new LiquidacaoPane(estado));
        executor = new ExecutorSiafi(SessaoFalsa::new);
        LiquidacaoController c = new LiquidacaoController(estado,
                () -> new ConexaoController.Mensagem(true, "ok"), executor, operacoes, fluxo, Runnable::run,
                new LogErros(Path.of("target", "erros-teste.log")), br.tesouraria.siafi.dh.dados.CredorRepository.semBanco(),
                br.tesouraria.siafi.dh.dados.NeRepository.semBanco(), dhs, Runnable::run);
        FxTeste.naThread(() -> { fluxo.ligar(c); return null; });
        // O formulário (e o botão Usar) só ficam editáveis depois de conectar.
        estado.iniciouConexao();
        estado.conectou();
        FxTeste.naThread(() -> { fluxo.estadoMudou(); return null; });
        var pedidoNo = fluxo.pedidoNo();

        FxTeste.naThread(() -> { pedidoNo.campo("ne").setText("333"); return null; });
        assertFalse(FxTeste.naThread(() -> pedidoNo.dicaOrigem().isVisible()), "só a NE: ainda não há sugestão");
        FxTeste.naThread(() -> { pedidoNo.campo("cnpj").setText("11222333000181"); return null; });
        assertTrue(FxTeste.naThread(() -> pedidoNo.dicaOrigem().isVisible()));
        assertTrue(FxTeste.naThread(() -> FxTeste.textos(pedidoNo.dicaOrigem())).contains("2026NP000777"));
        assertEquals("", FxTeste.naThread(() -> pedidoNo.campo("dhOrigem").getText()), "nunca preenche sozinha");

        FxTeste.naThread(() -> { pedidoNo.botaoUsarOrigem().fire(); return null; });
        assertEquals("2026NP000777", FxTeste.naThread(() -> pedidoNo.campo("dhOrigem").getText()));
        // O que o Usar põe no campo é aceito como DH de origem pelo formulário.
        FxTeste.naThread(() -> { pedidoNo.campo("apelido").setText("DINO"); pedidoNo.campo("ateste").setText("06/10/2026");
            pedidoNo.linhas().get(0).nf().set("5070"); pedidoNo.linhas().get(0).emissao().set("01/10/2026");
            pedidoNo.linhas().get(0).valor().set("1.500,00"); return null; });
        assertEquals("2026NP000777", FxTeste.naThread(() -> pedidoNo.lerEntrada().dhOrigem()));
        assertTrue(FxTeste.naThread(() -> pedidoNo.lerEntrada().validar().isEmpty()), "a entrada continua válida");
    }

    @Test
    void digitarUmaNeConhecidaPreencheOCnpjDoCredorNaJanelaMontada() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        var nes = new java.util.HashMap<String, br.tesouraria.siafi.dh.dados.NeRepository.NeLembrada>();
        nes.put("2026NE000333", new br.tesouraria.siafi.dh.dados.NeRepository.NeLembrada("2026NE000333", "99999999999999", "MATERIAL", "01",
                new BigDecimal("1500.00"), LocalDate.of(2026, 10, 10), "11222333000181"));
        br.tesouraria.siafi.dh.dados.NeRepository memoria = new br.tesouraria.siafi.dh.dados.NeRepository() {
            @Override public java.util.Optional<NeLembrada> ne(String ug, String numero) { return java.util.Optional.ofNullable(nes.get(numero)); }
            @Override public void salvar(NeLembrada ne) { nes.put(ne.ne(), ne); }
        };
        JanelaController estado = new JanelaController();
        LiquidacaoPane fluxo = FxTeste.naThread(() -> new LiquidacaoPane(estado));
        executor = new ExecutorSiafi(SessaoFalsa::new);
        LiquidacaoController c = new LiquidacaoController(estado,
                () -> new ConexaoController.Mensagem(true, "ok"), executor, operacoes, fluxo, Runnable::run,
                new LogErros(Path.of("target", "erros-teste.log")), br.tesouraria.siafi.dh.dados.CredorRepository.semBanco(), memoria,
                new br.tesouraria.siafi.dh.dados.InMemoryDhLancadaRepository(), Runnable::run);
        FxTeste.naThread(() -> { fluxo.ligar(c); return null; });
        estado.iniciouConexao();
        estado.conectou();
        FxTeste.naThread(() -> { fluxo.estadoMudou(); return null; });
        var pedidoNo = fluxo.pedidoNo();

        FxTeste.naThread(() -> { pedidoNo.campo("ne").setText("2026NE000333"); return null; });
        assertEquals("11.222.333/0001-81", FxTeste.naThread(() -> pedidoNo.campo("cnpj").getText()),
                "o credor da NE lido no CONNE, e não o CNPJ digitado numa vez");

        // Com um CNPJ já digitado, a NE conhecida não mexe nele.
        FxTeste.naThread(() -> { pedidoNo.limpar(); pedidoNo.campo("cnpj").setText("99888777000166");
            pedidoNo.campo("ne").setText("333"); return null; });
        assertEquals("99.888.777/0001-66", FxTeste.naThread(() -> pedidoNo.campo("cnpj").getText()));
    }

    @Test
    void etapaVisivelSegueOEstado() throws Exception {
        Montagem m = montar();
        sincronizar(m);
        assertEquals(Etapa.CONECTAR, FxTeste.naThread(m.fluxo()::etapaVisivel));
        m.estado().iniciouConexao(); m.estado().conectou(); sincronizar(m);
        assertEquals(Etapa.PEDIDO, FxTeste.naThread(m.fluxo()::etapaVisivel));
        m.estado().iniciouConferir(); m.estado().conferiu(); sincronizar(m);
        assertEquals(Etapa.CONFERIR, FxTeste.naThread(m.fluxo()::etapaVisivel));
        m.estado().iniciouPreencher(); sincronizar(m);
        assertEquals(Etapa.PREENCHER, FxTeste.naThread(m.fluxo()::etapaVisivel));
        assertEquals(Etapa.PREENCHER, FxTeste.naThread(() -> m.fluxo().trilho().etapaAtual()));
    }

    @Test
    void soUmaEtapaFicaVisivelPorVez() throws Exception {
        Montagem m = montar();
        m.estado().iniciouConexao(); m.estado().conectou(); sincronizar(m);
        long visiveis = FxTeste.naThread(() -> m.fluxo().etapas().stream().filter(n -> n.isVisible()).count());
        assertEquals(1, visiveis);
    }

    @Test
    void botoesDoRodapeSoQuandoPermitido() throws Exception {
        Montagem m = montar();
        m.estado().iniciouConexao(); m.estado().conectou(); sincronizar(m);
        assertTrue(FxTeste.naThread(() -> m.fluxo().botaoConferir().isVisible() && !m.fluxo().botaoConferir().isDisable()));
        assertFalse(FxTeste.naThread(() -> m.fluxo().botaoPreencher().isVisible()));
        m.estado().iniciouConferir(); m.estado().conferiu(); sincronizar(m);
        assertTrue(FxTeste.naThread(() -> m.fluxo().botaoPreencher().isVisible() && !m.fluxo().botaoPreencher().isDisable()));
        assertTrue(FxTeste.naThread(() -> m.fluxo().botaoVoltar().isVisible()));
        m.estado().iniciouPreencher(); sincronizar(m);
        assertTrue(FxTeste.naThread(() -> m.fluxo().botaoNovaDh().isVisible() && m.fluxo().botaoNovaDh().isDisable()));
        m.estado().concluiu(); sincronizar(m);
        assertFalse(FxTeste.naThread(() -> m.fluxo().botaoNovaDh().isDisable()));
    }

    @Test
    void botaoVoltarAConexaoLevaAEtapaConectarMantendoOFormularioELimpaOAviso() throws Exception {
        Montagem m = montar();
        m.coordenador().conectar().get();
        preencherFormulario(m);
        sincronizar(m);
        assertTrue(FxTeste.naThread(() -> m.fluxo().botaoReconectar().isVisible()));
        FxTeste.naThread(() -> { m.fluxo().botaoReconectar().fire(); return null; });
        assertEquals(JanelaController.Estado.DESCONECTADA, m.estado().estado());
        assertEquals(Etapa.CONECTAR, FxTeste.naThread(m.fluxo()::etapaVisivel));
        assertFalse(FxTeste.naThread(() -> m.fluxo().botaoReconectar().isVisible()));
        assertEquals("333", FxTeste.naThread(() -> m.fluxo().pedidoNo().campo("ne").getText()));
    }

    @Test
    void avisoDoRodapeApareceEApagaComTextoVazio() throws Exception {
        Montagem m = montar();
        FxTeste.naThread(() -> {
            m.fluxo().avisoRodape("A ferramenta não está conectada ao Chrome.", LiquidacaoView.Tom.ERRO);
            return null;
        });
        assertTrue(FxTeste.naThread(() -> m.fluxo().avisoRodape().isVisible()));
        FxTeste.naThread(() -> { m.fluxo().avisoRodape("", LiquidacaoView.Tom.NEUTRO); return null; });
        assertFalse(FxTeste.naThread(() -> m.fluxo().avisoRodape().isVisible()));
    }

    @Test
    void voltarDeConferirParaPedidoApagaOResumo() throws Exception {
        Montagem m = montar();
        m.coordenador().conectar().get();
        preencherFormulario(m);
        FxTeste.naThread(() -> m.coordenador().conferir()).get();
        assertEquals(JanelaController.Estado.COM_RESUMO, m.estado().estado());
        FxTeste.naThread(() -> { m.fluxo().botaoVoltar().fire(); return null; });
        assertEquals(JanelaController.Estado.CONECTADA, m.estado().estado());
        assertEquals(Etapa.PEDIDO, FxTeste.naThread(m.fluxo()::etapaVisivel));
        assertEquals("", FxTeste.naThread(() -> m.fluxo().conferirNo().texto().getText()));
    }

    @Test
    void preencherPedeConfirmacaoComOTextoDoSpec() throws Exception {
        Montagem m = montar();
        m.coordenador().conectar().get();
        preencherFormulario(m);
        FxTeste.naThread(() -> m.coordenador().conferir()).get();
        assertEquals(JanelaController.Estado.COM_RESUMO, m.estado().estado());
        FxTeste.naThread(() -> { m.fluxo().botaoPreencher().fire(); return null; });
        assertTrue(FxTeste.naThread(m.fluxo().painelAviso()::aberto));
        String textos = FxTeste.naThread(() -> FxTeste.textos(m.fluxo().painelAviso()));
        assertTrue(textos.contains("A ferramenta vai escrever no SIAFI e parar no Pré-Doc."), textos);
        assertTrue(textos.contains("Deixe só UMA aba aberta no Chrome da ferramenta."), textos);
        FxTeste.naThread(() -> { m.fluxo().painelAviso().fecharComPadrao(); return null; });
        assertEquals(JanelaController.Estado.COM_RESUMO, m.estado().estado(), "Cancelar não preenche");
    }

    @Test
    void fecharSemPreenchimentoFechaNaHora() throws Exception {
        Montagem m = montar();
        int[] fechou = {0};
        FxTeste.naThread(() -> { m.fluxo().tentarFechar(() -> fechou[0]++); return null; });
        assertEquals(1, fechou[0]);
    }

    @Test
    void fecharPreenchendoPedeConfirmacao() throws Exception {
        Montagem m = montar();
        m.estado().iniciouConexao(); m.estado().conectou();
        m.estado().iniciouConferir(); m.estado().conferiu(); m.estado().iniciouPreencher();
        int[] fechou = {0};
        FxTeste.naThread(() -> { m.fluxo().tentarFechar(() -> fechou[0]++); return null; });
        assertEquals(0, fechou[0]);
        assertTrue(FxTeste.naThread(m.fluxo().painelAviso()::aberto));
        FxTeste.naThread(() -> { m.fluxo().painelAviso().botoes().get(0).fire(); return null; });
        assertEquals(1, fechou[0]);
    }

    @Test
    void capturaDeCadaEtapaEDaParada() throws Exception {
        Montagem m = montar();
        FxTeste.naThread(() -> { m.fluxo().setPrefSize(960, 640); m.fluxo().estadoMudou(); return null; });
        FxTeste.capturar(m.fluxo(), Path.of("target", "visual", "fluxo-1-conectar.png"));
        m.estado().iniciouConexao(); m.estado().conectou(); sincronizar(m);
        FxTeste.capturar(m.fluxo(), Path.of("target", "visual", "fluxo-2-pedido.png"));
        m.estado().iniciouConferir(); m.estado().conferiu(); sincronizar(m);
        FxTeste.naThread(() -> { m.fluxo().resumoPronto(new Resumo(pedido(), TipoDespesa.SERVICO, false, false,
                List.of("Aviso de teste")), List.of()); return null; });
        FxTeste.capturar(m.fluxo(), Path.of("target", "visual", "fluxo-3-conferir.png"));
        m.estado().iniciouPreencher();
        m.estado().telaConcluida(new ResultadoTela("Copiar de", List.of()));
        sincronizar(m);
        m.estado().parou("Dados Básicos", "ER0001 Código inválido. Verifique o campo e tente de novo.");
        sincronizar(m);
        Path png = Path.of("target", "visual", "fluxo-4-parou.png");
        FxTeste.capturar(m.fluxo(), png);
        assertTrue(Files.size(png) > 0);
    }

    @Test
    void paradaNoConferirApareceNoPedido() throws Exception {
        Montagem m = montar();
        m.estado().iniciouConexao(); m.estado().conectou(); m.estado().iniciouConferir();
        m.estado().parou("NE com mais de um subelemento: ainda não suportado.", "");
        sincronizar(m);
        assertEquals(Etapa.PEDIDO, FxTeste.naThread(m.fluxo()::etapaVisivel));
        assertTrue(FxTeste.naThread(() -> m.fluxo().faixaParada().isVisible()));
        String texto = FxTeste.naThread(() -> m.fluxo().faixaParada().getText());
        assertTrue(texto.startsWith("PAROU: NE com mais de um subelemento"), texto);
        assertTrue(texto.contains("Nada foi repetido. Confira a tela do SIAFI antes de qualquer outra ação."), texto);
        FxTeste.naThread(() -> { m.fluxo().setPrefSize(960, 640); return null; });
        FxTeste.capturar(m.fluxo(), Path.of("target", "visual", "fluxo-parada-no-pedido.png"));
    }

    @Test
    void paradaSemEfeitoNoPreencherApareceNoConferir() throws Exception {
        Montagem m = montar();
        m.estado().iniciouConexao(); m.estado().conectou(); m.estado().iniciouConferir(); m.estado().conferiu();
        m.estado().iniciouPreencher();
        m.estado().parou("Há outra aba aberta no Chrome da ferramenta.", "", true);
        sincronizar(m);
        assertEquals(Etapa.CONFERIR, FxTeste.naThread(m.fluxo()::etapaVisivel));
        assertTrue(FxTeste.naThread(() -> m.fluxo().faixaParada().isVisible()));
        assertTrue(FxTeste.naThread(() -> m.fluxo().faixaParada().getText()).contains("outra aba"));
    }

    @Test
    void sessaoPerdidaNoPreencherAvisaDasTelasJaTocadas() throws Exception {
        Montagem m = montar();
        m.estado().iniciouConexao(); m.estado().conectou(); m.estado().iniciouConferir(); m.estado().conferiu();
        m.estado().iniciouPreencher();
        m.estado().telaConcluida(new ResultadoTela("Copiar de", List.of()));
        m.estado().sessaoPerdida("A sessão com o Chrome caiu.");
        sincronizar(m);
        assertEquals(Etapa.CONECTAR, FxTeste.naThread(m.fluxo()::etapaVisivel));
        String texto = FxTeste.naThread(() -> m.fluxo().faixaParada().getText());
        assertTrue(texto.contains("A sessão com o Chrome caiu."), texto);
        assertTrue(texto.contains("Copiar de") && texto.contains("rascunho"), texto);
    }

    @Test
    void semParadaAFaixaFicaEscondidaENoPreencherQuemMostraEAEtapa() throws Exception {
        Montagem m = montar();
        sincronizar(m);
        assertFalse(FxTeste.naThread(() -> m.fluxo().faixaParada().isVisible()));
        m.estado().iniciouConexao(); m.estado().conectou(); m.estado().iniciouConferir(); m.estado().conferiu();
        m.estado().iniciouPreencher(); m.estado().parou("Dados Básicos", "ER0001");
        sincronizar(m);
        assertFalse(FxTeste.naThread(() -> m.fluxo().faixaParada().isVisible()), "a etapa 4 já mostra a parada");
    }

    @Test
    void conteudoAtrasDoPainelFicaInertePeloTeclado() throws Exception {
        Montagem m = montar();
        assertFalse(FxTeste.naThread(() -> m.fluxo().conteudo().isDisable()));
        FxTeste.naThread(() -> { m.fluxo().painelAviso().perguntar("T", "c", List.of("OK", "Cancelar"), 1, i -> {}); return null; });
        assertTrue(FxTeste.naThread(() -> m.fluxo().conteudo().isDisable()));
        FxTeste.naThread(() -> { m.fluxo().painelAviso().fecharComPadrao(); return null; });
        assertFalse(FxTeste.naThread(() -> m.fluxo().conteudo().isDisable()));
    }

    @Test
    void naoPodeSairEnquantoAlgoRodaOuHaPergunta() throws Exception {
        Montagem m = montar();
        sincronizar(m);
        assertFalse(FxTeste.naThread(() -> m.fluxo().naoPodeSairProperty().get()));
        m.estado().iniciouConexao(); sincronizar(m);
        assertTrue(FxTeste.naThread(() -> m.fluxo().naoPodeSairProperty().get()), "conectando");
        m.estado().conectou(); sincronizar(m);
        assertFalse(FxTeste.naThread(() -> m.fluxo().naoPodeSairProperty().get()));
        m.estado().iniciouConferir(); sincronizar(m);
        assertTrue(FxTeste.naThread(() -> m.fluxo().naoPodeSairProperty().get()), "conferindo");
        m.estado().conferiu(); sincronizar(m);
        assertFalse(FxTeste.naThread(() -> m.fluxo().naoPodeSairProperty().get()));
        m.estado().iniciouPreencher(); sincronizar(m);
        assertTrue(FxTeste.naThread(() -> m.fluxo().naoPodeSairProperty().get()), "preenchendo");
        m.estado().concluiu(); sincronizar(m);
        assertFalse(FxTeste.naThread(() -> m.fluxo().naoPodeSairProperty().get()), "concluída: pode voltar ao menu");
        FxTeste.naThread(() -> { m.fluxo().painelAviso().perguntar("T", "c", List.of("OK"), 0, i -> {}); return null; });
        assertTrue(FxTeste.naThread(() -> m.fluxo().naoPodeSairProperty().get()), "pergunta aberta");
        FxTeste.naThread(() -> { m.fluxo().painelAviso().fecharComPadrao(); return null; });
        FxTeste.naThread(() -> { m.fluxo().conexaoOcupada(true); return null; });
        assertTrue(FxTeste.naThread(() -> m.fluxo().naoPodeSairProperty().get()), "Chrome abrindo");
        FxTeste.naThread(() -> { m.fluxo().conexaoOcupada(false); return null; });
        assertFalse(FxTeste.naThread(() -> m.fluxo().naoPodeSairProperty().get()));
    }
}
