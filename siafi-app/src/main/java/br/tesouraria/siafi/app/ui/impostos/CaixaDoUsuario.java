package br.tesouraria.siafi.app.ui.impostos;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * A caixa "Agora é com você" dentro do cartão: o texto do pedido do fluxo e um botão por opção (Continuar/Cancelar ou
 * Sim/Não, os únicos que o {@link DialogoFx} cria). Aparece só no cartão cuja ação está rodando e só enquanto há
 * pedido; o clique responde ao fluxo, que segue ou para. Uma por cartão.
 */
public final class CaixaDoUsuario extends VBox {
    private final DialogoFx dialogo;
    private final BooleanSupplier desteCartao;
    private final Runnable aoResponder;
    private final Label titulo = new Label("Agora é com você");
    private final Label texto = new Label();
    private final HBox linhaBotoes = new HBox(12);
    private final List<Button> botoes = new ArrayList<>();
    private DialogoFx.Pedido mostrado;

    /**
     * @param desteCartao se o pedido da vez é deste cartão (a ação dele está rodando)
     * @param aoResponder chamado depois do clique (o cartão redesenha)
     */
    CaixaDoUsuario(DialogoFx dialogo, BooleanSupplier desteCartao, Runnable aoResponder) {
        super(8);
        this.dialogo = Objects.requireNonNull(dialogo);
        this.desteCartao = Objects.requireNonNull(desteCartao);
        this.aoResponder = Objects.requireNonNull(aoResponder);
        getStyleClass().add("caixa-voce");
        titulo.getStyleClass().add("titulo-aviso-cartao");
        texto.setWrapText(true);
        linhaBotoes.setAlignment(Pos.CENTER_LEFT);
        getChildren().addAll(titulo, texto, linhaBotoes);
        atualizar();
    }

    public Label rotuloTexto() { return texto; }

    public List<Button> botoes() { return List.copyOf(botoes); }

    /** Mostra o pedido da vez, se for deste cartão; senão some. Só na thread da interface. */
    public void atualizar() {
        Optional<DialogoFx.Pedido> pedido = dialogo.pedido();
        boolean mostrar = pedido.isPresent() && desteCartao.getAsBoolean();
        setVisible(mostrar);
        setManaged(mostrar);
        if (!mostrar) {
            mostrado = null;
            return;
        }
        DialogoFx.Pedido p = pedido.get();
        if (p == mostrado) return; // o mesmo pedido: não recria os botões (o foco fica onde está)
        mostrado = p;
        texto.setText(p.texto());
        botoes.clear();
        for (int i = 0; i < p.botoes().size(); i++) {
            Button b = new Button(p.botoes().get(i));
            b.getStyleClass().add(i == 0 ? "botao-principal" : "botao-secundario");
            int indice = i;
            b.setOnAction(e -> responder(p, indice));
            botoes.add(b);
        }
        linhaBotoes.getChildren().setAll(botoes);
    }

    private void responder(DialogoFx.Pedido p, int indice) {
        // só responde o pedido que está na tela; se o fluxo já trocou de pergunta, apenas redesenha
        if (dialogo.pedido().filter(atual -> atual == p).isPresent()) dialogo.responder(indice);
        aoResponder.run();
    }
}
