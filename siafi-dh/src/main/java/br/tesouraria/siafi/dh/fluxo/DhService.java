package br.tesouraria.siafi.dh.fluxo;

import java.math.BigDecimal;
import br.tesouraria.siafi.dh.LinhaPco;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.Apelido;
import br.tesouraria.siafi.core.calendario.Feriados;
import br.tesouraria.siafi.core.calendario.FeriadosAusentesException;
import br.tesouraria.siafi.dh.NumeroDocOrigem;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.regras.RegraDeOrigem;
import br.tesouraria.siafi.dh.regras.TipoDespesaRule;
import br.tesouraria.siafi.dh.regras.TipoDespesa;
import br.tesouraria.siafi.dh.Vencimento;
import br.tesouraria.siafi.core.telas.ConneReader;
import br.tesouraria.siafi.core.telas.UgReader;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.dh.regras.SubelementoRule;
import br.tesouraria.siafi.dh.catalogo.NpCatalogoRepository;
import br.tesouraria.siafi.dh.preenchimento.BuscaOrigemService;
import br.tesouraria.siafi.dh.preenchimento.CanceladoPeloUsuarioException;
import br.tesouraria.siafi.dh.preenchimento.ConfirmadorOrigem;
import br.tesouraria.siafi.dh.preenchimento.PreenchimentoDhService;
import br.tesouraria.siafi.dh.preenchimento.ResultadoTela;

import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * O fluxo de uma DH sem tela: {@link #conferir} só lê (CONNE, tipo de despesa, origem) e devolve o resumo;
 * {@link #preencher} escreve no incdh até o Confirmar do Pré-Doc. Nunca clica em Verificar Consistência, Salvar
 * Rascunho nem Registrar. O terminal e a janela usam esta mesma classe.
 */
public final class DhService {
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** Aviso fixo do Não Optante: a aba Dedução é conferida e sobrescrita no Preencher (os avisos reais saem lá). */
    static final String AVISO_DEDUCAO = "Código, Natureza e Recolhedor da aba Dedução serão conferidos e, se diferentes do "
            + "pedido, sobrescritos (você vê o aviso na tela Dedução).";
    static final String RECUSA_DEDUCAO_DE_OUTRO_CNPJ = "A NP de origem escolhida é de outro CNPJ. Com o Código de Recolhimento ou a"
            + " Natureza de Rendimento vazios, a ferramenta usa os da NP de origem, e isso só vale para uma NP do mesmo CNPJ"
            + " do pedido. Informe o Código e a Natureza, ou escolha uma origem do mesmo CNPJ. Nada foi preenchido.";
    static final String RECUSA_NAO_OPTANTE_ELEMENTO = "Não Optante só é suportado para os elementos 30, 52, 35, 39 e 40.";

    /** Leitura da NE no CONNE; a produção navega até o detalhe da NE antes de ler. */
    public interface LeitorNe {
        ConneReader.DadosNE ler(NumeroNE ne);

        String natureza();

        /** O favorecido da NE aberta no CONNE; vazio se não deu para ler. */
        default Optional<ConneReader.Favorecido> favorecido() {
            return Optional.empty();
        }

        /** O Tipo da NE aberta no CONNE (Ordinário, Global, Estimativo); vazio se não deu para ler. */
        default Optional<ConneReader.TipoNe> tipoDaNe() {
            return Optional.empty();
        }

        /** A UG em que o usuário está logado (cabeçalho do SIAFI); vazio se não deu para ler. */
        default Optional<String> ugLogada() {
            return Optional.empty();
        }
    }

    public interface LocalizadorOrigem {
        BuscaOrigemService.Origem achar(String cnpj, ConfirmadorOrigem confirmador);

        /** Com o tipo de despesa da NE (nulo = sem preferência) e a UG logada (chave do catálogo de NPs). */
        default BuscaOrigemService.Origem achar(String cnpj, TipoDespesa tipo, String ug, ConfirmadorOrigem confirmador) {
            return achar(cnpj, confirmador);
        }

        /**
         * Com a regra de origem (Optante ou Não Optante). Implementações antigas só conhecem a Optante: para a Não
         * Optante, sem a implementação própria, a busca para em vez de procurar a DH errada.
         */
        default BuscaOrigemService.Origem achar(String cnpj, TipoDespesa tipo, String ug, RegraDeOrigem regra,
                                                ConfirmadorOrigem confirmador) {
            if (regra != RegraDeOrigem.OPTANTE) {
                throw new IllegalStateException("A busca de origem Não Optante não está ligada neste localizador.");
            }
            return achar(cnpj, tipo, ug, confirmador);
        }

        /**
         * A DH de origem informada pelo usuário, no Não Optante (sem busca por CNPJ): conferida no CONDH, só leitura, pela
         * regra. Devolve os avisos; recusa = ParadaNoSiafiException com todos os motivos. Sem implementação própria, não
         * confere nada (só a produção liga a conferência).
         */
        default List<String> conferirInformada(String numeroDh, int ano, RegraDeOrigem regra) {
            return List.of();
        }

        /** Como a anterior, com a UG logada (para consultar o catálogo de NPs). Padrão: ignora a UG. */
        default List<String> conferirInformada(String numeroDh, int ano, RegraDeOrigem regra, String ug) {
            return conferirInformada(numeroDh, ano, regra);
        }

        /**
         * Como a anterior; {@code credorExigido} não vazio recusa a NP se ela não for desse credor (Não Optante com Código DARF
         * ou Natureza vazios). Padrão: ignora o credor.
         */
        default List<String> conferirInformada(String numeroDh, int ano, RegraDeOrigem regra, String ug, String credorExigido) {
            return conferirInformada(numeroDh, ano, regra, ug);
        }
    }

    /** A UG do SIAFI (Fase C): garantir a da nota, com a confirmação do usuário, e ler a atual. */
    public interface UgDoSiafi {
        void garantir(String ugDesejada, br.tesouraria.siafi.core.telas.GarantirUg.ConfirmacaoDeUg confirmacao);

        /** A UG do cabeçalho do SIAFI agora (vazio se não deu para ler). */
        String atual();

        /** Para os fluxos construídos sem a troca (testes antigos): só vale com "UG da nota" vazia. */
        UgDoSiafi NENHUM = new UgDoSiafi() {
            @Override public void garantir(String ugDesejada, br.tesouraria.siafi.core.telas.GarantirUg.ConfirmacaoDeUg c) {
                throw new IllegalStateException("a troca de UG não foi ligada neste fluxo");
            }

            @Override public String atual() {
                throw new IllegalStateException("a troca de UG não foi ligada neste fluxo");
            }
        };
    }

    public interface Preenchimento {
        List<ResultadoTela> preencher(PedidoDh pedido, TipoDespesa tipo, boolean porCnpj, boolean trocaForcada,
                                      Consumer<ResultadoTela> observador);

        /** Um clique ficou sem resposta a tempo e a tela que ele deveria abrir pode ser esperada de novo. */
        default boolean podeRetomar() {
            return false;
        }

        /** Só espera e lê a tela do clique sem resposta e segue com as telas que faltam; nunca clica de novo. */
        default List<ResultadoTela> retomar() {
            throw new IllegalStateException("Não há clique sem resposta para retomar.");
        }
    }

    private final LeitorNe leitor;
    private final LocalizadorOrigem localizador;
    private final Preenchimento preenchimento;
    private final UgDoSiafi ugDoSiafi;
    private boolean trocaForcada;

    public DhService(Navegador navegador) {
        this(navegador, NpCatalogoRepository.semBanco());
    }

    /** {@code catalogo}: o catálogo de NPs do banco local, que a busca da origem consulta e completa. */
    public DhService(Navegador navegador, NpCatalogoRepository catalogo) {
        this(new LeitorNe() {
            @Override
            public ConneReader.DadosNE ler(NumeroNE ne) {
                ConneReader.pesquisarEAbrir(navegador, ne);
                return ConneReader.ler(navegador, ne);
            }

            @Override
            public String natureza() {
                return ConneReader.lerNatureza(navegador);
            }

            @Override
            public Optional<ConneReader.Favorecido> favorecido() {
                return ConneReader.lerFavorecido(navegador);
            }

            @Override
            public Optional<ConneReader.TipoNe> tipoDaNe() {
                return ConneReader.lerTipoDaNe(navegador);
            }

            @Override
            public Optional<String> ugLogada() {
                return UgReader.lerLogada(navegador);
            }
        }, new LocalizadorOrigem() {
                    @Override
                    public BuscaOrigemService.Origem achar(String cnpj, ConfirmadorOrigem confirmador) {
                        return BuscaOrigemService.achar(navegador, cnpj, confirmador);
                    }

                    @Override
                    public BuscaOrigemService.Origem achar(String cnpj, TipoDespesa tipo, String ug,
                                                           ConfirmadorOrigem confirmador) {
                        return achar(cnpj, tipo, ug, RegraDeOrigem.OPTANTE, confirmador);
                    }

                    @Override
                    public BuscaOrigemService.Origem achar(String cnpj, TipoDespesa tipo, String ug, RegraDeOrigem regra,
                                                           ConfirmadorOrigem confirmador) {
                        return BuscaOrigemService.achar(navegador, cnpj, confirmador,
                                new BuscaOrigemService.Contexto(tipo, catalogo, ug, Clock.systemDefaultZone(), regra));
                    }

                    @Override
                    public List<String> conferirInformada(String numeroDh, int ano, RegraDeOrigem regra) {
                        return BuscaOrigemService.conferirInformada(navegador, numeroDh, ano, regra);
                    }

                    @Override
                    public List<String> conferirInformada(String numeroDh, int ano, RegraDeOrigem regra, String ug) {
                        return BuscaOrigemService.conferirInformada(navegador, numeroDh, ano, regra, catalogo, ug);
                    }

                    @Override
                    public List<String> conferirInformada(String numeroDh, int ano, RegraDeOrigem regra, String ug,
                                                          String credorExigido) {
                        return BuscaOrigemService.conferirInformada(navegador, numeroDh, ano, regra, catalogo, ug,
                                credorExigido);
                    }
                },
                new Preenchimento() {
                    private PreenchimentoDhService preenchedor;

                    @Override
                    public List<ResultadoTela> preencher(PedidoDh pedido, TipoDespesa tipo, boolean porCnpj,
                                                         boolean forcada, Consumer<ResultadoTela> observador) {
                        preenchedor = new PreenchimentoDhService(navegador, pedido, tipo, porCnpj);
                        if (forcada) {
                            preenchedor.comTrocaForcada();
                        }
                        return preenchedor.preencherTudo(observador);
                    }

                    @Override
                    public boolean podeRetomar() {
                        return preenchedor != null && preenchedor.podeRetomar();
                    }

                    @Override
                    public List<ResultadoTela> retomar() {
                        return preenchedor.retomar();
                    }
                }, new UgDoSiafi() {
                    @Override public void garantir(String ugDesejada,
                                                   br.tesouraria.siafi.core.telas.GarantirUg.ConfirmacaoDeUg confirmacao) {
                        new br.tesouraria.siafi.core.telas.GarantirUg(navegador).garantir(ugDesejada, confirmacao);
                    }

                    @Override public String atual() {
                        return new br.tesouraria.siafi.core.telas.TrocarUgPage(navegador).lerUgAtual();
                    }
                });
    }

    DhService(LeitorNe leitor, LocalizadorOrigem localizador, Preenchimento preenchimento) {
        this(leitor, localizador, preenchimento, UgDoSiafi.NENHUM);
    }

    DhService(LeitorNe leitor, LocalizadorOrigem localizador, Preenchimento preenchimento, UgDoSiafi ugDoSiafi) {
        this.leitor = leitor;
        this.localizador = localizador;
        this.preenchimento = preenchimento;
        this.ugDoSiafi = ugDoSiafi;
    }

    /** Só para teste real supervisionado: força Limpar Tela e a digitação da situação de novo (ver PreenchimentoDhService). */
    public DhService comTrocaForcada() {
        this.trocaForcada = true;
        return this;
    }

    public Resumo conferir(EntradaDh entrada, ConfirmadorOrigem confirmador, Consumer<String> informar) {
        Optional<String> invalida = entrada.validar();
        if (invalida.isPresent()) {
            throw new ParadaNoSiafiException(invalida.get() + " Nada foi aberto no SIAFI.", null);
        }
        NumeroNE ne = entrada.numeroNe().orElseThrow();
        informar.accept("Tamanho máximo do apelido para estas NFs: "
                + Apelido.tamanhoMaximo(NumeroDocOrigem.LIMITE_PADRAO, entrada.nfs()) + " caracteres.");
        LocalDate vencimento = entrada.vencimento() != null ? entrada.vencimento()
                : sugerirVencimento(entrada, informar);

        if (!entrada.ugDaNota().isEmpty()) {
            // Fase C: a UG da nota vale antes de qualquer leitura; só troca com a confirmação do usuário.
            informar.accept("Conferindo a UG do SIAFI...");
            ugDoSiafi.garantir(entrada.ugDaNota(), confirmador::confirmarTrocaDeUg);
        }
        informar.accept("Lendo a " + ne.formatado() + " no CONNE...");
        ConneReader.DadosNE dados = leitor.ler(ne);
        informar.accept("NE lida: " + dados.subelemento() + "; valor a liquidar " + dados.valorALiquidar() + ".");
        List<LinhaPco> divisao;
        try {
            divisao = entrada.linhasPco(ne);
        } catch (IllegalArgumentException e) {
            throw new ParadaNoSiafiException(e.getMessage() + " Nada foi aberto no SIAFI.", null);
        }
        if (dados.temVariosSubelementos() && divisao.isEmpty()) {
            throw new DivisaoNecessariaException(ne, dados.subelementos());
        }
        Optional<ConneReader.Favorecido> favorecidoLido = leitor.favorecido();
        favorecidoLido.ifPresent(fav -> {
            if (!fav.documento().equals(entrada.cnpj())) {
                String aviso = "O favorecido da " + ne.formatado() + " no CONNE é " + fav.documento()
                        + (fav.nome().isEmpty() ? "" : " (" + fav.nome() + ")") + ", diferente do CNPJ informado ("
                        + entrada.cnpj() + ").";
                informar.accept("AVISO: " + aviso);
                if (!confirmador.confirmarAviso(aviso)) {
                    throw new CanceladoPeloUsuarioException();
                }
            }
        });
        Optional<ConneReader.TipoNe> tipoDaNe = leitor.tipoDaNe();
        if (tipoDaNe.filter(t -> t == ConneReader.TipoNe.ORDINARIO).isPresent()) {
            BigDecimal somaDasNfs = divisao.isEmpty()
                    ? entrada.nfs().stream().map(NotaFiscal::valor).reduce(BigDecimal.ZERO, BigDecimal::add)
                    : somaDasLinhas(divisao, ne);
            if (somaDasNfs.compareTo(dados.valorALiquidar()) != 0) {
                throw new ParadaNoSiafiException("A " + ne.formatado() + " é do tipo Ordinário: a soma "
                        + (divisao.isEmpty() ? "das NFs" : "das linhas da divisão desta NE") + " (" + somaDasNfs
                        + ") tem que ser exatamente o Valor a Liquidar (" + dados.valorALiquidar() + "). Confira os valores."
                        + " Nada foi aberto no incdh.", null);
            }
        }
        if (dados.valorALiquidar().signum() == 0) {
            String aviso = "O Valor a Liquidar da " + ne.formatado() + " no CONNE está zerado.";
            informar.accept("AVISO: " + aviso);
            if (!confirmador.confirmarAviso(aviso)) {
                throw new CanceladoPeloUsuarioException();
            }
        }
        String subelemento;
        if (divisao.isEmpty()) {
            Optional<String> divergencia = entrada.subelementoVazio() ? Optional.empty()
                    : conferirSubelemento(entrada.subelemento(), dados.subelemento());
            if (divergencia.isPresent()) {
                throw new ParadaNoSiafiException(divergencia.get(), null);
            }
            subelemento = SubelementoRule.codigoDoTitulo(dados.subelemento()).orElseThrow(
                    () -> new ParadaNoSiafiException("Não consegui ler o subelemento da NE no CONNE; nada foi aberto no incdh.", null));
        } else {
            conferirDivisao(ne, dados, divisao, informar);
            subelemento = divisao.get(0).subelemento();
        }

        boolean porCnpj = entrada.porCnpj();
        List<String> infos = new ArrayList<>();
        Optional<TipoDespesa> tipo = tipoDeDespesa(leitor::natureza, porCnpj, infos::add);
        if (tipo.isEmpty() && porCnpj) {
            throw new ParadaNoSiafiException(
                    "O tipo de despesa desta NE ainda não é suportado (só os elementos 30, 52, 35, 39 e 40).", null);
        }
        if (tipo.isPresent()) {
            informar.accept("Tipo de despesa: " + tipo.get() + " (situação " + tipo.get().situacao() + ")");
        } else if (infos.isEmpty()) {
            informar.accept("[info] tipo de despesa não verificado: elemento fora da tabela.");
        }
        infos.forEach(informar);
        List<String> avisosDaDivisao = divisao.isEmpty() ? List.of()
                : conferirNesAdicionais(ne, divisao, tipo.orElse(null), entrada.cnpj(), confirmador, informar);
        // Não Optante só de material (30, 52) e serviço (35, 39, 40; com o Detacustos): os demais param aqui, antes de escrever.
        if (entrada.deducao() != null && tipo.isEmpty()) {
            throw new ParadaNoSiafiException(RECUSA_NAO_OPTANTE_ELEMENTO, null);
        }

        String origem = entrada.dhOrigem() == null ? "" : entrada.dhOrigem().strip();
        List<String> avisos = new ArrayList<>(avisosDaDivisao);
        if (entrada.deducao() != null) {
            avisos.add(AVISO_DEDUCAO);
        }
        boolean outroCredor = false;
        if (porCnpj) {
            ConfirmadorOrigem aoVivo = new ConfirmadorOrigem() {
                @Override
                public Decisao decidir(BuscaOrigemService.Origem origem) {
                    return confirmador.decidir(origem);
                }

                @Override
                public boolean autorizarOutroCredor(String motivo) {
                    return confirmador.autorizarOutroCredor(motivo);
                }

                @Override
                public boolean confirmarAviso(String aviso) {
                    return confirmador.confirmarAviso(aviso);
                }

                @Override
                public void andamento(String texto) {
                    informar.accept(texto);
                    confirmador.andamento(texto);
                }
            };
            // Com dedução preenchida (caixa Não Optante) a origem é Não Optante; sem ela, a Optante de sempre.
            RegraDeOrigem regra = entrada.deducao() != null ? RegraDeOrigem.NAO_OPTANTE : RegraDeOrigem.OPTANTE;
            BuscaOrigemService.Origem achada = localizador.achar(entrada.cnpj(), tipo.orElse(null),
                    leitor.ugLogada().orElse(""), regra, aoVivo);
            informar.accept("Origem escolhida: " + achada.numeroDh() + (achada.outroCredor() ? " (de outro credor)" : "")
                    + ".");
            avisos.addAll(achada.avisos());
            origem = achada.numeroDh();
            outroCredor = achada.outroCredor();
            if (entrada.deducao() != null && entrada.deducao().usaDadosDaOrigem() && outroCredor) {
                throw new ParadaNoSiafiException(RECUSA_DEDUCAO_DE_OUTRO_CNPJ, null);
            }
        }
        PedidoDh pedido;
        try {
            pedido = new PedidoDh(ne, origem, entrada.cnpj(), entrada.apelido(), dados.descricao(), subelemento,
                    entrada.nfs(), vencimento, entrada.ateste(), entrada.deducao(), divisao);
        } catch (IllegalArgumentException e) {
            throw new ParadaNoSiafiException(e.getMessage(), null);
        }
        if (!porCnpj && entrada.deducao() != null) {
            // Não Optante com origem informada: a DH é conferida no CONDH (só leitura) antes de qualquer escrita. A Optante
            // informada não passa por aqui: o fluxo dela não muda.
            informar.accept("Conferindo a DH de origem " + pedido.numeroDhOrigem() + " no CONDH (Não Optante)...");
            avisos.addAll(localizador.conferirInformada(pedido.numeroDhOrigem(),
                    pedido.anoOrigem().orElse(LocalDate.now().getYear()), RegraDeOrigem.NAO_OPTANTE,
                    leitor.ugLogada().orElse(""), entrada.deducao().usaDadosDaOrigem() ? entrada.cnpj() : ""));
        }
        if (tipoDaNe.isEmpty()) {
            avisos.add("Não consegui ler o Tipo da NE no CONNE (Ordinário, Global ou Estimativo). Se for Ordinário, a soma das"
                    + " NFs tem que ser exatamente o Valor a Liquidar: confira.");
        }
        Resumo.Leitura leitura = new Resumo.Leitura(dados.valorALiquidar(),
                favorecidoLido.map(ConneReader.Favorecido::documento).orElse(""),
                favorecidoLido.map(ConneReader.Favorecido::nome).orElse(""),
                leitor.ugLogada().orElse(""));
        return new Resumo(pedido, tipo.orElse(null), porCnpj, outroCredor, avisos, leitura, entrada.ugDaNota());
    }

    public List<ResultadoTela> preencher(Resumo resumo, Consumer<ResultadoTela> observador) {
        if (!resumo.ugDaNota().isEmpty() && !resumo.ugDaNota().equals(ugDoSiafi.atual())) {
            // Só a Conferir troca a UG; se ela mudou depois, nada é escrito no SIAFI (sem o número da UG: vai ao log).
            throw new ParadaNoSiafiException("Preencher: a UG do SIAFI não é mais a UG da nota que foi conferida. Confira a UG no "
                    + "cabeçalho do SIAFI e rode a Conferir de novo. Nada foi preenchido.", null);
        }
        return preenchimento.preencher(resumo.pedido(), resumo.tipo(), resumo.porCnpj(), trocaForcada, observador);
    }

    /** Um clique do Preencher ficou sem resposta a tempo: "Tentar Novamente" pode esperar a tela de novo. */
    public boolean podeRetomar() {
        return preenchimento.podeRetomar();
    }

    /** "Tentar Novamente": não clica em nada; espera e lê a tela que faltava e segue o Preencher. */
    public List<ResultadoTela> retomar() {
        return preenchimento.retomar();
    }

    private static LocalDate sugerirVencimento(EntradaDh entrada, Consumer<String> informar) {
        // A Data de Emissão Contábil do incdh vem do SIAFI já preenchida com o dia de hoje e não é editável.
        LocalDate emissaoContabil = LocalDate.now();
        try {
            LocalDate sugerido = Vencimento.sugerir(emissaoContabil, Feriados.padrao());
            informar.accept("Vencimento sugerido: " + DATA.format(sugerido));
            return sugerido;
        } catch (FeriadosAusentesException e) {
            throw new ParadaNoSiafiException(e.getMessage(), null);
        } catch (IllegalArgumentException | UncheckedIOException e) {
            throw new ParadaNoSiafiException("Não consegui ler o arquivo de feriados (" + e.getClass().getSimpleName()
                    + "). Informe o vencimento ou corrija o arquivo de feriados.", null);
        }
    }

    /**
     * O tipo de despesa pela natureza lida no CONNE. No modo por CNPJ uma falha de leitura para (o tipo é obrigatório
     * para corrigir o Principal). No modo mesma NE o tipo só gera avisos: a falha vira uma linha [info] e o
     * preenchimento segue sem conferir a tabela.
     */
    static Optional<TipoDespesa> tipoDeDespesa(Supplier<String> lerNatureza, boolean porCnpj, Consumer<String> info) {
        try {
            return TipoDespesaRule.daNatureza(lerNatureza.get());
        } catch (ParadaNoSiafiException e) {
            if (porCnpj) {
                throw e;
            }
            info.accept("[info] tipo de despesa não verificado: não consegui ler a Natureza da Despesa no CONNE ("
                    + e.onde() + ").");
            return Optional.empty();
        }
    }

    private static BigDecimal somaDasLinhas(List<LinhaPco> linhas, NumeroNE ne) {
        return linhas.stream().filter(l -> l.ne().equals(ne)).map(LinhaPco::valor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Os códigos dos subelementos que a NE lida tem (um só, do título, quando o CONNE não listou vários). */
    private static List<String> codigosDe(ConneReader.DadosNE dados) {
        if (dados.temVariosSubelementos()) {
            return dados.subelementos().stream().map(ConneReader.SubelementoLido::codigo).toList();
        }
        return SubelementoRule.codigoDoTitulo(dados.subelemento()).map(List::of).orElse(List.of());
    }

    /**
     * Cada linha da divisão que é da NE lida tem que ser de um subelemento que ela tem; o valor acima do Valor a Liquidar
     * do subelemento é só aviso (como o saldo da NE).
     */
    private static void conferirDivisao(NumeroNE ne, ConneReader.DadosNE dados, List<LinhaPco> divisao,
                                        Consumer<String> informar) {
        List<String> codigos = codigosDe(dados);
        for (LinhaPco linha : divisao) {
            if (!linha.ne().equals(ne)) {
                continue;
            }
            if (codigos.stream().noneMatch(c -> semZeros(c).equals(linha.subelementoSemZeros()))) {
                throw new ParadaNoSiafiException("A " + ne.formatado() + " não tem o subelemento " + linha.subelemento()
                        + " (tem " + String.join(", ", codigos) + "). Corrija a divisão; nada foi aberto no incdh.", null);
            }
            if (dados.temVariosSubelementos()) {
                dados.subelementos().stream().filter(s -> semZeros(s.codigo()).equals(linha.subelementoSemZeros()))
                        .findFirst().filter(s -> linha.valor().compareTo(s.aLiquidar()) > 0)
                        .ifPresent(s -> informar.accept("AVISO: o valor da divisão para o subelemento " + linha.subelemento()
                                + " (" + linha.valor() + ") é maior que o Valor a Liquidar dele no CONNE (" + s.aLiquidar() + ")."));
            }
        }
    }

    /**
     * As NEs da divisão além da principal são lidas no CONNE (só leitura): o subelemento de cada linha tem que existir, o tipo
     * de despesa tem que ser o da NE principal e o favorecido, se diferente do CNPJ, pede a confirmação do usuário. Devolve
     * os avisos para o resumo. Roda depois de todas as leituras da NE principal, porque o CONNE deixa aberta a última NE.
     */
    private List<String> conferirNesAdicionais(NumeroNE principal, List<LinhaPco> divisao, TipoDespesa tipoPrincipal,
                                               String cnpj, ConfirmadorOrigem confirmador, Consumer<String> informar) {
        List<String> avisos = new ArrayList<>();
        for (NumeroNE outra : divisao.stream().map(LinhaPco::ne).distinct().filter(n -> !n.equals(principal)).toList()) {
            informar.accept("Lendo a " + outra.formatado() + " no CONNE...");
            ConneReader.DadosNE dados = leitor.ler(outra);
            conferirDivisao(outra, dados, divisao, informar);
            Optional<TipoDespesa> tipo = tipoDeDespesa(leitor::natureza, true, informar);
            if (tipoPrincipal != null && tipo.filter(t -> t != tipoPrincipal).isPresent()) {
                throw new ParadaNoSiafiException("A " + outra.formatado() + " é de outro tipo de despesa (" + tipo.get()
                        + ") que a " + principal.formatado() + " (" + tipoPrincipal + "). Elas não cabem na mesma DH."
                        + " Nada foi aberto no incdh.", null);
            }
            leitor.favorecido().filter(f -> !f.documento().equals(cnpj)).ifPresent(f -> {
                String aviso = "O favorecido da " + outra.formatado() + " no CONNE é " + f.documento()
                        + (f.nome().isEmpty() ? "" : " (" + f.nome() + ")") + ", diferente do CNPJ informado (" + cnpj + ").";
                informar.accept("AVISO: " + aviso);
                if (!confirmador.confirmarAviso(aviso)) {
                    throw new CanceladoPeloUsuarioException();
                }
            });
            if (leitor.tipoDaNe().filter(t -> t == ConneReader.TipoNe.ORDINARIO).isPresent()
                    && somaDasLinhas(divisao, outra).compareTo(dados.valorALiquidar()) != 0) {
                throw new ParadaNoSiafiException("A " + outra.formatado() + " é do tipo Ordinário: a soma das linhas da divisão desta"
                        + " NE (" + somaDasLinhas(divisao, outra) + ") tem que ser exatamente o Valor a Liquidar ("
                        + dados.valorALiquidar() + "). Nada foi aberto no incdh.", null);
            }
            avisos.add("A divisão usa também a " + outra.formatado() + ": a Observação lista as duas NEs e a Descrição é a da "
                    + principal.formatado() + ".");
        }
        if (divisao.stream().map(LinhaPco::ne).distinct().count() == 1 && divisao.size() > 1) {
            avisos.add("O valor foi dividido entre " + divisao.size() + " subelementos da " + principal.formatado() + ".");
        }
        return avisos;
    }

    /** Vazio se o subelemento informado é o do CONNE (ignorando zeros à esquerda); senão a mensagem para o usuário. */
    static Optional<String> conferirSubelemento(String informado, String tituloDoConne) {
        Optional<String> doConne = SubelementoRule.codigoDoTitulo(tituloDoConne);
        if (doConne.isEmpty()) {
            return Optional.of("Não consegui ler o subelemento da NE no CONNE; nada foi aberto no incdh.");
        }
        if (!semZeros(informado).equals(semZeros(doConne.get()))) {
            return Optional.of("O subelemento informado (" + informado + ") é diferente do subelemento da NE no CONNE ("
                    + doConne.get() + "). Confira o que foi digitado; nada foi aberto no incdh.");
        }
        return Optional.empty();
    }

    private static String semZeros(String texto) {
        return texto.strip().replaceFirst("^0+(?=\\d)", "");
    }
}
