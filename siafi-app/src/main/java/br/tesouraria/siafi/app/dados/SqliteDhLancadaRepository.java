package br.tesouraria.siafi.app.dados;

import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * {@link DhLancadaRepository} sobre o banco local. A DH e as NFs dela são gravadas juntas numa transação: se qualquer parte
 * falha, nada fica. As regras (NP no formato, transições de situação) são as da versão em memória.
 */
public final class SqliteDhLancadaRepository implements DhLancadaRepository {
    private static final String COLUNAS =
            "id, ne, cnpj, subelemento, origem, valor_total, np, situacao, criada_em, favorecido_ne, ug, classificacao, tipo";

    private final SqliteDatabase banco;
    private final Clock relogio;

    public SqliteDhLancadaRepository(SqliteDatabase banco) {
        this(banco, Clock.systemDefaultZone());
    }

    SqliteDhLancadaRepository(SqliteDatabase banco, Clock relogio) {
        this.banco = banco;
        this.relogio = relogio;
    }

    @Override
    public synchronized long registrarPreenchida(PedidoDh pedido, String favorecidoDaNe, String ug) {
        return registrarPreenchida(pedido, favorecidoDaNe, ug, null);
    }

    @Override
    public synchronized long registrarPreenchida(PedidoDh pedido, String favorecidoDaNe, String ug,
                                                 br.tesouraria.siafi.dh.regras.TipoDespesa tipo) {
        Connection c = banco.conexao();
        String agora = LocalDateTime.now(relogio).truncatedTo(ChronoUnit.SECONDS).toString();
        try {
            c.setAutoCommit(false);
            try (PreparedStatement dh = c.prepareStatement(
                    "INSERT INTO dh_lancada(ne, cnpj, subelemento, origem, valor_total, np, situacao, criada_em, "
                            + "favorecido_ne, ug, classificacao, tipo) VALUES (?, ?, ?, ?, ?, NULL, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
                 PreparedStatement nf = c.prepareStatement(
                         "INSERT OR IGNORE INTO nf_lancada(cnpj, numero_nf, dh_id, emissao, valor) "
                                 + "VALUES (?, ?, ?, ?, ?)")) {
                dh.setString(1, pedido.ne().formatado());
                dh.setString(2, pedido.cnpj());
                dh.setString(3, pedido.subelementoEsperado());
                dh.setString(4, pedido.numeroDhOrigem());
                dh.setString(5, pedido.total().toPlainString());
                dh.setString(6, Situacao.PREENCHIDA.texto());
                dh.setString(7, agora);
                dh.setString(8, favorecidoDaNe == null || favorecidoDaNe.isBlank() ? null : favorecidoDaNe.strip());
                dh.setString(9, ug == null ? "" : ug.strip());
                dh.setString(10, DhLancadaRepository.classificacaoDo(pedido).name());
                dh.setString(11, tipo == null ? "" : tipo.name());
                dh.executeUpdate();
                long id;
                try (ResultSet chaves = dh.getGeneratedKeys()) {
                    if (!chaves.next()) {
                        throw new SQLException("O banco não devolveu o número da DH.");
                    }
                    id = chaves.getLong(1);
                }
                for (NotaFiscal n : pedido.nfs()) {
                    nf.setString(1, pedido.cnpj());
                    nf.setString(2, n.numero());
                    nf.setLong(3, id);
                    nf.setString(4, n.emissao().toString());
                    nf.setString(5, n.valor().toPlainString());
                    nf.executeUpdate();
                }
                c.commit();
                return id;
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

    @Override
    public synchronized List<NfJaLancada> nfsJaLancadas(String cnpj, List<NotaFiscal> nfs) {
        String sql = "SELECT n.numero_nf, n.emissao, d.criada_em, d.situacao, d.np "
                + "FROM nf_lancada n JOIN dh_lancada d ON d.id = n.dh_id "
                + "WHERE n.cnpj = ? AND n.numero_nf = ? AND n.emissao = ? AND d.situacao <> ? "
                + "ORDER BY d.id DESC";
        List<NfJaLancada> achadas = new ArrayList<>();
        try (PreparedStatement ps = banco.conexao().prepareStatement(sql)) {
            for (NotaFiscal consultada : nfs) {
                ps.setString(1, cnpj);
                ps.setString(2, consultada.numero());
                ps.setString(3, consultada.emissao().toString());
                ps.setString(4, Situacao.NAO_REGISTRADA.texto());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        achadas.add(new NfJaLancada(rs.getString(1), LocalDate.parse(rs.getString(2)),
                                LocalDateTime.parse(rs.getString(3)).toLocalDate(),
                                Situacao.deTexto(rs.getString(4)), rs.getString(5)));
                    }
                }
            }
            return achadas;
        } catch (SQLException | RuntimeException e) {
            throw new BancoIndisponivelException("Não consegui ler os dados locais.", e);
        }
    }

    @Override
    public synchronized List<DhLancada> listar() {
        List<DhLancada> todas = new ArrayList<>();
        try (Statement st = banco.conexao().createStatement();
             ResultSet rs = st.executeQuery("SELECT " + COLUNAS + " FROM dh_lancada ORDER BY id DESC")) {
            while (rs.next()) {
                todas.add(daLinha(rs));
            }
            return todas;
        } catch (SQLException | RuntimeException e) {
            throw new BancoIndisponivelException("Não consegui ler os dados locais.", e);
        }
    }

    @Override
    public synchronized void informarNp(long dhId, String np) {
        String limpa = np == null ? "" : np.strip();
        if (!NP.matcher(limpa).matches()) {
            throw new IllegalArgumentException("A NP deve ser como 2026NP000555 (ano, NP e 6 dígitos).");
        }
        buscar(dhId); // recusa DH inexistente
        atualizar(dhId, limpa, Situacao.REGISTRADA);
    }

    @Override
    public synchronized void marcarNaoRegistrada(long dhId) {
        DhLancada dh = buscar(dhId);
        if (dh.situacao() == Situacao.NAO_REGISTRADA) {
            return;
        }
        atualizar(dhId, null, Situacao.NAO_REGISTRADA);
    }

    @Override
    public synchronized void apagar(long dhId) {
        buscar(dhId); // recusa DH inexistente
        Connection c = banco.conexao();
        try {
            c.setAutoCommit(false);
            try (PreparedStatement nfs = c.prepareStatement("DELETE FROM nf_lancada WHERE dh_id = ?");
                 PreparedStatement dh = c.prepareStatement("DELETE FROM dh_lancada WHERE id = ?")) {
                nfs.setLong(1, dhId);
                nfs.executeUpdate();
                dh.setLong(1, dhId);
                dh.executeUpdate();
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        } catch (SQLException | RuntimeException e) {
            throw new BancoIndisponivelException("Não consegui apagar a DH dos dados locais.", e);
        }
    }

    @Override
    public synchronized Optional<String> origemSugerida(String ug, String ne, String cnpj) {
        return origemSugerida(ug, ne, cnpj, Optional.empty());
    }

    @Override
    public synchronized Optional<String> origemSugerida(String ug, String ne, String cnpj,
                                                        Optional<ClassificacaoNp> exigida) {
        String ugLogada = ug == null ? "" : ug.strip();
        String classificacao = exigida.map(Enum::name).orElse("");
        Optional<String> daNe = maisNovaRegistrada(ugLogada, classificacao, "ne", ne);
        return daNe.isPresent() ? daNe : maisNovaRegistrada(ugLogada, classificacao, "cnpj", cnpj);
    }

    /** {@code classificacao} vazio = sem filtro; senão só DH com essa classificação (as antigas, vazias, não entram). */
    private Optional<String> maisNovaRegistrada(String ug, String classificacao, String coluna, String valor) {
        String sql = "SELECT np FROM dh_lancada WHERE situacao = ? AND np IS NOT NULL AND " + coluna
                + " = ? AND (? = '' OR ug IN (?, '')) AND (? = '' OR classificacao = ?) ORDER BY id DESC LIMIT 1";
        try (PreparedStatement ps = banco.conexao().prepareStatement(sql)) {
            ps.setString(1, Situacao.REGISTRADA.texto());
            ps.setString(2, valor);
            ps.setString(3, ug);
            ps.setString(4, ug);
            ps.setString(5, classificacao);
            ps.setString(6, classificacao);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getString(1)) : Optional.empty();
            }
        } catch (SQLException | RuntimeException e) {
            throw new BancoIndisponivelException("Não consegui ler os dados locais.", e);
        }
    }

    private DhLancada buscar(long dhId) {
        try (PreparedStatement ps = banco.conexao().prepareStatement(
                "SELECT " + COLUNAS + " FROM dh_lancada WHERE id = ?")) {
            ps.setLong(1, dhId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalArgumentException("Não existe DH lançada com o número " + dhId + ".");
                }
                return daLinha(rs);
            }
        } catch (SQLException | RuntimeException e) {
            if (e instanceof IllegalArgumentException semDh) {
                throw semDh;
            }
            throw new BancoIndisponivelException("Não consegui ler os dados locais.", e);
        }
    }

    private void atualizar(long dhId, String np, Situacao situacao) {
        try (PreparedStatement ps = banco.conexao().prepareStatement(
                "UPDATE dh_lancada SET np = ?, situacao = ? WHERE id = ?")) {
            ps.setString(1, np);
            ps.setString(2, situacao.texto());
            ps.setLong(3, dhId);
            ps.executeUpdate();
        } catch (SQLException | RuntimeException e) {
            throw new BancoIndisponivelException("Não consegui gravar os dados locais.", e);
        }
    }

    private static DhLancada daLinha(ResultSet rs) throws SQLException {
        String valor = rs.getString(6);
        return new DhLancada(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                valor == null ? null : new BigDecimal(valor), rs.getString(7), Situacao.deTexto(rs.getString(8)),
                LocalDateTime.parse(rs.getString(9)), rs.getString(10), rs.getString(11), classificacaoDeTexto(rs.getString(12)),
                tipoDeTexto(rs.getString(13)));
    }

    private static br.tesouraria.siafi.dh.regras.TipoDespesa tipoDeTexto(String texto) {
        for (br.tesouraria.siafi.dh.regras.TipoDespesa t : br.tesouraria.siafi.dh.regras.TipoDespesa.values()) {
            if (t.name().equals(texto)) {
                return t;
            }
        }
        return null;
    }

    /** Vazio (DH antiga) ou desconhecido vira nulo: essas DHs não entram no filtro do Não Optante. */
    private static ClassificacaoNp classificacaoDeTexto(String texto) {
        for (ClassificacaoNp c : ClassificacaoNp.values()) {
            if (c.name().equals(texto)) {
                return c;
            }
        }
        return null;
    }
}
