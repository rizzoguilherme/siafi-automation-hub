package br.tesouraria.siafi.dh.regras;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.core.telas.ItemEmpenho;
import br.tesouraria.siafi.core.telas.PrincipalOrcamento;

class SubelementoRuleTest {
    private static final NumeroNE NE = new NumeroNE(2025, 999);

    private static PrincipalOrcamento principal(ItemEmpenho... itens) {
        return new PrincipalOrcamento("DSP001", "NÃO", List.of(itens));
    }

    private static boolean algumMotivoCita(Avaliacao a, String trecho) {
        return a.motivos().stream().anyMatch(m -> m.contains(trecho));
    }

    @Test
    void leOCodigoDoTituloDoSubelemento() {
        assertEquals(Optional.of("37"), SubelementoRule.codigoDoTitulo("Subelemento 37 - SOBRESSALENTES DE ARMAMENTO"));
        assertEquals(Optional.of("43"), SubelementoRule.codigoDoTitulo("  Subelemento 43 - ENERGIA  "));
        assertTrue(SubelementoRule.codigoDoTitulo("Total do Subelemento: 3.075,40").isEmpty());
        assertTrue(SubelementoRule.codigoDoTitulo("").isEmpty());
        assertTrue(SubelementoRule.codigoDoTitulo(null).isEmpty());
    }

    @Test
    void aceitaQuandoOSubelementoDaOrigemEIgualAoDaNe() {
        Avaliacao a = SubelementoRule.conferir(NE, "43", principal(new ItemEmpenho("2025NE000999", "43", "SIM")));
        assertTrue(a.aceita(), String.valueOf(a.motivos()));
    }

    @Test
    void toleraZerosAEsquerdaECaixaEEspacosNoEmpenho() {
        Avaliacao a = SubelementoRule.conferir(NE, "43", principal(new ItemEmpenho(" 2025ne000999 ", "043", "SIM")));
        assertTrue(a.aceita(), String.valueOf(a.motivos()));
    }

    @Test
    void recusaSubelementoDiferente() {
        Avaliacao a = SubelementoRule.conferir(NE, "37", principal(new ItemEmpenho("2025NE000999", "43", "SIM")));
        assertFalse(a.aceita());
        assertTrue(algumMotivoCita(a, "diferente"), String.valueOf(a.motivos()));
    }

    @Test
    void recusaDhSemItemDaNe() {
        Avaliacao a = SubelementoRule.conferir(NE, "43", principal(new ItemEmpenho("2025NE000111", "43", "SIM")));
        assertFalse(a.aceita());
        assertTrue(algumMotivoCita(a, "não tem item da 2025NE000999"), String.valueOf(a.motivos()));
    }

    @Test
    void recusaDhComMaisDeUmItemDaMesmaNe() {
        Avaliacao a = SubelementoRule.conferir(NE, "43", principal(
                new ItemEmpenho("2025NE000999", "43", "SIM"), new ItemEmpenho("2025NE000999", "44", "SIM")));
        assertFalse(a.aceita());
        assertTrue(algumMotivoCita(a, "2 itens"), String.valueOf(a.motivos()));
    }

    @Test
    void recusaQuandoNaoSeSabeOSubelementoDaNe() {
        for (String vazio : new String[]{"", "  ", null}) {
            Avaliacao a = SubelementoRule.conferir(NE, vazio, principal(new ItemEmpenho("2025NE000999", "43", "SIM")));
            assertFalse(a.aceita());
            assertTrue(algumMotivoCita(a, "Não consegui identificar o subelemento da NE"), String.valueOf(a.motivos()));
        }
    }
}
