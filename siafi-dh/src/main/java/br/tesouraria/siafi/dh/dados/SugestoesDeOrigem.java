package br.tesouraria.siafi.dh.dados;

import br.tesouraria.siafi.core.texto.Dinheiro;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.DhLancada;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.Situacao;
import br.tesouraria.siafi.dh.regras.TipoDespesa;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * As NPs já feitas do mesmo CNPJ que o botão "Usar" oferece: as DHs que a ferramenta preencheu e o usuário registrou, e as
 * NPs que a varredura do CONDH guardou no catálogo. Só informação: o Conferir valida a origem escolhida como sempre.
 */
public final class SugestoesDeOrigem {
    /** Quantas NPs o botão oferece. */
    public static final int MAXIMO = 3;

    private SugestoesDeOrigem() {}

    /**
     * Da mais indicada para a menos: primeiro as da mesma NE, depois as de número maior (mais novas). {@code exigida}
     * presente = só Não Optante; vazio = só Optante (e as DHs antigas, sem classificação). {@code ug} vazia não filtra por UG.
     */
    public static List<OrigemSugerida> montar(List<DhLancada> lancadas, List<NpCatalogada> catalogo, String ug, String ne,
                                              String cnpj, Optional<ClassificacaoNp> exigida, int maximo) {
        boolean naoOptante = exigida.isPresent();
        Map<String, NpCatalogada> doCatalogo = new LinkedHashMap<>();
        for (NpCatalogada np : catalogo) {
            if (daUg(ug, np.ug()) && soDigitos(np.credor()).equals(cnpj) && np.itens() == 1 && serve(np, naoOptante)) {
                doCatalogo.put(np.np(), np);
            }
        }
        Map<String, OrigemSugerida> achadas = new LinkedHashMap<>();
        for (DhLancada dh : lancadas) {
            if (dh.situacao() != Situacao.REGISTRADA || dh.np() == null || !dh.cnpj().equals(cnpj) || !daUg(ug, dh.ug())
                    || !classificacaoServe(dh.classificacao(), naoOptante)) {
                continue;
            }
            NpCatalogada lida = doCatalogo.get(dh.np());
            TipoDespesa tipo = dh.tipo() != null ? dh.tipo()
                    : lida == null ? null : TipoDespesa.daSituacao(lida.situacao()).orElse(null);
            achadas.putIfAbsent(dh.np(), new OrigemSugerida(dh.np(), tipo, OrigemSugerida.Fonte.FEITA_PELA_FERRAMENTA,
                    dh.ne().equals(ne), lida != null, lida == null ? "" : lida.codigoDarf(),
                    lida == null ? "" : lida.naturezaRendimento()));
        }
        for (NpCatalogada np : doCatalogo.values()) {
            achadas.putIfAbsent(np.np(), new OrigemSugerida(np.np(), TipoDespesa.daSituacao(np.situacao()).orElse(null),
                    OrigemSugerida.Fonte.VARRIDA_DO_SIAFI, ne.equals(np.ne()), true, np.codigoDarf(),
                    np.naturezaRendimento()));
        }
        List<OrigemSugerida> todas = new ArrayList<>(achadas.values());
        todas.sort(Comparator.comparing(OrigemSugerida::mesmaNe).reversed()
                .thenComparing(Comparator.comparing(OrigemSugerida::np).reversed()));
        return List.copyOf(todas.subList(0, Math.min(maximo, todas.size())));
    }

    private static boolean serve(NpCatalogada np, boolean naoOptante) {
        if (naoOptante) {
            return np.classificacao() == ClassificacaoNp.NAO_OPTANTE && np.temAbaDeducao()
                    && Dinheiro.tentar(np.deducoes()).map(v -> v.signum() > 0).orElse(false);
        }
        return np.classificacao() == ClassificacaoNp.OPTANTE && !np.temAbaDeducao();
    }

    private static boolean classificacaoServe(ClassificacaoNp classificacao, boolean naoOptante) {
        return naoOptante ? classificacao == ClassificacaoNp.NAO_OPTANTE : classificacao != ClassificacaoNp.NAO_OPTANTE;
    }

    private static boolean daUg(String ug, String daDh) {
        return ug == null || ug.isBlank() || daDh == null || daDh.isBlank() || daDh.equals(ug);
    }

    private static String soDigitos(String texto) {
        return texto == null ? "" : texto.replaceAll("\\D", "");
    }
}
