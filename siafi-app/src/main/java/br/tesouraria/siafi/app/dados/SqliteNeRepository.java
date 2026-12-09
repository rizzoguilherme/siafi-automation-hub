package br.tesouraria.siafi.app.dados;

import br.tesouraria.siafi.dh.dados.NeRepository;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Optional;

/** {@link NeRepository} sobre o banco local: a NE e o último subelemento lido, gravados juntos numa transação. */
public final class SqliteNeRepository implements NeRepository {
    private final SqliteDatabase banco;

    public SqliteNeRepository(SqliteDatabase banco) {
        this.banco = banco;
    }

    @Override
    public synchronized Optional<NeLembrada> ne(String ug, String numeroFormatado) {
        String ugLogada = ug == null ? "" : ug.strip();
        // O mesmo número em mais de uma UG e nenhuma UG para escolher: não adivinha.
        if (ugLogada.isEmpty() && quantasUgs(numeroFormatado) > 1) {
            return Optional.empty();
        }
        // A UG pedida vem primeiro; a linha sem UG (guardada antes da v3) vale para qualquer UG.
        String sql = "SELECT n.cnpj, n.descricao, n.lido_em, s.subelemento, s.valor_a_liquidar, n.cnpj_favorecido, n.ug "
                + "FROM ne n LEFT JOIN subelemento s ON s.ne = n.numero AND s.ug = n.ug "
                + "WHERE n.numero = ? AND (? = '' OR n.ug IN (?, '')) "
                + "ORDER BY (n.ug = ?) DESC, s.lido_em DESC LIMIT 1";
        try (PreparedStatement ps = banco.conexao().prepareStatement(sql)) {
            ps.setString(1, numeroFormatado);
            ps.setString(2, ugLogada);
            ps.setString(3, ugLogada);
            ps.setString(4, ugLogada);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                String valor = rs.getString(5);
                String lido = rs.getString(3);
                return Optional.of(new NeLembrada(numeroFormatado, rs.getString(1), rs.getString(2), rs.getString(4),
                        valor == null ? null : new BigDecimal(valor), lido == null ? null : LocalDate.parse(lido),
                        rs.getString(6), rs.getString(7)));
            }
        } catch (SQLException | RuntimeException e) {
            throw new BancoIndisponivelException("Não consegui ler os dados locais.", e);
        }
    }

    private int quantasUgs(String numeroFormatado) {
        try (PreparedStatement ps = banco.conexao().prepareStatement("SELECT COUNT(*) FROM ne WHERE numero = ?")) {
            ps.setString(1, numeroFormatado);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException | RuntimeException e) {
            throw new BancoIndisponivelException("Não consegui ler os dados locais.", e);
        }
    }

    @Override
    public synchronized void salvar(NeLembrada ne) {
        Connection c = banco.conexao();
        String lido = ne.lidoEm() == null ? null : ne.lidoEm().toString();
        String valor = ne.valorALiquidar() == null ? null : ne.valorALiquidar().toPlainString();
        try {
            c.setAutoCommit(false);
            if (!ne.ug().isEmpty()) {
                adotarNeSemUg(c, ne.ug(), ne.ne());
            }
            try (PreparedStatement n = c.prepareStatement(
                    "INSERT INTO ne(ug, numero, cnpj, descricao, lido_em, cnpj_favorecido) VALUES (?, ?, ?, ?, ?, ?) "
                            + "ON CONFLICT(ug, numero) DO UPDATE SET cnpj = excluded.cnpj, "
                            + "descricao = excluded.descricao, lido_em = excluded.lido_em, "
                            // Uma leitura sem favorecido não apaga o que já se sabia do credor da NE.
                            + "cnpj_favorecido = COALESCE(excluded.cnpj_favorecido, ne.cnpj_favorecido)");
                 PreparedStatement s = c.prepareStatement(
                         "INSERT INTO subelemento(ug, ne, subelemento, valor_a_liquidar, lido_em) VALUES (?, ?, ?, ?, ?) "
                                 + "ON CONFLICT(ug, ne, subelemento) DO UPDATE SET "
                                 + "valor_a_liquidar = excluded.valor_a_liquidar, lido_em = excluded.lido_em")) {
                n.setString(1, ne.ug());
                n.setString(2, ne.ne());
                n.setString(3, ne.cnpj());
                n.setString(4, ne.descricao());
                n.setString(5, lido);
                String favorecido = ne.cnpjFavorecido() == null || ne.cnpjFavorecido().isBlank() ? null
                        : ne.cnpjFavorecido().strip();
                n.setString(6, favorecido);
                n.executeUpdate();
                if (ne.subelemento() != null && !ne.subelemento().isBlank()) {
                    s.setString(1, ne.ug());
                    s.setString(2, ne.ne());
                    s.setString(3, ne.subelemento());
                    s.setString(4, valor);
                    s.setString(5, lido);
                    s.executeUpdate();
                }
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        } catch (SQLException | RuntimeException e) {
            throw new BancoIndisponivelException("Não consegui gravar os dados locais.", e);
        }
    }

    /**
     * A NE guardada antes da v3 (UG vazia) passa a ser desta UG, se esta UG ainda não tem a mesma NE. Sem isso a
     * primeira leitura depois da migração criaria uma segunda linha para a mesma NE.
     */
    private static void adotarNeSemUg(Connection c, String ug, String numero) throws SQLException {
        try (PreparedStatement n = c.prepareStatement(
                "UPDATE ne SET ug = ? WHERE ug = '' AND numero = ? "
                        + "AND NOT EXISTS (SELECT 1 FROM ne x WHERE x.ug = ? AND x.numero = ?)");
             PreparedStatement s = c.prepareStatement(
                     "UPDATE subelemento SET ug = ? WHERE ug = '' AND ne = ? AND NOT EXISTS "
                             + "(SELECT 1 FROM subelemento x WHERE x.ug = ? AND x.ne = subelemento.ne "
                             + "AND x.subelemento = subelemento.subelemento)")) {
            n.setString(1, ug);
            n.setString(2, numero);
            n.setString(3, ug);
            n.setString(4, numero);
            if (n.executeUpdate() > 0) {
                s.setString(1, ug);
                s.setString(2, numero);
                s.setString(3, ug);
                s.executeUpdate();
            }
        }
    }
}
