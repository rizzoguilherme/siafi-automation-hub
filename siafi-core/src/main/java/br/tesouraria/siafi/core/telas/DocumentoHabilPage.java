package br.tesouraria.siafi.core.telas;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;

/**
 * Documento Hábil aberto a partir do GERCOMP (consulta): aba Dedução, Pré-Doc de cada dedução e Retornar. Só lê e
 * navega; nunca confirma nem grava nada. Espelha scripts/siafi_core/telas/documento_habil.py. Chaves de seletor em
 * documento_habil.properties.
 */
public final class DocumentoHabilPage {
    private static final String TELA = "Documento Hábil";
    private static final String ROTULO_CODIGO_DARF = "Código de Recolhimento DARF";
    /** DAR (imposto municipal): o campo é o código do município, não um código de recolhimento. */
    private static final String ROTULO_CODIGO_MUNICIPIO = "Código do Município";
    private static final String ROTULO_NATUREZA = "Natureza de Rendimento (1XXXX)";
    /** DAR (municipal): o campo B é o código da receita e não entra no Reinf (o rótulo real é "de"). */
    private static final List<String> ROTULOS_CODIGO_RECEITA = List.of("Código de Receita", "Código da Receita");
    /** Quantos recolhedores por dedução há chaves de seletor (recolhedor_0 a recolhedor_9). */
    private static final int MAXIMO_RECOLHEDORES = 10;
    private static final Pattern DATA = Pattern.compile("\\d{2}/\\d{2}/\\d{4}");
    private static final Duration QUIETO = Duration.ofMillis(600);
    private static final Duration LIMITE_AJAX = Duration.ofSeconds(20);
    private static final Duration ESPERA_FECHAR = Duration.ofSeconds(30);

    /**
     * Uma dedução (uma linha de recolhimento).
     * @param codigo código de recolhimento; nulo em DAR (imposto municipal)
     * @param natureza Natureza de Rendimento (1XXXX); nula em DAR e em dedução sem esse campo
     * @param indice posição da dedução na aba (casa com o botão do Pré-Doc dela)
     * @param naturezaOriginal valor como veio do SIAFI, só quando foi preciso normalizar
     */
    public record Deducao(String codigo, String recolhedorCnpj, long valorCentavos, String natureza, int indice,
                          String naturezaOriginal) {
        public Deducao(String codigo, String recolhedorCnpj, long valorCentavos, String natureza, int indice) {
            this(codigo, recolhedorCnpj, valorCentavos, natureza, indice, null);
        }

        public Deducao(String codigo, String recolhedorCnpj, long valorCentavos) {
            this(codigo, recolhedorCnpj, valorCentavos, null, 0, null);
        }
    }

    public record PredocLinha(String recolhedorCnpj, long baseCentavos, long totalCentavos) {}

    public record Predoc(String observacao, List<PredocLinha> linhas) {}

    private final Navegador navegador;

    public DocumentoHabilPage(Navegador navegador) {
        this.navegador = navegador;
    }

    /**
     * Abre a aba Dedução da NP (troca de aba da consulta; não grava nada). Só clica no botão que tem exatamente o
     * texto "Dedução" e que ainda não está selecionado.
     */
    public void abrirAbaDeducao() {
        if (!navegador.existe("documento_habil.aba_deducao")) {
            throw parou("abrir a aba Dedução", "Esta NP não tem a aba Dedução");
        }
        if (!"Dedução".equals(navegador.valor("documento_habil.aba_deducao").strip())) {
            throw parou("abrir a aba Dedução", "O botão da aba Dedução não tem o texto esperado");
        }
        if (navegador.existe("documento_habil.aba_deducao_ja_aberta")) {
            return; // já é a aba aberta
        }
        navegador.aguardarRequisicoes(() -> navegador.clicar("documento_habil.aba_deducao"), QUIETO, LIMITE_AJAX);
        if (!navegador.aguardarResultado("documento_habil.deducao_carregada")) {
            throw parou("abrir a aba Dedução", "O SIAFI não respondeu a tempo");
        }
    }

    /** Retornar da consulta: volta para a lista do GERCOMP. */
    public void voltar() {
        navegador.clicar("documento_habil.botao_retornar");
        if (!navegador.aguardarResultado("gercomp.tabela_resultado")) {
            throw new ParadaNoSiafiException("GERCOMP (voltar para a lista): O SIAFI não respondeu a tempo.", null);
        }
    }

    /** Lê as deduções da aba Dedução: uma entrada por recolhedor de cada dedução. */
    public List<Deducao> lerDeducoes() {
        List<Deducao> deducoes = new ArrayList<>();
        int n = 0;
        while (navegador.existe("documento_habil.deducao.codigo", n)) {
            lerDeducao(n, deducoes);
            n++;
        }
        if (n == 0) {
            throw parou("ler a aba Dedução", "Não encontrei dados na aba Dedução desta NP");
        }
        return deducoes;
    }

    private void lerDeducao(int n, List<Deducao> deducoes) {
        String rotulo = ler("documento_habil.deducao.rotulo_codigo", n);
        String codigo;
        if (ROTULO_CODIGO_DARF.equals(rotulo)) {
            codigo = navegador.texto("documento_habil.deducao.codigo", n);
        } else if (ROTULO_CODIGO_MUNICIPIO.equals(rotulo)) {
            codigo = null; // DAR: o campo é o código do município, não um código de recolhimento
        } else {
            throw parou("ler a aba Dedução", "Campo de código inesperado: " + entre(rotulo));
        }
        String[] natureza = lerNatureza(n);
        boolean achou = false;
        for (int m = 0; m < MAXIMO_RECOLHEDORES && navegador.existe("documento_habil.deducao.recolhedor_" + m, n); m++) {
            OptionalLong valor = navegador.existe("documento_habil.deducao.valor_" + m, n)
                    ? TelaReader.centavos(navegador.texto("documento_habil.deducao.valor_" + m, n))
                    : OptionalLong.empty();
            if (valor.isEmpty()) {
                throw parou("ler a aba Dedução", "Valor de recolhimento em formato inesperado");
            }
            String cnpj = TelaReader.soDigitos(navegador.texto("documento_habil.deducao.recolhedor_" + m, n));
            deducoes.add(new Deducao(codigo, cnpj, valor.getAsLong(), natureza[0], n, natureza[1]));
            achou = true;
            if (m == MAXIMO_RECOLHEDORES - 1) {
                throw parou("ler a aba Dedução", "A dedução " + (n + 1) + " tem " + MAXIMO_RECOLHEDORES
                        + " recolhedores ou mais, mais do que a ferramenta lê");
            }
        }
        if (!achou) {
            if (codigo != null) {
                throw parou("ler a aba Dedução", "Dedução sem recolhedor");
            }
            // DAR sem tabela de recolhedores: não precisamos dela.
            deducoes.add(new Deducao(null, "", 0, natureza[0], n, natureza[1]));
        }
    }

    /** {natureza normalizada, valor original se foi corrigido}. Sem o campo: {nulo, nulo}. */
    private String[] lerNatureza(int n) {
        String rotulo = ler("documento_habil.deducao.rotulo_natureza", n);
        if (rotulo == null || ROTULOS_CODIGO_RECEITA.contains(rotulo)) {
            return new String[] {null, null}; // DAR (imposto municipal): sem Natureza de Rendimento, não vai para o Reinf
        }
        if (!ROTULO_NATUREZA.equals(rotulo)) {
            throw parou("ler a aba Dedução", "Campo de natureza inesperado: " + entre(rotulo));
        }
        String lido = ler("documento_habil.deducao.natureza", n);
        lido = lido == null ? "" : lido;
        String natureza = normalizarNatureza(lido);
        if (natureza == null) {
            // O código da natureza é público (tabela da Receita), não é dado pessoal: pode ir na mensagem.
            throw parou("ler a aba Dedução", "A Natureza de Rendimento da dedução " + (n + 1)
                    + " está em formato inesperado: '" + lido + "'");
        }
        return new String[] {natureza, natureza.equals(lido) ? null : lido};
    }

    /**
     * '17002' fica como está. '170002' (um zero a mais, erro conhecido do SIAFI) vira '17002', mas só se tirar qualquer
     * um dos zeros der o mesmo código; se der códigos diferentes é ambíguo e não adivinha (nulo).
     */
    private static String normalizarNatureza(String valor) {
        if (valor.matches("1\\d{4}")) {
            return valor;
        }
        if (valor.matches("1\\d{5}")) {
            java.util.Set<String> candidatos = new java.util.HashSet<>();
            for (int i = 1; i < valor.length(); i++) {
                if (valor.charAt(i) == '0') {
                    candidatos.add(valor.substring(0, i) + valor.substring(i + 1));
                }
            }
            if (candidatos.size() == 1) {
                return candidatos.iterator().next();
            }
        }
        return null;
    }

    /** Data de emissão contábil (Dados Básicos), como dd/mm/aaaa. Lê o texto mesmo com a aba escondida. */
    public String lerDataEmissao() {
        String texto = navegador.existe("documento_habil.data_emissao")
                ? navegador.texto("documento_habil.data_emissao") : "";
        if (!DATA.matcher(texto).matches()) {
            throw parou("ler os Dados Básicos", "Não achei a data de emissão contábil");
        }
        return texto;
    }

    /** Abre o Pré-Doc da dedução {@code indice} (modal só de leitura; não grava nada). */
    public void abrirPredoc(int indice) {
        if (!navegador.existe("documento_habil.predoc.botao", indice)) {
            throw parou("abrir o Pré-Doc", "Não achei o botão do Pré-Doc da dedução " + (indice + 1));
        }
        navegador.aguardarRequisicoes(() -> navegador.clicar("documento_habil.predoc.botao", indice), QUIETO, LIMITE_AJAX);
        if (!navegador.aguardarVisivel("documento_habil.predoc.tabela")) {
            throw parou("abrir o Pré-Doc", "O SIAFI não respondeu a tempo");
        }
    }

    /** Lê o Pré-Doc que está aberto: Observação e, por linha, recolhedor, Base de Cálculo e Total Recolhido. */
    public Predoc lerPredoc() {
        int quantas = navegador.contar("documento_habil.predoc.linhas");
        if (quantas == 0) {
            throw parou("ler o Pré-Doc", "O Pré-Doc não tem nenhuma linha");
        }
        // nº, recolhedor, base, receita, multa, juros, total
        if (navegador.existe("documento_habil.predoc.linha_malformada")) {
            throw parou("ler o Pré-Doc", "A tabela do Pré-Doc está em formato inesperado");
        }
        List<PredocLinha> linhas = new ArrayList<>();
        for (int i = 0; i < quantas; i++) {
            OptionalLong base = TelaReader.centavos(navegador.texto("documento_habil.predoc.base", i));
            OptionalLong total = TelaReader.centavos(navegador.texto("documento_habil.predoc.total", i));
            if (base.isEmpty() || total.isEmpty()) {
                throw parou("ler o Pré-Doc", "Valor do Pré-Doc em formato inesperado");
            }
            linhas.add(new PredocLinha(TelaReader.soDigitos(navegador.texto("documento_habil.predoc.recolhedor", i)),
                    base.getAsLong(), total.getAsLong()));
        }
        String texto = navegador.existe("documento_habil.predoc.observacao")
                ? navegador.valor("documento_habil.predoc.observacao").strip() : "";
        if (texto.isEmpty()) {
            throw parou("ler o Pré-Doc", "O Pré-Doc está sem Observação");
        }
        return new Predoc(texto, linhas);
    }

    /** Fecha o Pré-Doc pelo Retornar, sem confirmar nada, e espera a tabela sumir. */
    public void fecharPredoc() {
        navegador.clicar("documento_habil.predoc.retornar");
        long fim = System.nanoTime() + ESPERA_FECHAR.toNanos();
        while (navegador.aparece("documento_habil.predoc.tabela")) {
            if (System.nanoTime() > fim) {
                throw parou("fechar o Pré-Doc", "O Pré-Doc não fechou");
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw parou("fechar o Pré-Doc", "A espera foi interrompida");
            }
        }
    }

    /** Texto do campo, sem espaços nas pontas; nulo se o campo não existe na tela. */
    private String ler(String chave, int n) {
        return navegador.existe(chave, n) ? TelaReader.limpo(navegador.texto(chave, n)) : null;
    }

    private static String entre(String rotulo) {
        return rotulo == null ? "(campo ausente)" : "'" + rotulo + "'";
    }

    private static ParadaNoSiafiException parou(String passo, String mensagem) {
        return new ParadaNoSiafiException(TELA + " (" + passo + "): " + mensagem, null);
    }
}
