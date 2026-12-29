package br.tesouraria.siafi.impostos.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OrientacaoDctfwebTest {
    private static final String SPEC = "docs/superpowers/specs/2026-10-13-darf-impostos-fase3-design.md";

    /** Sobe a partir do diretório de trabalho até achar a raiz do projeto (onde está docs/). */
    private static Path spec() {
        for (Path d = Path.of("").toAbsolutePath(); d != null; d = d.getParent()) {
            if (Files.exists(d.resolve(SPEC))) return d.resolve(SPEC);
        }
        throw new IllegalStateException("spec não encontrado: " + SPEC);
    }

    private static List<Boolean> todos(boolean valor) {
        return new ArrayList<>(Collections.nCopies(OrientacaoDctfweb.passos().size(), valor));
    }

    @Test
    void prontoComTodosOsPassosEPdfOpcional(@TempDir Path dir) throws IOException {
        Path pdf = Files.writeString(dir.resolve("guia.pdf"), "x");
        assertTrue(OrientacaoDctfweb.podeConcluir(todos(true), pdf));
        List<Boolean> faltando = todos(true);
        faltando.set(2, false);
        assertFalse(OrientacaoDctfweb.podeConcluir(faltando, pdf));
        assertFalse(OrientacaoDctfweb.podeConcluir(faltando, null));
        // decisão de 15/10/2026: o PDF pode ser informado no cartão 4
        assertTrue(OrientacaoDctfweb.podeConcluir(todos(true), null));

        EstadoImpostos estado = new EstadoImpostos();
        estado.concluir(Fase.PLANILHA);
        estado.concluir(Fase.REINF);
        OrientacaoDctfweb.concluir(estado, todos(true), pdf);
        assertEquals(Situacao.CONCLUIDO, estado.situacao(Fase.DCTFWEB));
        assertEquals(pdf, estado.guiaPdf().orElseThrow());
        assertTrue(estado.aberta(Fase.GUIA_NP));
    }

    @Test
    void pdfInformadoMasInexistenteAindaRecusa(@TempDir Path dir) {
        EstadoImpostos estado = new EstadoImpostos();
        estado.concluir(Fase.PLANILHA);
        estado.concluir(Fase.REINF);
        assertFalse(OrientacaoDctfweb.podeConcluir(todos(true), dir.resolve("nao-existe.pdf")));
        assertThrows(IllegalArgumentException.class,
                () -> OrientacaoDctfweb.concluir(estado, todos(true), dir.resolve("nao-existe.pdf")));
        assertEquals(Situacao.PENDENTE, estado.situacao(Fase.DCTFWEB));
        assertTrue(estado.guiaPdf().isEmpty());
    }

    @Test
    void concluirSemPdfConclui() {
        EstadoImpostos estado = new EstadoImpostos();
        estado.concluir(Fase.PLANILHA);
        estado.concluir(Fase.REINF);
        OrientacaoDctfweb.concluir(estado, todos(true), null);
        assertEquals(Situacao.CONCLUIDO, estado.situacao(Fase.DCTFWEB));
        assertTrue(estado.guiaPdf().isEmpty(), "sem PDF: o cartão 4 pede o caminho");
        assertTrue(estado.aberta(Fase.GUIA_NP));
    }

    @Test
    void concluirSemPdfNaoApagaGuiaJaInformada(@TempDir Path dir) throws IOException {
        Path pdf = Files.writeString(dir.resolve("guia.pdf"), "x");
        EstadoImpostos estado = new EstadoImpostos();
        estado.guiaPdf(pdf); // informada antes (no cartão 4 ou num Pronto anterior)
        OrientacaoDctfweb.concluir(estado, todos(true), null);
        assertEquals(Situacao.CONCLUIDO, estado.situacao(Fase.DCTFWEB));
        assertEquals(pdf, estado.guiaPdf().orElseThrow());
        // refazer o cartão 3 sem PDF também não apaga
        OrientacaoDctfweb.concluir(estado, todos(true), null);
        assertEquals(pdf, estado.guiaPdf().orElseThrow());
    }

    @Test
    void passoCincoDizQueOCaminhoPodeIrAquiOuNoCartao4() {
        String quinto = OrientacaoDctfweb.passos().get(4);
        assertTrue(quinto.contains("cartão 4"), quinto);
    }

    @Test
    void textoDosPassosIgualAoSpec() throws IOException {
        List<String> doSpec = new ArrayList<>();
        boolean dentro = false;
        for (String linha : Files.readAllLines(spec(), StandardCharsets.UTF_8)) {
            if (linha.startsWith("### 1.")) { dentro = true; continue; }
            if (dentro && linha.startsWith("### ")) break;
            if (dentro && linha.matches("\\d+\\. .*")) {
                doSpec.add(linha.replaceFirst("^\\d+\\. ", "").replace("`", "").replace("*", ""));
            }
        }
        assertEquals(5, doSpec.size());
        assertEquals(doSpec, OrientacaoDctfweb.passos());
    }

    @Test
    void doSegundoPagamentoEmDianteOsPassosSaoOsDaRetificadora() {
        assertEquals(OrientacaoDctfweb.passos(), OrientacaoDctfweb.passos(1));
        java.util.List<String> passos = OrientacaoDctfweb.passos(2);
        assertEquals(passos, OrientacaoDctfweb.passos(3));
        String tudo = String.join("\n", passos);
        for (String termo : java.util.List.of("retificadora", "Créditos Vinculáveis", "Importar da RFB", "Saldo a Pagar")) {
            assertTrue(tudo.contains(termo), termo);
        }
        java.util.List<Boolean> todos = java.util.Collections.nCopies(passos.size(), true);
        assertTrue(OrientacaoDctfweb.podeConcluir(2, todos, null));
        assertFalse(OrientacaoDctfweb.podeConcluir(1, todos, null));
    }
}
