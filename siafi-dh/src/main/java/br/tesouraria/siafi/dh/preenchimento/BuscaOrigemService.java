package br.tesouraria.siafi.dh.preenchimento;

import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.telas.CondhReader;
import br.tesouraria.siafi.core.telas.LinhaDh;
import br.tesouraria.siafi.core.texto.Texto;
import br.tesouraria.siafi.dh.catalogo.CatalogoNpService;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;
import br.tesouraria.siafi.dh.catalogo.NpCatalogoRepository;
import br.tesouraria.siafi.dh.regras.Avaliacao;
import br.tesouraria.siafi.dh.regras.MotivosDeOrigem;
import br.tesouraria.siafi.dh.regras.RegraDeOrigem;
import br.tesouraria.siafi.dh.regras.SelecaoOrigem;
import br.tesouraria.siafi.dh.regras.SelecaoOrigem.Candidata;
import br.tesouraria.siafi.dh.regras.TipoDespesa;

import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Acha, no CONDH, a NP Optante do credor para o "Copiar de"; se o credor não tem nenhuma aceita, procura entre as NPs
 * de qualquer credor (filtro Tipo NP). Só lê; nada é gravado no SIAFI.
 * <p>Além da regra de Optante, a origem precisa ter um único item no Principal Com Orçamento (a v1 só copia DH de um
 * item): a aba é lida no próprio detalhe do CONDH, antes do "Copiar de". Entre as aceitas, a de situação do mesmo
 * tipo de despesa da NE vem primeiro; as de outro tipo ficam de reserva e só são oferecidas se nenhuma do mesmo tipo
 * servir. O catálogo de NPs (banco local) evita abrir de novo NPs já lidas; a NP oferecida é sempre conferida de novo
 * no SIAFI.
 */
public final class BuscaOrigemService {
    /**
     * {@code outroCredor}: a NP é de um credor diferente do pedido (favorecido e dados bancários virão do outro).
     * {@code detalhe}: situação e tipo de despesa da NP, para o usuário (vazio se não foi lido).
     */
    public record Origem(String numeroDh, List<String> avisos, boolean outroCredor, String detalhe) {
        public Origem(String numeroDh, List<String> avisos, boolean outroCredor) {
            this(numeroDh, avisos, outroCredor, "");
        }
    }

    /**
     * O tipo de despesa da NE (nulo = sem preferência), o catálogo da UG logada e a regra de origem (nulo = Optante).
     * Sem UG conhecida o catálogo não é usado: o mesmo número de NP existe em UGs diferentes.
     */
    public record Contexto(TipoDespesa tipo, NpCatalogoRepository catalogo, String ug, Clock relogio,
                           RegraDeOrigem regra) {
        public static final Contexto NENHUM = new Contexto(null, null, "", Clock.systemDefaultZone());

        /** Com a regra de Optante (o padrão de antes da regra Não Optante). */
        public Contexto(TipoDespesa tipo, NpCatalogoRepository catalogo, String ug, Clock relogio) {
            this(tipo, catalogo, ug, relogio, null);
        }

        public Contexto {
            ug = ug == null ? "" : ug.strip();
            if (catalogo == null || ug.isEmpty()) {
                catalogo = NpCatalogoRepository.semBanco();
            }
            if (relogio == null) {
                relogio = Clock.systemDefaultZone();
            }
            if (regra == null) {
                regra = RegraDeOrigem.OPTANTE;
            }
        }
    }

    /** Quando nenhuma NP serve nem entre as de qualquer credor (com o rótulo da regra, para o usuário). */
    static String semOrigem(String rotulo) {
        return " Nenhuma NP " + rotulo + " serviu como origem, nem entre as do credor nem entre as de"
                + " outros credores. Nada foi preenchido.";
    }

    /** A mensagem da Optante, como sempre foi. */
    static final String SEM_ORIGEM = semOrigem("Optante");

    /** Quantas NPs do catálogo (de outros credores) são conferidas no SIAFI antes de voltar a percorrer as páginas. */
    static final int MAXIMO_DO_CATALOGO = 10;

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** O número da DH informada ("2026NP000555" ou só "555"): a sequência que a lista do CONDH mostra. */
    private static final Pattern SEQUENCIA_INFORMADA = Pattern.compile("(?:\\d{4}NP)?0*(\\d{1,6})");

    private BuscaOrigemService() {}

    public static Origem achar(Navegador navegador, String cnpj) {
        return achar(navegador, cnpj, ConfirmadorOrigem.SEMPRE_USAR);
    }

    public static Origem achar(Navegador navegador, String cnpj, ConfirmadorOrigem confirmador) {
        return achar(navegador, cnpj, confirmador, Contexto.NENHUM);
    }

    /**
     * {@code confirmador} decide sobre cada origem aceita pela regra: USAR encerra a busca, PROXIMA segue para a próxima
     * NP (a recusada vira aviso) e CANCELAR lança {@link CanceladoPeloUsuarioException}. Primeiro as NPs do credor; se nenhuma
     * serve, as NPs de qualquer credor (as do catálogo primeiro, depois página por página).
     */
    public static Origem achar(Navegador navegador, String cnpj, ConfirmadorOrigem confirmador, Contexto contexto) {
        return new Busca(navegador, confirmador, contexto).achar(cnpj);
    }

    /**
     * Confere, no CONDH e só com leitura, a DH de origem que o usuário informou (Não Optante). Procura a NP pelo número, entre as NPs
     * realizadas do {@code ano} e aplica a {@code regra} ao detalhe. Vazio se a DH serve; recusa = {@link ParadaNoSiafiException}
     * com todos os motivos. Nada é gravado no SIAFI.
     */
    public static List<String> conferirInformada(Navegador navegador, String numeroDh, int ano, RegraDeOrigem regra) {
        return conferirInformada(navegador, numeroDh, ano, regra, null, "");
    }

    /**
     * Como a anterior, com o catálogo de NPs da {@code ug}: se ele já conhece o estado da NP (Realizado), o detalhe que o
     * SIAFI abre direto na pesquisa pelo número é usado como está, sem apertar Retornar. Sem o estado no banco, aperta
     * Retornar e lê o estado na lista da própria NP.
     */
    public static List<String> conferirInformada(Navegador navegador, String numeroDh, int ano, RegraDeOrigem regra,
                                                 NpCatalogoRepository catalogo, String ug) {
        return conferirInformada(navegador, numeroDh, ano, regra, catalogo, ug, "");
    }

    /**
     * Como a anterior; {@code credorExigido} (14 dígitos) não vazio exige que a NP seja desse credor (o Não Optante com Código
     * DARF ou Natureza vazios usa os da NP de origem, que só valem se ela for do mesmo CNPJ do pedido). Outro credor = recusa.
     */
    public static List<String> conferirInformada(Navegador navegador, String numeroDh, int ano, RegraDeOrigem regra,
                                                 NpCatalogoRepository catalogo, String ug, String credorExigido) {
        String numero = numeroDh == null ? "" : numeroDh.strip();
        Matcher m = SEQUENCIA_INFORMADA.matcher(numero);
        if (!m.matches()) {
            throw new ParadaNoSiafiException("A DH de origem \"" + numero + "\" não tem o formato 2026NP000555. Nada foi preenchido.",
                    null);
        }
        long sequencia = Long.parseLong(m.group(1));
        navegador.irPara("condh");
        Optional<NpCatalogada> conhecida = catalogoConhece(catalogo, ug, numero);
        if (conhecida.isPresent() && CondhReader.pesquisarNpPorNumero(navegador, ano, sequencia, true, false)
                == CondhReader.Resultado.DETALHE) {
            NpCatalogada np = conhecida.get();
            LinhaDh linha = new LinhaDh("", np.np(), np.credor(), "", np.estado(), np.valorLiquido(), np.deducoes(),
                    np.encargos());
            Candidata candidata = new Candidata(1, 0, linha, ano, sequencia);
            return decidirInformada(candidata, c -> CatalogoNpService.lerAberta(navegador, ug, linha,
                    Clock.systemDefaultZone()), regra, numero, credorExigido);
        }
        // O próprio filtro Número do CONDH (ao lado de Tipo) traz só essa NP: sem varrer páginas.
        Optional<Candidata> achada = Optional.empty();
        if (CondhReader.pesquisarNps(navegador, ano, sequencia)) {
            achada = procurarInformada(SelecaoOrigem.candidatasDaPagina(1, CondhReader.lerLista(navegador)), ano, sequencia);
        }
        boolean semFiltroRealizado = false;
        if (achada.isEmpty()) {
            // Só leitura: procura a mesma NP sem a caixa Realizado, para a recusa dizer o estado dela em vez de "não achei".
            semFiltroRealizado = true;
            if (CondhReader.pesquisarNps(navegador, ano, sequencia, false)) {
                achada = procurarInformada(SelecaoOrigem.candidatasDaPagina(1, CondhReader.lerLista(navegador)), ano, sequencia);
            }
        }
        if (achada.isPresent()) {
            // Abre o detalhe do mesmo jeito que a busca por CNPJ (só leitura: detalhe e aba Principal Com Orçamento).
            BuscaOrigemService.Abridor abridor = c -> {
                CondhReader.abrirDetalheConferindo(navegador, c.pagina(), c.linha(), c.dh().documentoHabil());
                return CatalogoNpService.lerAberta(navegador, "", c.dh(), Clock.systemDefaultZone());
            };
            return decidirInformada(achada.get(), abridor, regra, numero, credorExigido);
        }
        throw naoAchada(numero, ano, semFiltroRealizado);
    }

    /** A NP no catálogo, só se ele guarda o estado Realizado dela (o banco nunca atrapalha: falha = desconhecida). */
    private static Optional<NpCatalogada> catalogoConhece(NpCatalogoRepository catalogo, String ug, String numero) {
        if (catalogo == null || ug == null || ug.isBlank()) {
            return Optional.empty();
        }
        try {
            return catalogo.np(ug, Texto.normalizar(numero))
                    .filter(np -> "REALIZADO".equals(Texto.normalizar(np.estado())));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private static ParadaNoSiafiException naoAchada(String numero, int ano, boolean tambemSemFiltro) {
        return new ParadaNoSiafiException("A DH de origem " + numero + " não está entre as NPs " + (tambemSemFiltro ? "" : "realizadas ")
                + "de " + ano + " do CONDH" + (tambemSemFiltro ? " (procurei também sem o filtro Realizado)" : "") + ". Confira o número. Se a NP ainda não está no estado Realizado, a ferramenta não a enxerga como origem:"
                + " deixe a DH de origem em branco para ela buscar outra do mesmo CNPJ."
                + " Nada foi preenchido.", null);
    }

    /** A NP do {@code ano} e da {@code sequencia} entre as candidatas (vazio se não está na lista). */
    static Optional<Candidata> procurarInformada(List<Candidata> candidatas, int ano, long sequencia) {
        return candidatas.stream().filter(c -> c.ano() == ano && c.sequencia() == sequencia).findFirst();
    }

    /**
     * Aplica a regra à DH informada, já aberta pelo {@code abridor}, e junta a ela o motivo de itens do Principal (a v1 só
     * copia DH de um item). Lista todos os motivos numa única recusa. Devolve os avisos (hoje, nenhum) se a DH serve.
     */
    static List<String> decidirInformada(Candidata candidata, Abridor abridor, RegraDeOrigem regra, String numero) {
        return decidirInformada(candidata, abridor, regra, numero, "");
    }

    static List<String> decidirInformada(Candidata candidata, Abridor abridor, RegraDeOrigem regra, String numero,
                                         String credorExigido) {
        CatalogoNpService.Lida lida = abridor.abrir(candidata);
        Avaliacao daRegra = regra.avaliar(candidata.dh(), lida.detalhe());
        List<String> motivos = new ArrayList<>(daRegra.motivos());
        motivoDeItens(lida.np().itens()).ifPresent(motivos::add);
        if (!daRegra.aceita() || !motivos.isEmpty()) {
            throw new ParadaNoSiafiException("A DH de origem informada " + numero + " não serve como origem " + regra.rotulo()
                    + ": " + String.join(" ", motivos) + " Nada foi preenchido.", null);
        }
        if (credorExigido != null && !credorExigido.isBlank() && !credorExigido.equals(lida.np().credor())) {
            throw new ParadaNoSiafiException("A DH de origem informada " + numero + " é de outro CNPJ. Com o Código de"
                    + " Recolhimento ou a Natureza de Rendimento vazios, a ferramenta usa os da NP de origem, e isso só vale para"
                    + " uma NP do mesmo CNPJ do pedido. Informe o Código e a Natureza, ou escolha uma origem do mesmo CNPJ."
                    + " Nada foi preenchido.", null);
        }
        return List.of();
    }

    static boolean aceitar(ConfirmadorOrigem confirmador, Origem origem) {
        return switch (confirmador.decidir(origem)) {
            case USAR -> true;
            case PROXIMA -> false;
            case CANCELAR -> throw new CanceladoPeloUsuarioException();
        };
    }

    /** A NP tem o mesmo tipo de despesa da NE? Sem tipo conhecido, qualquer situação serve. */
    static boolean mesmoTipo(TipoDespesa tipo, String situacao) {
        return tipo == null || Texto.normalizar(situacao == null ? "" : situacao).startsWith(tipo.situacao());
    }

    /** Motivo de recusa pelo número de itens do Principal Com Orçamento; vazio se é um só. */
    public static Optional<String> motivoDeItens(int itens) {
        return MotivosDeOrigem.motivoDeItens(itens);
    }

    /** O que se diz ao usuário sobre a situação da NP oferecida. */
    static String detalhe(TipoDespesa tipo, String situacao) {
        if (situacao == null || situacao.isBlank()) {
            return "";
        }
        String base = "Situação " + situacao.strip() + ", 1 item no Principal Com Orçamento";
        if (tipo == null) {
            return base + ".";
        }
        if (mesmoTipo(tipo, situacao)) {
            return base + ", do mesmo tipo de despesa da NE (" + tipo + ").";
        }
        return base + ": outro tipo de despesa (a NE é " + tipo + ", situação " + tipo.situacao()
                + "). A situação será conferida e corrigida no Principal Com Orçamento.";
    }

    /**
     * Os motivos de recusa que o catálogo já sabe da Optante (Observação, aba Dedução, itens), sem abrir o detalhe.
     * Público porque a {@link RegraDeOrigem#OPTANTE} delega aqui.
     */
    public static List<String> motivosDoCatalogo(NpCatalogada np) {
        return MotivosDeOrigem.motivosDoCatalogo(np);
    }

    /** Abre o detalhe da candidata no CONDH e o lê (os testes trocam por telas montadas em memória). */
    interface Abridor {
        CatalogoNpService.Lida abrir(Candidata candidata);
    }

    /**
     * Só a escolha entre candidatas já listadas (sem pesquisar no CONDH), com o abridor dado: para os testes da
     * preferência por tipo de despesa e do catálogo. Devolve o número da NP aceita, se houver.
     */
    static Optional<Origem> escolherEntre(List<Candidata> ordem, ConfirmadorOrigem confirmador, Contexto contexto,
                                          Abridor abridor) {
        Busca busca = new Busca(null, confirmador, contexto, abridor);
        return busca.escolher(ordem, false).map(a -> busca.origem(a, false));
    }

    /** Uma candidata avaliada: {@code doCatalogo} = sem abrir o detalhe agora (precisa ser conferida antes de oferecer). */
    private record Avaliada(Candidata candidata, Avaliacao avaliacao, String situacao, boolean doCatalogo) {
        String numero() {
            return candidata.dh().documentoHabil();
        }
    }

    /** Uma busca: guarda os avisos e as NPs que o usuário já recusou, para não oferecê-las de novo. */
    private static final class Busca {
        private final Navegador navegador;
        private final ConfirmadorOrigem confirmador;
        private final Contexto contexto;
        private final List<String> avisos = new ArrayList<>();
        private final Set<String> jaVistas = new HashSet<>();

        private final Abridor abridor;

        Busca(Navegador navegador, ConfirmadorOrigem confirmador, Contexto contexto) {
            this(navegador, confirmador, contexto, null);
        }

        Busca(Navegador navegador, ConfirmadorOrigem confirmador, Contexto contexto, Abridor abridor) {
            this.navegador = navegador;
            this.confirmador = confirmador;
            this.contexto = contexto == null ? Contexto.NENHUM : contexto;
            this.abridor = abridor != null ? abridor : candidata -> {
                CondhReader.abrirDetalheConferindo(navegador, candidata.pagina(), candidata.linha(),
                        candidata.dh().documentoHabil());
                return CatalogoNpService.lerAberta(navegador, this.contexto.ug(), candidata.dh(), this.contexto.relogio());
            };
        }

        private void dizer(String texto) {
            if (navegador != null) {
                System.out.println(texto);
            }
            confirmador.andamento(texto);
        }

        /** "Optante" ou "Não Optante", conforme a regra do contexto (as mensagens são as mesmas nos dois casos). */
        private String rotulo() {
            return contexto.regra().rotulo();
        }

        Origem achar(String cnpj) {
            dizer("Pesquisando no CONDH as DHs do credor...");
            navegador.irPara("condh");
            String motivo;
            if (CondhReader.pesquisarPorCredor(navegador, cnpj)) {
                List<Candidata> ordem = SelecaoOrigem.candidatasEmOrdemPaginadas(CondhReader.lerTodasAsPaginas(navegador));
                Optional<Avaliada> escolha = escolher(ordem, false);
                if (escolha.isPresent()) {
                    return origem(escolha.get(), false);
                }
                motivo = "O credor tem DH no CONDH, mas nenhuma NP " + rotulo() + " serviu como origem.";
            } else {
                motivo = "O credor informado não tem nenhuma DH listada no CONDH.";
                avisos.add(motivo);
            }
            if (!confirmador.autorizarOutroCredor(motivo)) {
                throw new CanceladoPeloUsuarioException();
            }

            avisos.add("Nenhuma NP " + rotulo() + " do credor serviu: procurando entre as NPs de outros credores. A NP escolhida"
                    + " trará o favorecido e os dados bancários do outro credor.");
            Optional<Avaliada> doCatalogo = escolherDoCatalogo(cnpj);
            if (doCatalogo.isPresent()) {
                return origem(doCatalogo.get(), true);
            }
            navegador.irPara("condh");
            if (!CondhReader.pesquisarNps(navegador)) {
                throw new ParadaNoSiafiException("O CONDH não listou nenhuma NP." + semOrigem(rotulo()), null);
            }
            Optional<Avaliada> escolha = escolherSobDemanda();
            if (escolha.isEmpty()) {
                throw new ParadaNoSiafiException("Nenhuma NP " + rotulo() + " restou como origem." + semOrigem(rotulo()), null);
            }
            return origem(escolha.get(), true);
        }

        private Origem origem(Avaliada a, boolean outroCredor) {
            return new Origem(a.numero(), List.copyOf(avisos), outroCredor, detalhe(contexto.tipo(), a.situacao()));
        }

        /**
         * Busca de qualquer credor pelo catálogo: as Optantes de um item de outros credores, do mesmo tipo de despesa
         * primeiro. Cada uma é pesquisada pelo credor dela no CONDH e conferida no SIAFI antes de ser oferecida.
         */
        private Optional<Avaliada> escolherDoCatalogo(String cnpj) {
            List<NpCatalogada> nps = new ArrayList<>(lerCatalogo());
            nps.removeIf(np -> np.credor().equals(cnpj) || jaVistas.contains(np.np()));
            if (nps.isEmpty()) {
                return Optional.empty();
            }
            nps.sort(Comparator.comparing((NpCatalogada np) -> !mesmoTipo(contexto.tipo(), np.situacao())));
            List<NpCatalogada> tentar = nps.subList(0, Math.min(MAXIMO_DO_CATALOGO, nps.size()));
            dizer("O catálogo de NPs tem " + nps.size() + " NP(s) " + rotulo() + "(s) de outros credores; confiro no SIAFI "
                    + tentar.size() + " delas, a mais adequada primeiro, antes de oferecer.");
            for (NpCatalogada np : tentar) {
                jaVistas.add(np.np());
                navegador.irPara("condh");
                if (!CondhReader.pesquisarPorCredor(navegador, np.credor())) {
                    avisos.add("A " + np.np() + " do catálogo não apareceu mais no CONDH.");
                    continue;
                }
                Optional<Candidata> achada = SelecaoOrigem.candidatasEmOrdemPaginadas(CondhReader.lerTodasAsPaginas(navegador))
                        .stream().filter(c -> Texto.normalizar(c.dh().documentoHabil()).equals(np.np())).findFirst();
                if (achada.isEmpty()) {
                    avisos.add("A " + np.np() + " do catálogo não apareceu mais na lista do credor dela no CONDH.");
                    continue;
                }
                Avaliacao daLista = contexto.regra().avaliarLista(achada.get().dh());
                Avaliada a = daLista.aceita() ? aoVivo(achada.get())
                        : new Avaliada(achada.get(), daLista, "", false);
                if (!a.avaliacao().aceita()) {
                    recusada(a);
                    continue;
                }
                if (oferecer(a, true)) {
                    return Optional.of(a);
                }
            }
            return Optional.empty();
        }

        /**
         * Busca de qualquer credor: a lista tem centenas de NPs. Lê uma página por vez, começando pela das NPs mais novas
         * (a última, se a lista é crescente), e para na primeira NP que você aceitar. Páginas além do limite sem achar
         * nada: para.
         */
        private Optional<Avaliada> escolherSobDemanda() {
            int total = CondhReader.paginacao(navegador).total();
            boolean crescente = true;
            if (total > 1) {
                CondhReader.irParaPagina(navegador, 1);
                List<Candidata> primeira = SelecaoOrigem.candidatasDaPagina(1, CondhReader.lerLista(navegador));
                CondhReader.irParaPagina(navegador, total);
                List<Candidata> ultima = SelecaoOrigem.candidatasDaPagina(total, CondhReader.lerLista(navegador));
                if (!primeira.isEmpty() && !ultima.isEmpty()) {
                    Candidata a = primeira.get(0);
                    Candidata b = ultima.get(0);
                    crescente = b.ano() > a.ano() || (b.ano() == a.ano() && b.sequencia() >= a.sequencia());
                }
            }
            dizer("A lista de NPs de qualquer credor tem " + total + " página(s); leio uma por vez, "
                    + (crescente ? "da última para a primeira" : "da primeira para a última")
                    + " (NPs mais novas primeiro), e paro na primeira que você aceitar.");
            int lidas = 0;
            for (int i = 0; i < total; i++) {
                int pagina = crescente ? total - i : i + 1;
                if (lidas == CondhReader.MAXIMO_DE_PAGINAS) {
                    throw new ParadaNoSiafiException("Percorri " + lidas + " páginas do CONDH sem achar uma NP " + rotulo() + " que servisse"
                            + " (limite da v1). Nada foi preenchido.", null);
                }
                CondhReader.voltarParaALista(navegador);
                CondhReader.irParaPagina(navegador, pagina);
                lidas++;
                List<Candidata> ordem = SelecaoOrigem.candidatasDaPagina(pagina, CondhReader.lerLista(navegador));
                dizer("Página " + pagina + " de " + total + ": " + ordem.size() + " NP(s).");
                Optional<Avaliada> escolha = escolher(ordem, true);
                if (escolha.isPresent()) {
                    return escolha;
                }
            }
            return Optional.empty();
        }

        /**
         * Avalia as candidatas da mais nova para a mais antiga. A primeira aceita do mesmo tipo de despesa é oferecida;
         * as aceitas de outro tipo ficam de reserva e são oferecidas, da mais nova para a mais antiga, só no fim.
         */
        private Optional<Avaliada> escolher(List<Candidata> ordem, boolean outroCredor) {
            // Os avisos (recusadas pela regra ou por você) acumulam em "avisos" na hora, para aparecerem antes da pergunta.
            dizer("Candidatas a origem: " + ordem.size() + " NP(s), da mais nova para a mais antiga."
                    + " Cada uma que o catálogo não conhece é aberta e fechada com Retornar.");
            List<Avaliada> reservas = new ArrayList<>();
            int posicao = 0;
            for (Candidata candidata : ordem) {
                posicao++;
                String numero = Texto.normalizar(candidata.dh().documentoHabil());
                if (!jaVistas.add(numero)) {
                    continue;
                }
                dizer("Avaliando " + candidata.dh().documentoHabil() + " (" + posicao + " de " + ordem.size() + ")...");
                Avaliada a = avaliar(candidata);
                if (!a.avaliacao().aceita()) {
                    recusada(a);
                    continue;
                }
                if (!mesmoTipo(contexto.tipo(), a.situacao())) {
                    reservas.add(a);
                    dizer("  A " + a.numero() + " é " + rotulo() + ", mas tem a situação " + a.situacao()
                            + " (outro tipo de despesa): fica de reserva.");
                    continue;
                }
                Optional<Avaliada> oferecida = conferirEOferecer(a, outroCredor);
                if (oferecida.isPresent()) {
                    return oferecida;
                }
            }
            if (!reservas.isEmpty()) {
                avisos.add("Nenhuma NP " + rotulo() + " avaliada tem a situação do mesmo tipo de despesa da NE ("
                        + contexto.tipo() + ", " + contexto.tipo().situacao() + "); ofereço as de outro tipo, da mais nova"
                        + " para a mais antiga.");
            }
            for (Avaliada reserva : reservas) {
                Optional<Avaliada> oferecida = conferirEOferecer(reserva, outroCredor);
                if (oferecida.isPresent()) {
                    return oferecida;
                }
            }
            return Optional.empty();
        }

        /** A aceita pelo catálogo é conferida no SIAFI antes de ser oferecida (é a que vai ser copiada). */
        private Optional<Avaliada> conferirEOferecer(Avaliada a, boolean outroCredor) {
            if (a.doCatalogo()) {
                dizer("  Conferindo no SIAFI a " + a.numero() + ", aceita pelo catálogo de NPs...");
                a = aoVivo(a.candidata());
                if (!a.avaliacao().aceita()) {
                    recusada(a);
                    return Optional.empty();
                }
            }
            return oferecer(a, outroCredor) ? Optional.of(a) : Optional.empty();
        }

        private boolean oferecer(Avaliada a, boolean outroCredor) {
            boolean usar = aceitar(confirmador, new Origem(a.numero(), List.copyOf(avisos), outroCredor,
                    detalhe(contexto.tipo(), a.situacao())));
            if (!usar) {
                avisos.add("A " + a.numero() + " foi recusada por você como origem.");
            }
            return usar;
        }

        private void recusada(Avaliada a) {
            String motivo = "A " + a.numero() + " foi recusada como origem: " + String.join(" ", a.avaliacao().motivos());
            avisos.add(motivo);
            dizer("  " + motivo);
        }

        /** A lista do CONDH (lida agora) primeiro; depois o catálogo; só sem catálogo abre o detalhe. */
        private Avaliada avaliar(Candidata candidata) {
            Avaliacao daLista = contexto.regra().avaliarLista(candidata.dh());
            if (!daLista.aceita()) {
                return new Avaliada(candidata, daLista, "", false);
            }
            Optional<NpCatalogada> conhecida = lerCatalogo(Texto.normalizar(candidata.dh().documentoHabil()));
            if (conhecida.isPresent()) {
                List<String> motivos = contexto.regra().motivosDoCatalogo(conhecida.get());
                return new Avaliada(candidata, new Avaliacao(motivos.isEmpty(), motivos), conhecida.get().situacao(),
                        true);
            }
            return aoVivo(candidata);
        }

        /** Abre o detalhe e a aba Principal Com Orçamento (só leitura), guarda no catálogo e aplica a regra. */
        private Avaliada aoVivo(Candidata candidata) {
            CatalogoNpService.Lida lida = abridor.abrir(candidata);
            guardar(lida.np());
            Avaliacao daRegra = contexto.regra().avaliar(candidata.dh(), lida.detalhe());
            List<String> motivos = new ArrayList<>(daRegra.motivos());
            motivoDeItens(lida.np().itens()).ifPresent(motivos::add);
            return new Avaliada(candidata, new Avaliacao(motivos.isEmpty(), List.copyOf(motivos)),
                    lida.np().situacao(), false);
        }

        // O catálogo nunca atrapalha a busca: se o banco falhar, segue como sem catálogo.
        private Optional<NpCatalogada> lerCatalogo(String numero) {
            try {
                return contexto.catalogo().np(contexto.ug(), numero);
            } catch (RuntimeException e) {
                return Optional.empty();
            }
        }

        /** As NPs do catálogo que podem servir de origem pela regra do contexto (Optante ou Não Optante). */
        private List<NpCatalogada> lerCatalogo() {
            try {
                return contexto.regra() == RegraDeOrigem.NAO_OPTANTE
                        ? contexto.catalogo().naoOptantesDeUmItem(contexto.ug())
                        : contexto.catalogo().optantesDeUmItem(contexto.ug());
            } catch (RuntimeException e) {
                return List.of();
            }
        }

        private void guardar(NpCatalogada np) {
            try {
                contexto.catalogo().salvar(np);
            } catch (RuntimeException e) {
                // sem catálogo desta vez
            }
        }
    }
}
