package br.tesouraria.siafi.dh.regras;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.texto.Dinheiro;
import br.tesouraria.siafi.core.texto.Texto;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.core.telas.DetalheDh;
import br.tesouraria.siafi.core.telas.LinhaDh;

public final class OrigemRule {
    private static final Pattern DOCUMENTO_NP = Pattern.compile("^\\d{4}NP(\\d+)$");

    private OrigemRule() {}

    /** Aceita só se todas as condições do CLAUDE.md valerem. Lista todos os motivos de recusa, não só o primeiro. */
    public static Avaliacao avaliar(LinhaDh linha, DetalheDh detalhe) {
        List<String> motivos = new ArrayList<>();

        // O detalhe aberto precisa ser a DH da linha avaliada: Estado e Deduções vêm da lista, o resto do detalhe.
        Matcher np = DOCUMENTO_NP.matcher(Texto.normalizar(linha.documentoHabil()));
        if (!np.matches()) {
            motivos.add("A DH " + linha.documentoHabil() + " não é uma NP; só NP serve de origem.");
        }
        if (!np.matches() || !mesmoNumero(np.group(1), detalhe.numero())) {
            motivos.add("O detalhe aberto (DH " + detalhe.numero() + ") não é a DH da lista ("
                    + linha.documentoHabil() + ").");
        }

        verificarLista(linha, motivos);

        if (detalhe.temAbaDeducao()) {
            motivos.add("O detalhe da DH tem a aba Dedução.");
        }

        if (ClassificacaoNp.diz(detalhe.observacao(), "NAO OPTANTE")) {
            motivos.add("A Observação diz NÃO OPTANTE.");
        } else if (!ClassificacaoNp.temMarcaOptante(detalhe.observacao())) {
            motivos.add("A Observação não traz \"OPTANTE\".");
        }

        return new Avaliacao(motivos.isEmpty(), List.copyOf(motivos));
    }

    /** Só o que a lista do CONDH já diz (Estado, Deduções, Encargos), sem abrir o detalhe da DH. */
    public static Avaliacao avaliarLista(LinhaDh linha) {
        List<String> motivos = new ArrayList<>();
        verificarLista(linha, motivos);
        return new Avaliacao(motivos.isEmpty(), List.copyOf(motivos));
    }

    private static void verificarLista(LinhaDh linha, List<String> motivos) {
        if (!"REALIZADO".equals(Texto.normalizar(linha.estado()))) {
            motivos.add("O estado da DH é \"" + linha.estado() + "\"; precisa ser Realizado.");
        }

        Optional<BigDecimal> deducoes = Dinheiro.tentar(linha.deducoes());
        if (deducoes.isEmpty()) {
            motivos.add("Não consegui ler as Deduções da lista (\"" + linha.deducoes() + "\").");
        } else if (deducoes.get().signum() != 0) {
            motivos.add("A DH tem Deduções de " + linha.deducoes() + "; precisam ser 0,00.");
        }

        Optional<BigDecimal> encargos = Dinheiro.tentar(linha.encargos());
        if (encargos.isEmpty()) {
            motivos.add("Não consegui ler os Encargos da lista (\"" + linha.encargos() + "\").");
        } else if (encargos.get().signum() != 0) {
            motivos.add("A DH tem Encargos de " + linha.encargos() + "; precisam ser 0,00.");
        }
    }

    private static boolean mesmoNumero(String daLista, String doDetalhe) {
        try {
            return Long.parseLong(daLista) == Long.parseLong(doDetalhe == null ? "" : doDetalhe.strip());
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
