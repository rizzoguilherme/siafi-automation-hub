package br.tesouraria.siafi.app.ui.tema;

import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.text.Font;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Folha de estilo, fonte (Public Sans, licença OFL junto dos arquivos) e ícone da interface. O tema escuro é a classe
 * "escuro" na raiz da cena: o tema.css só troca os valores das cores nomeadas.
 */
public final class Tema {
    private static final String RAIZ = "/br/tesouraria/siafi/app/";
    private static final String ESCURO = "escuro";
    private static final int[] TAMANHOS_ICONE = {16, 24, 32, 48, 64, 128, 256};
    private static boolean fontesCarregadas;

    private Tema() {}

    public static void aplicar(Scene cena) {
        carregarFontes();
        cena.getStylesheets().add(Tema.class.getResource(RAIZ + "tema.css").toExternalForm());
    }

    public static boolean escuro(Scene cena) {
        return cena != null && cena.getRoot() != null && cena.getRoot().getStyleClass().contains(ESCURO);
    }

    public static void definirEscuro(Scene cena, boolean sim) {
        if (cena == null || cena.getRoot() == null) {
            return;
        }
        var classes = cena.getRoot().getStyleClass();
        if (sim && !classes.contains(ESCURO)) {
            classes.add(ESCURO);
        } else if (!sim) {
            classes.remove(ESCURO);
        }
    }

    /** O ícone (monograma S) nos tamanhos que o Windows usa na barra de tarefas, no Alt+Tab e no título. */
    public static List<Image> icones() {
        List<Image> icones = new ArrayList<>();
        for (int tamanho : TAMANHOS_ICONE) {
            try (InputStream in = Tema.class.getResourceAsStream(RAIZ + "icone/icone-" + tamanho + ".png")) {
                if (in != null) {
                    icones.add(new Image(in));
                }
            } catch (IOException e) {
                // sem o arquivo, a janela fica com o ícone padrão do Java
            }
        }
        return icones;
    }

    /** O ícone ao lado do nome no cabeçalho (o PNG de 64 desenhado em 30 px, nítido em telas com zoom). */
    public static javafx.scene.Node iconeDoCabecalho() {
        javafx.scene.image.ImageView vista = new javafx.scene.image.ImageView();
        try (InputStream in = Tema.class.getResourceAsStream(RAIZ + "icone/icone-64.png")) {
            if (in != null) {
                vista.setImage(new Image(in));
            }
        } catch (IOException e) {
            // sem o arquivo, o cabeçalho fica só com o nome
        }
        vista.setFitWidth(30);
        vista.setFitHeight(30);
        vista.setSmooth(true);
        return vista;
    }

    /** Public Sans em regular ou negrito (o JavaFX só liga o negrito da mesma família); sem o arquivo, a fonte do sistema. */
    public static Font fonte(double tamanho, boolean negrito) {
        carregarFontes();
        Font f = Font.font("Public Sans", negrito ? javafx.scene.text.FontWeight.BOLD
                : javafx.scene.text.FontWeight.NORMAL, tamanho);
        return f;
    }

    private static synchronized void carregarFontes() {
        if (fontesCarregadas) {
            return;
        }
        for (String arquivo : new String[] {"PublicSans-Regular.ttf", "PublicSans-Bold.ttf"}) {
            try (InputStream in = Tema.class.getResourceAsStream(RAIZ + "fontes/" + arquivo)) {
                if (in != null) {
                    Font.loadFont(in, 14);
                }
            } catch (IOException e) {
                // sem a fonte embutida a interface usa a do sistema
            }
        }
        fontesCarregadas = true;
    }
}
