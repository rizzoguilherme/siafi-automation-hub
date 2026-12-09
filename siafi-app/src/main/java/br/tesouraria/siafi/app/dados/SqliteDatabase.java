package br.tesouraria.siafi.app.dados;

import br.tesouraria.siafi.core.local.PastaLocal;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;

/**
 * O banco SQLite local (um arquivo por conta do Windows). Guarda só o que ajuda o usuário a digitar menos: nunca dado
 * bancário, senha, PIN nem certificado. A versão do esquema fica em {@code PRAGMA user_version}; cada migração roda
 * numa transação. Um arquivo ilegível ou de versão mais nova nunca é apagado nem alterado.
 */
public final class SqliteDatabase implements AutoCloseable {
    public static final int VERSAO_ATUAL = 7;

    private static final String[] ESQUEMA_V1 = {
            """
            CREATE TABLE credor (
                cnpj TEXT PRIMARY KEY,
                nome TEXT,
                apelido TEXT,
                atualizado_em TEXT NOT NULL
            )""",
            """
            CREATE TABLE ne (
                numero TEXT PRIMARY KEY,
                cnpj TEXT,
                descricao TEXT,
                valor_original TEXT,
                lido_em TEXT
            )""",
            """
            CREATE TABLE subelemento (
                ne TEXT NOT NULL,
                subelemento TEXT NOT NULL,
                valor_a_liquidar TEXT,
                lido_em TEXT,
                PRIMARY KEY (ne, subelemento)
            )""",
            """
            CREATE TABLE dh_lancada (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ne TEXT NOT NULL,
                cnpj TEXT NOT NULL,
                subelemento TEXT,
                origem TEXT,
                valor_total TEXT,
                np TEXT,
                situacao TEXT NOT NULL,
                criada_em TEXT NOT NULL
            )""",
            """
            CREATE TABLE nf_lancada (
                cnpj TEXT NOT NULL,
                numero_nf TEXT NOT NULL,
                dh_id INTEGER NOT NULL REFERENCES dh_lancada(id),
                emissao TEXT,
                valor TEXT,
                PRIMARY KEY (cnpj, numero_nf, dh_id)
            )"""
    };

    /**
     * Versão 2 (14/10/2026): o CNPJ do favorecido da NE lido no CONNE (preenche o CNPJ sozinho ao digitar a NE e mostra,
     * na lista de DHs lançadas, se o pedido bateu com o credor da NE) e o nome novo "não registrada" no lugar de
     * "descartada". Nada é apagado; as colunas novas começam nulas nas linhas antigas.
     */
    private static final String[] MIGRACAO_V2 = {
            "ALTER TABLE ne ADD COLUMN cnpj_favorecido TEXT",
            "ALTER TABLE dh_lancada ADD COLUMN favorecido_ne TEXT",
            "UPDATE dh_lancada SET situacao = 'não registrada' WHERE situacao = 'descartada'"
    };

    /**
     * Versão 3 (17/10/2026): a UG entra na chave da NE (duas UGs podem ter o mesmo número de NE; antes a segunda
     * sobrescrevia a primeira). O SQLite não troca chave primária com ALTER, então {@code ne} e {@code subelemento} são
     * recriadas e copiadas. As linhas antigas ficam com UG vazia ("desconhecida") e são adotadas pela UG logada na
     * próxima leitura da mesma NE no CONNE. {@code dh_lancada} ganha a UG (vazia nas DHs antigas). Nada é apagado.
     */
    private static final String[] MIGRACAO_V3 = {
            """
            CREATE TABLE ne_v3 (
                ug TEXT NOT NULL DEFAULT '',
                numero TEXT NOT NULL,
                cnpj TEXT,
                descricao TEXT,
                valor_original TEXT,
                lido_em TEXT,
                cnpj_favorecido TEXT,
                PRIMARY KEY (ug, numero)
            )""",
            "INSERT INTO ne_v3(ug, numero, cnpj, descricao, valor_original, lido_em, cnpj_favorecido) "
                    + "SELECT '', numero, cnpj, descricao, valor_original, lido_em, cnpj_favorecido FROM ne",
            "DROP TABLE ne",
            "ALTER TABLE ne_v3 RENAME TO ne",
            """
            CREATE TABLE subelemento_v3 (
                ug TEXT NOT NULL DEFAULT '',
                ne TEXT NOT NULL,
                subelemento TEXT NOT NULL,
                valor_a_liquidar TEXT,
                lido_em TEXT,
                PRIMARY KEY (ug, ne, subelemento)
            )""",
            "INSERT INTO subelemento_v3(ug, ne, subelemento, valor_a_liquidar, lido_em) "
                    + "SELECT '', ne, subelemento, valor_a_liquidar, lido_em FROM subelemento",
            "DROP TABLE subelemento",
            "ALTER TABLE subelemento_v3 RENAME TO subelemento",
            "ALTER TABLE dh_lancada ADD COLUMN ug TEXT NOT NULL DEFAULT ''"
    };

    /** v4: o catálogo de NPs lidas no CONDH (Optantes ou não), por UG. Sem dado bancário. */
    private static final String[] MIGRACAO_V4 = {
            """
            CREATE TABLE np_catalogo (
                ug TEXT NOT NULL,
                np TEXT NOT NULL,
                credor TEXT,
                estado TEXT,
                valor_liquido TEXT,
                deducoes TEXT,
                encargos TEXT,
                classificacao TEXT NOT NULL,
                tem_aba_deducao INTEGER NOT NULL,
                observacao TEXT,
                situacao TEXT,
                itens INTEGER NOT NULL,
                ne TEXT,
                subelemento TEXT,
                lida_em TEXT NOT NULL,
                PRIMARY KEY (ug, np)
            )""",
            "CREATE INDEX np_catalogo_credor ON np_catalogo(ug, credor)"
    };

    /**
     * v5 (22/10/2026): a classificação da DH lançada (OPTANTE ou NAO_OPTANTE; vazia nas DHs antigas, que não são
     * oferecidas ao Não Optante). Só acrescenta a coluna; nada é apagado.
     */
    private static final String[] MIGRACAO_V5 = {
            "ALTER TABLE dh_lancada ADD COLUMN classificacao TEXT NOT NULL DEFAULT ''"
    };

    /**
     * v6 (22/10/2026): o tipo de despesa da DH lançada (CONSUMO, PERMANENTE ou SERVICO; vazio nas DHs antigas), para o botão
     * "Usar" mostrar o tipo de cada NP oferecida. Só acrescenta a coluna; nada é apagado.
     */
    private static final String[] MIGRACAO_V6 = {
            "ALTER TABLE dh_lancada ADD COLUMN tipo TEXT NOT NULL DEFAULT ''"
    };

    /**
     * v7 (22/10/2026): o Código DARF (4 dígitos) e a Natureza de Rendimento (5 dígitos) da aba Dedução de cada NP Não
     * Optante do catálogo, só para o botão "Usar" sugerir no Pedido (vazios nas NPs antigas e nas Optantes; a próxima
     * atualização do catálogo lê só a aba Dedução das Não Optantes que faltam). Só acrescenta colunas; nada é apagado.
     */
    private static final String[] MIGRACAO_V7 = {
            "ALTER TABLE np_catalogo ADD COLUMN codigo_darf TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE np_catalogo ADD COLUMN natureza_rendimento TEXT NOT NULL DEFAULT ''"
    };

    private final Connection conexao;

    private SqliteDatabase(Connection conexao) {
        this.conexao = conexao;
    }

    public static Path caminhoPadrao() {
        return caminhoPadrao(System.getenv(), System.getProperty("user.home"));
    }

    /** dados.db na {@link PastaLocal}. */
    static Path caminhoPadrao(Map<String, String> ambiente, String pastaDoUsuario) {
        return PastaLocal.base(ambiente, pastaDoUsuario).resolve("dados.db");
    }

    public static SqliteDatabase abrir(Path arquivo) {
        Connection conexao = null;
        try {
            Files.createDirectories(arquivo.toAbsolutePath().getParent());
            conexao = DriverManager.getConnection("jdbc:sqlite:" + arquivo.toAbsolutePath());
            int versao = lerVersao(conexao);
            if (versao > VERSAO_ATUAL) {
                throw new BancoIndisponivelException("Os dados locais foram criados por uma versão mais nova da ferramenta "
                        + "(esquema " + versao + "). Eles não foram abertos nem alterados.", null);
            }
            migrar(conexao, versao);
            return new SqliteDatabase(conexao);
        } catch (BancoIndisponivelException e) {
            fechar(conexao);
            throw e;
        } catch (SQLException | IOException | RuntimeException e) {
            fechar(conexao);
            throw new BancoIndisponivelException("Não consegui abrir os dados locais (" + e.getClass().getSimpleName()
                    + "). A ferramenta continua funcionando, mas não vai lembrar nada desta vez.", e);
        }
    }

    private static int lerVersao(Connection conexao) throws SQLException {
        try (Statement st = conexao.createStatement(); ResultSet rs = st.executeQuery("PRAGMA user_version")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private static void migrar(Connection conexao, int deVersao) throws SQLException {
        if (deVersao >= VERSAO_ATUAL) {
            return;
        }
        boolean auto = conexao.getAutoCommit();
        conexao.setAutoCommit(false);
        try (Statement st = conexao.createStatement()) {
            if (deVersao < 1) {
                for (String comando : ESQUEMA_V1) {
                    st.executeUpdate(comando);
                }
            }
            if (deVersao < 2) {
                for (String comando : MIGRACAO_V2) {
                    st.executeUpdate(comando);
                }
            }
            if (deVersao < 3) {
                for (String comando : MIGRACAO_V3) {
                    st.executeUpdate(comando);
                }
            }
            if (deVersao < 4) {
                for (String comando : MIGRACAO_V4) {
                    st.executeUpdate(comando);
                }
            }
            if (deVersao < 5) {
                for (String comando : MIGRACAO_V5) {
                    st.executeUpdate(comando);
                }
            }
            if (deVersao < 6) {
                for (String comando : MIGRACAO_V6) {
                    st.executeUpdate(comando);
                }
            }
            if (deVersao < 7) {
                for (String comando : MIGRACAO_V7) {
                    st.executeUpdate(comando);
                }
            }
            st.execute("PRAGMA user_version = " + VERSAO_ATUAL);
            conexao.commit();
        } catch (SQLException | RuntimeException e) {
            conexao.rollback();
            throw e;
        } finally {
            conexao.setAutoCommit(auto);
        }
    }

    private static void fechar(Connection conexao) {
        if (conexao != null) {
            try {
                conexao.close();
            } catch (SQLException ignorado) {
                // já estava inutilizável
            }
        }
    }

    public Connection conexao() {
        return conexao;
    }

    public int versao() throws SQLException {
        return lerVersao(conexao);
    }

    @Override
    public void close() {
        fechar(conexao);
    }
}
