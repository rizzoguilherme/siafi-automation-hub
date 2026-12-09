package br.tesouraria.siafi.impostos.planilha;

import static br.tesouraria.siafi.impostos.planilha.PlanilhaImpostos.ABA_REINF;
import static br.tesouraria.siafi.impostos.planilha.PlanilhaImpostos.CABECALHO_REINF;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import br.tesouraria.siafi.core.telas.ReinfPage.Parte;
import br.tesouraria.siafi.core.texto.Texto;

/**
 * Lê a aba Reinf que a conferência gravou e agrupa os pagamentos por beneficiário (uma inclusão no Reinf por CNPJ).
 * Só leitura. Espelha scripts/reinf_impostos/planilha.py; qualquer coisa estranha vira {@link PlanilhaException}.
 */
public final class PlanilhaReinf {
    public static final List<String> IMPOSTOS = List.of("IR", "CSLL", "COFINS", "PIS");
    static final String CONFIG_PADRAO = "/br/tesouraria/siafi/impostos/impostos.properties";
    private static final String AGREGADA = "AGREGADA";
    private static final Pattern DATA = Pattern.compile("\\d{2}/\\d{2}/\\d{4}");
    private static final Pattern NATUREZA = Pattern.compile("1\\d{4}");
    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private PlanilhaReinf() {}

    /** Um pagamento; {@code imposto} nulo = par "agregada" (padrão). */
    public record Pagamento(int np, String dataFato, String observacao, long baseCentavos, long retencaoCentavos,
                            String imposto) {
        public Pagamento(int np, String dataFato, String observacao, long baseCentavos, long retencaoCentavos) {
            this(np, dataFato, observacao, baseCentavos, retencaoCentavos, null);
        }
    }

    /** Um quadro "Detalhamento dos pagamentos" do Reinf. Cada parte é (campo, base, retenção); campo é AGREGADA ou um imposto. */
    public static final class Detalhamento {
        private final String dataFato;
        private String observacao;
        private final List<Parte> partes = new ArrayList<>();

        Detalhamento(String dataFato, String observacao) {
            this.dataFato = dataFato;
            this.observacao = observacao;
        }

        public String dataFato() { return dataFato; }
        public String observacao() { return observacao; }
        public List<Parte> partes() { return partes; }

        /** Valor bruto = a base de cálculo. Os impostos da mesma NP repetem a MESMA base (não se soma). */
        public long brutoCentavos() { return partes.get(0).baseCentavos(); }
    }

    public record Natureza(String codigo, List<Pagamento> pagamentos) {
        public long baseCentavos() { return pagamentos.stream().mapToLong(Pagamento::baseCentavos).sum(); }

        public long retencaoCentavos() { return pagamentos.stream().mapToLong(Pagamento::retencaoCentavos).sum(); }

        /**
         * Agregada: um quadro por pagamento. Por imposto: os pagamentos da mesma NP e data entram no MESMO quadro,
         * cada um no seu par de campos.
         */
        public List<Detalhamento> detalhamentos() {
            List<Detalhamento> quadros = new ArrayList<>();
            Map<String, Detalhamento> juntos = new HashMap<>();
            for (Pagamento p : pagamentos) {
                if (p.imposto() == null) {
                    Detalhamento q = new Detalhamento(p.dataFato(), p.observacao());
                    q.partes.add(new Parte(AGREGADA, p.baseCentavos(), p.retencaoCentavos()));
                    quadros.add(q);
                    continue;
                }
                String chave = p.np() + "|" + p.dataFato();
                Detalhamento quadro = juntos.get(chave);
                if (quadro == null) {
                    quadro = new Detalhamento(p.dataFato(), p.observacao());
                    juntos.put(chave, quadro);
                    quadros.add(quadro);
                } else if (!List.of(quadro.observacao.split(" / ")).contains(p.observacao())) {
                    quadro.observacao += " / " + p.observacao();
                }
                if (!quadro.partes.isEmpty() && quadro.partes.get(0).baseCentavos() != p.baseCentavos()) {
                    throw new PlanilhaException("NP " + p.np() + ": os impostos da mesma natureza têm bases de cálculo diferentes. "
                            + "O valor bruto não fica claro; confira os Pré-Docs.");
                }
                for (Parte parte : quadro.partes) {
                    if (parte.campo().equals(p.imposto())) {
                        throw new PlanilhaException("NP " + p.np() + ": o imposto " + p.imposto()
                                + " aparece duas vezes na mesma natureza. Não sei somar sozinho.");
                    }
                }
                quadro.partes.add(new Parte(p.imposto(), p.baseCentavos(), p.retencaoCentavos()));
            }
            return quadros;
        }
    }

    public record Beneficiario(String cnpj, List<Natureza> naturezas) {}

    /** Quem tem os impostos em campos separados (Correios): pelo nome do fornecedor (palavra inteira) ou pelo CNPJ. */
    public record Separacao(Set<String> cnpjs, List<String> nomes) {
        public static final Separacao NENHUMA = new Separacao(Set.of(), List.of());

        public boolean vale(String cnpj, String nome) {
            if (cnpjs.contains(cnpj)) return true;
            String texto = Texto.normalizar(nome);
            return nomes.stream().anyMatch(n -> palavraInteira(n).matcher(texto).find());
        }
    }

    /** {@code palavras}: por imposto, as palavras da Observação (já em maiúsculas e sem acento). */
    public record Config(Separacao separacao, Map<String, List<String>> palavras) {}

    // ------------------------------------------------------------------ leitura

    /** Lê a aba Reinf que a conferência gravou. Só leitura; qualquer coisa estranha vira {@link PlanilhaException}. */
    public static List<RegistroReinf> lerAbaReinf(Path caminho) {
        try (InputStream in = Files.newInputStream(caminho); XSSFWorkbook wb = new XSSFWorkbook(in)) {
            Sheet ws = wb.getSheet(ABA_REINF);
            if (ws == null) {
                throw new PlanilhaException("A planilha não tem a aba " + ABA_REINF
                        + ". Rode a conferência antes e use o arquivo '- conferido'.");
            }
            Row cab = ws.getRow(0);
            for (int c = 0; c < CABECALHO_REINF.size(); c++) {
                Object v = cab == null ? null : valor(cab.getCell(c));
                if (!CABECALHO_REINF.get(c).equals(v)) {
                    throw new PlanilhaException("O cabeçalho da aba " + ABA_REINF + " não é o esperado. Não edite as colunas da aba.");
                }
            }
            List<RegistroReinf> registros = new ArrayList<>();
            for (int i = 1; i <= ws.getLastRowNum(); i++) {
                int r = i + 1; // número da linha na planilha (base 1)
                Row row = ws.getRow(i);
                Object[] v = new Object[8];
                boolean vazia = true;
                for (int c = 0; c < 8; c++) {
                    v[c] = row == null ? null : valor(row.getCell(c));
                    if (v[c] != null) vazia = false;
                }
                if (vazia) continue;
                String natureza = texto(v[2]).strip();
                if (!NATUREZA.matcher(natureza).matches()) {
                    throw new PlanilhaException("A natureza de rendimento da linha " + r + " da aba " + ABA_REINF + " é inválida.");
                }
                String cnpj = "";
                if (v[1] instanceof Number || somenteDigitos(texto(v[1])).length() == 14) {
                    cnpj = PlanilhaImpostos.normalizarCnpj(v[1]);
                }
                if (cnpj.length() != 14 || cnpj.chars().allMatch(ch -> ch == '0')) {
                    throw new PlanilhaException("O CNPJ da linha " + r + " da aba " + ABA_REINF + " é inválido.");
                }
                String obs = texto(v[4]);
                if (obs.isBlank()) {
                    throw new PlanilhaException("A observação da linha " + r + " da aba " + ABA_REINF + " está vazia.");
                }
                registros.add(new RegistroReinf(numeroNp(v[0], r), cnpj, natureza, data(v[3], r), obs.strip(),
                        centavos(v[5], r), centavos(v[6], r), texto(v[7]).strip()));
            }
            if (registros.isEmpty()) {
                throw new PlanilhaException("A aba " + ABA_REINF + " não tem nenhuma linha. Nada a declarar.");
            }
            return registros;
        } catch (PlanilhaException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new PlanilhaException("Não consegui abrir a planilha. Feche-a no Excel e confira se é um arquivo .xlsx.", e);
        }
    }

    private static Object valor(Cell c) {
        if (c == null) return null;
        CellType tipo = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        return switch (tipo) {
            case STRING -> c.getStringCellValue();
            case NUMERIC -> DateUtil.isCellDateFormatted(c) ? (Object) c.getLocalDateTimeCellValue().toLocalDate()
                    : (Object) c.getNumericCellValue();
            case BOOLEAN -> c.getBooleanCellValue();
            default -> null;
        };
    }

    private static String texto(Object v) {
        if (v == null) return "";
        if (v instanceof Double d && d == Math.rint(d) && !Double.isInfinite(d)) return String.valueOf(d.longValue());
        return String.valueOf(v);
    }

    private static String somenteDigitos(String s) { return s.replaceAll("\\D", ""); }

    private static int numeroNp(Object v, int linha) {
        try {
            if (v instanceof Number n) return n.intValue();
            return Integer.parseInt(texto(v).strip());
        } catch (NumberFormatException e) {
            throw new PlanilhaException("Não entendi o número da NP da linha " + linha + " da aba " + ABA_REINF + ".", e);
        }
    }

    private static long centavos(Object v, int linha) {
        try {
            BigDecimal bd = v instanceof Number n ? BigDecimal.valueOf(n.doubleValue())
                    : new BigDecimal(texto(v).strip().replace(',', '.'));
            return bd.movePointRight(2).setScale(0, RoundingMode.HALF_EVEN).longValueExact();
        } catch (NumberFormatException | ArithmeticException e) {
            throw new PlanilhaException("Não entendi o valor da linha " + linha + " da aba " + ABA_REINF + ".", e);
        }
    }

    private static String data(Object v, int linha) {
        String texto = v instanceof LocalDate d ? d.format(BR) : texto(v).strip();
        if (!DATA.matcher(texto).matches()) {
            throw new PlanilhaException("A data de emissão da linha " + linha + " da aba " + ABA_REINF + " deve estar como dd/mm/aaaa.");
        }
        return texto;
    }

    // ------------------------------------------------------------------ configuração

    /** (quem separa impostos, palavras por imposto) do impostos.properties embutido. */
    public static Config carregarConfig() {
        try (InputStream in = PlanilhaReinf.class.getResourceAsStream(CONFIG_PADRAO)) {
            if (in == null) throw new PlanilhaException("Não achei o impostos.properties embutido no aplicativo.");
            return carregarConfig(in);
        } catch (IOException e) {
            throw new PlanilhaException("Não consegui ler o impostos.properties.", e);
        }
    }

    public static Config carregarConfig(Path caminho) {
        try (InputStream in = Files.newInputStream(caminho)) {
            return carregarConfig(in);
        } catch (IOException e) {
            throw new PlanilhaException("Não consegui ler o impostos.properties.", e);
        }
    }

    private static Config carregarConfig(InputStream in) throws IOException {
        Properties p = new Properties();
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            p.load(r);
        }
        Set<String> cnpjs = new HashSet<>();
        for (String c : lista(p.getProperty("separar.cnpjs"))) {
            cnpjs.add(somenteDigitos(c));
        }
        if (cnpjs.stream().anyMatch(c -> c.length() != 14)) {
            throw new PlanilhaException("Um CNPJ do impostos.properties não tem 14 números.");
        }
        List<String> nomes = lista(p.getProperty("separar.nomes")).stream().map(Texto::normalizar).toList();
        Map<String, List<String>> palavras = new LinkedHashMap<>();
        for (String imposto : IMPOSTOS) {
            palavras.put(imposto, lista(p.getProperty("palavras." + imposto)).stream().map(Texto::normalizar).toList());
        }
        if (palavras.values().stream().anyMatch(List::isEmpty)) {
            throw new PlanilhaException("O impostos.properties precisa de palavras para IR, CSLL, COFINS e PIS.");
        }
        return new Config(new Separacao(Set.copyOf(cnpjs), nomes), palavras);
    }

    private static List<String> lista(String valor) {
        List<String> itens = new ArrayList<>();
        if (valor != null) {
            for (String s : valor.split(",")) {
                if (!s.isBlank()) itens.add(s.strip());
            }
        }
        return itens;
    }

    // ------------------------------------------------------------------ impostos e agrupamento

    private static Pattern palavraInteira(String termo) {
        return Pattern.compile("(?<![A-Z0-9])" + Pattern.quote(termo) + "(?![A-Z0-9])");
    }

    public static Set<String> impostosCitados(String observacao, Map<String, List<String>> palavras) {
        String texto = Texto.normalizar(observacao);
        Set<String> achados = new TreeSet<>();
        palavras.forEach((imposto, termos) -> {
            if (termos.stream().anyMatch(t -> palavraInteira(t).matcher(texto).find())) achados.add(imposto);
        });
        return achados;
    }

    public static String classificarImposto(int np, String observacao, Map<String, List<String>> palavras) {
        Set<String> achados = impostosCitados(observacao, palavras);
        if (achados.size() != 1) {
            throw new PlanilhaException("NP " + np + ": a observação do Pré-Doc deveria citar exatamente um imposto (IR, CSLL, COFINS ou PIS) "
                    + "e citou " + achados.size() + ". Ajuste as palavras no impostos.properties ou confira a observação.");
        }
        return achados.iterator().next();
    }

    public static List<Beneficiario> agrupar(List<RegistroReinf> registros) {
        return agrupar(registros, Separacao.NENHUMA, null);
    }

    /**
     * Um beneficiário por CNPJ (uma inclusão no Reinf), com uma natureza por código e um pagamento por linha. Quem está
     * em {@code separados} (Correios) tem o imposto de cada linha lido da Observação do Pré-Doc.
     */
    public static List<Beneficiario> agrupar(List<RegistroReinf> registros, Separacao separados,
                                             Map<String, List<String>> palavras) {
        Map<String, Map<String, List<Pagamento>>> porCnpj = new LinkedHashMap<>();
        for (RegistroReinf r : registros) {
            String imposto = palavras != null && separados.vale(r.cnpj(), r.nome())
                    ? classificarImposto(r.np(), r.observacao(), palavras) : null;
            porCnpj.computeIfAbsent(r.cnpj(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(r.natureza(), k -> new ArrayList<>())
                    .add(new Pagamento(r.np(), r.dataEmissao(), r.observacao(), r.baseCentavos(), r.totalCentavos(), imposto));
        }
        List<Beneficiario> beneficiarios = new ArrayList<>();
        porCnpj.forEach((cnpj, nats) -> {
            List<Natureza> naturezas = new ArrayList<>();
            nats.forEach((cod, pags) -> naturezas.add(new Natureza(cod, pags)));
            beneficiarios.add(new Beneficiario(cnpj, naturezas));
        });
        for (Beneficiario b : beneficiarios) {
            for (Natureza n : b.naturezas()) {
                n.detalhamentos(); // valida já (imposto repetido, bases diferentes) antes de abrir qualquer tela
            }
        }
        return beneficiarios;
    }

    /** NPs que NÃO separam impostos mas cuja observação cita um imposto: pode ser um fornecedor que faltou no impostos.properties. */
    public static List<String> avisosDeImpostos(List<RegistroReinf> registros, Separacao separados,
                                                Map<String, List<String>> palavras) {
        Set<Integer> nps = new TreeSet<>();
        for (RegistroReinf r : registros) {
            if (!separados.vale(r.cnpj(), r.nome()) && !impostosCitados(r.observacao(), palavras).isEmpty()) nps.add(r.np());
        }
        return nps.stream().map(n -> "NP " + n).toList();
    }
}
