package br.tesouraria.siafi.dh.preenchimento;

import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.DetalheDh;
import br.tesouraria.siafi.core.telas.LinhaDh;
import br.tesouraria.siafi.dh.catalogo.CatalogoNpService;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;
import br.tesouraria.siafi.dh.catalogo.NpCatalogoRepository;
import br.tesouraria.siafi.dh.regras.RegraDeOrigem;
import br.tesouraria.siafi.dh.regras.SelecaoOrigem;
import br.tesouraria.siafi.dh.regras.SelecaoOrigem.Candidata;
import br.tesouraria.siafi.dh.regras.TipoDespesa;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A busca da origem Não Optante (e a regressão da Optante), com as telas montadas em memória. Sem Chrome. */
class BuscaOrigemNaoOptanteTest {
    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-10-22T12:00:00Z"), ZoneOffset.UTC);
    private static final String CNPJ = "11222333000181";

    /** Uma NP como o detalhe e o Principal a mostrariam. */
    private record Tela(String observacao, String situacao, int itens, boolean abaDeducao) {}

    private final Map<String, Tela> telas = new HashMap<>();
    private final List<String> abertas = new ArrayList<>();
    private final List<String> oferecidas = new ArrayList<>();

    private static LinhaDh np(String numero, String deducoes) {
        return new LinhaDh("999001", numero, CNPJ, "NF-1.X", "Realizado", "240,00", deducoes, "0,00");
    }

    private BuscaOrigemService.Abridor abridor() {
        return c -> {
            String numero = c.dh().documentoHabil();
            abertas.add(numero);
            Tela t = telas.get(numero);
            DetalheDh detalhe = new DetalheDh(String.valueOf(Long.parseLong(numero.substring(6))), t.observacao(),
                    t.abaDeducao());
            NpCatalogada cat = new NpCatalogada("999001", numero, CNPJ, "Realizado", "240,00", "5,28", "0,00",
                    ClassificacaoNp.daObservacao(t.observacao()), t.abaDeducao(), t.observacao(), t.situacao(), t.itens(),
                    "2026NE000333", "21", LocalDateTime.now(RELOGIO));
            return new CatalogoNpService.Lida(detalhe, cat);
        };
    }

    private ConfirmadorOrigem usarAPrimeira() {
        return origem -> {
            oferecidas.add(origem.numeroDh());
            return ConfirmadorOrigem.Decisao.USAR;
        };
    }

    private static List<Candidata> ordem(String deducoes, String... numeros) {
        List<LinhaDh> linhas = new ArrayList<>();
        for (String n : numeros) {
            linhas.add(np(n, deducoes));
        }
        return SelecaoOrigem.candidatasEmOrdem(linhas);
    }

    private Optional<BuscaOrigemService.Origem> escolher(BuscaOrigemService.Contexto contexto, String deducoes,
                                                         String... nps) {
        return BuscaOrigemService.escolherEntre(ordem(deducoes, nps), usarAPrimeira(), contexto, abridor());
    }

    private static BuscaOrigemService.Contexto naoOptante(TipoDespesa tipo, NpCatalogoRepository catalogo) {
        return new BuscaOrigemService.Contexto(tipo, catalogo, "999001", RELOGIO, RegraDeOrigem.NAO_OPTANTE);
    }

    @Test
    void comRegraNaoOptanteAceitaANaoOptanteERecusaAOptante() {
        telas.put("2026NP000300", new Tela("CONSUMO // NF: 1 // OPTANTE", "DSP101", 1, true));
        telas.put("2026NP000200", new Tela("CONSUMO // NF: 2 // NÃO OPTANTE", "DSP101", 1, true));

        Optional<BuscaOrigemService.Origem> origem = escolher(naoOptante(TipoDespesa.CONSUMO,
                NpCatalogoRepository.emMemoria()), "5,28", "2026NP000300", "2026NP000200");

        assertEquals("2026NP000200", origem.orElseThrow().numeroDh());
        assertTrue(origem.get().avisos().stream().anyMatch(a -> a.contains("2026NP000300")
                && a.contains("NÃO OPTANTE")), origem.get().avisos().toString());
    }

    @Test
    void semRegraContinuaSendoOptanteERecusaANaoOptante() {
        telas.put("2026NP000300", new Tela("CONSUMO // NF: 1 // NÃO OPTANTE", "DSP101", 1, false));
        telas.put("2026NP000200", new Tela("CONSUMO // NF: 2 // OPTANTE", "DSP101", 1, false));

        BuscaOrigemService.Contexto sem4Argumentos = new BuscaOrigemService.Contexto(TipoDespesa.CONSUMO,
                NpCatalogoRepository.emMemoria(), "999001", RELOGIO);
        Optional<BuscaOrigemService.Origem> origem = escolher(sem4Argumentos, "0,00", "2026NP000300", "2026NP000200");

        assertEquals("2026NP000200", origem.orElseThrow().numeroDh());
        assertTrue(origem.get().avisos().stream().anyMatch(a -> a.contains("2026NP000300")), origem.get().avisos().toString());
        assertEquals(RegraDeOrigem.OPTANTE, sem4Argumentos.regra());
        assertEquals(RegraDeOrigem.OPTANTE, BuscaOrigemService.Contexto.NENHUM.regra());
    }

    @Test
    void contextoNenhumRecusaANaoOptanteComoAntes() {
        telas.put("2026NP000300", new Tela("CONSUMO // NÃO OPTANTE", "DSP101", 1, true));

        Optional<BuscaOrigemService.Origem> origem = escolher(BuscaOrigemService.Contexto.NENHUM, "0,00",
                "2026NP000300");

        assertTrue(origem.isEmpty());
        assertTrue(oferecidas.isEmpty());
    }

    @Test
    void itensDoPrincipalValemTambemParaNaoOptante() {
        telas.put("2026NP000300", new Tela("CONSUMO // NÃO OPTANTE", "DSP101", 2, true));
        telas.put("2026NP000200", new Tela("CONSUMO // NÃO OPTANTE", "DSP101", 1, true));

        Optional<BuscaOrigemService.Origem> origem = escolher(naoOptante(TipoDespesa.CONSUMO,
                NpCatalogoRepository.emMemoria()), "5,28", "2026NP000300", "2026NP000200");

        assertEquals("2026NP000200", origem.orElseThrow().numeroDh());
        assertTrue(origem.get().avisos().stream().anyMatch(a -> a.contains("2026NP000300") && a.contains("2 itens")),
                origem.get().avisos().toString());
    }

    @Test
    void reservaDeOutroTipoUsaORotuloNaoOptante() {
        telas.put("2026NP000300", new Tela("SERVIÇO // NÃO OPTANTE", "DSP101", 1, true));
        telas.put("2026NP000200", new Tela("SERVIÇO // NÃO OPTANTE", "DSP201", 1, true));

        Optional<BuscaOrigemService.Origem> origem = escolher(naoOptante(TipoDespesa.SERVICO,
                NpCatalogoRepository.emMemoria()), "5,28", "2026NP000300", "2026NP000200");

        assertEquals("2026NP000300", origem.orElseThrow().numeroDh());
        assertTrue(origem.get().avisos().stream().anyMatch(a -> a.contains("Nenhuma NP Não Optante avaliada tem a situação")),
                origem.get().avisos().toString());
    }

    @Test
    void catalogoDeNaoOptanteRecusaPelaMarcaSemAbrirAsDuas() {
        NpCatalogoRepository catalogo = NpCatalogoRepository.emMemoria();
        LocalDateTime antes = LocalDateTime.of(2026, 10, 15, 9, 0);
        catalogo.salvar(new NpCatalogada("999001", "2026NP000300", CNPJ, "Realizado", "240,00", "5,28", "0,00",
                ClassificacaoNp.NAO_OPTANTE, false, "X // NÃO OPTANTE", "DSP101", 1, "2026NE000001", "21", antes));
        telas.put("2026NP000300", new Tela("X // NÃO OPTANTE", "DSP101", 1, false));
        telas.put("2026NP000200", new Tela("X // NÃO OPTANTE", "DSP101", 1, true));

        Optional<BuscaOrigemService.Origem> origem = escolher(naoOptante(TipoDespesa.CONSUMO, catalogo), "5,28",
                "2026NP000300", "2026NP000200");

        assertEquals("2026NP000200", origem.orElseThrow().numeroDh());
        assertEquals(List.of("2026NP000200"), abertas, "a recusada pelo catálogo não é aberta");
        assertTrue(origem.get().avisos().stream().anyMatch(a -> a.contains("2026NP000300")
                && a.contains("aba Dedução") && a.contains("Catálogo de NPs, lida em 15/10/2026")),
                origem.get().avisos().toString());
    }

    @Test
    void naoOptantesDeUmItemFiltraClassificacaoAbaDeducaoDeducoesEUg() {
        NpCatalogoRepository catalogo = NpCatalogoRepository.emMemoria();
        LocalDateTime agora = LocalDateTime.of(2026, 10, 15, 9, 0);
        catalogo.salvar(naoOptanteDoCatalogo("2026NP000100", "999001", true, "5,28", 1, agora));
        catalogo.salvar(naoOptanteDoCatalogo("2026NP000101", "999001", false, "5,28", 1, agora));
        catalogo.salvar(naoOptanteDoCatalogo("2026NP000102", "999001", true, "0,00", 1, agora));
        catalogo.salvar(naoOptanteDoCatalogo("2026NP000103", "999001", true, "5,28", 2, agora));
        catalogo.salvar(naoOptanteDoCatalogo("2026NP000104", "999002", true, "5,28", 1, agora));
        catalogo.salvar(new NpCatalogada("999001", "2026NP000105", CNPJ, "Realizado", "240,00", "0,00", "0,00",
                ClassificacaoNp.OPTANTE, false, "X // OPTANTE", "DSP101", 1, "2026NE000001", "21", agora));
        catalogo.salvar(naoOptanteDoCatalogo("2026NP000106", "999001", true, "5,28", 1, agora));

        List<NpCatalogada> achadas = catalogo.naoOptantesDeUmItem("999001");

        assertEquals(List.of("2026NP000106", "2026NP000100"), achadas.stream().map(NpCatalogada::np).toList());
        assertEquals(List.of(), NpCatalogoRepository.semBanco().naoOptantesDeUmItem("999001"));
    }

    private static NpCatalogada naoOptanteDoCatalogo(String numero, String ug, boolean aba, String deducoes, int itens,
                                                     LocalDateTime lida) {
        return new NpCatalogada(ug, numero, CNPJ, "Realizado", "240,00", deducoes, "0,00", ClassificacaoNp.NAO_OPTANTE,
                aba, "X // NÃO OPTANTE", "DSP101", itens, "2026NE000001", "21", lida);
    }

    @Test
    void mensagemDeSemOrigemMudaSoOQueMudaONome() {
        assertEquals(" Nenhuma NP Optante serviu como origem, nem entre as do credor nem entre as de outros credores."
                + " Nada foi preenchido.", BuscaOrigemService.SEM_ORIGEM);
        assertEquals(BuscaOrigemService.SEM_ORIGEM, BuscaOrigemService.semOrigem("Optante"));
        assertTrue(BuscaOrigemService.semOrigem("Não Optante").startsWith(" Nenhuma NP Não Optante serviu"));
        assertFalse(BuscaOrigemService.semOrigem("Não Optante").contains("Nenhuma NP Optante"));
    }

    private Candidata informada(String numero, String deducoes) {
        return SelecaoOrigem.candidatasEmOrdem(List.of(np(numero, deducoes))).get(0);
    }

    @Test
    void origemInformadaNaoOptanteAceitaNaoRecusa() {
        telas.put("2026NP000555", new Tela("CONSUMO // NÃO OPTANTE", "DSP101", 1, true));

        List<String> avisos = BuscaOrigemService.decidirInformada(informada("2026NP000555", "5,28"), abridor(),
                RegraDeOrigem.NAO_OPTANTE, "2026NP000555");

        assertEquals(List.of(), avisos);
        assertEquals(List.of("2026NP000555"), abertas);
    }

    @Test
    void origemInformadaOptanteRecusadaComOMotivoDaObservacao() {
        telas.put("2026NP000555", new Tela("CONSUMO // OPTANTE", "DSP101", 1, true));

        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> BuscaOrigemService.decidirInformada(
                informada("2026NP000555", "5,28"), abridor(), RegraDeOrigem.NAO_OPTANTE, "2026NP000555"));

        assertTrue(e.onde().contains("2026NP000555"), e.onde());
        assertTrue(e.onde().contains("não traz \"NÃO OPTANTE\""), e.onde());
    }

    @Test
    void origemInformadaDoMesmoCredorServeQuandoOCredorEExigido() {
        telas.put("2026NP000555", new Tela("CONSUMO // NÃO OPTANTE", "DSP101", 1, true));

        List<String> avisos = BuscaOrigemService.decidirInformada(informada("2026NP000555", "5,28"), abridor(),
                RegraDeOrigem.NAO_OPTANTE, "2026NP000555", CNPJ);

        assertEquals(List.of(), avisos);
    }

    @Test
    void origemInformadaDeOutroCredorParaQuandoOCredorEExigido() {
        telas.put("2026NP000555", new Tela("CONSUMO // NÃO OPTANTE", "DSP101", 1, true));

        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> BuscaOrigemService.decidirInformada(
                informada("2026NP000555", "5,28"), abridor(), RegraDeOrigem.NAO_OPTANTE, "2026NP000555", "99888777000166"));

        assertTrue(e.onde().contains("outro CNPJ"), e.onde());
        assertTrue(e.onde().contains("Nada foi preenchido"), e.onde());
    }

    @Test
    void origemInformadaListaTodosOsMotivosDeUmaVez() {
        telas.put("2026NP000555", new Tela("CONSUMO // OPTANTE", "DSP101", 2, false));

        ParadaNoSiafiException e = assertThrows(ParadaNoSiafiException.class, () -> BuscaOrigemService.decidirInformada(
                informada("2026NP000555", "0,00"), abridor(), RegraDeOrigem.NAO_OPTANTE, "2026NP000555"));

        assertTrue(e.onde().contains("não traz \"NÃO OPTANTE\""), e.onde());
        assertTrue(e.onde().contains("aba Dedução"), e.onde());
        assertTrue(e.onde().contains("2 itens"), e.onde());
    }

    @Test
    void procurarInformadaPrecisaDoAnoETaSequencia() {
        List<Candidata> ordem = SelecaoOrigem.candidatasEmOrdem(List.of(np("2026NP000555", "5,28"),
                np("2025NP000555", "5,28"), np("2026NP000600", "5,28")));

        assertEquals("2026NP000555", BuscaOrigemService.procurarInformada(ordem, 2026, 555).orElseThrow().dh()
                .documentoHabil());
        assertEquals("2025NP000555", BuscaOrigemService.procurarInformada(ordem, 2025, 555).orElseThrow().dh()
                .documentoHabil());
        assertTrue(BuscaOrigemService.procurarInformada(ordem, 2026, 999).isEmpty());
    }
}
