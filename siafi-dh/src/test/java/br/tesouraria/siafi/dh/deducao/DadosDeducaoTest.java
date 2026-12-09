package br.tesouraria.siafi.dh.deducao;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DadosDeducaoTest {

    @Test
    void percentualAceitaFormasDigitadasECanonizaParaVirgula() {
        assertEquals("2,2", new DadosDeducao("2,2", "6147", "17001").percentual());
        assertEquals("2,2", new DadosDeducao("2.2", "6147", "17001").percentual());
        assertEquals("2,2", new DadosDeducao("2,20", "6147", "17001").percentual());
        assertEquals("2,2", new DadosDeducao("2,2%", "6147", "17001").percentual());
    }

    @Test
    void percentualForaDaListaLanca() {
        assertThrows(IllegalArgumentException.class, () -> new DadosDeducao("3,0", "6147", "17001"));
    }

    @Test
    void codigoTemExatamenteQuatroDigitos() {
        assertThrows(IllegalArgumentException.class, () -> new DadosDeducao("2,2", "614", "17001"));
        assertThrows(IllegalArgumentException.class, () -> new DadosDeducao("2,2", "61470", "17001"));
    }

    @Test
    void naturezaTemExatamenteCincoDigitos() {
        assertThrows(IllegalArgumentException.class, () -> new DadosDeducao("2,2", "6147", "1700"));
        assertThrows(IllegalArgumentException.class, () -> new DadosDeducao("2,2", "6147", "170011"));
    }

    @Test
    void combinacaoValidaNaoLanca() {
        assertDoesNotThrow(() -> new DadosDeducao("2,2", "6147", "17001"));
    }

    @Test
    void codigoENaturezaPodemFicarVaziosEViramOsDaOrigem() {
        DadosDeducao vazios = new DadosDeducao("2,2", "", "");
        assertEquals(true, vazios.codigoDaOrigem());
        assertEquals(true, vazios.naturezaDaOrigem());
        assertEquals(true, vazios.usaDadosDaOrigem());
        DadosDeducao nulos = new DadosDeducao("2,2", null, "  ");
        assertEquals("", nulos.codigo());
        assertEquals("", nulos.natureza());
        DadosDeducao soCodigo = new DadosDeducao("2,2", "6147", "");
        assertEquals(false, soCodigo.codigoDaOrigem());
        assertEquals(true, soCodigo.naturezaDaOrigem());
        assertEquals(false, new DadosDeducao("2,2", "6147", "17001").usaDadosDaOrigem());
    }
}
