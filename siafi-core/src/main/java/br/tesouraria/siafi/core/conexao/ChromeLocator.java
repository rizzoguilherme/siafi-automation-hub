package br.tesouraria.siafi.core.conexao;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class ChromeLocator {
    private ChromeLocator() {}

    public static Optional<Path> localizar(List<Path> candidatos) {
        return candidatos.stream().filter(Files::isRegularFile).findFirst();
    }

    public static List<Path> candidatosPadrao() {
        List<Path> caminhos = new ArrayList<>();
        for (String variavel : List.of("ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA")) {
            String base = System.getenv(variavel);
            if (base != null) {
                caminhos.add(Path.of(base, "Google", "Chrome", "Application", "chrome.exe"));
            }
        }
        return caminhos;
    }
}