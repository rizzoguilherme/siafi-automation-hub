package br.tesouraria.siafi.impostos.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import java.util.Optional;
import java.util.function.Function;
import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.Unidade;
import br.tesouraria.siafi.impostos.darf.GuiaException;
import br.tesouraria.siafi.impostos.darf.DarfService;
import br.tesouraria.siafi.core.telas.GarantirUg;

class AcaoGuiaTest {
    private static final LocalDate HOJE = LocalDate.of(2026, 10, 14);
    private static final String CNPJ = "11222333000181";
    private static final Function<String, Optional<Unidade>> NENHUMA = c -> Optional.empty();
    private final List<String> avisos = new ArrayList<>();
    private final DarfService.Dialogo dialogo = new DarfService.Dialogo() {
        public void avisar(String t) { avisos.add(t); }
        public void esperarUsuario(String t) { }
        public boolean confirmar(String p) { return true; }
    };

    private static EstadoImpostos estadoComCnpj() {
        EstadoImpostos e = new EstadoImpostos(Unidade.MATRIZ);
        e.dados(DadosUnidade.validar(CNPJ, "", ""));
        return e;
    }

    @Test
    void semPdfNaoAbreNada() {
        AcaoGuia a = new AcaoGuia((n, p, h, ano, c, d) -> fail("não devia rodar"), dialogo, () -> HOJE, NENHUMA);
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> a.executar(estadoComCnpj(), Entrada.vazia(), null));
        assertTrue(p.onde().contains("cartão 3"));
    }

    @Test
    void fimDoFluxoDeixaOCartaoAguardandoOUsuarioComOsAvisosNoResumo() {
        EstadoImpostos estado = estadoComCnpj();
        estado.guiaPdf(Path.of("guia.pdf"));
        AcaoGuia a = new AcaoGuia((n, p, h, ano, c, d) -> {
            assertEquals(2026, ano);
            d.avisar("Dados Básicos preenchidos e confirmados.");
        }, dialogo, () -> HOJE, NENHUMA);
        a.executar(estado, Entrada.vazia(), null);
        assertEquals(Situacao.AGUARDANDO_USUARIO, estado.situacao(Fase.GUIA_NP));
        assertTrue(estado.resumo(Fase.GUIA_NP).orElseThrow().contains("Dados Básicos"));
        assertTrue(estado.oQueESeu(Fase.GUIA_NP).orElseThrow().contains("Registrar"));
    }

    @Test
    void guiaRuimViraParouComOMotivo() {
        EstadoImpostos estado = estadoComCnpj();
        estado.guiaPdf(Path.of("guia.pdf"));
        AcaoGuia a = new AcaoGuia((n, p, h, ano, c, d) -> { throw new GuiaException("soma dos códigos difere"); }, dialogo,
                () -> HOJE, NENHUMA);
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> a.executar(estado, Entrada.vazia(), null));
        // O motivo vai no passo (uma vez no passo, uma vez em Detalhes técnicos); o SIAFI não respondeu nada.
        assertEquals("Guia: a guia não passou na conferência: soma dos códigos difere. Nada foi alterado no SIAFI.",
                p.onde());
        assertNull(p.respostaSiafi());
    }

    @Test
    void semCnpjNaUnidadeParaSemChamarOFluxo() {
        EstadoImpostos estado = new EstadoImpostos(Unidade.MATRIZ);
        estado.guiaPdf(Path.of("guia.pdf"));
        AcaoGuia a = new AcaoGuia((n, p, h, ano, c, d) -> fail("não devia rodar"), dialogo, () -> HOJE, NENHUMA);
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> a.executar(estado, Entrada.vazia(), null));
        assertTrue(p.onde().contains("informe o CNPJ da unidade em Configurações"), p.onde());
        assertTrue(p.onde().contains("Nada foi aberto no SIAFI."));
    }

    @Test
    void passaOCnpjDaUnidadeAoFluxo() {
        EstadoImpostos estado = estadoComCnpj();
        estado.guiaPdf(Path.of("guia.pdf"));
        List<String> vistos = new ArrayList<>();
        AcaoGuia a = new AcaoGuia((n, p, h, ano, c, d) -> vistos.add(c), dialogo, () -> HOJE, NENHUMA);
        a.executar(estado, Entrada.vazia(), null);
        assertEquals(List.of(CNPJ), vistos);
    }

    @Test
    void guiaDeOutraUnidadeDizQualEMensagemNaoTemCnpj() {
        EstadoImpostos estado = estadoComCnpj();
        estado.guiaPdf(Path.of("guia.pdf"));
        AcaoGuia a = new AcaoGuia((n, p, h, ano, c, d) -> { throw new GuiaException.DeOutroCnpj("44555666000199"); },
                dialogo, () -> HOJE, c -> c.equals("44555666000199") ? Optional.of(Unidade.SECUNDARIA) : Optional.empty());
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> a.executar(estado, Entrada.vazia(), null));
        assertEquals("Guia: esta guia não é do CNPJ da unidade Matriz; parece ser da unidade Secundária. "
                + "Nada foi aberto no SIAFI.", p.onde());
        assertFalse(p.onde().matches("(?s).*\\d.*"), p.onde());
        assertNull(p.respostaSiafi());
    }

    @Test
    void guiaDeCnpjDesconhecidoNaoDizOutraUnidade() {
        EstadoImpostos estado = estadoComCnpj();
        estado.guiaPdf(Path.of("guia.pdf"));
        AcaoGuia a = new AcaoGuia((n, p, h, ano, c, d) -> { throw new GuiaException.DeOutroCnpj("44555666000199"); },
                dialogo, () -> HOJE, NENHUMA);
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> a.executar(estado, Entrada.vazia(), null));
        assertEquals("Guia: esta guia não é do CNPJ da unidade Matriz. Nada foi aberto no SIAFI.", p.onde());
        assertFalse(p.onde().matches("(?s).*\\d.*"), p.onde());
        assertNull(p.respostaSiafi());
    }

    @Test
    void escolherNpMarcaEsperandoVoceEDepoisOk() {
        EstadoImpostos estado = estadoComCnpj();
        estado.guiaPdf(Path.of("guia.pdf"));
        estado.iniciar(Fase.GUIA_NP);
        List<EstadoPasso> vistos = new ArrayList<>();
        AcaoGuia a = new AcaoGuia((n, p, h, ano, c, d) -> {
            d.passo("guia", "");
            d.passo("origem", "");
            d.confirmar("Usar esta NP?");
            vistos.add(estado.passos(Fase.GUIA_NP).get(2).estado()); // "origem" (o passo "ug" vem antes)
        }, new DarfService.Dialogo() {
            public void avisar(String t) { }
            public void esperarUsuario(String t) { }
            public boolean confirmar(String p) {
                vistos.add(estado.passos(Fase.GUIA_NP).get(2).estado()); // "origem" (o passo "ug" vem antes)
                return true;
            }
        }, () -> HOJE, NENHUMA);
        a.executar(estado, Entrada.vazia(), null);
        assertEquals(List.of(EstadoPasso.ESPERANDO_VOCE, EstadoPasso.OK), vistos);
    }

    @Test
    void terminaComRegistrarEsperandoVoce() {
        EstadoImpostos estado = estadoComCnpj();
        estado.guiaPdf(Path.of("guia.pdf"));
        estado.iniciar(Fase.GUIA_NP);
        AcaoGuia a = new AcaoGuia((n, p, h, ano, c, d) -> {
            for (String id : List.of("guia", "ug", "origem", "copiar", "basicos", "pso", "pagamento", "predoc", "registrar")) {
                d.passo(id, "");
            }
        }, dialogo, () -> HOJE, NENHUMA);
        a.executar(estado, Entrada.vazia(), null);
        List<Passo> passos = estado.passos(Fase.GUIA_NP);
        assertEquals(Situacao.AGUARDANDO_USUARIO, estado.situacao(Fase.GUIA_NP));
        for (int i = 0; i < 8; i++) assertEquals(EstadoPasso.OK, passos.get(i).estado(), passos.get(i).id());
        assertEquals("registrar", passos.get(8).id());
        assertEquals(EstadoPasso.ESPERANDO_VOCE, passos.get(8).estado());
    }

    // ---- Fase C: o cartão 4 garante a UG DEPOIS da conferência do PDF e ANTES de tocar no SIAFI ----

    private final List<String> ordem = new ArrayList<>();

    private AcaoGuia acaoComUg(GarantiaDeUg g, boolean respostaConfirma) {
        DarfService.Dialogo d = new DarfService.Dialogo() {
            public void avisar(String t) { }
            public void esperarUsuario(String t) { }
            public boolean confirmar(String p) { ordem.add("pergunta"); return respostaConfirma; }
        };
        return new AcaoGuia((n, p, h, ano, c, dd) -> {
            ordem.add("pdf-conferido");
            dd.antesDeTocarNoSiafi();
            ordem.add("siafi");
        }, d, () -> HOJE, NENHUMA, g);
    }

    @Test
    void ugDaUnidadeEGarantidaEntreOPdfEOSiafi() {
        EstadoImpostos estado = new EstadoImpostos(Unidade.SECUNDARIA);
        estado.dados(DadosUnidade.validar(CNPJ, "167777", ""));
        estado.guiaPdf(Path.of("guia.pdf"));
        acaoComUg((nav, ug, conf) -> {
            ordem.add("garantir:" + ug);
            conf.confirmar("160777", ug);
            return GarantirUg.Resultado.TROCADA;
        }, true).executar(estado, Entrada.vazia(), null);
        assertEquals(List.of("pdf-conferido", "garantir:167777", "pergunta", "siafi"), ordem);
        assertEquals("ug", estado.passos(Fase.GUIA_NP).get(1).id());
        assertEquals(EstadoPasso.OK, estado.passos(Fase.GUIA_NP).get(1).estado());
    }

    @Test
    void semUgNaUnidadeNaoGarante() {
        EstadoImpostos estado = estadoComCnpj();
        estado.guiaPdf(Path.of("guia.pdf"));
        acaoComUg((nav, ug, conf) -> { throw new AssertionError("não devia garantir"); }, true)
                .executar(estado, Entrada.vazia(), null);
        assertEquals(List.of("pdf-conferido", "siafi"), ordem);
    }

    @Test
    void negarATrocaParaSemTocarNoSiafi() {
        EstadoImpostos estado = new EstadoImpostos(Unidade.SECUNDARIA);
        estado.dados(DadosUnidade.validar(CNPJ, "167777", ""));
        estado.guiaPdf(Path.of("guia.pdf"));
        AcaoGuia a = acaoComUg((nav, ug, conf) -> {
            if (!conf.confirmar("160777", ug)) {
                throw new ParadaNoSiafiException("Trocar UG, confirmar a troca: Troca de UG cancelada por você; nada foi trocado", null);
            }
            return GarantirUg.Resultado.TROCADA;
        }, false);
        assertThrows(ParadaNoSiafiException.class, () -> a.executar(estado, Entrada.vazia(), null));
        assertFalse(ordem.contains("siafi"));
    }

    @Test
    void cnpjDeOutraUnidadeParaAntesDeGarantirAUg() {
        EstadoImpostos estado = new EstadoImpostos(Unidade.SECUNDARIA);
        estado.dados(DadosUnidade.validar(CNPJ, "167777", ""));
        estado.guiaPdf(Path.of("guia.pdf"));
        AcaoGuia a = new AcaoGuia((n, p, h, ano, c, dd) -> { throw new GuiaException.DeOutroCnpj("44555666000199"); },
                dialogo, () -> HOJE, NENHUMA, (nav, ug, conf) -> { throw new AssertionError("não devia garantir"); });
        assertThrows(ParadaNoSiafiException.class, () -> a.executar(estado, Entrada.vazia(), null));
    }

    private static br.tesouraria.siafi.impostos.darf.Guia guia(String docN) {
        return new br.tesouraria.siafi.impostos.darf.Guia(docN, null, null, null, null, 0, List.of(), List.of(), CNPJ);
    }

    private DarfService.Dialogo respondendo(boolean resposta, List<String> perguntas) {
        return new DarfService.Dialogo() {
            public void avisar(String t) { }
            public void esperarUsuario(String t) { }
            public boolean confirmar(String p) { perguntas.add(p); return resposta; }
        };
    }

    @Test
    void guiaJaPreenchidaPerguntaENaoParaSemAbrirOSiafi() {
        EstadoImpostos estado = estadoComCnpj();
        estado.guiaPreenchida("DOC-1");
        estado.novoPagamento();
        estado.guiaPdf(Path.of("guia.pdf"));
        List<String> perguntas = new ArrayList<>();
        AcaoGuia a = new AcaoGuia((n, p, h, ano, c, d) -> {
            d.antesDeUsarGuia(guia("DOC-1"));
            fail("não devia seguir");
        }, respondendo(false, perguntas), () -> HOJE, NENHUMA);
        ParadaNoSiafiException p = assertThrows(ParadaNoSiafiException.class, () -> a.executar(estado, Entrada.vazia(), null));
        assertEquals("Guia: esta DARF já foi preenchida no 1º pagamento do mês. Informe o PDF da nova guia. "
                + "Nada foi aberto no SIAFI.", p.onde());
        assertEquals(1, perguntas.size());
    }

    @Test
    void guiaNovaNaoPerguntaEFicaRegistrada() {
        EstadoImpostos estado = estadoComCnpj();
        estado.guiaPreenchida("DOC-1");
        estado.novoPagamento();
        estado.guiaPdf(Path.of("guia.pdf"));
        List<String> perguntas = new ArrayList<>();
        AcaoGuia a = new AcaoGuia((n, p, h, ano, c, d) -> {
            d.antesDeUsarGuia(guia("DOC-2"));
            d.guiaPreenchida(guia("DOC-2"));
        }, respondendo(false, perguntas), () -> HOJE, NENHUMA);
        a.executar(estado, Entrada.vazia(), null);
        assertTrue(perguntas.isEmpty());
        assertEquals(java.util.OptionalInt.of(2), estado.pagamentoDaGuia("DOC-2"));
    }
}
