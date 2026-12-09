package br.tesouraria.siafi.impostos.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.GarantirUg;
import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.darf.DarfService;
import br.tesouraria.siafi.impostos.conferencia.ConferenciaImpostosService.Resumo;
import br.tesouraria.siafi.impostos.planilha.PlanilhaException;

class AcaoPlanilhaTest {
    private static final Path SAIDA = Path.of("/tmp/x - conferido.xlsx");
    private final EstadoImpostos estado = new EstadoImpostos();

    private static Resumo resumo(List<String> vermelhos) {
        return new Resumo(SAIDA, 3, vermelhos, List.of(999), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), 4, List.of(), List.of(7));
    }

    @Test
    void sucessoGuardaAPlanilhaConferidaOResumoEReiniciaOsBeneficiarios() {
        estado.iniciarBeneficiario(5);
        estado.concluirBeneficiario(5);
        int[] dia = new int[1];
        AcaoPlanilha acao = new AcaoPlanilha((nav, planilha, d, and, ret) -> {
            dia[0] = d;
            and.etapa("lendo");
            return resumo(List.of());
        });
        estado.iniciar(Fase.PLANILHA);
        acao.executar(estado, Entrada.comPlanilha(Path.of("a.xlsx"), 23), null);
        assertEquals(23, dia[0]);
        assertEquals(SAIDA, estado.planilhaConferida().orElseThrow());
        assertTrue(estado.proximoBeneficiario().isEmpty());
        String texto = estado.resumo(Fase.PLANILHA).orElseThrow();
        assertTrue(texto.contains("Pagamentos gravados na aba Reinf: 4"));
        assertTrue(texto.contains("NÃO entraram na aba Reinf"));
        assertEquals(Situacao.EM_ANDAMENTO, estado.situacao(Fase.PLANILHA)); // quem conclui é o controlador
    }

    @Test
    void etapaNaoVaiParaOResumoEResumoFinalTrazOsTempos() {
        String[] resumoDuranteALeitura = new String[1];
        AcaoPlanilha acao = new AcaoPlanilha((nav, planilha, d, and, ret) -> {
            and.etapa("Lendo a NP 1 (1 de 1).");
            and.aviso("Descartei o progresso anterior: x");
            resumoDuranteALeitura[0] = estado.resumo(Fase.PLANILHA).orElse("");
            and.tempoNp(1, 14_000, java.util.Map.of("abrir NP", 6_000L));
            return resumo(List.of());
        });
        estado.iniciar(Fase.PLANILHA);
        acao.executar(estado, Entrada.comPlanilha(Path.of("a.xlsx"), 22), null);
        assertEquals("", resumoDuranteALeitura[0], "a etapa e o aviso só aparecem no painel, não no texto do cartão");
        String texto = estado.resumo(Fase.PLANILHA).orElseThrow();
        assertTrue(texto.contains("Tempo: 14 s no total; média 14 s por NP; mais lentas: abrir NP 6 s"), texto);
        assertFalse(texto.contains("Lendo a NP 1"));
    }

    @Test
    void comNpDivergenteAguardaOUsuarioERevisaoMasGuardaAPlanilha() {
        AcaoPlanilha acao = new AcaoPlanilha((nav, planilha, d, and, ret) -> resumo(List.of("NP 552: valor diferente")));
        estado.iniciar(Fase.PLANILHA);
        acao.executar(estado, Entrada.comPlanilha(Path.of("a.xlsx"), 22), null);
        assertEquals(Situacao.AGUARDANDO_USUARIO, estado.situacao(Fase.PLANILHA));
        assertTrue(estado.oQueESeu(Fase.PLANILHA).orElseThrow().contains("diverge"));
        assertEquals(SAIDA, estado.planilhaConferida().orElseThrow());
        assertTrue(estado.resumo(Fase.PLANILHA).orElseThrow().contains("NP 552: valor diferente"));
    }

    @Test
    void semPlanilhaEscolhidaParaSemAbrirOSiafi() {
        AcaoPlanilha acao = new AcaoPlanilha((nav, planilha, d, and, ret) -> fail("não deveria chamar"));
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> acao.executar(estado, Entrada.vazia(), null));
        assertTrue(p.onde().contains("planilha"));
    }

    @Test
    void erroDaPlanilhaViraParadaComAMensagemParaOUsuario() {
        AcaoPlanilha acao = new AcaoPlanilha((nav, planilha, d, and, ret) -> {
            throw new PlanilhaException("Não consegui gravar: feche a planilha no Excel e tente de novo");
        });
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class,
                () -> acao.executar(estado, Entrada.comPlanilha(Path.of("a.xlsx"), 22), null));
        assertTrue(p.getMessage().contains("feche a planilha no Excel"), p.getMessage());
        assertTrue(estado.planilhaConferida().isEmpty());
    }

    @Test
    void retomarChegaAoConferidor() {
        boolean[] recebido = new boolean[2];
        AcaoPlanilha acao = new AcaoPlanilha((nav, planilha, d, and, ret) -> {
            recebido[0] = true;
            recebido[1] = ret;
            return resumo(List.of());
        });
        estado.iniciar(Fase.PLANILHA);
        acao.executar(estado, Entrada.retomando(Path.of("a.xlsx"), 22), null);
        assertTrue(recebido[0]);
        assertTrue(recebido[1]);
        boolean[] normal = new boolean[1];
        normal[0] = true;
        AcaoPlanilha outra = new AcaoPlanilha((nav, planilha, d, and, ret) -> {
            normal[0] = ret;
            return resumo(List.of());
        });
        outra.executar(estado, Entrada.comPlanilha(Path.of("a.xlsx"), 22), null);
        assertFalse(normal[0]);
    }

    @Test
    void eventosDoConferidorChegamAoEstado() {
        AcaoPlanilha acao = new AcaoPlanilha((nav, planilha, d, and, ret) -> {
            and.etapa("lendo NP 1");
            and.total(5);
            and.npLida(new br.tesouraria.siafi.impostos.conferencia.Andamento.NpLida(1, 2026, "F", 100L,
                    br.tesouraria.siafi.impostos.conferencia.Andamento.NpLida.Situacao.CONFERE, ""));
            return resumo(List.of());
        });
        estado.iniciar(Fase.PLANILHA);
        acao.executar(estado, Entrada.comPlanilha(Path.of("a.xlsx"), 22), null);
        assertEquals(5, estado.andamentoPlanilha().total());
        assertEquals(1, estado.andamentoPlanilha().lidas().size());
        assertEquals("lendo NP 1", estado.andamentoPlanilha().etapa());
    }

    @Test
    void avisosPontuaisDoConferidorFicamNoEstadoDepoisDoResumo() {
        AcaoPlanilha acao = new AcaoPlanilha((nav, planilha, d, and, ret) -> {
            and.aviso("Descartei o progresso anterior: o período mudou");
            and.etapa("Lendo a NP 1");
            and.aviso("Não consegui gravar o progresso (IOException)");
            and.etapa("Gravando a planilha conferida.");
            return resumo(List.of());
        });
        estado.iniciar(Fase.PLANILHA);
        acao.executar(estado, Entrada.comPlanilha(Path.of("a.xlsx"), 22), null);
        assertEquals(List.of("Descartei o progresso anterior: o período mudou",
                "Não consegui gravar o progresso (IOException)"), estado.andamentoPlanilha().avisos());
    }

    @Test
    void passosDoEstadoAcompanhamAConferencia() {
        java.util.List<java.util.List<Passo>> durante = new java.util.ArrayList<>();
        AcaoPlanilha acao = new AcaoPlanilha((nav, planilha, d, and, ret) -> {
            and.passo("ler", "");
            and.passo("gercomp", "");
            and.passo("nps", "1 de 2");
            durante.add(estado.passos(Fase.PLANILHA));
            and.passo("nps", "2 de 2");
            and.passo("comparar", "");
            and.passo("gravar", "");
            return resumo(List.of());
        });
        estado.iniciar(Fase.PLANILHA);
        acao.executar(estado, Entrada.comPlanilha(Path.of("a.xlsx"), 22), null);
        Passo nps = durante.get(0).stream().filter(p -> p.id().equals("nps")).findFirst().orElseThrow();
        assertEquals(EstadoPasso.EM_CURSO, nps.estado());
        assertEquals("1 de 2", nps.detalhe());
        assertEquals(EstadoPasso.OK, durante.get(0).get(2).estado()); // gercomp (o passo "ug" é o primeiro)
        List<Passo> fim = estado.passos(Fase.PLANILHA);
        for (int i = 0; i < 5; i++) assertEquals(EstadoPasso.OK, fim.get(i).estado(), fim.get(i).id());
        assertEquals("gravar", fim.get(5).id());
        assertEquals(EstadoPasso.EM_CURSO, fim.get(5).estado()); // quem conclui é o controlador
    }

    // ---- Fase C: o cartão 1 garante a UG da unidade antes de abrir o GERCOMP ----

    private final List<String> ordem = new java.util.ArrayList<>();

    private DarfService.Dialogo dialogoQueResponde(boolean resposta) {
        return new DarfService.Dialogo() {
            public void avisar(String t) { }
            public void esperarUsuario(String t) { }
            public boolean confirmar(String p) { ordem.add("pergunta:" + p); return resposta; }
        };
    }

    private AcaoPlanilha acaoComUg(GarantiaDeUg g, boolean resposta) {
        return new AcaoPlanilha((nav, planilha, d, and, ret) -> {
            ordem.add("conferencia");
            return resumo(List.of());
        }, g, dialogoQueResponde(resposta));
    }

    @Test
    void cartao1ComUgDaUnidadeGaranteAntesDeConferir() {
        estado.dados(DadosUnidade.validar("", "160777", ""));
        estado.iniciar(Fase.PLANILHA);
        acaoComUg((nav, ug, conf) -> {
            ordem.add("garantir:" + ug);
            assertTrue(conf.confirmar("167777", ug));
            return GarantirUg.Resultado.TROCADA;
        }, true).executar(estado, Entrada.comPlanilha(Path.of("a.xlsx"), 22), null);
        assertEquals(List.of("garantir:160777", "pergunta:Trocar a UG do SIAFI de 167777 para 160777 (unidade Matriz)?",
                "conferencia"), ordem);
        Passo ug = estado.passos(Fase.PLANILHA).get(0);
        assertEquals("ug", ug.id());
        assertEquals(EstadoPasso.OK, ug.estado());
        assertEquals("UG trocada e conferida", ug.detalhe());
    }

    @Test
    void cartao1SemUgNaoChamaAGarantiaEMarcaOPasso() {
        estado.iniciar(Fase.PLANILHA);
        acaoComUg((nav, ug, conf) -> { throw new AssertionError("não devia garantir sem UG"); }, true)
                .executar(estado, Entrada.comPlanilha(Path.of("a.xlsx"), 22), null);
        assertEquals(List.of("conferencia"), ordem);
        assertEquals(EstadoPasso.OK, estado.passos(Fase.PLANILHA).get(0).estado());
        assertTrue(estado.passos(Fase.PLANILHA).get(0).detalhe().contains("sem UG"));
    }

    @Test
    void cartao1UgJaCertaSegueSemPerguntar() {
        estado.dados(DadosUnidade.validar("", "160777", ""));
        estado.iniciar(Fase.PLANILHA);
        acaoComUg((nav, ug, conf) -> GarantirUg.Resultado.JA_ESTAVA, true)
                .executar(estado, Entrada.comPlanilha(Path.of("a.xlsx"), 22), null);
        assertEquals(List.of("conferencia"), ordem);
        assertEquals("o SIAFI já estava na UG da unidade", estado.passos(Fase.PLANILHA).get(0).detalhe());
    }

    @Test
    void cartao1NegarATrocaParaSemConferirNada() {
        estado.dados(DadosUnidade.validar("", "160777", ""));
        estado.iniciar(Fase.PLANILHA);
        AcaoPlanilha acao = acaoComUg((nav, ug, conf) -> {
            if (!conf.confirmar("167777", ug)) {
                throw new ParadaNoSiafiException("Trocar UG, confirmar a troca: Troca de UG cancelada por você; nada foi trocado", null);
            }
            return GarantirUg.Resultado.TROCADA;
        }, false);
        assertThrows(ParadaNoSiafiException.class,
                () -> acao.executar(estado, Entrada.comPlanilha(Path.of("a.xlsx"), 22), null));
        assertFalse(ordem.contains("conferencia"));
        assertEquals(EstadoPasso.ESPERANDO_VOCE, estado.passos(Fase.PLANILHA).get(0).estado());
    }
}
