package br.tesouraria.siafi.dh.catalogo;


import br.tesouraria.siafi.core.texto.Dinheiro;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * O catálogo de NPs realizadas que a ferramenta já leu no CONDH, por UG. Serve para a busca da origem não abrir de
 * novo o detalhe de NPs conhecidas. A NP que vai ser copiada é sempre conferida de novo no SIAFI.
 */
public interface NpCatalogoRepository {
    /** {@code np} no formato 2026NP000123. */
    Optional<NpCatalogada> np(String ug, String np);

    /** Grava ou substitui a NP (mesma UG e número). */
    void salvar(NpCatalogada np);

    /** As Optantes de um item, sem aba Dedução, de qualquer credor, da NP mais nova para a mais antiga. */
    List<NpCatalogada> optantesDeUmItem(String ug);

    /**
     * As Não Optantes de um item, com aba Dedução e Deduções maiores que zero, de qualquer credor, da NP mais nova para
     * a mais antiga. Padrão sobre {@link #todas()}: basta o banco implementar {@code todas()} (um override pode ser mais
     * rápido, sem mudar o resultado).
     */
    default List<NpCatalogada> naoOptantesDeUmItem(String ug) {
        return todas().stream()
                .filter(np -> np.ug().equals(ug) && np.classificacao() == ClassificacaoNp.NAO_OPTANTE && np.itens() == 1
                        && np.temAbaDeducao() && deducaoPositiva(np.deducoes()))
                .sorted(Comparator.comparing(NpCatalogada::np).reversed())
                .toList();
    }

    private static boolean deducaoPositiva(String deducoes) {
        return Dinheiro.tentar(deducoes)
                .map(valor -> valor.signum() > 0).orElse(false);
    }

    /** Quantas NPs da UG estão no catálogo. */
    int quantas(String ug);

    /** Todo o catálogo, de todas as UGs, por UG e da NP mais nova para a mais antiga (para a tabela da tela). */
    List<NpCatalogada> todas();

    /** Sem banco: não lembra de nada e não guarda nada (a busca funciona como sem catálogo). */
    static NpCatalogoRepository semBanco() {
        return new NpCatalogoRepository() {
            @Override public Optional<NpCatalogada> np(String ug, String np) {
                return Optional.empty();
            }

            @Override public void salvar(NpCatalogada np) {
                // sem banco, nada a guardar
            }

            @Override public List<NpCatalogada> optantesDeUmItem(String ug) {
                return List.of();
            }

            @Override public int quantas(String ug) {
                return 0;
            }

            @Override public List<NpCatalogada> todas() {
                return List.of();
            }
        };
    }

    /** Em memória, para os testes. */
    static NpCatalogoRepository emMemoria() {
        return new NpCatalogoRepository() {
            private final Map<String, NpCatalogada> nps = new LinkedHashMap<>();

            @Override public synchronized Optional<NpCatalogada> np(String ug, String np) {
                return Optional.ofNullable(nps.get(ug + "|" + np));
            }

            @Override public synchronized void salvar(NpCatalogada np) {
                nps.put(np.ug() + "|" + np.np(), np);
            }

            @Override public synchronized List<NpCatalogada> optantesDeUmItem(String ug) {
                List<NpCatalogada> lista = new ArrayList<>();
                for (NpCatalogada np : nps.values()) {
                    if (np.ug().equals(ug) && np.classificacao() == ClassificacaoNp.OPTANTE && np.itens() == 1
                            && !np.temAbaDeducao()) {
                        lista.add(np);
                    }
                }
                lista.sort(Comparator.comparing(NpCatalogada::np).reversed());
                return List.copyOf(lista);
            }

            @Override public synchronized int quantas(String ug) {
                return (int) nps.values().stream().filter(np -> np.ug().equals(ug)).count();
            }

            @Override public synchronized List<NpCatalogada> todas() {
                return nps.values().stream().sorted(Comparator.comparing(NpCatalogada::ug)
                        .thenComparing(Comparator.comparing(NpCatalogada::np).reversed())).toList();
            }
        };
    }
}
