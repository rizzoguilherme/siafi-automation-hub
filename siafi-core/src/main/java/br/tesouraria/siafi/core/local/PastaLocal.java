package br.tesouraria.siafi.core.local;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Pasta da ferramenta na máquina: %LOCALAPPDATA%\siafi-automation-hub (banco, feriados, unidades, log e perfil do
 * Chrome); sem a variável (fora do Windows), na pasta do usuário. As versões antigas usavam %LOCALAPPDATA%\siafi-liq:
 * {@link #migrar} copia essa pasta para a nova uma vez, na abertura do app, e enquanto a cópia não for feita
 * {@link #base} continua devolvendo a antiga, para nenhum dado sumir. A pasta antiga nunca é apagada nem alterada.
 */
public final class PastaLocal {
    public static final String NOME = "siafi-automation-hub";
    static final String NOME_ANTIGO = "siafi-liq";
    /** O perfil do Chrome não é copiado: guarda só a sessão do navegador, e o Chrome cria um novo. */
    static final String PERFIL_CHROME = "chrome-perfil";

    public enum Migracao { NADA_A_COPIAR, JA_EXISTE, COPIADA, FALHOU }

    /** Copia um arquivo; trocável nos testes para simular falha no meio da cópia. */
    interface Copia {
        void copiar(Path origem, Path destino) throws IOException;
    }

    private PastaLocal() {}

    public static Path base() {
        return base(System.getenv(), System.getProperty("user.home"));
    }

    /** A pasta nova; a antiga só enquanto a nova não existe e a antiga existe (cópia ainda não feita ou falhou). */
    public static Path base(Map<String, String> ambiente, String pastaDoUsuario) {
        Path raiz = raiz(ambiente, pastaDoUsuario);
        Path nova = raiz.resolve(NOME);
        Path antiga = raiz.resolve(NOME_ANTIGO);
        return !Files.exists(nova) && Files.isDirectory(antiga) ? antiga : nova;
    }

    public static Migracao migrar() {
        return migrar(raiz(System.getenv(), System.getProperty("user.home")),
                (o, d) -> Files.copy(o, d, StandardCopyOption.COPY_ATTRIBUTES));
    }

    /**
     * Copia a pasta antiga para uma temporária ao lado e só no fim a renomeia para a nova, para uma cópia pela metade
     * nunca parecer completa. Se algo falhar, apaga a temporária e devolve FALHOU: a pasta antiga segue em uso.
     */
    static Migracao migrar(Path raiz, Copia copia) {
        Path nova = raiz.resolve(NOME);
        Path antiga = raiz.resolve(NOME_ANTIGO);
        if (Files.exists(nova)) return Migracao.JA_EXISTE;
        if (!Files.isDirectory(antiga)) return Migracao.NADA_A_COPIAR;
        Path temporaria = raiz.resolve(NOME + ".copiando");
        try {
            apagar(temporaria);
            Files.walkFileTree(antiga, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                    if (dir.equals(antiga.resolve(PERFIL_CHROME))) return FileVisitResult.SKIP_SUBTREE;
                    Files.createDirectories(temporaria.resolve(antiga.relativize(dir).toString()));
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path arquivo, BasicFileAttributes attrs) throws IOException {
                    copia.copiar(arquivo, temporaria.resolve(antiga.relativize(arquivo).toString()));
                    return FileVisitResult.CONTINUE;
                }
            });
            try {
                Files.move(temporaria, nova, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporaria, nova);
            }
            return Migracao.COPIADA;
        } catch (IOException | RuntimeException e) {
            try {
                apagar(temporaria);
            } catch (IOException ignorada) {
                // sobra a temporária; a próxima abertura apaga e tenta de novo
            }
            return Migracao.FALHOU;
        }
    }

    private static Path raiz(Map<String, String> ambiente, String pastaDoUsuario) {
        String base = ambiente.get("LOCALAPPDATA");
        if (base == null || base.isBlank()) {
            base = pastaDoUsuario;
        }
        return Path.of(base);
    }

    private static void apagar(Path pasta) throws IOException {
        if (!Files.exists(pasta)) return;
        try (Stream<Path> s = Files.walk(pasta)) {
            for (Path p : s.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(p);
            }
        }
    }
}
