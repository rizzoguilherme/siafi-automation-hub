package br.tesouraria.siafi.dh;

import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.dh.deducao.DadosDeducao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PedidoDhTest {
    private static NotaFiscal nf(String numero, String valor) {
        return new NotaFiscal(numero, LocalDate.of(2026, 10, 1), new BigDecimal(valor));
    }

    private static PedidoDh pedido(String cnpj, String apelido, List<NotaFiscal> nfs) {
        return new PedidoDh(new NumeroNE(2026, 333), "2026NP000555", cnpj, apelido, "DESCRICAO", "01",
                nfs, LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 6));
    }

    @Test
    void nfEmitidaDepoisDoAtesteEhRecusadaAntesDoSiafi() {
        NotaFiscal tardia = new NotaFiscal("50", LocalDate.of(2026, 10, 7), new BigDecimal("1.11"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> pedido("11222333000181", "DINO", List.of(tardia)));
        assertTrue(e.getMessage().contains("ER0289") && e.getMessage().contains("07/10/2026"), e.getMessage());
        // Emissão no mesmo dia do ateste é aceita.
        pedido("11222333000181", "DINO", List.of(new NotaFiscal("50", LocalDate.of(2026, 10, 6), new BigDecimal("1.11"))));
    }

    private static PedidoDh dividido(List<LinhaPco> linhas) {
        return new PedidoDh(new NumeroNE(2026, 333), "2026NP000555", "11222333000181", "DINO", "DESCRICAO", "26",
                List.of(nf("5070", "92.00")), LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 6), null, linhas);
    }

    private static LinhaPco linha(int numero, String sub, String valor) {
        return new LinhaPco(new NumeroNE(2026, numero), sub, new BigDecimal(valor));
    }

    @Test
    void semDivisaoTemUmaLinhaComATotalDasNfs() {
        PedidoDh p = pedido("11222333000181", "DINO", List.of(nf("5070", "92.00")));
        assertEquals(1, p.linhas().size());
        assertEquals(new BigDecimal("92.00"), p.linhas().get(0).valor());
        assertFalse(p.dividido());
    }

    @Test
    void divisaoPrecisaSomarAsNfsESerDeSubelementosDiferentes() {
        PedidoDh ok = dividido(List.of(linha(333, "26", "60.00"), linha(333, "42", "32.00")));
        assertTrue(ok.dividido());
        assertEquals(1, ok.nes().size());
        assertThrows(IllegalArgumentException.class, () -> dividido(List.of(linha(333, "26", "60.00"), linha(333, "42", "31.00"))));
        assertThrows(IllegalArgumentException.class, () -> dividido(List.of(linha(333, "26", "60.00"), linha(333, "26", "32.00"))));
        assertThrows(IllegalArgumentException.class, () -> dividido(List.of(linha(334, "26", "92.00"))));
    }

    @Test
    void observacaoListaAsNesDaDivisaoSeparadasPorEspaco() {
        PedidoDh p = dividido(List.of(linha(333, "26", "60.00"), linha(334, "07", "32.00")));
        assertTrue(p.observacao().contains(" // 2026NE000333 2026NE000334 // NF: 5070 // "), p.observacao());
    }

    @Test
    void somaOsValoresDasNfs() {
        PedidoDh p = pedido("11222333000181", "DINO", List.of(nf("5070", "1500.00"), nf("5071", "1575.40")));
        assertEquals(new BigDecimal("3075.40"), p.total());
    }

    @Test
    void montaObservacaoENumeroDocOrigem() {
        NotaFiscal a = nf("5070", "10.00");
        PedidoDh p = pedido("11222333000181", "DINO", List.of(a));
        assertEquals("DESCRICAO // 2026NE000333 // NF: 5070 // OPTANTE", p.observacao());
        assertEquals("NF.5070.DINO", p.numeroDocOrigem(a, 30));
    }

    @Test
    void apelidoPrecisaCaberNoNumeroDocOrigem() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> pedido("11222333000181", "DINO-TRANSP", List.of(nf("5070", "1.00"))));
        assertTrue(e.getMessage().contains("9") && e.getMessage().contains("17"), e.getMessage());
        assertFalse(e.getMessage().contains("DINO"), e.getMessage());
        pedido("11222333000181", "ACME", List.of(nf("5070", "1.00")));
        pedido("11222333000181", "ABCDEFGHI", List.of(nf("5070", "1.00")));
        assertThrows(IllegalArgumentException.class,
                () -> pedido("11222333000181", "ABCDEFGHIJ", List.of(nf("5070", "1.00"))));
    }

    @Test
    void recusaDadosInvalidos() {
        assertThrows(IllegalArgumentException.class, () -> pedido("11222333000181", "ACME", List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> pedido("11222333000181", "ACME", List.of(nf("5070", "1.00"), nf("5070", "2.00"))));
        assertThrows(IllegalArgumentException.class, () -> nf("5070", "0.00"));
        assertThrows(IllegalArgumentException.class, () -> pedido("1122233300018", "ACME", List.of(nf("5070", "1.00"))));
        assertThrows(IllegalArgumentException.class, () -> nf("50A", "1.00"));
        assertThrows(IllegalArgumentException.class,
                () -> pedido("11222333000181", "DINO TRANSP", List.of(nf("5070", "1.00"))));
        assertThrows(IllegalArgumentException.class,
                () -> pedido("11222333000181", "-DINO", List.of(nf("5070", "1.00"))));
    }

    private static PedidoDh naoOptante(List<NotaFiscal> nfs, DadosDeducao deducao) {
        return new PedidoDh(new NumeroNE(2026, 333), "2026NP000555", "11222333000181", "DINO", "DESCRICAO", "01",
                nfs, LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 6), deducao);
    }

    @Test
    void optanteContinuaIgual() {
        PedidoDh p = pedido("11222333000181", "DINO", List.of(nf("4730", "240.00")));
        assertFalse(p.naoOptante());
        assertEquals("DESCRICAO // 2026NE000333 // NF: 4730 // OPTANTE", p.observacao());
    }

    @Test
    void naoOptanteTemFechoELiquido() {
        PedidoDh p = naoOptante(List.of(nf("4730", "240.00")), new DadosDeducao("2,2", "6147", "17001"));
        assertTrue(p.naoOptante());
        assertTrue(p.observacao().endsWith("// NÃO OPTANTE"), p.observacao());
        assertEquals(new BigDecimal("5.28"), p.valorDaReceita());
        assertEquals(new BigDecimal("234.72"), p.liquido());
    }

    @Test
    void valorDaReceitaSomaAsNfsEUsaABaseBruta() {
        PedidoDh p = naoOptante(List.of(nf("4730", "1000.00"), nf("4731", "500.00")),
                new DadosDeducao("9,45", "6147", "17001"));
        // Base = 1500,00: IR 72,00 + CSLL 15,00 + COFINS 45,00 + PIS/PASEP 9,75 = 141,75.
        assertEquals(new BigDecimal("141.75"), p.valorDaReceita());
        assertEquals(new BigDecimal("1358.25"), p.liquido());
    }

    @Test
    void optanteNaoTemReceitaNemLiquido() {
        PedidoDh p = pedido("11222333000181", "DINO", List.of(nf("4730", "240.00")));
        assertThrows(IllegalStateException.class, p::valorDaReceita);
        assertThrows(IllegalStateException.class, p::liquido);
    }

    @Test
    void pedidoComDeducaoNulaEhOptante() {
        PedidoDh p = naoOptante(List.of(nf("4730", "240.00")), null);
        assertFalse(p.naoOptante());
        assertEquals("DESCRICAO // 2026NE000333 // NF: 4730 // OPTANTE", p.observacao());
    }
}
