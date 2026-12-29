package br.tesouraria.siafi.app.ui.liquidacao;

import br.tesouraria.siafi.app.ui.tema.Dicas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.app.ui.liquidacao.LiquidacaoView.Tom;
import br.tesouraria.siafi.core.navegacao.Navegador;

/** Etapa 1: conectar à sessão aberta. O Chrome se abre pela barra de conexão; o login com o token é do usuário. */
public final class ConectarStep extends VBox {
    private static final String MENSAGEM_INICIAL =
            "Abra o Chrome na barra do topo, faça login com o token e clique em \"Conectar\".";

    private final Button conectar = new Button("Conectar");
    private final Label mensagem = new Label(MENSAGEM_INICIAL);

    public ConectarStep() {
        super(16);
        getStyleClass().add("cartao");
        Label aviso = new Label(Navegador.AVISO_ABA_UNICA);
        aviso.setWrapText(true);
        aviso.getStyleClass().add("aviso-aba");
        conectar.getStyleClass().add("botao-principal");
        Dicas.em(conectar, "Liga a ferramenta ao Chrome já aberto e logado. Deixe só a aba do SIAFI aberta.");
        mensagem.setWrapText(true);
        getChildren().addAll(aviso, conectar, mensagem);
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
        conectar.setDisable(!ativa);
    }
}
