package br.tesouraria.siafi.core.navegacao;

import br.tesouraria.siafi.dh.DhPermissions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import br.tesouraria.siafi.core.seletores.Seletores;

/**
 * As permissões de escrita do Navegador (clicar e digitar) nunca tocam dados sensíveis nem controles que registram.
 * Fica no pacote do Navegador porque ESCRITA é interna dele.
 */
class PermissionsTest {
    private static final Pattern SENSIVEL = Pattern.compile("banco|agencia|conta|domicilio|senha|pin", Pattern.CASE_INSENSITIVE);
    private static final Pattern ROTULO_PROIBIDO = Pattern.compile("VERIFICAR|SALVAR|REGISTRAR|DESCARTAR");

    /**
     * Contas contábeis (não bancárias) que a etapa 4 corrige por digitação, decisão do usuário em 07/10/2026, com o
     * seletor exato de cada uma: a exceção não vale para nenhum outro id.
     */
    private static final java.util.Map<String, String> CONTAS_CONTABEIS = java.util.Map.of(
            "incdh.principal.conta_estoque",
            "[id='form_manterDocumentoHabil:lista_PCO:0:PCO_item_campoClassificacaoA_input_classificacao_contabil']",
            "incdh.principal.conta_a_pagar",
            "[id='form_manterDocumentoHabil:lista_PCO:0:PCO_item_campoClassificacaoB_input_classificacao_contabil']");
    private static final Pattern BANCARIO = Pattern.compile("banco|agencia|domicilio|senha|pin", Pattern.CASE_INSENSITIVE);

    @Test
    void nenhumaChaveDeEscritaTocaDadosSensiveis() {
        Permissions escrita = DhPermissions.padrao();
        List<String> chaves = new ArrayList<>(escrita.cliquesEscrita().keySet());
        chaves.addAll(escrita.camposEscrita());
        chaves.addAll(escrita.listasEscrita());
        assertFalse(chaves.isEmpty());
        Seletores seletores = Seletores.padrao();
        for (String chave : chaves) {
            String seletor = seletores.get(chave);
            if (CONTAS_CONTABEIS.containsKey(chave)) {
                assertEquals(CONTAS_CONTABEIS.get(chave), seletores.get(chave, 0),
                        "a exceção só vale para o id exato da conta contábil: " + chave);
                assertFalse(BANCARIO.matcher(chave + seletor).find(),
                        "conta contábil com cara de dado bancário: " + chave);
                continue;
            }
            assertFalse(SENSIVEL.matcher(chave).find(), "chave de escrita sensível: " + chave);
            assertFalse(SENSIVEL.matcher(seletor).find(), "seletor de escrita sensível: " + chave + " -> " + seletor);
        }
    }

    @Test
    void nenhumTrechoEsperadoDeRotuloEDeControleQueRegistraOuDescarta() {
        for (var clique : DhPermissions.padrao().cliquesEscrita().entrySet()) {
            assertFalse(ROTULO_PROIBIDO.matcher(clique.getValue()).find(),
                    "trecho esperado proibido em " + clique.getKey() + ": " + clique.getValue());
            for (String proibido : Navegador.ROTULOS_PROIBIDOS) {
                assertFalse(clique.getValue().contains(proibido),
                        "trecho esperado de " + clique.getKey() + " contém rótulo proibido " + proibido);
            }
        }
        // A lista absoluta cobre o que o CLAUDE.md proíbe.
        for (String obrigatorio : List.of("VERIFICAR CONSISTENCIA", "SALVAR RASCUNHO", "REGISTRAR", "DESCARTAR")) {
            assertTrue(Navegador.ROTULOS_PROIBIDOS.contains(obrigatorio), obrigatorio);
        }
    }
}
