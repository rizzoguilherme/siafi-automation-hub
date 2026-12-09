package br.tesouraria.siafi.app.dados;

import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;
import br.tesouraria.siafi.dh.catalogo.NpCatalogoRepository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** {@link NpCatalogoRepository} sobre o banco local (tabela {@code np_catalogo}, esquema v7). */
public final class SqliteNpCatalogoRepository implements NpCatalogoRepository {
    private static final String COLUNAS = "ug, np, credor, estado, valor_liquido, deducoes, encargos, classificacao, "
            + "tem_aba_deducao, observacao, situacao, itens, ne, subelemento, lida_em, codigo_darf, natureza_rendimento";

    private final SqliteDatabase banco;

    public SqliteNpCatalogoRepository(SqliteDatabase banco) {
        this.banco = banco;
    }

    @Override
    public synchronized Optional<NpCatalogada> np(String ug, String np) {
        String sql = "SELECT " + COLUNAS + " FROM np_catalogo WHERE ug = ? AND np = ?";
        try (PreparedStatement ps = banco.conexao().prepareStatement(sql)) {
            ps.setString(1, ug);
            ps.setString(2, np);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(ler(rs)) : Optional.empty();
            }
        } catch (SQLException | RuntimeException e) {
            throw new BancoIndisponivelException("Não consegui ler os dados locais.", e);
        }
    }

    @Override
    public synchronized void salvar(NpCatalogada np) {
        String sql = "INSERT OR REPLACE INTO np_catalogo(" + COLUNAS + ") VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = banco.conexao().prepareStatement(sql)) {
            ps.setString(1, np.ug());
            ps.setString(2, np.np());
            ps.setString(3, np.credor());
            ps.setString(4, np.estado());
            ps.setString(5, np.valorLiquido());
            ps.setString(6, np.deducoes());
            ps.setString(7, np.encargos());
            ps.setString(8, np.classificacao().name());
            ps.setInt(9, np.temAbaDeducao() ? 1 : 0);
            ps.setString(10, np.observacao());
            ps.setString(11, np.situacao());
            ps.setInt(12, np.itens());
            ps.setString(13, np.ne());
            ps.setString(14, np.subelemento());
            ps.setString(15, np.lidaEm().toString());
            ps.setString(16, np.codigoDarf());
            ps.setString(17, np.naturezaRendimento());
            ps.executeUpdate();
        } catch (SQLException | RuntimeException e) {
            throw new BancoIndisponivelException("Não consegui gravar os dados locais.", e);
        }
    }

    @Override
    public synchronized List<NpCatalogada> optantesDeUmItem(String ug) {
        String sql = "SELECT " + COLUNAS + " FROM np_catalogo WHERE ug = ? AND classificacao = 'OPTANTE' AND itens = 1 "
                + "AND tem_aba_deducao = 0 ORDER BY np DESC";
        try (PreparedStatement ps = banco.conexao().prepareStatement(sql)) {
            ps.setString(1, ug);
            List<NpCatalogada> lista = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(ler(rs));
                }
            }
            return List.copyOf(lista);
        } catch (SQLException | RuntimeException e) {
            throw new BancoIndisponivelException("Não consegui ler os dados locais.", e);
        }
    }

    @Override
    public synchronized int quantas(String ug) {
        try (PreparedStatement ps = banco.conexao().prepareStatement("SELECT COUNT(*) FROM np_catalogo WHERE ug = ?")) {
            ps.setString(1, ug);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException | RuntimeException e) {
            throw new BancoIndisponivelException("Não consegui ler os dados locais.", e);
        }
    }

    @Override
    public synchronized List<NpCatalogada> todas() {
        String sql = "SELECT " + COLUNAS + " FROM np_catalogo ORDER BY ug, np DESC";
        try (PreparedStatement ps = banco.conexao().prepareStatement(sql)) {
            List<NpCatalogada> lista = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(ler(rs));
                }
            }
            return List.copyOf(lista);
        } catch (SQLException | RuntimeException e) {
            throw new BancoIndisponivelException("Não consegui ler os dados locais.", e);
        }
    }

    private static NpCatalogada ler(ResultSet rs) throws SQLException {
        return new NpCatalogada(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                rs.getString(6), rs.getString(7), ClassificacaoNp.valueOf(rs.getString(8)), rs.getInt(9) == 1,
                rs.getString(10), rs.getString(11), rs.getInt(12), rs.getString(13), rs.getString(14),
                LocalDateTime.parse(rs.getString(15)), rs.getString(16), rs.getString(17));
    }
}
