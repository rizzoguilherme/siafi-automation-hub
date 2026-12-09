package br.tesouraria.siafi.app.dados;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import br.tesouraria.siafi.dh.dados.NeRepository.NeLembrada;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SqliteNeRepositoryTest {
    @TempDir Path dir;
    private static final String CNPJ = "11222333000181";

    private static NeLembrada ne(String descricao, String sub, String valor, LocalDate lido) {
        return new NeLembrada("2026NE000333", CNPJ, descricao, sub, new BigDecimal(valor), lido);
    }

    @Test
    void neDesconhecidaNaoTemNada() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            assertEquals(Optional.empty(), new SqliteNeRepository(b).ne("2026NE000333"));
        }
    }

    @Test
    void salvaELeNeComSubelementoEValorSobrevivendoAReabrir() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        try (SqliteDatabase b = SqliteDatabase.abrir(arquivo)) {
            new SqliteNeRepository(b).salvar(ne("MATERIAL Nº 5", "17", "1500.00", LocalDate.of(2026, 10, 10)));
        }
        try (SqliteDatabase b = SqliteDatabase.abrir(arquivo)) {
            NeLembrada lida = new SqliteNeRepository(b).ne("2026NE000333").orElseThrow();
            assertEquals("MATERIAL Nº 5", lida.descricao());
            assertEquals(CNPJ, lida.cnpj());
            assertEquals("17", lida.subelemento());
            assertEquals(new BigDecimal("1500.00"), lida.valorALiquidar());
            assertEquals(LocalDate.of(2026, 10, 10), lida.lidoEm());
        }
    }

    @Test
    void salvarDeNovoAtualizaADescricaoEOValorSemDuplicar() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteNeRepository nes = new SqliteNeRepository(b);
            nes.salvar(ne("ANTIGA", "17", "1500.00", LocalDate.of(2026, 10, 10)));
            nes.salvar(ne("NOVA", "17", "900.00", LocalDate.of(2026, 10, 12)));
            NeLembrada lida = nes.ne("2026NE000333").orElseThrow();
            assertEquals("NOVA", lida.descricao());
            assertEquals(new BigDecimal("900.00"), lida.valorALiquidar());
            assertEquals(LocalDate.of(2026, 10, 12), lida.lidoEm());
        }
    }

    @Test
    void valorALiquidarNuloEGuardadoComoAusente() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteNeRepository nes = new SqliteNeRepository(b);
            nes.salvar(new NeLembrada("2026NE000333", CNPJ, "D", "17", null, LocalDate.of(2026, 10, 10)));
            assertEquals(null, nes.ne("2026NE000333").orElseThrow().valorALiquidar());
        }
    }

    @Test
    void nomeDoCredorNaoApagaOApelido() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteCredorRepository c = new SqliteCredorRepository(b);
            c.salvarApelido(CNPJ, "ACME");
            c.salvarNome(CNPJ, "ACME COMERCIO LTDA");
            assertEquals(Optional.of("ACME"), c.apelido(CNPJ));
            assertEquals(Optional.of("ACME COMERCIO LTDA"), c.nome(CNPJ));
            c.salvarApelido(CNPJ, "ACME-2");
            assertEquals(Optional.of("ACME COMERCIO LTDA"), c.nome(CNPJ));
        }
    }

    @Test
    void salvarNomeAntesDoApelidoCriaOCredorSemApelido() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteCredorRepository c = new SqliteCredorRepository(b);
            c.salvarNome(CNPJ, "ACME COMERCIO LTDA");
            assertEquals(Optional.empty(), c.apelido(CNPJ));
            assertEquals(Optional.of("ACME COMERCIO LTDA"), c.nome(CNPJ));
        }
    }

    @Test
    void guardaOCnpjDoFavorecidoDaNeEUmaLeituraSemFavorecidoNaoOApaga() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        try (SqliteDatabase b = SqliteDatabase.abrir(arquivo)) {
            SqliteNeRepository nes = new SqliteNeRepository(b);
            nes.salvar(new NeLembrada("2026NE000333", CNPJ, "DESC", "17", new BigDecimal("1.00"),
                    LocalDate.of(2026, 10, 10), "99888777000166"));
            nes.salvar(ne("DESC 2", "17", "2.00", LocalDate.of(2026, 10, 12))); // leitura sem favorecido
        }
        try (SqliteDatabase b = SqliteDatabase.abrir(arquivo)) {
            NeLembrada lida = new SqliteNeRepository(b).ne("2026NE000333").orElseThrow();
            assertEquals("99888777000166", lida.cnpjFavorecido(), "não foi apagado pela leitura sem favorecido");
            assertEquals(CNPJ, lida.cnpj(), "o CNPJ digitado é outra coisa e continua guardado");
            assertEquals("DESC 2", lida.descricao());
        }
    }

    @Test
    void favorecidoNovoSubstituiOAntigo() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteNeRepository nes = new SqliteNeRepository(b);
            nes.salvar(new NeLembrada("2026NE000333", CNPJ, "D", "17", BigDecimal.ONE, LocalDate.of(2026, 10, 10), "111"));
            nes.salvar(new NeLembrada("2026NE000333", CNPJ, "D", "17", BigDecimal.ONE, LocalDate.of(2026, 10, 11), "222"));
            assertEquals("222", nes.ne("2026NE000333").orElseThrow().cnpjFavorecido());
        }
    }

    private static NeLembrada neDaUg(String ug, String descricao, String valor) {
        return new NeLembrada("2026NE000091", CNPJ, descricao, "17", new BigDecimal(valor), LocalDate.of(2026, 10, 12),
                null, ug);
    }

    @Test
    void duasUgsComOMesmoNumeroDeNeSaoDuasNesEUmaNaoSobrescreveAOutra() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteNeRepository nes = new SqliteNeRepository(b);
            nes.salvar(neDaUg("160001", "DA PRIMEIRA", "100.00"));
            nes.salvar(neDaUg("160002", "DA SEGUNDA", "200.00"));
            nes.salvar(neDaUg("160001", "DA PRIMEIRA, DE NOVO", "150.00"));
            assertEquals("DA PRIMEIRA, DE NOVO", nes.ne("160001", "2026NE000091").orElseThrow().descricao());
            assertEquals(new BigDecimal("150.00"), nes.ne("160001", "2026NE000091").orElseThrow().valorALiquidar());
            assertEquals("DA SEGUNDA", nes.ne("160002", "2026NE000091").orElseThrow().descricao());
            assertEquals(new BigDecimal("200.00"), nes.ne("160002", "2026NE000091").orElseThrow().valorALiquidar());
            assertEquals(Optional.empty(), nes.ne("160003", "2026NE000091"), "terceira UG não herda de nenhuma");
        }
    }

    @Test
    void semUgConhecidaSoLembraSeAneExisteEmUmaUnicaUg() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteNeRepository nes = new SqliteNeRepository(b);
            nes.salvar(neDaUg("160001", "DA PRIMEIRA", "100.00"));
            assertEquals("DA PRIMEIRA", nes.ne("2026NE000091").orElseThrow().descricao());
            assertEquals("160001", nes.ne("2026NE000091").orElseThrow().ug());
            nes.salvar(neDaUg("160002", "DA SEGUNDA", "200.00"));
            assertEquals(Optional.empty(), nes.ne("2026NE000091"), "duas UGs: não adivinha");
        }
    }

    @Test
    void neGuardadaSemUgEAdotadaPelaPrimeiraUgQueALerSemDuplicar() throws Exception {
        try (SqliteDatabase b = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteNeRepository nes = new SqliteNeRepository(b);
            nes.salvar(neDaUg("", "ANTIGA", "100.00"));
            assertEquals("ANTIGA", nes.ne("160001", "2026NE000091").orElseThrow().descricao(),
                    "a linha sem UG vale para qualquer UG até alguém adotá-la");
            nes.salvar(neDaUg("160001", "ATUAL", "120.00"));
            NeLembrada lida = nes.ne("160001", "2026NE000091").orElseThrow();
            assertEquals("ATUAL", lida.descricao());
            assertEquals("160001", lida.ug());
            nes.salvar(neDaUg("160002", "OUTRA UG", "5.00"));
            assertEquals("OUTRA UG", nes.ne("160002", "2026NE000091").orElseThrow().descricao());
            assertEquals("ATUAL", nes.ne("160001", "2026NE000091").orElseThrow().descricao());
            try (var st = b.conexao().createStatement();
                 var rs = st.executeQuery("SELECT COUNT(*) FROM ne WHERE numero = '2026NE000091'")) {
                rs.next();
                assertEquals(2, rs.getInt(1), "uma linha por UG, sem a linha sem UG sobrando");
            }
        }
    }
}
