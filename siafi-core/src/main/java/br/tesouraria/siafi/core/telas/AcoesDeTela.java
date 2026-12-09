package br.tesouraria.siafi.core.telas;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.OptionalLong;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

/**
 * Pequenas ações comuns às telas do incdh que o núcleo oferece às automações (IncdhPage, PrincipalSemOrcamentoPage,
 * PredocDarfPage): clicar e esperar o A4J, formatar data e valor e ler valores da tela. Sem estado.
 */
final class AcoesDeTela {
    /** Tempo sem requisição antes de considerar que o A4J terminou de redesenhar a tela. */
    static final Duration QUIETO = Duration.ofMillis(600);
    static final Duration LIMITE_AJAX = Duration.ofSeconds(20);
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private AcoesDeTela() {}

    /**
     * Clica e espera o SIAFI terminar de redesenhar a tela; para, com o texto, se ele mostrou mensagem de erro ou aviso
     * (AT0048, ER0287, outras) ou um diálogo. Espelha {@code _clicar_e_esperar} do laboratório Python.
     */
    static void clicarEEsperar(Navegador navegador, String chave) {
        navegador.aguardarRequisicoes(() -> navegador.clicar(chave), QUIETO, LIMITE_AJAX);
        navegador.aguardarCarregamento();
    }

    static String data(LocalDate data) {
        return DATA.format(data);
    }

    /** 1701039 vira "17010,39" (sem ponto de milhar: o campo do SIAFI põe a máscara e a conferência olha só os dígitos). */
    static String reais(long centavos) {
        return (centavos / 100) + "," + String.format("%02d", centavos % 100);
    }

    /** O valor em reais lido da tela, ou para dizendo só o formato (nunca o valor). */
    static long centavos(String tela, String passo, String texto) {
        OptionalLong valor = TelaReader.centavos(texto);
        if (valor.isEmpty()) {
            throw parou(tela, passo, "Valor em formato inesperado na tela (formato: " + CamposDePagina.forma(texto) + ")");
        }
        return valor.getAsLong();
    }

    static ParadaNoSiafiException parou(String tela, String passo, String mensagem) {
        return new ParadaNoSiafiException(tela + " (" + passo + "): " + mensagem, null);
    }
}
