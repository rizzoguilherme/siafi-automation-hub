package br.tesouraria.siafi.core.telas;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

/**
 * Pré-Doc de DARF numerada (incdh): Entrada Manual do código de barras (8 campos). Neutra: não conhece nenhuma
 * automação. Espelha scripts/siafi_core/telas/predoc_darf.py. Chaves de seletor em predoc_darf.properties.
 *
 * <p>Os únicos cliques desta tela são o botão que abre o Pré-Doc e o Confirmar dele. Nunca troca o tipo de DARF, exclui
 * o Pré-Doc, retorna dele, verifica consistência nem registra: são do usuário.
 */
public final class PredocDarfPage {
    private static final String TELA = "Pré-Doc de DARF";
    /** Rótulo "3" na lista de Recurso. */
    public static final String RECURSO = "VINCULACAO_PAGAMENTO";
    /** textAreaMaxLength da Observação do Pré-Doc (a dos Dados Básicos aceita 468). */
    public static final int LIMITE_OBSERVACAO = 234;
    public static final String TIPO_DARF = "DARF Numerado";
    public static final int CAMPOS_BARRAS = 8;
    private static final Pattern DATA = Pattern.compile("(\\d{2})/(\\d{2})/(\\d{4})");

    /** O Pré-Doc como a tela o mostra, para a ferramenta conferir de volta o que digitou. */
    public record PredocLido(String observacao, LocalDate periodo, String recurso, String processo, List<String> barras) {}

    private final Navegador navegador;

    public PredocDarfPage(Navegador navegador) {
        this.navegador = navegador;
    }

    /** Abre o Pré-Doc da linha de pagamento e confere que o tipo de DARF é "DARF Numerado" (a ferramenta não troca o tipo). */
    public void abrir() {
        String passo = "abrir o Pré-Doc";
        AcoesDeTela.clicarEEsperar(navegador, "predoc_darf.botao_abrir");
        if (!navegador.aguardarVisivel("predoc_darf.observacao")) {
            throw parou(passo, "O SIAFI não respondeu a tempo");
        }
        String lido = navegador.existe("predoc_darf.tipo_darf")
                ? navegador.texto("predoc_darf.tipo_darf").strip() : "(não achei)";
        if (!TIPO_DARF.equals(lido)) {
            throw parou(passo, "O tipo de DARF do Pré-Doc é '" + lido + "'; esperado '" + TIPO_DARF
                    + "'. A ferramenta não troca o tipo");
        }
    }

    /**
     * Recurso 3, Processo = DOC N, Período de Apuração, Observação e os 8 campos do código de barras. Tudo é conferido
     * antes de digitar o primeiro campo e relido depois de cada digitação; campo que a máscara alterou para. Não clica
     * em nada: o chamador lê de volta com {@link #ler()} e só então chama {@link #confirmar()}.
     */
    public void preencher(String observacao, LocalDate periodo, String docN, List<String> barras) {
        if (barras.size() != CAMPOS_BARRAS) {
            throw parou("preencher o código de barras", "Esperados " + CAMPOS_BARRAS
                    + " campos de código de barras; recebi " + barras.size());
        }
        if (observacao.length() > LIMITE_OBSERVACAO) {
            throw parou("preencher a Observação", "A Observação tem " + observacao.length()
                    + " caracteres e a do Pré-Doc aceita " + LIMITE_OBSERVACAO);
        }
        if (!navegador.marcado("predoc_darf.entrada_manual")) {
            throw parou("conferir a Entrada Manual", "A Entrada Manual do código de barras não está marcada");
        }

        escolherRecurso();
        navegador.preencherConferindo("predoc_darf.processo", docN, false, contexto("preencher o Processo"));
        navegador.preencherConferindo("predoc_darf.periodo", AcoesDeTela.data(periodo), true,
                contexto("preencher o Período de Apuração"));
        navegador.preencherConferindo("predoc_darf.observacao", observacao, false, contexto("preencher a Observação"));
        for (int n = 1; n <= CAMPOS_BARRAS; n++) {
            navegador.preencherConferindo("predoc_darf.barras", n, barras.get(n - 1), true,
                    contexto("preencher o campo " + n + " do código de barras"));
        }
    }

    /**
     * O Confirmar do Pré-Doc, único clique de escrita desta tela depois de abrir. O Pré-Doc fecha ao confirmar: nada dele
     * pode ser lido depois (ler antes). Para, com o texto, se o SIAFI mostrar mensagem de erro ou aviso.
     */
    public void confirmar() {
        AcoesDeTela.clicarEEsperar(navegador, "predoc_darf.confirmar");
    }

    private void escolherRecurso() {
        String passo = "escolher o Recurso";
        List<String> opcoes = List.of();
        boolean achou = false;
        for (int tentativa = 0; tentativa < 10 && !achou; tentativa++) {
            opcoes = navegador.opcoes("predoc_darf.recurso", 0);
            achou = opcoes.stream().anyMatch(o -> o.startsWith(RECURSO + "="));
            if (!achou) {
                dormir(500);
            }
        }
        if (!achou) {
            throw parou(passo, "A opção '" + RECURSO + "' não existe na lista (opções: "
                    + (opcoes.isEmpty() ? "nenhuma opção" : String.join(", ", opcoes)) + ")");
        }
        navegador.selecionar("predoc_darf.recurso", RECURSO);
        String lido = navegador.valor("predoc_darf.recurso").strip();
        if (!RECURSO.equals(lido)) {
            throw parou(passo, "O Recurso não ficou em " + RECURSO);
        }
    }

    /** Lê de volta o Pré-Doc que está na tela (só leitura). Só antes do Confirmar: depois dele o Pré-Doc fecha. */
    public PredocLido ler() {
        String passo = "ler o Pré-Doc";
        String data = navegador.valor("predoc_darf.periodo").strip();
        Matcher m = DATA.matcher(data);
        if (!m.matches()) {
            throw parou(passo, "Período de Apuração em formato inesperado (formato: " + CamposDePagina.forma(data) + ")");
        }
        List<String> barras = new ArrayList<>();
        for (int n = 1; n <= CAMPOS_BARRAS; n++) {
            barras.add(navegador.valor("predoc_darf.barras", n).strip());
        }
        return new PredocLido(
                navegador.valor("predoc_darf.observacao"),
                LocalDate.of(Integer.parseInt(m.group(3)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1))),
                navegador.valor("predoc_darf.recurso").strip(),
                navegador.valor("predoc_darf.processo").strip(),
                List.copyOf(barras));
    }

    private static void dormir(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ParadaNoSiafiException(TELA + ": a espera foi interrompida.", null);
        }
    }

    private static String contexto(String passo) {
        return TELA + " (" + passo + ")";
    }

    private static ParadaNoSiafiException parou(String passo, String mensagem) {
        return AcoesDeTela.parou(TELA, passo, mensagem);
    }
}
