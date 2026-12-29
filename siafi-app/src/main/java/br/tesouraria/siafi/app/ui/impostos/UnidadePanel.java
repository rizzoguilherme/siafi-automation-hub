package br.tesouraria.siafi.app.ui.impostos;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import br.tesouraria.siafi.impostos.DadosUnidade;
import br.tesouraria.siafi.impostos.Unidade;
import br.tesouraria.siafi.impostos.ui.ImpostosController.ResultadoAplicar;
import br.tesouraria.siafi.impostos.ui.UnidadesImpostos;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Topo da tela Impostos: escolhe a unidade (Matriz ou Secundária), mostra o CNPJ e a UG dela (que se mudam em
 * Configurações) e guarda o período. Nunca mexe no SIAFI. Enquanto alguma unidade executa, o período fica travado,
 * mas o seletor não: ver os cartões da outra unidade não atrapalha ninguém.
 */
public final class UnidadePanel extends VBox {
    private final UnidadesImpostos unidades;
    private final DialogoFx dialogo;
    private final Consumer<Unidade> aoTrocar;
    private final Map<Unidade, ToggleButton> botoes = new EnumMap<>(Unidade.class);
    private final Label identificacao = new Label();
    private final Button alterar = new Button("Alterar em Configurações");
    private final TextField periodo = new TextField();
    private final Button aplicar = new Button("Aplicar");
    private final Label mensagem = new Label();
    private final Label avisoUg = new Label();
    private final Label esperaOutra = new Label();
    private Unidade selecionada = Unidade.MATRIZ;
    // o usuário digitou e ainda não aplicou: o relógio da tela não pode pisar nisso (o foco não serve: sair para
    // outra janela, como o Chrome, tira o foco dos campos)
    private boolean editado;
    private boolean preenchendo;

    public UnidadePanel(UnidadesImpostos unidades, Consumer<Unidade> aoTrocar) {
        this(unidades, null, aoTrocar);
    }

    /** {@code dialogo} (pode ser nulo) diz se a outra unidade está esperando uma resposta do usuário. */
    public UnidadePanel(UnidadesImpostos unidades, DialogoFx dialogo, Consumer<Unidade> aoTrocar) {
        super(12);
        this.unidades = unidades;
        this.dialogo = dialogo;
        this.aoTrocar = aoTrocar;
        getStyleClass().add("cartao");

        Label titulo = new Label("Unidade");
        titulo.getStyleClass().add("secao-titulo");
        ToggleGroup grupo = new ToggleGroup();
        HBox seletor = new HBox(0);
        seletor.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        for (Unidade u : Unidade.values()) {
            ToggleButton b = new ToggleButton(u.rotulo());
            b.getStyleClass().add("seletor-unidade");
            b.setToggleGroup(grupo);
            b.setSelected(u == selecionada);
            b.setOnAction(e -> trocar(u));
            botoes.put(u, b);
            seletor.getChildren().add(b);
        }
        esperaOutra.getStyleClass().add("aviso-aba");
        HBox.setMargin(esperaOutra, new Insets(0, 0, 0, 12));
        esperaOutra.setVisible(false);
        esperaOutra.setManaged(false);
        seletor.getChildren().add(esperaOutra);
        // clicar no botão já escolhido não pode deixar o grupo sem seleção
        grupo.selectedToggleProperty().addListener((o, antigo, novo) -> {
            if (novo == null) botoes.get(selecionada).setSelected(true);
        });

        periodo.textProperty().addListener((o, antigo, novo) -> {
            if (!preenchendo) editado = true;
        });
        periodo.setPromptText("MM/AAAA");
        aplicar.getStyleClass().add("botao-secundario");
        aplicar.setOnAction(e -> aplicarDados());
        br.tesouraria.siafi.app.ui.tema.Dicas.em(aplicar, "Guarda o período desta unidade. Não mexe no SIAFI.");
        alterar.getStyleClass().add("botao-secundario");
        alterar.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        alterar.setVisible(false);
        alterar.setManaged(false);
        identificacao.setWrapText(true);
        HBox quem = new HBox(12, identificacao, alterar);
        quem.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        VBox caixaPeriodo = rotulado("Período", periodo);
        aplicar.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        // O Aplicar fica na linha do campo, não na do rótulo.
        HBox campos = new HBox(12, caixaPeriodo, aplicar);
        campos.setAlignment(javafx.geometry.Pos.BOTTOM_LEFT);
        campos.setPadding(new Insets(0));

        mensagem.setWrapText(true);
        // sem mensagem, o rótulo não ocupa espaço no cartão
        mensagem.managedProperty().bind(mensagem.textProperty().isNotEmpty());
        mensagem.visibleProperty().bind(mensagem.managedProperty());
        avisoUg.setWrapText(true);

        getChildren().addAll(titulo, seletor, quem, campos, avisoUg, mensagem);

        if (!unidades.avisos().isEmpty()) {
            mensagem.setText(String.join("\n", unidades.avisos()));
            mensagem.getStyleClass().add("estado-parou");
        }
        atualizar(true);
    }

    private static VBox rotulado(String nome, TextField campo) {
        Label rotulo = new Label(nome);
        rotulo.getStyleClass().add("rotulo-campo");
        campo.setMaxWidth(Double.MAX_VALUE);
        return new VBox(4, rotulo, campo);
    }

    public ToggleButton botaoUnidade(Unidade u) { return botoes.get(u); }

    /** "CNPJ ... · UG ..." da unidade escolhida. */
    public Label identificacao() { return identificacao; }

    public Button botaoAlterar() { return alterar; }

    /** Liga o botão "Alterar em Configurações" (sem isto ele não aparece). */
    public void aoAlterar(Runnable abrirConfiguracoes) {
        alterar.setOnAction(e -> abrirConfiguracoes.run());
        alterar.setVisible(true);
        alterar.setManaged(true);
    }

    public TextField campoPeriodo() { return periodo; }

    public Button aplicar() { return aplicar; }

    public Label mensagem() { return mensagem; }

    public Label avisoUg() { return avisoUg; }

    /** "✋ Matriz espera você": aparece ao lado do seletor quando a OUTRA unidade tem uma pergunta aberta. */
    public Label esperaOutra() { return esperaOutra; }

    public Unidade selecionada() { return selecionada; }

    /** Passa para esta unidade, como o clique no botão dela; se já é a escolhida, nada muda. */
    public void selecionar(Unidade u) {
        if (u != selecionada) trocar(u);
    }

    private void trocar(Unidade u) {
        selecionada = u;
        botoes.get(u).setSelected(true);
        limparMensagem();
        atualizar(true);
        aoTrocar.accept(u);
    }

    private void aplicarDados() {
        limparMensagem();
        DadosUnidade dados;
        try {
            DadosUnidade atuais = unidades.controlador(selecionada).estado().dados();
            dados = DadosUnidade.validar(atuais.cnpj(), atuais.ug(), periodo.getText());
        } catch (IllegalArgumentException e) {
            mensagem.setText(e.getMessage());
            mensagem.getStyleClass().add("estado-parou");
            return;
        }
        ResultadoAplicar r = unidades.aplicar(selecionada, dados);
        if (!r.aplicado()) {
            mensagem.setText(r.aviso());
            mensagem.getStyleClass().add("estado-parou");
            return;
        }
        atualizar(true);
        mensagem.setText(r.aviso().isEmpty() ? "Período da " + selecionada.rotulo() + " guardado." : r.aviso());
    }

    private void limparMensagem() {
        mensagem.setText("");
        mensagem.getStyleClass().remove("estado-parou");
    }

    /** Mostra os dados da unidade escolhida e trava o período e o Aplicar durante uma execução (o seletor nunca trava). */
    public void atualizar() {
        atualizar(false);
    }

    private void atualizar(boolean forcar) {
        DadosUnidade d = unidades.controlador(selecionada).estado().dados();
        // o relógio da tela chama atualizar() a cada segundo: não pisa no que foi digitado e ainda não aplicado
        if (forcar || !editado) {
            preenchendo = true;
            try {
                periodo.setText(d.periodo());
            } finally {
                preenchendo = false;
            }
            editado = false;
        }
        atualizarEspera();
        boolean ocupado = unidades.ocupado();
        periodo.setDisable(ocupado);
        aplicar.setDisable(ocupado);
        identificacao.setText((d.cnpj().isEmpty() ? "CNPJ não informado"
                : "CNPJ " + br.tesouraria.siafi.app.ui.CampoCnpj.formatar(d.cnpj()))
                + "  ·  " + (d.ug().isEmpty() ? "UG não informada" : "UG " + d.ug()));
        // Sem UG é um cuidado (amarelo); com UG é só informação (azul).
        avisoUg.getStyleClass().removeAll("aviso-aba", "dica-origem");
        avisoUg.getStyleClass().add(d.ug().isEmpty() ? "aviso-aba" : "dica-origem");
        avisoUg.setText(d.ug().isEmpty()
                ? "Sem unidade gestora definida: confira à mão que o SIAFI está na UG de " + selecionada.rotulo()
                + " (ou informe a UG em Configurações para o app conferir e trocar)."
                : "O app confere a UG do SIAFI (UG " + d.ug() + ", " + selecionada.rotulo()
                + ") antes dos cartões 1 e 4 e só troca com a sua confirmação.");
    }

    private void atualizarEspera() {
        Unidade esperando = null;
        if (dialogo != null && dialogo.pedido().isPresent()) {
            for (Unidade u : Unidade.values()) {
                if (u != selecionada && unidades.controlador(u).emExecucao().isPresent()) esperando = u;
            }
        }
        esperaOutra.setText(esperando == null ? "" : "✋ " + esperando.rotulo() + " espera você");
        esperaOutra.setVisible(esperando != null);
        esperaOutra.setManaged(esperando != null);
    }
}
