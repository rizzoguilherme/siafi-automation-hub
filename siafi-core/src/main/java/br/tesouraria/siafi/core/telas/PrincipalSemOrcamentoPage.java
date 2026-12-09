package br.tesouraria.siafi.core.telas;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

/**
 * Principal Sem Orçamento do incdh (situações de recolhimento de DARF). Neutra: não conhece nenhuma automação. Espelha
 * scripts/siafi_core/telas/principal_sem_orcamento.py. Chaves de seletor em pso.properties.
 *
 * <p>Cliques desta tela: a aba, Limpar Tela (e o Confirmar do modal), o Confirmar da situação, Incluir (item seguinte)
 * e o Confirmar de cada item. Nunca Descartar, Verificar Consistência, Registrar nem Salvar Rascunho.
 */
public final class PrincipalSemOrcamentoPage {
    private static final String TELA = "Principal Sem Orçamento";
    public static final String SITUACAO_DARF = "PSO060";
    public static final String NOME_SITUACAO_DARF = "PAGAMENTO DARF NUMERADO - DCTFWEB";
    public static final String FONTE_RECURSO = "1491980007";
    public static final String CATEGORIA_GASTO = "P";
    /** Valores no texto da área: 1.234,56 ou 12,34, não colados a outro dígito, ponto ou vírgula. */
    private static final Pattern VALOR_NO_TEXTO = Pattern.compile("(?<![\\d.,])\\d[\\d.]*,\\d{2}(?![\\d.,])");

    private final Navegador navegador;

    public PrincipalSemOrcamentoPage(Navegador navegador) {
        this.navegador = navegador;
    }

    /** Abre a aba Principal Sem Orçamento (aba já aberta, desabilitada, não é clicada) e espera o nome da situação. */
    public void abrirAba() {
        String passo = "abrir a aba Principal Sem Orçamento";
        if (!navegador.existe("pso.aba")) {
            throw parou(passo, "Não achei a aba Principal Sem Orçamento");
        }
        if (!navegador.existe("pso.aba_ja_aberta")) {
            AcoesDeTela.clicarEEsperar(navegador, "pso.aba");
        }
        if (!navegador.aguardarVisivel("pso.nome_situacao")) {
            throw parou(passo, "O SIAFI não respondeu a tempo");
        }
    }

    /** Quantas situações a DH tem (uma aba por situação). */
    public int contarSituacoes() {
        return navegador.contar("pso.abas_situacoes");
    }

    /** Limpar Tela e Confirmar do modal: só altera o rascunho da DH. */
    public void limparTela() {
        String passo = "limpar a tela do Principal Sem Orçamento";
        AcoesDeTela.clicarEEsperar(navegador, "pso.limpar_tela");
        if (!navegador.aguardarVisivel("pso.limpar_tela_confirmar")) {
            throw parou(passo, "O SIAFI não respondeu a tempo");
        }
        AcoesDeTela.clicarEEsperar(navegador, "pso.limpar_tela_confirmar");
    }

    /** Situação PSO060 (digitada depois do Limpar Tela, se o campo estiver à mostra) e confere o nome lido. */
    public void informarSituacao() {
        String passo = "informar a situação";
        if (navegador.aparece("pso.situacao_input")) {
            navegador.preencherConferindo("pso.situacao_input", SITUACAO_DARF, false, contexto(passo));
            AcoesDeTela.clicarEEsperar(navegador, "pso.situacao_confirmar");
        }
        if (!navegador.aguardarVisivel("pso.nome_situacao")) {
            throw parou(passo, "O SIAFI não respondeu a tempo");
        }
        String situacao = texto("pso.codigo_situacao", passo, "a Situação");
        String nome = texto("pso.nome_situacao", passo, "o Nome da Situação");
        if (!situacao.equals(SITUACAO_DARF) || !nome.equals(NOME_SITUACAO_DARF)) {
            throw parou(passo, "A situação da tela (" + situacao + ", " + nome + ") não é " + SITUACAO_DARF + " ("
                    + NOME_SITUACAO_DARF + ")");
        }
    }

    /**
     * Um item da situação (um código de DARF): Fonte de Recurso, Categoria de Gasto, Código, Valor e Confirmar. A partir
     * do segundo item, clica em Incluir para abrir o formulário do item. Cada campo é relido depois de digitado.
     */
    public void incluirItem(int indice, String codigo, long valorCentavos) {
        String passo = "preencher o item " + (indice + 1);
        if (!navegador.aparece("pso.item.fonte_recurso", indice)) {
            AcoesDeTela.clicarEEsperar(navegador, "pso.item_incluir");
            if (!navegador.aguardarVisivel("pso.item.fonte_recurso", indice)) {
                throw parou("incluir o item " + (indice + 1), "O SIAFI não respondeu a tempo");
            }
        }
        navegador.preencherConferindo("pso.item.fonte_recurso", indice, FONTE_RECURSO, false,
                contexto("preencher a Fonte de Recurso"));
        escolherCategoria(indice);
        navegador.preencherConferindo("pso.item.codigo_darf", indice, codigo, true,
                contexto("preencher o Código de Recolhimento DARF"));
        navegador.preencherConferindo("pso.item.valor", indice, AcoesDeTela.reais(valorCentavos), true,
                contexto("preencher o valor do item"));
        AcoesDeTela.clicarEEsperar(navegador, "pso.confirmar");
    }

    /** Escolhe a Categoria de Gasto; espera até 5 s as opções carregarem e, se a pedida não vier, lista as que existem. */
    private void escolherCategoria(int indice) {
        String passo = "escolher a Categoria de Gasto";
        List<String> opcoes = List.of();
        boolean achou = false;
        for (int tentativa = 0; tentativa < 10 && !achou; tentativa++) {
            opcoes = navegador.opcoes("pso.item.categoria_gasto", indice);
            achou = opcoes.stream().anyMatch(o -> o.startsWith(CATEGORIA_GASTO + "="));
            if (!achou) {
                dormir(500);
            }
        }
        if (!achou) {
            throw parou(passo, "A opção '" + CATEGORIA_GASTO + "' não existe na lista (opções: "
                    + (opcoes.isEmpty() ? "nenhuma opção" : String.join(", ", opcoes)) + ")");
        }
        navegador.selecionar("pso.item.categoria_gasto", indice, CATEGORIA_GASTO);
        String lido = navegador.valor("pso.item.categoria_gasto", indice).strip();
        if (!CATEGORIA_GASTO.equals(lido)) {
            throw parou(passo, "A Categoria de Gasto não ficou em " + CATEGORIA_GASTO);
        }
    }

    /**
     * Depois do Confirmar a linha vira texto (ids de leitura ainda não mapeados): confere se algum trecho da área do
     * Principal Sem Orçamento mostra, juntos, o código e o valor do item. {@code indice} só entra na mensagem de quem
     * chama.
     */
    public boolean itemConfere(int indice, String codigo, long valorCentavos) {
        Pattern pCodigo = Pattern.compile("(?<![\\d.,])" + Pattern.quote(codigo) + "(?![\\d.,])");
        for (String texto : navegador.trechosDaArea("pso.area")) {
            if (!pCodigo.matcher(texto).find()) {
                continue;
            }
            Set<Long> valores = new HashSet<>();
            Matcher m = VALOR_NO_TEXTO.matcher(texto);
            while (m.find()) {
                valores.add(Long.parseLong(m.group().replaceAll("\\D", "")));
            }
            if (valores.contains(valorCentavos)) {
                return true;
            }
        }
        return false;
    }

    /** Só a forma do texto visível da área (dígitos viram 9), para diagnóstico sem expor valores nem códigos. */
    public String formaDaArea() {
        if (!navegador.existe("pso.area")) {
            return "área do Principal Sem Orçamento não encontrada";
        }
        String forma = navegador.resumoDaArea("pso.area").replaceAll("\\s+", " ").replaceAll("\\d", "9");
        return forma.length() > 900 ? forma.substring(0, 900) : forma;
    }

    /** O total do Principal Sem Orçamento (soma dos itens confirmados). */
    public long lerTotal() {
        String passo = "ler o total";
        return AcoesDeTela.centavos(TELA, passo, texto("pso.total", passo, "o total do Principal Sem Orçamento"));
    }

    private String texto(String chave, String passo, String oQue) {
        if (!navegador.existe(chave)) {
            throw parou(passo, "Não achei " + oQue + " na tela");
        }
        return navegador.texto(chave).strip();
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
