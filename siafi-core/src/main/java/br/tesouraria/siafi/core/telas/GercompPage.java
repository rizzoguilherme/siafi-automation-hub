package br.tesouraria.siafi.core.telas;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

/**
 * GERCOMP (Gerenciar Compromissos): filtros, pesquisa, leitura das NPs da lista (todas as páginas) e abertura de uma NP.
 * Só lê e navega: o único botão clicado é Pesquisar. Neutra: não conhece nenhuma automação. Espelha
 * scripts/siafi_core/telas/gercomp.py. Chaves de seletor em gercomp.properties.
 */
public final class GercompPage {
    private static final String TELA = "GERCOMP";
    private static final Pattern NP = Pattern.compile("(\\d{4})NP0*(\\d+)");
    private static final Pattern PAGINADOR = Pattern.compile("página[\\s\\u00A0]+(\\d+)[\\s\\u00A0]+de[\\s\\u00A0]+(\\d+)");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** Tempo sem requisição antes de considerar que o A4J terminou de redesenhar a tela. */
    private static final Duration QUIETO = Duration.ofMillis(600);
    private static final Duration LIMITE_AJAX = Duration.ofSeconds(20);
    private static final Duration ESPERA_PADRAO = Duration.ofSeconds(60);

    /** Uma NP na lista de resultados. {@code pagina} e {@code indice} dizem onde ela está (para reabri-la). */
    public record LinhaGercomp(int np, int ano, String cnpj, long valorCentavos, int pagina, int indice) {}

    /** Os filtros da pesquisa; as datas são as dos dois períodos (pagamento e vencimento). */
    public record Filtros(String status, String tipoCompromisso, String agrupamento,
                          LocalDate pagamentoDe, LocalDate pagamentoAte,
                          LocalDate vencimentoDe, LocalDate vencimentoAte) {}

    private final Navegador navegador;

    public GercompPage(Navegador navegador) {
        this.navegador = navegador;
    }

    /** Digita {@code gercomp} no campo de comando e espera a tela (visível, não só presente). */
    public void irPara() {
        // Falha rápida: fora da tela inicial não há campo de comando, e esperar o limite inteiro por ele não adianta.
        if (!navegador.existe("menu.comando")) {
            throw parou("abrir a tela GERCOMP", "O SIAFI não está na tela inicial (o campo de comando não foi "
                    + "encontrado). Volte à tela inicial do SIAFI e rode de novo; se a conferência já tinha leituras guardadas, "
                    + "use Continuar");
        }
        navegador.digitar("menu.comando", "gercomp");
        navegador.clicar("menu.botao_ir");
        // Visível: uma tela GERCOMP antiga pode estar escondida na página enquanto outra tela aparece.
        if (!navegador.aguardarVisivel("gercomp.botao_pesquisar")) {
            throw parou("abrir a tela GERCOMP", "A tela do GERCOMP não apareceu. Se o SIAFI estiver parado dentro de um "
                    + "Documento Hábil, clique em Retornar (ou volte à tela inicial do SIAFI) e rode de novo");
        }
    }

    public void preencherFiltros(Filtros filtros) {
        Map<String, String> esperados = new LinkedHashMap<>();
        esperados.put("combo_status", filtros.status());
        esperados.put("combo_agrupamento", filtros.agrupamento());
        esperados.put("combo_tipoCompromisso", filtros.tipoCompromisso());
        esperados.put("data_pagamento_de", filtros.pagamentoDe().format(DATA));
        esperados.put("data_pagamento_ate", filtros.pagamentoAte().format(DATA));
        esperados.put("data_vencimento_de", filtros.vencimentoDe().format(DATA));
        esperados.put("data_vencimento_ate", filtros.vencimentoAte().format(DATA));
        // Status e Agrupar por redesenham a tela (A4J) e apagariam o que já foi preenchido: cada um é seguido da
        // espera do redesenho. Tipo do Compromisso e as datas não disparam AJAX, então vão depois.
        for (String chave : List.of("combo_status", "combo_agrupamento")) {
            navegador.aguardarRequisicoes(() -> navegador.selecionar("gercomp." + chave, esperados.get(chave)),
                    QUIETO, LIMITE_AJAX);
        }
        navegador.selecionar("gercomp.combo_tipoCompromisso", esperados.get("combo_tipoCompromisso"));
        for (String chave : List.of("data_pagamento_de", "data_pagamento_ate", "data_vencimento_de", "data_vencimento_ate")) {
            navegador.digitar("gercomp." + chave, esperados.get(chave));
        }
        // O SIAFI pode redesenhar a tela depois de um combo e apagar um campo: confere tudo antes de pesquisar.
        for (Map.Entry<String, String> e : esperados.entrySet()) {
            if (!navegador.valor("gercomp." + e.getKey()).equals(e.getValue())) {
                throw parou("preencher os filtros", "O filtro '" + e.getKey() + "' não ficou com o valor esperado");
            }
        }
    }

    /** Clica Pesquisar e espera a tabela do resultado (a pesquisa é uma requisição A4J que troca a tabela). */
    public void pesquisar() {
        // Espera o fim do redesenho antes de olhar a tabela: assim não se lê o resultado da pesquisa anterior.
        navegador.aguardarRequisicoes(() -> navegador.clicar("gercomp.botao_pesquisar"), QUIETO, ESPERA_PADRAO);
        if (!navegador.aguardarResultado("gercomp.tabela_resultado")) {
            throw parou("pesquisar", "O SIAFI não respondeu a tempo");
        }
    }

    public int totalDePaginas() {
        return numerosDoPaginador()[1];
    }

    public int paginaAtual() {
        return numerosDoPaginador()[0];
    }

    /** {página atual, total de páginas}. Sem paginador, é 1 de 1. */
    private int[] numerosDoPaginador() {
        if (!navegador.existe("gercomp.paginacao")) {
            return new int[] {1, 1};
        }
        Matcher achado = PAGINADOR.matcher(navegador.texto("gercomp.paginacao"));
        if (!achado.find()) {
            throw parou("ler resultados", "O paginador do resultado está em formato inesperado");
        }
        return new int[] {Integer.parseInt(achado.group(1)), Integer.parseInt(achado.group(2))};
    }

    public void irParaPagina(int numero) {
        irParaPagina(numero, ESPERA_PADRAO);
    }

    /** Navega pelo paginador do resultado (só os botões primeira e próxima). Só muda a página que se vê. */
    public void irParaPagina(int numero, Duration espera) {
        int atual = paginaAtual();
        if (numero == atual) {
            return;
        }
        if (numero < atual) {
            navegador.clicar("gercomp.pagina_primeira");
            esperarPagina(1, espera);
            atual = 1;
        }
        while (atual < numero) {
            navegador.clicar("gercomp.pagina_proxima");
            atual++;
            esperarPagina(atual, espera);
        }
    }

    private void esperarPagina(int numero, Duration espera) {
        Pattern pagina = Pattern.compile("página[\\s\\u00A0]+" + numero + "[\\s\\u00A0]");
        long fim = System.nanoTime() + espera.toNanos();
        do {
            if (pagina.matcher(navegador.texto("gercomp.paginacao")).find()) {
                return;
            }
            dormir(100);
        } while (System.nanoTime() < fim);
        String texto = navegador.existe("siafi.mensagem") ? navegador.texto("siafi.mensagem") : null;
        if (texto != null && !texto.isBlank()) {
            throw new ParadaNoSiafiException(TELA + ", mudar de página.", texto);
        }
        throw parou("mudar de página", "O SIAFI não foi para a página " + numero);
    }

    /** Lê as NPs de todas as páginas do resultado, da primeira à última. */
    public List<LinhaGercomp> lerLinhas() {
        int total = totalDePaginas();
        irParaPagina(1);
        List<LinhaGercomp> todas = new ArrayList<>();
        for (int numero = 1; numero <= total; numero++) {
            irParaPagina(numero);
            todas.addAll(lerPaginaAtual());
        }
        return todas;
    }

    /** Lê as NPs da página que está na tela. */
    public List<LinhaGercomp> lerPaginaAtual() {
        int pagina = paginaAtual();
        int quantas = navegador.contar("gercomp.linhas");
        if (quantas == 0) {
            throw parou("ler resultados", "A pesquisa não trouxe nenhuma linha");
        }
        List<LinhaGercomp> linhas = new ArrayList<>();
        for (int indice = 0; indice < quantas; indice++) {
            if (!navegador.existe("gercomp.celula_cnpj", indice) || !navegador.existe("gercomp.celula_valor", indice)) {
                throw parou("ler resultados", "Linha do resultado em formato inesperado");
            }
            Matcher achado = NP.matcher(navegador.texto("gercomp.link_np", indice));
            String cnpj = navegador.texto("gercomp.celula_cnpj", indice);
            String valor = navegador.texto("gercomp.celula_valor", indice);
            if (!achado.find() || cnpj.isBlank() || valor.isBlank()) {
                throw parou("ler resultados", "Linha do resultado em formato inesperado");
            }
            OptionalLong centavos = TelaReader.centavos(valor);
            if (centavos.isEmpty()) {
                throw parou("ler resultados", "Valor em formato inesperado");
            }
            linhas.add(new LinhaGercomp(Integer.parseInt(achado.group(2)), Integer.parseInt(achado.group(1)),
                    TelaReader.soDigitos(cnpj), centavos.getAsLong(), pagina, indice));
        }
        return linhas;
    }

    public void abrirNp(int indice, int np, int ano, int pagina) {
        abrirNp(indice, np, ano, pagina, ESPERA_PADRAO);
    }

    /** Abre o Documento Hábil da NP que está na posição {@code indice} da {@code pagina} do resultado. */
    public void abrirNp(int indice, int np, int ano, int pagina, Duration espera) {
        irParaPagina(pagina, espera); // depois do Retornar a lista pode voltar para a página 1
        if (!navegador.existe("gercomp.link_np", indice)) {
            throw parou("abrir a NP", "Não achei o link da NP número " + (indice + 1) + " na lista");
        }
        Matcher achado = NP.matcher(navegador.texto("gercomp.link_np", indice));
        if (!achado.find() || Integer.parseInt(achado.group(2)) != np || Integer.parseInt(achado.group(1)) != ano) {
            throw parou("abrir a NP", "A lista mudou: na posição " + (indice + 1) + " não está a NP " + np
                    + " que eu esperava");
        }
        navegador.clicar("gercomp.link_np", indice);
        if (!navegador.aguardarResultado("documento_habil.botao_retornar")) {
            throw new ParadaNoSiafiException("Documento Hábil (abrir a NP): O SIAFI não respondeu a tempo.", null);
        }
    }

    private static void dormir(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ParadaNoSiafiException(TELA + ": a espera foi interrompida.", null);
        }
    }

    private static ParadaNoSiafiException parou(String passo, String mensagem) {
        return new ParadaNoSiafiException(TELA + " (" + passo + "): " + mensagem, null);
    }
}
