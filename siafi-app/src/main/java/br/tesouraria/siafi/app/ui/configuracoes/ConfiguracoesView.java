package br.tesouraria.siafi.app.ui.configuracoes;

import br.tesouraria.siafi.app.ui.VersaoApp;
import br.tesouraria.siafi.app.ui.liquidacao.AvisoPanel;
import br.tesouraria.siafi.app.ui.tema.OpcaoMovimento;
import br.tesouraria.siafi.app.ui.tema.OpcaoTema;
import br.tesouraria.siafi.app.ui.tema.Preferencias;
import br.tesouraria.siafi.core.calendario.ArquivosDeFeriados;
import br.tesouraria.siafi.impostos.ui.UnidadesImpostos;
import java.time.LocalDate;
import java.util.concurrent.Executor;
import java.util.function.IntConsumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * As Configurações num lugar só: unidades, dia de vencimento, feriados, aparência e cópia de segurança. Só mexe em
 * arquivos deste computador, nunca no SIAFI. Não guarda senha nem dado do certificado.
 */
public final class ConfiguracoesView extends StackPane {
    private final VBox lista = new VBox(16);
    private final UnidadesConfigPanel unidades;
    private final FeriadosPanel feriados;
    private final Spinner<Integer> dia;
    private final Button tema;
    private final CheckBox animacoes;
    private final AvisoPanel painel;
    private BackupPanel backup;

    /** {@code aoMudarDia} recebe o novo dia de vencimento assim que ele muda. */
    public ConfiguracoesView(UnidadesImpostos unidades, Preferencias preferencias, ArquivosDeFeriados arquivos,
                             IntConsumer aoMudarDia) {
        getStyleClass().add("corpo-tela");
        Label titulo = new Label("Configurações");
        titulo.getStyleClass().add("titulo-tela");
        this.unidades = new UnidadesConfigPanel(unidades);
        feriados = new FeriadosPanel(arquivos, LocalDate.now().getYear());
        dia = new Spinner<>(Preferencias.PRIMEIRO_DIA, Preferencias.ULTIMO_DIA, preferencias.diaVencimento());
        dia.setEditable(false);
        dia.setPrefWidth(80);
        dia.setAccessibleText("Dia de vencimento das DARFs");
        dia.valueProperty().addListener((o, antes, agora) -> {
            preferencias.gravarDiaVencimento(agora);
            aoMudarDia.accept(agora);
        });
        tema = OpcaoTema.botao(preferencias);
        animacoes = OpcaoMovimento.caixa(preferencias);
        lista.getChildren().addAll(titulo, this.unidades,
                cartao("Vencimento dos impostos", "O dia que o cartão 1 dos Impostos já traz preenchido. Ele ainda pode "
                        + "ser mudado lá, mês a mês.", new Label("Dia:"), dia),
                feriados,
                cartao("Aparência", "Vale só para este computador.", tema, animacoes));
        Label versao = new Label(VersaoApp.paraExibir());
        versao.getStyleClass().add("nota-rodape");
        lista.getChildren().add(versao);
        lista.setPadding(new Insets(24));
        ScrollPane rolagem = new ScrollPane(lista);
        rolagem.setFitToWidth(true);
        rolagem.getStyleClass().add("rolagem");
        getChildren().add(rolagem);
        painel = AvisoPanel.sobre(this);
    }

    private static VBox cartao(String titulo, String nota, javafx.scene.Node... controles) {
        Label rotulo = new Label(titulo);
        rotulo.getStyleClass().add("secao-titulo");
        Label texto = new Label(nota);
        texto.setWrapText(true);
        texto.getStyleClass().add("rotulo-campo");
        HBox linha = new HBox(16, controles);
        linha.setAlignment(Pos.CENTER_LEFT);
        VBox cartao = new VBox(10, rotulo, texto, linha);
        cartao.getStyleClass().add("cartao");
        return cartao;
    }

    /** Acrescenta o cartão de exportar e importar os dados. Sem isto a tela não o tem. */
    public void habilitarBackup(BackupPanel.Transferencia transferencia, BackupPanel.Arquivos arquivos,
                                Executor armazenamento, Executor naTela) {
        backup = new BackupPanel(transferencia, arquivos, armazenamento, naTela, painel);
        // Antes da versão, que fecha a tela.
        lista.getChildren().add(lista.getChildren().size() - 1, backup);
    }

    /** Ao voltar à tela: relê as unidades, sem pisar no que foi digitado e ainda não guardado. */
    public void atualizar() {
        unidades.atualizar();
    }

    public UnidadesConfigPanel unidades() {
        return unidades;
    }

    public FeriadosPanel feriados() {
        return feriados;
    }

    public Spinner<Integer> dia() {
        return dia;
    }

    public Button botaoTema() {
        return tema;
    }

    public CheckBox caixaAnimacoes() {
        return animacoes;
    }

    /** Nulo enquanto {@link #habilitarBackup} não foi chamado. */
    public BackupPanel backup() {
        return backup;
    }

    public AvisoPanel painel() {
        return painel;
    }
}
