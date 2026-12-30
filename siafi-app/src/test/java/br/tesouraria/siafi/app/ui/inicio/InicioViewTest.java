package br.tesouraria.siafi.app.ui.inicio;

import br.tesouraria.siafi.impostos.Unidade;
import javafx.scene.Node;
import javafx.scene.control.Labeled;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class InicioViewTest {
    @Test
    void cartoesComOsNomesDoMenu() throws Exception {
        assumeTrue(FxTeste.disponivel());
        InicioView tela = FxTeste.naThread(() -> new InicioView(() -> {}));
        assertEquals("Liquidação Automática", FxTeste.naThread(() -> tela.cartaoLiquidacao().getText()));
        assertEquals("Impostos Retidos", FxTeste.naThread(() -> tela.cartaoImposto().getText()));
    }

    @Test
    void cartaoDhsLancadasEstaHabilitadoEAbreALista() throws Exception {
        assumeTrue(FxTeste.disponivel());
        AtomicInteger aberturas = new AtomicInteger();
        InicioView tela = FxTeste.naThread(() -> new InicioView(() -> {}, aberturas::incrementAndGet));
        assertEquals("Documentos Lançados", FxTeste.naThread(() -> tela.cartaoLancadas().getText()));
        assertTrue(!FxTeste.naThread(() -> tela.cartaoLancadas().isDisable()));
        FxTeste.naThread(() -> { tela.cartaoLancadas().fire(); return null; });
        assertEquals(1, aberturas.get());
    }

    @Test
    void cartaoDhsLancadasNaoAbreLiquidacao() throws Exception {
        assumeTrue(FxTeste.disponivel());
        AtomicInteger liquidacao = new AtomicInteger();
        InicioView tela = FxTeste.naThread(() -> new InicioView(liquidacao::incrementAndGet, () -> {}));
        FxTeste.naThread(() -> { tela.cartaoLancadas().fire(); return null; });
        assertEquals(0, liquidacao.get());
    }

    @Test
    void impostoEstaDesabilitadoEDizEmBreve() throws Exception {
        assumeTrue(FxTeste.disponivel());
        InicioView tela = FxTeste.naThread(() -> new InicioView(() -> {}));
        assertTrue(FxTeste.naThread(() -> tela.cartaoImposto().isDisable()));
        assertTrue(FxTeste.naThread(() -> FxTeste.textos(tela.cartaoImposto())).contains("Em breve"));
        assertTrue(!FxTeste.naThread(() -> tela.cartaoLiquidacao().isDisable()));
    }

    @Test
    void cliqueNoCartaoDeLiquidacaoAbreOFluxo() throws Exception {
        assumeTrue(FxTeste.disponivel());
        AtomicInteger aberturas = new AtomicInteger();
        InicioView tela = FxTeste.naThread(() -> new InicioView(aberturas::incrementAndGet));
        FxTeste.naThread(() -> { tela.cartaoLiquidacao().fire(); return null; });
        assertEquals(1, aberturas.get());
    }

    @Test
    void capturaDoInicio() throws Exception {
        assumeTrue(FxTeste.disponivel());
        InicioView tela = FxTeste.naThread(() -> new InicioView(() -> {}));
        Path png = Path.of("target", "visual", "inicio.png");
        FxTeste.capturar(tela, png);
        assertTrue(Files.size(png) > 0);
    }

    /** Regressão: a largura do cartão dependia do próprio conteúdo e os cartões "andavam" 1 px por quadro. */
    @Test
    void cartoesNaoMudamDeTamanhoEntreQuadros() throws Exception {
        assumeTrue(FxTeste.disponivel());
        java.util.concurrent.CompletableFuture<double[]> fim = new java.util.concurrent.CompletableFuture<>();
        FxTeste.naThread(() -> {
            javafx.scene.layout.StackPane conteudo = new javafx.scene.layout.StackPane();
            javafx.scene.Scene cena = new javafx.scene.Scene(conteudo, 960, 720);
            br.tesouraria.siafi.app.ui.tema.Tema.aplicar(cena);
            javafx.stage.Stage palco = new javafx.stage.Stage();
            palco.setScene(cena);
            palco.show();
            InicioView t = new InicioView(() -> {});
            conteudo.getChildren().setAll(t);
            int[] quadro = {0};
            double[] antes = new double[2];
            new javafx.animation.AnimationTimer() {
                @Override
                public void handle(long agora) {
                    quadro[0]++;
                    if (quadro[0] == 5) {
                        antes[0] = t.cartaoLiquidacao().getWidth();
                        antes[1] = t.cartaoImposto().getLayoutX();
                    } else if (quadro[0] == 45) {
                        stop();
                        palco.close();
                        fim.complete(new double[] {antes[0], t.cartaoLiquidacao().getWidth(),
                                antes[1], t.cartaoImposto().getLayoutX()});
                    }
                }
            }.start();
            return null;
        });
        double[] m = fim.get(15, java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(m[0], m[1], 0.01, "largura do cartão de Liquidação");
        assertEquals(m[2], m[3], 0.01, "posição do cartão de Imposto");
    }

    /** Regressão: depois de maximizar, a janela voltava a encolher mas os cartões ficavam grandes. */
    @Test
    void cartoesVoltamAoTamanhoOriginalQuandoAJanelaEncolhe() throws Exception {
        assumeTrue(FxTeste.disponivel());
        java.util.concurrent.CompletableFuture<double[]> fim = new java.util.concurrent.CompletableFuture<>();
        FxTeste.naThread(() -> {
            javafx.scene.layout.StackPane conteudo = new javafx.scene.layout.StackPane();
            javafx.scene.Scene cena = new javafx.scene.Scene(conteudo, 960, 720);
            br.tesouraria.siafi.app.ui.tema.Tema.aplicar(cena);
            javafx.stage.Stage palco = new javafx.stage.Stage();
            palco.setScene(cena);
            palco.show();
            InicioView t = new InicioView(() -> {});
            conteudo.getChildren().setAll(t);
            int[] quadro = {0};
            double[] medida = new double[3];
            new javafx.animation.AnimationTimer() {
                @Override
                public void handle(long agora) {
                    quadro[0]++;
                    if (quadro[0] == 10) {
                        medida[0] = t.cartaoLiquidacao().getWidth();
                        palco.setWidth(1600);
                    } else if (quadro[0] == 20) {
                        medida[1] = t.cartaoLiquidacao().getWidth();
                        palco.setWidth(960);
                    } else if (quadro[0] == 30) {
                        stop();
                        medida[2] = t.cartaoLiquidacao().getWidth();
                        palco.close();
                        fim.complete(medida);
                    }
                }
            }.start();
            return null;
        });
        double[] m = fim.get(15, java.util.concurrent.TimeUnit.SECONDS);
        org.junit.jupiter.api.Assertions.assertTrue(m[1] > m[0], "cresceu com a janela: " + m[0] + " -> " + m[1]);
        assertEquals(m[0], m[2], 1.0, "voltou ao tamanho original");
    }

    @Test
    void comAcaoLigadaOImpostoAbreEDeixaDeDizerEmBreve() throws Exception {
        assumeTrue(FxTeste.disponivel());
        AtomicInteger aberturas = new AtomicInteger();
        InicioView tela = FxTeste.naThread(() -> new InicioView(() -> {}, () -> {}, aberturas::incrementAndGet));
        assertTrue(!FxTeste.naThread(() -> tela.cartaoImposto().isDisable()));
        assertTrue(!FxTeste.naThread(() -> FxTeste.textos(tela.cartaoImposto())).contains("Em breve"));
        FxTeste.naThread(() -> { tela.cartaoImposto().fire(); return null; });
        assertEquals(1, aberturas.get());
    }

    @Test
    void tresCartoesFicamLadoALadoComMesmoTamanho() throws Exception {
        assumeTrue(FxTeste.disponivel());
        double[] m = FxTeste.naThread(() -> {
            InicioView tela = new InicioView(() -> {}, () -> {}, () -> {});
            javafx.scene.Scene cena = new javafx.scene.Scene(tela, 960, 720);
            br.tesouraria.siafi.app.ui.tema.Tema.aplicar(cena);
            tela.applyCss();
            tela.layout();
            return new double[] {
                    tela.cartaoLiquidacao().getLayoutX(),
                    tela.cartaoLancadas().getLayoutX(),
                    tela.cartaoImposto().getLayoutX(),
                    tela.cartaoLiquidacao().getWidth(),
                    tela.cartaoLancadas().getWidth(),
                    tela.cartaoImposto().getWidth(),
                    tela.cartaoLiquidacao().getHeight(),
                    tela.cartaoLancadas().getHeight(),
                    tela.cartaoImposto().getHeight()
            };
        });
        assertTrue(m[0] < m[1] && m[1] < m[2], "três cartões lado a lado");
        assertEquals(m[3], m[4], 1.0, "mesma largura: Liquidação e Lançadas");
        assertEquals(m[3], m[5], 1.0, "mesma largura: Liquidação e Impostos");
        assertEquals(m[6], m[7], 1.0, "mesma altura: Liquidação e Lançadas");
        assertEquals(m[6], m[8], 1.0, "mesma altura: Liquidação e Impostos");
    }

    @Test
    void pendenciasViramLinhasClicaveisESemPendenciaNadaAparece() throws Exception {
        assumeTrue(FxTeste.disponivel());
        AtomicInteger semNp = new AtomicInteger();
        List<Unidade> abertas = new ArrayList<>();
        InicioView tela = FxTeste.naThread(() -> new InicioView(() -> {}, () -> {}, () -> {}));
        assertEquals(List.of(), FxTeste.naThread(tela::linhasDePendencia));
        FxTeste.naThread(() -> {
            tela.pendencias(new Pendencias(3, List.of(
                    new Pendencias.Imposto(Unidade.MATRIZ, "Impostos de 11/2026, Matriz: nada registrado pela ferramenta ainda"),
                    new Pendencias.Imposto(Unidade.SECUNDARIA,
                            "Impostos de 11/2026, Secundária (2º pagamento): Reinf já declarado, falta preencher a DARF"))),
                    semNp::incrementAndGet, abertas::add);
            return null;
        });
        assertEquals("3 documentos sem nota de pagamento informada",
                FxTeste.naThread(() -> tela.linhasDePendencia().get(0).getText()));
        FxTeste.naThread(() -> { tela.linhasDePendencia().forEach(javafx.scene.control.Button::fire); return null; });
        assertEquals(1, semNp.get());
        assertEquals(List.of(Unidade.MATRIZ, Unidade.SECUNDARIA), abertas);
        FxTeste.capturar(tela, Path.of("target", "visual", "inicio-pendencias.png"));
        FxTeste.naThread(() -> { tela.pendencias(Pendencias.NENHUMA, () -> {}, u -> {}); return null; });
        assertEquals(List.of(), FxTeste.naThread(tela::linhasDePendencia));
        assertTrue(!FxTeste.naThread(() -> FxTeste.textos(tela)).contains("Pendências"));
    }
}
