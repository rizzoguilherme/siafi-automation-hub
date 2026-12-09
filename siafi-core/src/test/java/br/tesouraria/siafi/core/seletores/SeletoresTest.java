package br.tesouraria.siafi.core.seletores;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeletoresTest {
    @Test
    void todosOsSeletoresPadraoTemValor() {
        Seletores s = Seletores.padrao();
        assertFalse(s.chaves().isEmpty());
        for (String chave : s.chaves()) {
            assertFalse(s.get(chave).isBlank(), chave);
        }
    }

    @Test
    void trocaOIndiceDaLinha() {
        // A linha é a posição do <tr> na página: o índice no id das células é absoluto na lista (página 2 não volta a 0).
        assertEquals("[id='formConsultarDH:elementList:tb'] > tr >> nth=3 >> [id$=':tb_estado']",
                Seletores.padrao().get("condh.lista.estado", 3));
    }

    @Test
    void chaveAusenteDaErroClaro() {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> Seletores.padrao().get("nao.existe"));
        assertTrue(e.getMessage().contains("nao.existe"));
    }

    @Test
    void existemTodasAsChavesQueAsTarefasSeguintesUsam() {
        Seletores s = Seletores.padrao();
        List<String> chaves = List.of(
                "menu.comando", "menu.botao_ir", "menu.ug_logada", "siafi.mensagem", "conne.mensagem",
                "conne.frame", "conne.ano", "conne.tipo", "conne.numero", "conne.descricao", "conne.subelementos",
                "conne.subelemento_titulo", "conne.botao_total_subelemento", "conne.valor_a_liquidar",
                "conne.filtro.ano", "conne.filtro.numero", "conne.filtro.botao_pesquisar", "conne.lista.linhas",
                "conne.lista.numero",
                "condh.filtro.localizar_contendo_documento", "condh.filtro.ano", "condh.filtro.tipo",
                "condh.filtro.numero", "condh.filtro.botao_pesquisar",
                "condh.lista.linhas", "condh.lista.ug_emitente", "condh.lista.documento_habil", "condh.lista.credor",
                "condh.lista.documento_origem", "condh.lista.estado", "condh.lista.valor_liquido",
                "condh.lista.deducoes", "condh.lista.encargos", "condh.lista.link_detalhe",
                "condh.detalhe.numero", "condh.detalhe.observacao", "condh.detalhe.aba_deducao",
                "condh.detalhe.aba_principal", "condh.principal.situacao", "condh.principal.tem_contrato",
                "condh.principal.itens", "condh.principal.empenho", "condh.principal.subelemento",
                "condh.principal.liquidado");
        for (String chave : chaves) {
            assertDoesNotThrow(() -> s.get(chave), chave);
        }
    }
}
