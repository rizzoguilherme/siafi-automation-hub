package br.tesouraria.siafi.app.ui.liquidacao;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import br.tesouraria.siafi.core.conexao.ConexaoController;
import br.tesouraria.siafi.core.conexao.LogErros;
import br.tesouraria.siafi.core.navegacao.ExecutorSiafi;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.navegacao.SessaoIndisponivelException;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.fluxo.EntradaDh;
import br.tesouraria.siafi.dh.fluxo.Resumo;
import br.tesouraria.siafi.dh.preenchimento.CanceladoPeloUsuarioException;
import br.tesouraria.siafi.dh.preenchimento.ConfirmadorOrigem;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;
import br.tesouraria.siafi.dh.regras.TipoDespesa;
import br.tesouraria.siafi.dh.ui.JanelaController;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidacaoControllerTest {
    @TempDir
    Path dir;

    private final List<String> chamadas = new ArrayList<>();
    private final List<String> mensagens = new ArrayList<>();
    private JanelaController estado;
    private ExecutorSiafi executor;
    private LiquidacaoController coordenador;
    private RuntimeException erroDoConferir;
    private RuntimeException erroDoPreencher;
    private int conferirChamadas;
    private int preencherChamadas;
    private int retomarChamadas;
    private boolean cliquePendente;
    private RuntimeException erroDoRetomar;
    private boolean respostaDoPreencher = true;
    private IllegalArgumentException entradaInvalida;
    private java.util.function.Supplier<EntradaDh> entradaDoTeste;
    private boolean naoOptante;
    private int pedidosDeConfirmacao;
    private boolean confirmacaoManual;
    private Consumer<Boolean> respostaPendente;
    private Runnable antesDeResponder;
    private java.util.function.Supplier<ConexaoController.Mensagem> abridor = () -> new ConexaoController.Mensagem(true, "Chrome aberto.");
    private int aberturasDeChrome;
    private ConfirmadorOrigem confirmadorDoTeste = ConfirmadorOrigem.SEMPRE_USAR;

    private static PedidoDh pedido() {
        return new PedidoDh(new NumeroNE(2026, 333), "2026NP000555", "11222333000181", "DINO", "DESCRICAO", "01",
                List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1), new BigDecimal("1500.00"))),
                LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 6));
    }

    private final java.util.Map<String, String> apelidosLembrados = new java.util.HashMap<>();
    private boolean bancoFalha;
    private final java.util.Map<String, br.tesouraria.siafi.dh.dados.NeRepository.NeLembrada> nesLembradas = new java.util.HashMap<>();
    private final java.util.Map<String, String> nomesLembrados = new java.util.HashMap<>();
    private final br.tesouraria.siafi.dh.dados.NeRepository nes = new br.tesouraria.siafi.dh.dados.NeRepository() {
        @Override public java.util.Optional<NeLembrada> ne(String ug, String numero) {
            if (bancoFalha) throw new IllegalStateException("banco");
            return java.util.Optional.ofNullable(nesLembradas.get(numero));
        }
        @Override public void salvar(NeLembrada ne) {
            if (bancoFalha) throw new IllegalStateException("banco");
            nesLembradas.put(ne.ne(), ne);
        }
    };
    private final br.tesouraria.siafi.dh.dados.CredorRepository credores = new br.tesouraria.siafi.dh.dados.CredorRepository() {
        @Override public void salvarNome(String cnpj, String nome) {
            if (bancoFalha) throw new IllegalStateException("banco");
            nomesLembrados.put(cnpj, nome);
        }
        @Override public java.util.Optional<String> nome(String cnpj) {
            return java.util.Optional.ofNullable(nomesLembrados.get(cnpj));
        }
        @Override public java.util.Optional<String> apelido(String cnpj) {
            if (bancoFalha) throw new IllegalStateException("banco");
            return java.util.Optional.ofNullable(apelidosLembrados.get(cnpj));
        }
        @Override public void salvarApelido(String cnpj, String apelido) {
            if (bancoFalha) throw new IllegalStateException("banco");
            apelidosLembrados.put(cnpj, apelido);
        }
    };

    private Resumo ultimoResumo;
    private br.tesouraria.siafi.dh.dados.DhLancadaRepository dhsLancadas = new br.tesouraria.siafi.dh.dados.InMemoryDhLancadaRepository();
    private Resumo.Leitura leituraDoResumo =
            new Resumo.Leitura(new BigDecimal("2500.00"), "11222333000181", "DINO TRANSPORTES LTDA");

    private Resumo resumo() {
        return new Resumo(pedido(), TipoDespesa.SERVICO, false, false, List.of(), leituraDoResumo);
    }

    private final LiquidacaoView vista = new LiquidacaoView() {
        @Override public EntradaDh lerEntrada() {
            if (entradaInvalida != null) throw entradaInvalida;
            if (entradaDoTeste != null) return entradaDoTeste.get();
            return EntradaDh.deTextos("333", "", "11222333000181", "DINO", "", "", "06/10/2026",
                    List.<String[]>of(new String[] {"5070", "01/10/2026", "1.500,00"}));
        }
        @Override public boolean naoOptante() { return naoOptante; }
        @Override public void confirmarEdicao() { chamadas.add("confirmarEdicao"); }
        @Override public void limparFormulario() { chamadas.add("limparFormulario"); }
        @Override public void mensagemEntrada(String texto, Tom tom) { mensagens.add("entrada:" + tom + ":" + texto); }
        @Override public void mensagemConexao(String texto, Tom tom) { mensagens.add("conexao:" + tom + ":" + texto); }
        @Override public void mostrarNeLembrada(String ne, String texto) { chamadas.add("ne:" + ne + ":" + texto); }
        @Override public void sugerirApelido(String cnpj, String apelido) { chamadas.add("sugerir:" + cnpj + ":" + apelido); }
        @Override public void sugerirOrigem(String ne, String cnpj, String np) { chamadas.add("origem:" + ne + ":" + cnpj + ":" + np); }
        @Override public void sugerirCnpj(String ne, String cnpj) { chamadas.add("cnpj:" + ne + ":" + cnpj); }
        @Override public void avisoRodape(String texto, Tom tom) { mensagens.add("rodape:" + tom + ":" + texto); }
        @Override public void resumoAoVivo(String linha) { chamadas.add("aoVivo:" + linha); }
        @Override public void resumoPronto(Resumo r, List<String> leitura) { ultimoResumo = r; chamadas.add("resumoPronto"); }
        @Override public void limparResumo() { chamadas.add("limparResumo"); }
        @Override public void detalheDeTela(String texto) { chamadas.add("detalhe:" + texto); }
        @Override public void limparDetalhes() { chamadas.add("limparDetalhes"); }
        @Override public void estadoMudou() { chamadas.add("estadoMudou"); }
        @Override public void conexaoOcupada(boolean ocupada) { chamadas.add("conexaoOcupada:" + ocupada); }
        @Override public void pedirConfirmacaoDoPreencher(Consumer<Boolean> resposta) {
            pedidosDeConfirmacao++;
            if (confirmacaoManual) { respostaPendente = resposta; return; }
            if (antesDeResponder != null) antesDeResponder.run();
            resposta.accept(respostaDoPreencher);
        }
        @Override public ConfirmadorOrigem confirmador() { return confirmadorDoTeste; }
        @Override public void mensagemRegistro(String texto, Tom tom) { mensagens.add("registro:" + tom + ":" + texto); }
        @Override public void perguntar(String titulo, String corpo, List<String> botoes, int padrao,
                                        Consumer<Integer> resposta) {
            perguntas.add(titulo + ":" + corpo);
            resposta.accept(respostaDaPergunta);
        }
    };
    private final List<String> perguntas = new ArrayList<>();
    private int respostaDaPergunta;
    private java.util.Optional<String> npNaMensagem = java.util.Optional.empty();
    private String origemPedida;

    private final OperacoesDh operacoes = new OperacoesDh() {
        @Override public String titulo(Navegador n) { return "Pagina de teste"; }
        @Override public Resumo conferir(Navegador n, EntradaDh e, ConfirmadorOrigem c, Consumer<String> informar) {
            conferirChamadas++;
            informar.accept("lendo conne");
            if (erroDoConferir != null) throw erroDoConferir;
            return resumo();
        }
        @Override public List<ResultadoTela> preencher(Navegador n, Resumo r, Consumer<ResultadoTela> observador) {
            preencherChamadas++;
            observador.accept(new ResultadoTela("Copiar de", List.of()));
            if (erroDoPreencher != null) throw erroDoPreencher;
            return List.of();
        }
        @Override public boolean podeRetomar() { return cliquePendente; }
        @Override public List<ResultadoTela> retomar() {
            retomarChamadas++;
            if (erroDoRetomar != null) throw erroDoRetomar;
            cliquePendente = false;
            return List.of();
        }
        @Override public java.util.Optional<String> npRegistrada(Navegador n, String origem) {
            origemPedida = origem;
            return npNaMensagem;
        }
    };

    private static final class SessaoFalsa implements ExecutorSiafi.Sessao {
        @Override public Navegador navegador() { return null; }
        @Override public boolean viva() { return true; }
        @Override public void close() {}
    }

    @BeforeEach
    void montar() {
        estado = new JanelaController();
        executor = new ExecutorSiafi(SessaoFalsa::new);
        coordenador = new LiquidacaoController(estado,
                () -> { aberturasDeChrome++; return abridor.get(); }, executor, operacoes, vista,
                Runnable::run, new LogErros(dir.resolve("erros.log")), credores, nes, dhsLancadas, Runnable::run);
    }

    @AfterEach
    void fechar() {
        executor.close();
    }

    private void conectada() throws Exception {
        coordenador.conectar().get();
        assertEquals(JanelaController.Estado.CONECTADA, estado.estado());
    }

    private void comResumo() throws Exception {
        conectada();
        coordenador.conferir().get();
        assertEquals(JanelaController.Estado.COM_RESUMO, estado.estado());
    }

    @Test
    void conectarComSucessoMostraAPagina() throws Exception {
        conectada();
        assertTrue(mensagens.contains("conexao:OK:Conectado. Página: Pagina de teste"), mensagens.toString());
    }

    @Test
    void conectarQuePerdeASessaoVoltaADesconectada() throws Exception {
        executor.close();
        executor = new ExecutorSiafi(() -> { throw new ParadaNoSiafiException("O Chrome da ferramenta não está aberto.", null); });
        coordenador = new LiquidacaoController(estado, () -> new ConexaoController.Mensagem(true, "x"), executor,
                operacoes, vista, Runnable::run, new LogErros(dir.resolve("erros.log")));
        coordenador.conectar().get();
        assertEquals(JanelaController.Estado.DESCONECTADA, estado.estado());
        assertTrue(mensagens.stream().anyMatch(m -> m.startsWith("conexao:ERRO:PAROU:")), mensagens.toString());
    }

    @Test
    void entradaInvalidaRecusaAntesDoSiafi() throws Exception {
        conectada();
        entradaInvalida = new IllegalArgumentException("NE inválida");
        coordenador.conferir().get();
        assertEquals(0, conferirChamadas);
        assertEquals(JanelaController.Estado.CONECTADA, estado.estado());
        assertTrue(mensagens.contains("entrada:ERRO:NE inválida"), mensagens.toString());
    }

    @Test
    void conferirComSucessoVaiParaComResumo() throws Exception {
        comResumo();
        assertEquals(1, conferirChamadas);
        assertTrue(chamadas.contains("resumoPronto"));
        assertTrue(chamadas.contains("aoVivo:lendo conne"));
    }

    @Test
    void canceladoPeloUsuarioVoltaParaConectada() throws Exception {
        conectada();
        erroDoConferir = new CanceladoPeloUsuarioException();
        coordenador.conferir().get();
        assertEquals(JanelaController.Estado.CONECTADA, estado.estado());
        assertTrue(mensagens.stream().anyMatch(m -> m.startsWith("entrada:NEUTRO:")), mensagens.toString());
    }

    @Test
    void sessaoIndisponivelVoltaParaDesconectadaMantendoOFormulario() throws Exception {
        conectada();
        erroDoConferir = new SessaoIndisponivelException("A sessão caiu.", null);
        coordenador.conferir().get();
        assertEquals(JanelaController.Estado.DESCONECTADA, estado.estado());
        assertTrue(mensagens.stream().anyMatch(m -> m.contains("Clique em \"Abrir Chrome\" e depois em \"Conectar\". O que você digitou foi mantido.")),
                mensagens.toString());
        assertFalse(chamadas.contains("limparFormulario"));
    }

    @Test
    void cnpjCompletoSugereOApelidoQueOsDadosLocaisLembram() {
        apelidosLembrados.put("11222333000181", "ACME");
        coordenador.cnpjCompleto("11222333000181");
        assertTrue(chamadas.contains("sugerir:11222333000181:ACME"), chamadas.toString());
    }

    @Test
    void cnpjDesconhecidoNaoSugereNada() {
        coordenador.cnpjCompleto("11222333000181");
        assertTrue(chamadas.stream().noneMatch(c -> c.startsWith("sugerir:")), chamadas.toString());
    }

    @Test
    void conferirComSucessoLembraOApelidoDoCnpj() throws Exception {
        comResumo();
        assertEquals("DINO", apelidosLembrados.get("11222333000181"));
    }

    @Test
    void conferirComSucessoLembraANeComSubelementoValorEDescricao() throws Exception {
        comResumo();
        var lembrada = nesLembradas.get("2026NE000333");
        assertEquals("DESCRICAO", lembrada.descricao());
        assertEquals("01", lembrada.subelemento());
        assertEquals("11222333000181", lembrada.cnpj());
        assertEquals(new BigDecimal("2500.00"), lembrada.valorALiquidar());
    }

    @Test
    void nomeDoFavorecidoSoViraNomeDoCredorSeForOMesmoCnpjDoPedido() throws Exception {
        comResumo();
        assertEquals("DINO TRANSPORTES LTDA", nomesLembrados.get("11222333000181"));
    }

    @Test
    void favorecidoDeOutroCnpjNaoGravaNomeParaOCnpjDoPedido() throws Exception {
        leituraDoResumo = new Resumo.Leitura(new BigDecimal("2500.00"), "99888777000166", "OUTRA EMPRESA");
        comResumo();
        assertTrue(nomesLembrados.isEmpty(), nomesLembrados.toString());
    }

    @Test
    void neDigitadaConhecidaMostraADescricaoLembradaSoComoInformacao() {
        nesLembradas.put("2026NE000333", new br.tesouraria.siafi.dh.dados.NeRepository.NeLembrada("2026NE000333", "11222333000181",
                "MATERIAL DE CONSUMO", "01", new BigDecimal("1500.00"), LocalDate.of(2026, 10, 10)));
        coordenador.neDigitada("2026NE000333");
        String ne = chamadas.stream().filter(c -> c.startsWith("ne:2026NE000333:")).findFirst().orElse("");
        assertTrue(ne.contains("MATERIAL DE CONSUMO"), chamadas.toString());
        assertTrue(ne.contains("10/10/2026"), ne);
        assertTrue(ne.contains("1.500,00"), ne);
        assertTrue(ne.contains("relê"), "deve dizer que o Conferir relê o CONNE: " + ne);
    }

    @Test
    void neDesconhecidaOuInvalidaLimpaADica() {
        coordenador.neDigitada("2026NE000333");
        assertTrue(chamadas.contains("ne:2026NE000333:"), chamadas.toString());
        chamadas.clear();
        coordenador.neDigitada("abc");
        assertTrue(chamadas.stream().noneMatch(c -> c.startsWith("ne:") && !c.endsWith(":")), chamadas.toString());
    }

    @Test
    void mesmaNeDigitadaDeNovoNaoConsultaOBancoDeNovo() {
        coordenador.neDigitada("333");
        chamadas.clear();
        coordenador.neDigitada("NE333");
        assertTrue(chamadas.isEmpty(), chamadas.toString());
    }

    @Test
    void conferirQueDaErroNaoGuardaApelido() throws Exception {
        conectada();
        erroDoConferir = new ParadaNoSiafiException("CONNE", "ER0001");
        coordenador.conferir().get();
        assertTrue(apelidosLembrados.isEmpty(), apelidosLembrados.toString());
    }

    @Test
    void bancoQueFalhaAvisaUmaVezEOFluxoSegueNormal() throws Exception {
        bancoFalha = true;
        coordenador.cnpjCompleto("11222333000181");
        comResumo();
        assertEquals(JanelaController.Estado.COM_RESUMO, estado.estado());
        long avisos = mensagens.stream().filter(m -> m.startsWith("rodape:NEUTRO:Não consegui usar os dados locais")).count();
        assertEquals(1, avisos, mensagens.toString());
    }

    @Test
    void sessaoIndisponivelAvisaNoRodapeQueNaoEstaConectado() throws Exception {
        conectada();
        erroDoConferir = new SessaoIndisponivelException("O Chrome da ferramenta não está aberto.", null);
        coordenador.conferir().get();
        assertTrue(mensagens.stream().anyMatch(m -> m.startsWith("rodape:ERRO:A ferramenta não está conectada ao Chrome.")),
                mensagens.toString());
    }

    @Test
    void usuarioPodeVoltarParaAConexaoMantendoOFormulario() throws Exception {
        conectada();
        coordenador.voltarParaConexao();
        assertEquals(JanelaController.Estado.DESCONECTADA, estado.estado());
        assertTrue(estado.barraDeConexaoAtiva());
        assertFalse(chamadas.contains("limparFormulario"));
        coordenador.conectar().get();
        assertEquals(JanelaController.Estado.CONECTADA, estado.estado());
    }

    @Test
    void voltarParaAConexaoNaoFazNadaQuandoJaEstaDesconectada() {
        coordenador.voltarParaConexao();
        assertEquals(JanelaController.Estado.DESCONECTADA, estado.estado());
        assertTrue(mensagens.isEmpty(), mensagens.toString());
    }

    @Test
    void parouNoSiafiNoPreencherVaiParaParouComOQueORespondeu() throws Exception {
        comResumo();
        erroDoPreencher = new ParadaNoSiafiException("Dados Básicos", "ER0001 algo");
        coordenador.preencher().get();
        assertEquals(JanelaController.Estado.PAROU, estado.estado());
        assertEquals("Dados Básicos", estado.ondeParou());
        assertEquals("ER0001 algo", estado.respostaSiafi());
    }

    @Test
    void preencherComSucessoConclui() throws Exception {
        comResumo();
        coordenador.preencher().get();
        assertEquals(JanelaController.Estado.CONCLUIDA, estado.estado());
        assertEquals(1, preencherChamadas);
        assertTrue(chamadas.stream().anyMatch(c -> c.startsWith("detalhe:")));
    }

    @Test
    void lerNpRegistradaComSimAtualizaOIndice() throws Exception {
        comResumo();
        coordenador.preencher().get();
        npNaMensagem = java.util.Optional.of("2026NP000777");
        respostaDaPergunta = 0;
        coordenador.lerNpRegistrada().get();
        assertEquals("2026NP000555", origemPedida, "a origem é excluída da leitura");
        assertTrue(perguntas.stream().anyMatch(q -> q.startsWith("Atualizar índice?") && q.contains("2026NP000777")),
                perguntas.toString());
        var dh = dhsLancadas.listar().get(0);
        assertEquals("2026NP000777", dh.np());
        assertEquals(br.tesouraria.siafi.dh.dados.DhLancadaRepository.Situacao.REGISTRADA, dh.situacao());
        assertTrue(mensagens.stream().anyMatch(m -> m.startsWith("registro:OK:Índice atualizado")), mensagens.toString());
    }

    @Test
    void lerNpRegistradaSemNumeroOuComNaoNaoMudaNada() throws Exception {
        comResumo();
        coordenador.preencher().get();
        coordenador.lerNpRegistrada().get();
        assertTrue(perguntas.isEmpty());
        assertTrue(mensagens.stream().anyMatch(m -> m.startsWith("registro:ERRO:Não achei o número")), mensagens.toString());

        npNaMensagem = java.util.Optional.of("2026NP000777");
        respostaDaPergunta = 1;
        coordenador.lerNpRegistrada().get();
        assertEquals(br.tesouraria.siafi.dh.dados.DhLancadaRepository.Situacao.PREENCHIDA,
                dhsLancadas.listar().get(0).situacao());
    }

    @Test
    void lerNpRegistradaAntesDeConcluirNaoLeOSiafi() throws Exception {
        comResumo();
        npNaMensagem = java.util.Optional.of("2026NP000777");
        coordenador.lerNpRegistrada().get();
        assertNull(origemPedida);
    }

    @Test
    void preencherComSucessoGravaADhComoPreenchida() throws Exception {
        comResumo();
        assertTrue(dhsLancadas.listar().isEmpty(), "o Conferir não grava DH lançada");
        coordenador.preencher().get();
        var dhs = dhsLancadas.listar();
        assertEquals(1, dhs.size(), dhs.toString());
        assertEquals("2026NE000333", dhs.get(0).ne());
        assertEquals("11222333000181", dhs.get(0).cnpj());
        assertEquals(new BigDecimal("1500.00"), dhs.get(0).valorTotal());
        assertEquals(br.tesouraria.siafi.dh.dados.DhLancadaRepository.Situacao.PREENCHIDA, dhs.get(0).situacao());
        assertEquals(1, dhsLancadas.nfsJaLancadas("11222333000181", pedido().nfs()).size());
    }

    @Test
    void preencherQueParaNoMeioNaoGravaNada() throws Exception {
        comResumo();
        erroDoPreencher = new ParadaNoSiafiException("Pré-Doc", "ER0001 algo");
        coordenador.preencher().get();
        assertEquals(JanelaController.Estado.PAROU, estado.estado());
        assertTrue(dhsLancadas.listar().isEmpty(), dhsLancadas.listar().toString());
    }

    @Test
    void cliqueSemRespostaOferecaTentarNovamenteQueRetomaSemPreencherDeNovo() throws Exception {
        comResumo();
        erroDoPreencher = ParadaNoSiafiException.cliqueSemResposta("O clique (incdh.copiar_de.botao_confirmar) pode já "
                + "ter sido feito", null);
        cliquePendente = true;
        coordenador.preencher().get();
        assertEquals(JanelaController.Estado.PAROU, estado.estado());
        assertTrue(estado.podeTentarNovamente());

        coordenador.tentarNovamente().get();
        assertEquals(JanelaController.Estado.CONCLUIDA, estado.estado());
        assertEquals(1, preencherChamadas, "o Preencher não roda de novo");
        assertEquals(1, retomarChamadas);
        assertEquals(1, dhsLancadas.listar().size());
    }

    @Test
    void tentarNovamenteQueParaDeNovoContinuaRetomavelSeAindaHaCliquePendente() throws Exception {
        comResumo();
        erroDoPreencher = ParadaNoSiafiException.cliqueSemResposta("O clique pode já ter sido feito", null);
        cliquePendente = true;
        coordenador.preencher().get();
        erroDoRetomar = ParadaNoSiafiException.cliqueSemResposta("O clique pode já ter sido feito", null);
        coordenador.tentarNovamente().get();
        assertEquals(JanelaController.Estado.PAROU, estado.estado());
        assertTrue(estado.podeTentarNovamente());
        assertTrue(dhsLancadas.listar().isEmpty());

        erroDoRetomar = new ParadaNoSiafiException("Tela inesperada.", "ER0001 algo");
        coordenador.tentarNovamente().get();
        assertEquals(JanelaController.Estado.PAROU, estado.estado());
        assertFalse(estado.podeTentarNovamente(), "outra parada volta a ser só Nova DH");
        assertEquals(2, retomarChamadas);
    }

    @Test
    void outrasParadasNaoOferecemTentarNovamente() throws Exception {
        comResumo();
        erroDoPreencher = new ParadaNoSiafiException("Pré-Doc", "ER0001 algo");
        coordenador.preencher().get();
        assertFalse(estado.podeTentarNovamente());
        coordenador.tentarNovamente().get();
        assertEquals(0, retomarChamadas);
        assertEquals(JanelaController.Estado.PAROU, estado.estado());
    }

    @Test
    void preencherSemConfirmarNaoGravaNada() throws Exception {
        comResumo();
        respostaDoPreencher = false;
        coordenador.preencher().get();
        assertTrue(dhsLancadas.listar().isEmpty());
    }

    @Test
    void bancoQueFalhaNoFimDoPreencherNaoEstragaOFluxoEAvisaUmaVez() throws Exception {
        dhsLancadas = new br.tesouraria.siafi.dh.dados.DhLancadaRepository() {
            @Override public long registrarPreenchida(PedidoDh pedido, String favorecido, String ug) { throw new IllegalStateException("banco"); }
            @Override public List<NfJaLancada> nfsJaLancadas(String cnpj, List<NotaFiscal> nfs) { return List.of(); }
            @Override public List<DhLancada> listar() { return List.of(); }
            @Override public void informarNp(long dhId, String np) { }
            @Override public void marcarNaoRegistrada(long dhId) { }
            @Override public void apagar(long dhId) { }
            @Override public java.util.Optional<String> origemSugerida(String ug, String ne, String cnpj) { return java.util.Optional.empty(); }
        };
        montar();
        comResumo();
        coordenador.preencher().get();
        assertEquals(JanelaController.Estado.CONCLUIDA, estado.estado());
        long avisos = mensagens.stream().filter(m -> m.startsWith("rodape:NEUTRO:Não consegui usar os dados locais")).count();
        assertEquals(1, avisos, mensagens.toString());
    }

    /** Uma DH já lançada antes, com a mesma NF do pedido de teste (5070, emitida em 01/10/2026, mesmo CNPJ). */
    private long dhAnteriorComAMesmaNf(String emissao) {
        var anterior = new PedidoDh(new NumeroNE(2026, 300), "2026NP000100", "11222333000181", "DINO", "OUTRA", "01",
                List.of(new NotaFiscal("5070", LocalDate.parse(emissao), new BigDecimal("900.00"))),
                LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 6));
        return dhsLancadas.registrarPreenchida(anterior);
    }

    @Test
    void conferirAvisaDeNfJaLancadaNoResumoSemBloquearOPreencher() throws Exception {
        dhAnteriorComAMesmaNf("2026-10-01");
        comResumo();
        assertEquals(1, ultimoResumo.avisos().size(), ultimoResumo.avisos().toString());
        assertTrue(ultimoResumo.avisos().get(0).startsWith("NF 5070 (emitida em 01/10/2026) já foi lançada em "),
                ultimoResumo.avisos().get(0));
        assertTrue(ultimoResumo.avisos().get(0).contains("DH preenchida"), ultimoResumo.avisos().get(0));
        // O resumo aprovado é o que tem o aviso, e ele não impede o Preencher.
        coordenador.preencher().get();
        assertEquals(JanelaController.Estado.CONCLUIDA, estado.estado());
        assertEquals(1, preencherChamadas);
    }

    @Test
    void avisoDeNfJaLancadaMostraANpDaDhRegistrada() throws Exception {
        dhsLancadas.informarNp(dhAnteriorComAMesmaNf("2026-10-01"), "2026NP000555");
        comResumo();
        assertTrue(ultimoResumo.avisos().get(0).contains("DH registrada, NP 2026NP000555"), ultimoResumo.avisos().toString());
    }

    @Test
    void nfDeOutraEmissaoOuDeDhNaoRegistradaNaoGeraAviso() throws Exception {
        dhAnteriorComAMesmaNf("2025-10-01");
        dhsLancadas.marcarNaoRegistrada(dhAnteriorComAMesmaNf("2026-10-01"));
        comResumo();
        assertTrue(ultimoResumo.avisos().isEmpty(), ultimoResumo.avisos().toString());
    }

    @Test
    void semNfJaLancadaOResumoNaoGanhaAviso() throws Exception {
        comResumo();
        assertTrue(ultimoResumo.avisos().isEmpty(), ultimoResumo.avisos().toString());
    }

    @Test
    void bancoQueFalhaNaConsultaDeNfNaoImpedeOConferirEAvisaUmaVez() throws Exception {
        dhsLancadas = new br.tesouraria.siafi.dh.dados.DhLancadaRepository() {
            @Override public long registrarPreenchida(PedidoDh pedido, String favorecido, String ug) { return 0; }
            @Override public List<NfJaLancada> nfsJaLancadas(String cnpj, List<NotaFiscal> nfs) { throw new IllegalStateException("banco"); }
            @Override public List<DhLancada> listar() { return List.of(); }
            @Override public void informarNp(long dhId, String np) { }
            @Override public void marcarNaoRegistrada(long dhId) { }
            @Override public void apagar(long dhId) { }
            @Override public java.util.Optional<String> origemSugerida(String ug, String ne, String cnpj) { return java.util.Optional.empty(); }
        };
        montar();
        comResumo();
        assertEquals(JanelaController.Estado.COM_RESUMO, estado.estado());
        assertTrue(ultimoResumo.avisos().isEmpty());
        long avisos = mensagens.stream().filter(m -> m.startsWith("rodape:NEUTRO:Não consegui usar os dados locais")).count();
        assertEquals(1, avisos, mensagens.toString());
    }

    // ---- sugestão da DH de origem ---------------------------------------------------------------------------------

    private long dhRegistrada(int ne, String cnpj, String np) {
        var pedido = new PedidoDh(new NumeroNE(2026, ne), "2026NP000100", cnpj, "DINO", "DESCRICAO", "01",
                List.of(new NotaFiscal(String.valueOf(ne), LocalDate.of(2026, 10, 1), new BigDecimal("10.00"))),
                LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 6));
        long id = dhsLancadas.registrarPreenchida(pedido);
        dhsLancadas.informarNp(id, np);
        return id;
    }

    @Test
    void comNeECnpjValidosAJanelaRecebeANpDaUltimaDhRegistrada() {
        dhRegistrada(333, "11222333000181", "2026NP000555");
        coordenador.neDigitada("2026NE000333");
        coordenador.cnpjDigitado("11222333000181");
        assertTrue(chamadas.contains("origem:2026NE000333:11222333000181:2026NP000555"), chamadas.toString());
    }

    @Test
    void semOCnpjCompletoNaoHaSugestao() {
        dhRegistrada(333, "11222333000181", "2026NP000555");
        coordenador.neDigitada("2026NE000333");
        coordenador.cnpjDigitado("112223330001");
        assertTrue(chamadas.stream().noneMatch(c -> c.startsWith("origem:") && !c.endsWith(":::")), chamadas.toString());
    }

    @Test
    void semDhRegistradaParaOPedidoEscondeADica() {
        coordenador.neDigitada("2026NE000333");
        coordenador.cnpjDigitado("11222333000181");
        assertTrue(chamadas.contains("origem:2026NE000333:11222333000181:"), chamadas.toString());
        assertTrue(chamadas.stream().noneMatch(c -> c.startsWith("origem:") && c.endsWith(":2026NP000555")));
    }

    @Test
    void reavaliarSugestoesConsultaDeNovoPorqueANpPodeTerSidoInformadaNaLista() {
        coordenador.neDigitada("2026NE000333");
        coordenador.cnpjDigitado("11222333000181");
        chamadas.clear();
        dhRegistrada(333, "11222333000181", "2026NP000555");
        coordenador.reavaliarSugestoes();
        assertTrue(chamadas.contains("origem:2026NE000333:11222333000181:2026NP000555"), chamadas.toString());
    }

    @Test
    void bancoQueFalhaNaSugestaoAvisaUmaVezESegueSemDica() {
        dhsLancadas = new br.tesouraria.siafi.dh.dados.DhLancadaRepository() {
            @Override public long registrarPreenchida(PedidoDh pedido, String favorecido, String ug) { return 0; }
            @Override public List<NfJaLancada> nfsJaLancadas(String cnpj, List<NotaFiscal> nfs) { return List.of(); }
            @Override public List<DhLancada> listar() { return List.of(); }
            @Override public void informarNp(long dhId, String np) { }
            @Override public void marcarNaoRegistrada(long dhId) { }
            @Override public void apagar(long dhId) { }
            @Override public java.util.Optional<String> origemSugerida(String ug, String ne, String cnpj) { throw new IllegalStateException("banco"); }
            @Override public List<br.tesouraria.siafi.dh.dados.OrigemSugerida> origensSugeridas(String ug, String ne, String cnpj,
                    java.util.Optional<br.tesouraria.siafi.dh.catalogo.ClassificacaoNp> exigida, int maximo) {
                throw new IllegalStateException("banco");
            }
        };
        montar();
        coordenador.neDigitada("2026NE000333");
        coordenador.cnpjDigitado("11222333000181");
        coordenador.reavaliarSugestoes();
        long avisos = mensagens.stream().filter(m -> m.startsWith("rodape:NEUTRO:Não consegui usar os dados locais")).count();
        assertEquals(1, avisos, mensagens.toString());
    }

    @Test
    void sugestaoPedeSoDeNaoOptanteQuandoACaixaEstaMarcadaERecalculaAoMarcar() {
        var filtros = new ArrayList<String>();
        dhsLancadas = new br.tesouraria.siafi.dh.dados.DhLancadaRepository() {
            @Override public long registrarPreenchida(PedidoDh pedido, String favorecido, String ug) { return 0; }
            @Override public List<NfJaLancada> nfsJaLancadas(String cnpj, List<NotaFiscal> nfs) { return List.of(); }
            @Override public List<DhLancada> listar() { return List.of(); }
            @Override public void informarNp(long dhId, String np) { }
            @Override public void marcarNaoRegistrada(long dhId) { }
            @Override public void apagar(long dhId) { }
            @Override public java.util.Optional<String> origemSugerida(String ug, String ne, String cnpj) { return java.util.Optional.empty(); }
            @Override public List<br.tesouraria.siafi.dh.dados.OrigemSugerida> origensSugeridas(String ug, String ne, String cnpj,
                    java.util.Optional<br.tesouraria.siafi.dh.catalogo.ClassificacaoNp> exigida, int maximo) {
                filtros.add(exigida.map(Enum::name).orElse("sem filtro"));
                return List.of();
            }
        };
        montar();
        coordenador.neDigitada("2026NE000333");
        coordenador.cnpjDigitado("11222333000181");
        assertEquals("sem filtro", filtros.get(filtros.size() - 1), filtros.toString());

        naoOptante = true;
        coordenador.formularioMudou();
        assertEquals("NAO_OPTANTE", filtros.get(filtros.size() - 1), filtros.toString());

        naoOptante = false;
        coordenador.formularioMudou();
        assertEquals("sem filtro", filtros.get(filtros.size() - 1), filtros.toString());

        naoOptante = true;
        coordenador.cnpjDigitado("11222333000181");
        assertEquals("NAO_OPTANTE", filtros.get(filtros.size() - 1), filtros.toString());
    }

    // ---- credor da NE: CNPJ sozinho e DH lançada com o favorecido ---------------------------------------------------

    @Test
    void conferirGuardaOCnpjDoFavorecidoDaNeLidoNoConne() throws Exception {
        leituraDoResumo = new Resumo.Leitura(new BigDecimal("2500.00"), "99888777000166", "OUTRA EMPRESA");
        comResumo();
        var lembrada = nesLembradas.get("2026NE000333");
        assertEquals("99888777000166", lembrada.cnpjFavorecido(), "o credor da NE, não o CNPJ digitado");
        assertEquals("11222333000181", lembrada.cnpj(), "o digitado continua guardado à parte");
    }

    @Test
    void conferirSemFavorecidoLidoNaoGuardaCredorDaNe() throws Exception {
        leituraDoResumo = new Resumo.Leitura(new BigDecimal("2500.00"), "", "");
        comResumo();
        assertEquals(null, nesLembradas.get("2026NE000333").cnpjFavorecido());
    }

    @Test
    void neConhecidaComCredorLembradoSugereOCnpj() {
        nesLembradas.put("2026NE000333", new br.tesouraria.siafi.dh.dados.NeRepository.NeLembrada("2026NE000333", "11222333000181",
                "MATERIAL", "01", new BigDecimal("1500.00"), LocalDate.of(2026, 10, 10), "99888777000166"));
        coordenador.neDigitada("2026NE000333");
        assertTrue(chamadas.contains("cnpj:2026NE000333:99888777000166"), chamadas.toString());
        String dica = chamadas.stream().filter(c -> c.startsWith("ne:2026NE000333:")).findFirst().orElse("");
        assertTrue(dica.contains("Credor da NE (CONNE): 99888777000166"), dica);
    }

    @Test
    void neConhecidaSemCredorLidoNaoSugereCnpj() {
        nesLembradas.put("2026NE000333", new br.tesouraria.siafi.dh.dados.NeRepository.NeLembrada("2026NE000333", "11222333000181",
                "MATERIAL", "01", new BigDecimal("1500.00"), LocalDate.of(2026, 10, 10)));
        coordenador.neDigitada("2026NE000333");
        assertTrue(chamadas.stream().noneMatch(c -> c.startsWith("cnpj:")), chamadas.toString());
    }

    @Test
    void neDesconhecidaNaoSugereCnpj() {
        coordenador.neDigitada("2026NE000333");
        assertTrue(chamadas.stream().noneMatch(c -> c.startsWith("cnpj:")), chamadas.toString());
    }

    @Test
    void preencherGuardaOFavorecidoDaNeNaDhLancada() throws Exception {
        leituraDoResumo = new Resumo.Leitura(new BigDecimal("2500.00"), "99888777000166", "OUTRA EMPRESA");
        comResumo();
        coordenador.preencher().get();
        var dh = dhsLancadas.listar().get(0);
        assertEquals("11222333000181", dh.cnpj(), "a DH usa o CNPJ do pedido");
        assertEquals("99888777000166", dh.favorecidoNe());
        assertEquals(java.util.Optional.of(false), dh.favorecidoConfere(), "o pedido não bateu com o credor da NE");
    }

    @Test
    void preencherComFavorecidoIgualAoCnpjConfere() throws Exception {
        comResumo();
        coordenador.preencher().get();
        assertEquals(java.util.Optional.of(true), dhsLancadas.listar().get(0).favorecidoConfere());
    }

    @Test
    void preencherSemResumoNaoFazNada() throws Exception {
        conectada();
        coordenador.preencher().get();
        assertEquals(0, preencherChamadas);
        assertEquals(JanelaController.Estado.CONECTADA, estado.estado());
    }

    @Test
    void preencherSoDepoisDeConfirmar() throws Exception {
        comResumo();
        respostaDoPreencher = false;
        coordenador.preencher().get();
        assertEquals(0, preencherChamadas);
        assertEquals(JanelaController.Estado.COM_RESUMO, estado.estado());
    }

    @Test
    void formularioMudouApagaOResumoSoEmComResumo() throws Exception {
        conectada();
        chamadas.clear();
        coordenador.formularioMudou();
        assertTrue(chamadas.isEmpty(), "em CONECTADA nada acontece: " + chamadas);
        coordenador.conferir().get();
        assertEquals(JanelaController.Estado.COM_RESUMO, estado.estado());
        chamadas.clear();
        coordenador.formularioMudou();
        assertEquals(JanelaController.Estado.CONECTADA, estado.estado());
        assertTrue(chamadas.contains("limparResumo"));
    }

    @Test
    void novaDhLimpaTudo() throws Exception {
        comResumo();
        coordenador.preencher().get();
        chamadas.clear();
        coordenador.novaDh();
        assertEquals(JanelaController.Estado.CONECTADA, estado.estado());
        assertTrue(chamadas.containsAll(List.of("limparFormulario", "limparResumo", "limparDetalhes")), chamadas.toString());
    }

    @Test
    void confirmarAoFecharSoPreenchendo() throws Exception {
        assertFalse(coordenador.confirmarAoFechar());
        comResumo();
        assertFalse(coordenador.confirmarAoFechar());
    }

    @Test
    void abrirChromeMostraAMensagemDoControlador() throws Exception {
        coordenador.abrirChrome().get();
        assertTrue(mensagens.contains("conexao:OK:Chrome aberto."), mensagens.toString());
    }

    @Test
    void confirmacaoVelhaNaoQuebraNemApagaOAndamento() throws Exception {
        comResumo();
        antesDeResponder = coordenador::formularioMudou; // o resumo some enquanto a pergunta está aberta
        chamadas.clear();
        coordenador.preencher().get();
        assertEquals(0, preencherChamadas);
        assertEquals(JanelaController.Estado.CONECTADA, estado.estado());
        assertFalse(chamadas.contains("limparDetalhes"), "não pode apagar detalhes de um preenchimento que não começou");
    }

    @Test
    void segundaConfirmacaoEnquantoAPrimeiraEstaAbertaEIgnorada() throws Exception {
        comResumo();
        confirmacaoManual = true;
        CompletableFuture<Void> primeira = coordenador.preencher();
        coordenador.preencher();
        assertEquals(1, pedidosDeConfirmacao);
        respostaPendente.accept(true);
        primeira.get();
        assertEquals(1, preencherChamadas);
    }

    @Test
    void abrirChromeDuasVezesSoAbreUmaEBloqueiaOsBotoesEnquantoIsso() throws Exception {
        CompletableFuture<Void> destrava = new CompletableFuture<>();
        abridor = () -> { destrava.join(); return new ConexaoController.Mensagem(true, "Chrome aberto."); };
        CompletableFuture<Void> primeira = coordenador.abrirChrome();
        coordenador.abrirChrome();
        assertTrue(chamadas.contains("conexaoOcupada:true"));
        coordenador.conectar();
        assertEquals(JanelaController.Estado.DESCONECTADA, estado.estado(), "Conectar espera o Chrome abrir");
        destrava.complete(null);
        primeira.get();
        assertTrue(chamadas.contains("conexaoOcupada:false"));
        assertEquals(1, aberturasDeChrome);
    }


    @Test
    void naoOptanteNaoEMaisBloqueado() throws Exception {
        conectada();
        naoOptante = true;
        entradaDoTeste = () -> EntradaDh.deTextos("333", "", "11222333000181", "DINO", "", "", "06/10/2026",
                List.<String[]>of(new String[] {"5070", "01/10/2026", "1.500,00"}), "", "2,2", "6147", "17001");
        coordenador.conferir().get();
        assertEquals(1, conferirChamadas);
        assertFalse(mensagens.stream().anyMatch(m -> m.contains("ainda não é suportada")), mensagens.toString());
    }

    @Test
    void naoOptanteSemOPercentualRecusaAntesDoSiafi() throws Exception {
        conectada();
        naoOptante = true;
        entradaDoTeste = () -> EntradaDh.deTextos("333", "", "11222333000181", "DINO", "", "", "06/10/2026",
                List.<String[]>of(new String[] {"5070", "01/10/2026", "1.500,00"}), "", "", "6147", "17001");
        coordenador.conferir().get();
        assertEquals(0, conferirChamadas);
        assertTrue(mensagens.stream().anyMatch(m -> m.startsWith("entrada:ERRO:")), mensagens.toString());
    }

    @Test
    void optanteContinuaIgualSemDeducao() throws Exception {
        conectada();
        naoOptante = false;
        entradaDoTeste = () -> EntradaDh.deTextos("333", "", "11222333000181", "DINO", "", "", "06/10/2026",
                List.<String[]>of(new String[] {"5070", "01/10/2026", "1.500,00"}), "", "", "", "");
        coordenador.conferir().get();
        assertEquals(1, conferirChamadas);
        assertNull(entradaDoTeste.get().deducao());
    }

    // ---- trava de Optante e Não Optante ---------------------------------------------------------------------------

    private static final String CNPJ_TRAVA = "11222333000181";

    private long registrada(boolean naoOptante, int ne, String np) {
        PedidoDh pedido = new PedidoDh(new NumeroNE(2026, ne), "2026NP000100", CNPJ_TRAVA, "DINO", "DESCRICAO", "01",
                List.of(new NotaFiscal(String.valueOf(ne), LocalDate.of(2026, 10, 1), new BigDecimal("10.00"))),
                LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 6),
                naoOptante ? new br.tesouraria.siafi.dh.deducao.DadosDeducao("2,2", "6147", "17001") : null);
        long id = dhsLancadas.registrarPreenchida(pedido);
        dhsLancadas.informarNp(id, np);
        return id;
    }

    /** Um confirmador que registra o aviso da trava e responde {@code resposta}. */
    private ConfirmadorOrigem confirmadorDaTrava(List<String> alertas, boolean resposta) {
        return new ConfirmadorOrigem() {
            @Override public Decisao decidir(br.tesouraria.siafi.dh.preenchimento.BuscaOrigemService.Origem origem) {
                return Decisao.USAR;
            }

            @Override public boolean confirmarClassificacao(String alerta) {
                alertas.add(alerta);
                return resposta;
            }
        };
    }

    private void entradaNaoOptante() {
        entradaDoTeste = () -> EntradaDh.deTextos("333", "", CNPJ_TRAVA, "DINO", "", "", "06/10/2026",
                List.<String[]>of(new String[] {"5070", "01/10/2026", "1.500,00"}), "", "2,2", "6147", "17001");
    }

    @Test
    void marcadaOptanteComHistoricoNaoOptanteRecusadaNaTravaNaoAbreOSiafi() throws Exception {
        registrada(true, 100, "2026NP000300");
        List<String> alertas = new ArrayList<>();
        confirmadorDoTeste = confirmadorDaTrava(alertas, false);
        conectada();

        coordenador.conferir().get();

        assertEquals(1, alertas.size(), alertas.toString());
        assertTrue(alertas.get(0).contains("OPTANTE (sem dedução)") && alertas.get(0).contains("2026NP000300"), alertas.get(0));
        assertEquals(0, conferirChamadas, "a trava vem antes de qualquer leitura no SIAFI");
        assertEquals(JanelaController.Estado.CONECTADA, estado.estado());
    }

    @Test
    void marcadaOptanteComHistoricoNaoOptanteConfirmadaSegueNoConferir() throws Exception {
        registrada(true, 100, "2026NP000300");
        List<String> alertas = new ArrayList<>();
        confirmadorDoTeste = confirmadorDaTrava(alertas, true);

        comResumo();

        assertEquals(1, alertas.size());
        assertEquals(1, conferirChamadas);
    }

    @Test
    void marcadaNaoOptanteComHistoricoSoOptanteTambemPedeConfirmacao() throws Exception {
        registrada(false, 100, "2026NP000300");
        List<String> alertas = new ArrayList<>();
        confirmadorDoTeste = confirmadorDaTrava(alertas, false);
        entradaNaoOptante();
        conectada();

        coordenador.conferir().get();

        assertEquals(1, alertas.size(), alertas.toString());
        assertTrue(alertas.get(0).contains("marcou NÃO OPTANTE"), alertas.get(0));
        assertEquals(0, conferirChamadas);
    }

    @Test
    void semHistoricoOuComHistoricoQueCombinaNaoPergunta() throws Exception {
        List<String> alertas = new ArrayList<>();
        confirmadorDoTeste = confirmadorDaTrava(alertas, false);
        comResumo();
        assertEquals(List.of(), alertas, "sem histórico do CNPJ não há o que avisar");

        registrada(false, 100, "2026NP000300");
        coordenador.conferir().get();
        assertEquals(List.of(), alertas, "Optante marcada e histórico Optante combinam");
        assertEquals(2, conferirChamadas);
    }

    @Test
    void falhaDoBancoNaTravaNuncaAtrapalhaOConferir() throws Exception {
        dhsLancadas = new br.tesouraria.siafi.dh.dados.DhLancadaRepository() {
            @Override public long registrarPreenchida(PedidoDh pedido, String favorecido, String ug) { return 1; }
            @Override public List<NfJaLancada> nfsJaLancadas(String cnpj, List<NotaFiscal> nfs) { return List.of(); }
            @Override public List<DhLancada> listar() { return List.of(); }
            @Override public void informarNp(long dhId, String np) { }
            @Override public void marcarNaoRegistrada(long dhId) { }
            @Override public void apagar(long dhId) { }
            @Override public java.util.Optional<String> origemSugerida(String ug, String ne, String cnpj) { return java.util.Optional.empty(); }
            @Override public java.util.Optional<String> alertaDeClassificacao(String ug, String ne, String cnpj, boolean n) {
                throw new IllegalStateException("banco");
            }
        };
        montar();
        List<String> alertas = new ArrayList<>();
        confirmadorDoTeste = confirmadorDaTrava(alertas, false);

        comResumo();

        assertEquals(List.of(), alertas);
        assertEquals(1, conferirChamadas);
    }
}
