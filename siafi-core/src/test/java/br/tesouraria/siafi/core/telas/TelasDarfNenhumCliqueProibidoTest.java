package br.tesouraria.siafi.core.telas;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Espelha os testes "nenhum clique proibido" do laboratório Python (test_incdh, test_pso, test_predoc_darf): nem o
 * código das telas da NP de recolhimento da DARF nem os seus seletores podem citar um controle que é do usuário
 * (Descartar, Verificar Consistência, Registrar, Salvar Rascunho, trocar o tipo de DARF, excluir ou retornar do Pré-Doc).
 * Só código e seletores contam: comentários e documentação, que explicam o que é proibido, são ignorados.
 */
class TelasDarfNenhumCliqueProibidoTest {
    private static final List<String> ARQUIVOS = List.of(
            "siafi-core/src/main/java/br/tesouraria/siafi/core/telas/IncdhPage.java",
            "siafi-core/src/main/java/br/tesouraria/siafi/core/telas/PrincipalSemOrcamentoPage.java",
            "siafi-core/src/main/java/br/tesouraria/siafi/core/telas/PredocDarfPage.java",
            "siafi-core/src/main/java/br/tesouraria/siafi/core/telas/AcoesDeTela.java",
            "siafi-core/src/main/resources/br/tesouraria/siafi/seletores/incdh_darf.properties",
            "siafi-core/src/main/resources/br/tesouraria/siafi/seletores/pso.properties",
            "siafi-core/src/main/resources/br/tesouraria/siafi/seletores/predoc_darf.properties");

    private static final List<String> PROIBIDOS = List.of(
            "painel_cancelar", "btnConfirmarTrocaTipoDARF", "btnExcluirPredoc", "btnRetornarPredoc",
            "btnVerificarConsistencia", "btnRegistrar", "btnCancelar", "SalvarRascunho", "Salvar Rascunho");

    /** O arquivo sem linhas de comentário (// , /* , * , #). */
    private static String codigo(String arquivo) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (String linha : Files.readAllLines(Path.of(arquivo))) {
            String l = linha.strip();
            if (l.startsWith("//") || l.startsWith("/*") || l.startsWith("*") || l.startsWith("#")) {
                continue;
            }
            sb.append(linha).append('\n');
        }
        return sb.toString();
    }

    @Test
    void nenhumControleDoUsuarioNoCodigoNemNosSeletores() throws IOException {
        for (String arquivo : ARQUIVOS) {
            String texto = codigo(arquivo).toLowerCase(Locale.ROOT);
            for (String proibido : PROIBIDOS) {
                assertFalse(texto.contains(proibido.toLowerCase(Locale.ROOT)), arquivo + " cita " + proibido);
            }
        }
    }

    @Test
    void oVarredorEnxergaOQueEleDeveriaProibir() throws IOException {
        // Garante que o teste acima não passa por não ter lido nada.
        for (String arquivo : ARQUIVOS) {
            assertTrue(codigo(arquivo).length() > 200, arquivo);
        }
        Path tmp = Files.createTempFile("proibido", ".properties");
        Files.writeString(tmp, "# comentário com btnRegistrar\nx.chave=[id='form:btnRegistrar']\n");
        assertTrue(codigo(tmp.toString()).contains("btnRegistrar"));
    }
}
