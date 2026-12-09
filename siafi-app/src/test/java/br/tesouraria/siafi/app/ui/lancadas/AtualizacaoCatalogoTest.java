package br.tesouraria.siafi.app.ui.lancadas;

import br.tesouraria.siafi.app.dados.SqliteDatabase;
import br.tesouraria.siafi.app.dados.SqliteNpCatalogoRepository;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.dh.catalogo.CatalogoNpService;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;
import br.tesouraria.siafi.dh.catalogo.NpCatalogoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AtualizacaoCatalogoTest {
    private final List<String> varridas = new ArrayList<>();
    private final List<String> trocas = new ArrayList<>();

    private AtualizacaoCatalogo atualizacao(boolean usuarioTroca) {
        return new AtualizacaoCatalogo(null,
                (nav, ug, reler, pagina, progresso, andamento, parar) -> {
                    varridas.add(ug + (reler ? ":reler" : ""));
                    andamento.accept("lendo");
                    return new CatalogoNpService.Resultado(1, 10, 4, 6, false);
                },
                (nav, ug, confirmacao) -> {
                    trocas.add(ug);
                    if (!ug.equals("160001") && !confirmacao.confirmar("160001", ug)) {
                        throw new ParadaNoSiafiException("Trocar UG: Troca de UG cancelada por você; nada foi trocado", null);
                    }
                });
    }

    @Test
    void varreAsDuasUnidadesGarantindoAUgDeCada() {
        String resumo = atualizacao(true).rodar(null,
                List.of(new AtualizacaoCatalogo.Alvo("Matriz", "160001"), new AtualizacaoCatalogo.Alvo("Secundária", "167002")),
                false, (unidade, atual, desejada) -> true, t -> {});
        assertEquals(List.of("160001", "167002"), trocas);
        assertEquals(List.of("160001", "167002"), varridas);
        assertTrue(resumo.contains("Matriz: 4 NP(s) lida(s), 6 já conhecida(s), de 10"), resumo);
        assertTrue(resumo.contains("Secundária: 4 NP(s) lida(s)"), resumo);
    }

    @Test
    void unidadeCujaTrocaOUsuarioRecusaEPulada() {
        List<String> perguntadas = new ArrayList<>();
        String resumo = atualizacao(false).rodar(null,
                List.of(new AtualizacaoCatalogo.Alvo("Matriz", "160001"), new AtualizacaoCatalogo.Alvo("Secundária", "167002")),
                true, (unidade, atual, desejada) -> {
                    perguntadas.add(unidade);
                    return false;
                }, t -> {});
        assertEquals(List.of("Secundária"), perguntadas);
        assertEquals(List.of("160001:reler"), varridas);
        assertTrue(resumo.contains("Secundária: pulada (você não trocou a UG do SIAFI)."), resumo);
    }

    @Test
    void outraParadaDaTrocaEncerraTudo() {
        AtualizacaoCatalogo a = new AtualizacaoCatalogo(null, (nav, ug, reler, pagina, progresso, andamento, parar) -> {
            varridas.add(ug);
            return new CatalogoNpService.Resultado(0, 0, 0, 0, false);
        }, (nav, ug, c) -> {
            throw new ParadaNoSiafiException("Trocar UG: A UG da unidade não está entre as que o seu acesso permite", null);
        });
        assertThrows(ParadaNoSiafiException.class, () -> a.rodar(null,
                List.of(new AtualizacaoCatalogo.Alvo("Matriz", "160001")), false, (u, x, y) -> true, t -> {}));
        assertTrue(varridas.isEmpty());
    }

    @Test
    void interrompidaNaoVarreAsUnidadesSeguintes() {
        AtualizacaoCatalogo a = new AtualizacaoCatalogo(null, (nav, ug, reler, pagina, progresso, andamento, parar) -> {
            varridas.add(ug);
            return new CatalogoNpService.Resultado(1, 10, 2, 0, true);
        }, (nav, ug, c) -> {});
        a.interromper();
        String resumo = a.rodar(null, List.of(new AtualizacaoCatalogo.Alvo("Matriz", "160001"),
                new AtualizacaoCatalogo.Alvo("Secundária", "167002")), false, (u, x, y) -> true, t -> {});
        assertTrue(varridas.isEmpty(), "interromper antes de começar não varre nada");
        assertTrue(resumo.contains("não varrida (interrompida por você)"), resumo);
    }

    @TempDir
    Path dir;

    private static final List<AtualizacaoCatalogo.Alvo> DUAS = List.of(new AtualizacaoCatalogo.Alvo("Matriz", "160001"),
            new AtualizacaoCatalogo.Alvo("Secundária", "167002"));

    private static NpCatalogada np(String ug, int numero) {
        return new NpCatalogada(ug, String.format("2026NP%06d", numero), "11222333000144", "Realizado", "10,00", "0,00",
                "0,00", ClassificacaoNp.OPTANTE, false, "OBS // OPTANTE", "DSP001", 1, "2026NE000001", "21",
                LocalDateTime.of(2026, 10, 19, 15, 0));
    }

    @Test
    void quedaNoMeioGuardaOndeParouEContinuarSegueDaliEDepoisVaiParaASecundaria() {
        List<String> chamadas = new ArrayList<>();
        boolean[] cair = {true};
        AtualizacaoCatalogo a = new AtualizacaoCatalogo(null, (nav, ug, reler, pagina, progresso, andamento, parar) -> {
            chamadas.add(ug + "@" + pagina);
            if (cair[0]) {
                cair[0] = false;
                progresso.marcar(3, 12, 37, "2026NP000123");
                throw new ParadaNoSiafiException("Condh: a lista não voltou depois do Retornar", "Sessão expirada");
            }
            return new CatalogoNpService.Resultado(12, 100, 5, 95, false);
        }, (nav, ug, c) -> {});

        assertThrows(ParadaNoSiafiException.class, () -> a.rodar(null, DUAS, false, (u, x, y) -> true, t -> {}));
        AtualizacaoCatalogo.Parada p = a.parada().orElseThrow();
        assertEquals("Matriz", p.unidade());
        assertEquals(3, p.pagina());
        assertEquals(12, p.paginas());
        assertEquals(37, p.guardadas());
        assertEquals("2026NP000123", p.ultimaGuardada());

        String resumo = a.retomar(null, p, (u, x, y) -> true, t -> {});
        assertEquals(List.of("160001@1", "160001@3", "167002@1"), chamadas);
        assertTrue(resumo.contains("Matriz: 42 NP(s) lida(s)"), resumo);
        assertTrue(resumo.contains("a partir da página 3"), resumo);
        assertTrue(resumo.contains("Secundária: 5 NP(s) lida(s)"), resumo);
        assertFalse(a.parada().isPresent());
    }

    @Test
    void quedaNaSecundariaGuardaOResumoDaMatriz() {
        AtualizacaoCatalogo a = new AtualizacaoCatalogo(null, (nav, ug, reler, pagina, progresso, andamento, parar) -> {
            if (ug.equals("167002")) {
                throw new ParadaNoSiafiException("Condh: tela inesperada", null);
            }
            return new CatalogoNpService.Resultado(2, 20, 20, 0, false);
        }, (nav, ug, c) -> {});

        assertThrows(ParadaNoSiafiException.class, () -> a.rodar(null, DUAS, false, (u, x, y) -> true, t -> {}));
        AtualizacaoCatalogo.Parada p = a.parada().orElseThrow();
        assertEquals("Secundária", p.unidade());
        assertEquals(1, p.pagina());
        assertTrue(p.resumoAntes().contains("Matriz: 20 NP(s) lida(s)"), p.resumoAntes());
        String texto = CatalogoNpPanel.textoDaParada(new ParadaNoSiafiException("Condh: tela inesperada", null), p);
        assertTrue(texto.startsWith("O catálogo parou na Secundária, com 0 nota(s)"), texto);
        assertTrue(texto.contains("Antes de parar: Matriz: 20 NP(s) lida(s)"), texto);
        assertTrue(texto.contains("Continuar de onde parou"), texto);
    }

    @Test
    void asNpsLidasAntesDaQuedaContinuamNoBancoDeVerdade() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        try (SqliteDatabase banco = SqliteDatabase.abrir(arquivo)) {
            NpCatalogoRepository repo = new SqliteNpCatalogoRepository(banco);
            AtualizacaoCatalogo a = new AtualizacaoCatalogo(null, (nav, ug, reler, pagina, progresso, andamento, parar) -> {
                for (int i = 1; i <= 3; i++) {
                    repo.salvar(np(ug, i));
                }
                throw new ParadaNoSiafiException("Condh: a conexão com o SIAFI caiu", null);
            }, (nav, ug, c) -> {});
            assertThrows(ParadaNoSiafiException.class, () -> a.rodar(null, List.of(DUAS.get(0)), false,
                    (u, x, y) -> true, t -> {}));
        }
        try (SqliteDatabase banco = SqliteDatabase.abrir(arquivo)) {
            List<NpCatalogada> guardadas = new SqliteNpCatalogoRepository(banco).todas();
            assertEquals(List.of("2026NP000003", "2026NP000002", "2026NP000001"),
                    guardadas.stream().map(NpCatalogada::np).toList());
        }
    }

    @Test
    void textoDaParadaComPaginaEUltimaNpERespostaDoSiafi() {
        AtualizacaoCatalogo.Parada p = new AtualizacaoCatalogo.Parada(DUAS, false, 0, 3, 12, 37, "2026NP000123", "");
        String texto = CatalogoNpPanel.textoDaParada(new ParadaNoSiafiException("Condh: lista", "Sessão expirada"), p);
        assertTrue(texto.startsWith("O catálogo parou na Matriz, página 3 de 12, com 37 nota(s) de pagamento "
                + "guardada(s) nesta unidade (a última, 2026NP000123)"), texto);
        assertTrue(texto.contains("O SIAFI respondeu: Sessão expirada"), texto);
        assertFalse(texto.contains("Antes de parar"), texto);
    }
}
