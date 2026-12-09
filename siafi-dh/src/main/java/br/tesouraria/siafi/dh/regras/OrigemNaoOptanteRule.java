package br.tesouraria.siafi.dh.regras;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.texto.Dinheiro;
import br.tesouraria.siafi.core.texto.Texto;
import br.tesouraria.siafi.core.telas.DetalheDh;
import br.tesouraria.siafi.core.telas.LinhaDh;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;

/**
 * A origem Não Optante: NP realizada, com Deduções maiores que zero, Encargos zero, aba Dedução no detalhe e a
 * Observação terminando em "// NÃO OPTANTE". É a irmã da {@link OrigemRule} (que não muda): aqui nada da Optante é
 * reaproveitado por chamada, só o formato das mensagens.
 */
public final class OrigemNaoOptanteRule {
    private static final Pattern DOCUMENTO_NP = Pattern.compile("^\\d{4}NP(\\d+)$");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private OrigemNaoOptanteRule() {}

    /** Aceita só se todas as condições valerem. Lista todos os motivos de recusa, não só o primeiro. */
    public static Avaliacao avaliar(LinhaDh linha, DetalheDh detalhe) {
        List<String> motivos = new ArrayList<>();

        Matcher np = DOCUMENTO_NP.matcher(Texto.normalizar(linha.documentoHabil()));
        if (!np.matches()) {
            motivos.add("A DH " + linha.documentoHabil() + " não é uma NP; só NP serve de origem.");
        }
        if (!np.matches() || !mesmoNumero(np.group(1), detalhe.numero())) {
            motivos.add("O detalhe aberto (DH " + detalhe.numero() + ") não é a DH da lista ("
                    + linha.documentoHabil() + ").");
        }

        verificarLista(linha, motivos);

        if (!detalhe.temAbaDeducao()) {
            motivos.add("O detalhe da DH não tem a aba Dedução.");
        }

        if (!observacaoTermina(detalhe.observacao())) {
            motivos.add("A Observação não traz \"NÃO OPTANTE\".");
        }

        return new Avaliacao(motivos.isEmpty(), List.copyOf(motivos));
    }

    /** Só o que a lista do CONDH já diz (Estado, Deduções, Encargos), sem abrir o detalhe da DH. */
    public static Avaliacao avaliarLista(LinhaDh linha) {
        List<String> motivos = new ArrayList<>();
        verificarLista(linha, motivos);
        return new Avaliacao(motivos.isEmpty(), List.copyOf(motivos));
    }

    /**
     * Os motivos de recusa que o catálogo já sabe (marca, aba Dedução, Deduções, itens), sem abrir o detalhe. A marca
     * é a da {@link ClassificacaoNp}; o texto da Observação é conferido de novo no SIAFI antes de oferecer.
     */
    public static List<String> motivosDoCatalogo(NpCatalogada np) {
        List<String> motivos = new ArrayList<>();
        if (np.classificacao() != ClassificacaoNp.NAO_OPTANTE) {
            motivos.add("A Observação não traz \"NÃO OPTANTE\".");
        }
        if (!np.temAbaDeducao()) {
            motivos.add("O detalhe da DH não tem a aba Dedução.");
        }
        Optional<BigDecimal> deducoes = Dinheiro.tentar(np.deducoes());
        if (deducoes.isEmpty()) {
            motivos.add("Não consegui ler as Deduções da lista (\"" + np.deducoes() + "\").");
        } else if (deducoes.get().signum() <= 0) {
            motivos.add("A DH tem Deduções de " + np.deducoes() + "; precisam ser maiores que 0,00.");
        }
        MotivosDeOrigem.motivoDeItens(np.itens()).ifPresent(motivos::add);
        if (!motivos.isEmpty()) {
            motivos.add("(Catálogo de NPs, lida em " + DATA.format(np.lidaEm()) + ".)");
        }
        return List.copyOf(motivos);
    }

    /** A Observação, normalizada, traz "// NAO OPTANTE" em qualquer ponto do texto. */
    static boolean observacaoTermina(String observacao) {
        return ClassificacaoNp.temMarcaNaoOptante(observacao) && !ClassificacaoNp.temMarcaOptante(observacao);
    }

    private static void verificarLista(LinhaDh linha, List<String> motivos) {
        if (!"REALIZADO".equals(Texto.normalizar(linha.estado()))) {
            motivos.add("O estado da DH é \"" + linha.estado() + "\"; precisa ser Realizado.");
        }

        Optional<BigDecimal> deducoes = Dinheiro.tentar(linha.deducoes());
        if (deducoes.isEmpty()) {
            motivos.add("Não consegui ler as Deduções da lista (\"" + linha.deducoes() + "\").");
        } else if (deducoes.get().signum() <= 0) {
            motivos.add("A DH tem Deduções de " + linha.deducoes() + "; precisam ser maiores que 0,00.");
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
