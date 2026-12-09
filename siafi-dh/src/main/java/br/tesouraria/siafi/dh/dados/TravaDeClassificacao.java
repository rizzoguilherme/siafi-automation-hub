package br.tesouraria.siafi.dh.dados;

import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.DhLancada;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository.Situacao;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Trava contra marcar errado Optante ou Não Optante. A ferramenta não sabe se uma NF tem retenção; o que ela sabe é o
 * histórico do CNPJ nos dados locais (o catálogo de NPs lidas no CONDH e as DHs lançadas que o usuário registrou). Se o
 * histórico contradiz a caixa, devolve o texto do aviso que o usuário precisa confirmar antes de o Conferir abrir o
 * SIAFI. Só informação local: nunca bloqueia sozinha e, sem histórico do CNPJ, não diz nada.
 */
public final class TravaDeClassificacao {
    private TravaDeClassificacao() {}

    private record Registro(String np, ClassificacaoNp classificacao, String ne) {}

    /**
     * @param marcadaNaoOptante a caixa Não Optante do pedido
     * @param ug a UG logada; vazia não filtra por UG
     * @param ne a NE do pedido, formatada (2026NE000333)
     * @param cnpj os 14 dígitos do pedido
     */
    public static Optional<String> avaliar(boolean marcadaNaoOptante, List<DhLancada> lancadas, List<NpCatalogada> catalogo,
                                           String ug, String ne, String cnpj) {
        Map<String, Registro> historico = new LinkedHashMap<>();
        // O catálogo vem do próprio SIAFI: vale mais que o que a ferramenta marcou ao lançar.
        for (NpCatalogada np : catalogo) {
            if (daUg(ug, np.ug()) && soDigitos(np.credor()).equals(cnpj) && conhecida(np.classificacao())) {
                historico.put(np.np(), new Registro(np.np(), np.classificacao(), np.ne()));
            }
        }
        for (DhLancada dh : lancadas) {
            if (dh.situacao() == Situacao.REGISTRADA && dh.np() != null && dh.cnpj().equals(cnpj) && daUg(ug, dh.ug())
                    && conhecida(dh.classificacao())) {
                historico.putIfAbsent(dh.np(), new Registro(dh.np(), dh.classificacao(), dh.ne()));
            }
        }
        if (historico.isEmpty()) {
            return Optional.empty();
        }
        List<Registro> naoOptantes = new ArrayList<>();
        for (Registro r : historico.values()) {
            if (r.classificacao() == ClassificacaoNp.NAO_OPTANTE) {
                naoOptantes.add(r);
            }
        }
        if (!marcadaNaoOptante && !naoOptantes.isEmpty()) {
            Registro ultima = naoOptantes.stream().max(Comparator.comparing(Registro::np)).orElseThrow();
            boolean mesmaNe = naoOptantes.stream().anyMatch(r -> ne.equals(r.ne()));
            return Optional.of("Você marcou OPTANTE (sem dedução), mas este CNPJ tem " + naoOptantes.size() + " NP"
                    + (naoOptantes.size() == 1 ? "" : "s") + " NÃO OPTANTE nos dados locais (a última, " + ultima.np() + ")."
                    + (mesmaNe ? " A própria " + ne + " já tem uma NP Não Optante." : "")
                    + "\n\nSe esta nota fiscal tem retenção de IR e contribuições, a DH tem que ser Não Optante. "
                    + "Confirma que esta NF NÃO tem retenção?");
        }
        if (marcadaNaoOptante && naoOptantes.isEmpty()) {
            Registro ultima = historico.values().stream().max(Comparator.comparing(Registro::np)).orElseThrow();
            return Optional.of("Você marcou NÃO OPTANTE (com dedução), mas as " + historico.size() + " NP"
                    + (historico.size() == 1 ? "" : "s") + " deste CNPJ nos dados locais são todas OPTANTE (a última, "
                    + ultima.np() + ").\n\nConfirma que esta NF tem retenção de IR e contribuições?");
        }
        return Optional.empty();
    }

    private static boolean conhecida(ClassificacaoNp c) {
        return c == ClassificacaoNp.OPTANTE || c == ClassificacaoNp.NAO_OPTANTE;
    }

    private static boolean daUg(String ug, String daDh) {
        return ug == null || ug.isBlank() || daDh == null || daDh.isBlank() || daDh.equals(ug);
    }

    private static String soDigitos(String texto) {
        return texto == null ? "" : texto.replaceAll("\\D", "");
    }
}
