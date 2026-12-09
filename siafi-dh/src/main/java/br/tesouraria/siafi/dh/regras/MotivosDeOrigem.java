package br.tesouraria.siafi.dh.regras;

import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Motivos de recusa de origem que as regras e a busca compartilham (sem depender do pacote de preenchimento). */
public final class MotivosDeOrigem {
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private MotivosDeOrigem() {}

    public static Optional<String> motivoDeItens(int itens) {
        if (itens == 1) {
            return Optional.empty();
        }
        if (itens == 0) {
            return Optional.of("Não tem a aba Principal Com Orçamento.");
        }
        return Optional.of("Tem " + itens + " itens no Principal Com Orçamento; a v1 só copia DH de um item.");
    }

    /** Os motivos de recusa que o catálogo já sabe da Optante (Observação, aba Dedução, itens), sem abrir o detalhe. */
    public static List<String> motivosDoCatalogo(NpCatalogada np) {
        List<String> motivos = new ArrayList<>();
        if (np.classificacao() == ClassificacaoNp.NAO_OPTANTE) {
            motivos.add("A Observação diz NÃO OPTANTE.");
        } else if (np.classificacao() == ClassificacaoNp.SEM_MARCA) {
            motivos.add("A Observação não traz \"OPTANTE\".");
        }
        if (np.temAbaDeducao()) {
            motivos.add("O detalhe da DH tem a aba Dedução.");
        }
        motivoDeItens(np.itens()).ifPresent(motivos::add);
        if (!motivos.isEmpty()) {
            motivos.add("(Catálogo de NPs, lida em " + DATA.format(np.lidaEm()) + ".)");
        }
        return motivos;
    }
}
