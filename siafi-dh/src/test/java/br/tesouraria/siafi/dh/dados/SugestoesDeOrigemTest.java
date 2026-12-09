package br.tesouraria.siafi.dh.dados;

import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.DhLancada;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.Situacao;
import br.tesouraria.siafi.dh.dados.OrigemSugerida.Fonte;
import br.tesouraria.siafi.dh.regras.TipoDespesa;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SugestoesDeOrigemTest {
    private static final String CNPJ = "11222333000181";
    private static final String UG = "160777";
    private static final Optional<ClassificacaoNp> OPTANTE = Optional.empty();
    private static final Optional<ClassificacaoNp> NAO_OPTANTE = Optional.of(ClassificacaoNp.NAO_OPTANTE);

    private static DhLancada lancada(String ne, String np, Situacao situacao, ClassificacaoNp classificacao, TipoDespesa tipo) {
        return new DhLancada(1, ne, CNPJ, "17", "2026NP000100", new BigDecimal("100.00"), np, situacao,
                LocalDateTime.of(2026, 10, 20, 10, 0), null, UG, classificacao, tipo);
    }

    private static NpCatalogada catalogada(String np, String situacao, ClassificacaoNp classificacao, boolean deducao,
                                           String ne) {
        return new NpCatalogada(UG, np, CNPJ, "Realizado", "100,00", deducao ? "2,40" : "0,00", "0,00", classificacao,
                deducao, "", situacao, 1, ne, "17", LocalDateTime.of(2026, 10, 20, 10, 0));
    }

    @Test
    void ofereceAteTresComTipoEOrigemEAMesmaNePrimeiro() {
        List<DhLancada> lancadas = List.of(
                lancada("2026NE000777", "2026NP000300", Situacao.REGISTRADA, ClassificacaoNp.OPTANTE, TipoDespesa.PERMANENTE),
                lancada("2026NE000333", "2026NP000200", Situacao.REGISTRADA, ClassificacaoNp.OPTANTE, TipoDespesa.CONSUMO));
        List<NpCatalogada> catalogo = List.of(
                catalogada("2026NP000400", "DSP001 - SERVICO", ClassificacaoNp.OPTANTE, false, "2026NE000555"),
                catalogada("2026NP000100", "DSP101 - MATERIAL", ClassificacaoNp.OPTANTE, false, "2026NE000444"));

        List<OrigemSugerida> r = SugestoesDeOrigem.montar(lancadas, catalogo, UG, "2026NE000333", CNPJ, OPTANTE, 3);

        assertEquals(List.of("2026NP000200", "2026NP000400", "2026NP000300"), r.stream().map(OrigemSugerida::np).toList());
        assertTrue(r.get(0).mesmaNe());
        assertEquals(Fonte.FEITA_PELA_FERRAMENTA, r.get(0).fonte());
        assertEquals(TipoDespesa.CONSUMO, r.get(0).tipo());
        assertEquals(Fonte.VARRIDA_DO_SIAFI, r.get(1).fonte());
        assertEquals(TipoDespesa.SERVICO, r.get(1).tipo());
        assertTrue(r.get(1).confirmadaNoSiafi());
        assertFalse(r.get(0).confirmadaNoSiafi(), "a lançada que o catálogo não viu ainda não está confirmada");
    }

    @Test
    void lancadaQueOCatalogoJaViuFicaConfirmadaEUsaOTipoDoCatalogoSeFaltar() {
        List<DhLancada> lancadas = List.of(
                lancada("2026NE000777", "2026NP000300", Situacao.REGISTRADA, ClassificacaoNp.OPTANTE, null));
        List<NpCatalogada> catalogo = List.of(
                catalogada("2026NP000300", "DSP201 - PERMANENTE", ClassificacaoNp.OPTANTE, false, "2026NE000777"));

        List<OrigemSugerida> r = SugestoesDeOrigem.montar(lancadas, catalogo, UG, "2026NE000333", CNPJ, OPTANTE, 3);

        assertEquals(1, r.size(), "a mesma NP não aparece duas vezes");
        assertEquals(Fonte.FEITA_PELA_FERRAMENTA, r.get(0).fonte());
        assertEquals(TipoDespesa.PERMANENTE, r.get(0).tipo());
        assertTrue(r.get(0).confirmadaNoSiafi());
    }

    @Test
    void ignoraNaoRegistradasOutroCnpjOutraUgEMultiplosItens() {
        DhLancada naoRegistrada = lancada("2026NE000333", null, Situacao.NAO_REGISTRADA, ClassificacaoNp.OPTANTE, null);
        DhLancada preenchida = lancada("2026NE000333", null, Situacao.PREENCHIDA, ClassificacaoNp.OPTANTE, null);
        NpCatalogada doisItens = new NpCatalogada(UG, "2026NP000900", CNPJ, "Realizado", "1,00", "0,00", "0,00",
                ClassificacaoNp.OPTANTE, false, "", "DSP101", 2, "2026NE000333", "17", LocalDateTime.now());
        NpCatalogada outroCredor = new NpCatalogada(UG, "2026NP000901", "99888777000166", "Realizado", "1,00", "0,00",
                "0,00", ClassificacaoNp.OPTANTE, false, "", "DSP101", 1, "2026NE000333", "17", LocalDateTime.now());
        NpCatalogada outraUg = new NpCatalogada("160999", "2026NP000902", CNPJ, "Realizado", "1,00", "0,00", "0,00",
                ClassificacaoNp.OPTANTE, false, "", "DSP101", 1, "2026NE000333", "17", LocalDateTime.now());

        assertTrue(SugestoesDeOrigem.montar(List.of(naoRegistrada, preenchida), List.of(doisItens, outroCredor, outraUg), UG,
                "2026NE000333", CNPJ, OPTANTE, 3).isEmpty());
    }

    @Test
    void naoOptanteSoOfereceNaoOptanteEOptanteNuncaOfereceNaoOptante() {
        List<DhLancada> lancadas = List.of(
                lancada("2026NE000333", "2026NP000200", Situacao.REGISTRADA, ClassificacaoNp.OPTANTE, null),
                lancada("2026NE000333", "2026NP000210", Situacao.REGISTRADA, ClassificacaoNp.NAO_OPTANTE, TipoDespesa.CONSUMO),
                lancada("2026NE000333", "2026NP000220", Situacao.REGISTRADA, null, null));
        List<NpCatalogada> catalogo = List.of(
                catalogada("2026NP000400", "DSP101", ClassificacaoNp.NAO_OPTANTE, true, "2026NE000555"),
                catalogada("2026NP000410", "DSP101", ClassificacaoNp.OPTANTE, false, "2026NE000555"));

        assertEquals(List.of("2026NP000400", "2026NP000210"), SugestoesDeOrigem.montar(lancadas, catalogo, UG,
                "2026NE000999", CNPJ, NAO_OPTANTE, 3).stream().map(OrigemSugerida::np).toList());
        assertEquals(List.of("2026NP000410", "2026NP000220", "2026NP000200"), SugestoesDeOrigem.montar(lancadas, catalogo, UG,
                "2026NE000999", CNPJ, OPTANTE, 3).stream().map(OrigemSugerida::np).toList());
    }

    @Test
    void semTipoConhecidoOTextoDizIsso() {
        OrigemSugerida o = new OrigemSugerida("2026NP000200", null, Fonte.FEITA_PELA_FERRAMENTA, false, false);
        assertNull(o.tipo());
        assertTrue(o.descricao().contains("tipo não registrado"), o.descricao());
        assertTrue(o.descricao().contains("feita pela ferramenta"), o.descricao());
        OrigemSugerida p = new OrigemSugerida("2026NP000201", TipoDespesa.SERVICO, Fonte.VARRIDA_DO_SIAFI, true, true);
        assertTrue(p.descricao().contains("Serviço") && p.descricao().contains("varrida do SIAFI")
                && p.descricao().contains("Realizada no SIAFI"), p.descricao());
    }

    @Test
    void naoOptanteCarregaOCodigoDarfEANaturezaDoCatalogo() {
        NpCatalogada comDarf = catalogada("2026NP000100", "DSP101 - MATERIAL", ClassificacaoNp.NAO_OPTANTE, true, "2026NE000444")
                .comDeducao("6147", "17001");
        NpCatalogada semDarf = catalogada("2026NP000050", "DSP101 - MATERIAL", ClassificacaoNp.NAO_OPTANTE, true, "2026NE000445");

        List<OrigemSugerida> r = SugestoesDeOrigem.montar(List.of(), List.of(comDarf, semDarf), UG, "2026NE000333", CNPJ,
                NAO_OPTANTE, 3);

        assertEquals("6147", r.get(0).codigoDarf());
        assertEquals("17001", r.get(0).naturezaRendimento());
        assertEquals("", r.get(1).codigoDarf());
        assertEquals("", r.get(1).naturezaRendimento());
    }

    @Test
    void dhFeitaPelaFerramentaQueOCatalogoViuTambemCarregaOCodigoDarf() {
        NpCatalogada lida = catalogada("2026NP000200", "DSP101 - MATERIAL", ClassificacaoNp.NAO_OPTANTE, true, "2026NE000333")
                .comDeducao("6147", "17001");
        List<DhLancada> lancadas = List.of(
                lancada("2026NE000333", "2026NP000200", Situacao.REGISTRADA, ClassificacaoNp.NAO_OPTANTE, TipoDespesa.CONSUMO));

        List<OrigemSugerida> r = SugestoesDeOrigem.montar(lancadas, List.of(lida), UG, "2026NE000333", CNPJ, NAO_OPTANTE, 3);

        assertEquals(Fonte.FEITA_PELA_FERRAMENTA, r.get(0).fonte());
        assertEquals("6147", r.get(0).codigoDarf());
    }
}
