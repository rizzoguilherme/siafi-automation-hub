package br.tesouraria.siafi.app.ui.lancadas;

import br.tesouraria.siafi.app.ui.liquidacao.AvisoPanel;
import br.tesouraria.siafi.core.conexao.ConexaoController;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * O quadro "Catálogo de notas de pagamento" da tela DHs lançadas: abrir o Chrome, atualizar o catálogo (Matriz e
 * Secundária), interromper, continuar de onde uma atualização parou e a tabela com o que já está guardado. Só lê o
 * SIAFI. A pergunta de troca de UG aparece no painel da tela.
 */
public final class CatalogoNpPanel extends VBox {
    static final String TEXTO = "Lê no CONDH as notas de pagamento realizadas do ano, Optantes ou não, da Matriz e da "
            + "Secundária (unidades gestoras definidas na tela Impostos Retidos), e guarda neste computador para a busca "
            + "da origem ficar mais rápida. Só lê o SIAFI. Abra o Chrome da ferramenta e entre no SIAFI antes. A primeira "
            + "vez pode demorar; as seguintes leem só as notas novas.";

    private final AtualizacaoCatalogo atualizacao;
    private final Supplier<List<AtualizacaoCatalogo.Alvo>> alvos;
    private final Supplier<ConexaoController.Mensagem> abridorDeChrome;
    private final Supplier<List<NpCatalogada>> catalogo;
    private final CatalogoNpTabela tabela = new CatalogoNpTabela();
    private final Button continuar = new Button("Continuar de onde parou");
    private final Executor emFundo;
    private final Executor naTela;
    private final Button abrirChrome = new Button("Abrir Chrome");
    private final Button atualizar = new Button("Atualizar catálogo de NPs");
    private final CheckBox relerTodas = new CheckBox("Reler também as já conhecidas");
    private final Button interromper = new Button("Interromper");
    private final Label andamento = new Label();
    private final Label resumo = new Label();
    private AvisoPanel painel;
    private boolean rodando;

    public CatalogoNpPanel(AtualizacaoCatalogo atualizacao, Supplier<List<AtualizacaoCatalogo.Alvo>> alvos,
                           Supplier<List<NpCatalogada>> catalogo, Supplier<ConexaoController.Mensagem> abridorDeChrome,
                           Executor emFundo, Executor naTela) {
        super(8);
        this.atualizacao = atualizacao;
        this.alvos = alvos;
        this.catalogo = catalogo;
        this.abridorDeChrome = abridorDeChrome;
        this.emFundo = emFundo;
        this.naTela = naTela;
        Label titulo = new Label("Catálogo de notas de pagamento");
        titulo.getStyleClass().add("rotulo-campo");
        titulo.setStyle("-fx-font-weight: bold;");
        Label nota = new Label(TEXTO);
        nota.setWrapText(true);
        nota.getStyleClass().add("rotulo-campo");
        abrirChrome.getStyleClass().add("botao-secundario");
        atualizar.getStyleClass().add("botao-principal");
        interromper.getStyleClass().add("botao-secundario");
        interromper.setDisable(true);
        continuar.getStyleClass().add("botao-principal");
        continuar.setVisible(false);
        continuar.setManaged(false);
        continuar.setOnAction(e -> continuar());
        abrirChrome.setOnAction(e -> abrirOChrome());
        atualizar.setOnAction(e -> atualizar());
        interromper.setOnAction(e -> {
            interromper.setDisable(true);
            andamento.setText("Interrompendo depois da nota de pagamento atual...");
            atualizacao.interromper();
        });
        andamento.setWrapText(true);
        resumo.setWrapText(true);
        HBox botoes = new HBox(12, abrirChrome, atualizar, continuar, relerTodas, interromper);
        botoes.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(titulo, nota, botoes, andamento, resumo, tabela);
        recarregarTabela();
    }

    /** O painel de perguntas da tela onde o quadro está. */
    void usarPainel(AvisoPanel painel) {
        this.painel = painel;
    }

    Button botaoAtualizar() {
        return atualizar;
    }

    Button botaoInterromper() {
        return interromper;
    }

    Label resumo() {
        return resumo;
    }

    Button botaoContinuar() {
        return continuar;
    }

    CatalogoNpTabela tabela() {
        return tabela;
    }

    /** Relê o catálogo do banco (fora da thread da tela) e mostra na tabela. Falha do banco só deixa a tabela vazia. */
    void recarregarTabela() {
        emFundo.execute(() -> {
            List<NpCatalogada> lidas;
            Map<String, String> nomes = new LinkedHashMap<>();
            try {
                lidas = catalogo.get();
                for (AtualizacaoCatalogo.Alvo a : alvos.get()) {
                    if (!a.ug().isBlank()) {
                        nomes.put(a.ug().strip(), a.nome());
                    }
                }
            } catch (RuntimeException e) {
                naTela.execute(() -> tabela.semCatalogo("Não consegui ler o catálogo neste computador."));
                return;
            }
            naTela.execute(() -> tabela.mostrar(lidas, nomes));
        });
    }

    private void abrirOChrome() {
        abrirChrome.setDisable(true);
        emFundo.execute(() -> {
            ConexaoController.Mensagem m;
            try {
                m = abridorDeChrome.get();
            } catch (RuntimeException e) {
                m = new ConexaoController.Mensagem(false, "Não consegui abrir o Chrome da ferramenta.");
            }
            ConexaoController.Mensagem resposta = m;
            naTela.execute(() -> {
                andamento.setText(resposta.ok() ? "Chrome aberto. Entre no SIAFI com o token e deixe só essa aba." : resposta.texto());
                abrirChrome.setDisable(false);
            });
        });
    }

    private void atualizar() {
        if (rodando) {
            return;
        }
        List<AtualizacaoCatalogo.Alvo> lista = alvos.get();
        comecar();
        andamento.setText(lista.stream().anyMatch(a -> a.ug().isEmpty())
                ? "Nenhuma unidade com unidade gestora definida na tela Impostos Retidos: atualizo só a unidade gestora "
                        + "em que o SIAFI está."
                : "Atualizando " + String.join(" e ", lista.stream().map(AtualizacaoCatalogo.Alvo::nome).toList()) + "...");
        CompletableFuture<String> futuro = atualizacao.atualizar(lista, relerTodas.isSelected(), this::perguntarTroca,
                texto -> naTela.execute(() -> andamento.setText(texto)));
        futuro.whenComplete((texto, erro) -> naTela.execute(() -> terminar(texto, erro)));
    }

    private void continuar() {
        if (rodando || atualizacao.parada().isEmpty()) {
            return;
        }
        AtualizacaoCatalogo.Parada p = atualizacao.parada().get();
        comecar();
        andamento.setText(p.unidade() + ": continuando da página " + p.pagina() + "...");
        CompletableFuture<String> futuro = atualizacao.continuar(this::perguntarTroca,
                texto -> naTela.execute(() -> andamento.setText(texto)));
        futuro.whenComplete((texto, erro) -> naTela.execute(() -> terminar(texto, erro)));
    }

    private void comecar() {
        rodando = true;
        atualizar.setDisable(true);
        continuar.setVisible(false);
        continuar.setManaged(false);
        interromper.setDisable(false);
        resumo.getStyleClass().removeAll("estado-ok", "estado-parou");
        resumo.setText("");
    }

    private void terminar(String texto, Throwable erro) {
        rodando = false;
        atualizar.setDisable(false);
        interromper.setDisable(true);
        recarregarTabela();
        if (erro == null) {
            resumo.setText(texto);
            resumo.getStyleClass().add("estado-ok");
            return;
        }
        Throwable causa = erro instanceof CompletionException && erro.getCause() != null ? erro.getCause() : erro;
        resumo.setText(textoDaParada(causa, atualizacao.parada().orElse(null)));
        resumo.getStyleClass().add("estado-parou");
        boolean podeContinuar = atualizacao.parada().isPresent();
        continuar.setVisible(podeContinuar);
        continuar.setManaged(podeContinuar);
    }

    /** O que mostrar quando a atualização para: onde parou, quantas ficaram guardadas e o que o SIAFI respondeu. */
    static String textoDaParada(Throwable causa, AtualizacaoCatalogo.Parada p) {
        StringBuilder t = new StringBuilder("O catálogo parou");
        if (p != null) {
            t.append(" na ").append(p.unidade());
            if (p.paginas() > 0) {
                t.append(", página ").append(p.pagina()).append(" de ").append(p.paginas());
            }
            t.append(", com ").append(p.guardadas()).append(" nota(s) de pagamento guardada(s) nesta unidade");
            if (!p.ultimaGuardada().isEmpty()) {
                t.append(" (a última, ").append(p.ultimaGuardada()).append(")");
            }
        }
        t.append(": ").append(causa.getMessage());
        if (causa instanceof ParadaNoSiafiException ps && ps.respostaSiafi() != null) {
            t.append("\nO SIAFI respondeu: ").append(ps.respostaSiafi());
        }
        if (p != null && !p.resumoAntes().isBlank()) {
            t.append("\nAntes de parar: ").append(p.resumoAntes().strip().replace("\n", " "));
        }
        t.append(p != null
                ? "\nTudo o que foi lido ficou guardado (veja a tabela abaixo). A ferramenta não tenta de novo sozinha: "
                        + "confira o SIAFI (sessão, rede, aba única) e clique em Continuar de onde parou."
                : "\nTudo o que foi lido ficou guardado. Confira o SIAFI e clique em Atualizar de novo.");
        return t.toString();
    }

    /** Chamado na thread do SIAFI: pergunta no painel da tela e espera. Sem painel, ou se a janela fechar, não troca. */
    private boolean perguntarTroca(String unidade, String ugAtual, String ugDesejada) {
        if (painel == null) {
            return false;
        }
        CompletableFuture<Integer> resposta = new CompletableFuture<>();
        try {
            naTela.execute(() -> painel.perguntar("Trocar a UG do SIAFI",
                    "Para atualizar o catálogo da " + unidade + ", o SIAFI precisa estar na UG " + ugDesejada
                            + " e está na " + ugAtual + ".\n\nTrocar a UG do SIAFI agora? Sem trocar, a " + unidade
                            + " fica de fora desta vez.",
                    List.of("Trocar a UG", "Não trocar"), 1, resposta::complete));
            return resposta.get() == 0;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | RuntimeException e) {
            return false;
        }
    }
}
