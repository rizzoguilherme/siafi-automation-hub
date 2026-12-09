package br.tesouraria.siafi.dh.preenchimento;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import br.tesouraria.siafi.dh.preenchimento.PreenchimentoDhService;

class FavorecidoTest {
    @Test
    void aceitaOCnpjComOuSemPontuacao() {
        assertTrue(PreenchimentoDhService.favorecidoEhDoPedido("11222333000181", "11222333000181"));
        assertTrue(PreenchimentoDhService.favorecidoEhDoPedido("11.222.333/0001-81", "11222333000181"));
        assertTrue(PreenchimentoDhService.favorecidoEhDoPedido(" 11222333000181 ", "11222333000181"));
    }

    @Test
    void recusaOutroCredorOuTextoVazio() {
        assertFalse(PreenchimentoDhService.favorecidoEhDoPedido("99888777000166", "11222333000181"));
        assertFalse(PreenchimentoDhService.favorecidoEhDoPedido("", "11222333000181"));
        assertFalse(PreenchimentoDhService.favorecidoEhDoPedido(null, "11222333000181"));
    }
}
