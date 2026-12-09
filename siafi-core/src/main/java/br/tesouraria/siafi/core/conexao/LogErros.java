package br.tesouraria.siafi.core.conexao;

import br.tesouraria.siafi.core.local.PastaLocal;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;

/** Log técnico por máquina. Grava só código e nome da classe da exceção, nunca texto de mensagem. */
public final class LogErros {
    private final Path arquivo;

    public LogErros(Path arquivo) {
        this.arquivo = arquivo;
    }

    public static LogErros padrao() {
        return new LogErros(arquivoPadrao(System.getenv(), System.getProperty("user.home")));
    }

    /** erros.log na {@link PastaLocal}. */
    static Path arquivoPadrao(java.util.Map<String, String> ambiente, String pastaDoUsuario) {
        return PastaLocal.base(ambiente, pastaDoUsuario).resolve("erros.log");
    }

    public void registrar(String codigo, Throwable causa) {
        String linha = Instant.now() + " " + codigo + " "
                + (causa == null ? "-" : causa.getClass().getName()) + System.lineSeparator();
        try {
            Files.createDirectories(arquivo.getParent());
            Files.writeString(arquivo, linha, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignorado) {
            // O log não pode derrubar a ferramenta.
        }
    }
}
