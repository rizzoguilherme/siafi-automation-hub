package br.tesouraria.siafi.core.local;

import br.tesouraria.siafi.core.local.PastaLocal.Migracao;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PastaLocalTest {
    @TempDir Path raiz;

    private static final PastaLocal.Copia COPIA = Files::copy;

    private Path antiga() throws IOException {
        Path antiga = raiz.resolve("siafi-liq");
        Files.createDirectories(antiga.resolve("feriados"));
        Files.createDirectories(antiga.resolve("chrome-perfil/Default"));
        Files.writeString(antiga.resolve("dados.db"), "banco");
        Files.writeString(antiga.resolve("unidades.properties"), "unidade=1");
        Files.writeString(antiga.resolve("feriados/2026.txt"), "2026-12-25");
        Files.writeString(antiga.resolve("chrome-perfil/Default/Preferences"), "{}");
        return antiga;
    }

    private Path base() {
        return PastaLocal.base(Map.of("LOCALAPPDATA", raiz.toString()), "/home/u");
    }

    @Test
    void semVariavelUsaAPastaDoUsuario() {
        assertEquals(Path.of("/home/u", "siafi-automation-hub"), PastaLocal.base(Map.of(), "/home/u"));
        assertEquals(Path.of("/home/u", "siafi-automation-hub"), PastaLocal.base(Map.of("LOCALAPPDATA", " "), "/home/u"));
        assertEquals(Path.of("C:\\L", "siafi-automation-hub"), PastaLocal.base(Map.of("LOCALAPPDATA", "C:\\L"), "/home/u"));
    }

    @Test
    void semNenhumaPastaNaoCriaNadaEUsaANova() {
        assertEquals(Migracao.NADA_A_COPIAR, PastaLocal.migrar(raiz, COPIA));
        assertFalse(Files.exists(raiz.resolve("siafi-automation-hub")));
        assertEquals(raiz.resolve("siafi-automation-hub"), base());
    }

    @Test
    void soAAntigaCopiaTudoMenosOPerfilDoChromeENaoMexeNaAntiga() throws IOException {
        Path antiga = antiga();
        assertEquals(antiga, base());
        assertEquals(Migracao.COPIADA, PastaLocal.migrar(raiz, COPIA));
        Path nova = raiz.resolve("siafi-automation-hub");
        assertEquals(nova, base());
        assertEquals("banco", Files.readString(nova.resolve("dados.db")));
        assertEquals("unidade=1", Files.readString(nova.resolve("unidades.properties")));
        assertEquals("2026-12-25", Files.readString(nova.resolve("feriados/2026.txt")));
        assertFalse(Files.exists(nova.resolve("chrome-perfil")));
        assertFalse(Files.exists(raiz.resolve("siafi-automation-hub.copiando")));
        assertEquals("banco", Files.readString(antiga.resolve("dados.db")));
        assertTrue(Files.exists(antiga.resolve("chrome-perfil/Default/Preferences")));
    }

    @Test
    void comAsDuasNaoCopiaNadaEUsaANova() throws IOException {
        antiga();
        Path nova = Files.createDirectories(raiz.resolve("siafi-automation-hub"));
        Files.writeString(nova.resolve("dados.db"), "novo");
        assertEquals(Migracao.JA_EXISTE, PastaLocal.migrar(raiz, COPIA));
        assertEquals("novo", Files.readString(nova.resolve("dados.db")));
        assertEquals(nova, base());
    }

    @Test
    void falhaNoMeioNaoDeixaPastaNovaPelaMetadeESegueNaAntiga() throws IOException {
        Path antiga = antiga();
        AtomicInteger copiados = new AtomicInteger();
        PastaLocal.Copia falhaNoSegundo = (o, d) -> {
            if (copiados.incrementAndGet() == 2) throw new IOException("disco cheio");
            Files.copy(o, d);
        };
        assertEquals(Migracao.FALHOU, PastaLocal.migrar(raiz, falhaNoSegundo));
        assertFalse(Files.exists(raiz.resolve("siafi-automation-hub")));
        assertFalse(Files.exists(raiz.resolve("siafi-automation-hub.copiando")));
        assertEquals(antiga, base());
        assertEquals(Migracao.COPIADA, PastaLocal.migrar(raiz, COPIA));
    }

    @Test
    void sobraDeUmaCopiaInterrompidaEApagadaAntesDeCopiarDeNovo() throws IOException {
        antiga();
        Files.createDirectories(raiz.resolve("siafi-automation-hub.copiando"));
        Files.writeString(raiz.resolve("siafi-automation-hub.copiando/lixo.tmp"), "x");
        assertEquals(Migracao.COPIADA, PastaLocal.migrar(raiz, COPIA));
        assertFalse(Files.exists(raiz.resolve("siafi-automation-hub/lixo.tmp")));
    }
}
