package br.tesouraria.siafi.impostos.reinf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.ReinfPage.LinhaTotalizador;
import br.tesouraria.siafi.core.telas.ReinfPage.Parte;
import br.tesouraria.siafi.core.telas.ReinfPage.Totalizador;
import br.tesouraria.siafi.impostos.planilha.PlanilhaException;
import br.tesouraria.siafi.impostos.planilha.PlanilhaImpostos;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf.Beneficiario;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf.Natureza;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf.Pagamento;
import br.tesouraria.siafi.impostos.planilha.RegistroReinf;
import br.tesouraria.siafi.impostos.ui.EstadoImpostos;
import br.tesouraria.siafi.impostos.ui.EstadoPasso;
import br.tesouraria.siafi.impostos.ui.Passo;
import br.tesouraria.siafi.impostos.ui.Fase;
import br.tesouraria.siafi.impostos.ui.Situacao;

/** Espelha scripts/tests/reinf_impostos/test_preencher.py, mais os casos de retomada do plano (Review Focus 1). */
class ReinfServiceTest {
    private static final String BTL = "12345678000195";
    private static final String A = "11111111000111";
    private static final String B = "22222222000122";
    private static final String C = "33333333000133";

    @TempDir
    Path pasta;

    private final List<Object> ordem = new ArrayList<>();
    private final List<String> textos = new ArrayList<>();
    private final List<Totalizador> totalizadores = new ArrayList<>();
    private final EstadoImpostos estado = new EstadoImpostos();
    private boolean logado = true;
    private boolean receitaPedeCaptcha = false;
    private int inconsistencias = 0;
    private int aberturas = 0;
    private int falharNaAbertura = -1;
    private ParadaNoSiafiException falharNoTotalizador;
    private boolean abaDoReinfAberta = true;
    private boolean contribuinteErrado = false;
    private int consultasDeLogin = 0;
    private boolean respostaDaRetomada = true;
    private final List<String> perguntas = new ArrayList<>();
    private Runnable perguntaEspia = () -> { };

    @BeforeEach
    void preparaEstado() {
        estado.iniciar(Fase.PLANILHA);
        estado.concluir(Fase.PLANILHA);
        estado.iniciar(Fase.REINF);
    }

    // ---- planilha e dados

    private static Pagamento pag(int np, long base, long ret) {
        return new Pagamento(np, "26/09/2026", "OBS " + np, base, ret);
    }

    private static RegistroReinf reg(int np, String cnpj, String nat, long base, long ret, String obs, String nome) {
        return new RegistroReinf(np, cnpj, nat, "26/09/2026", obs, base, ret, nome);
    }

    private static RegistroReinf reg(int np, String cnpj, String nat, long base, long ret) {
        return reg(np, cnpj, nat, base, ret, "OBS " + np, "");
    }

    private Path planilha(RegistroReinf... registros) throws IOException {
        Path arquivo = pasta.resolve("conferido.xlsx");
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            var aba = wb.createSheet(PlanilhaImpostos.ABA_REINF);
            Row cab = aba.createRow(0);
            for (int i = 0; i < PlanilhaImpostos.CABECALHO_REINF.size(); i++) {
                cab.createCell(i).setCellValue(PlanilhaImpostos.CABECALHO_REINF.get(i));
            }
            int linha = 1;
            for (RegistroReinf r : registros) {
                Row row = aba.createRow(linha++);
                row.createCell(0).setCellValue(r.np());
                row.createCell(1).setCellValue(r.cnpj());
                row.createCell(2).setCellValue(r.natureza());
                row.createCell(3).setCellValue(r.dataEmissao());
                row.createCell(4).setCellValue(r.observacao());
                row.createCell(5).setCellValue(r.baseCentavos() / 100.0);
                row.createCell(6).setCellValue(r.totalCentavos() / 100.0);
                row.createCell(7).setCellValue(r.nome());
            }
            try (OutputStream out = Files.newOutputStream(arquivo)) {
                wb.write(out);
            }
        }
        return arquivo;
    }

    private static Totalizador tot(String periodo, String cnpj, LinhaTotalizador... linhas) {
        return new Totalizador(periodo, cnpj, List.of(linhas));
    }

    private static LinhaTotalizador lin(String nat, String codigo, long base, long ret) {
        return new LinhaTotalizador(nat, codigo, base, ret);
    }

    private static Beneficiario benef(String cnpj, Natureza... nats) {
        return new Beneficiario(cnpj, nats.length > 0 ? List.of(nats)
                : List.of(new Natureza("17002", List.of(pag(1, 100000, 1500)))));
    }

    // ---- fakes

    private final ReinfService.Dialogo dialogo = new ReinfService.Dialogo() {
        @Override public void avisar(String texto) { ordem.add("avisar"); textos.add(texto); }
        @Override public void esperarUsuario(String texto) { ordem.add("esperar:" + texto.substring(0, Math.min(25, texto.length()))); }
        @Override public boolean confirmar(String pergunta) {
            ordem.add("confirmar");
            perguntas.add(pergunta);
            perguntaEspia.run();
            return respostaDaRetomada;
        }
    };

    private final ReinfService.Reinf reinf = new ReinfService.Reinf() {
        @Override public void conferirBoasVindas(String cnpj) { ordem.add("boas_vindas"); }
        @Override public void abrirInclusaoR4020() {
            aberturas++;
            if (aberturas == falharNaAbertura) {
                throw new ParadaNoSiafiException("EFD-Reinf, abrir Incluir pagamento/crédito: Não consegui clicar", null);
            }
            ordem.add("r4020");
        }
        @Override public void preencherIdentificacao(String periodo, String estab, String benef) {
            ordem.add(List.of("ident", periodo, estab, benef));
        }
        @Override public void incluirNatureza(String grupo, String natureza) { ordem.add(List.of("natureza", grupo, natureza)); }
        @Override public void incluirPagamento(String natureza, String data, List<Parte> partes, String obs) {
            ordem.add(List.of("pagamento", natureza, partes, obs));
        }
        @Override public int lerInconsistencias() { return inconsistencias; }
        @Override public void esperarTotalizador(Duration timeout, Consumer<String> aoMensagem) {
            if (falharNoTotalizador != null) throw falharNoTotalizador;
            ordem.add("espera_totalizador");
        }
        @Override public Totalizador lerTotalizador() { return totalizadores.remove(0); }
        @Override public void incluirNovoPagamento() { ordem.add("novo_pagamento"); }
        @Override public void abrirInclusaoR4020PeloMenu() { ordem.add("menu_r4020"); }
        @Override public void conferirContribuinteNoFormulario(String cnpj) {
            ordem.add(List.of("contribuinte", cnpj));
            if (contribuinteErrado) {
                throw new ParadaNoSiafiException("EFD-Reinf, conferir o contribuinte: O EFD-Reinf aberto é de outro contribuinte, "
                        + "não o da unidade. Nada foi preenchido", null);
            }
        }
    };

    private final ReinfService.Portal portal = new ReinfService.Portal() {
        @Override public boolean logado() { consultasDeLogin++; return logado; }
        @Override public void garantirLogin() {
            consultasDeLogin++;
            if (!logado) throw new ParadaNoSiafiException("Receita Federal, conferir o login: Não vi a sessão iniciada na Receita", null);
        }
        @Override public void trocarRepresentacao(String cnpj, Consumer<String> avisar) {
            ordem.add("representar");
            // a ReceitaPage real avisa assim (e espera o usuário por dentro) quando a Receita pede o captcha
            if (receitaPedeCaptcha) avisar.accept("Se a Receita pedir captcha, resolva-o na tela (eu não resolvo).");
        }
        @Override public ReinfService.Reinf abrirReinf(String servico) { ordem.add("abrir_reinf"); return reinf; }
        @Override public java.util.Optional<ReinfService.Reinf> reinfJaAberto() {
            ordem.add("reinf_ja_aberto");
            return abaDoReinfAberta ? java.util.Optional.of(reinf) : java.util.Optional.empty();
        }
    };

    private void rodar(Path planilha, int comecarNo) {
        ReinfService.executar(portal, planilha, "09/2026", BTL, comecarNo, estado, dialogo);
    }

    private void retomar(Path planilha, int comecarNo) {
        ReinfService.executar(portal, planilha, "09/2026", BTL, comecarNo, true, estado, dialogo);
    }

    @SuppressWarnings("unchecked")
    private List<List<Object>> chamadas(String nome) {
        return ordem.stream().filter(o -> o instanceof List<?> l && nome.equals(l.get(0)))
                .map(o -> (List<Object>) o).toList();
    }

    // ---- período, resumo e comparação do totalizador

    @Test
    void periodoValidoEInvalido() {
        assertEquals("09/2026", ReinfService.validarPeriodo("09/2026"));
        for (String ruim : new String[] {"9/2026", "13/2026", "2026-09", ""}) {
            PlanilhaException e = assertThrows(PlanilhaException.class, () -> ReinfService.validarPeriodo(ruim));
            assertTrue(e.getMessage().contains("MM/AAAA"), e.getMessage());
        }
    }

    @Test
    void resumoDoPlanoNaoMostraCnpjNemValorEAvisaDataForaDoPeriodo() {
        var bs = List.of(benef(A,
                new Natureza("17002", List.of(pag(1, 100000, 1500),
                        new Pagamento(2, "03/10/2026", "OBS 2", 100000, 1500))),
                new Natureza("17099", List.of(pag(3, 100000, 1500)))));
        String texto = ReinfService.resumoDoPlano(bs, "08/2026", List.of());
        assertTrue(texto.contains("Detalhamentos de pagamento: 3"), texto);
        assertTrue(texto.contains("17002, 17099"), texto);
        assertTrue(texto.contains("NPs com data de emissão fora do período 08/2026: 1, 2, 3"), texto);
        assertFalse(texto.contains(A) || texto.contains("1000"), texto);
    }

    @Test
    void totalizadorQueConfere() {
        assertEquals(List.of(), ReinfService.compararTotalizador(benef(A), "09/2026",
                tot("09/2026", A, lin("17002", "6190", 100000, 1500))));
    }

    @Test
    void totalizadorSomaLinhasDeCodigosDeReceitaDiferentesDaMesmaNatureza() {
        assertEquals(List.of(), ReinfService.compararTotalizador(benef(A), "09/2026",
                tot("09/2026", A, lin("17002", "6190", 60000, 900), lin("17002", "6147", 40000, 600))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"periodo", "beneficiario", "base", "retido", "natureza"})
    void totalizadorQueDiverge(String caso) {
        Totalizador lido = switch (caso) {
            case "periodo" -> tot("08/2026", A, lin("17002", "6190", 100000, 1500));
            case "beneficiario" -> tot("09/2026", B, lin("17002", "6190", 100000, 1500));
            case "base" -> tot("09/2026", A, lin("17002", "6190", 100001, 1500));
            case "retido" -> tot("09/2026", A, lin("17002", "6190", 100000, 1499));
            default -> tot("09/2026", A, lin("17099", "6190", 100000, 1500));
        };
        String trecho = switch (caso) {
            case "periodo" -> "período";
            case "beneficiario" -> "beneficiário";
            case "natureza" -> "17099";
            default -> "17002";
        };
        List<String> problemas = ReinfService.compararTotalizador(benef(A), "09/2026", lido);
        assertFalse(problemas.isEmpty());
        assertTrue(problemas.stream().anyMatch(p -> p.contains(trecho)), problemas.toString());
    }

    // ---- fluxo completo com as telas simuladas

    private Path doisBeneficiarios() throws IOException {
        return planilha(reg(1, A, "17002", 100000, 1500), reg(2, A, "17002", 50000, 750), reg(3, A, "17099", 200, 3),
                reg(1, B, "17002", 100000, 1500));
    }

    @Test
    void fluxoFelizComDoisBeneficiarios() throws IOException {
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 150000, 2250), lin("17099", "6147", 200, 3)));
        totalizadores.add(tot("09/2026", B, lin("17002", "6190", 100000, 1500)));
        rodar(doisBeneficiarios(), 1);
        List<Object> estruturadas = ordem.stream().filter(o -> o instanceof List<?>).toList();
        assertEquals(List.of(
                List.of("ident", "09/2026", BTL, A), List.of("natureza", "17", "17002"),
                List.of("pagamento", "17002", List.of(new Parte("AGREGADA", 100000, 1500)), "OBS 1"),
                List.of("pagamento", "17002", List.of(new Parte("AGREGADA", 50000, 750)), "OBS 2"),
                List.of("natureza", "17", "17099"),
                List.of("pagamento", "17099", List.of(new Parte("AGREGADA", 200, 3)), "OBS 3"),
                List.of("ident", "09/2026", BTL, B), List.of("natureza", "17", "17002"),
                List.of("pagamento", "17002", List.of(new Parte("AGREGADA", 100000, 1500)), "OBS 1")), estruturadas);
        // o SERPRO só é pedido depois de o Reinf conferir; o novo pagamento só depois do totalizador do primeiro
        int boasVindas = ordem.indexOf("boas_vindas");
        int serpro = indiceComecaCom("esperar:O Reinf abriu");
        assertTrue(boasVindas < serpro);
        int espera = ordem.indexOf("espera_totalizador");
        int novo = ordem.indexOf("novo_pagamento");
        assertTrue(espera < novo && novo < ordem.subList(novo, ordem.size()).indexOf("r4020") + novo);
        assertEquals(1, ordem.stream().filter("novo_pagamento"::equals).count()); // nenhum depois do último
        assertEquals(3, estado.proximoBeneficiario().getAsInt());
        assertTrue(estado.beneficiarioAtual().isEmpty());
    }

    private int indiceComecaCom(String prefixo) {
        for (int i = 0; i < ordem.size(); i++) {
            if (ordem.get(i) instanceof String s && s.startsWith(prefixo)) return i;
        }
        return -1;
    }

    @Test
    void usuarioEPedidoParaEnviarCadaBeneficiarioAntesDeEsperarOTotalizador() throws IOException {
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 150000, 2250), lin("17099", "6147", 200, 3)));
        totalizadores.add(tot("09/2026", B, lin("17002", "6190", 100000, 1500)));
        rodar(doisBeneficiarios(), 1);
        long envios = ordem.stream().filter(o -> o instanceof String s && s.startsWith("esperar:Enviar o benefici")).count();
        assertEquals(2, envios);
        assertTrue(indiceComecaCom("esperar:Enviar o benefici") < ordem.indexOf("espera_totalizador"));
    }

    @Test
    void paraSeOReinfApontaInconsistenciasENaoPedeOEnvio() throws IOException {
        inconsistencias = 2;
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> rodar(planilha(reg(1, A, "17002", 100000, 1500)), 1));
        assertTrue(e.getMessage().contains("2 inconsistência"), e.getMessage());
        assertFalse(ordem.contains("espera_totalizador"));
        assertEquals(0, indiceComecaCom("esperar:Enviar o benefici") + 1);
    }

    @Test
    void paraSeOTotalizadorDivergeENaoSegueParaOProximo() throws IOException {
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 1, 1)));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> rodar(planilha(
                reg(1, A, "17002", 100000, 1500), reg(1, B, "17002", 100000, 1500)), 1));
        assertTrue(e.getMessage().contains("17002"), e.getMessage());
        assertFalse(ordem.contains("novo_pagamento"));
        assertEquals(1, ordem.stream().filter("r4020"::equals).count());
    }

    @Test
    void paraNaDivergenciaDoTotalizadorComOBeneficiarioNaMensagem() throws IOException {
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        totalizadores.add(tot("09/2026", B, lin("17002", "6190", 999, 1500)));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> rodar(planilha(
                reg(1, A, "17002", 100000, 1500), reg(1, B, "17002", 100000, 1500)), 1));
        assertTrue(e.getMessage().contains("beneficiário 2 de 2"), e.getMessage());
        // o 1 foi enviado e conferido; o 2 foi enviado pelo usuário mas NÃO conferiu: recomeçar no 2 é decisão dele
        assertTrue(e.getMessage().contains("já foi enviado") || e.getMessage().contains("pode já ter sido enviado"),
                e.getMessage());
        assertEquals(2, estado.proximoBeneficiario().getAsInt());
        assertEquals(2, estado.beneficiarioAtual().getAsInt());
    }

    @Test
    void pedeLoginSeNaoEstiverLogadoEParaSeContinuarSemLogin() throws IOException {
        logado = false;
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> rodar(planilha(reg(1, A, "17002", 100000, 1500)), 1));
        assertTrue(e.getMessage().contains("sessão"), e.getMessage());
        assertFalse(ordem.contains("representar"));
        assertTrue(indiceComecaCom("esperar:Não vi a sessão inici") >= 0);
    }

    @Test
    void naturezaForaDoGrupo17ParaAntesDePreencherANatureza() throws IOException {
        // a aba Reinf só aceita naturezas 1xxxx; o grupo 12 passa na planilha e para no fluxo
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> rodar(planilha(reg(1, A, "12001", 100000, 1500)), 1));
        assertTrue(e.getMessage().contains("grupo 17"), e.getMessage());
        assertTrue(chamadas("natureza").isEmpty());
    }

    @Test
    void correiosSeparaImpostosEmUmQuadroPorNpEResumoAvisa() throws IOException {
        String correios = "EMPRESA BRASILEIRA DE CORREIOS E TELEGRAFOS";
        totalizadores.add(tot("09/2026", A, lin("17006", "5979", 100000, 100), lin("17006", "5990", 100000, 65)));
        rodar(planilha(reg(7, A, "17006", 100000, 100, "RETENCAO CSLL", correios),
                reg(7, A, "17006", 100000, 65, "RETENCAO PIS/PASEP", correios)), 1);
        var pagamentos = chamadas("pagamento");
        assertEquals(1, pagamentos.size());
        assertEquals(List.of("pagamento", "17006",
                List.of(new Parte("CSLL", 100000, 100), new Parte("PIS", 100000, 65)),
                "RETENCAO CSLL / RETENCAO PIS/PASEP"), pagamentos.get(0));
        assertTrue(textos.get(0).contains("NPs com impostos em campos separados (lidos da Observação): 7"), textos.get(0));
    }

    @Test
    void comecarNoPulaOsJaEnviadosEOResumoAvisa() throws IOException {
        totalizadores.add(tot("09/2026", C, lin("17002", "6190", 100000, 1500)));
        rodar(planilha(reg(1, A, "17002", 100000, 1500), reg(1, B, "17002", 100000, 1500),
                reg(1, C, "17002", 100000, 1500)), 3);
        assertEquals(List.of(List.of("ident", "09/2026", BTL, C)), chamadas("ident"));
        assertTrue(textos.get(0).contains("COMEÇANDO NO BENEFICIÁRIO 3") && textos.get(0).contains("PULADOS"), textos.get(0));
    }

    @Test
    void beneficiarioEnviadoNaoEhPreenchidoDeNovo() throws IOException {
        // o estado diz que o 1 já foi enviado e conferido: quem chama passa o próximo (2)
        estado.iniciarBeneficiario(1);
        estado.concluirBeneficiario(1);
        totalizadores.add(tot("09/2026", B, lin("17002", "6190", 100000, 1500)));
        rodar(planilha(reg(1, A, "17002", 100000, 1500), reg(1, B, "17002", 100000, 1500)),
                estado.proximoBeneficiario().getAsInt());
        assertEquals(List.of(List.of("ident", "09/2026", BTL, B)), chamadas("ident"));
    }

    @Test
    void comecarNoForaDaFaixaPara() throws IOException {
        PlanilhaException e = assertThrows(PlanilhaException.class, () -> rodar(planilha(reg(1, A, "17002", 100000, 1500)), 2));
        assertTrue(e.getMessage().contains("entre 1 e 1"), e.getMessage());
        assertTrue(ordem.isEmpty(), "nada pode ter sido feito antes da validação");
    }

    @Test
    void falhaNoPreenchimentoDoTerceiroDizParaRecomecarNeleSemRepetirOsEnviados() throws IOException {
        falharNaAbertura = 3;
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        totalizadores.add(tot("09/2026", B, lin("17002", "6190", 100000, 1500)));
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> rodar(planilha(
                reg(1, A, "17002", 100000, 1500), reg(1, B, "17002", 100000, 1500), reg(1, C, "17002", 100000, 1500)), 1));
        assertTrue(Pattern.compile("NÃO foi enviado.*começar no beneficiário 3").matcher(e.getMessage()).find(), e.getMessage());
        assertEquals(3, estado.proximoBeneficiario().getAsInt());
        assertEquals(3, estado.beneficiarioAtual().getAsInt()); // em curso: a parada o guarda
    }

    @Test
    void falhaDepoisDoAvisoDeEnvioDizQuePodeTerSidoEnviado() throws IOException {
        falharNoTotalizador = new ParadaNoSiafiException("EFD-Reinf, aguardar o envio: O totalizador não apareceu a tempo", null);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> rodar(planilha(
                reg(1, A, "17002", 100000, 1500), reg(1, B, "17002", 100000, 1500)), 1));
        assertTrue(Pattern.compile("pode já ter sido enviado.*começar no beneficiário 2.*começar no beneficiário 1")
                .matcher(e.getMessage()).find(), e.getMessage());
        assertTrue(e.getMessage().contains("totalizador não apareceu"), e.getMessage());
    }

    @Test
    void estadoGuardaBeneficiarioEmCurso() throws IOException {
        // o preenchimento do 2 falha: o 1 fechou (próximo = 2) e o 2 está em curso
        falharNaAbertura = 2;
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        assertThrows(ParadaNoSiafiException.class, () -> rodar(planilha(
                reg(1, A, "17002", 100000, 1500), reg(1, B, "17002", 100000, 1500)), 1));
        assertEquals(2, estado.proximoBeneficiario().getAsInt());
        assertEquals(2, estado.beneficiarioAtual().getAsInt());
    }

    @Test
    void cartaoSoFechaDepoisDoUltimoTotalizadorConferido() throws IOException {
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        totalizadores.add(tot("09/2026", B, lin("17002", "6190", 1, 1))); // o último diverge
        assertThrows(ParadaNoSiafiException.class, () -> rodar(planilha(
                reg(1, A, "17002", 100000, 1500), reg(1, B, "17002", 100000, 1500)), 1));
        assertEquals(2, estado.proximoBeneficiario().getAsInt(), "o último não foi conferido: continua pendente");
    }

    @Test
    void esperasDoUsuarioMarcamOCartaoComoAguardandoEDepoisVoltamParaEmAndamento() throws IOException {
        List<Situacao> vistas = new ArrayList<>();
        ReinfService.Dialogo espiao = new ReinfService.Dialogo() {
            @Override public void avisar(String texto) { }
            @Override public void esperarUsuario(String texto) { vistas.add(estado.situacao(Fase.REINF)); }
        };
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        ReinfService.executar(portal, planilha(reg(1, A, "17002", 100000, 1500)), "09/2026", BTL, 1, estado, espiao);
        assertEquals(List.of(Situacao.AGUARDANDO_USUARIO, Situacao.AGUARDANDO_USUARIO, Situacao.AGUARDANDO_USUARIO), vistas);
        assertEquals(Situacao.EM_ANDAMENTO, estado.situacao(Fase.REINF)); // quem conclui é o controlador
        assertTrue(estado.resumo(Fase.REINF).orElseThrow().contains("Totalizador do beneficiário 1 confere"));
    }

    // ---- continuar de onde parou na aba do EFD-Reinf já aberta

    private Path tresBeneficiarios() throws IOException {
        return planilha(reg(1, A, "17002", 100000, 1500), reg(1, B, "17002", 100000, 1500), reg(1, C, "17002", 100000, 1500));
    }

    private int indiceDe(Object o) {
        return ordem.indexOf(o);
    }

    private int primeiraChamada(String nome) {
        for (int i = 0; i < ordem.size(); i++) {
            if (ordem.get(i) instanceof List<?> l && nome.equals(l.get(0))) return i;
        }
        return -1;
    }

    @Test
    void retomarNaAbaDoReinfPulaLoginRepresentacaoEAberturaEConfereOContribuinteAntesDePreencher() throws IOException {
        totalizadores.add(tot("09/2026", C, lin("17002", "6190", 100000, 1500)));
        retomar(tresBeneficiarios(), 3);
        assertEquals(0, consultasDeLogin, "não confere o login de novo");
        assertFalse(ordem.contains("representar"));
        assertFalse(ordem.contains("abrir_reinf"));
        assertFalse(ordem.contains("boas_vindas"));
        assertEquals(-1, indiceComecaCom("esperar:O Reinf abriu"), "o SERPRO já está aberto: não pede de novo");
        // aba achada > formulário novo pelo menu > contribuinte conferido > só então o preenchimento
        int achou = indiceDe("reinf_ja_aberto");
        int menu = indiceDe("menu_r4020");
        int contribuinte = primeiraChamada("contribuinte");
        int ident = primeiraChamada("ident");
        assertTrue(achou >= 0 && achou < menu && menu < contribuinte && contribuinte < ident, ordem.toString());
        assertEquals(List.of(List.of("contribuinte", BTL)), chamadas("contribuinte"));
        assertEquals(List.of(List.of("ident", "09/2026", BTL, C)), chamadas("ident"));
        assertEquals(4, estado.proximoBeneficiario().getAsInt());
    }

    @Test
    void retomarMarcaOsPassosJaFeitosComODetalhe() throws IOException {
        List<String> eventos = gravarPassos();
        totalizadores.add(tot("09/2026", C, lin("17002", "6190", 100000, 1500)));
        retomar(tresBeneficiarios(), 3);
        for (String id : List.of("login", "captcha", "representar", "abrir", "serpro")) {
            assertTrue(eventos.contains(id + ":OK:" + ReinfService.JA_FEITO), id + " " + eventos);
            assertFalse(eventos.stream().anyMatch(e -> e.startsWith(id + ":EM_CURSO") || e.startsWith(id + ":ESPERANDO_VOCE")),
                    id + " " + eventos);
        }
        assertTrue(eventos.contains("preencher:EM_CURSO:beneficiário 3 de 3"), eventos.toString());
        assertTrue(eventos.indexOf("serpro:OK:" + ReinfService.JA_FEITO) < eventos.indexOf("preencher:EM_CURSO:beneficiário 3 de 3"));
        assertTrue(estado.resumo(Fase.REINF).orElseThrow().contains("Retomando no beneficiário 3"),
                estado.resumo(Fase.REINF).orElseThrow());
    }

    @Test
    void retomarAbreOFormularioPeloMenuSoNoPrimeiroEDepoisSegueComoHoje() throws IOException {
        totalizadores.add(tot("09/2026", B, lin("17002", "6190", 100000, 1500)));
        totalizadores.add(tot("09/2026", C, lin("17002", "6190", 100000, 1500)));
        retomar(tresBeneficiarios(), 2);
        assertEquals(1, ordem.stream().filter("menu_r4020"::equals).count());
        assertEquals(1, chamadas("contribuinte").size());
        assertEquals(List.of(List.of("ident", "09/2026", BTL, B), List.of("ident", "09/2026", BTL, C)), chamadas("ident"));
        int novo = indiceDe("novo_pagamento");
        assertTrue(novo > primeiraChamada("ident") && novo < ordem.lastIndexOf("r4020"), ordem.toString());
        assertEquals(1, ordem.stream().filter("novo_pagamento"::equals).count());
        assertEquals(4, estado.proximoBeneficiario().getAsInt());
    }

    @Test
    void retomarSemAbaDoReinfParaSemPreencherNada() throws IOException {
        abaDoReinfAberta = false;
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> retomar(tresBeneficiarios(), 3));
        assertTrue(e.getMessage().contains("Não achei a aba do EFD-Reinf aberta. Use Iniciar, que passa pela Receita."),
                e.getMessage());
        assertFalse(ordem.contains("menu_r4020") || ordem.contains("r4020") || ordem.contains("representar")
                || ordem.contains("abrir_reinf"), ordem.toString());
        assertTrue(chamadas("ident").isEmpty() && chamadas("natureza").isEmpty() && chamadas("pagamento").isEmpty());
        assertEquals(0, consultasDeLogin);
    }

    @Test
    void retomarComOutroContribuinteParaAntesDePreencherEDizOndeRecomecar() throws IOException {
        contribuinteErrado = true;
        estado.iniciarBeneficiario(3);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> retomar(tresBeneficiarios(), 3));
        assertTrue(e.getMessage().contains("outro contribuinte"), e.getMessage());
        assertTrue(e.getMessage().contains("começar no beneficiário 3"), e.getMessage());
        assertFalse(e.getMessage().contains(BTL), "sem CNPJ na mensagem: " + e.getMessage());
        assertTrue(chamadas("ident").isEmpty() && chamadas("natureza").isEmpty() && chamadas("pagamento").isEmpty());
        assertFalse(ordem.contains("r4020"), "nada além do formulário aberto pelo menu");
        assertEquals(3, estado.proximoBeneficiario().getAsInt());
    }

    // ---- retomada: confirmar que o beneficiário N ainda não foi enviado, antes de preencher

    private static final String PERGUNTA_RETOMADA_3_DE_3 = "Retomar no beneficiário 3 de 3. Confira no Reinf que o "
            + "beneficiário 3 AINDA NÃO foi enviado. Pode preencher o beneficiário 3?";

    @Test
    void retomarPerguntaSeOBeneficiarioNAindaNaoFoiEnviadoDepoisDoContribuinteEAntesDePreencher() throws IOException {
        totalizadores.add(tot("09/2026", C, lin("17002", "6190", 100000, 1500)));
        retomar(tresBeneficiarios(), 3);
        assertEquals(List.of(PERGUNTA_RETOMADA_3_DE_3), perguntas);
        int contribuinte = primeiraChamada("contribuinte");
        int pergunta = indiceDe("confirmar");
        int ident = primeiraChamada("ident");
        assertTrue(contribuinte >= 0 && contribuinte < pergunta && pergunta < ident, ordem.toString());
        assertEquals(List.of(List.of("ident", "09/2026", BTL, C)), chamadas("ident"), "Sim: preenche a partir do N");
        assertEquals(4, estado.proximoBeneficiario().getAsInt());
    }

    @Test
    void retomarComNaoParaSemPreencherNada() throws IOException {
        respostaDaRetomada = false;
        estado.iniciarBeneficiario(3);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> retomar(tresBeneficiarios(), 3));
        assertEquals("EFD-Reinf: retomada cancelada por você; nada foi preenchido.", e.onde());
        assertEquals(null, e.respostaSiafi());
        assertEquals(List.of(PERGUNTA_RETOMADA_3_DE_3), perguntas);
        assertTrue(chamadas("ident").isEmpty() && chamadas("natureza").isEmpty() && chamadas("pagamento").isEmpty(),
                ordem.toString());
        assertFalse(ordem.contains("r4020") || ordem.contains("novo_pagamento"), ordem.toString());
        assertEquals(3, estado.proximoBeneficiario().getAsInt());
    }

    @Test
    void retomarSemTelaQueRespondaEhNao() throws IOException {
        // um Dialogo que não sabe perguntar (o padrão da interface) responde Não: nunca segue sozinho
        ReinfService.Dialogo semPergunta = new ReinfService.Dialogo() {
            @Override public void avisar(String texto) { }
            @Override public void esperarUsuario(String texto) { }
        };
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> ReinfService.executar(portal, tresBeneficiarios(),
                "09/2026", BTL, 3, true, estado, semPergunta));
        assertEquals("EFD-Reinf: retomada cancelada por você; nada foi preenchido.", e.onde());
        assertTrue(chamadas("ident").isEmpty() && chamadas("natureza").isEmpty() && chamadas("pagamento").isEmpty());
    }

    @Test
    void retomarPerguntaUmaVezSoNoPrimeiroBeneficiario() throws IOException {
        totalizadores.add(tot("09/2026", B, lin("17002", "6190", 100000, 1500)));
        totalizadores.add(tot("09/2026", C, lin("17002", "6190", 100000, 1500)));
        retomar(tresBeneficiarios(), 2);
        assertEquals(List.of("Retomar no beneficiário 2 de 3. Confira no Reinf que o beneficiário 2 AINDA NÃO foi "
                + "enviado. Pode preencher o beneficiário 2?"), perguntas);
    }

    @Test
    void aPerguntaDaRetomadaDeixaOPassoPreencherEsperandoVoceEDepoisVoltaAoPreenchimento() throws IOException {
        List<String> eventos = gravarPassos();
        List<Object> vistas = new ArrayList<>();
        perguntaEspia = () -> {
            vistas.add(estadoDoPasso("preencher"));
            vistas.add(estado.situacao(Fase.REINF));
        };
        totalizadores.add(tot("09/2026", C, lin("17002", "6190", 100000, 1500)));
        retomar(tresBeneficiarios(), 3);
        assertEquals(List.of(EstadoPasso.ESPERANDO_VOCE, Situacao.AGUARDANDO_USUARIO), vistas);
        int espera = eventos.indexOf("preencher:ESPERANDO_VOCE:" + PERGUNTA_RETOMADA_3_DE_3);
        int volta = eventos.lastIndexOf("preencher:EM_CURSO:beneficiário 3 de 3");
        assertTrue(espera >= 0 && espera < volta, eventos.toString());
    }

    @Test
    void iniciarNaoPerguntaDaRetomada() throws IOException {
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        rodar(planilha(reg(1, A, "17002", 100000, 1500)), 1);
        assertTrue(perguntas.isEmpty());
    }

    @Test
    void iniciarNaoProcuraAAbaDoReinfJaAberta() throws IOException {
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        rodar(planilha(reg(1, A, "17002", 100000, 1500)), 1);
        assertFalse(ordem.contains("reinf_ja_aberto") || ordem.contains("menu_r4020"), ordem.toString());
        assertTrue(chamadas("contribuinte").isEmpty());
        assertTrue(ordem.contains("boas_vindas"));
    }

    @Test
    void nuncaReferenciaOBotaoDeEnvioNemResolveCaptcha() throws IOException {
        Path base = Path.of("siafi-impostos/src/main/java/br/tesouraria/siafi/impostos");
        // ReinfService: só estas linhas podem citar o captcha (id do passo, cue do aviso, comentário, texto da tela)
        List<String> permitidas = List.of(
                "private static final string id_captcha = \"captcha\";",
                "/** trecho do aviso que a receitapage dá ao esperar o captcha (um teste confere que ele existe lá). */",
                "static final string palavra_do_aviso_de_captcha = \"pedir captcha\";",
                "// o captcha, se a receita pedir, acontece dentro da troca de representação (a tela avisa e espera o usuário):",
                "if (texto.tolowercase().contains(palavra_do_aviso_de_captcha)) {",
                "estado.passo(fase.reinf, id_captcha, estadopasso.esperando_voce, \"resolva o captcha na tela da receita\");");
        List<String> achadas = Files.readAllLines(base.resolve("reinf/ReinfService.java")).stream()
                .map(String::strip).filter(l -> l.toLowerCase().contains("captcha")).map(String::toLowerCase).toList();
        assertEquals(permitidas, achadas);
        String fluxo = Files.readString(base.resolve("reinf/ReinfService.java")).toLowerCase();
        for (String proibido : List.of("concluir e enviar", "rascunho", ".click(", ".press(", ".dispatchevent", ".evaluate(",
                "enviar(", "enviarbeneficiario")) {
            assertFalse(fluxo.contains(proibido), proibido);
        }
        String acao = Files.readString(base.resolve("ui/AcaoReinf.java")).toLowerCase();
        for (String proibido : List.of("concluir e enviar", "rascunho", "captcha")) assertFalse(acao.contains(proibido), proibido);
    }

    @Test
    void cueDoCaptchaExisteNoAvisoRealDaTelaReceita() throws IOException {
        String tela = Files.readString(Path.of("siafi-core/src/main/java/br/tesouraria/siafi/core/telas/ReceitaPage.java"));
        assertTrue(tela.toLowerCase().contains("se a receita " + ReinfService.PALAVRA_DO_AVISO_DE_CAPTCHA),
                "o aviso da ReceitaPage mudou: ajuste o cue do ReinfService");
    }

    @Test
    void paradaDuranteARepresentacaoComCaptchaEsperandoDeixaErroNoCaptcha() throws IOException {
        ReinfService.Portal parando = new ReinfService.Portal() {
            @Override public boolean logado() { return true; }
            @Override public void garantirLogin() { }
            @Override public void trocarRepresentacao(String cnpj, Consumer<String> avisar) {
                avisar.accept("Se a Receita pedir captcha, resolva-o na tela (eu não resolvo).");
                throw new ParadaNoSiafiException("Receita Federal, representar: O botão Representar não habilitou", null);
            }
            @Override public ReinfService.Reinf abrirReinf(String servico) { throw new AssertionError(); }
            @Override public java.util.Optional<ReinfService.Reinf> reinfJaAberto() { throw new AssertionError(); }
        };
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> ReinfService.executar(parando,
                planilha(reg(1, A, "17002", 100000, 1500)), "09/2026", BTL, 1, estado, dialogo));
        estado.parou(Fase.REINF, "Receita Federal", e.onde(), "");
        assertEquals(EstadoPasso.ERRO, estadoDoPasso("captcha"));
        assertEquals(EstadoPasso.OK, estadoDoPasso("login"));
        assertEquals(EstadoPasso.EM_CURSO, estadoDoPasso("representar"));
    }

    // ---- passos do cartão (Task 8)

    /** Cada mudança de estado ou detalhe de um passo, como "id:ESTADO:detalhe" (o que a tela veria). */
    private List<String> gravarPassos() {
        List<String> eventos = new ArrayList<>();
        List<Passo> antes = new ArrayList<>(estado.passos(Fase.REINF));
        estado.aoAndar(() -> {
            List<Passo> agora = estado.passos(Fase.REINF);
            for (int k = 0; k < agora.size(); k++) {
                if (!agora.get(k).equals(antes.get(k))) {
                    eventos.add(agora.get(k).id() + ":" + agora.get(k).estado() + ":" + agora.get(k).detalhe());
                    antes.set(k, agora.get(k));
                }
            }
        });
        return eventos;
    }

    private EstadoPasso estadoDoPasso(String id) {
        return estado.passos(Fase.REINF).stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow().estado();
    }

    @Test
    void passosNaOrdemParaUmBeneficiario() throws IOException {
        List<String> eventos = gravarPassos();
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        rodar(planilha(reg(1, A, "17002", 100000, 1500)), 1);
        List<String> ids = eventos.stream().map(e -> e.split(":")[0]).distinct().toList();
        assertEquals(List.of("login", "captcha", "representar", "abrir", "serpro", "preencher", "enviar", "totalizador"), ids);
        assertTrue(eventos.contains("login:EM_CURSO:"), eventos.toString());
        assertTrue(eventos.contains("serpro:ESPERANDO_VOCE:"), eventos.toString());
        assertTrue(eventos.contains("preencher:EM_CURSO:beneficiário 1 de 1"), eventos.toString());
        assertTrue(eventos.contains("enviar:ESPERANDO_VOCE:"), eventos.toString());
        assertTrue(eventos.indexOf("serpro:OK:") < eventos.indexOf("preencher:EM_CURSO:beneficiário 1 de 1"));
        assertTrue(eventos.indexOf("enviar:OK:") < eventos.indexOf("totalizador:EM_CURSO:"), eventos.toString());
        assertEquals(EstadoPasso.OK, estadoDoPasso("totalizador"));
    }

    /**
     * Onde o fluxo espera o captcha: dentro de {@code Portal.trocarRepresentacao} (ReceitaPage.trocarRepresentacao
     * avisa "Se a Receita pedir captcha..." e espera, até 3 minutos, o botão Representar habilitar). O fluxo não tem
     * como saber de fora; o aviso é o único sinal. A autenticação da aba do Reinf (conferirBoasVindas) não espera o
     * usuário: se faltar, para com mensagem. Por isso: sem aviso, o passo captcha só fecha OK; com aviso, fica
     * ESPERANDO_VOCE enquanto a representação espera e fecha OK quando o fluxo passa para a aba do Reinf (abrir).
     */
    @Test
    void captchaFicaOkAntesDeRepresentar() throws IOException {
        List<String> eventos = gravarPassos();
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        rodar(planilha(reg(1, A, "17002", 100000, 1500)), 1);
        assertFalse(eventos.stream().anyMatch(e -> e.startsWith("captcha:ESPERANDO_VOCE")), "sem captcha, sem espera");
        assertTrue(eventos.indexOf("captcha:OK:") < eventos.indexOf("representar:EM_CURSO:"), eventos.toString());
    }

    @Test
    void captchaPedidoPelaReceitaFicaEsperandoVoceEFechaOkAoAbrirOReinf() throws IOException {
        receitaPedeCaptcha = true;
        List<String> eventos = gravarPassos();
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        rodar(planilha(reg(1, A, "17002", 100000, 1500)), 1);
        int espera = eventos.indexOf("captcha:ESPERANDO_VOCE:Resolva o captcha na tela da Receita");
        assertTrue(espera > eventos.indexOf("representar:EM_CURSO:"), eventos.toString());
        int fecha = eventos.indexOf("captcha:OK:Resolva o captcha na tela da Receita");
        // o mesmo avancarPara(abrir) fecha o captcha: captcha e representar fecham no mesmo evento do abrir
        assertTrue(fecha > espera && fecha + 2 == eventos.indexOf("abrir:EM_CURSO:"), eventos.toString());
        assertEquals(EstadoPasso.OK, estadoDoPasso("captcha"));
    }

    @Test
    void loginNaoFeitoFicaEsperandoVoceNoPassoLogin() throws IOException {
        logado = false;
        List<EstadoPasso> vistos = new ArrayList<>();
        ReinfService.Dialogo espiao = new ReinfService.Dialogo() {
            @Override public void avisar(String texto) { }
            @Override public void esperarUsuario(String texto) {
                if (texto.startsWith("Não vi a sessão")) vistos.add(estadoDoPasso("login"));
            }
        };
        assertThrows(ParadaNoSiafiException.class, () -> ReinfService.executar(portal,
                planilha(reg(1, A, "17002", 100000, 1500)), "09/2026", BTL, 1, estado, espiao));
        assertEquals(List.of(EstadoPasso.ESPERANDO_VOCE), vistos);
    }

    @Test
    void cadaBeneficiarioReiniciaPreencherEnviarTotalizador() throws IOException {
        List<String> eventos = gravarPassos();
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        totalizadores.add(tot("09/2026", B, lin("17002", "6190", 100000, 1500)));
        rodar(planilha(reg(1, A, "17002", 100000, 1500), reg(1, B, "17002", 100000, 1500)), 1);
        int segundo = eventos.indexOf("preencher:EM_CURSO:beneficiário 2 de 2");
        assertTrue(segundo > 0, eventos.toString());
        assertTrue(eventos.subList(0, segundo).contains("totalizador:OK:1 de 2: 1 natureza · 1 detalhamento"), eventos.toString());
        assertTrue(eventos.subList(0, segundo).contains("totalizador:PENDENTE:"), "reiniciou: " + eventos);
        assertTrue(eventos.subList(0, segundo).contains("enviar:PENDENTE:"), eventos.toString());
        // login, representar, abrir e serpro não se repetem
        assertEquals(1, eventos.stream().filter("serpro:ESPERANDO_VOCE:"::equals).count());
        assertEquals(1, eventos.stream().filter("abrir:EM_CURSO:"::equals).count());
        assertEquals(2, eventos.stream().filter("enviar:ESPERANDO_VOCE:"::equals).count());
    }

    @Test
    void resumoCurtoDoBeneficiarioTrazNaturezasEDetalhamentos() throws IOException {
        // A: 17002 com 3 NPs e 17099 com 2 NPs (um detalhamento por NP) = 2 naturezas e 5 detalhamentos
        List<String> eventos = gravarPassos();
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 300000, 4500), lin("17099", "6147", 200000, 3000)));
        rodar(planilha(
                new RegistroReinf(1, A, "17002", "26/09/2026", "OBS 1", 100000, 1500, ""),
                new RegistroReinf(2, A, "17002", "26/09/2026", "OBS 2", 100000, 1500, ""),
                new RegistroReinf(3, A, "17002", "26/09/2026", "OBS 3", 100000, 1500, ""),
                new RegistroReinf(4, A, "17099", "26/09/2026", "OBS 4", 100000, 1500, ""),
                new RegistroReinf(5, A, "17099", "26/09/2026", "OBS 5", 100000, 1500, "")), 1);
        assertTrue(eventos.contains("totalizador:OK:1 de 1: 2 naturezas · 5 detalhamentos"), eventos.toString());
        assertFalse(eventos.stream().anyMatch(e -> e.contains(A)), "sem CNPJ nos passos");
    }

    @Test
    void paradaNoTotalizadorDeixaErroNoPassoTotalizador() throws IOException {
        falharNoTotalizador = new ParadaNoSiafiException("EFD-Reinf, esperar o totalizador: A tabela não apareceu", null);
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> rodar(planilha(reg(1, A, "17002", 100000, 1500)), 1));
        estado.parou(Fase.REINF, "EFD-Reinf", e.onde(), ""); // o que o ImpostosController faz
        assertEquals(EstadoPasso.ERRO, estadoDoPasso("totalizador"));
        Passo erro = estado.passos(Fase.REINF).stream().filter(p -> p.id().equals("totalizador")).findFirst().orElseThrow();
        assertTrue(erro.detalhe().contains(MensagensReinf.comExplicacao("EFD-Reinf, esperar o totalizador: A tabela não apareceu")),
                erro.detalhe());
        assertEquals(EstadoPasso.OK, estadoDoPasso("enviar"));
    }

    @Test
    void retomarNoBeneficiarioNPulaOsAnterioresSemRepetirPassos() throws IOException {
        List<String> eventos = gravarPassos();
        totalizadores.add(tot("09/2026", C, lin("17002", "6190", 100000, 1500)));
        rodar(planilha(reg(1, A, "17002", 100000, 1500), reg(1, B, "17002", 100000, 1500),
                reg(1, C, "17002", 100000, 1500)), 3);
        assertEquals(1, eventos.stream().filter(e -> e.startsWith("preencher:EM_CURSO:")).count(), eventos.toString());
        assertTrue(eventos.contains("preencher:EM_CURSO:beneficiário 3 de 3"), eventos.toString());
        assertTrue(eventos.contains("totalizador:OK:3 de 3: 1 natureza · 1 detalhamento"), eventos.toString());
        assertFalse(eventos.stream().anyMatch(e -> e.contains("beneficiário 1 de") || e.contains("beneficiário 2 de")));
    }

    @Test
    void esperarNaoApagaOsPassosJaMarcados() throws IOException {
        List<EstadoPasso> aoEsperarSerpro = new ArrayList<>();
        ReinfService.Dialogo espiao = new ReinfService.Dialogo() {
            @Override public void avisar(String texto) { }
            @Override public void esperarUsuario(String texto) {
                if (texto.startsWith("O Reinf abriu")) {
                    aoEsperarSerpro.add(estadoDoPasso("login"));
                    aoEsperarSerpro.add(estadoDoPasso("abrir"));
                    aoEsperarSerpro.add(estadoDoPasso("serpro"));
                }
            }
        };
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        ReinfService.executar(portal, planilha(reg(1, A, "17002", 100000, 1500)), "09/2026", BTL, 1, estado, espiao);
        assertEquals(List.of(EstadoPasso.OK, EstadoPasso.OK, EstadoPasso.ESPERANDO_VOCE), aoEsperarSerpro);
    }

    // ---- mais de um pagamento no mesmo mês

    /** O 1º pagamento declarou só o beneficiário A; o estado fica no 2º, com o cartão 2 em andamento. */
    private void segundoPagamentoComADeclarado() throws IOException {
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        rodar(planilha(reg(1, A, "17002", 100000, 1500)), 1);
        estado.concluir(Fase.REINF);
        estado.novoPagamento();
        estado.iniciar(Fase.REINF);
        ordem.clear();
        textos.clear();
        perguntas.clear();
    }

    @Test
    void segundoPagamentoIncluiSoQuemNaoFoiDeclarado() throws IOException {
        segundoPagamentoComADeclarado();
        totalizadores.add(tot("09/2026", B, lin("17002", "6190", 200000, 3000)));
        rodar(planilha(reg(1, A, "17002", 100000, 1500), reg(2, B, "17002", 200000, 3000)), 1);
        assertEquals(List.of(List.of("ident", "09/2026", BTL, B)), chamadas("ident"));
        assertTrue(textos.stream().anyMatch(t -> t.contains("1 linha(s) já declarada(s)")), textos.toString());
        assertTrue(perguntas.isEmpty());
        assertTrue(ordem.stream().anyMatch(o -> o.toString().startsWith("esperar:Se o período já foi fech")), ordem.toString());
    }

    @Test
    void segundoPagamentoSemNadaNovoParaAntesDaReceita() throws IOException {
        segundoPagamentoComADeclarado();
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class,
                () -> rodar(planilha(reg(1, A, "17002", 100000, 1500)), 1));
        assertTrue(e.onde().contains("nada para incluir"), e.onde());
        assertFalse(ordem.contains("representar"));
        assertTrue(chamadas("ident").isEmpty());
    }

    @Test
    void beneficiarioJaDeclaradoComNpNovaFicaParaRetificarNaMao() throws IOException {
        segundoPagamentoComADeclarado();
        totalizadores.add(tot("09/2026", B, lin("17002", "6190", 200000, 3000)));
        rodar(planilha(reg(1, A, "17002", 100000, 1500), reg(7, A, "17002", 50000, 750),
                reg(2, B, "17002", 200000, 3000)), 1);
        assertEquals(1, perguntas.size());
        assertTrue(perguntas.get(0).contains("7") && perguntas.get(0).contains("Retifique"), perguntas.get(0));
        assertFalse(perguntas.get(0).contains(A), "sem CNPJ na pergunta");
        assertEquals(List.of(List.of("ident", "09/2026", BTL, B)), chamadas("ident"));
    }

    @Test
    void naoSeguirSemORetificadoParaAntesDaReceita() throws IOException {
        segundoPagamentoComADeclarado();
        respostaDaRetomada = false;
        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> rodar(planilha(
                reg(7, A, "17002", 50000, 750), reg(2, B, "17002", 200000, 3000)), 1));
        assertTrue(e.onde().contains("parado por você"), e.onde());
        assertFalse(ordem.contains("representar"));
    }

    @Test
    void retomarDentroDoSegundoPagamentoNaoMudaANumeracao() throws IOException {
        segundoPagamentoComADeclarado();
        totalizadores.add(tot("09/2026", B, lin("17002", "6190", 200000, 3000)));
        falharNaAbertura = aberturas + 2;
        Path tudo = planilha(reg(1, A, "17002", 100000, 1500), reg(2, B, "17002", 200000, 3000), reg(3, C, "17002", 100000, 1500));
        assertThrows(ParadaNoSiafiException.class, () -> rodar(tudo, 1));
        assertEquals(java.util.OptionalInt.of(2), estado.proximoBeneficiario());
        ordem.clear();
        totalizadores.add(tot("09/2026", C, lin("17002", "6190", 100000, 1500)));
        rodar(tudo, 2);
        assertEquals(List.of(List.of("ident", "09/2026", BTL, C)), chamadas("ident"));
    }

    @Test
    void semRegistroDoPrimeiroPagamentoAvisa() throws IOException {
        estado.novoPagamento();
        estado.iniciar(Fase.REINF);
        totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        rodar(planilha(reg(1, A, "17002", 100000, 1500)), 1);
        assertTrue(textos.stream().anyMatch(t -> t.contains("não tem registro")), textos.toString());
    }

    @Test
    void repetirNoMesmoPagamentoAvisaNoPlano() throws IOException {
        Path arquivo = planilha(reg(1, A, "17002", 100000, 1500));
        for (int i = 0; i < 2; i++) totalizadores.add(tot("09/2026", A, lin("17002", "6190", 100000, 1500)));
        rodar(arquivo, 1);
        assertTrue(textos.stream().noneMatch(t -> t.contains("já foram enviados e conferidos neste pagamento")));
        rodar(arquivo, 1);
        assertTrue(textos.stream().anyMatch(t -> t.contains("já foram enviados e conferidos neste pagamento")));
    }
}
