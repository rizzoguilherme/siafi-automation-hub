package br.tesouraria.siafi.dh;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.texto.NumeroNE;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ObservacaoTest {
    private static NotaFiscal nf(String numero) {
        return new NotaFiscal(numero, LocalDate.of(2026, 10, 1), new BigDecimal("10.00"));
    }

    @Test
    void montaNoPadraoDaSpec() {
        String obs = Observacao.montar("AQUISIÇÃO DE Nº 5  MATERIAL", new NumeroNE(2026, 333),
                List.of(nf("5070"), nf("5071")));
        assertEquals("AQUISIÇÃO DE Nº 5  MATERIAL // 2026NE000333 // NF: 5070 5071 // OPTANTE", obs);
    }

    @Test
    void fechoNaoOptante() {
        List<NotaFiscal> nfs = List.of(nf("5070"), nf("5071"));
        NumeroNE ne = new NumeroNE(2026, 333);
        assertEquals("DESCRICAO // 2026NE000333 // NF: 5070 5071 // NÃO OPTANTE",
                Observacao.montar("DESCRICAO", ne, nfs, true));
        // Sem o flag (ou com false) continua o fecho da Optante, igual à forma de 3 argumentos.
        assertEquals(Observacao.montar("DESCRICAO", ne, nfs), Observacao.montar("DESCRICAO", ne, nfs, false));
        assertEquals("DESCRICAO // 2026NE000333 // NF: 5070 5071 // OPTANTE",
                Observacao.montar("DESCRICAO", ne, nfs, false));
    }

    @Test
    void detectaModeloDaSalc() {
        assertTrue(Observacao.temModeloSalc("SERVIÇO XX/2026"));
        assertFalse(Observacao.temModeloSalc("SERVIÇO"));
    }
}
