package br.tesouraria.siafi.dh.dados;

import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * {@link DhLancadaRepository} que vive só na memória: serve aos testes da regra de negócio e define o comportamento que a
 * versão em disco precisa repetir. Não é segura para várias threads (o armazenamento real roda numa thread só).
 */
public final class InMemoryDhLancadaRepository implements DhLancadaRepository {
    private record Registro(DhLancada dh, List<NotaFiscal> nfs) {}

    private final Clock relogio;
    private final List<Registro> registros = new ArrayList<>();
    private long proximoId = 1;

    public InMemoryDhLancadaRepository() {
        this(Clock.systemDefaultZone());
    }

    public InMemoryDhLancadaRepository(Clock relogio) {
        this.relogio = relogio;
    }

    @Override
    public long registrarPreenchida(PedidoDh pedido, String favorecidoDaNe, String ug) {
        return registrarPreenchida(pedido, favorecidoDaNe, ug, null);
    }

    @Override
    public long registrarPreenchida(PedidoDh pedido, String favorecidoDaNe, String ug,
                                    br.tesouraria.siafi.dh.regras.TipoDespesa tipo) {
        long id = proximoId++;
        String favorecido = favorecidoDaNe == null || favorecidoDaNe.isBlank() ? null : favorecidoDaNe.strip();
        DhLancada dh = new DhLancada(id, pedido.ne().formatado(), pedido.cnpj(), pedido.subelementoEsperado(),
                pedido.numeroDhOrigem(), pedido.total(), null, Situacao.PREENCHIDA, LocalDateTime.now(relogio),
                favorecido, ug, DhLancadaRepository.classificacaoDo(pedido), tipo);
        registros.add(new Registro(dh, List.copyOf(pedido.nfs())));
        return id;
    }

    @Override
    public List<NfJaLancada> nfsJaLancadas(String cnpj, List<NotaFiscal> nfs) {
        List<NfJaLancada> achadas = new ArrayList<>();
        for (Registro r : registros) {
            DhLancada dh = r.dh();
            if (!dh.cnpj().equals(cnpj) || dh.situacao() == Situacao.NAO_REGISTRADA) {
                continue;
            }
            for (NotaFiscal consultada : nfs) {
                for (NotaFiscal guardada : r.nfs()) {
                    if (guardada.numero().equals(consultada.numero()) && guardada.emissao().equals(consultada.emissao())) {
                        achadas.add(new NfJaLancada(guardada.numero(), guardada.emissao(),
                                dh.criadaEm().toLocalDate(), dh.situacao(), dh.np()));
                    }
                }
            }
        }
        return achadas;
    }

    @Override
    public List<DhLancada> listar() {
        List<DhLancada> todas = new ArrayList<>();
        for (Registro r : registros) {
            todas.add(r.dh());
        }
        Collections.reverse(todas);
        return todas;
    }

    @Override
    public void informarNp(long dhId, String np) {
        String limpa = np == null ? "" : np.strip();
        if (!NP.matcher(limpa).matches()) {
            throw new IllegalArgumentException("A NP deve ser como 2026NP000555 (ano, NP e 6 dígitos).");
        }
        int indice = indiceDe(dhId);
        DhLancada dh = registros.get(indice).dh();
        troca(indice, new DhLancada(dh.id(), dh.ne(), dh.cnpj(), dh.subelemento(), dh.origem(), dh.valorTotal(),
                limpa, Situacao.REGISTRADA, dh.criadaEm(), dh.favorecidoNe(), dh.ug(), dh.classificacao(), dh.tipo()));
    }

    @Override
    public void marcarNaoRegistrada(long dhId) {
        int indice = indiceDe(dhId);
        DhLancada dh = registros.get(indice).dh();
        if (dh.situacao() == Situacao.NAO_REGISTRADA) {
            return;
        }
        troca(indice, new DhLancada(dh.id(), dh.ne(), dh.cnpj(), dh.subelemento(), dh.origem(), dh.valorTotal(),
                null, Situacao.NAO_REGISTRADA, dh.criadaEm(), dh.favorecidoNe(), dh.ug(), dh.classificacao(), dh.tipo()));
    }

    @Override
    public void apagar(long dhId) {
        registros.remove(indiceDe(dhId));
    }

    @Override
    public Optional<String> origemSugerida(String ug, String ne, String cnpj) {
        return origemSugerida(ug, ne, cnpj, Optional.empty());
    }

    @Override
    public Optional<String> origemSugerida(String ug, String ne, String cnpj, Optional<ClassificacaoNp> exigida) {
        java.util.function.Predicate<DhLancada> daUg = dh -> ug.isEmpty() || dh.ug().isEmpty() || dh.ug().equals(ug);
        java.util.function.Predicate<DhLancada> daClassificacao = dh -> exigida.isEmpty()
                || exigida.get().equals(dh.classificacao());
        java.util.function.Predicate<DhLancada> aceita = daUg.and(daClassificacao);
        Optional<String> daNe = maisNovaRegistrada(dh -> aceita.test(dh) && dh.ne().equals(ne));
        return daNe.isPresent() ? daNe : maisNovaRegistrada(dh -> aceita.test(dh) && dh.cnpj().equals(cnpj));
    }

    private Optional<String> maisNovaRegistrada(java.util.function.Predicate<DhLancada> filtro) {
        for (int i = registros.size() - 1; i >= 0; i--) {
            DhLancada dh = registros.get(i).dh();
            if (dh.situacao() == Situacao.REGISTRADA && dh.np() != null && filtro.test(dh)) {
                return Optional.of(dh.np());
            }
        }
        return Optional.empty();
    }

    private int indiceDe(long dhId) {
        for (int i = 0; i < registros.size(); i++) {
            if (registros.get(i).dh().id() == dhId) {
                return i;
            }
        }
        throw new IllegalArgumentException("Não existe DH lançada com o número " + dhId + ".");
    }

    private void troca(int indice, DhLancada nova) {
        registros.set(indice, new Registro(nova, registros.get(indice).nfs()));
    }
}
