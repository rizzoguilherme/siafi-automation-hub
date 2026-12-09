package br.tesouraria.siafi.app.dados;

import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SqliteNpCatalogoRepositoryTest {
    @TempDir
    Path dir;

    private static NpCatalogada np(String ug, String numero, String credor, ClassificacaoNp c, int itens, boolean deducao) {
        return new NpCatalogada(ug, numero, credor, "Realizado", "10,00", "0,00", "0,00", c, deducao, "OBS // OPTANTE",
                "DSP001", itens, "2026NE000001", "21", LocalDateTime.of(2026, 10, 17, 9, 30));
    }

    @Test
    void guardaLeSubstituiEFiltraAsOptantesDeUmItemPorUg() {
        try (SqliteDatabase banco = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteNpCatalogoRepository repo = new SqliteNpCatalogoRepository(banco);
            repo.salvar(np("160001", "2026NP000010", "111", ClassificacaoNp.OPTANTE, 1, false));
            repo.salvar(np("160001", "2026NP000020", "222", ClassificacaoNp.OPTANTE, 1, false));
            repo.salvar(np("160001", "2026NP000030", "333", ClassificacaoNp.NAO_OPTANTE, 1, false));
            repo.salvar(np("160001", "2026NP000040", "444", ClassificacaoNp.OPTANTE, 2, false));
            repo.salvar(np("160001", "2026NP000050", "555", ClassificacaoNp.OPTANTE, 1, true));
            repo.salvar(np("167002", "2026NP000010", "999", ClassificacaoNp.OPTANTE, 1, false));

            assertEquals(5, repo.quantas("160001"));
            assertEquals(List.of("2026NP000020", "2026NP000010"),
                    repo.optantesDeUmItem("160001").stream().map(NpCatalogada::np).toList());
            assertEquals("999", repo.np("167002", "2026NP000010").orElseThrow().credor());
            assertEquals(np("160001", "2026NP000010", "111", ClassificacaoNp.OPTANTE, 1, false),
                    repo.np("160001", "2026NP000010").orElseThrow());

            repo.salvar(np("160001", "2026NP000010", "111", ClassificacaoNp.NAO_OPTANTE, 1, false));
            assertEquals(ClassificacaoNp.NAO_OPTANTE, repo.np("160001", "2026NP000010").orElseThrow().classificacao());
            assertEquals(5, repo.quantas("160001"));
            assertEquals(Optional.empty(), repo.np("160001", "2026NP000099"));
        }
    }

    @Test
    void todasTrazOCatalogoInteiroPorUgDaMaisNovaParaAMaisAntiga() {
        try (SqliteDatabase banco = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteNpCatalogoRepository repo = new SqliteNpCatalogoRepository(banco);
            repo.salvar(np("167002", "2026NP000005", "999", ClassificacaoNp.SEM_MARCA, 1, false));
            repo.salvar(np("160001", "2026NP000010", "111", ClassificacaoNp.OPTANTE, 1, false));
            repo.salvar(np("160001", "2026NP000030", "333", ClassificacaoNp.NAO_OPTANTE, 1, true));

            assertEquals(List.of("160001/2026NP000030", "160001/2026NP000010", "167002/2026NP000005"),
                    repo.todas().stream().map(n -> n.ug() + "/" + n.np()).toList());
        }
    }

    @Test
    void guardaOCodigoDarfEANaturezaDaNaoOptante() {
        try (SqliteDatabase banco = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteNpCatalogoRepository repo = new SqliteNpCatalogoRepository(banco);
            NpCatalogada sem = np("160001", "2026NP000030", "333", ClassificacaoNp.NAO_OPTANTE, 1, true);
            repo.salvar(sem);
            assertEquals("", repo.np("160001", "2026NP000030").orElseThrow().codigoDarf());
            assertEquals(true, repo.np("160001", "2026NP000030").orElseThrow().faltaLerDeducao());

            repo.salvar(sem.comDeducao("6147", "17001"));
            NpCatalogada lida = repo.np("160001", "2026NP000030").orElseThrow();
            assertEquals("6147", lida.codigoDarf());
            assertEquals("17001", lida.naturezaRendimento());
            assertEquals(false, lida.faltaLerDeducao());
        }
    }
}
