package br.tesouraria.siafi.impostos;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regras de dependência: o núcleo não conhece impostos, e impostos não conhece a automação de DH. */
class ArquiteturaTest {
    private static final Pattern IMPORT_IMPOSTOS =
            Pattern.compile("^\\s*import\\s+(?:static\\s+)?br\\.tesouraria\\.siafi\\.impostos[\\w.]*;", Pattern.MULTILINE);
    private static final Pattern IMPORT_DH =
            Pattern.compile("^\\s*import\\s+(?:static\\s+)?br\\.tesouraria\\.siafi\\.(?:dh|app)[\\w.]*;", Pattern.MULTILINE);

    /** O surefire roda com a raiz do repositório como diretório de trabalho (ver pom pai). */
    private static List<String> importsProibidos(Path fontes, Pattern proibido) throws IOException {
        assertTrue(Files.isDirectory(fontes), "pasta de fontes não existe: " + fontes.toAbsolutePath());
        List<String> erros = new ArrayList<>();
        try (Stream<Path> s = Files.walk(fontes)) {
            for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                if (proibido.matcher(Files.readString(p)).find()) erros.add(fontes.relativize(p).toString());
            }
        }
        return erros;
    }

    @Test
    void nucleoNaoImportaImpostos() throws IOException {
        assertEquals(List.of(), importsProibidos(Path.of("siafi-core", "src", "main", "java"), IMPORT_IMPOSTOS));
    }

    @Test
    void impostosNaoImportaDh() throws IOException {
        assertEquals(List.of(), importsProibidos(Path.of("siafi-impostos", "src", "main", "java"), IMPORT_DH));
    }
}
