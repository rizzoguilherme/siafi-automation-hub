package br.tesouraria.siafi.app.ui.liquidacao;

import javafx.scene.Node;
import javafx.scene.control.Label;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.app.ui.tema.Movimento;
import br.tesouraria.siafi.dh.ui.Etapa;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class TrilhoTest {
    @AfterEach
    void religar() {
        Movimento.definirLigado(true);
    }

    private static Trilho novo() throws Exception {
        assumeTrue(FxTeste.disponivel());
        return FxTeste.naThread(Trilho::new);
    }

    private static boolean tem(Node no, String classe) throws Exception {
        return FxTeste.naThread(() -> no.getStyleClass().contains(classe));
    }

    @Test
    void rotulosNaOrdemDoFluxo() throws Exception {
        Trilho trilho = novo();
        List<String> nomes = FxTeste.naThread(() -> trilho.lookupAll(".nome-passo").stream()
                .map(n -> ((Label) n).getText()).toList());
        assertEquals(List.of("Conectar", "Pedido", "Conferir", "Preencher"), nomes);
    }

    @Test
    void definirMarcaAtivoEFeitos() throws Exception {
        Trilho trilho = novo();
        FxTeste.naThread(() -> { trilho.definir(Etapa.PEDIDO, false); return null; });
        assertTrue(tem(trilho.passo(Etapa.CONECTAR), "feito"));
        assertFalse(tem(trilho.passo(Etapa.CONECTAR), "ativo"));
        assertTrue(tem(trilho.passo(Etapa.PEDIDO), "ativo"));
        assertFalse(tem(trilho.passo(Etapa.CONFERIR), "ativo"));
        assertFalse(tem(trilho.passo(Etapa.CONFERIR), "feito"));
        assertFalse(tem(trilho.passo(Etapa.PREENCHER), "feito"));
        assertEquals(Etapa.PEDIDO, trilho.etapaAtual());
    }

    @Test
    void parouTrocaOEstadoVisual() throws Exception {
        Trilho trilho = novo();
        FxTeste.naThread(() -> { trilho.definir(Etapa.PREENCHER, false); return null; });
        assertFalse(trilho.parou());
        assertFalse(tem(trilho.preenchimentoNo(), "estado-parou"));
        FxTeste.naThread(() -> { trilho.definir(Etapa.PREENCHER, true); return null; });
        assertTrue(trilho.parou());
        assertTrue(tem(trilho.preenchimentoNo(), "estado-parou"));
    }

    @Test
    void semAnimacaoMudaNaHora() throws Exception {
        Trilho trilho = novo();
        Movimento.definirLigado(false);
        FxTeste.naThread(() -> { trilho.definir(Etapa.CONFERIR, false); return null; });
        assertEquals(2.0 / 3.0, trilho.preenchimento(), 1e-9);
        FxTeste.naThread(() -> { trilho.definir(Etapa.CONECTAR, false); return null; });
        assertEquals(0.0, trilho.preenchimento(), 1e-9);
    }

    @Test
    void capturaDeCadaEtapa() throws Exception {
        Trilho trilho = novo();
        Movimento.definirLigado(false);
        for (Etapa e : Etapa.values()) {
            FxTeste.naThread(() -> { trilho.definir(e, false); return null; });
            Path png = Path.of("target", "visual", "trilho-" + e.name().toLowerCase() + ".png");
            FxTeste.capturar(trilho, png);
            assertTrue(Files.size(png) > 0);
        }
        FxTeste.naThread(() -> { trilho.definir(Etapa.PREENCHER, true); return null; });
        FxTeste.capturar(trilho, Path.of("target", "visual", "trilho-parou.png"));
    }
}
