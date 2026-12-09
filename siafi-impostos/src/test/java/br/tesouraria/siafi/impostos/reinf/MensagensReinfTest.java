package br.tesouraria.siafi.impostos.reinf;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MensagensReinfTest {
    @Test
    void dataForaDoPeriodoGanhaExplicacaoEMantemOTextoOriginal() {
        String original = "Atenção: A data informada em \"Data do fato gerador\" deve estar compreendida no período de "
                + "apuração ao qual se refere o evento.";
        String r = MensagensReinf.comExplicacao("EFD-Reinf (incluir pagamento): " + original);
        assertTrue(r.startsWith("O Reinf recusou a data"), r);
        assertTrue(r.contains("Confira o período digitado"));
        assertTrue(r.contains(original), "a mensagem original continua no fim");
    }

    @Test
    void escrituracaoFechadaExplicaAReaberturaR4099() {
        String original = "Atenção: Esta operação não pode ser realizada, pois a escrituração já foi fechada para este "
                + "período de apuração. Caso deseje incluir um novo evento, deve ser feita a reabertura do período de apuração.";
        String r = MensagensReinf.comExplicacao(original);
        assertTrue(r.startsWith("O período de apuração já foi fechado"), r);
        assertTrue(r.contains("R-4099") && r.contains(original));
    }

    @Test
    void mensagemDesconhecidaOuNulaVoltaComoVeio() {
        assertEquals("Qualquer outra coisa", MensagensReinf.comExplicacao("Qualquer outra coisa"));
        assertNull(MensagensReinf.comExplicacao(null));
    }
}
