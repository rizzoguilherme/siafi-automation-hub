package br.tesouraria.siafi.impostos.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class CatalogoDePassosTest {

    @Test
    void idsUnicosNaOrdemEQuantidades() {
        assertEquals(List.of("ug", "ler", "gercomp", "nps", "comparar", "gravar"), ids(Fase.PLANILHA));
        assertEquals(List.of("login", "captcha", "representar", "abrir", "serpro", "preencher", "enviar",
                "totalizador"), ids(Fase.REINF));
        assertEquals(List.of("guia", "ug", "origem", "copiar", "basicos", "pso", "pagamento", "predoc", "registrar"),
                ids(Fase.GUIA_NP));
        assertEquals(6, CatalogoDePassos.de(Fase.PLANILHA).size());
        assertEquals(8, CatalogoDePassos.de(Fase.REINF).size());
        assertEquals(9, CatalogoDePassos.de(Fase.GUIA_NP).size());
        assertTrue(CatalogoDePassos.de(Fase.DCTFWEB).isEmpty());
        for (Fase f : Fase.values()) {
            assertEquals(new HashSet<>(ids(f)).size(), ids(f).size());
            for (Passo p : CatalogoDePassos.de(f)) {
                assertEquals(EstadoPasso.PENDENTE, p.estado());
                assertEquals("", p.detalhe());
                assertFalse(p.titulo().isBlank());
            }
        }
    }

    @Test
    void passosDoUsuarioSaoExatamenteOsCinco() {
        Set<String> seus = new TreeSet<>();
        for (Fase f : Fase.values()) {
            for (Passo p : CatalogoDePassos.de(f)) if (p.seu()) seus.add(p.id());
        }
        assertEquals(new TreeSet<>(Set.of("captcha", "serpro", "enviar", "origem", "registrar")), seus);
    }

    @Test
    void passoUgVemPrimeiroNoCartao1EDepoisDoPdfNoCartao4() {
        assertEquals("Conferir a unidade gestora do SIAFI", CatalogoDePassos.de(Fase.PLANILHA).get(0).titulo());
        assertEquals("ug", ids(Fase.PLANILHA).get(0));
        // a conferência do CNPJ do PDF vem antes de qualquer toque no SIAFI (inclusive a troca de UG)
        assertEquals(List.of("guia", "ug"), ids(Fase.GUIA_NP).subList(0, 2));
    }

    @Test
    void titulosDoBrief() {
        assertEquals("Ler a planilha", CatalogoDePassos.de(Fase.PLANILHA).get(1).titulo());
        assertEquals("Enviar no Reinf (Concluir e enviar)", CatalogoDePassos.de(Fase.REINF).get(6).titulo());
        assertEquals("Conferir e registrar", CatalogoDePassos.de(Fase.GUIA_NP).get(8).titulo());
    }

    private static List<String> ids(Fase f) {
        return CatalogoDePassos.de(f).stream().map(Passo::id).toList();
    }
}
