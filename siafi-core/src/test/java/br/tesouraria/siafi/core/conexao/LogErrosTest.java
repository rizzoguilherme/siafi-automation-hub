package br.tesouraria.siafi.core.conexao;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogErrosTest {
    @TempDir Path dir;

    @Test
    void gravaCodigoENomeDaClasseSemOTextoDaMensagem() throws IOException {
        Path arquivo = dir.resolve("sub/erros.log");
        new LogErros(arquivo).registrar("CONEXAO_FALHA", new IllegalStateException("CNPJ 12.345.678/0001-90"));
        String conteudo = Files.readString(arquivo);
        assertTrue(conteudo.contains("CONEXAO_FALHA"));
        assertTrue(conteudo.contains("java.lang.IllegalStateException"));
        assertFalse(conteudo.contains("CNPJ"));
    }

    @Test
    void parouNoSiafiGravaSoCodigoEClasseSemOndeNemRespostaDoSiafi() throws IOException {
        Path arquivo = dir.resolve("erros.log");
        new LogErros(arquivo).registrar("PREENCHIMENTO_PAROU", new br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException(
                "Parou no CNPJ 11.222.333/0001-81 da ACME", "valor 3.075,40 conta 56789-0 agencia 1234"));
        String conteudo = Files.readString(arquivo);
        assertTrue(conteudo.contains("PREENCHIMENTO_PAROU"));
        assertTrue(conteudo.contains("br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException"));
        for (String proibido : new String[] {"11.222", "0001-81", "ACME", "3.075,40", "56789", "1234", "SIAFI respondeu"}) {
            assertFalse(conteudo.contains(proibido), proibido);
        }
    }

    @Test
    void acrescentaSemApagarOQueJaExiste() throws IOException {
        Path arquivo = dir.resolve("erros.log");
        LogErros log = new LogErros(arquivo);
        log.registrar("A", null);
        log.registrar("B", null);
        assertTrue(Files.readAllLines(arquivo).size() == 2);
    }

    @Test
    void falhaAoGravarNaoQuebraAFerramenta() throws IOException {
        Path umArquivo = dir.resolve("arquivo");
        Files.writeString(umArquivo, "x");
        assertDoesNotThrow(() -> new LogErros(umArquivo.resolve("erros.log")).registrar("A", null));
    }

    @Test
    void arquivoPadraoUsaALocalAppDataEDepoisAPastaDoUsuario() {
        assertEquals(java.nio.file.Path.of("C:\\Users\\x\\AppData\\Local", "siafi-automation-hub", "erros.log"),
                LogErros.arquivoPadrao(java.util.Map.of("LOCALAPPDATA", "C:\\Users\\x\\AppData\\Local"), "/home/u"));
        assertEquals(java.nio.file.Path.of("/home/u", "siafi-automation-hub", "erros.log"),
                LogErros.arquivoPadrao(java.util.Map.of(), "/home/u"));
        assertEquals(java.nio.file.Path.of("/home/u", "siafi-automation-hub", "erros.log"),
                LogErros.arquivoPadrao(java.util.Map.of("LOCALAPPDATA", " "), "/home/u"));
    }
}
