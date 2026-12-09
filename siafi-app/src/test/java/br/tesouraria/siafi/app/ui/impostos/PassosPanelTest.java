package br.tesouraria.siafi.app.ui.impostos;

import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;
import br.tesouraria.siafi.app.ui.FxTeste;
import br.tesouraria.siafi.app.ui.tema.Movimento;
import br.tesouraria.siafi.impostos.ui.EstadoPasso;
import br.tesouraria.siafi.impostos.ui.Fase;
import br.tesouraria.siafi.impostos.ui.Passo;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PassosPanelTest {
    private static Passo p(String id, EstadoPasso e, String detalhe) {
        return new Passo(id, "Passo " + id, e, detalhe, false);
    }

    private static PassosPanel painel(List<Passo> passos) throws Exception {
        return FxTeste.naThread(() -> new PassosPanel(Fase.REINF, () -> passos));
    }

    private static List<String> textos(PassosPanel painel) throws Exception {
        return FxTeste.naThread(() -> painel.linhas().stream().map(Label::getText).toList());
    }

    @Test
    void mostraIconePorEstado() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        PassosPanel painel = painel(List.of(p("a", EstadoPasso.EM_CURSO, ""), p("b", EstadoPasso.ESPERANDO_VOCE, ""),
                p("c", EstadoPasso.OK, ""), p("d", EstadoPasso.ERRO, ""), p("e", EstadoPasso.PENDENTE, "")));
        List<String> t = textos(painel);
        assertEquals(5, t.size(), t.toString());
        assertTrue(t.get(0).startsWith("◔") && t.get(0).contains("Passo a"), t.get(0));
        assertTrue(t.get(1).startsWith("✋") && t.get(1).contains("Passo b"), t.get(1));
        assertTrue(t.get(2).startsWith("✓") && t.get(2).contains("Passo c"), t.get(2));
        assertTrue(t.get(3).startsWith("✗") && t.get(3).contains("Passo d"), t.get(3));
        assertTrue(t.get(4).startsWith("○") && t.get(4).contains("Passo e"), t.get(4));
    }

    @Test
    void okConsecutivosRecolhem() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        AtomicReference<List<Passo>> passos = new AtomicReference<>(List.of(p("a", EstadoPasso.OK, ""),
                p("b", EstadoPasso.OK, ""), p("c", EstadoPasso.OK, "lida"), p("d", EstadoPasso.EM_CURSO, "2 de 5"),
                p("e", EstadoPasso.PENDENTE, "")));
        PassosPanel painel = FxTeste.naThread(() -> new PassosPanel(Fase.PLANILHA, passos::get));
        List<String> t = textos(painel);
        assertEquals(4, t.size(), t.toString());
        assertTrue(t.get(0).startsWith("✓ 2 passos feitos"), t.get(0));
        assertTrue(t.get(1).contains("Passo c") && t.get(1).contains("lida"), "o último OK fica à vista: " + t);
        assertFalse(String.join("|", t).contains("Passo a"));
        // um clique expande; o estado sobrevive ao redesenho
        FxTeste.naThread(() -> { painel.alternarFeitos(); painel.atualizar(); return null; });
        t = textos(painel);
        assertEquals(6, t.size(), t.toString());
        assertTrue(String.join("|", t).contains("Passo a") && String.join("|", t).contains("Passo b"));
        FxTeste.naThread(() -> { painel.alternarFeitos(); painel.atualizar(); return null; });
        assertEquals(4, textos(painel).size());
        // um OK só no começo não recolhe nada
        passos.set(List.of(p("a", EstadoPasso.OK, ""), p("b", EstadoPasso.EM_CURSO, "")));
        FxTeste.naThread(() -> { painel.atualizar(); return null; });
        assertEquals(List.of("✓", "◔"), textos(painel).stream().map(s -> s.substring(0, 1)).toList());
    }

    @Test
    void destacaEmCursoEEsperandoVoce() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        PassosPanel painel = painel(List.of(p("a", EstadoPasso.PENDENTE, ""), p("b", EstadoPasso.EM_CURSO, "lendo"),
                p("c", EstadoPasso.ESPERANDO_VOCE, "Resolva o captcha na tela da Receita")));
        List<List<String>> classes = FxTeste.naThread(() -> {
            List<List<String>> r = new ArrayList<>();
            for (Label l : painel.linhas()) r.add(List.copyOf(l.getStyleClass()));
            return r;
        });
        assertFalse(classes.get(0).contains("passo-curso") || classes.get(0).contains("passo-voce"));
        assertTrue(classes.get(1).contains("passo-curso"), classes.toString());
        assertTrue(classes.get(2).contains("passo-voce"), classes.toString());
        assertTrue(textos(painel).get(2).contains("Resolva o captcha na tela da Receita"));
    }

    @Test
    void erroMostraMotivo() throws Exception {
        assumeTrue(FxTeste.disponivel());
        Movimento.definirLigado(false);
        PassosPanel painel = painel(List.of(p("a", EstadoPasso.OK, ""),
                p("b", EstadoPasso.ERRO, "O Reinf recusou: período fechado"), p("c", EstadoPasso.PENDENTE, "")));
        String linha = textos(painel).get(1);
        assertTrue(linha.startsWith("✗") && linha.contains("O Reinf recusou: período fechado"), linha);
        assertTrue(FxTeste.naThread(() -> painel.linhas().get(1).getStyleClass().contains("passo-erro")));
    }
}
