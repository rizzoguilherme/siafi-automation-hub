package br.tesouraria.siafi.dh.regras;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.core.texto.Texto;
import br.tesouraria.siafi.core.telas.ItemEmpenho;
import br.tesouraria.siafi.core.telas.PrincipalOrcamento;

public final class SubelementoRule {
    private static final Pattern CODIGO = Pattern.compile("^Subelemento\\s+(\\d+)\\b");

    private SubelementoRule() {}

    /** "Subelemento 37 - SOBRESSALENTES DE ARMAMENTO" vira "37". */
    public static Optional<String> codigoDoTitulo(String titulo) {
        if (titulo == null) {
            return Optional.empty();
        }
        Matcher m = CODIGO.matcher(titulo.strip());
        return m.find() ? Optional.of(m.group(1)) : Optional.empty();
    }

    /** A DH de origem precisa ter um único item da NE, com o mesmo subelemento da NE (v1). */
    public static Avaliacao conferir(NumeroNE ne, String subelementoDaNe, PrincipalOrcamento principal) {
        List<String> motivos = new ArrayList<>();
        if (subelementoDaNe == null || subelementoDaNe.isBlank()) {
            motivos.add("Não consegui identificar o subelemento da NE.");
            return new Avaliacao(false, List.copyOf(motivos));
        }
        List<ItemEmpenho> daNe = principal.itens().stream()
                .filter(item -> ne.formatado().equals(Texto.normalizar(item.empenho())))
                .toList();
        if (daNe.isEmpty()) {
            motivos.add("A DH não tem item da " + ne.formatado() + " na aba Principal Com Orçamento.");
        } else if (daNe.size() > 1) {
            motivos.add("A DH tem " + daNe.size() + " itens da " + ne.formatado() + "; a v1 só aceita um.");
        } else if (!semZerosAEsquerda(daNe.get(0).subelemento()).equals(semZerosAEsquerda(subelementoDaNe))) {
            motivos.add("O subelemento da origem (" + daNe.get(0).subelemento().strip()
                    + ") é diferente do da NE (" + subelementoDaNe.strip() + ").");
        }
        return new Avaliacao(motivos.isEmpty(), List.copyOf(motivos));
    }

    private static String semZerosAEsquerda(String codigo) {
        return codigo == null ? "" : codigo.strip().replaceFirst("^0+(?=\\d)", "");
    }
}
