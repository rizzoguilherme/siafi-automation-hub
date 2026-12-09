package br.tesouraria.siafi.dh.catalogo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClassificacaoNpTest {
    @Test
    void classificaPelaObservacaoComoARegraDaOrigem() {
        assertEquals(ClassificacaoNp.OPTANTE, ClassificacaoNp.daObservacao("SERVIÇO // 2026NE000333 // NF: 1 // OPTANTE"));
        assertEquals(ClassificacaoNp.OPTANTE, ClassificacaoNp.daObservacao("x // optante."));
        assertEquals(ClassificacaoNp.NAO_OPTANTE, ClassificacaoNp.daObservacao("x // NÃO OPTANTE"));
        assertEquals(ClassificacaoNp.NAO_OPTANTE, ClassificacaoNp.daObservacao("NAO OPTANTE // x // OPTANTE"));
        assertEquals(ClassificacaoNp.SEM_MARCA, ClassificacaoNp.daObservacao("PAGAMENTO DE SERVIÇO"));
        assertEquals(ClassificacaoNp.SEM_MARCA, ClassificacaoNp.daObservacao(null));
    }

    @Test
    void marcaPodeEstarEmQualquerPontoDoTexto() {
        assertEquals(ClassificacaoNp.OPTANTE, ClassificacaoNp.daObservacao("SERVIÇO // OPTANTE // NF: 1 // 2026NE000333"));
        assertEquals(ClassificacaoNp.NAO_OPTANTE, ClassificacaoNp.daObservacao("SERVIÇO // NÃO OPTANTE // NF: 1"));
        assertEquals(ClassificacaoNp.OPTANTE, ClassificacaoNp.daObservacao("SERVIÇO OPTANTE SEM BARRAS"));
        assertEquals(ClassificacaoNp.NAO_OPTANTE, ClassificacaoNp.daObservacao("EMPRESA NÃO-OPTANTE, NF 1"));
    }
}
