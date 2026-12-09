package br.tesouraria.siafi.dh.fluxo;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.regras.TipoDespesa;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class ResumoTest {
    private static Resumo resumo(List<String> avisos) {
        PedidoDh pedido = new PedidoDh(new NumeroNE(2026, 333), "2026NP000555", "11222333000181", "ACME", "DESCRICAO",
                "01", List.of(new NotaFiscal("5070", LocalDate.of(2026, 10, 1), new BigDecimal("100.00"))),
                LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 6));
        return new Resumo(pedido, TipoDespesa.SERVICO, false, false, avisos,
                new Resumo.Leitura(new BigDecimal("500.00"), "11222333000181", "ACME LTDA"));
    }

    @Test
    void comAvisosAcrescentaDepoisDosQueJaExistiamSemMudarOResto() {
        Resumo original = resumo(List.of("primeiro"));
        Resumo novo = original.comAvisos(List.of("segundo", "terceiro"));
        assertEquals(List.of("primeiro", "segundo", "terceiro"), novo.avisos());
        assertEquals(original.pedido(), novo.pedido());
        assertEquals(original.leitura(), novo.leitura());
        assertEquals(original.tipo(), novo.tipo());
        assertEquals(List.of("primeiro"), original.avisos(), "o original não muda");
    }

    @Test
    void comAvisosVazioDevolveOMesmoResumo() {
        Resumo original = resumo(List.of("primeiro"));
        assertSame(original, original.comAvisos(List.of()));
    }
}
