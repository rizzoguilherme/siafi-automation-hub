package br.tesouraria.siafi.core.telas;

import java.util.ArrayList;
import java.util.List;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.core.texto.Texto;

/** Pesquisa e lê o CONDH. Só lê: os filtros digitados são os da pesquisa, nada é gravado no SIAFI. */
public final class CondhReader {
    private CondhReader() {}

    /**
     * Pesquisa as DHs de um credor (CNPJ) nos filtros padrão do CONDH. A tela do CONDH já deve estar aberta.
     * Devolve false se a lista não trouxe nenhuma linha; se o SIAFI mostrar mensagem (ex.: ER0022, credor não
     * cadastrado), o Navegador já para com o texto dela.
     */
    public static boolean pesquisarPorCredor(Navegador navegador, String cnpj) {
        navegador.clicar("condh.filtro.localizar_por_filtros");
        navegador.aguardarCarregamento();
        navegador.digitar("condh.filtro.credor", cnpj);
        navegador.clicar("condh.filtro.botao_pesquisar");
        return aguardarLista(navegador);
    }

    /** O CONDH sem resultado às vezes mostra o aviso AT0053 em vez de uma lista vazia: nos dois casos, sem linhas. */
    private static boolean aguardarLista(Navegador navegador) {
        try {
            navegador.aguardarResultado("condh.lista.linhas");
        } catch (ParadaNoSiafiException e) {
            if (semRegistros(e)) {
                return false;
            }
            throw e;
        }
        return navegador.contarExatamente("condh.lista.linhas", 1) > 0;
    }

    /**
     * Pesquisa pelo número da NP: com um só resultado o SIAFI abre o detalhe da DH direto, sem mostrar a lista. Nesse caso
     * confere que é a NP pedida e aperta Retornar, que volta à lista só com ela (é dela que se lê Estado, Deduções e
     * Encargos). Falso se não há resultado.
     */
    private static Resultado aguardarListaOuDetalhe(Navegador navegador, long sequencia, boolean retornarAoAbrir) {
        java.util.Optional<String> apareceu;
        try {
            apareceu = navegador.aguardarUmDe("condh.lista.linhas", "condh.detalhe.numero");
        } catch (ParadaNoSiafiException e) {
            if (semRegistros(e)) {
                return Resultado.NADA;
            }
            throw e;
        }
        if (apareceu.filter("condh.detalhe.numero"::equals).isPresent()) {
            String aberta = navegador.texto("condh.detalhe.numero").replaceAll("\\D", "");
            if (aberta.isEmpty() || Long.parseLong(aberta) != sequencia) {
                throw new ParadaNoSiafiException("O CONDH abriu a DH " + navegador.texto("condh.detalhe.numero").strip()
                        + " em vez da NP de número " + sequencia + ".", null);
            }
            if (!retornarAoAbrir) {
                return Resultado.DETALHE;
            }
            voltarParaALista(navegador);
            return Resultado.LISTA;
        }
        return navegador.contarExatamente("condh.lista.linhas", 1) > 0 ? Resultado.LISTA : Resultado.NADA;
    }

    static boolean semRegistros(ParadaNoSiafiException e) {
        return e.respostaSiafi() != null && e.respostaSiafi().contains("AT0053");
    }

    /**
     * Pesquisa as NPs de qualquer credor: "Documento Hábil" (localizar por filtros) com o filtro de tipo em NP e sem
     * credor. O campo do tipo do DH ({@code condh.filtro.tipo_dh}) é um campo de texto que aparece com "Documento Hábil"
     * marcado; digita-se NP e a ferramenta relê o campo (para se o SIAFI não guardar). Também filtra pelo ano
     * corrente e marca Realizado.
     * Devolve false se a lista não trouxe nenhuma linha. A tela do CONDH já deve estar aberta.
     */
    public static boolean pesquisarNps(Navegador navegador) {
        return pesquisarNps(navegador, java.time.Year.now().getValue());
    }

    /** Como {@link #pesquisarNps(Navegador)}, mas para o ano dado (a DH de origem informada pode ser de outro ano). */
    public static boolean pesquisarNps(Navegador navegador, int ano) {
        return pesquisarNps(navegador, ano, null);
    }

    /**
     * Como {@link #pesquisarNps(Navegador, int)}, mas só a NP de número {@code sequencia} (filtro Número do Documento Hábil,
     * ao lado de Tipo) quando ele não é nulo.
     */
    public static boolean pesquisarNps(Navegador navegador, int ano, Long sequencia) {
        return pesquisarNps(navegador, ano, sequencia, true);
    }

    /**
     * Como {@link #pesquisarNps(Navegador, int, Long)}; com {@code soRealizadas} falso a caixa Realizado fica desmarcada
     * (serve a achar uma NP pelo número e ver em que estado ela está).
     */
    public static boolean pesquisarNps(Navegador navegador, int ano, Long sequencia, boolean soRealizadas) {
        return pesquisar(navegador, ano, sequencia, soRealizadas, true) != Resultado.NADA;
    }

    /** O que a pesquisa mostrou: nada, a lista, ou o detalhe da DH aberto direto (só quando se pesquisa pelo número). */
    public enum Resultado { NADA, LISTA, DETALHE }

    /**
     * Pesquisa a NP pelo número. Com um só resultado o SIAFI abre o detalhe direto: com {@code retornarAoAbrir} aperta
     * Retornar (volta à lista só com essa NP, de onde se leem Estado, Deduções e Encargos); sem ele deixa o detalhe aberto
     * e devolve {@link Resultado#DETALHE}.
     */
    public static Resultado pesquisarNpPorNumero(Navegador navegador, int ano, long sequencia, boolean soRealizadas,
                                                 boolean retornarAoAbrir) {
        return pesquisar(navegador, ano, sequencia, soRealizadas, retornarAoAbrir);
    }

    private static Resultado pesquisar(Navegador navegador, int ano, Long sequencia, boolean soRealizadas,
                                       boolean retornarAoAbrir) {
        navegador.clicar("condh.filtro.localizar_por_filtros");
        navegador.aguardarCarregamento();
        // Sem estes filtros a lista passa de 30 páginas: só NPs do ano corrente e já Realizadas. A caixa vem primeiro
        // porque, se ela redesenhar o formulário, o que foi digitado antes se perderia (digitar já relê o campo).
        if (navegador.marcado("condh.filtro.realizado") != soRealizadas) {
            navegador.clicar("condh.filtro.realizado");
            navegador.aguardarCarregamento();
            if (navegador.marcado("condh.filtro.realizado") != soRealizadas) {
                throw new ParadaNoSiafiException("A caixa Realizado do CONDH não ficou " + (soRealizadas ? "marcada." : "desmarcada."),
                        null);
            }
        }
        navegador.digitarConferindo("condh.filtro.tipo_dh", "NP");
        navegador.digitarConferindo("condh.filtro.ano_dh", String.valueOf(ano));
        if (sequencia != null) {
            navegador.preencherConferindo("condh.filtro.numero_dh", String.valueOf(sequencia), true,
                    "CONDH (preencher o número da NP)");
        }
        navegador.clicar("condh.filtro.botao_pesquisar");
        if (sequencia == null) {
            return aguardarLista(navegador) ? Resultado.LISTA : Resultado.NADA;
        }
        return aguardarListaOuDetalhe(navegador, sequencia, retornarAoAbrir);
    }

    private static final java.util.regex.Pattern PADRAO_NP = java.util.regex.Pattern.compile("(\\d{4})NP0*(\\d+)");

    /**
     * As NPs realizadas de um credor no ano, do maior número para o menor, lendo todas as páginas (espelha
     * {@code buscar_nps_do_credor} de scripts/siafi_core/telas/condh.py). Digita {@code condh}, filtra (Realizado, Credor,
     * Tipo NP, ano) e pesquisa; só lê, nada é gravado no SIAFI. Para, com o texto do SIAFI, se ele responder com mensagem
     * (ER0022 credor não cadastrado, AT0053 sem registro) e também se a lista vier vazia, se alguma linha não for NP ou
     * se a lista passar de {@link #MAXIMO_DE_PAGINAS} páginas. Termina de volta na página 1.
     * <p>FALTA tela real do CONDH por credor com várias linhas e várias páginas (só existem a de erro e a de "página 1
     * de 1"); o fluxo foi verificado no SIAFI real em 14/10/2026 só com a lista de uma página.
     */
    public static List<NpCondh> npsDoCredor(Navegador navegador, String credor, int ano) {
        navegador.digitar("menu.comando", "condh");
        navegador.clicar("menu.botao_ir");
        if (!navegador.aguardarVisivel("condh.filtro.localizar_por_filtros")) {
            throw parou("abrir o CONDH", "O SIAFI não respondeu a tempo");
        }

        navegador.clicar("condh.filtro.localizar_por_filtros");
        navegador.aguardarCarregamento();
        // Realizado primeiro: se redesenhar o formulário, o que foi digitado antes se perderia.
        if (!navegador.marcado("condh.filtro.realizado")) {
            navegador.clicar("condh.filtro.realizado");
            navegador.aguardarCarregamento();
            if (!navegador.marcado("condh.filtro.realizado")) {
                throw parou("preencher os filtros", "A caixa Realizado do CONDH não ficou marcada");
            }
        }
        navegador.preencherConferindo("condh.filtro.credor", credor, true, "CONDH (preencher o credor)");
        navegador.preencherConferindo("condh.filtro.tipo_dh", "NP", false, "CONDH (preencher o tipo de documento)");
        navegador.preencherConferindo("condh.filtro.ano_dh", String.valueOf(ano), true, "CONDH (preencher o ano)");

        navegador.clicar("condh.filtro.botao_pesquisar");
        try {
            if (!navegador.aguardarResultado("condh.lista.linhas")) {
                throw parou("pesquisar", "O SIAFI não respondeu a tempo");
            }
        } catch (ParadaNoSiafiException e) {
            if (semRegistros(e)) {
                throw new ParadaNoSiafiException("CONDH (pesquisar): O CONDH não achou NP realizada do credor no ano " + ano + ".",
                        e.respostaSiafi());
            }
            throw e;
        }

        int total = paginacao(navegador).total();
        if (total > MAXIMO_DE_PAGINAS) {
            throw parou("ler a lista", "A lista do CONDH tem " + total + " páginas (limite: " + MAXIMO_DE_PAGINAS + ")");
        }
        List<NpCondh> nps = new ArrayList<>();
        for (int pagina = 1; pagina <= total; pagina++) {
            irParaPagina(navegador, pagina);
            lerNpsDaPagina(navegador, pagina, nps);
        }
        irParaPagina(navegador, 1);
        List<NpCondh> doAno = new ArrayList<>(nps.stream().filter(np -> np.ano() == ano).toList());
        if (doAno.isEmpty()) {
            throw parou("ler a lista", "A lista do CONDH não trouxe nenhuma NP realizada do ano " + ano);
        }
        doAno.sort(java.util.Comparator.comparingInt(NpCondh::numero).reversed());
        return List.copyOf(doAno);
    }

    /** Lê só as colunas de que a busca precisa (documento, estado e valor); as que não são Realizado são puladas. */
    private static void lerNpsDaPagina(Navegador navegador, int pagina, List<NpCondh> destino) {
        int linhas = navegador.contar("condh.lista.linhas");
        for (int i = 0; i < linhas; i++) {
            String documento = navegador.texto("condh.lista.documento_habil", i).strip();
            String estado = navegador.texto("condh.lista.estado", i).strip();
            String valor = navegador.texto("condh.lista.valor_liquido", i).strip();
            java.util.regex.Matcher np = PADRAO_NP.matcher(documento);
            if (!np.matches()) {
                throw parou("ler a lista", "Linha " + (i + 1) + " da página " + pagina
                        + " sem NP no formato esperado (formato lido: " + forma(documento) + ")");
            }
            if (!"Realizado".equals(estado)) {
                continue;
            }
            java.util.OptionalLong centavos = TelaReader.centavos(valor);
            if (centavos.isEmpty()) {
                throw parou("ler a lista", "Valor da linha " + (i + 1) + " da página " + pagina
                        + " em formato inesperado (" + forma(valor) + ")");
            }
            destino.add(new NpCondh(Integer.parseInt(np.group(2)), Integer.parseInt(np.group(1)), centavos.getAsLong(),
                    pagina, i));
        }
    }

    /** Só o formato (letras viram X, dígitos viram 9), sem expor número nem valor. */
    private static String forma(String texto) {
        String f = texto.replaceAll("[\\p{L}]", "X").replaceAll("\\d", "9");
        return f.length() > 40 ? f.substring(0, 40) : f;
    }

    private static ParadaNoSiafiException parou(String passo, String mensagem) {
        return new ParadaNoSiafiException("CONDH (" + passo + "): " + mensagem, null);
    }

    /** Pesquisa "Documentos Hábeis contendo documento", tipo NE. A tela do CONDH já deve estar aberta. */
    public static void pesquisarPorNE(Navegador navegador, NumeroNE ne) {
        navegador.clicar("condh.filtro.localizar_contendo_documento");
        navegador.aguardarCarregamento();
        navegador.digitar("condh.filtro.ano", String.valueOf(ne.ano()));
        navegador.selecionar("condh.filtro.tipo", "NE");
        navegador.digitar("condh.filtro.numero", String.valueOf(ne.numero()));
        navegador.clicar("condh.filtro.botao_pesquisar");
        navegador.aguardarResultado("condh.lista.linhas");
        if (navegador.contar("condh.lista.linhas") == 0) {
            // Quando o SIAFI não acha nada ele não mostra mensagem (informado pelo usuário): só a lista não aparece.
            // Isso também é o que se vê se o SIAFI demorou, então a v1 para e deixa o usuário conferir.
            throw new ParadaNoSiafiException("O SIAFI não listou nenhuma DH para a " + ne.formatado()
                    + " (quando não acha nada, ele não mostra mensagem). Confira a tela do SIAFI.", null);
        }
    }

    /** Página mostrada pelo paginador do CONDH ("página N de M") e o total de páginas. */
    public record Paginacao(int atual, int total) {}

    /** Mais páginas que isso é pesquisa grande demais para a v1: para em vez de percorrer tudo. */
    public static final int MAXIMO_DE_PAGINAS = 30;
    private static final java.util.regex.Pattern PAGINA =
            java.util.regex.Pattern.compile("PAGINA\\s*(\\d+)\\s*DE\\s*(\\d+)");

    public static Paginacao paginacao(Navegador navegador) {
        if (!navegador.existe("condh.lista.paginador")) {
            return new Paginacao(1, 1);
        }
        String texto = navegador.texto("condh.lista.paginador").strip();
        java.util.regex.Matcher m = PAGINA.matcher(Texto.normalizar(texto));
        if (!m.find()) {
            throw new ParadaNoSiafiException("Não consegui ler o paginador do CONDH (\"página N de M\").", null);
        }
        return new Paginacao(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
    }

    /** Vai à página (a partir de 1) pelo campo "página" e confere no paginador que chegou nela. */
    public static void irParaPagina(Navegador navegador, int pagina) {
        Paginacao antes = paginacao(navegador);
        if (pagina < 1 || pagina > antes.total()) {
            throw new ParadaNoSiafiException("A página " + pagina + " não existe na lista do CONDH (são " + antes.total()
                    + ").", null);
        }
        if (antes.atual() == pagina) {
            return;
        }
        navegador.digitarConferindo("condh.lista.pagina_input", String.valueOf(pagina));
        navegador.clicar("condh.lista.pagina_botao");
        navegador.aguardarCarregamento();
        long fim = System.nanoTime() + java.time.Duration.ofSeconds(8).toNanos();
        while (paginacao(navegador).atual() != pagina && System.nanoTime() < fim) {
            try {
                Thread.sleep(250);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        int chegou = paginacao(navegador).atual();
        if (chegou != pagina) {
            throw new ParadaNoSiafiException("Pedi a página " + pagina + " do CONDH e o paginador mostra a " + chegou + ".",
                    null);
        }
    }

    /** As linhas de cada página da lista (índice 0 = página 1). Termina de volta na página 1. */
    public static List<List<LinhaDh>> lerTodasAsPaginas(Navegador navegador) {
        int total = paginacao(navegador).total();
        if (total > MAXIMO_DE_PAGINAS) {
            throw new ParadaNoSiafiException("A lista do CONDH tem " + total + " páginas (limite da v1: " + MAXIMO_DE_PAGINAS
                    + "). Refine a pesquisa.", null);
        }
        irParaPagina(navegador, 1);
        List<List<LinhaDh>> paginas = new ArrayList<>();
        paginas.add(lerLista(navegador));
        for (int p = 2; p <= total; p++) {
            irParaPagina(navegador, p);
            paginas.add(lerLista(navegador));
        }
        irParaPagina(navegador, 1);
        return List.copyOf(paginas);
    }

    /** Todas as linhas da lista na página atual. Vazia se a tela não tem resultado. */
    public static List<LinhaDh> lerLista(Navegador navegador) {
        // contarExatamente espera só a primeira linha e lê a contagem uma vez (contar() esperava 1,5 s de ausência).
        int linhas = navegador.contarExatamente("condh.lista.linhas", 1);
        List<LinhaDh> lista = new ArrayList<>();
        for (int i = 0; i < linhas; i++) {
            lista.add(new LinhaDh(
                    navegador.texto("condh.lista.ug_emitente", i),
                    navegador.texto("condh.lista.documento_habil", i),
                    navegador.texto("condh.lista.credor", i),
                    navegador.texto("condh.lista.documento_origem", i),
                    navegador.texto("condh.lista.estado", i),
                    navegador.texto("condh.lista.valor_liquido", i),
                    navegador.texto("condh.lista.deducoes", i),
                    navegador.texto("condh.lista.encargos", i)));
        }
        return List.copyOf(lista);
    }

    /**
     * Se o detalhe de uma DH está aberto (em qualquer aba: o número da DH aparece em todas), fecha com Retornar e
     * confere que a lista voltou. Nunca repete a pesquisa sozinha: se a lista não voltou, para.
     */
    public static void voltarParaALista(Navegador navegador) {
        if (navegador.existe("condh.detalhe.numero")) {
            navegador.clicar("condh.detalhe.botao_retornar");
            navegador.aguardarResultado("condh.lista.linhas");
        }
        if (navegador.contarExatamente("condh.lista.linhas", 1) == 0) {
            throw new ParadaNoSiafiException("Depois de Retornar, a lista do CONDH não voltou. Confira a tela do SIAFI.", null);
        }
    }

    /**
     * Volta à lista (se o detalhe de outra DH está aberto), vai à página e abre o detalhe da linha, conferindo antes
     * que a linha ainda mostra {@code documentoHabil}. Se a lista mudou de ordem, para sem abrir nada.
     */
    public static void abrirDetalheConferindo(Navegador navegador, int pagina, int linha, String documentoHabil) {
        voltarParaALista(navegador);
        irParaPagina(navegador, pagina);
        String naLinha = navegador.texto("condh.lista.documento_habil", linha);
        if (!Texto.normalizar(naLinha).equals(Texto.normalizar(documentoHabil))) {
            throw new ParadaNoSiafiException("Depois de Retornar, a linha " + (linha + 1) + " da página " + pagina
                    + " do CONDH mostra " + naLinha + " e eu esperava " + documentoHabil
                    + ". A lista mudou de ordem; não abri nada.", null);
        }
        abrirDetalhe(navegador, linha);
    }

    public static void abrirDetalhe(Navegador navegador, int linha) {
        navegador.clicar("condh.lista.link_detalhe", linha);
        navegador.aguardarResultado("condh.detalhe.observacao");
    }

    public static DetalheDh lerDetalhe(Navegador navegador) {
        if (!navegador.existe("condh.detalhe.observacao")) {
            throw new ParadaNoSiafiException("A tela aberta não é o detalhe de uma DH no CONDH.", null);
        }
        return new DetalheDh(
                navegador.texto("condh.detalhe.numero"),
                navegador.valor("condh.detalhe.observacao"),
                navegador.existe("condh.detalhe.aba_deducao"));
    }

    /**
     * A DH aberta tem a aba Principal Com Orçamento? Algumas NPs não têm (nem o botão da aba). Só confere a presença;
     * a leitura da aba continua em {@link #lerPrincipalComOrcamento}, que para se a aba existe e não abre.
     */
    public static boolean temPrincipalComOrcamento(Navegador navegador) {
        return navegador.existe("condh.principal.situacao") || navegador.existe("condh.detalhe.aba_principal");
    }

    /**
     * Lê o Código de Recolhimento DARF e a Natureza de Rendimento da aba Dedução da DH aberta (só leitura). O botão da aba
     * fica desabilitado quando ela já está selecionada: só clica se o conteúdo não está na página.
     */
    public static DeducaoDarf lerDeducao(Navegador navegador) {
        if (!navegador.existe("condh.deducao.codigo")) {
            if (!navegador.existe("condh.detalhe.aba_deducao")) {
                throw new ParadaNoSiafiException("A DH aberta no CONDH não tem a aba Dedução.", null);
            }
            navegador.clicar("condh.detalhe.aba_deducao");
            navegador.aguardarResultado("condh.deducao.codigo");
        }
        return new DeducaoDarf(navegador.texto("condh.deducao.codigo").strip(),
                navegador.texto("condh.deducao.natureza").strip());
    }

    /** Lê a aba Principal Com Orçamento da DH aberta. Se a aba não está selecionada, clica nela (só leitura). */
    public static PrincipalOrcamento lerPrincipalComOrcamento(Navegador navegador) {
        // O botão da aba fica desabilitado quando ela já está selecionada: só clica se o conteúdo não está na página.
        if (!navegador.existe("condh.principal.situacao")) {
            navegador.clicar("condh.detalhe.aba_principal");
            navegador.aguardarResultado("condh.principal.situacao");
        }
        int itens = navegador.contar("condh.principal.itens");
        if (itens == 0) {
            throw new ParadaNoSiafiException("Não encontrei itens de empenho na aba Principal Com Orçamento da DH.", null);
        }
        List<ItemEmpenho> lista = new ArrayList<>();
        for (int i = 0; i < itens; i++) {
            lista.add(new ItemEmpenho(
                    navegador.texto("condh.principal.empenho", i),
                    navegador.texto("condh.principal.subelemento", i),
                    navegador.texto("condh.principal.liquidado", i)));
        }
        return new PrincipalOrcamento(
                navegador.texto("condh.principal.situacao"),
                navegador.texto("condh.principal.tem_contrato"),
                List.copyOf(lista));
    }
}
