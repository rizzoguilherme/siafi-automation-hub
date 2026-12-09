package br.tesouraria.siafi.app.dados;

import br.tesouraria.siafi.dh.dados.CredorRepository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Optional;

/** {@link CredorRepository} sobre o banco local. Uma conexão só: os métodos são sincronizados. */
public final class SqliteCredorRepository implements CredorRepository {
    private final SqliteDatabase banco;

    public SqliteCredorRepository(SqliteDatabase banco) {
        this.banco = banco;
    }

    @Override
    public synchronized Optional<String> apelido(String cnpj) {
        try (PreparedStatement ps = banco.conexao().prepareStatement("SELECT apelido FROM credor WHERE cnpj = ?")) {
            ps.setString(1, cnpj);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.ofNullable(rs.getString(1)).filter(a -> !a.isBlank()) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new BancoIndisponivelException("Não consegui ler os dados locais.", e);
        }
    }

    @Override
    public synchronized Optional<String> nome(String cnpj) {
        try (PreparedStatement ps = banco.conexao().prepareStatement("SELECT nome FROM credor WHERE cnpj = ?")) {
            ps.setString(1, cnpj);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.ofNullable(rs.getString(1)).filter(n -> !n.isBlank()) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new BancoIndisponivelException("Não consegui ler os dados locais.", e);
        }
    }

    @Override
    public synchronized void salvarNome(String cnpj, String nome) {
        String sql = "INSERT INTO credor(cnpj, nome, atualizado_em) VALUES (?, ?, ?) "
                + "ON CONFLICT(cnpj) DO UPDATE SET nome = excluded.nome, atualizado_em = excluded.atualizado_em";
        try (PreparedStatement ps = banco.conexao().prepareStatement(sql)) {
            ps.setString(1, cnpj);
            ps.setString(2, nome);
            ps.setString(3, LocalDate.now().toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new BancoIndisponivelException("Não consegui gravar os dados locais.", e);
        }
    }

    @Override
    public synchronized void salvarApelido(String cnpj, String apelido) {
        String sql = "INSERT INTO credor(cnpj, apelido, atualizado_em) VALUES (?, ?, ?) "
                + "ON CONFLICT(cnpj) DO UPDATE SET apelido = excluded.apelido, atualizado_em = excluded.atualizado_em";
        try (PreparedStatement ps = banco.conexao().prepareStatement(sql)) {
            ps.setString(1, cnpj);
            ps.setString(2, apelido);
            ps.setString(3, LocalDate.now().toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new BancoIndisponivelException("Não consegui gravar os dados locais.", e);
        }
    }
}
