package br.tesouraria.siafi.app.ui.conexao;

import br.tesouraria.siafi.app.ui.tema.Dicas;
import br.tesouraria.siafi.core.conexao.ConexaoController.Mensagem;
import br.tesouraria.siafi.core.conexao.EstadoDoChrome;
import br.tesouraria.siafi.core.conexao.UltimaUg;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * A faixa fixa embaixo do cabeçalho, igual em todas as telas: como estão o Chrome da ferramenta e a página do SIAFI,
 * a última UG lida e o único botão "Abrir Chrome". Só pergunta ao Chrome a lista de abas, de tempos em tempos e fora
 * da thread da janela: não se liga ao SIAFI nem disputa a sessão com o que estiver rodando.
 */
public final class BarraConexao extends VBox {
    static final String TEXTO_CHROME_ABERTO = "Chrome aberto. Faça login com o token A3 e abra o SIAFI.";
    static final String TEXTO_ABRINDO = "Abrindo o Chrome...";
    private static final Duration INTERVALO = Duration.seconds(3);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final Supplier<EstadoDoChrome> leitor;
    private final Supplier<Mensagem> abridor;
    private final Executor emFundo;
    private final Executor naTela;
    private final Label chrome = item("O Chrome aberto por esta ferramenta (perfil separado). O seu Chrome normal não conta.");
    private final Label siafi = item("A página do SIAFI no Chrome da ferramenta. O login com o token é sempre seu.");
    private final Label ug = item("A última UG que a ferramenta leu no SIAFI, e a hora. Se você trocar a UG no SIAFI, "
            + "ela só muda aqui na próxima leitura.");
    private final Button abrirChrome = new Button("Abrir Chrome");
    private final Label mensagem = new Label();
    private final ReadOnlyBooleanWrapper abrindo = new ReadOnlyBooleanWrapper(false);
    private boolean lendo; // só na thread da janela

    public BarraConexao(Supplier<EstadoDoChrome> leitor, Supplier<Mensagem> abridor, Executor emFundo, Executor naTela) {
        this.leitor = leitor;
        this.abridor = abridor;
        this.emFundo = emFundo;
        this.naTela = naTela;
        getStyleClass().add("barra-conexao");
        abrirChrome.getStyleClass().addAll("botao-secundario", "botao-da-barra");
        abrirChrome.setOnAction(e -> abrir());
        abrirChrome.disableProperty().bind(abrindo);
        Dicas.em(abrirChrome, "Abre o Chrome da ferramenta (perfil separado). O login com o token é seu.");
        Region espaco = new Region();
        HBox.setHgrow(espaco, Priority.ALWAYS);
        HBox linha = new HBox(20, chrome, siafi, ug, espaco, abrirChrome);
        linha.setAlignment(Pos.CENTER_LEFT);
        mensagem.setWrapText(true);
        dizer("", null);
        getChildren().addAll(linha, mensagem);
        mostrar(EstadoDoChrome.FECHADO);
        Timeline relogio = new Timeline(new KeyFrame(Duration.ZERO, e -> atualizar()), new KeyFrame(INTERVALO));
        relogio.setCycleCount(Animation.INDEFINITE);
        sceneProperty().addListener((o, antes, agora) -> {
            if (agora != null) relogio.play(); else relogio.stop();
        });
    }

    private static Label item(String dica) {
        Region ponto = new Region();
        ponto.getStyleClass().add("ponto");
        Label rotulo = new Label("", ponto);
        rotulo.getStyleClass().add("item-conexao");
        Dicas.em(rotulo, dica);
        return rotulo;
    }

    /** Relê o estado fora da thread da janela; se a leitura anterior ainda não voltou, espera a próxima vez. */
    public void atualizar() {
        if (lendo) {
            return;
        }
        lendo = true;
        emFundo.execute(() -> {
            EstadoDoChrome lido;
            try {
                lido = leitor.get();
            } catch (RuntimeException e) {
                lido = EstadoDoChrome.FECHADO;
            }
            EstadoDoChrome estado = lido;
            naTela.execute(() -> {
                lendo = false;
                mostrar(estado);
            });
        });
    }

    private void mostrar(EstadoDoChrome estado) {
        switch (estado.chrome()) {
            case FECHADO -> definir(chrome, "Chrome fechado", null);
            case SEM_JANELA -> definir(chrome, "Chrome sem janela", "estado-aviso");
            case ABERTO -> definir(chrome, "Chrome aberto", "estado-ok");
            case PORTA_DE_OUTRO_PROGRAMA -> definir(chrome, "Chrome bloqueado por outro programa", "estado-parou");
        }
        switch (estado.siafi()) {
            case FECHADO -> definir(siafi, "SIAFI fechado", null);
            case NO_LOGIN -> definir(siafi, "SIAFI esperando o login", "estado-aviso");
            case ABERTO -> definir(siafi, "SIAFI aberto", "estado-ok");
        }
        if (estado.siafi() == EstadoDoChrome.Siafi.ABERTO) {
            if (mensagem.getStyleClass().contains("estado-ok")) {
                dizer("", null); // já fez o que a mensagem pedia
            }
        } else {
            UltimaUg.esquecer();
        }
        Optional<UltimaUg.Leitura> leitura = UltimaUg.ler();
        definir(ug, leitura.map(l -> "UG " + l.ug() + " (lida às " + HORA.format(l.hora()) + ")")
                .orElse("UG ainda não lida"), leitura.isPresent() ? "estado-ok" : null);
    }

    private void abrir() {
        abrindo.set(true);
        dizer(TEXTO_ABRINDO, null);
        emFundo.execute(() -> {
            Mensagem lida;
            try {
                lida = abridor.get();
            } catch (RuntimeException e) {
                lida = new Mensagem(false, "Não consegui abrir o Chrome da ferramenta.");
            }
            Mensagem resposta = lida;
            naTela.execute(() -> {
                abrindo.set(false);
                dizer(resposta.ok() ? TEXTO_CHROME_ABERTO : "PAROU: " + resposta.texto(),
                        resposta.ok() ? "estado-ok" : "estado-parou");
                atualizar();
            });
        });
    }

    private void dizer(String texto, String estilo) {
        mensagem.setText(texto);
        mensagem.setVisible(!texto.isEmpty());
        mensagem.setManaged(!texto.isEmpty());
        pintar(mensagem, estilo);
    }

    private static void definir(Label rotulo, String texto, String estilo) {
        rotulo.setText(texto);
        pintar(rotulo, estilo);
    }

    private static void pintar(Label rotulo, String estilo) {
        rotulo.getStyleClass().removeAll("estado-ok", "estado-aviso", "estado-parou");
        if (estilo != null) {
            rotulo.getStyleClass().add(estilo);
        }
    }

    /** Verdadeira enquanto o Chrome está abrindo: quem se conecta a ele espera. */
    public ReadOnlyBooleanProperty abrindoProperty() { return abrindo.getReadOnlyProperty(); }

    public Button abrirChrome() { return abrirChrome; }

    public Label mensagem() { return mensagem; }

    Label chrome() { return chrome; }

    Label siafi() { return siafi; }

    Label ug() { return ug; }
}
