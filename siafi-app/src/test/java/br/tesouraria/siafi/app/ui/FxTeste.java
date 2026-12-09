package br.tesouraria.siafi.app.ui;

import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;

import java.nio.file.Files;
import java.nio.file.Path;
import javafx.scene.control.Labeled;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Ajudante dos testes de tela: sobe o JavaFX uma vez, sem tela (Monocle), e roda código na thread dele. */
public final class FxTeste {
    private static Boolean disponivel;

    private FxTeste() {}

    public static synchronized boolean disponivel() {
        if (disponivel == null) {
            try {
                CompletableFuture<Void> pronto = new CompletableFuture<>();
                Platform.startup(() -> pronto.complete(null));
                pronto.get(15, TimeUnit.SECONDS);
                Platform.setImplicitExit(false);
                disponivel = true;
            } catch (IllegalStateException jaIniciado) {
                disponivel = true;
            } catch (Throwable e) {
                disponivel = false;
            }
        }
        return disponivel;
    }

    public static <T> T naThread(Callable<T> tarefa) throws Exception {
        CompletableFuture<T> resultado = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                resultado.complete(tarefa.call());
            } catch (Throwable e) {
                resultado.completeExceptionally(e);
            }
        });
        try {
            return resultado.get(15, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof Exception ex) {
                throw ex;
            }
            throw e;
        }
    }

    /** Desenha o nó numa cena e grava um PNG (para olhar o resultado), e outro com "-escuro" no nome, no tema escuro. */
    public static void capturar(Node no, Path png) throws Exception {
        Files.createDirectories(png.getParent());
        WritableImage[] imagens = naThread(() -> {
            Scene cena = new Scene(new Group(no));
            br.tesouraria.siafi.app.ui.tema.Tema.aplicar(cena);
            WritableImage claro = cena.snapshot(null);
            br.tesouraria.siafi.app.ui.tema.Tema.definirEscuro(cena, true);
            cena.setFill(javafx.scene.paint.Color.web(br.tesouraria.siafi.app.ui.tema.Tokens.ESCURO_FUNDO));
            WritableImage escuro = cena.snapshot(null);
            br.tesouraria.siafi.app.ui.tema.Tema.definirEscuro(cena, false);
            cena.setFill(javafx.scene.paint.Color.WHITE);
            return new WritableImage[] {claro, escuro};
        });
        javax.imageio.ImageIO.write(SwingFXUtils.fromFXImage(imagens[0], null), "png", png.toFile());
        String nome = png.getFileName().toString().replace(".png", "-escuro.png");
        javax.imageio.ImageIO.write(SwingFXUtils.fromFXImage(imagens[1], null), "png",
                png.resolveSibling(nome).toFile());
    }

    /** Todos os textos de rótulos e botões do nó e dos seus descendentes, separados por " | ". */
    public static String textos(Node no) {
        List<String> lista = new ArrayList<>();
        coletar(no, lista);
        return String.join(" | ", lista);
    }

    private static void coletar(Node no, List<String> lista) {
        if (no instanceof Labeled l && l.getText() != null && !l.getText().isBlank()) lista.add(l.getText());
        if (no instanceof Labeled l && l.getGraphic() != null) coletar(l.getGraphic(), lista);
        if (no instanceof javafx.scene.control.ScrollPane sp && sp.getContent() != null) coletar(sp.getContent(), lista);
        if (no instanceof javafx.scene.control.TitledPane tp && tp.getContent() != null) coletar(tp.getContent(), lista);
        if (no instanceof javafx.scene.Parent p) p.getChildrenUnmodifiable().forEach(f -> coletar(f, lista));
    }
}
