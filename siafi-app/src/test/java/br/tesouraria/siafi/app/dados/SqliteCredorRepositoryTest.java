package br.tesouraria.siafi.app.dados;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SqliteCredorRepositoryTest {
    @TempDir Path dir;
    private static final String CNPJ = "11222333000181";

    @Test
    void cnpjDesconhecidoNaoTemApelido() throws Exception {
        try (SqliteDatabase banco = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            assertEquals(Optional.empty(), new SqliteCredorRepository(banco).apelido(CNPJ));
        }
    }

    @Test
    void salvaEAtualizaOApelidoEleSobreviveAReabrir() throws Exception {
        Path arquivo = dir.resolve("dados.db");
        try (SqliteDatabase banco = SqliteDatabase.abrir(arquivo)) {
            SqliteCredorRepository credores = new SqliteCredorRepository(banco);
            credores.salvarApelido(CNPJ, "ACME");
            credores.salvarApelido(CNPJ, "ACME-TRANSP");
            assertEquals(Optional.of("ACME-TRANSP"), credores.apelido(CNPJ));
        }
        try (SqliteDatabase banco = SqliteDatabase.abrir(arquivo)) {
            assertEquals(Optional.of("ACME-TRANSP"), new SqliteCredorRepository(banco).apelido(CNPJ));
        }
    }

    @Test
    void apelidosDeCnpjsDiferentesNaoSeMisturam() throws Exception {
        try (SqliteDatabase banco = SqliteDatabase.abrir(dir.resolve("dados.db"))) {
            SqliteCredorRepository credores = new SqliteCredorRepository(banco);
            credores.salvarApelido(CNPJ, "ACME");
            credores.salvarApelido("99888777000166", "DINO");
            assertEquals(Optional.of("ACME"), credores.apelido(CNPJ));
            assertEquals(Optional.of("DINO"), credores.apelido("99888777000166"));
        }
    }
}
