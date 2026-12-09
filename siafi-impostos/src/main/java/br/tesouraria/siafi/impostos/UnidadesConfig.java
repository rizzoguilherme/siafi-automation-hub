package br.tesouraria.siafi.impostos;

import br.tesouraria.siafi.core.local.PastaLocal;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

/**
 * Dados da Matriz e da Secundária guardados por máquina (formato {@link Properties} em UTF-8; gravação atômica).
 * Imutável. Carregar nunca lança: o que não puder ser lido vira campo vazio, com aviso.
 */
public final class UnidadesConfig {

    private final Map<Unidade, DadosUnidade> dados;
    private final List<String> avisos;

    private UnidadesConfig(Map<Unidade, DadosUnidade> dados, List<String> avisos) {
        this.dados = dados;
        this.avisos = List.copyOf(avisos);
    }

    /** Arquivo ausente: tudo vazio, sem aviso. Ilegível ou com campo inválido: campo vazio e aviso. */
    public static UnidadesConfig carregar(Path arquivo) {
        Map<Unidade, DadosUnidade> m = vazio();
        List<String> avisos = new ArrayList<>();
        try {
            if (arquivo == null || !Files.isRegularFile(arquivo)) return new UnidadesConfig(m, avisos);
            Properties p = new Properties();
            try (Reader r = new InputStreamReader(Files.newInputStream(arquivo),
                    StandardCharsets.UTF_8.newDecoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT))) {
                p.load(r);
            }
            for (Unidade u : Unidade.values()) {
                String pre = chave(u);
                String cnpj = campo(p, pre + ".cnpj", "CNPJ", u, avisos, 14);
                String ug = campo(p, pre + ".ug", "UG", u, avisos, 6);
                String periodo = campoPeriodo(p, pre + ".periodo", u, avisos);
                m.put(u, new DadosUnidade(cnpj, ug, periodo));
            }
            DadosUnidade matriz = m.get(Unidade.MATRIZ);
            DadosUnidade secundaria = m.get(Unidade.SECUNDARIA);
            if (!matriz.cnpj().isEmpty() && matriz.cnpj().equals(secundaria.cnpj())) {
                m.put(Unidade.SECUNDARIA, new DadosUnidade("", secundaria.ug(), secundaria.periodo()));
                avisos.add(Unidade.SECUNDARIA.rotulo() + ": o CNPJ era igual ao da " + Unidade.MATRIZ.rotulo()
                        + "; cada unidade tem o seu. O campo foi deixado vazio.");
            }
        } catch (IOException | RuntimeException e) {
            m = vazio();
            avisos.add("Não foi possível ler os dados das unidades; preencha de novo.");
        }
        return new UnidadesConfig(m, avisos);
    }

    public DadosUnidade dados(Unidade u) {
        return dados.get(u);
    }

    public UnidadesConfig com(Unidade u, DadosUnidade d) {
        Map<Unidade, DadosUnidade> m = new EnumMap<>(dados);
        m.put(u, d == null ? DadosUnidade.VAZIO : d);
        return new UnidadesConfig(m, avisos);
    }

    public List<String> avisos() {
        return avisos;
    }

    /** Qual unidade tem este CNPJ (14 números); vazio se nenhuma ou se o CNPJ for vazio. */
    public Optional<Unidade> unidadeDoCnpj(String cnpj14) {
        if (cnpj14 == null || cnpj14.isEmpty()) return Optional.empty();
        for (Unidade u : Unidade.values())
            if (cnpj14.equals(dados.get(u).cnpj())) return Optional.of(u);
        return Optional.empty();
    }

    public void gravar(Path arquivo) throws IOException {
        Properties p = new Properties();
        for (Unidade u : Unidade.values()) {
            DadosUnidade d = dados.get(u);
            p.setProperty(chave(u) + ".cnpj", d.cnpj());
            p.setProperty(chave(u) + ".ug", d.ug());
            p.setProperty(chave(u) + ".periodo", d.periodo());
        }
        Path pasta = arquivo.toAbsolutePath().getParent();
        if (pasta != null) Files.createDirectories(pasta);
        Path tmp = arquivo.resolveSibling(arquivo.getFileName() + ".tmp");
        try {
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                p.store(w, null);
            }
            Files.move(tmp, arquivo, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignorado) {
                // nada a fazer
            }
            throw e;
        }
    }

    /** unidades.properties na {@link PastaLocal}. */
    public static Path caminhoPadrao() {
        return PastaLocal.base().resolve("unidades.properties");
    }

    // ---- internos ----

    private static Map<Unidade, DadosUnidade> vazio() {
        Map<Unidade, DadosUnidade> m = new EnumMap<>(Unidade.class);
        for (Unidade u : Unidade.values()) m.put(u, DadosUnidade.VAZIO);
        return m;
    }

    private static String chave(Unidade u) {
        return u == Unidade.MATRIZ ? "matriz" : "secundaria";
    }

    private static String campo(Properties p, String k, String nome, Unidade u, List<String> avisos, int tam) {
        String v = p.getProperty(k, "");
        try {
            DadosUnidade d = nome.equals("CNPJ") ? DadosUnidade.validar(v, "", "") : DadosUnidade.validar("", v, "");
            return tam == 14 ? d.cnpj() : d.ug();
        } catch (IllegalArgumentException e) {
            avisos.add(u.rotulo() + ": " + e.getMessage() + " O campo foi deixado vazio.");
            return "";
        }
    }

    private static String campoPeriodo(Properties p, String k, Unidade u, List<String> avisos) {
        try {
            return DadosUnidade.validar("", "", p.getProperty(k, "")).periodo();
        } catch (IllegalArgumentException e) {
            avisos.add(u.rotulo() + ": " + e.getMessage() + " O campo foi deixado vazio.");
            return "";
        }
    }
}
