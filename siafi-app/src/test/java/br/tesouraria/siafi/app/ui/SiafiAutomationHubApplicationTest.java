package br.tesouraria.siafi.app.ui;

import javafx.embed.swing.SwingFXUtils;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.inicio.InicioView;
import br.tesouraria.siafi.app.ui.tema.Movimento;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class SiafiAutomationHubApplicationTest {
    @Test
    void limiteDosImpostosEMaiorQueODaLiquidacao() {
        assertEquals(java.time.Duration.ofSeconds(30),
                SiafiAutomationHubApplication.limiteDaSessao(br.tesouraria.siafi.impostos.ImpostosPermissions.padrao()));
        assertEquals(java.time.Duration.ofSeconds(30),
                SiafiAutomationHubApplication.limiteDaSessao(br.tesouraria.siafi.impostos.ImpostosPermissions.darf()));
        assertEquals(java.time.Duration.ofSeconds(15),
                SiafiAutomationHubApplication.limiteDaSessao(br.tesouraria.siafi.dh.DhPermissions.padrao()));
    }

    @Test
    void abreNoMenuInicialComOTituloDaFerramenta() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        try {
            Stage palco = FxTeste.naThread(() -> {
                Stage s = new Stage();
                new SiafiAutomationHubApplication().start(s);
                return s;
            });
            assertEquals("Siafi Automation Hub", FxTeste.naThread(palco::getTitle));
            String versao = VersaoApp.atual();
            assertFalse(versao.isBlank() || versao.contains("${"), "versão deve estar resolvida: " + versao);
            assertFalse(FxTeste.naThread(() -> FxTeste.textos(palco.getScene().getRoot())).contains(versao),
                    "a versão fica em Configurações, não no cabeçalho");
            assertEquals(7, FxTeste.naThread(() -> palco.getIcons().size()), "ícone em todos os tamanhos");
            assertTrue(FxTeste.naThread(() -> FxTeste.textos(palco.getScene().getRoot())).contains("Liquidação Automática"));
            assertTrue(FxTeste.naThread(() -> FxTeste.textos(palco.getScene().getRoot())).contains("Impostos Retidos"));
            InicioView inicio = FxTeste.naThread(() -> (InicioView) ((javafx.scene.layout.StackPane)
                    ((javafx.scene.layout.BorderPane) palco.getScene().getRoot()).getCenter()).getChildren().get(0));
            assertFalse(FxTeste.naThread(() -> inicio.cartaoImposto().isDisable()), "Impostos agora abre");
            WritableImage imagem = FxTeste.naThread(() -> palco.getScene().snapshot(null));
            Path png = Path.of("target", "visual", "janela-inicio.png");
            Files.createDirectories(png.getParent());
            javax.imageio.ImageIO.write(SwingFXUtils.fromFXImage(imagem, null), "png", png.toFile());
            assertTrue(Files.size(png) > 0);
            FxTeste.naThread(() -> { palco.hide(); return null; });
        } finally {
            Movimento.definirLigado(true);
        }
    }

    /** Fotos do tema escuro (menu e Liquidação) em target/visual, para conferir as cores sem abrir o Windows. */
    @Test
    void temaEscuroNoMenuENaLiquidacao() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        try {
            SiafiAutomationHubApplication app = new SiafiAutomationHubApplication();
            Stage palco = FxTeste.naThread(() -> { Stage s = new Stage(); app.start(s); return s; });
            FxTeste.naThread(() -> { br.tesouraria.siafi.app.ui.tema.Tema.definirEscuro(palco.getScene(), true); return null; });
            foto(palco, "janela-inicio-escuro.png");
            // O conteúdo da rolagem só entra na janela na montagem: sem montar aqui, a leitura dependia da sorte.
            assertTrue(FxTeste.naThread(() -> {
                app.abrirConfiguracoes();
                palco.getScene().getRoot().applyCss();
                palco.getScene().getRoot().layout();
                return FxTeste.textos(palco.getScene().getRoot());
            }).contains("Modo claro"),
                    "no escuro, o botão oferece voltar ao claro");
            foto(palco, "janela-configuracoes-escuro.png");
            FxTeste.naThread(() -> { app.abrirLiquidacao(); return null; });
            FxTeste.naThread(() -> { app.fluxo().pedidoNo().campo("ne").setText("333"); return null; });
            foto(palco, "janela-liquidacao-escuro.png");
            FxTeste.naThread(() -> { palco.hide(); return null; });
        } finally {
            Movimento.definirLigado(true);
        }
    }

    private static void foto(Stage palco, String nome) throws Exception {
        WritableImage imagem = FxTeste.naThread(() -> palco.getScene().snapshot(null));
        Path png = Path.of("target", "visual", nome);
        Files.createDirectories(png.getParent());
        javax.imageio.ImageIO.write(SwingFXUtils.fromFXImage(imagem, null), "png", png.toFile());
        assertTrue(Files.size(png) > 0);
    }

    @Test
    void voltarAoMenuMantemOFluxoEOQueFoiDigitado() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        try {
            SiafiAutomationHubApplication app = new SiafiAutomationHubApplication();
            FxTeste.naThread(() -> { app.start(new Stage()); return null; });
            assertTrue(FxTeste.naThread(() -> app.botaoVoltar().isDisable()), "no menu não há para onde voltar");
            assertTrue(FxTeste.naThread(() -> app.botaoAvancar().isDisable()));
            FxTeste.naThread(() -> { app.abrirLiquidacao(); return null; });
            assertFalse(FxTeste.naThread(() -> app.botaoVoltar().isDisable()));
            var fluxo = FxTeste.naThread(app::fluxo);
            FxTeste.naThread(() -> { fluxo.pedidoNo().campo("ne").setText("333"); return null; });
            WritableImage foto = FxTeste.naThread(() -> app.conteudo().getScene().snapshot(null));
            Path pngFluxo = Path.of("target", "visual", "janela-liquidacao.png");
            Files.createDirectories(pngFluxo.getParent());
            javax.imageio.ImageIO.write(SwingFXUtils.fromFXImage(foto, null), "png", pngFluxo.toFile());

            FxTeste.naThread(() -> { app.botaoVoltar().fire(); return null; });
            assertTrue(FxTeste.naThread(() -> app.botaoVoltar().isDisable()));
            assertFalse(FxTeste.naThread(() -> app.botaoAvancar().isDisable()), "dá para avançar de volta");
            assertTrue(FxTeste.naThread(() -> FxTeste.textos(app.conteudo())).contains("Automações"));

            FxTeste.naThread(() -> { app.botaoAvancar().fire(); return null; });
            assertSame(fluxo, FxTeste.naThread(() -> app.conteudo().getChildren().get(0)),
                    "avançar volta à mesma Liquidação");
            assertTrue(FxTeste.naThread(() -> app.botaoAvancar().isDisable()));
            assertEquals("333", FxTeste.naThread(() -> fluxo.pedidoNo().campo("ne").getText()));
        } finally {
            Movimento.definirLigado(true);
        }
    }

    @Test
    void cartaoDhsLancadasAbreAListaEASetaVolta() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        try {
            SiafiAutomationHubApplication app = new SiafiAutomationHubApplication();
            FxTeste.naThread(() -> { app.start(new Stage()); return null; });
            InicioView inicio = FxTeste.naThread(() -> (InicioView) app.conteudo().getChildren().get(0));
            assertFalse(FxTeste.naThread(() -> inicio.cartaoLancadas().isDisable()));

            FxTeste.naThread(() -> { inicio.cartaoLancadas().fire(); return null; });
            assertTrue(FxTeste.naThread(() -> FxTeste.textos(app.conteudo())).contains("Documentos hábeis lançados"));
            assertTrue(FxTeste.naThread(() -> app.conteudo().getChildren().get(0))
                    instanceof br.tesouraria.siafi.app.ui.lancadas.DhsLancadasView);
            assertFalse(FxTeste.naThread(() -> app.botaoVoltar().isDisable()), "dá para voltar ao menu");
            assertTrue(FxTeste.naThread(() -> app.fluxo()) == null, "abrir a lista não abre a Liquidação");

            FxTeste.naThread(() -> { app.botaoVoltar().fire(); return null; });
            assertTrue(FxTeste.naThread(() -> FxTeste.textos(app.conteudo())).contains("Automações"));
        } finally {
            Movimento.definirLigado(true);
        }
    }

    @Test
    void listaEhLiquidacaoConvivemSemPerderOQueFoiDigitado() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        try {
            SiafiAutomationHubApplication app = new SiafiAutomationHubApplication();
            FxTeste.naThread(() -> { app.start(new Stage()); return null; });
            FxTeste.naThread(() -> { app.abrirLiquidacao(); return null; });
            var fluxo = FxTeste.naThread(app::fluxo);
            FxTeste.naThread(() -> { fluxo.pedidoNo().campo("ne").setText("333"); return null; });
            FxTeste.naThread(() -> { app.botaoVoltar().fire(); return null; });

            FxTeste.naThread(() -> { app.abrirLancadas(); return null; });
            assertTrue(FxTeste.naThread(() -> app.lancadas()) != null);
            FxTeste.naThread(() -> { app.botaoVoltar().fire(); return null; });

            FxTeste.naThread(() -> { app.abrirLiquidacao(); return null; });
            assertSame(fluxo, FxTeste.naThread(app::fluxo));
            assertEquals("333", FxTeste.naThread(() -> fluxo.pedidoNo().campo("ne").getText()));
        } finally {
            Movimento.definirLigado(true);
        }
    }

    @Test
    void asSetasFicamDesabilitadasEnquantoAlgoRoda() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        try {
            SiafiAutomationHubApplication app = new SiafiAutomationHubApplication();
            FxTeste.naThread(() -> { app.start(new Stage()); app.abrirLiquidacao(); return null; });
            var fluxo = FxTeste.naThread(app::fluxo);
            FxTeste.naThread(() -> { fluxo.conexaoOcupada(true); return null; });
            assertTrue(FxTeste.naThread(() -> app.botaoVoltar().isDisable()));
            assertTrue(FxTeste.naThread(() -> app.botaoConfiguracoes().isDisable()));
            FxTeste.naThread(() -> { fluxo.conexaoOcupada(false); return null; });
            assertFalse(FxTeste.naThread(() -> app.botaoVoltar().isDisable()));
        } finally {
            Movimento.definirLigado(true);
        }
    }

    @Test
    void asPendenciasAbremAListaFiltradaEAUnidadeCerta() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        try {
            SiafiAutomationHubApplication app = new SiafiAutomationHubApplication();
            FxTeste.naThread(() -> { app.start(new Stage()); app.abrirLancadasSemNp(); return null; });
            assertEquals(br.tesouraria.siafi.app.ui.lancadas.DhsLancadasView.Filtro.SEM_NP,
                    FxTeste.naThread(() -> app.lancadas().filtro().getValue()));
            FxTeste.naThread(() -> { app.abrirImpostosDa(br.tesouraria.siafi.impostos.Unidade.SECUNDARIA); return null; });
            assertEquals(br.tesouraria.siafi.impostos.Unidade.SECUNDARIA,
                    FxTeste.naThread(() -> app.impostos().painelUnidade().selecionada()));
        } finally {
            Movimento.definirLigado(true);
        }
    }
}
