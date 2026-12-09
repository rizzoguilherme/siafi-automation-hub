package br.tesouraria.siafi;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regras de dependência entre os módulos-alvo (core, dh, app). O destino de cada classe vem de
 * tools/mapa-fase-a.txt; as classes ainda não movidas ficam em arquitetura-pendentes.txt (catraca: a lista só encolhe).
 */
class ArquiteturaTest {
    private static final List<String> MODULOS = List.of("siafi-core", "siafi-dh", "siafi-app");
    private static final Pattern IMPORT = Pattern.compile("^\\s*import\\s+(?:static\\s+)?(br\\.tesouraria\\.siafi[\\w.]*);", Pattern.MULTILINE);

    /** FQCN atual -> pacote de destino. */
    private static Map<String, String> mapa() throws IOException {
        Map<String, String> m = new LinkedHashMap<>();
        for (String linha : Files.readAllLines(Path.of("tools", "mapa-fase-a.txt"))) {
            int c = linha.indexOf('#');
            String l = (c < 0 ? linha : linha.substring(0, c)).trim();
            if (l.isEmpty()) continue;
            String[] p = l.split("->");
            m.put(p[0].trim(), p[1].trim());
        }
        return m;
    }

    private static Set<String> pendentes() throws IOException {
        try (var in = ArquiteturaTest.class.getResourceAsStream("/arquitetura-pendentes.txt")) {
            return new String(in.readAllBytes()).lines().map(String::trim).filter(s -> !s.isEmpty())
                    .collect(Collectors.toCollection(TreeSet::new));
        }
    }

    private static String simples(String fq) {
        return fq.substring(fq.lastIndexOf('.') + 1);
    }

    private static String pacote(String fq) {
        return fq.substring(0, fq.lastIndexOf('.'));
    }

    static String grupo(String pacoteDestino) {
        if (pacoteDestino.startsWith("br.tesouraria.siafi.core")) return "core";
        if (pacoteDestino.startsWith("br.tesouraria.siafi.dh")) return "dh";
        return "app";
    }

    /** Classes existentes: FQCN atual (pelo caminho do arquivo) -> conteúdo. */
    private static Map<String, String> classesAtuais() throws IOException {
        Map<String, String> r = new TreeMap<>();
        for (String modulo : MODULOS) {
            Path fontes = Path.of(modulo, "src", "main", "java");
            try (Stream<Path> s = Files.walk(fontes)) {
                for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                    String rel = fontes.relativize(p).toString().replace('\\', '/');
                    r.put(rel.substring(0, rel.length() - 5).replace('/', '.'), Files.readString(p));
                }
            }
        }
        return r;
    }

    /** Cada classe está no módulo que o seu pacote de destino manda. */
    @Test
    void cadaClasseEstaNoModuloDoSeuGrupo() throws IOException {
        List<String> erros = new ArrayList<>();
        for (String modulo : MODULOS) {
            Path fontes = Path.of(modulo, "src", "main", "java");
            try (Stream<Path> s = Files.walk(fontes)) {
                for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                    String rel = fontes.relativize(p).toString().replace('\\', '/');
                    String pacote = pacote(rel.substring(0, rel.length() - 5).replace('/', '.'));
                    String esperado = switch (grupo(pacote)) {
                        case "core" -> "siafi-core";
                        case "dh" -> "siafi-dh";
                        default -> "siafi-app";
                    };
                    if (!esperado.equals(modulo)) erros.add(rel + " esta em " + modulo + ", devia estar em " + esperado);
                }
            }
        }
        assertEquals(List.of(), erros);
    }

    /** Grupo (pelo destino do mapa) de uma classe, achada pelo nome atual ou pelo nome já no destino. */
    private static Map<String, String> grupoPorFqcn(Map<String, String> mapa) {
        Map<String, String> g = new HashMap<>();
        mapa.forEach((fq, dest) -> {
            g.put(fq, grupo(dest));
            g.put(dest + "." + simples(fq), grupo(dest));
        });
        return g;
    }

    private static List<String> violacoes(String origem, Set<String> proibidos) throws IOException {
        Map<String, String> mapa = mapa();
        Map<String, String> g = grupoPorFqcn(mapa);
        List<String> erros = new ArrayList<>();
        for (var e : classesAtuais().entrySet()) {
            String grupoDaClasse = g.get(e.getKey());
            if (!origem.equals(grupoDaClasse)) continue;
            Matcher m = IMPORT.matcher(e.getValue());
            while (m.find()) {
                String alvo = g.get(m.group(1));
                if (alvo != null && proibidos.contains(alvo)) {
                    erros.add(simples(e.getKey()) + " (" + origem + ") importa " + simples(m.group(1)) + " (" + alvo + ")");
                }
            }
        }
        return erros;
    }

    @Test
    void coreNaoImportaDhNemApp() throws IOException {
        assertEquals(List.of(), violacoes("core", Set.of("dh", "app")));
    }

    /** Impostos fica fora do mapa da fase A: confere direto nas fontes que core e dh não o importam. */
    @Test
    void coreEDhNaoImportamImpostos() throws IOException {
        List<String> erros = new ArrayList<>();
        for (String modulo : List.of("siafi-core", "siafi-dh")) {
            Path fontes = Path.of(modulo, "src", "main", "java");
            try (Stream<Path> s = Files.walk(fontes)) {
                for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                    if (Files.readString(p).contains("import br.tesouraria.siafi.impostos")) erros.add(modulo + ": " + fontes.relativize(p));
                }
            }
        }
        assertEquals(List.of(), erros);
    }

    @Test
    void dhImportaSoCoreEDh() throws IOException {
        assertEquals(List.of(), violacoes("dh", Set.of("app")));
    }

    @Test
    void todaClasseDoMapaExiste() throws IOException {
        Set<String> atuais = classesAtuais().keySet();
        List<String> faltam = new ArrayList<>();
        mapa().forEach((fq, dest) -> {
            if (!atuais.contains(fq) && !atuais.contains(dest + "." + simples(fq))) faltam.add(fq);
        });
        assertEquals(List.of(), faltam);
    }

    @Test
    void classeForaDoPacoteDoMapaSoSePendente() throws IOException {
        Set<String> atuais = classesAtuais().keySet();
        Set<String> pend = pendentes();
        List<String> erros = new ArrayList<>();
        mapa().forEach((fq, dest) -> {
            boolean noLugar = atuais.contains(dest + "." + simples(fq));
            boolean pendente = pend.contains(simples(fq));
            if (!noLugar && !pendente) erros.add(simples(fq) + " fora do lugar e fora da lista de pendentes");
            if (noLugar && pendente) erros.add(simples(fq) + " ja esta no lugar: tire da lista de pendentes");
        });
        assertEquals(List.of(), erros);
    }

    @Test
    void semCicloEntreSubpacotesDeDh() throws IOException {
        Assumptions.assumeTrue(pendentes().isEmpty(), "ativo so quando nao ha classes pendentes");
        Map<String, Set<String>> arestas = new TreeMap<>();
        for (var e : classesAtuais().entrySet()) {
            String pac = pacote(e.getKey());
            if (!pac.startsWith("br.tesouraria.siafi.dh")) continue;
            Matcher m = IMPORT.matcher(e.getValue());
            while (m.find()) {
                String alvo = pacote(m.group(1));
                if (alvo.startsWith("br.tesouraria.siafi.dh") && !alvo.equals(pac)) {
                    arestas.computeIfAbsent(pac, k -> new TreeSet<>()).add(alvo);
                }
            }
        }
        List<String> ciclo = new ArrayList<>();
        for (String no : arestas.keySet()) {
            if (alcanca(arestas, no, no, new HashSet<>())) ciclo.add(no);
        }
        assertTrue(ciclo.isEmpty(), "ciclo entre pacotes de dh: " + ciclo);
    }

    private static boolean alcanca(Map<String, Set<String>> a, String de, String alvo, Set<String> vistos) {
        for (String viz : a.getOrDefault(de, Set.of())) {
            if (viz.equals(alvo)) return true;
            if (vistos.add(viz) && alcanca(a, viz, alvo, vistos)) return true;
        }
        return false;
    }

    /** Nenhum módulo usa Swing ou AWT: a interface é JavaFX. */
    @Test
    void nenhumModuloUsaSwing() throws IOException {
        List<String> erros = new ArrayList<>();
        for (String modulo : MODULOS) {
            try (Stream<Path> s = Files.walk(Path.of(modulo, "src", "main", "java"))) {
                for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                    String texto = Files.readString(p);
                    if (texto.contains("javax.swing") || texto.contains("java.awt")) {
                        erros.add(p.getFileName() + " usa Swing/AWT");
                    }
                }
            }
        }
        assertEquals(List.of(), erros);
    }

    /** Banco de dados só no módulo app: a regra de negócio fala com portas (interfaces), nunca com JDBC. */
    @Test
    void jdbcSoNoApp() throws IOException {
        List<String> erros = new ArrayList<>();
        for (String modulo : List.of("siafi-core", "siafi-dh")) {
            try (Stream<Path> s = Files.walk(Path.of(modulo, "src", "main", "java"))) {
                for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                    String texto = Files.readString(p);
                    if (texto.contains("java.sql") || texto.contains("org.sqlite")) erros.add(p.getFileName() + " usa JDBC");
                }
            }
        }
        assertEquals(List.of(), erros);
    }

    /** JavaFX só no módulo app: o núcleo e a DH continuam testáveis sem tela. */
    @Test
    void javafxSoNoApp() throws IOException {
        List<String> erros = new ArrayList<>();
        for (String modulo : List.of("siafi-core", "siafi-dh")) {
            try (Stream<Path> s = Files.walk(Path.of(modulo, "src", "main", "java"))) {
                for (Path p : s.filter(f -> f.toString().endsWith(".java")).toList()) {
                    if (Files.readString(p).contains("javafx.")) erros.add(p.getFileName() + " usa javafx");
                }
            }
        }
        assertEquals(List.of(), erros);
    }
}
