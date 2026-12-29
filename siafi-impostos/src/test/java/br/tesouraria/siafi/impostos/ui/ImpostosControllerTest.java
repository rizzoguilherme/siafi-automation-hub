package br.tesouraria.siafi.impostos.ui;

import br.tesouraria.siafi.impostos.DadosUnidade;
import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import br.tesouraria.siafi.impostos.conferencia.Andamento;
import br.tesouraria.siafi.core.navegacao.ExecutorSiafi;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.Permissions;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

class ImpostosControllerTest {
    private final ExecutorSiafi executor = new ExecutorSiafi(() -> new ExecutorSiafi.Sessao() {
        public Navegador navegador() { return null; }
        public boolean viva() { return true; }
        public void close() { }
    });
    private final EstadoImpostos estado = new EstadoImpostos();

    @AfterEach
    void fechar() { executor.close(); }

    private ImpostosController controlador(Fase f, AcaoFase acao) {
        Map<Fase, AcaoFase> acoes = new EnumMap<>(Fase.class);
        acoes.put(f, acao);
        return new ImpostosController(estado, acoes, executor);
    }

    @Test
    void parouNoSiafiViraEstadoParouComTelaPassoMensagem() throws Exception {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> {
            throw new ParadaNoSiafiException("GERCOMP, passo Pesquisar.", "ER0001 inválido");
        });
        c.executar(Fase.PLANILHA, Entrada.vazia()).get();
        assertEquals(Situacao.PAROU, estado.situacao(Fase.PLANILHA));
        Parada p = estado.parada(Fase.PLANILHA).orElseThrow();
        assertFalse(p.tela().isBlank());
        assertEquals("GERCOMP, passo Pesquisar.", p.passo());
        assertEquals("ER0001 inválido", p.mensagem());
        assertTrue(c.textoDoCartao(Fase.PLANILHA).contains("ER0001 inválido"));
    }

    @Test
    void erroInesperadoViraParouSemTraceback() throws Exception {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> {
            throw new IllegalStateException("segredo interno");
        });
        c.executar(Fase.PLANILHA, Entrada.vazia()).get();
        assertEquals(Situacao.PAROU, estado.situacao(Fase.PLANILHA));
        String texto = c.textoDoCartao(Fase.PLANILHA);
        assertTrue(texto.contains("IllegalStateException"));
        assertFalse(texto.contains("segredo interno"));
        assertFalse(texto.contains("\tat "));
    }

    @Test
    void cartaoNaoAbertoAgoraRodaQuandoLivre() throws Exception {
        AtomicInteger chamadas = new AtomicInteger();
        ImpostosController c = controlador(Fase.REINF, (e, in, nav) -> chamadas.incrementAndGet());
        assertTrue(c.podeExecutar(Fase.REINF));
        c.executar(Fase.REINF, Entrada.vazia()).get();
        assertEquals(1, chamadas.get());
        assertEquals(Situacao.CONCLUIDO, estado.situacao(Fase.REINF));
    }

    @Test
    void fimComSucessoConclui() throws Exception {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> { });
        c.executar(Fase.PLANILHA, Entrada.vazia()).get();
        assertEquals(Situacao.CONCLUIDO, estado.situacao(Fase.PLANILHA));
        assertTrue(estado.aberta(Fase.REINF));
    }

    @Test
    void semAcaoRegistradaParaComMensagemClara() throws Exception {
        ImpostosController c = new ImpostosController(estado, Map.of(), executor);
        c.executar(Fase.PLANILHA, Entrada.vazia()).get();
        assertEquals(Situacao.PAROU, estado.situacao(Fase.PLANILHA));
        assertTrue(c.textoDoCartao(Fase.PLANILHA).contains("ainda não implementado nesta etapa"));
    }

    @Test
    void aAcaoRecebeONavegadorDaSessaoEOExecutorUsaAsPermissoesDosImpostos() throws Exception {
        Permissions dh = new Permissions(java.util.Set.of("dh"), java.util.Set.of(), java.util.Set.of(), java.util.Set.of(),
                Map.of(), java.util.Set.of(), java.util.Set.of());
        Permissions impostos = new Permissions(java.util.Set.of("imp"), java.util.Set.of(), java.util.Set.of(),
                java.util.Set.of(), Map.of(), java.util.Set.of(), java.util.Set.of());
        java.util.List<Permissions> pedidas = new java.util.concurrent.CopyOnWriteArrayList<>();
        try (ExecutorSiafi ex = new ExecutorSiafi(p -> {
            pedidas.add(p);
            return new ExecutorSiafi.Sessao() {
                public Navegador navegador() { return null; }
                public boolean viva() { return true; }
                public void close() { }
            };
        }, dh)) {
            java.util.concurrent.atomic.AtomicBoolean chamou = new java.util.concurrent.atomic.AtomicBoolean();
            ImpostosController c = new ImpostosController(estado, Map.of(Fase.PLANILHA, (e, in, nav) -> chamou.set(true)),
                    ex, impostos);
            c.executar(Fase.PLANILHA, Entrada.vazia()).get();
            assertTrue(chamou.get());
            assertEquals(java.util.List.of(impostos), pedidas);
        }
    }

    @Test
    void continuarRodaComRetomarVerdadeiro() throws Exception {
        boolean[] retomar = new boolean[1];
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> retomar[0] = in.retomar());
        c.continuar(Fase.PLANILHA, Entrada.comPlanilha(Path.of("a.xlsx"), 22)).get();
        assertTrue(retomar[0]);
        assertEquals(Situacao.CONCLUIDO, estado.situacao(Fase.PLANILHA));
    }

    @Test
    void continuarNoReinfPedeParaReaproveitarAAbaDoEfd() throws Exception {
        Entrada[] recebida = new Entrada[1];
        ImpostosController c = controlador(Fase.REINF, (e, in, nav) -> recebida[0] = in);
        c.continuar(Fase.REINF, Entrada.vazia()).get();
        assertTrue(recebida[0].reutilizarAbaDoReinf());
        assertTrue(recebida[0].retomar());
    }

    @Test
    void iniciarNoReinfENaPlanilhaNaoReaproveitaAba() throws Exception {
        Entrada[] recebida = new Entrada[1];
        ImpostosController reinf = controlador(Fase.REINF, (e, in, nav) -> recebida[0] = in);
        reinf.executar(Fase.REINF, Entrada.vazia()).get();
        assertFalse(recebida[0].reutilizarAbaDoReinf());
        ImpostosController planilha = controlador(Fase.PLANILHA, (e, in, nav) -> recebida[0] = in);
        planilha.continuar(Fase.PLANILHA, Entrada.comPlanilha(Path.of("a.xlsx"), 22)).get();
        assertFalse(recebida[0].reutilizarAbaDoReinf(), "a aba do Reinf não é da planilha");
        assertEquals(22, recebida[0].diaVencimento());
    }

    @Test
    void continuarNaoFazNadaOcupado() throws Exception {
        AtomicInteger chamadas = new AtomicInteger();
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> chamadas.incrementAndGet());
        estado.iniciar(Fase.PLANILHA); // ocupado
        c.continuar(Fase.PLANILHA, Entrada.vazia()).get();
        assertEquals(0, chamadas.get());
        assertEquals(Situacao.EM_ANDAMENTO, estado.situacao(Fase.PLANILHA));
    }

    @Test
    void recomecarDoZeroApagaOProgressoESoQuandoLivre(@TempDir Path dir) throws Exception {
        Path planilha = dir.resolve("p.xlsx");
        Path progresso = br.tesouraria.siafi.impostos.conferencia.ProgressoConferencia.caminho(planilha);
        Files.writeString(progresso, "x");
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> { });
        estado.iniciar(Fase.PLANILHA); // ocupado
        c.recomecarDoZero(planilha);
        assertTrue(Files.exists(progresso));
        estado.parou(Fase.PLANILHA, "t", "p", "m"); // livre
        c.recomecarDoZero(planilha);
        assertFalse(Files.exists(progresso));
    }

    @Test
    void eventosDeAndamentoAcionamAoMudar() {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> { });
        AtomicInteger n = new AtomicInteger();
        c.aoMudar(n::incrementAndGet);
        Andamento a = estado.andamentoDaPlanilha(() -> 1L);
        a.etapa("x");
        a.total(2);
        assertEquals(2, n.get());
    }

    @Test
    void interromperSoValeComOCartaoEmAndamento() {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> { });
        c.interromper(Fase.PLANILHA);
        assertFalse(estado.interrompida(), "pendente: sem efeito");
        estado.iniciar(Fase.PLANILHA);
        c.interromper(Fase.PLANILHA);
        assertTrue(estado.interrompida());
    }

    @Test
    void recomecarDoZeroRecusaOcupadoELimpaTudoQuandoLivre(@org.junit.jupiter.api.io.TempDir java.nio.file.Path pasta) throws Exception {
        java.nio.file.Path planilha = pasta.resolve("p.xlsx");
        java.nio.file.Files.writeString(planilha, "x");
        java.nio.file.Path progresso = br.tesouraria.siafi.impostos.conferencia.ProgressoConferencia.caminho(planilha);
        java.nio.file.Files.writeString(progresso, "x");
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> { });
        var a = estado.andamentoDaPlanilha(() -> 1L);
        a.total(5);
        estado.iniciar(Fase.PLANILHA); // em andamento (e zera o andamento)
        a.total(5);
        AtomicInteger mudou = new AtomicInteger();
        c.aoMudar(mudou::incrementAndGet);
        c.recomecarDoZero(planilha);
        assertTrue(java.nio.file.Files.exists(progresso), "ocupado: nada é apagado");
        assertEquals(5, estado.andamentoPlanilha().total());
        estado.parou(Fase.PLANILHA, "t", "p", "m");
        c.recomecarDoZero(planilha);
        assertFalse(java.nio.file.Files.exists(progresso));
        assertEquals(0, estado.andamentoPlanilha().total());
        assertEquals(Situacao.PENDENTE, estado.situacao(Fase.PLANILHA));
        assertEquals(1, mudou.get());
    }

    @Test
    void motivoDeForaDeOrdemCitaACausa() {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> { });
        assertEquals("", c.motivoDeForaDeOrdem(Fase.PLANILHA));
        assertTrue(c.motivoDeForaDeOrdem(Fase.REINF).contains("não foi concluído nesta sessão"));
        estado.iniciar(Fase.PLANILHA);
        estado.aguardarUsuario(Fase.PLANILHA, "revisar");
        assertTrue(c.motivoDeForaDeOrdem(Fase.REINF).contains("NP divergente"));
        estado.parou(Fase.PLANILHA, "t", "p", "m");
        assertTrue(c.motivoDeForaDeOrdem(Fase.REINF).contains("parou"));
        estado.iniciar(Fase.PLANILHA);
        estado.concluir(Fase.PLANILHA);
        assertEquals("", c.motivoDeForaDeOrdem(Fase.REINF));
        assertTrue(c.motivoDeForaDeOrdem(Fase.DCTFWEB).contains("cartão 2"));
    }

    private java.nio.file.Path conferida(java.nio.file.Path pasta, String nome, boolean comLinha) throws Exception {
        java.nio.file.Path arq = pasta.resolve(nome);
        try (var wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook()) {
            var aba = wb.createSheet(br.tesouraria.siafi.impostos.planilha.PlanilhaImpostos.ABA_REINF);
            var cab = aba.createRow(0);
            var nomes = br.tesouraria.siafi.impostos.planilha.PlanilhaImpostos.CABECALHO_REINF;
            for (int i = 0; i < nomes.size(); i++) cab.createCell(i).setCellValue(nomes.get(i));
            if (comLinha) {
                var row = aba.createRow(1);
                row.createCell(0).setCellValue(552);
                row.createCell(1).setCellValue("11111111111111");
                row.createCell(2).setCellValue("17002");
                row.createCell(3).setCellValue("26/09/2026");
                row.createCell(4).setCellValue("OBS");
                row.createCell(5).setCellValue(100.0);
                row.createCell(6).setCellValue(1.5);
                row.createCell(7).setCellValue("");
            }
            try (var out = java.nio.file.Files.newOutputStream(arq)) { wb.write(out); }
        }
        return arq;
    }

    @Test
    void aceitarPlanilhaConferidaRecusaSemAbaReinfOuVaziaSemMudarOEstado(@org.junit.jupiter.api.io.TempDir java.nio.file.Path pasta) throws Exception {
        ImpostosController c = controlador(Fase.REINF, (e, in, nav) -> { });
        java.nio.file.Path semAba = pasta.resolve("semaba.xlsx");
        try (var wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook(); var out = java.nio.file.Files.newOutputStream(semAba)) {
            wb.createSheet("Planilha1");
            wb.write(out);
        }
        assertTrue(c.aceitarPlanilhaConferida(semAba).contains("aba Reinf"));
        assertNotNull(c.aceitarPlanilhaConferida(conferida(pasta, "vazia.xlsx", false)), "sem pagamentos: recusada");
        assertTrue(c.aceitarPlanilhaConferida(pasta.resolve("nao-existe.xlsx")) != null);
        assertTrue(estado.planilhaConferida().isEmpty());
    }

    @Test
    void aceitarPlanilhaDiferenteZeraBeneficiariosEMesmaNao(@org.junit.jupiter.api.io.TempDir java.nio.file.Path pasta) throws Exception {
        ImpostosController c = controlador(Fase.REINF, (e, in, nav) -> { });
        java.nio.file.Path a = conferida(pasta, "a.xlsx", true);
        java.nio.file.Path b = conferida(pasta, "b.xlsx", true);
        assertNull(c.aceitarPlanilhaConferida(a));
        estado.iniciarBeneficiario(3);
        estado.concluirBeneficiario(3);
        assertNull(c.aceitarPlanilhaConferida(a));
        assertEquals(4, estado.proximoBeneficiario().getAsInt(), "mesma planilha: progresso mantido");
        assertNull(c.aceitarPlanilhaConferida(b));
        assertEquals(b, estado.planilhaConferida().orElseThrow());
        assertTrue(estado.proximoBeneficiario().isEmpty(), "outra planilha: progresso zerado");
    }

    @Test
    void aceitarGuiaGuardaOPdfEConcluirManualDoCartao3ForaDeOrdem() {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> { });
        c.aceitarGuia(java.nio.file.Path.of("guia.pdf"));
        assertEquals(java.nio.file.Path.of("guia.pdf"), estado.guiaPdf().orElseThrow());
        // fora de ordem não é recusado em silêncio: a validação normal dos passos e do PDF é que responde
        assertThrows(IllegalArgumentException.class, () ->
                c.concluirManual(Fase.DCTFWEB, java.util.List.of(false, false, false, false, false), null));
    }

    @Test
    void concluirManualSemPdfConcluiOCartao3EMantemAGuiaJaInformada() {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> { });
        estado.concluir(Fase.PLANILHA);
        estado.concluir(Fase.REINF);
        c.aceitarGuia(java.nio.file.Path.of("guia.pdf"));
        c.concluirManual(Fase.DCTFWEB, java.util.List.of(true, true, true, true, true), null);
        assertEquals(Situacao.CONCLUIDO, estado.situacao(Fase.DCTFWEB));
        assertEquals(java.nio.file.Path.of("guia.pdf"), estado.guiaPdf().orElseThrow());
    }

    @Test
    void aceitarPlanilhaConferidaEAceitarGuiaRecusamComExecucaoEmAndamento(@org.junit.jupiter.api.io.TempDir java.nio.file.Path pasta) throws Exception {
        ImpostosController c = controlador(Fase.REINF, (e, in, nav) -> { });
        java.nio.file.Path a = conferida(pasta, "a.xlsx", true);
        c.ocupadoNaOutra(() -> true);
        assertEquals("Há uma execução em andamento; espere terminar.", c.aceitarPlanilhaConferida(a));
        assertTrue(estado.planilhaConferida().isEmpty());
        c.aceitarGuia(java.nio.file.Path.of("guia.pdf"));
        assertTrue(estado.guiaPdf().isEmpty(), "ocupado: a guia não é trocada");
        c.ocupadoNaOutra(() -> false);
        assertNull(c.aceitarPlanilhaConferida(a));
        c.aceitarGuia(java.nio.file.Path.of("guia.pdf"));
        assertTrue(estado.guiaPdf().isPresent());
    }

    private static final DadosUnidade A = new DadosUnidade("12345678000195", "160804", "09/2026");

    private ImpostosController comDados(DadosUnidade d) {
        estado.dados(d);
        estado.iniciarBeneficiario(2);
        estado.concluirBeneficiario(2);
        return new ImpostosController(estado, Map.of(), executor);
    }

    @Test
    void aplicarDadosGuardaEMantemBeneficiariosSeCnpjEPeriodoIguais() {
        ImpostosController c = comDados(A);
        ImpostosController.ResultadoAplicar r = c.aplicarDados(new DadosUnidade(A.cnpj(), "999999", A.periodo()));
        assertTrue(r.aplicado());
        assertEquals("", r.aviso());
        assertEquals("999999", estado.dados().ug());
        assertEquals(3, estado.proximoBeneficiario().getAsInt());
    }

    @Test
    void aplicarDadosComCnpjNovoZeraBeneficiariosEAvisa() {
        ImpostosController c = comDados(A);
        ImpostosController.ResultadoAplicar r = c.aplicarDados(new DadosUnidade("11222333000181", "160804", "09/2026"));
        assertTrue(r.aplicado());
        assertEquals("O progresso dos beneficiários desta unidade foi zerado: o CNPJ ou o período mudou.", r.aviso());
        assertTrue(estado.proximoBeneficiario().isEmpty());
    }

    @Test
    void aplicarDadosComPeriodoNovoZeraBeneficiarios() {
        ImpostosController c = comDados(A);
        assertTrue(c.aplicarDados(new DadosUnidade(A.cnpj(), A.ug(), "10/2026")).aplicado());
        assertTrue(estado.proximoBeneficiario().isEmpty());
    }

    @Test
    void aplicarDadosRecusaOcupado() {
        ImpostosController c = comDados(A);
        estado.iniciar(Fase.PLANILHA);
        ImpostosController.ResultadoAplicar r = c.aplicarDados(DadosUnidade.VAZIO);
        assertFalse(r.aplicado());
        assertEquals("Há uma execução em andamento; espere terminar para mudar a unidade.", r.aviso());
        assertEquals(A, estado.dados());
    }

    @Test
    void ocupadoConsideraAOutra() {
        ImpostosController c = comDados(A);
        c.ocupadoNaOutra(() -> true);
        assertTrue(c.ocupado());
        assertFalse(c.podeExecutar(Fase.PLANILHA));
    }

    @Test
    void aplicarDadosRecusaNulo() {
        ImpostosController c = comDados(A);
        assertThrows(NullPointerException.class, () -> c.aplicarDados(null));
        assertEquals(A, estado.dados());
    }

    @Test
    void paradaDoFluxoDeixaPassoEmErro() throws Exception {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> {
            e.avancarPara(Fase.PLANILHA, "gercomp", "");
            throw new ParadaNoSiafiException("GERCOMP, passo Pesquisar.", "ER0001 inválido");
        });
        c.executar(Fase.PLANILHA, Entrada.vazia()).get();
        Passo p = estado.passos(Fase.PLANILHA).get(2);
        assertEquals("gercomp", p.id());
        assertEquals(EstadoPasso.ERRO, p.estado());
        assertEquals("GERCOMP, passo Pesquisar.", p.detalhe());
        assertEquals(EstadoPasso.OK, estado.passos(Fase.PLANILHA).get(0).estado());
    }

    @Test
    void ocupadoEnquantoAAcaoEsperaOUsuarioNoMeio() throws Exception {
        // a caixa "Agora é com você" fica dentro do cartão (a janela não é coberta): enquanto a ação espera o usuário,
        // nenhum outro cartão pode iniciar, senão a pergunta ficaria sem resposta na fila do executor
        java.util.concurrent.CountDownLatch esperando = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch solta = new java.util.concurrent.CountDownLatch(1);
        ImpostosController c = controlador(Fase.REINF, (e, in, nav) -> {
            e.aguardarUsuario(Fase.REINF, "Envie no Reinf.");
            esperando.countDown();
            try {
                solta.await();
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
            e.retomar(Fase.REINF);
        });
        assertTrue(c.emExecucao().isEmpty());
        var fim = c.executar(Fase.REINF, Entrada.vazia());
        assertTrue(esperando.await(5, java.util.concurrent.TimeUnit.SECONDS));
        assertEquals(Situacao.AGUARDANDO_USUARIO, estado.situacao(Fase.REINF));
        assertTrue(c.ocupado());
        assertFalse(c.podeExecutar(Fase.GUIA_NP));
        assertEquals(java.util.Optional.of(Fase.REINF), c.emExecucao());
        solta.countDown();
        fim.get(5, java.util.concurrent.TimeUnit.SECONDS);
        assertTrue(c.emExecucao().isEmpty());
        assertFalse(c.ocupado());
    }

    @Test
    void emExecucaoSomeTambemQuandoParaOuNemRoda() throws Exception {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> {
            throw new ParadaNoSiafiException("GERCOMP", "ER0001");
        });
        c.executar(Fase.PLANILHA, Entrada.vazia()).get();
        assertTrue(c.emExecucao().isEmpty());
        assertFalse(c.ocupado());
    }

    @Test
    void textoResumidoTemSituacaoEResumoSemAgoraESeuNemDetalhesTecnicos() throws Exception {
        ImpostosController c = controlador(Fase.GUIA_NP, (e, in, nav) -> { });
        estado.resumo(Fase.GUIA_NP, "PDF lido e conferido.");
        estado.passo(Fase.GUIA_NP, "registrar", EstadoPasso.ESPERANDO_VOCE, "registre você mesmo");
        estado.aguardarUsuario(Fase.GUIA_NP, "conferir o rascunho e registrar.");
        String t = c.textoResumido(Fase.GUIA_NP);
        assertTrue(t.startsWith("Aguardando você"), t);
        assertTrue(t.contains("PDF lido e conferido."), t);
        assertFalse(t.contains("Agora é seu"), t);
        assertFalse(t.contains("conferir o rascunho"), "o passo ESPERANDO_VOCE já diz o que é do usuário: " + t);
        estado.parou(Fase.GUIA_NP, "Guia", "Copiar a NP", "ER0001 inválido");
        t = c.textoResumido(Fase.GUIA_NP);
        assertTrue(t.startsWith("Parou"), t);
        assertFalse(t.contains("Tela:") || t.contains("ER0001"), "detalhes técnicos ficam recolhidos: " + t);
    }

    @Test
    void textoResumidoSemPassoDoUsuarioDizOQueEhSeuSemOPrefixoAntigo() {
        // cartão 1 com NP divergente: aguarda o usuário sem passo ESPERANDO_VOCE; o motivo não pode sumir
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> { });
        estado.aguardarUsuario(Fase.PLANILHA, "há NP que diverge da planilha.");
        String t = c.textoResumido(Fase.PLANILHA);
        assertTrue(t.contains("há NP que diverge da planilha."), t);
        assertFalse(t.contains("Agora é seu"), t);
    }

    @Test
    void textoResumidoDaParadaSemPassoComErroTrazOMotivo() throws Exception {
        // parou antes de qualquer passo (Chrome fechado, ação ausente): sem linha ERRO, o motivo vai no texto
        ImpostosController c = new ImpostosController(estado, Map.of(), executor);
        c.executar(Fase.PLANILHA, Entrada.vazia()).get();
        String t = c.textoResumido(Fase.PLANILHA);
        assertTrue(t.startsWith("Parou") && t.contains("ainda não implementado nesta etapa"), t);
    }

    // ---- Retornar ao SIAFI (cartão 4): fecha as abas alheias, sem mudar nenhum cartão ----

    @Test
    void retornarAoSiafiRecusaComExecucaoEmAndamento() throws Exception {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> { });
        AtomicInteger chamadas = new AtomicInteger();
        c.retornoAoSiafi(nav -> { chamadas.incrementAndGet(); return "x"; });
        estado.iniciar(Fase.PLANILHA);
        assertEquals("Há uma execução em andamento; espere terminar.", c.retornarAoSiafi().get());
        estado.concluir(Fase.PLANILHA);
        c.ocupadoNaOutra(() -> true);
        assertEquals("Há uma execução em andamento; espere terminar.", c.retornarAoSiafi().get());
        assertEquals(0, chamadas.get());
    }

    @Test
    void retornarAoSiafiUsaAsPermissoesDoCartao4EDevolveAMensagemSemMudarOsCartoes() throws Exception {
        Permissions padrao = new Permissions(java.util.Set.of("imp"), java.util.Set.of(), java.util.Set.of(),
                java.util.Set.of(), Map.of(), java.util.Set.of(), java.util.Set.of(),
                java.util.Set.of(Permissions.FECHAR_ABAS_ALHEIAS));
        Permissions darf = new Permissions(java.util.Set.of("darf"), java.util.Set.of(), java.util.Set.of(),
                java.util.Set.of(), Map.of(), java.util.Set.of(), java.util.Set.of(),
                java.util.Set.of(Permissions.FECHAR_ABAS_ALHEIAS));
        java.util.List<Permissions> pedidas = new java.util.concurrent.CopyOnWriteArrayList<>();
        try (ExecutorSiafi ex = new ExecutorSiafi(p -> {
            pedidas.add(p);
            return new ExecutorSiafi.Sessao() {
                public Navegador navegador() { return null; }
                public boolean viva() { return true; }
                public void close() { }
            };
        }, padrao)) {
            ImpostosController c = new ImpostosController(estado, Map.of(), ex, padrao);
            c.permissoesDaFase(Fase.GUIA_NP, darf);
            estado.concluir(Fase.PLANILHA);
            java.util.concurrent.CountDownLatch rodando = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.CountDownLatch liberar = new java.util.concurrent.CountDownLatch(1);
            AtomicInteger mudancas = new AtomicInteger();
            c.aoMudar(mudancas::incrementAndGet);
            c.retornoAoSiafi(nav -> {
                rodando.countDown();
                try { liberar.await(); } catch (InterruptedException e) { throw new IllegalStateException(e); }
                return "Abas fechadas: 2. O Chrome está de volta ao SIAFI.";
            });
            java.util.concurrent.CompletableFuture<String> f = c.retornarAoSiafi();
            assertTrue(rodando.await(5, java.util.concurrent.TimeUnit.SECONDS));
            assertTrue(c.ocupado(), "enquanto fecha as abas nada mais começa");
            assertFalse(c.podeExecutar(Fase.REINF));
            assertEquals("Há uma execução em andamento; espere terminar.", c.retornarAoSiafi().get());
            liberar.countDown();
            assertEquals("Abas fechadas: 2. O Chrome está de volta ao SIAFI.", f.get(5, java.util.concurrent.TimeUnit.SECONDS));
            for (int i = 0; i < 100 && c.ocupado(); i++) Thread.sleep(10);
            assertFalse(c.ocupado());
            assertEquals(java.util.List.of(darf), pedidas);
            assertEquals(Situacao.CONCLUIDO, estado.situacao(Fase.PLANILHA));
            for (Fase fase : new Fase[] {Fase.REINF, Fase.DCTFWEB, Fase.GUIA_NP}) {
                assertEquals(Situacao.PENDENTE, estado.situacao(fase), fase.name());
            }
            assertTrue(c.emExecucao().isEmpty());
            assertTrue(mudancas.get() >= 2, "a tela redesenha ao começar e ao terminar");
        }
    }

    @Test
    void retornarAoSiafiComErroDevolveMensagemSemLancar() throws Exception {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> { });
        c.retornoAoSiafi(nav -> { throw new IllegalStateException("https://segredo/cnpj=123"); });
        String m = c.retornarAoSiafi().get(5, java.util.concurrent.TimeUnit.SECONDS);
        assertEquals("Não consegui fechar as abas: IllegalStateException", m);
        for (int i = 0; i < 100 && c.ocupado(); i++) Thread.sleep(10);
        assertFalse(c.ocupado(), "depois do erro o app fica livre");
        for (Fase fase : Fase.values()) assertEquals(Situacao.PENDENTE, estado.situacao(fase));
    }

    @Test
    void retornarAoSiafiSemChromeDevolveMensagemSemLancar() throws Exception {
        try (ExecutorSiafi ex = new ExecutorSiafi(() -> {
            throw new ParadaNoSiafiException("O Chrome da ferramenta não está aberto.", null);
        })) {
            ImpostosController c = new ImpostosController(estado, Map.of(), ex);
            String m = c.retornarAoSiafi().get(5, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals("Não consegui falar com o Chrome da ferramenta; nada foi fechado.", m);
            for (int i = 0; i < 100 && c.ocupado(); i++) Thread.sleep(10);
            assertFalse(c.ocupado());
        }
    }

    @Test
    void retornarAoSiafiPorPadraoUsaOFecharAbasAlheiasDoNavegador() throws Exception {
        br.tesouraria.siafi.core.navegacao.PaginasFalsas chrome = new br.tesouraria.siafi.core.navegacao.PaginasFalsas();
        var siafi = chrome.abrir("https://siafi.tesouro.gov.br/siafi2026/principal.jsf");
        chrome.abrir("https://servicos.receitafederal.gov.br/");
        Permissions p = br.tesouraria.siafi.impostos.ImpostosPermissions.darf();
        Navegador nav = new Navegador(siafi.pagina, br.tesouraria.siafi.core.seletores.Seletores.padrao(),
                new br.tesouraria.siafi.core.navegacao.GuardaDialogos(), java.time.Duration.ofSeconds(1), p);
        try (ExecutorSiafi ex = new ExecutorSiafi(() -> new ExecutorSiafi.Sessao() {
            public Navegador navegador() { return nav; }
            public boolean viva() { return true; }
            public void close() { }
        })) {
            ImpostosController c = new ImpostosController(estado, Map.of(), ex,
                    br.tesouraria.siafi.impostos.ImpostosPermissions.padrao());
            assertEquals("Abas fechadas: 1. O Chrome está de volta ao SIAFI.",
                    c.retornarAoSiafi().get(5, java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(1, chrome.abertas());
            assertFalse(siafi.fechada);
        }
    }

    /** Teste real de 15/10/2026: o usuário tinha fechado a aba do SIAFI; agora a que fica vai ao login fixo. */
    @Test
    void retornarAoSiafiSemAbaDoSiafiFechaAsOutrasEAbreOLogin() throws Exception {
        br.tesouraria.siafi.core.navegacao.PaginasFalsas chrome = new br.tesouraria.siafi.core.navegacao.PaginasFalsas();
        var receita = chrome.abrir("https://servicos.receitafederal.gov.br/servico/x?cnpj=123");
        chrome.abrir("https://cav.receita.fazenda.gov.br/reinf");
        chrome.abrir("about:blank");
        Navegador nav = new Navegador(receita.pagina, br.tesouraria.siafi.core.seletores.Seletores.padrao(),
                new br.tesouraria.siafi.core.navegacao.GuardaDialogos(), java.time.Duration.ofSeconds(1),
                br.tesouraria.siafi.impostos.ImpostosPermissions.darf());
        try (ExecutorSiafi ex = new ExecutorSiafi(() -> new ExecutorSiafi.Sessao() {
            public Navegador navegador() { return nav; }
            public boolean viva() { return true; }
            public void close() { }
        })) {
            ImpostosController c = new ImpostosController(estado, Map.of(), ex,
                    br.tesouraria.siafi.impostos.ImpostosPermissions.padrao());
            assertEquals("Abas fechadas: 2. Abri o SIAFI; se pedir login, entre com o token A3.",
                    c.retornarAoSiafi().get(5, java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(1, chrome.abertas());
            assertEquals(java.util.List.of(br.tesouraria.siafi.core.conexao.ConexaoController.URL_LOGIN), receita.navegadaPara);
            for (Fase fase : Fase.values()) assertEquals(Situacao.PENDENTE, estado.situacao(fase));
        }
    }

    @Test
    void novoPagamentoZeraOsCartoesEMantemDadosERegistro() {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> { });
        assertEquals(ImpostosController.NOVO_SEM_DADOS, c.novoPagamento());
        DadosUnidade dados = new DadosUnidade("11222333000181", "", "09/2026");
        estado.dados(dados);
        for (Fase f : Fase.values()) { estado.iniciar(f); estado.concluir(f); }
        estado.guiaPdf(Path.of("guia.pdf"));
        estado.guiaPreenchida("DOC-1");
        assertNull(c.novoPagamento());
        assertEquals(2, estado.numeroPagamento());
        for (Fase f : Fase.values()) assertEquals(Situacao.PENDENTE, estado.situacao(f));
        assertTrue(estado.guiaPdf().isEmpty());
        assertEquals(dados, estado.dados());
        assertEquals(java.util.OptionalInt.of(1), estado.pagamentoDaGuia("DOC-1"));
        assertTrue(c.novoPagamento().contains("ainda não começou"), "dois cliques não pulam um número");
        assertEquals(2, estado.numeroPagamento());
    }

    @Test
    void novoPagamentoRecusadoComExecucaoEmAndamento() {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> { });
        estado.dados(new DadosUnidade("11222333000181", "", "09/2026"));
        estado.iniciar(Fase.PLANILHA);
        assertNotNull(c.novoPagamento());
        assertEquals(1, estado.numeroPagamento());
        assertEquals(Situacao.EM_ANDAMENTO, estado.situacao(Fase.PLANILHA));
    }

    @Test
    void voltarAoPagamentoAnteriorSoSemNadaFeito() {
        ImpostosController c = controlador(Fase.PLANILHA, (e, in, nav) -> { });
        estado.dados(new DadosUnidade("11222333000181", "", "09/2026"));
        assertFalse(c.podeVoltarAoPagamentoAnterior());
        c.novoPagamento();
        c.voltarAoPagamentoAnterior();
        assertEquals(1, estado.numeroPagamento());
        c.novoPagamento();
        estado.guiaPdf(Path.of("guia.pdf"));
        c.voltarAoPagamentoAnterior();
        assertEquals(2, estado.numeroPagamento());
    }

    @Test
    void trocarOPeriodoTrazOPagamentoDaqueleMes(@TempDir Path pastaDoRegistro) {
        EstadoImpostos e = new EstadoImpostos(br.tesouraria.siafi.impostos.Unidade.MATRIZ, pastaDoRegistro);
        e.dados(new DadosUnidade("11222333000181", "", "09/2026"));
        e.novoPagamento();
        e.dados(new DadosUnidade("11222333000181", "", "10/2026"));
        assertEquals(1, e.numeroPagamento());
        e.dados(new DadosUnidade("11222333000181", "", "09/2026"));
        assertEquals(2, e.numeroPagamento());
    }
}
