package br.tesouraria.siafi.core.telas;

import java.time.LocalDate;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

/**
 * Pré-Doc da Dedução (DARF, Recurso 3, Com Vinculação de Pagamento) do incdh. Neutra: não conhece nenhuma automação.
 * Chaves de seletor em incdh_predoc_deducao.properties. Os campos seguem os do Pré-Doc de DARF (predoc_darf.properties).
 *
 * <p>O único clique de escrita desta tela é o Confirmar do próprio Pré-Doc. Nunca exclui o Pré-Doc, retorna dele,
 * verifica consistência nem registra: são do usuário. Para aqui se a tela não estiver como esperado.
 */
public final class PredocDeducaoIncdhPage {
    private static final String TELA = "Pré-Doc da Dedução";
    /** O Recurso que a Dedução usa, como o código da automação (a lista do SIAFI usa o valor abaixo). */
    public static final String RECURSO = "3";
    /** Valor da lista de Recurso que corresponde ao 3 (o mesmo do Pré-Doc de DARF). */
    static final String RECURSO_VALOR = "VINCULACAO_PAGAMENTO";
    /** textAreaMaxLength da Observação do Pré-Doc (fixture predoc_deducao.html). */
    public static final int LIMITE_OBSERVACAO = 234;
    private static final Pattern DATA = Pattern.compile("(\\d{2})/(\\d{2})/(\\d{4})");

    /** O Pré-Doc como a tela o mostra, para conferir o que foi digitado. Recurso "3" (não o valor da lista). */
    public record Lido(String recurso, LocalDate periodo, String observacao) {}

    private final Navegador navegador;

    public PredocDeducaoIncdhPage(Navegador navegador) {
        this.navegador = navegador;
    }

    /**
     * Recurso 3, Período de Apuração e Observação. Tudo é conferido antes de digitar e relido depois. Não clica em nada:
     * o chamador lê de volta com {@link #ler()} e só então chama {@link #confirmar()}.
     */
    public void preencher(String recurso, LocalDate periodoApuracao, String observacao) {
        if (!RECURSO.equals(recurso)) {
            throw parou("preencher o Recurso", "A Dedução usa só o Recurso " + RECURSO + " (recebi '" + recurso + "')");
        }
        if (observacao.length() > LIMITE_OBSERVACAO) {
            throw parou("preencher a Observação", "A Observação tem " + observacao.length()
                    + " caracteres e o Pré-Doc aceita " + LIMITE_OBSERVACAO);
        }
        escolherRecurso();
        navegador.preencherConferindo("incdh.predoc_deducao.periodo", AcoesDeTela.data(periodoApuracao), true,
                contexto("preencher o Período de Apuração"));
        navegador.preencherConferindo("incdh.predoc_deducao.observacao", observacao, false,
                contexto("preencher a Observação"));
    }

    /** Lê o Pré-Doc que está na tela (só leitura). Só antes do Confirmar: depois dele o Pré-Doc fecha. */
    public Lido ler() {
        String passo = "ler o Pré-Doc da Dedução";
        String data = navegador.valor("incdh.predoc_deducao.periodo").strip();
        Matcher m = DATA.matcher(data);
        if (!m.matches()) {
            throw parou(passo, "Período de Apuração em formato inesperado (formato: " + CamposDePagina.forma(data) + ")");
        }
        String recurso = navegador.valor("incdh.predoc_deducao.recurso").strip();
        return new Lido(
                RECURSO_VALOR.equals(recurso) ? RECURSO : recurso,
                LocalDate.of(Integer.parseInt(m.group(3)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1))),
                navegador.valor("incdh.predoc_deducao.observacao"));
    }

    /** O Confirmar do Pré-Doc, único clique de escrita desta tela. Depois dele o Pré-Doc fecha: ler antes. */
    public void confirmar() {
        AcoesDeTela.clicarEEsperar(navegador, "incdh.predoc_deducao.confirmar");
    }

    private void escolherRecurso() {
        String passo = "escolher o Recurso";
        List<String> opcoes = navegador.opcoes("incdh.predoc_deducao.recurso", 0);
        if (opcoes.stream().noneMatch(o -> o.startsWith(RECURSO_VALOR + "="))) {
            throw parou(passo, "A opção do Recurso " + RECURSO + " não existe na lista (opções: "
                    + (opcoes.isEmpty() ? "nenhuma opção" : String.join(", ", opcoes)) + ")");
        }
        navegador.selecionar("incdh.predoc_deducao.recurso", RECURSO_VALOR);
        String lido = navegador.valor("incdh.predoc_deducao.recurso").strip();
        if (!RECURSO_VALOR.equals(lido)) {
            throw parou(passo, "O Recurso não ficou em " + RECURSO);
        }
    }

    private static String contexto(String passo) {
        return TELA + " (" + passo + ")";
    }

    private static ParadaNoSiafiException parou(String passo, String mensagem) {
        return AcoesDeTela.parou(TELA, passo, mensagem);
    }
}
