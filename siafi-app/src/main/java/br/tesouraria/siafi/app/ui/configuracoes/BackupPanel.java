package br.tesouraria.siafi.app.ui.configuracoes;

import br.tesouraria.siafi.app.dados.DadosTransferService.Comparacao;
import br.tesouraria.siafi.app.ui.liquidacao.AvisoPanel;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Exportar e importar o banco local. Importar substitui os dados (com cópia de segurança antes) e só depois de
 * confirmar. O acesso aos dados roda no executor de armazenamento, nunca na thread da janela.
 */
public final class BackupPanel extends VBox {
    /** As três chamadas rodam no executor de armazenamento. */
    public interface Transferencia {
        void exportar(Path destino);

        Comparacao comparar(Path origem);

        /** Devolve o caminho da cópia de segurança (nulo se não havia banco). */
        Path importar(Path origem);
    }

    /** Onde o usuário escolhe o arquivo (a janela do Windows; nos testes, um valor fixo). Nulo = cancelou. */
    public interface Arquivos {
        Path paraSalvar(String nomeSugerido);

        Path paraAbrir();
    }

    private final Transferencia transferencia;
    private final Arquivos arquivos;
    private final Executor armazenamento;
    private final Executor naTela;
    private final AvisoPanel painel;
    private final Button exportar = new Button("Exportar dados…");
    private final Button importar = new Button("Importar dados…");
    private final Label mensagem = new Label();

    public BackupPanel(Transferencia transferencia, Arquivos arquivos, Executor armazenamento, Executor naTela,
                       AvisoPanel painel) {
        super(10);
        this.transferencia = transferencia;
        this.arquivos = arquivos;
        this.armazenamento = armazenamento;
        this.naTela = naTela;
        this.painel = painel;
        getStyleClass().add("cartao");
        Label titulo = new Label("Cópia de segurança");
        titulo.getStyleClass().add("secao-titulo");
        exportar.getStyleClass().add("botao-secundario");
        importar.getStyleClass().add("botao-secundario");
        exportar.setOnAction(e -> exportar());
        importar.setOnAction(e -> escolherParaImportar());
        Label aviso = new Label("O arquivo exportado tem CNPJs e NFs: trate-o como dado do órgão. Importar substitui os "
                + "dados deste computador (a ferramenta guarda uma cópia de segurança antes).");
        aviso.setWrapText(true);
        aviso.getStyleClass().add("rotulo-campo");
        mensagem.setWrapText(true);
        mensagem.managedProperty().bind(mensagem.textProperty().isNotEmpty());
        mensagem.visibleProperty().bind(mensagem.managedProperty());
        HBox linha = new HBox(12, exportar, importar);
        linha.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(titulo, aviso, linha, mensagem);
    }

    private void exportar() {
        Path destino = arquivos.paraSalvar("dados-" + LocalDate.now() + ".db");
        if (destino == null) {
            return;
        }
        transferir(() -> {
            transferencia.exportar(destino);
            return "Dados exportados para " + destino.getFileName() + ". Guarde o arquivo como dado do órgão.";
        });
    }

    private void escolherParaImportar() {
        Path origem = arquivos.paraAbrir();
        if (origem == null) {
            return;
        }
        armazenamento.execute(() -> {
            try {
                Comparacao c = transferencia.comparar(origem);
                naTela.execute(() -> painel.perguntar("Importar dados",
                        "Isto SUBSTITUI os dados deste computador pelos do arquivo. Não há mesclagem.\n\n"
                                + "Agora: " + c.atual().texto() + "\nArquivo: " + c.novo().texto()
                                + "\n\nAntes da troca a ferramenta guarda uma cópia de segurança ao lado do banco.",
                        List.of("Cancelar", "Importar e substituir"), 0, resposta -> {
                            if (resposta == 1) {
                                transferir(() -> {
                                    Path backup = transferencia.importar(origem);
                                    return "Dados importados."
                                            + (backup == null ? "" : " Cópia de segurança: " + backup.getFileName() + ".");
                                });
                            }
                        }));
            } catch (RuntimeException e) {
                naTela.execute(() -> mostrar(motivo(e), true));
            }
        });
    }

    /** Roda a operação fora da thread da janela; o texto devolvido ou o motivo da falha vai para a tela. */
    private void transferir(Supplier<String> operacao) {
        armazenamento.execute(() -> {
            try {
                String texto = operacao.get();
                naTela.execute(() -> mostrar(texto, false));
            } catch (RuntimeException e) {
                naTela.execute(() -> mostrar(motivo(e), true));
            }
        });
    }

    private static String motivo(RuntimeException e) {
        return e.getMessage() == null ? "Não consegui concluir." : e.getMessage();
    }

    private void mostrar(String texto, boolean erro) {
        mensagem.setText(texto);
        mensagem.getStyleClass().removeAll("estado-parou", "estado-ok");
        mensagem.getStyleClass().add(erro ? "estado-parou" : "estado-ok");
    }

    /** Um aviso vindo de fora (por exemplo, o banco local não abriu). */
    public void avisar(String texto) {
        mostrar(texto, true);
    }

    public Button botaoExportar() {
        return exportar;
    }

    public Button botaoImportar() {
        return importar;
    }

    public String mensagem() {
        return mensagem.getText();
    }
}
