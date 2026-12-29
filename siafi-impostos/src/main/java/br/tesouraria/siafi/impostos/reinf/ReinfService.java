package br.tesouraria.siafi.impostos.reinf;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import br.tesouraria.siafi.core.conexao.ResultadoLogin;
import br.tesouraria.siafi.core.conexao.SessaoReceita;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.seletores.Seletores;
import br.tesouraria.siafi.core.telas.ReceitaPage;
import br.tesouraria.siafi.core.telas.ReinfPage;
import br.tesouraria.siafi.core.telas.ReinfPage.LinhaTotalizador;
import br.tesouraria.siafi.core.telas.ReinfPage.Parte;
import br.tesouraria.siafi.core.telas.ReinfPage.Totalizador;
import br.tesouraria.siafi.impostos.planilha.PlanilhaException;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf.Beneficiario;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf.Config;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf.Detalhamento;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf.Natureza;
import br.tesouraria.siafi.impostos.planilha.PlanilhaReinf.Pagamento;
import br.tesouraria.siafi.impostos.planilha.RegistroReinf;
import br.tesouraria.siafi.impostos.ui.EstadoImpostos;
import br.tesouraria.siafi.impostos.ui.EstadoPasso;
import br.tesouraria.siafi.impostos.ui.Fase;
import br.tesouraria.siafi.impostos.ui.Passo;

/**
 * Cartão 2: preenche o EFD-Reinf R-4020 de cada beneficiário da aba Reinf e confere o totalizador. O envio de cada
 * beneficiário é do USUÁRIO: a ferramenta nunca clica no botão de envio e só espera o totalizador aparecer. Também não
 * faz login nem resolve verificações de segurança da Receita. Espelha scripts/reinf_impostos/preencher.py.
 */
public final class ReinfService {
    public static final String SERVICO = "Minhas Retenções e Outras Informações Fiscais (EFD-Reinf)";
    static final String GRUPO_SUPORTADO = "17";
    /** Tempo que o usuário tem para conferir, enviar com o SERPRO e ver o totalizador. */
    static final Duration ESPERA_ENVIO = Duration.ofMinutes(15);
    private static final String TELA = "EFD-Reinf";
    /** "Não" (ou nenhuma tela para responder) na pergunta do início da retomada. */
    static final String RETOMADA_CANCELADA = "EFD-Reinf: retomada cancelada por você; nada foi preenchido.";
    private static final String ID_CAPTCHA = "captcha";
    /** Trecho do aviso que a ReceitaPage dá ao esperar o captcha (um teste confere que ele existe lá). */
    static final String PALAVRA_DO_AVISO_DE_CAPTCHA = "pedir captcha";
    private static final Pattern PERIODO = Pattern.compile("(0[1-9]|1[0-2])/\\d{4}");
    /** Detalhe dos passos de antes do preenchimento quando o fluxo continua na aba do EFD-Reinf já aberta. */
    public static final String JA_FEITO = "já feito (aba do EFD reaproveitada)";
    static final String SEM_ABA_DO_REINF = "Não achei a aba do EFD-Reinf aberta. Use Iniciar, que passa pela Receita.";

    private ReinfService() {}

    /** Tudo que é decisão humana passa por aqui. O cartão mostra o botão "Continuar" / "Já enviei". */
    public interface Dialogo {
        void avisar(String texto);

        void esperarUsuario(String texto);

        /** Em que passo do cartão está (o texto corrido segue em {@code avisar}); por padrão não faz nada. */
        default void passo(String id, String detalhe) {}

        /**
         * Pergunta Sim/Não ao usuário ("Não" é o padrão). Por padrão responde Não: um diálogo que não sabe perguntar
         * nunca deixa o fluxo seguir sozinho. A tela (DialogoFx) e o DarfService.Dialogo implementam.
         */
        default boolean confirmar(String pergunta) {
            return false;
        }
    }

    /** O portal da Receita (aba de trabalho): login, representação e abertura do serviço. */
    public interface Portal {
        boolean logado();

        /** Confere a sessão; sem sessão iniciada, para (a ferramenta nunca faz login). */
        void garantirLogin();

        void trocarRepresentacao(String cnpj, Consumer<String> avisar);

        /** Pesquisa o serviço e abre o Reinf (aba nova). */
        Reinf abrirReinf(String servico);

        /**
         * Continuar de onde parou: a aba do EFD-Reinf que já está aberta, sem abrir, fechar nem navegar aba nenhuma
         * (vazio se não há). Não confere o contribuinte: quem chama confere antes de preencher.
         */
        Optional<Reinf> reinfJaAberto();
    }

    /** A aba do Reinf. Nenhum método clica no envio. */
    public interface Reinf {
        void conferirBoasVindas(String cnpj);

        void abrirInclusaoR4020();

        void preencherIdentificacao(String periodo, String cnpjEstab, String cnpjBenef);

        void incluirNatureza(String grupo, String natureza);

        void incluirPagamento(String natureza, String dataFato, List<Parte> partes, String observacao);

        int lerInconsistencias();

        void esperarTotalizador(Duration timeout, Consumer<String> aoMensagem);

        Totalizador lerTotalizador();

        void incluirNovoPagamento();

        /** Abre um formulário novo do R-4020 sempre pelo menu (o meio preenchido de uma parada é abandonado, não limpo). */
        void abrirInclusaoR4020PeloMenu();

        /** Confere o contribuinte mostrado no formulário do R-4020; para se não for {@code cnpj}. */
        void conferirContribuinteNoFormulario(String cnpj);
    }

    /** O portal real, sobre a sessão da Receita (mesmo Chrome da ferramenta). */
    public static Portal real(SessaoReceita sessao, Seletores sel) {
        return new Portal() {
            @Override
            public boolean logado() {
                return SessaoReceita.estaLogado(sessao.pagina(), SessaoReceita.Alvo.padrao());
            }

            @Override
            public void garantirLogin() {
                if (sessao.conferirLogin(Duration.ofSeconds(30)) instanceof ResultadoLogin.Aguarda a) {
                    throw new ParadaNoSiafiException("Receita Federal, conferir o login: Não vi a sessão iniciada na Receita. "
                            + a.aviso().mensagem(), null);
                }
            }

            @Override
            public void trocarRepresentacao(String cnpj, Consumer<String> avisar) {
                new ReceitaPage(sessao.pagina(), sel).trocarRepresentacao(cnpj, avisar);
            }

            @Override
            public Reinf abrirReinf(String servico) {
                return reinfNaAba(new ReceitaPage(sessao.pagina(), sel).abrirReinf(servico), sel);
            }

            @Override
            public Optional<Reinf> reinfJaAberto() {
                return sessao.abaDoReinf().map(aba -> reinfNaAba(aba, sel));
            }
        };
    }

    /** As telas do Reinf sobre uma aba (aberta agora pela Receita ou já aberta, na retomada). */
    private static Reinf reinfNaAba(Page aba, Seletores sel) {
        ReinfPage tela = new ReinfPage(aba, sel);
        ReceitaPage boasVindas = new ReceitaPage(aba, sel);
        return new Reinf() {
            @Override public void conferirBoasVindas(String cnpj) { boasVindas.conferirBoasVindas(cnpj); }
            @Override public void abrirInclusaoR4020() { tela.abrirInclusaoR4020(); }
            @Override public void preencherIdentificacao(String periodo, String estab, String benef) {
                tela.preencherIdentificacao(periodo, estab, benef);
            }
            @Override public void incluirNatureza(String grupo, String natureza) { tela.incluirNatureza(grupo, natureza); }
            @Override public void incluirPagamento(String nat, String data, List<Parte> partes, String obs) {
                tela.incluirPagamento(nat, data, partes, obs);
            }
            @Override public int lerInconsistencias() { return tela.lerInconsistencias(); }
            @Override public void esperarTotalizador(Duration timeout, Consumer<String> aoMensagem) {
                tela.esperarTotalizador(timeout, aoMensagem);
            }
            @Override public Totalizador lerTotalizador() { return tela.lerTotalizador(); }
            @Override public void incluirNovoPagamento() { tela.incluirNovoPagamento(); }
            @Override public void abrirInclusaoR4020PeloMenu() { tela.abrirInclusaoR4020PeloMenu(); }
            @Override public void conferirContribuinteNoFormulario(String cnpj) {
                tela.conferirContribuinteNoFormulario(cnpj);
            }
        };
    }

    public static String validarPeriodo(String periodo) {
        if (periodo == null || !PERIODO.matcher(periodo).matches()) {
            throw new PlanilhaException("O período deve estar no formato MM/AAAA, como 09/2026.");
        }
        return periodo;
    }

    /** Texto para o usuário aprovar. Sem CNPJ e sem valores. */
    public static String resumoDoPlano(List<Beneficiario> beneficiarios, String periodo, List<String> avisos) {
        List<Natureza> nats = beneficiarios.stream().flatMap(b -> b.naturezas().stream()).toList();
        TreeSet<Integer> foraDoPeriodo = new TreeSet<>();
        TreeSet<Integer> separados = new TreeSet<>();
        for (Natureza n : nats) {
            for (Pagamento p : n.pagamentos()) {
                if (!p.dataFato().substring(3).equals(periodo)) foraDoPeriodo.add(p.np());
                if (p.imposto() != null) separados.add(p.np());
            }
        }
        List<String> linhas = new ArrayList<>();
        linhas.add("Período de apuração: " + periodo);
        linhas.add("Beneficiários (uma inclusão no Reinf para cada): " + beneficiarios.size());
        linhas.add("Naturezas de rendimento: " + nats.size());
        linhas.add("Detalhamentos de pagamento: " + nats.stream().mapToInt(n -> n.detalhamentos().size()).sum());
        if (!separados.isEmpty()) {
            linhas.add("NPs com impostos em campos separados (lidos da Observação): " + juntar(separados));
        }
        if (avisos != null && !avisos.isEmpty()) {
            linhas.add("ATENÇÃO: a observação cita imposto, mas o beneficiário não está na lista do impostos.properties: "
                    + String.join(", ", avisos));
        }
        int i = 1;
        for (Beneficiario b : beneficiarios) {
            linhas.add("  " + i++ + ". naturezas " + String.join(", ", b.naturezas().stream().map(Natureza::codigo).toList())
                    + " · " + b.naturezas().stream().mapToInt(n -> n.detalhamentos().size()).sum() + " detalhamento(s)");
        }
        if (!foraDoPeriodo.isEmpty()) {
            linhas.add("ATENÇÃO: NPs com data de emissão fora do período " + periodo + ": " + juntar(foraDoPeriodo));
        }
        return String.join("\n", linhas);
    }

    /** "2 naturezas · 5 detalhamentos" (sem CNPJ nem valores). */
    private static String contagens(Beneficiario b) {
        int naturezas = b.naturezas().size();
        int detalhamentos = b.naturezas().stream().mapToInt(n -> n.detalhamentos().size()).sum();
        return naturezas + (naturezas == 1 ? " natureza" : " naturezas") + " · "
                + detalhamentos + (detalhamentos == 1 ? " detalhamento" : " detalhamentos");
    }

    private static String juntar(Iterable<Integer> numeros) {
        List<String> t = new ArrayList<>();
        numeros.forEach(n -> t.add(String.valueOf(n)));
        return String.join(", ", t);
    }

    /** Compara o totalizador (já enviado pelo usuário) com a planilha. Devolve a lista de divergências. */
    public static List<String> compararTotalizador(Beneficiario b, String periodo, Totalizador lido) {
        List<String> problemas = new ArrayList<>();
        if (!periodo.equals(lido.periodo())) {
            problemas.add("o período do totalizador é diferente do informado");
        }
        if (!b.cnpj().equals(lido.cnpjBeneficiario())) {
            problemas.add("o beneficiário do totalizador é diferente do esperado");
        }
        Map<String, long[]> esperadas = new LinkedHashMap<>();
        for (Natureza n : b.naturezas()) {
            esperadas.put(n.codigo(), new long[] {n.baseCentavos(), n.retencaoCentavos()});
        }
        Map<String, long[]> lidas = new HashMap<>();
        for (LinhaTotalizador l : lido.linhas()) {
            long[] acc = lidas.computeIfAbsent(l.natureza(), k -> new long[2]);
            acc[0] += l.baseCentavos();
            acc[1] += l.retidoCentavos();
        }
        esperadas.forEach((codigo, esperado) -> {
            long[] achado = lidas.get(codigo);
            if (achado == null) {
                problemas.add("a natureza " + codigo + " não aparece no totalizador");
            } else if (achado[0] != esperado[0] || achado[1] != esperado[1]) {
                problemas.add("a natureza " + codigo + " tem base ou valor retido diferente da planilha");
            }
        });
        new TreeSet<>(lidas.keySet()).forEach(codigo -> {
            if (!esperadas.containsKey(codigo)) {
                problemas.add("o totalizador tem a natureza " + codigo + ", que não estava na planilha");
            }
        });
        return problemas;
    }

    /** Preenche TODA a inclusão de um beneficiário. Nunca envia nem grava nada além do preenchimento. */
    static void preencherBeneficiario(Reinf reinf, Beneficiario b, String periodo, String cnpjBtl) {
        reinf.abrirInclusaoR4020();
        reinf.preencherIdentificacao(periodo, cnpjBtl, b.cnpj());
        for (Natureza natureza : b.naturezas()) {
            if (!natureza.codigo().startsWith(GRUPO_SUPORTADO)) {
                throw new ParadaNoSiafiException(TELA + ", incluir a natureza: Só o grupo " + GRUPO_SUPORTADO
                        + " é suportado nesta versão", null);
            }
            reinf.incluirNatureza(GRUPO_SUPORTADO, natureza.codigo());
            for (Detalhamento d : natureza.detalhamentos()) {
                reinf.incluirPagamento(natureza.codigo(), d.dataFato(), d.partes(), d.observacao());
            }
        }
        int pendentes = reinf.lerInconsistencias();
        if (pendentes > 0) {
            throw new ParadaNoSiafiException(TELA + ", conferir as inconsistências: O Reinf aponta " + pendentes
                    + " inconsistência(s) antes do envio", null);
        }
    }

    /**
     * Roda o cartão 2. {@code comecarNo} (base 1): os beneficiários anteriores já foram enviados e são pulados (um
     * beneficiário enviado não pode ser preenchido de novo). Planilha ou período inválidos: {@link PlanilhaException}, antes
     * de abrir qualquer tela. Qualquer parada diz em qual beneficiário foi e de onde recomeçar.
     */
    public static void executar(Portal portal, Path conferido, String periodo, String cnpjBtl, int comecarNo,
                                EstadoImpostos estado, Dialogo dialogo) {
        executar(portal, conferido, periodo, cnpjBtl, comecarNo, false, estado, dialogo);
    }

    /**
     * Como acima. {@code reutilizarAba} ("Continuar de onde parou"): segue na aba do EFD-Reinf que já está aberta, sem
     * login, representação, abertura do serviço nem pedido do SERPRO (esses passos ficam OK com {@link #JA_FEITO}). Sem
     * essa aba, para sem preencher nada. No primeiro beneficiário desta execução abre um formulário novo pelo menu,
     * confere nele o contribuinte e pergunta ao usuário se o beneficiário ainda não foi enviado (Sim/Não; Não para sem
     * preencher), tudo ANTES de qualquer preenchimento; os seguintes seguem como no Iniciar.
     */
    public static void executar(Portal portal, Path conferido, String periodo, String cnpjBtl, int comecarNo,
                                boolean reutilizarAba, EstadoImpostos estado, Dialogo dialogo) {
        periodo = validarPeriodo(periodo);
        List<RegistroReinf> registros = PlanilhaReinf.lerAbaReinf(conferido);
        Config config = PlanilhaReinf.carregarConfig();
        Console console = new Console(estado, dialogo);
        registros = soOsNovos(registros, estado, console);
        List<Beneficiario> beneficiarios = PlanilhaReinf.agrupar(registros, config.separacao(), config.palavras());
        int total = beneficiarios.size();
        if (comecarNo < 1 || comecarNo > total) {
            throw new PlanilhaException("O beneficiário em que começar deve estar entre 1 e " + total + ".");
        }
        String plano = resumoDoPlano(beneficiarios, periodo,
                PlanilhaReinf.avisosDeImpostos(registros, config.separacao(), config.palavras()));
        if (reutilizarAba) {
            plano = "Retomando no beneficiário " + comecarNo + " de " + total + ", na aba do EFD-Reinf que já está aberta "
                    + "(sem passar pela Receita). O formulário que ficou pela metade é deixado de lado: abro um novo pelo "
                    + "menu, confiro o contribuinte nele e pergunto se o beneficiário " + comecarNo + " ainda não foi "
                    + "enviado antes de preencher.\n" + plano;
        }
        if (comecarNo > 1) {
            plano += "\nCOMEÇANDO NO BENEFICIÁRIO " + comecarNo + ": os de 1 a " + (comecarNo - 1) + " serão PULADOS "
                    + "(um beneficiário já enviado não pode ser preenchido de novo).";
        }
        long repetidos = beneficiarios.stream().skip(comecarNo - 1L)
                .filter(b -> estado.beneficiarioDeclaradoNoAtual(b.cnpj())).count();
        if (repetidos > 0) {
            plano += "\nATENÇÃO: " + repetidos + " beneficiário(s) desta lista já foram enviados e conferidos neste pagamento. "
                    + "Se é outra planilha do mesmo mês, pare e use Novo pagamento neste mês; se é a mesma, comece no primeiro "
                    + "ainda não enviado.";
        }
        console.avisar(plano);
        console.esperar("Confere? Clique em Continuar para começar.", null);
        // os pulados já foram enviados (o plano acima diz isso): entram no registro do mês
        for (Beneficiario pulado : beneficiarios.subList(0, comecarNo - 1)) declarar(pulado, registros, estado);

        Reinf reinf;
        if (reutilizarAba) {
            reinf = reinfJaAberto(portal, estado, console);
        } else {
            console.avisar("Conferindo o login na Receita...");
            estado.avancarPara(Fase.REINF, "login", "");
            if (!portal.logado()) {
                console.esperar("Não vi a sessão iniciada. Faça o login com o gov.br na aba do Chrome da ferramenta "
                        + "(a ferramenta não faz login) e depois clique em Continuar.", "login");
                estado.passo(Fase.REINF, "login", EstadoPasso.EM_CURSO, "");
            }
            portal.garantirLogin();
            console.avisar("Login ok. Conferindo a representação do batalhão...");
            // O captcha, se a Receita pedir, acontece DENTRO da troca de representação (a tela avisa e espera o usuário):
            // o aviso dela é o único sinal. Sem aviso o passo só fecha OK; com aviso fica ESPERANDO_VOCE até o fluxo
            // passar para a aba do Reinf (avancarPara "abrir" fecha o que ficou para trás).
            estado.avancarPara(Fase.REINF, "representar", "");
            portal.trocarRepresentacao(cnpjBtl, texto -> {
                if (texto.toLowerCase().contains(PALAVRA_DO_AVISO_DE_CAPTCHA)) {
                    estado.passo(Fase.REINF, ID_CAPTCHA, EstadoPasso.ESPERANDO_VOCE, "Resolva o captcha na tela da Receita");
                }
                console.avisar(texto);
            });
            estado.avancarPara(Fase.REINF, "abrir", "");
            console.avisar("Representação do batalhão ok. Pesquisando o serviço do EFD-Reinf (abre numa aba nova)...");
            reinf = portal.abrirReinf(SERVICO);
            console.avisar("Aba do Reinf aberta. Conferindo o contribuinte (pode pedir autenticação nessa aba)...");
            reinf.conferirBoasVindas(cnpjBtl);
            estado.avancarPara(Fase.REINF, "serpro", "");
            console.esperar((estado.numeroPagamento() > 1 ? "Se o período já foi fechado neste mês, reabra-o agora no Reinf "
                    + "(R-4099) e volte à página inicial dele. " : "")
                    + "O Reinf abriu para o batalhão certo. Abra o SERPRO agora e clique em Continuar quando estiver aberto.",
                    "serpro");
        }

        for (int i = 1; i <= total; i++) {
            if (i < comecarNo) continue;
            Beneficiario b = beneficiarios.get(i - 1);
            String etapa = "preenchendo";
            try {
                estado.iniciarBeneficiario(i);
                estado.reiniciarPassos(Fase.REINF, "preencher");
                estado.avancarPara(Fase.REINF, "preencher", "beneficiário " + i + " de " + total);
                if (reutilizarAba && i == comecarNo) {
                    // formulário novo pelo menu e contribuinte conferido nele ANTES de qualquer preenchimento
                    console.avisar("Abrindo um formulário novo do R-4020 pelo menu e conferindo o contribuinte...");
                    reinf.abrirInclusaoR4020PeloMenu();
                    reinf.conferirContribuinteNoFormulario(cnpjBtl);
                    // a execução que parou pode ter parado DEPOIS do envio do N (esperando o totalizador): só o usuário
                    // sabe se o N já foi enviado. Sem um Sim explícito, nada é preenchido (evita envio em duplicidade).
                    String pergunta = "Retomar no beneficiário " + i + " de " + total + ". Confira no Reinf que o "
                            + "beneficiário " + i + " AINDA NÃO foi enviado. Pode preencher o beneficiário " + i + "?";
                    if (!console.confirmar(pergunta, "preencher")) {
                        throw new ParadaNoSiafiException(RETOMADA_CANCELADA, null);
                    }
                    estado.passo(Fase.REINF, "preencher", EstadoPasso.EM_CURSO, "beneficiário " + i + " de " + total);
                    console.avisar("O formulário é do batalhão certo. Preenchendo o beneficiário " + i + " de " + total + "...");
                }
                preencherBeneficiario(reinf, b, periodo, cnpjBtl);
                etapa = "esperando_envio";
                console.avisar("Beneficiário " + i + " de " + total + " preenchido, 0 inconsistências.\n"
                        + "AGORA É COM VOCÊ: confira a tela e clique no botão de envio do Reinf (com o SERPRO aberto).\n"
                        + "Eu espero a tabela do totalizador aparecer. Não clico em nada.");
                estado.avancarPara(Fase.REINF, "enviar", "");
                console.esperar("Enviar o beneficiário " + i + " de " + total + " no Reinf (botão de envio, com o SERPRO "
                        + "aberto). Quando tiver enviado, clique em Continuar: eu espero o totalizador e o confiro.", "enviar");
                estado.avancarPara(Fase.REINF, "totalizador", "");
                reinf.esperarTotalizador(ESPERA_ENVIO, texto -> console.avisar("O REINF RESPONDEU: " + texto + "\n"
                        + "Se o erro for passageiro (ex.: 429 Too Many Requests), espere um pouco e envie de novo na "
                        + "mesma tela. Eu continuo esperando o totalizador e não clico em nada."));
                List<String> problemas = compararTotalizador(b, periodo, reinf.lerTotalizador());
                if (!problemas.isEmpty()) {
                    throw new ParadaNoSiafiException(TELA + ", conferir o totalizador: beneficiário " + i + " de " + total + ": "
                            + String.join("; ", problemas), null);
                }
                estado.concluirBeneficiario(i);
                declarar(b, registros, estado);
                estado.passo(Fase.REINF, "totalizador", EstadoPasso.OK, i + " de " + total + ": " + contagens(b));
                console.avisar("Totalizador do beneficiário " + i + " confere com a planilha. "
                        + "(Enviado: se precisar recomeçar, comece no beneficiário " + (i + 1) + ".)");
                etapa = "enviado";
                if (i < total) {
                    reinf.incluirNovoPagamento();
                }
            } catch (ParadaNoSiafiException erro) {
                if (RETOMADA_CANCELADA.equals(erro.onde())) throw erro; // a mensagem já diz tudo: nada foi preenchido
                throw new ParadaNoSiafiException(MensagensReinf.comExplicacao(erro.onde()) + " | " + orientacaoDeRetomada(i, etapa, total),
                        erro.respostaSiafi());
            } catch (PlaywrightException erro) {
                String detalhe = erro.getMessage() == null ? "" : erro.getMessage().lines().findFirst().orElse("");
                throw new ParadaNoSiafiException(TELA + ", " + etapa.replace('_', ' ') + ": Uma tela não respondeu a tempo "
                        + "(detalhe técnico: " + detalhe + ") | " + orientacaoDeRetomada(i, etapa, total), null);
            }
        }
        console.avisar("Terminei. Para encerrar, no Reinf: Rendimentos Pagos/Creditados (R-4000) > "
                + "Fechamento e reabertura eventos periódicos (R-4099) > Fechar o que está aberto. Esse passo é seu.");
    }

    private static void declarar(Beneficiario b, List<RegistroReinf> registros, EstadoImpostos estado) {
        estado.declaradas(registros.stream().filter(r -> r.cnpj().equals(b.cnpj())).toList());
    }

    /**
     * Do segundo pagamento do mês em diante, só entram as linhas que não foram declaradas nos anteriores (a planilha do
     * mês inteiro serve). Beneficiário já declarado que ganhou linha nova fica de fora: o R-4020 dele no mês já existe e
     * precisa ser retificado no Reinf, à mão. Tudo antes de abrir a Receita.
     */
    private static List<RegistroReinf> soOsNovos(List<RegistroReinf> registros, EstadoImpostos estado, Console console) {
        int numero = estado.numeroPagamento();
        if (numero == 1) return registros;
        List<RegistroReinf> novos = registros.stream().filter(r -> !estado.declaradaAntes(r)).toList();
        List<RegistroReinf> aRetificar = novos.stream().filter(r -> estado.beneficiarioDeclaradoAntes(r.cnpj())).toList();
        List<RegistroReinf> aIncluir = novos.stream().filter(r -> !estado.beneficiarioDeclaradoAntes(r.cnpj())).toList();
        String nps = juntar(new TreeSet<>(aRetificar.stream().map(RegistroReinf::np).toList()));
        String retificar = "NP(s) " + nps + ": o beneficiário já foi declarado neste mês. Retifique o R-4020 dele no Reinf, "
                + "somando o que é novo; a ferramenta não faz retificação.";
        if (aIncluir.isEmpty()) {
            throw new ParadaNoSiafiException(TELA + ", " + numero + "º pagamento do mês: nada para incluir. " + (aRetificar.isEmpty()
                    ? "Tudo o que está nesta planilha já foi declarado nos pagamentos anteriores." : retificar)
                    + " Nada foi aberto na Receita.", null);
        }
        if (!aRetificar.isEmpty() && !console.confirmar(retificar + " Seguir agora só com os outros beneficiários?", "login")) {
            throw new ParadaNoSiafiException(TELA + ", " + numero + "º pagamento do mês: parado por você. " + retificar
                    + " Nada foi aberto na Receita.", null);
        }
        if (estado.temDeclaradoAntes()) {
            console.avisar(numero + "º pagamento do mês: " + (registros.size() - novos.size())
                    + " linha(s) já declarada(s) antes ficaram de fora.");
        } else {
            console.avisar("ATENÇÃO: " + numero + "º pagamento do mês, mas a ferramenta não tem registro do que foi declarado "
                    + "antes. Esta planilha precisa ter só as NPs novas; se tiver as já declaradas, pare aqui.");
        }
        return aIncluir;
    }

    /**
     * Continuar de onde parou: a aba do EFD-Reinf já aberta. Os passos de antes do preenchimento ficam OK com
     * {@link #JA_FEITO} (login, representação, abertura e SERPRO são da execução que parou). Sem a aba: para.
     */
    private static Reinf reinfJaAberto(Portal portal, EstadoImpostos estado, Console console) {
        console.avisar("Procurando a aba do EFD-Reinf que ficou aberta...");
        Reinf reinf = portal.reinfJaAberto()
                .orElseThrow(() -> new ParadaNoSiafiException(TELA + ", continuar de onde parou: " + SEM_ABA_DO_REINF, null));
        for (Passo p : estado.passos(Fase.REINF)) {
            if (p.id().equals("preencher")) break;
            estado.passo(Fase.REINF, p.id(), EstadoPasso.OK, JA_FEITO);
        }
        console.avisar("Aba do EFD-Reinf achada. Login, representação, abertura do serviço e SERPRO: " + JA_FEITO + ".");
        return reinf;
    }

    /** Para não repetir o que já foi enviado: um beneficiário enviado não pode ser preenchido de novo. */
    static String orientacaoDeRetomada(int i, String etapa, int total) {
        String anteriores = i > 1 ? " Os de 1 a " + (i - 1) + " já foram enviados e conferidos." : "";
        return switch (etapa) {
            case "preenchendo" -> "O beneficiário " + i + " NÃO foi enviado (falhou no preenchimento)." + anteriores
                    + " Para recomeçar sem repetir os enviados: começar no beneficiário " + i;
            case "esperando_envio" -> "O beneficiário " + i + " pode já ter sido enviado por você: confira no Reinf. "
                    + "Se já foi, recomece com começar no beneficiário " + Math.min(i + 1, total)
                    + "; se não foi, com começar no beneficiário " + i;
            default -> "O beneficiário " + i + " já foi enviado e conferido. Para continuar sem repetir os enviados: "
                    + "começar no beneficiário " + Math.min(i + 1, total);
        };
    }

    /** Junta os avisos no resumo do cartão e faz o estado acompanhar as esperas pelo usuário. */
    private static final class Console {
        private final EstadoImpostos estado;
        private final Dialogo dialogo;
        private final StringBuilder historico = new StringBuilder();

        Console(EstadoImpostos estado, Dialogo dialogo) {
            this.estado = estado;
            this.dialogo = dialogo;
        }

        void avisar(String texto) {
            if (historico.length() > 0) historico.append('\n');
            historico.append(texto);
            estado.resumo(Fase.REINF, historico.toString());
            dialogo.avisar(texto);
        }

        /**
         * Espera o usuário. {@code idDoPasso} (ou null) é o passo do cartão que fica ESPERANDO_VOCE; os passos e o
         * resumo seguem como estão ao voltar ({@code retomar}, não {@code iniciar}). Quem chama marca o passo seguinte.
         */
        void esperar(String texto, String idDoPasso) {
            if (idDoPasso != null) estado.passo(Fase.REINF, idDoPasso, EstadoPasso.ESPERANDO_VOCE, "");
            estado.aguardarUsuario(Fase.REINF, texto);
            dialogo.esperarUsuario(texto);
            estado.retomar(Fase.REINF);
        }

        /**
         * Pergunta Sim/Não na caixa "Agora é com você"; {@code idDoPasso} fica ESPERANDO_VOCE com a pergunta enquanto
         * espera (como o "origem" do cartão 4). Quem chama marca o passo de novo depois de um Sim.
         */
        boolean confirmar(String pergunta, String idDoPasso) {
            estado.passo(Fase.REINF, idDoPasso, EstadoPasso.ESPERANDO_VOCE, pergunta);
            estado.aguardarUsuario(Fase.REINF, pergunta);
            boolean sim = dialogo.confirmar(pergunta);
            estado.retomar(Fase.REINF);
            return sim;
        }
    }
}
