package br.tesouraria.siafi.impostos.reinf;

import br.tesouraria.siafi.core.texto.Texto;

/**
 * Traduz para o usuário não técnico as mensagens do Reinf que mais aparecem num teste. A mensagem original continua
 * no fim do texto; mensagem desconhecida volta como veio.
 */
public final class MensagensReinf {
    private MensagensReinf() {}

    public static String comExplicacao(String texto) {
        if (texto == null) return null;
        String n = Texto.normalizar(texto);
        String explicacao = null;
        if (n.contains("DATA DO FATO GERADOR") && n.contains("PERIODO DE APURACAO")) {
            explicacao = "O Reinf recusou a data: a \"Data do fato gerador\" precisa estar dentro do período de apuração. "
                    + "Confira o período digitado (MM/AAAA) e a data de emissão das NPs.";
        } else if (n.contains("ESCRITURACAO") && n.contains("FECHADA")) {
            explicacao = "O período de apuração já foi fechado no Reinf. Para incluir eventos é preciso reabrir o período "
                    + "(R-4099), o que é feito por você no próprio Reinf.";
        }
        return explicacao == null ? texto : explicacao + " (Mensagem do Reinf: " + texto + ")";
    }
}
