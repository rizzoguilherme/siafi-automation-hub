package br.tesouraria.siafi.core.telas;

import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.texto.Texto;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Depois que o usuário clica em Registrar no SIAFI: lê o número da NP só na mensagem que o SIAFI mostra (nunca no resto
 * da página, onde aparece o número da DH de origem do "Copiar de"). Não clica nem navega. Sem número, ou com mais de
 * um número que não seja o da origem, não adivinha: devolve vazio.
 * <p>O pop-up "Resultado do Registrar" traz o número na legenda {@code incdh.registro.legenda}; a mensagem
 * {@code incdh.registro.mensagem} é só o plano B (palpite, sem tela real).
 */
public final class NpRegistradaReader {
    private static final Pattern NP = Pattern.compile("(\\d{4})\\s*NP\\s*0*(\\d{1,6})(?!\\d)");

    private NpRegistradaReader() {}

    /** @param origem o número da DH copiada (2026NP000123), que nunca é a NP registrada */
    public static Optional<String> ler(Navegador navegador, String origem) {
        // O pop-up "Resultado do Registrar" mostra o número numa legenda; é a leitura principal.
        if (navegador.existe("incdh.registro.legenda")) {
            Optional<String> daLegenda = daMensagem(navegador.texto("incdh.registro.legenda"), origem);
            if (daLegenda.isPresent()) {
                return daLegenda;
            }
        }
        int mensagens = navegador.contar("siafi.mensagem");
        StringBuilder texto = new StringBuilder();
        for (int i = 0; i < mensagens; i++) {
            texto.append(navegador.texto("incdh.registro.mensagem", i)).append('\n');
        }
        return daMensagem(texto.toString(), origem);
    }

    /** O número da NP no texto da mensagem, no formato 2026NP000123; vazio se não há exatamente um além da origem. */
    public static Optional<String> daMensagem(String mensagem, String origem) {
        String daOrigem = origem == null ? "" : Texto.normalizar(origem).replace(" ", "");
        Set<String> achados = new LinkedHashSet<>();
        Matcher m = NP.matcher(Texto.normalizar(mensagem == null ? "" : mensagem));
        while (m.find()) {
            String numero = m.group(1) + "NP" + String.format("%06d", Long.parseLong(m.group(2)));
            if (!numero.equals(daOrigem)) {
                achados.add(numero);
            }
        }
        return achados.size() == 1 ? Optional.of(achados.iterator().next()) : Optional.empty();
    }
}
