package br.tesouraria.siafi.app.ui.liquidacao;

import br.tesouraria.siafi.app.ui.liquidacao.LiquidacaoView.Tom;
import br.tesouraria.siafi.core.conexao.ConexaoController;
import br.tesouraria.siafi.core.conexao.LogErros;
import br.tesouraria.siafi.core.navegacao.ExecutorSiafi;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.core.navegacao.SessaoIndisponivelException;
import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.dados.CredorRepository;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository;
import br.tesouraria.siafi.dh.dados.NeRepository;
import br.tesouraria.siafi.dh.fluxo.EntradaDh;
import br.tesouraria.siafi.dh.fluxo.Resumo;
import br.tesouraria.siafi.dh.preenchimento.CanceladoPeloUsuarioException;
import br.tesouraria.siafi.dh.ui.JanelaController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * A lógica da janela de Liquidação Automática, sem toolkit de tela. É a mesma que a janela Swing tinha: o estado fica
 * no {@link JanelaController}, todas as chamadas ao SIAFI passam pelo {@link ExecutorSiafi} (thread única) e o que
 * volta para a tela passa por {@code naTela}. Cada operação devolve um futuro que termina quando ela termina.
 */
public final class LiquidacaoController {
    private final JanelaController estado;
    private final Supplier<ConexaoController.Mensagem> abridorDeChrome;
    private final ExecutorSiafi executor;
    private final OperacoesDh operacoes;
    private final LiquidacaoView vista;
    private final Executor naTela;
    private final LogErros log;
    private final CredorRepository credores;
    private final NeRepository nes;
    private final DhLancadaRepository dhsLancadas;
    /** A caixa Não Optante na última vez em que a sugestão de origem foi pedida. */
    private boolean naoOptanteNaSugestao;
    private final Executor armazenamento;
    private String ultimaNeConsultada;
    private String neAtual;
    private String cnpjAtual;
    /** A UG logada vista no último Conferir (vazia até o primeiro): a chave da NE nos dados locais é UG + número. */
    private volatile String ugConhecida = "";
    private boolean avisouBancoIndisponivel;

    private Resumo resumo;
    /** O id da DH lançada pelo último Preencher (na lista "DHs lançadas"); -1 se não há. Só na thread de armazenamento. */
    private long idLancada = -1;
    private volatile boolean abrindoChrome;
    private boolean confirmandoPreencher;

    public LiquidacaoController(JanelaController estado, Supplier<ConexaoController.Mensagem> abridorDeChrome,
                                 ExecutorSiafi executor, OperacoesDh operacoes, LiquidacaoView vista,
                                 Executor naTela, LogErros log) {
        this(estado, abridorDeChrome, executor, operacoes, vista, naTela, log, CredorRepository.semBanco(), NeRepository.semBanco(),
                DhLancadaRepository.semBanco(), Runnable::run);
    }

    public LiquidacaoController(JanelaController estado, Supplier<ConexaoController.Mensagem> abridorDeChrome,
                                 ExecutorSiafi executor, OperacoesDh operacoes, LiquidacaoView vista,
                                 Executor naTela, LogErros log, CredorRepository credores, NeRepository nes, Executor armazenamento) {
        this(estado, abridorDeChrome, executor, operacoes, vista, naTela, log, credores, nes, DhLancadaRepository.semBanco(),
                armazenamento);
    }

    /**
     * {@code credores} e {@code armazenamento} são os dados locais: o acesso a eles roda no executor
     * {@code armazenamento} (fora da thread da janela e da do SIAFI) e uma falha nunca atrapalha o fluxo.
     */
    public LiquidacaoController(JanelaController estado, Supplier<ConexaoController.Mensagem> abridorDeChrome,
                                 ExecutorSiafi executor, OperacoesDh operacoes, LiquidacaoView vista,
                                 Executor naTela, LogErros log, CredorRepository credores, NeRepository nes, DhLancadaRepository dhsLancadas,
                                 Executor armazenamento) {
        this.credores = credores;
        this.nes = nes;
        this.dhsLancadas = dhsLancadas;
        this.armazenamento = armazenamento;
        this.estado = estado;
        this.abridorDeChrome = abridorDeChrome;
        this.executor = executor;
        this.operacoes = operacoes;
        this.vista = vista;
        this.naTela = naTela;
        this.log = log;
    }

    // ---- conexão --------------------------------------------------------------------------------------------

    public CompletableFuture<Void> abrirChrome() {
        if (abrindoChrome) {
            return CompletableFuture.completedFuture(null);
        }
        abrindoChrome = true;
        vista.conexaoOcupada(true);
        vista.mensagemConexao("Aguarde...", Tom.NEUTRO);
        return CompletableFuture.supplyAsync(abridorDeChrome).handle((mensagem, erro) -> {
            naTela.execute(() -> {
                abrindoChrome = false;
                vista.conexaoOcupada(false);
                if (erro == null) {
                    vista.mensagemConexao((mensagem.ok() ? "" : "PAROU: ") + mensagem.texto(),
                            mensagem.ok() ? Tom.OK : Tom.ERRO);
                } else {
                    log.registrar("ERRO_INESPERADO_UI", erro.getCause() != null ? erro.getCause() : erro);
                    vista.mensagemConexao("PAROU: erro inesperado. Veja o log técnico.", Tom.ERRO);
                }
                vista.estadoMudou();
            });
            return null;
        });
    }

    public CompletableFuture<Void> conectar() {
        if (abrindoChrome) {
            // Conectar espera o Chrome abrir: a mensagem de "Chrome aberto" não pode ser atropelada.
            return CompletableFuture.completedFuture(null);
        }
        estado.iniciouConexao();
        vista.avisoRodape("", Tom.NEUTRO);
        vista.mensagemConexao("Aguarde...", Tom.NEUTRO);
        vista.estadoMudou();
        return executor.executar(operacoes::titulo).handle((titulo, erro) -> {
            naTela.execute(() -> {
                if (erro == null) {
                    estado.conectou();
                    vista.mensagemConexao("Conectado. Página: " + titulo, Tom.OK);
                } else {
                    estado.falhouConexao();
                    vista.mensagemConexao("PAROU: " + mensagemDe(erro), Tom.ERRO);
                }
                vista.estadoMudou();
            });
            return null;
        });
    }

    /** Escolha do usuário: voltar à etapa de conexão sem perder o formulário (ex.: o Chrome foi fechado sem querer). */
    public void voltarParaConexao() {
        if (!estado.podeVoltarParaConexao()) {
            return;
        }
        estado.voltouParaConexao();
        resumo = null;
        vista.limparResumo();
        vista.avisoRodape("", Tom.NEUTRO);
        vista.mensagemConexao("Clique em \"Abrir Chrome\" (se precisar) e depois em \"Conectar\". "
                + "O que você digitou foi mantido.", Tom.NEUTRO);
        vista.estadoMudou();
    }

    // ---- dados locais ---------------------------------------------------------------------------------------

    /** O CNPJ do formulário chegou a 14 dígitos: se os dados locais lembram o apelido dele, a tela o sugere. */
    public void cnpjCompleto(String cnpj) {
        armazenamento.execute(() -> {
            try {
                credores.apelido(cnpj).ifPresent(apelido -> naTela.execute(() -> vista.sugerirApelido(cnpj, apelido)));
            } catch (RuntimeException e) {
                bancoFalhou(e);
            }
        });
    }

    /**
     * A NE do campo mudou: se for uma NE válida e diferente da última consultada, mostra o que os dados locais lembram
     * dela. Só informação: o Conferir sempre relê o CONNE.
     */
    public void neDigitada(String texto) {
        var ne = NumeroNE.interpretar(texto, java.time.LocalDate.now().getYear());
        if (ne.isEmpty()) {
            ultimaNeConsultada = null;
            neAtual = null;
            vista.mostrarNeLembrada("", "");
            pedirSugestaoDeOrigem();
            return;
        }
        String formatada = ne.get().formatado();
        if (formatada.equals(ultimaNeConsultada)) {
            return;
        }
        ultimaNeConsultada = formatada;
        neAtual = formatada;
        pedirSugestaoDeOrigem();
        armazenamento.execute(() -> {
            try {
                var lembrada = nes.ne(ugConhecida, formatada);
                String dica = lembrada.map(LiquidacaoController::textoDaDica).orElse("");
                String favorecido = lembrada.map(NeRepository.NeLembrada::cnpjFavorecido).orElse(null);
                naTela.execute(() -> {
                    vista.mostrarNeLembrada(formatada, dica);
                    // O credor da NE lido no CONNE (não o CNPJ que se digitou numa vez): só preenche o campo vazio.
                    if (favorecido != null && !favorecido.isBlank()) {
                        vista.sugerirCnpj(formatada, favorecido);
                    }
                });
            } catch (RuntimeException e) {
                bancoFalhou(e);
            }
        });
    }

    /** O campo do CNPJ mudou: guarda os 11 (CPF) ou 14 (CNPJ) dígitos (ou nada) e, com NE e CNPJ válidos, procura a DH de origem lembrada. */
    public void cnpjDigitado(String texto) {
        String digitos = texto == null ? "" : texto.replaceAll("\\D", "");
        cnpjAtual = digitos.length() == 11 || digitos.length() == 14 ? digitos : null;
        pedirSugestaoDeOrigem();
    }

    /** A lista de DHs lançadas pode ter mudado (NP informada): consulta de novo a sugestão do pedido atual. */
    public void reavaliarSugestoes() {
        pedirSugestaoDeOrigem();
    }

    /**
     * Com NE e CNPJ válidos, pede aos dados locais a NP da última DH registrada (mesma NE; senão, mesmo CNPJ) e a
     * mostra como sugestão. Sem um dos dois, esconde a dica. Só informação: o Conferir valida a origem como sempre.
     */
    private void pedirSugestaoDeOrigem() {
        String ne = neAtual;
        String cnpj = cnpjAtual;
        if (ne == null || cnpj == null) {
            vista.sugerirOrigens("", "", List.of());
            return;
        }
        // Com a caixa Não Optante marcada, só DH Não Optante; sem ela, como sempre (sem filtro).
        Optional<ClassificacaoNp> exigida = vista.naoOptante() ? Optional.of(ClassificacaoNp.NAO_OPTANTE) : Optional.empty();
        armazenamento.execute(() -> {
            try {
                var origens = dhsLancadas.origensSugeridas(ugConhecida, ne, cnpj, exigida,
                        br.tesouraria.siafi.dh.dados.SugestoesDeOrigem.MAXIMO);
                naTela.execute(() -> vista.sugerirOrigens(ne, cnpj, origens));
            } catch (RuntimeException e) {
                bancoFalhou(e);
            }
        });
    }

    private static String textoDaDica(NeRepository.NeLembrada ne) {
        var data = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
        StringBuilder t = new StringBuilder();
        if (ne.descricao() != null && !ne.descricao().isBlank()) {
            t.append("Descrição lembrada");
            if (ne.lidoEm() != null) {
                t.append(" (lida em ").append(ne.lidoEm().format(data)).append(")");
            }
            t.append(": ").append(ne.descricao());
        }
        if (ne.valorALiquidar() != null) {
            var formato = java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag("pt-BR"));
            formato.setMinimumFractionDigits(2);
            formato.setMaximumFractionDigits(2);
            t.append(t.length() > 0 ? "  |  " : "").append("Último Valor a Liquidar visto: R$ ")
                    .append(formato.format(ne.valorALiquidar()));
            if (ne.lidoEm() != null) {
                t.append(" em ").append(ne.lidoEm().format(data));
            }
            t.append(" (o Conferir relê o CONNE)");
        } else if (t.length() > 0) {
            t.append("  (o Conferir relê o CONNE)");
        }
        if (ne.cnpjFavorecido() != null && !ne.cnpjFavorecido().isBlank()) {
            t.append(t.length() > 0 ? "  |  " : "").append("Credor da NE (CONNE): ").append(ne.cnpjFavorecido())
                    .append(" (preenche o CNPJ se estiver vazio)");
        }
        return t.toString();
    }

    /** Depois de um Conferir com sucesso: apelido, NE (com subelemento e valor visto) e nome do credor. */
    private void lembrarDoConferir(EntradaDh entrada, Resumo r) {
        armazenamento.execute(() -> {
            try {
                var pedido = r.pedido();
                credores.salvarApelido(entrada.cnpj(), entrada.apelido());
                nes.salvar(new NeRepository.NeLembrada(pedido.ne().formatado(), pedido.cnpj(), pedido.descricaoNe(),
                        pedido.subelementoEsperado(), r.leitura().valorALiquidar(), java.time.LocalDate.now(),
                        favorecidoOuNulo(r), r.leitura().ug()));
                if (!r.leitura().ug().isEmpty()) {
                    ugConhecida = r.leitura().ug();
                }
                // O nome lido é o do favorecido da NE: só serve ao CNPJ do pedido se for o mesmo credor.
                if (r.leitura().documentoFavorecido().equals(pedido.cnpj()) && !r.leitura().nomeFavorecido().isBlank()) {
                    credores.salvarNome(pedido.cnpj(), r.leitura().nomeFavorecido());
                }
                ultimaNeConsultada = null;
            } catch (RuntimeException e) {
                bancoFalhou(e);
            }
        });
    }

    /**
     * Depois de um Preencher que chegou ao Confirmar do Pré-Doc sem parar: guarda a DH como "preenchida" e as NFs dela.
     * Uma parada no meio não passa por aqui. Só o usuário muda a situação depois (informar a NP ou descartar).
     */
    private void lembrarDoPreencher(Resumo aprovado) {
        armazenamento.execute(() -> {
            try {
                idLancada = dhsLancadas.registrarPreenchida(aprovado.pedido(), favorecidoOuNulo(aprovado),
                        aprovado.leitura().ug(), aprovado.tipo());
            } catch (RuntimeException e) {
                bancoFalhou(e);
            }
        });
    }

    /** O CNPJ do favorecido da NE como o CONNE mostrou, ou nulo se a tela não o mostrou. */
    private static String favorecidoOuNulo(Resumo r) {
        String documento = r.leitura().documentoFavorecido();
        return documento == null || documento.isBlank() ? null : documento;
    }

    /** Os dados locais são conveniência: avisa uma vez, registra no log técnico e segue sem eles. */
    private void bancoFalhou(RuntimeException erro) {
        log.registrar("BANCO_LOCAL_FALHOU", erro);
        naTela.execute(() -> {
            if (!avisouBancoIndisponivel) {
                avisouBancoIndisponivel = true;
                vista.avisoRodape("Não consegui usar os dados locais (apelidos lembrados). "
                        + "A ferramenta continua funcionando normalmente.", Tom.NEUTRO);
            }
        });
    }

    // ---- Conferir e Preencher -------------------------------------------------------------------------------

    public CompletableFuture<Void> conferir() {
        EntradaDh entrada;
        try {
            // Entrada inválida é recusada aqui, antes de abrir o SIAFI e sem apagar o que o usuário digitou.
            entrada = vista.lerEntrada().exigirValida();
        } catch (IllegalArgumentException e) {
            vista.mensagemEntrada(e.getMessage(), Tom.ERRO);
            return CompletableFuture.completedFuture(null);
        }
        vista.mensagemEntrada(" ", Tom.NEUTRO);
        EntradaDh conferida = entrada;
        estado.iniciouConferir();
        vista.avisoRodape("", Tom.NEUTRO);
        vista.limparResumo();
        resumo = null;
        vista.estadoMudou();
        List<String> leitura = Collections.synchronizedList(new ArrayList<>());
        CompletableFuture<Void> fim = new CompletableFuture<>();
        CompletableFuture<Optional<String>> alerta = alertaDeClassificacao(conferida);
        executor.executar(navegador -> {
            // A trava vem antes de qualquer leitura no SIAFI: o histórico local contradiz a caixa, o usuário confirma ou corrige.
            Optional<String> contradicao = alerta.join();
            if (contradicao.isPresent() && !vista.confirmador().confirmarClassificacao(contradicao.get())) {
                throw new CanceladoPeloUsuarioException();
            }
            return operacoes.conferir(navegador, conferida, vista.confirmador(), linha -> {
                leitura.add(linha);
                naTela.execute(() -> vista.resumoAoVivo(linha));
            });
        }).whenComplete((r, erro) -> {
            if (erro != null) {
                naTela.execute(() -> {
                    tratarErro(erro);
                    vista.estadoMudou();
                    fim.complete(null);
                });
                return;
            }
            // A consulta aos dados locais roda na thread de armazenamento; a tela só recebe o resumo já com o aviso.
            armazenamento.execute(() -> {
                List<String> avisosLocais = avisosDeNfJaLancada(r);
                naTela.execute(() -> {
                    Resumo mostrado = r.comAvisos(avisosLocais);
                    resumo = mostrado;
                    estado.conferiu();
                    vista.resumoPronto(mostrado, List.copyOf(leitura));
                    lembrarDoConferir(conferida, r);
                    vista.estadoMudou();
                    fim.complete(null);
                });
            });
        });
        return fim;
    }

    /**
     * A trava de Optante e Não Optante: consulta o histórico do CNPJ nos dados locais, na thread do banco. Sem NE ou CNPJ
     * válidos, ou com falha do banco, não há o que avisar (o banco nunca atrapalha o fluxo).
     */
    private CompletableFuture<Optional<String>> alertaDeClassificacao(EntradaDh entrada) {
        CompletableFuture<Optional<String>> resposta = new CompletableFuture<>();
        Optional<String> ne = NumeroNE.interpretar(entrada.ne(), java.time.LocalDate.now().getYear())
                .map(NumeroNE::formatado);
        boolean naoOptante = entrada.deducao() != null;
        String cnpj = entrada.cnpj();
        String ug = ugConhecida;
        if (ne.isEmpty()) {
            resposta.complete(Optional.empty());
            return resposta;
        }
        armazenamento.execute(() -> {
            try {
                resposta.complete(dhsLancadas.alertaDeClassificacao(ug, ne.get(), cnpj, naoOptante));
            } catch (RuntimeException e) {
                bancoFalhou(e);
                resposta.complete(Optional.empty());
            }
        });
        return resposta;
    }

    /** As NFs do pedido que já foram lançadas em outra DH não descartada. Só aviso: nunca bloqueia nada. */
    private List<String> avisosDeNfJaLancada(Resumo r) {
        try {
            return dhsLancadas.nfsJaLancadas(r.pedido().cnpj(), r.pedido().nfs()).stream()
                    .map(DhLancadaRepository.NfJaLancada::aviso).toList();
        } catch (RuntimeException e) {
            bancoFalhou(e);
            return List.of();
        }
    }

    public CompletableFuture<Void> preencher() {
        // Uma célula ainda em edição muda o formulário: grava e, se o resumo deixou de valer, não preenche.
        vista.confirmarEdicao();
        if (!estado.podePreencher()) {
            return CompletableFuture.completedFuture(null);
        }
        if (resumo == null) {
            vista.mensagemEntrada("O resumo não está mais disponível. Clique em Conferir de novo.", Tom.ERRO);
            return CompletableFuture.completedFuture(null);
        }
        if (confirmandoPreencher) {
            // Já há uma confirmação aberta: uma segunda só empilharia perguntas.
            return CompletableFuture.completedFuture(null);
        }
        confirmandoPreencher = true;
        CompletableFuture<Void> fim = new CompletableFuture<>();
        vista.pedirConfirmacaoDoPreencher(confirmou -> {
            confirmandoPreencher = false;
            // A resposta pode chegar depois de o resumo perder a validade (formulário mudou, sessão caiu).
            if (!confirmou || resumo == null || !estado.podePreencher()) {
                fim.complete(null);
                return;
            }
            Resumo aprovado = resumo;
            vista.limparDetalhes();
            estado.iniciouPreencher(aprovado.naoOptante(),
                    aprovado.tipo() == br.tesouraria.siafi.dh.regras.TipoDespesa.SERVICO);
            vista.estadoMudou();
            executor.executar(navegador -> operacoes.preencher(navegador, aprovado,
                    tela -> naTela.execute(() -> {
                        estado.telaConcluida(tela);
                        vista.resultadoDeTela(tela);
                        vista.estadoMudou();
                    }))).whenComplete((telas, erro) -> {
                        terminouPreencher(aprovado, erro);
                        fim.complete(null);
                    });
        });
        return fim;
    }

    /**
     * "Tentar Novamente", só depois de um clique que ficou sem resposta a tempo (rede lenta): não clica de novo.
     * Espera a tela que o clique deveria abrir, lê o que faltava e segue o Preencher do ponto em que parou.
     */
    public CompletableFuture<Void> tentarNovamente() {
        if (!estado.podeTentarNovamente() || resumo == null || !operacoes.podeRetomar()) {
            return CompletableFuture.completedFuture(null);
        }
        Resumo aprovado = resumo;
        CompletableFuture<Void> fim = new CompletableFuture<>();
        estado.retomouPreencher();
        vista.estadoMudou();
        executor.executar(navegador -> operacoes.retomar()).whenComplete((telas, erro) -> {
            terminouPreencher(aprovado, erro);
            fim.complete(null);
        });
        return fim;
    }

    private void terminouPreencher(Resumo aprovado, Throwable erro) {
        naTela.execute(() -> {
            if (erro == null) {
                estado.concluiu();
                lembrarDoPreencher(aprovado);
            } else {
                tratarErro(erro);
            }
            vista.estadoMudou();
        });
    }

    /**
     * "Registrar n° NP": depois que o usuário clicou em Registrar no SIAFI, lê o número da NP só
     * na mensagem do SIAFI (sem clicar nem navegar), mostra e pergunta "atualizar índice?". Com Sim, a DH lançada vira
     * registrada com essa NP. Sem número na mensagem, o usuário informa a NP na tela DHs Lançadas, como antes.
     */
    public CompletableFuture<Void> lerNpRegistrada() {
        if (estado.estado() != JanelaController.Estado.CONCLUIDA || resumo == null) {
            return CompletableFuture.completedFuture(null);
        }
        Resumo aprovado = resumo;
        CompletableFuture<Void> fim = new CompletableFuture<>();
        vista.mensagemRegistro("Lendo a mensagem do SIAFI...", Tom.NEUTRO);
        executor.executar(navegador -> operacoes.npRegistrada(navegador, aprovado.pedido().numeroDhOrigem()))
                .whenComplete((np, erro) -> naTela.execute(() -> {
                    if (erro != null) {
                        Throwable causa = erro instanceof CompletionException && erro.getCause() != null
                                ? erro.getCause() : erro;
                        vista.mensagemRegistro("Não consegui ler a tela do SIAFI (" + causa.getMessage()
                                + "). Informe a nota de pagamento na tela DHs Lançadas.", Tom.ERRO);
                        fim.complete(null);
                    } else if (np.isEmpty()) {
                        vista.mensagemRegistro("Não achei o número da nota de pagamento na mensagem do SIAFI. Confira se "
                                + "o registro terminou e informe a nota de pagamento na tela DHs Lançadas.", Tom.ERRO);
                        fim.complete(null);
                    } else {
                        String numero = np.get();
                        vista.perguntar("Atualizar índice?", "O SIAFI mostra a nota de pagamento " + numero
                                        + " registrada.\n\nAtualizar o índice (DHs lançadas) com ela?",
                                List.of("Atualizar", "Não atualizar"), 1, i -> {
                                    if (i == 0) {
                                        gravarNpRegistrada(numero, fim);
                                    } else {
                                        vista.mensagemRegistro("Índice não atualizado. Você pode informar a nota de "
                                                + "pagamento depois, na tela DHs Lançadas.", Tom.NEUTRO);
                                        fim.complete(null);
                                    }
                                });
                    }
                }));
        return fim;
    }

    private void gravarNpRegistrada(String np, CompletableFuture<Void> fim) {
        armazenamento.execute(() -> {
            try {
                if (idLancada < 0) {
                    naTela.execute(() -> vista.mensagemRegistro("Esta DH não está na lista de DHs lançadas; informe a nota "
                            + "de pagamento na tela DHs Lançadas.", Tom.ERRO));
                } else {
                    dhsLancadas.informarNp(idLancada, np);
                    naTela.execute(() -> vista.mensagemRegistro("Índice atualizado: a DH ficou registrada com a nota de "
                            + "pagamento " + np + ".", Tom.OK));
                }
            } catch (RuntimeException e) {
                bancoFalhou(e);
            } finally {
                fim.complete(null);
            }
        });
    }

    /** Esvazia o formulário inteiro (só a tela da ferramenta; o SIAFI não é tocado). */
    public void limparPedido() {
        if (!estado.formularioEditavel()) {
            return;
        }
        vista.limparFormulario();
        vista.mensagemEntrada(" ", Tom.NEUTRO);
        formularioMudou();
    }

    public void novaDh() {
        estado.novaDh();
        vista.mensagemRegistro("", Tom.NEUTRO);
        vista.limparFormulario();
        vista.limparResumo();
        vista.limparDetalhes();
        resumo = null;
        vista.mensagemEntrada(" ", Tom.NEUTRO);
        vista.estadoMudou();
    }

    /** Só o resumo ainda válido perde a validade com uma mudança; durante Conferir ou Preencher o formulário está travado. */
    public void formularioMudou() {
        boolean naoOptanteAgora = vista.naoOptante();
        if (naoOptanteAgora != naoOptanteNaSugestao) {
            // A caixa Não Optante mudou: a DH de origem sugerida depende dela.
            naoOptanteNaSugestao = naoOptanteAgora;
            pedirSugestaoDeOrigem();
        }
        if (estado.estado() == JanelaController.Estado.COM_RESUMO) {
            estado.formularioMudou();
            vista.limparResumo();
            resumo = null;
            vista.estadoMudou();
        }
    }

    /** Fechar no meio do Preencher pode deixar um rascunho aberto no SIAFI: a tela pede confirmação. */
    public boolean confirmarAoFechar() {
        return estado.confirmarAoFechar();
    }

    public void fechar() {
        executor.close();
    }

    // ---- erros ----------------------------------------------------------------------------------------------

    private void tratarErro(Throwable erro) {
        Throwable causa = (erro instanceof CompletionException || erro instanceof ExecutionException)
                && erro.getCause() != null ? erro.getCause() : erro;
        if (causa instanceof CanceladoPeloUsuarioException) {
            estado.conferiuCancelado();
            vista.mensagemEntrada(causa.getMessage(), Tom.NEUTRO);
        } else if (causa instanceof br.tesouraria.siafi.dh.fluxo.DivisaoNecessariaException divisao) {
            estado.conferiuCancelado();
            vista.divisaoNecessaria(divisao);
            vista.mensagemEntrada(divisao.getMessage(), Tom.NEUTRO);
        } else if (causa instanceof SessaoIndisponivelException indisponivel) {
            estado.sessaoPerdida(indisponivel.getMessage());
            resumo = null;
            vista.limparResumo();
            String orientacao = indisponivel.getMessage()
                    + " Clique em \"Abrir Chrome\" e depois em \"Conectar\". O que você digitou foi mantido.";
            vista.mensagemConexao("PAROU: " + orientacao, Tom.ERRO);
            vista.avisoRodape("A ferramenta não está conectada ao Chrome. " + orientacao, Tom.ERRO);
        } else if (causa instanceof ParadaNoSiafiException parou) {
            log.registrar("JANELA_PAROU", parou);
            estado.parou(parou.onde(), parou.respostaSiafi(), parou.semEfeito(),
                    parou.cliqueSemResposta() && operacoes.podeRetomar());
        } else {
            log.registrar("ERRO_INESPERADO_UI", causa);
            estado.parou("Erro inesperado (" + causa.getClass().getSimpleName() + "). Veja o log técnico.", null);
        }
    }

    private static String mensagemDe(Throwable erro) {
        Throwable causa = erro.getCause() != null ? erro.getCause() : erro;
        return causa instanceof ParadaNoSiafiException p ? p.onde()
                : causa instanceof SessaoIndisponivelException s ? s.getMessage()
                : "erro inesperado (" + causa.getClass().getSimpleName() + ").";
    }
}
