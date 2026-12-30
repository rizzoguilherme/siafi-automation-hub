package br.tesouraria.siafi.core.telas;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.conexao.UltimaUg;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.texto.Texto;

/**
 * incdh (inclusão de Documento Hábil): abrir limpo, Copiar de, Dados Básicos e Dados de Pagamento (recolhimento).
 * Neutra: não conhece nenhuma automação. Espelha scripts/siafi_core/telas/incdh.py. Chaves de seletor em
 * incdh.properties (as da DH, também usadas aqui) e incdh_darf.properties (só o que a NP de recolhimento tem a mais).
 *
 * <p>Os passos pequenos ({@link #informarTipoDocumento}, {@link #abrirPainelCopiarDe}, {@link #abrirLinhaDeOrigem}...)
 * são os mesmos que a automação de DH usa; o roteiro da DARF os junta em {@link #copiarDe} e {@link #preencherBasicos}.
 * Nunca clica em Verificar Consistência, Salvar Rascunho, Registrar nem Descartar: são do usuário.
 */
public final class IncdhPage {
    private static final String TELA = "incdh";
    /** Limite da Observação dos Dados Básicos (o do Pré-Doc é menor: 234). */
    public static final int LIMITE_OBSERVACAO = 468;
    private static final Pattern UG = Pattern.compile("\\d{6}");

    private final Navegador navegador;

    public IncdhPage(Navegador navegador) {
        this.navegador = navegador;
    }

    // ---- abrir e Copiar de ---------------------------------------------------------------------------------

    /**
     * Digita {@code incdh} no campo de comando. Para se a tela mostrar um rascunho aberto (Tipo de Documento já
     * preenchido): descartar é com o usuário, a ferramenta não descarta. Como ainda nada foi escrito, a parada é
     * marcada "sem efeito".
     */
    public void abrirIncdhLimpo() {
        try {
            navegador.conferirAbaUnica();
        } catch (ParadaNoSiafiException e) {
            throw e.comoSemEfeito();
        }
        String passo = "abrir o incdh";
        navegador.digitar("menu.comando", "incdh");
        navegador.clicar("menu.botao_ir");
        if (!navegador.aguardarVisivel("incdh.tipo_documento")) {
            throw parou(passo, "O SIAFI não respondeu a tempo");
        }
        if (!navegador.valor("incdh.tipo_documento").isBlank()) {
            throw parou(passo, "Já existe um rascunho aberto no incdh (Tipo de Documento preenchido). Descarte-o à mão "
                    + "no SIAFI (Descartar) e rode de novo; a ferramenta não descarta").comoSemEfeito();
        }
    }

    /** Tipo de Documento NP, Copiar de, ano e número da NP de origem, Confirmar. */
    public void copiarDe(int ano, int numero) {
        informarTipoDocumento("NP");
        abrirPainelCopiarDe();
        informarAnoCopiarDe(ano);
        informarNumeroCopiarDe(String.valueOf(numero));
        confirmarCopiarDe();
    }

    /**
     * Deixa o Tipo de Documento em {@code tipo}: só digita se ele ainda não é esse, lê de volta de qualquer jeito e
     * para se não ficou. Devolve o valor lido.
     */
    public String informarTipoDocumento(String tipo) {
        if (!tipo.equals(navegador.valor("incdh.tipo_documento").strip())) {
            navegador.digitarConferindo("incdh.tipo_documento", tipo);
        }
        String lido = navegador.valor("incdh.tipo_documento").strip();
        if (!tipo.equals(lido)) {
            throw new ParadaNoSiafiException("O Tipo de Documento não ficou em " + tipo + ".", "lido: " + lido);
        }
        return lido;
    }

    /** Clica em Copiar de e espera o painel (o campo do número). */
    public void abrirPainelCopiarDe() {
        navegador.clicar("incdh.botao_copiar_de");
        if (!navegador.aguardarResultado("incdh.copiar_de.numero_dh")) {
            throw new ParadaNoSiafiException("Tela inesperada: o painel do Copiar de não abriu.", null);
        }
    }

    /**
     * Deixa o Ano do Copiar de no ano da origem. O SIAFI abre o painel com o exercício atual: a ferramenta só digita
     * quando a origem é do exercício anterior (virada do ano), e relê o campo. Qualquer outra diferença para sem
     * digitar. Devolve se digitou.
     */
    public boolean informarAnoCopiarDe(int anoOrigem) {
        String naTela = navegador.valor("incdh.copiar_de.ano").strip();
        String esperado = String.valueOf(anoOrigem);
        if (esperado.equals(naTela)) {
            return false;
        }
        if (!String.valueOf(anoOrigem + 1).equals(naTela)) {
            throw new ParadaNoSiafiException("O Ano do Copiar de no SIAFI (" + naTela + ") não é o ano da DH de origem ("
                    + anoOrigem + ") nem o seguinte.", null);
        }
        navegador.digitarNumeroConferindo("incdh.copiar_de.ano", esperado);
        return true;
    }

    /** O campo só recebe o número de sequência (numérico): o "NP" não é digitado, e o ano tem campo próprio. */
    public void informarNumeroCopiarDe(String digitos) {
        navegador.digitarNumeroConferindo("incdh.copiar_de.numero_dh", digitos);
    }

    /** Confirma o Copiar de e espera os Dados Básicos. */
    public void confirmarCopiarDe() {
        navegador.clicar("incdh.copiar_de.botao_confirmar");
        aguardarDadosBasicos();
    }

    /** Espera os Dados Básicos depois do Confirmar do Copiar de (só espera e lê; também serve para retomar). */
    public void aguardarDadosBasicos() {
        if (!navegador.aguardarResultado("incdh.basicos.botao_incluir_origem")) {
            throw new ParadaNoSiafiException("Tela inesperada: depois do Copiar de não apareceram os Dados Básicos.", null);
        }
    }

    /** A cópia não deve trazer linha de Documentos de Origem; se trouxe, para antes de alterar. */
    public void conferirSemLinhaDeOrigem() {
        int linhas = navegador.contarExatamente("incdh.basicos.origem.numero_confirmado", 0);
        if (linhas > 0) {
            throw parou("conferir a cópia", "A cópia trouxe " + linhas
                    + " linha(s) de Documentos de Origem; esperado nenhuma");
        }
    }

    // ---- Dados Básicos -------------------------------------------------------------------------------------

    /**
     * Linha de origem (DOC N), vencimento, ateste, Observação e Confirmar Dados Básicos, nesta ordem. Tudo é relido
     * depois de digitado; a Observação e o DOC N que não cabem no campo param, nunca são truncados.
     */
    public void preencherBasicos(String observacao, LocalDate vencimento, LocalDate ateste, LocalDate emissaoOrigem,
                                 String docN, long valorCentavos) {
        if (observacao.length() > LIMITE_OBSERVACAO) {
            throw parou("preencher a Observação", "A Observação tem " + observacao.length()
                    + " caracteres; o limite é " + LIMITE_OBSERVACAO);
        }
        String passo = "incluir a linha de origem";
        OptionalInt limite = abrirLinhaDeOrigem(List.of("data_emissao", "numero", "valor"));
        if (limite.isPresent() && docN.length() > limite.getAsInt()) {
            throw parou(passo, "O DOC N tem " + docN.length() + " dígitos e o campo aceita " + limite.getAsInt());
        }
        navegador.preencherConferindo("incdh.basicos.origem.data_emissao", AcoesDeTela.data(emissaoOrigem), true,
                contexto("preencher a data de emissão da origem"));
        navegador.preencherConferindo("incdh.basicos.origem.numero", docN, false,
                contexto("preencher o Número Doc. Origem"));
        navegador.preencherConferindo("incdh.basicos.origem.valor", AcoesDeTela.reais(valorCentavos), true,
                contexto("preencher o valor da origem"));
        passo = "confirmar a linha de origem";
        confirmarLinhaDeOrigem(0);
        if (!navegador.texto("incdh.basicos.origem.numero_confirmado").strip().equals(docN)) {
            throw parou(passo, "O Número Doc. Origem confirmado na tabela não é o digitado");
        }

        navegador.preencherConferindo("incdh.basicos.vencimento", AcoesDeTela.data(vencimento), true,
                contexto("preencher o vencimento"));
        navegador.preencherConferindo("incdh.basicos.ateste", AcoesDeTela.data(ateste), true,
                contexto("preencher o ateste"));
        navegador.preencherConferindo("incdh.basicos.observacao", observacao, false,
                contexto("preencher a Observação"));

        AcoesDeTela.clicarEEsperar(navegador, "incdh.basicos.botao_confirmar");
    }

    /**
     * Clica em Incluir da tabela de Documentos de Origem e confere que só a linha em edição tem os campos pedidos
     * (exatamente um de cada, senão pode ser a linha errada). Devolve o limite de caracteres do Número Doc. Origem
     * (vazio se o campo não o declara); quem chama decide o que fazer com ele.
     *
     * @param campos sufixos de {@code incdh.basicos.origem.<campo>} que devem existir uma vez só
     */
    public OptionalInt abrirLinhaDeOrigem(List<String> campos) {
        navegador.conferirAbaUnica();
        navegador.clicar("incdh.basicos.botao_incluir_origem");
        navegador.aguardarCarregamento();
        for (String campo : campos) {
            int achados = navegador.contarExatamente("incdh.basicos.origem." + campo, 1);
            if (achados != 1) {
                throw new ParadaNoSiafiException("Tela inesperada: esperava uma única linha de Documentos de Origem em edição, "
                        + "mas encontrei " + achados + " campos (" + campo + ").", formaDaTabelaDeOrigem());
            }
        }
        return navegador.limiteDeCaracteres("incdh.basicos.origem.numero");
    }

    /** Forma da tabela de Documentos de Origem (texto e ids dos campos, dígitos trocados por 9), só para diagnóstico. */
    private String formaDaTabelaDeOrigem() {
        try {
            return navegador.resumoDaArea("incdh.basicos.origem.tabela").replaceAll("\\s+", " ").replaceAll("\\d", "9");
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Confirma a linha de origem em edição e confere que o SIAFI a mostra como a de número {@code linha + 1}. */
    public void confirmarLinhaDeOrigem(int linha) {
        navegador.clicar("incdh.basicos.origem.botao_confirmar");
        navegador.aguardarCarregamento();
        if (navegador.contarExatamente("incdh.basicos.origem.numero_confirmado", linha + 1) != linha + 1) {
            throw new ParadaNoSiafiException("Tela inesperada: o SIAFI não mostrou a linha " + (linha + 1)
                    + " de Documentos de Origem como confirmada.", null);
        }
    }

    /** Valor do Documento (o SIAFI preenche sozinho depois do Confirmar Dados Básicos). Só lê. */
    public long lerValorDocumento() {
        String passo = "ler o Valor do Documento";
        if (!navegador.existe("incdh.basicos.valor_documento_texto") && !navegador.existe("incdh.basicos.valor_documento")) {
            throw parou(passo, "Não achei o campo Valor do Documento");
        }
        return AcoesDeTela.centavos(TELA, passo, lerTextoDoValorDocumento());
    }

    /** O texto do Valor do Documento: depois do Confirmar o campo vira texto (_output) e o _input some. */
    public String lerTextoDoValorDocumento() {
        if (navegador.existe("incdh.basicos.valor_documento_texto")) {
            return navegador.texto("incdh.basicos.valor_documento_texto").strip();
        }
        return navegador.valor("incdh.basicos.valor_documento").strip();
    }

    /** Código da UG Emitente (6 dígitos, só lido). */
    public String lerUgEmitente() {
        String passo = "ler a UG Emitente";
        if (!navegador.existe("incdh_darf.ug_emitente")) {
            throw parou(passo, "Não achei o Código da UG Emitente na tela");
        }
        String ug = navegador.texto("incdh_darf.ug_emitente").strip();
        if (!UG.matcher(ug).matches()) {
            throw parou(passo, "Código da UG Emitente em formato inesperado (formato: " + CamposDePagina.forma(ug) + ")");
        }
        UltimaUg.lida(ug);
        return ug;
    }

    // ---- Dados de Pagamento --------------------------------------------------------------------------------

    /**
     * Clica na aba Dados de Pagamento (o Confirmar do Principal não muda de aba). Se o SIAFI responder com aviso
     * (AT0048, ER0287...), para e mostra o texto. Aba já aberta (desabilitada) não é clicada.
     */
    public void abrirAbaPagamento() {
        String passo = "abrir a aba Dados de Pagamento";
        if (!navegador.existe("incdh.pagamento.aba")) {
            throw parou(passo, "Não achei a aba Dados de Pagamento");
        }
        if (!navegador.existe("incdh_darf.pagamento.aba_ja_aberta")) {
            AcoesDeTela.clicarEEsperar(navegador, "incdh.pagamento.aba");
        }
        if (!navegador.aguardarVisivel("incdh.pagamento.data_pagamento")) {
            throw parou(passo, "O SIAFI não respondeu a tempo");
        }
    }

    /**
     * Linha única de recolhimento: Recolhedor, Base 0,00, Valor, Multa e Juros 0,00 (conferidos) e Confirmar; confere o
     * total que o SIAFI mostra com o valor. Devolve os avisos (data de pagamento diferente do vencimento: só aviso).
     */
    public List<String> preencherDadosPagamento(String ugRecolhedor, long valorCentavos, LocalDate vencimento) {
        List<String> avisos = new ArrayList<>();
        String dataPagamento = navegador.valor("incdh.pagamento.data_pagamento").strip();
        if (!dataPagamento.equals(AcoesDeTela.data(vencimento))) {
            avisos.add("A data prevista de pagamento (" + dataPagamento + ") é diferente do vencimento ("
                    + AcoesDeTela.data(vencimento) + ")");
        }

        int linhas = navegador.contar("incdh_darf.recolhimento.recolhedor");
        if (linhas != 1) {
            throw parou("localizar a linha de recolhimento", "Encontrei " + linhas
                    + " linha(s) de recolhimento nos Dados de Pagamento; esperado 1");
        }

        navegador.preencherConferindo("incdh_darf.recolhimento.recolhedor", ugRecolhedor, true,
                contexto("preencher o Recolhedor"));
        for (String[] campo : new String[][] {{"base", "Base de Cálculo"}, {"multa", "Multa"}, {"juros", "Juros"}}) {
            String lido = navegador.valor("incdh_darf.recolhimento." + campo[0]).strip();
            if (AcoesDeTela.centavos(TELA, "ler " + campo[1], lido) != 0) {
                if (campo[0].equals("base")) {
                    navegador.preencherConferindo("incdh_darf.recolhimento.base", "0,00", true,
                            contexto("preencher " + campo[1]));
                } else {
                    throw parou("conferir " + campo[1], campo[1] + " diferente de 0,00 nos Dados de Pagamento");
                }
            }
        }
        navegador.preencherConferindo("incdh_darf.recolhimento.valor", AcoesDeTela.reais(valorCentavos), true,
                contexto("preencher o Valor do Recolhimento"));

        AcoesDeTela.clicarEEsperar(navegador, "incdh_darf.recolhimento.botao_confirmar");
        long soma = AcoesDeTela.centavos(TELA, "ler o total do recolhimento",
                navegador.texto("incdh_darf.recolhimento.soma_valor").strip());
        if (soma != valorCentavos) {
            throw parou("confirmar os Dados de Pagamento",
                    "O total do recolhimento na tela não bate com o Valor Total da guia");
        }
        return avisos;
    }

    /**
     * Dados de Pagamento do Não Optante: se a lista não tem favorecido, clica Incluir (o SIAFI preenche o favorecido) e
     * confere que ficou uma linha. Se já tem uma linha, não clica em nada. Mais de uma linha: para (a v1 é um favorecido).
     */
    public void incluirFavorecidoSeNaoHouver() {
        String passo = "garantir a linha do favorecido";
        int linhas = navegador.contar("incdh.pagamento.linhas");
        if (linhas == 0) {
            AcoesDeTela.clicarEEsperar(navegador, "incdh.pagamento.incluir");
            linhas = navegador.contar("incdh.pagamento.linhas");
        }
        if (linhas != 1) {
            throw parou(passo, "Esperava uma linha de favorecido em Dados de Pagamento; achei " + linhas);
        }
    }

    // ---- Pré-Doc: tipo de OB -------------------------------------------------------------------------------

    /**
     * Garante que o tipo de OB do Pré-Doc é {@code rotulo} (ex.: "OB Crédito"). Se já é (ou se a tela já mostra o tipo em texto, sem a lista suspensa), não clica em nada. Se não é,
     * seleciona e confirma a troca pelo Confirmar do aviso ({@code btnConfirmarTrocaTipoOB}, e só ele). Para, sem clicar
     * nesse Confirmar, se o aviso esperado não abrir ou se qualquer outro aviso ou diálogo estiver aberto. Nunca toca no
     * Excluir do Pré-Doc.
     */
    public void garantirTipoOb(String rotulo) {
        String passo = "conferir o tipo de OB";
        if (!navegador.existe("incdh.predoc.tipo_ob")) {
            // Decisão de 22/10/2026: sem a lista suspensa, o Pré-Doc já veio com o tipo de OB preenchido (texto): nada a trocar.
            return;
        }
        String alvo = valorDaOpcaoDoTipoOb(rotulo, passo);
        conferirSemModalInesperado(passo);
        if (alvo.equals(navegador.valor("incdh.predoc.tipo_ob").strip())) {
            return;
        }
        navegador.selecionar("incdh.predoc.tipo_ob", alvo);
        // o container do aviso tem caixa 0x0 (filhos absolutos): espera pelo proprio Confirmar dele, que tem caixa
        if (!navegador.aguardarVisivel("incdh.predoc.tipo_ob_confirmar")) {
            throw parou(passo, "A troca de tipo de OB não abriu o aviso de confirmação esperado");
        }
        conferirSemModalInesperado(passo);
        AcoesDeTela.clicarEEsperar(navegador, "incdh.predoc.tipo_ob_confirmar");
        String lido = navegador.valor("incdh.predoc.tipo_ob").strip();
        if (!alvo.equals(lido)) {
            throw parou(passo, "O tipo de OB não ficou em '" + rotulo + "' depois da confirmação");
        }
    }

    /** Valor da opção de tipo de OB cujo rótulo, normalizado, é o pedido (lista {@code valor=texto} do SIAFI). */
    private String valorDaOpcaoDoTipoOb(String rotulo, String passo) {
        String esperado = Texto.normalizar(rotulo);
        String achado = null;
        for (String opcao : navegador.opcoes("incdh.predoc.tipo_ob", 0)) {
            int igual = opcao.indexOf('=');
            if (igual > 0 && Texto.normalizar(opcao.substring(igual + 1)).equals(esperado)) {
                if (achado != null) {
                    throw parou(passo, "A lista de tipo de OB tem '" + rotulo + "' mais de uma vez");
                }
                achado = opcao.substring(0, igual);
            }
        }
        if (achado == null) {
            throw parou(passo, "A lista de tipo de OB não tem '" + rotulo + "'");
        }
        return achado;
    }

    /** Para se houver um aviso ou diálogo aberto que não seja o da troca de tipo de OB. Não clica em nada. */
    private void conferirSemModalInesperado(String passo) {
        if (navegador.contar("incdh.predoc.modais_inesperados") > 0) {
            throw parou(passo, "Apareceu um aviso inesperado do SIAFI: "
                    + navegador.resumoDaArea("incdh.predoc.modais_inesperados"));
        }
    }

    // ---- abas ----------------------------------------------------------------------------------------------

    /**
     * Clica a aba (pela chave de escrita), espera o campo esperado e, mesmo depois que ele apareceu, espera a tela
     * assentar e confere de novo se o SIAFI mostrou mensagem ou diálogo (ex.: AT0048, ER0287 tardios). Só então
     * quem chama pode ler ou digitar.
     */
    public void abrirAba(String chaveDaAba, String chaveEsperada, String falha) {
        navegador.clicar(chaveDaAba);
        if (!navegador.aguardarResultado(chaveEsperada)) {
            throw new ParadaNoSiafiException("Tela inesperada: " + falha, null);
        }
        navegador.aguardarCarregamento();
    }

    private static String contexto(String passo) {
        return TELA + " (" + passo + ")";
    }

    private static ParadaNoSiafiException parou(String passo, String mensagem) {
        return AcoesDeTela.parou(TELA, passo, mensagem);
    }
}
