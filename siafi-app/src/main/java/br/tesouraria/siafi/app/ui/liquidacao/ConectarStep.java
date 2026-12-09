package br.tesouraria.siafi.app.ui.liquidacao;

import br.tesouraria.siafi.app.ui.tema.Dicas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.app.ui.liquidacao.LiquidacaoView.Tom;
import br.tesouraria.siafi.core.navegacao.Navegador;

/** Etapa 1: abrir o Chrome da ferramenta (o login com o token é do usuário) e conectar à sessão aberta. */
public final class ConectarStep extends VBox {
    private static final String MENSAGEM_INICIAL =
            "Clique em \"Abrir Chrome\", faça login com o token e depois em \"Conectar\".";

    private final Button abrirChrome = new Button("Abrir Chrome");
    private final Button conectar = new Button("Conectar");
    private final Label mensagem = new Label(MENSAGEM_INICIAL);

    public ConectarStep() {
        super(16);
        getStyleClass().add("cartao");
        Label aviso = new Label(Navegador.AVISO_ABA_UNICA);
        aviso.setWrapText(true);
        aviso.getStyleClass().add("aviso-aba");
        abrirChrome.getStyleClass().add("botao-secundario");
        conectar.getStyleClass().add("botao-principal");
        Dicas.em(abrirChrome, "Abre o Chrome da ferramenta (perfil separado). O login com o token é seu.");
        Dicas.em(conectar, "Liga a ferramenta ao Chrome já aberto e logado. Deixe só a aba do SIAFI aberta.");
        mensagem.setWrapText(true);
        getChildren().addAll(aviso, new HBox(12, abrirChrome, conectar), mensagem);
    }

    public Button abrirChrome() {
        return abrirChrome;
    }

    public Button conectar() {
        return conectar;
    }

    public Label rotuloMensagem() {
        return mensagem;
    }

    public void mensagem(String texto, Tom tom) {
        mensagem.setText(texto);
        Tons.aplicar(mensagem, tom);
    }

    public void habilitar(boolean ativa) {
        abrirChrome.setDisable(!ativa);
        conectar.setDisable(!ativa);
    }
}
