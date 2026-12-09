package br.tesouraria.siafi.dh.preenchimento;

import br.tesouraria.siafi.core.telas.DetalheDh;
import br.tesouraria.siafi.core.telas.LinhaDh;
import br.tesouraria.siafi.dh.catalogo.CatalogoNpService;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;
import br.tesouraria.siafi.dh.catalogo.NpCatalogoRepository;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A escolha da origem com a leitura do Principal (itens, situação) e o catálogo, sem Chrome. */
class BuscaOrigemPreferenciaTest {
    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-10-17T12:00:00Z"), ZoneOffset.UTC);

    /** Uma NP como o detalhe e o Principal a mostrariam. */
    private record Tela(String observacao, String situacao, int itens) {}

    private final Map<String, Tela> telas = new HashMap<>();
    private final List<String> abertas = new ArrayList<>();
    private final List<String> oferecidas = new ArrayList<>();

    private static LinhaDh np(String numero) {
        return new LinhaDh("999001", numero, "11222333000181", "NF-1.X", "Realizado", "10,00", "0,00", "0,00");
    }

    private BuscaOrigemService.Abridor abridor() {
        return c -> {
            String numero = c.dh().documentoHabil();
            abertas.add(numero);
            Tela t = telas.get(numero);
            DetalheDh detalhe = new DetalheDh(String.valueOf(Long.parseLong(numero.substring(6))), t.observacao(), false);
            NpCatalogada cat = new NpCatalogada("999001", numero, "11222333000181", "Realizado", "10,00", "0,00", "0,00",
                    ClassificacaoNp.daObservacao(t.observacao()), false, t.observacao(), t.situacao(), t.itens(),
                    "2026NE000001", "21", LocalDateTime.now(RELOGIO));
            return new CatalogoNpService.Lida(detalhe, cat);
        };
    }

    private ConfirmadorOrigem usarAPrimeira() {
        return origem -> {
            oferecidas.add(origem.numeroDh());
            return ConfirmadorOrigem.Decisao.USAR;
        };
    }

    private List<Candidata> ordem(String... numeros) {
        List<LinhaDh> linhas = new ArrayList<>();
        for (String n : numeros) {
            linhas.add(np(n));
        }
        return SelecaoOrigem.candidatasEmOrdem(linhas);
    }

    private Optional<BuscaOrigemService.Origem> escolher(TipoDespesa tipo, NpCatalogoRepository catalogo, String... nps) {
        return BuscaOrigemService.escolherEntre(ordem(nps), usarAPrimeira(),
                new BuscaOrigemService.Contexto(tipo, catalogo, "999001", RELOGIO), abridor());
    }

    @Test
    void origemComDoisItensNoPrincipalERecusadaEABuscaSegue() {
        telas.put("2026NP000300", new Tela("X // OPTANTE", "DSP001", 2));
        telas.put("2026NP000200", new Tela("X // OPTANTE", "DSP001", 1));

        Optional<BuscaOrigemService.Origem> origem = escolher(TipoDespesa.SERVICO, NpCatalogoRepository.emMemoria(),
                "2026NP000300", "2026NP000200");

        assertEquals("2026NP000200", origem.orElseThrow().numeroDh());
        assertTrue(origem.get().avisos().stream().anyMatch(a -> a.contains("2026NP000300") && a.contains("2 itens")),
                origem.get().avisos().toString());
    }

    @Test
    void prefereAMesmaSituacaoDoTipoDeDespesaMesmoSendoMaisAntiga() {
        telas.put("2026NP000300", new Tela("X // OPTANTE", "DSP101", 1));
        telas.put("2026NP000200", new Tela("X // OPTANTE", "DSP001", 1));

        Optional<BuscaOrigemService.Origem> origem = escolher(TipoDespesa.SERVICO, NpCatalogoRepository.emMemoria(),
                "2026NP000300", "2026NP000200");

        assertEquals("2026NP000200", origem.orElseThrow().numeroDh());
        assertEquals(List.of("2026NP000200"), oferecidas, "a de outro tipo não é oferecida antes");
        assertTrue(origem.get().detalhe().contains("mesmo tipo"), origem.get().detalhe());
    }

    @Test
    void semNenhumaDoMesmoTipoOfereceAReservaMaisNovaEAvisa() {
        telas.put("2026NP000300", new Tela("X // OPTANTE", "DSP101", 1));
        telas.put("2026NP000200", new Tela("X // OPTANTE", "DSP201", 1));

        Optional<BuscaOrigemService.Origem> origem = escolher(TipoDespesa.SERVICO, NpCatalogoRepository.emMemoria(),
                "2026NP000300", "2026NP000200");

        assertEquals("2026NP000300", origem.orElseThrow().numeroDh());
        assertTrue(origem.get().detalhe().contains("outro tipo de despesa"), origem.get().detalhe());
        assertTrue(origem.get().avisos().stream().anyMatch(a -> a.contains("Nenhuma NP Optante avaliada tem a situação")),
                origem.get().avisos().toString());
    }

    @Test
    void npRecusadaPeloCatalogoNaoEAbertaEAAceitaEConferidaNoSiafi() {
        NpCatalogoRepository catalogo = NpCatalogoRepository.emMemoria();
        LocalDateTime antes = LocalDateTime.of(2026, 10, 15, 9, 0);
        catalogo.salvar(new NpCatalogada("999001", "2026NP000300", "11222333000181", "Realizado", "10,00", "0,00", "0,00",
                ClassificacaoNp.NAO_OPTANTE, false, "X // NÃO OPTANTE", "DSP001", 1, "2026NE000001", "21", antes));
        catalogo.salvar(new NpCatalogada("999001", "2026NP000200", "11222333000181", "Realizado", "10,00", "0,00", "0,00",
                ClassificacaoNp.OPTANTE, false, "X // OPTANTE", "DSP001", 1, "2026NE000001", "21", antes));
        telas.put("2026NP000200", new Tela("X // OPTANTE", "DSP001", 1));

        Optional<BuscaOrigemService.Origem> origem = escolher(TipoDespesa.SERVICO, catalogo, "2026NP000300", "2026NP000200");

        assertEquals("2026NP000200", origem.orElseThrow().numeroDh());
        assertEquals(List.of("2026NP000200"), abertas, "a Não Optante do catálogo não é aberta; a escolhida é conferida");
        assertTrue(origem.get().avisos().stream().anyMatch(a -> a.contains("Catálogo de NPs, lida em 15/10/2026")),
                origem.get().avisos().toString());
    }

    @Test
    void aceitaPeloCatalogoQueMudouNoSiafiERecusadaEOCatalogoECorrigido() {
        NpCatalogoRepository catalogo = NpCatalogoRepository.emMemoria();
        catalogo.salvar(new NpCatalogada("999001", "2026NP000300", "11222333000181", "Realizado", "10,00", "0,00", "0,00",
                ClassificacaoNp.OPTANTE, false, "X // OPTANTE", "DSP001", 1, "2026NE000001", "21",
                LocalDateTime.of(2026, 10, 1, 9, 0)));
        telas.put("2026NP000300", new Tela("X // NÃO OPTANTE", "DSP001", 1));

        Optional<BuscaOrigemService.Origem> origem = escolher(TipoDespesa.SERVICO, catalogo, "2026NP000300");

        assertTrue(origem.isEmpty());
        assertEquals(ClassificacaoNp.NAO_OPTANTE, catalogo.np("999001", "2026NP000300").orElseThrow().classificacao());
    }

    @Test
    void npAbertaVaiParaOCatalogoMesmoRecusada() {
        NpCatalogoRepository catalogo = NpCatalogoRepository.emMemoria();
        telas.put("2026NP000300", new Tela("X // NÃO OPTANTE", "DSP001", 1));

        escolher(TipoDespesa.SERVICO, catalogo, "2026NP000300");

        assertEquals(1, catalogo.quantas("999001"));
    }

    @Test
    void semUgOCatalogoNaoEUsado() {
        BuscaOrigemService.Contexto contexto = new BuscaOrigemService.Contexto(null, NpCatalogoRepository.emMemoria(), "",
                RELOGIO);
        contexto.catalogo().salvar(new NpCatalogada("", "2026NP000001", "1", "", "", "", "", ClassificacaoNp.OPTANTE,
                false, "", "", 1, "", "", LocalDateTime.now(RELOGIO)));
        assertEquals(0, contexto.catalogo().quantas(""));
    }

    @Test
    void detalheEMesmoTipo() {
        assertTrue(BuscaOrigemService.mesmoTipo(null, "DSP101"));
        assertTrue(BuscaOrigemService.mesmoTipo(TipoDespesa.CONSUMO, "DSP101 - Aquisição"));
        assertFalse(BuscaOrigemService.mesmoTipo(TipoDespesa.CONSUMO, "DSP001"));
        assertEquals("", BuscaOrigemService.detalhe(TipoDespesa.CONSUMO, ""));
        assertEquals(Optional.empty(), BuscaOrigemService.motivoDeItens(1));
    }
}
