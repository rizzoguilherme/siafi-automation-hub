package br.tesouraria.siafi.app.dados;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * Exportar e importar o banco local. Exportar copia o banco com consistência ({@code VACUUM INTO}). Importar nunca
 * mexe no arquivo escolhido: confere uma cópia, migra a cópia e só então a coloca no lugar do banco atual (a troca em
 * si está em {@link Armazenamento}). Sem mesclagem: importar substitui.
 */
public final class DadosTransferService {
    private static final List<String> TABELAS = List.of("credor", "ne", "subelemento", "dh_lancada", "nf_lancada");

    /** Quanto o banco tem, só para o usuário comparar antes de confirmar. */
    public record ResumoDados(int credores, int nes, int dhs) {
        public String texto() {
            return credores + " credores, " + nes + " NEs, " + dhs + " DHs lançadas";
        }
    }

    /** O banco de hoje e o do arquivo escolhido, lado a lado. */
    public record Comparacao(ResumoDados atual, ResumoDados novo) {}

    private DadosTransferService() {}

    static void exportar(SqliteDatabase banco, Path destino) throws SQLException, IOException {
        Path alvo = destino.toAbsolutePath();
        if (alvo.getParent() != null) {
            Files.createDirectories(alvo.getParent());
        }
        Files.deleteIfExists(alvo); // o usuário já confirmou a substituição na janela de salvar
        try (Statement st = banco.conexao().createStatement()) {
            st.execute("VACUUM INTO '" + alvo.toString().replace("'", "''") + "'");
        }
    }

    static ResumoDados resumir(SqliteDatabase banco) throws SQLException {
        Connection c = banco.conexao();
        return new ResumoDados(contar(c, "credor"), contar(c, "ne"), contar(c, "dh_lancada"));
    }

    /**
     * Confere o arquivo e deixa em {@code copiaMigrada} uma cópia já migrada para a versão atual. O arquivo de origem
     * só é lido. Recusa o que não é banco desta ferramenta, o que está corrompido e o que é de versão mais nova.
     */
    static ResumoDados examinar(Path origem, Path copiaMigrada) {
        try {
            if (!Files.isRegularFile(origem)) {
                throw new BancoIndisponivelException("Não achei o arquivo escolhido.", null);
            }
            Files.copy(origem, copiaMigrada, StandardCopyOption.REPLACE_EXISTING);
            conferirEsquema(copiaMigrada);
            try (SqliteDatabase migrado = SqliteDatabase.abrir(copiaMigrada)) {
                return resumir(migrado);
            }
        } catch (BancoIndisponivelException e) {
            apagar(copiaMigrada);
            throw e;
        } catch (SQLException | IOException | RuntimeException e) {
            apagar(copiaMigrada);
            throw new BancoIndisponivelException("O arquivo escolhido não é um banco de dados desta ferramenta.", e);
        }
    }

    private static void conferirEsquema(Path copia) throws SQLException {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + copia.toAbsolutePath());
             Statement st = c.createStatement()) {
            int versao;
            try (ResultSet rs = st.executeQuery("PRAGMA user_version")) {
                versao = rs.next() ? rs.getInt(1) : 0;
            }
            if (versao > SqliteDatabase.VERSAO_ATUAL) {
                throw new BancoIndisponivelException("O arquivo foi criado por uma versão mais nova da ferramenta (esquema "
                        + versao + "). Atualize a ferramenta para importá-lo.", null);
            }
            int presentes = 0;
            try (ResultSet rs = st.executeQuery("SELECT name FROM sqlite_master WHERE type = 'table'")) {
                while (rs.next()) {
                    if (TABELAS.contains(rs.getString(1))) {
                        presentes++;
                    }
                }
            }
            if (versao < 1 || presentes < TABELAS.size()) {
                throw new BancoIndisponivelException("O arquivo escolhido não é um banco de dados desta ferramenta.", null);
            }
            try (ResultSet rs = st.executeQuery("PRAGMA integrity_check")) {
                if (!rs.next() || !"ok".equals(rs.getString(1))) {
                    throw new BancoIndisponivelException("O arquivo escolhido está danificado e não foi importado.", null);
                }
            }
        }
    }

    private static int contar(Connection c, String tabela) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + tabela)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    static void apagar(Path arquivo) {
        try {
            Files.deleteIfExists(arquivo);
        } catch (IOException ignorado) {
            // arquivo temporário; sobra só lixo
        }
    }
}
