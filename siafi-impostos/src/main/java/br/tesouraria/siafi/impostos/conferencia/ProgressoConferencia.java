package br.tesouraria.siafi.impostos.conferencia;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import br.tesouraria.siafi.impostos.Periodos;
import br.tesouraria.siafi.impostos.planilha.CodigoNP;
import br.tesouraria.siafi.impostos.planilha.Lancamento;
import br.tesouraria.siafi.impostos.planilha.RegistroReinf;

/**
 * Arquivo de progresso da conferência: guarda as leituras já feitas por NP, ao lado da planilha, para retomar
 * depois de uma parada. Formato {@link Properties} em UTF-8; gravação atômica. Nada é registrado em log.
 */
public final class ProgressoConferencia {

    /** O que identifica "a mesma conferência": se mudar, o progresso não vale. */
    public record Chave(long tamanhoPlanilha, int diaVencimento, Periodos.Periodo pagamento, Periodos.Periodo vencimento) {}

    /** {@code descartado} é o motivo de não ter aproveitado o arquivo (nulo se aproveitou ou se não havia). */
    public record Carga(List<LeituraNp> lidas, String descartado) {}

    private static final String VERSAO = "2";
    private static final String ILEGIVEL = "o arquivo de progresso está ilegível";

    private ProgressoConferencia() {}

    public static Path caminho(Path planilha) {
        return planilha.resolveSibling(planilha.getFileName() + ".progresso");
    }

    public static boolean existe(Path planilha) {
        return Files.isRegularFile(caminho(planilha));
    }

    public static int quantasLidas(Path planilha) {
        try {
            Properties p = carregar(caminho(planilha));
            if (!VERSAO.equals(p.getProperty("versao")) || !estruturaCompleta(p)) return 0;
            return Integer.parseInt(p.getProperty("n"));
        } catch (RuntimeException | IOException e) {
            return 0;
        }
    }

    public static void gravar(Path planilha, Chave chave, List<LeituraNp> lidas) throws IOException {
        Properties p = new Properties();
        p.setProperty("versao", VERSAO);
        p.setProperty("chave.tamanho", Long.toString(chave.tamanhoPlanilha()));
        p.setProperty("chave.dia", Integer.toString(chave.diaVencimento()));
        periodo(p, "chave.pagamento", chave.pagamento());
        periodo(p, "chave.vencimento", chave.vencimento());
        p.setProperty("n", Integer.toString(lidas.size()));
        for (int i = 0; i < lidas.size(); i++) escrever(p, "np." + i + ".", lidas.get(i));
        p.setProperty("chaves", Integer.toString(p.size()));

        Path destino = caminho(planilha);
        Path tmp = destino.resolveSibling(destino.getFileName() + ".tmp");
        try {
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                p.store(w, null);
            }
            Files.move(tmp, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignorado) {
                // nada a fazer
            }
            throw e;
        }
    }

    public static Carga ler(Path planilha, Chave chave) {
        try {
            Path arq = caminho(planilha);
            if (!Files.isRegularFile(arq)) return new Carga(List.of(), null);
            Properties p = carregar(arq);
            if (!VERSAO.equals(p.getProperty("versao")))
                return new Carga(List.of(), p.getProperty("versao") == null ? ILEGIVEL
                        : "o arquivo de progresso é de outra versão da ferramenta");
            if (!estruturaCompleta(p)) return new Carga(List.of(), ILEGIVEL);
            if (Long.parseLong(p.getProperty("chave.tamanho")) != chave.tamanhoPlanilha())
                return new Carga(List.of(), "a planilha mudou desde a última conferência");
            if (Integer.parseInt(p.getProperty("chave.dia")) != chave.diaVencimento())
                return new Carga(List.of(), "o dia de vencimento mudou");
            if (!periodo(p, "chave.pagamento").equals(chave.pagamento())
                    || !periodo(p, "chave.vencimento").equals(chave.vencimento()))
                return new Carga(List.of(), "o período mudou desde a última conferência");
            int n = Integer.parseInt(p.getProperty("n"));
            List<LeituraNp> lidas = new ArrayList<>();
            for (int i = 0; i < n; i++) lidas.add(lerNp(p, "np." + i + "."));
            return new Carga(List.copyOf(lidas), null);
        } catch (RuntimeException | IOException e) {
            return new Carga(List.of(), ILEGIVEL);
        }
    }

    public static void apagar(Path planilha) {
        try {
            Files.deleteIfExists(caminho(planilha));
        } catch (IOException | RuntimeException e) {
            // silencioso
        }
    }

    // ---- leitura/escrita ----

    private static Properties carregar(Path arq) throws IOException {
        Properties p = new Properties();
        try (Reader r = new InputStreamReader(Files.newInputStream(arq),
                StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT))) {
            p.load(r);
        }
        return p;
    }

    /** O total de chaves (sem a própria "chaves") tem de bater: pega arquivo truncado ou com chaves faltando. */
    private static boolean estruturaCompleta(Properties p) {
        String total = p.getProperty("chaves");
        return total != null && p.size() - 1 == Integer.parseInt(total);
    }

    private static void periodo(Properties p, String chave, Periodos.Periodo per) {
        p.setProperty(chave + ".de", per.de().toString());
        p.setProperty(chave + ".ate", per.ate().toString());
    }

    private static Periodos.Periodo periodo(Properties p, String chave) {
        return new Periodos.Periodo(LocalDate.parse(p.getProperty(chave + ".de")),
                LocalDate.parse(p.getProperty(chave + ".ate")));
    }

    /** Nulo vira ausência da chave. */
    private static void txt(Properties p, String chave, String valor) {
        if (valor != null) p.setProperty(chave, valor);
    }

    private static void escrever(Properties p, String k, LeituraNp l) {
        p.setProperty(k + "np", Integer.toString(l.np()));
        p.setProperty(k + "ano", Integer.toString(l.ano()));
        p.setProperty(k + "impressao", l.impressao());
        Lancamento a = l.lancamento();
        if (a != null) {
            p.setProperty(k + "lanc", "1");
            p.setProperty(k + "lanc.np", Integer.toString(a.np()));
            p.setProperty(k + "lanc.ano", Integer.toString(a.ano()));
            txt(p, k + "lanc.cnpj", a.cnpj());
            p.setProperty(k + "lanc.valor", Long.toString(a.valorCentavos()));
            txt(p, k + "lanc.codigo", a.codigo());
            p.setProperty(k + "lanc.pagina", Integer.toString(a.pagina()));
            p.setProperty(k + "lanc.indice", Integer.toString(a.indice()));
        }
        codigos(p, k + "codigo.", l.codigos());
        codigos(p, k + "recolhedor.", l.recolhedores());
        p.setProperty(k + "varios", Boolean.toString(l.variosRecolhedores()));
        p.setProperty(k + "dar", Boolean.toString(l.dar()));
        p.setProperty(k + "mista", Boolean.toString(l.mista()));
        p.setProperty(k + "reg.n", Integer.toString(l.registros().size()));
        for (int j = 0; j < l.registros().size(); j++) {
            RegistroReinf r = l.registros().get(j);
            String q = k + "reg." + j + ".";
            p.setProperty(q + "np", Integer.toString(r.np()));
            txt(p, q + "cnpj", r.cnpj());
            txt(p, q + "natureza", r.natureza());
            txt(p, q + "data", r.dataEmissao());
            txt(p, q + "obs", r.observacao());
            p.setProperty(q + "base", Long.toString(r.baseCentavos()));
            p.setProperty(q + "total", Long.toString(r.totalCentavos()));
            txt(p, q + "nome", r.nome());
        }
        p.setProperty(k + "nat.n", Integer.toString(l.naturezasCorrigidas().size()));
        for (int j = 0; j < l.naturezasCorrigidas().size(); j++)
            txt(p, k + "nat." + j, l.naturezasCorrigidas().get(j));
    }

    private static void codigos(Properties p, String k, List<CodigoNP> lista) {
        p.setProperty(k + "n", Integer.toString(lista.size()));
        for (int j = 0; j < lista.size(); j++) {
            CodigoNP c = lista.get(j);
            String q = k + j + ".";
            p.setProperty(q + "np", Integer.toString(c.np()));
            txt(p, q + "codigo", c.codigo());
            p.setProperty(q + "valor", Long.toString(c.valorCentavos()));
            txt(p, q + "cnpj", c.cnpj());
        }
    }

    private static String obrigatorio(Properties p, String chave) {
        String v = p.getProperty(chave);
        if (v == null) throw new IllegalStateException("faltou campo");
        return v;
    }

    private static int inteiro(Properties p, String chave) {
        return Integer.parseInt(obrigatorio(p, chave));
    }

    private static long longo(Properties p, String chave) {
        return Long.parseLong(obrigatorio(p, chave));
    }

    private static List<CodigoNP> lerCodigos(Properties p, String k) {
        int n = inteiro(p, k + "n");
        List<CodigoNP> lista = new ArrayList<>();
        for (int j = 0; j < n; j++) {
            String q = k + j + ".";
            lista.add(new CodigoNP(inteiro(p, q + "np"), p.getProperty(q + "codigo"), longo(p, q + "valor"),
                    p.getProperty(q + "cnpj")));
        }
        return List.copyOf(lista);
    }

    private static LeituraNp lerNp(Properties p, String k) {
        Lancamento lanc = null;
        if (p.getProperty(k + "lanc") != null)
            lanc = new Lancamento(inteiro(p, k + "lanc.np"), inteiro(p, k + "lanc.ano"), p.getProperty(k + "lanc.cnpj"),
                    longo(p, k + "lanc.valor"), p.getProperty(k + "lanc.codigo"), inteiro(p, k + "lanc.pagina"),
                    inteiro(p, k + "lanc.indice"));
        int nReg = inteiro(p, k + "reg.n");
        List<RegistroReinf> regs = new ArrayList<>();
        for (int j = 0; j < nReg; j++) {
            String q = k + "reg." + j + ".";
            regs.add(new RegistroReinf(inteiro(p, q + "np"), p.getProperty(q + "cnpj"), p.getProperty(q + "natureza"),
                    p.getProperty(q + "data"), p.getProperty(q + "obs"), longo(p, q + "base"), longo(p, q + "total"),
                    p.getProperty(q + "nome")));
        }
        int nNat = inteiro(p, k + "nat.n");
        List<String> nat = new ArrayList<>();
        for (int j = 0; j < nNat; j++) nat.add(obrigatorio(p, k + "nat." + j));
        return new LeituraNp(inteiro(p, k + "np"), inteiro(p, k + "ano"), lanc, lerCodigos(p, k + "codigo."),
                lerCodigos(p, k + "recolhedor."), Boolean.parseBoolean(obrigatorio(p, k + "varios")),
                Boolean.parseBoolean(obrigatorio(p, k + "dar")), Boolean.parseBoolean(obrigatorio(p, k + "mista")),
                List.copyOf(regs), List.copyOf(nat), obrigatorio(p, k + "impressao"));
    }
}
