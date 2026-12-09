package br.tesouraria.siafi.impostos.planilha;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import br.tesouraria.siafi.core.texto.Dinheiro;

/**
 * Leitura, comparação e gravação da planilha de impostos (.xlsx). Espelha
 * scripts/conferencia_impostos/planilha.py. Valores em centavos (long). Colunas: A conta, B documento hábil (NP),
 * C CNPJ, D nome, E valor, F observação, G código DARF (escrito pela ferramenta).
 */
public final class PlanilhaImpostos {
    public static final String MOTIVO_OUTRO_ANO = "NP de outro ano";
    public static final String ABA_REINF = "Reinf";
    public static final List<String> CABECALHO_REINF = List.of(
            "NP", "CNPJ", "Natureza de rendimento", "Data de emissão", "Observação", "Base de cálculo", "Total recolhido", "Nome");

    private static final String[] VERDE = {"C6", "EF", "CE"};
    private static final String[] VERMELHO = {"FF", "C7", "CE"};
    private static final String[] AMARELO = {"FF", "EB", "9C"};
    private static final int COL_CODIGO = 7; // G (1-based)
    private static final int COL_PRIMEIRO_CODIGO = 11; // K
    private static final Pattern NUMERO_NP = Pattern.compile("NP\\s*0*(\\d+)\\s*$");

    private PlanilhaImpostos() {}

    /** Grava a pasta de trabalho no destino; separado para o teste simular arquivo bloqueado. */
    @FunctionalInterface
    interface Escritor {
        void gravar(XSSFWorkbook wb, Path destino) throws IOException;
    }

    // ------------------------------------------------------------------ leitura

    public static String normalizarCnpj(Object valor) {
        String digitos;
        if (valor instanceof Number n) {
            digitos = String.format("%014d", n.longValue());
        } else {
            digitos = String.valueOf(valor == null ? "" : valor).replaceAll("\\D", "");
        }
        return "0".repeat(Math.max(0, 14 - digitos.length())) + digitos;
    }

    /** "160777/2026NP000552" e "NP 552" dão 552. */
    public static int numeroNp(String texto) {
        Matcher m = NUMERO_NP.matcher(texto.strip());
        if (!m.find()) {
            throw new IllegalArgumentException("Não é um número de NP: '" + texto + "'");
        }
        return Integer.parseInt(m.group(1));
    }

    private static Integer npDaPlanilha(Object texto) {
        if (texto == null) {
            return null;
        }
        try {
            return numeroNp(texto.toString());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static long centavos(Object valor, int linha) {
        if (valor == null) {
            return 0;
        }
        if (valor instanceof Number n) {
            return Math.round(Math.rint(n.doubleValue() * 100));
        }
        String texto = valor.toString().strip();
        if (texto.startsWith("=")) {
            throw new PlanilhaException("O valor da linha " + linha + " é uma fórmula. Troque por um número e rode de novo.");
        }
        var reais = Dinheiro.tentar(texto);
        if (reais.isPresent()) {
            return reais.get().movePointRight(2).longValue();
        }
        try {
            return Math.round(Math.rint(new BigDecimal(texto).doubleValue() * 100));
        } catch (NumberFormatException e) {
            throw new PlanilhaException("Não entendi o valor da linha " + linha + ". Use um número, como 1234,56.", e);
        }
    }

    /** Conteúdo da célula como o openpyxl devolve: Double, String (fórmulas viram "=...") ou nulo. */
    private static Object bruto(Cell cel) {
        if (cel == null) {
            return null;
        }
        return switch (cel.getCellType()) {
            case NUMERIC -> cel.getNumericCellValue();
            case STRING -> cel.getStringCellValue();
            case FORMULA -> "=" + cel.getCellFormula();
            case BOOLEAN -> cel.getBooleanCellValue();
            default -> null;
        };
    }

    private static Object bruto(Sheet ws, int linha, int coluna) {
        Row row = ws.getRow(linha - 1);
        return row == null ? null : bruto(row.getCell(coluna - 1));
    }

    private static String semAcentoEPontuacao(String s) {
        String n = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toUpperCase().replaceAll("[^A-Z0-9]", "");
    }

    private static void conferirCabecalho(Sheet ws) {
        Object[][] obrigatorias = {{1, "CONTA", "CONTA"}, {2, "DOC. HÁBIL", "DOCHABIL"}, {3, "CNPJ", "CNPJ"}, {5, "VALOR", "VALOR"}};
        for (Object[] o : obrigatorias) {
            int coluna = (Integer) o[0];
            Object atual = bruto(ws, 1, coluna);
            if (!semAcentoEPontuacao(atual == null ? "" : atual.toString()).equals(o[2])) {
                String letra = CellReference.convertNumToColString(coluna - 1);
                throw new PlanilhaException("A planilha não tem a coluna " + o[1] + " (coluna " + letra
                        + "). Confira o cabeçalho da linha 1.");
            }
        }
    }

    private static XSSFWorkbook abrir(Path caminho) {
        try (InputStream in = Files.newInputStream(caminho)) {
            return new XSSFWorkbook(in);
        } catch (Exception e) {
            throw new PlanilhaException("Não consegui abrir a planilha. Se ela estiver aberta no Excel, feche e tente de novo.", e);
        }
    }

    private static Sheet abaAtiva(XSSFWorkbook wb) {
        return wb.getSheetAt(Math.max(0, wb.getActiveSheetIndex()));
    }

    public static List<LinhaImposto> ler(Path caminho) {
        try (XSSFWorkbook wb = abrir(caminho)) {
            Sheet ws = abaAtiva(wb);
            conferirCabecalho(ws);
            List<LinhaImposto> linhas = new ArrayList<>();
            for (int r = 2; r <= maxRow(ws); r++) {
                Object doc = bruto(ws, r, 2);
                Object valor = bruto(ws, r, 5);
                if (doc == null && valor == null) {
                    continue;
                }
                Object conta = bruto(ws, r, 1);
                Object obs = bruto(ws, r, 6);
                Integer contaInt;
                try {
                    contaInt = conta == null ? null
                            : conta instanceof Number n ? Integer.valueOf((int) n.doubleValue()) : Integer.valueOf(conta.toString().strip());
                } catch (NumberFormatException e) {
                    throw new PlanilhaException("Não entendi a conta da linha " + r + ". Use um número, como 400.", e);
                }
                Object nome = bruto(ws, r, 4);
                linhas.add(new LinhaImposto(r, contaInt, npDaPlanilha(doc), normalizarCnpj(bruto(ws, r, 3)), centavos(valor, r),
                        obs == null ? null : obs.toString(), nome == null ? "" : nome.toString().strip()));
            }
            return linhas;
        } catch (IOException e) {
            throw new PlanilhaException("Não consegui abrir a planilha. Se ela estiver aberta no Excel, feche e tente de novo.", e);
        }
    }

    // --------------------------------------------------------------- comparação

    /** Linhas de NP da planilha cuja NP o GERCOMP não trouxe. */
    public static List<LinhaImposto> linhasSemLancamento(List<Lancamento> lancamentos, List<LinhaImposto> linhas) {
        Set<Integer> nps = new java.util.HashSet<>();
        lancamentos.forEach(l -> nps.add(l.np()));
        return linhas.stream().filter(l -> l.np() != null && !nps.contains(l.np())).toList();
    }

    public static Comparacao comparar(List<Lancamento> lancamentos, List<LinhaImposto> linhas) {
        return comparar(lancamentos, linhas, null, Set.of());
    }

    /**
     * @param anosPlanilha  anos aceitos para as NPs (nulo = não confere o ano)
     * @param npsSemCnpj    NPs com vários recolhedores: só a soma é conferida
     */
    public static Comparacao comparar(List<Lancamento> lancamentos, List<LinhaImposto> linhas,
                                      Set<Integer> anosPlanilha, Set<Integer> npsSemCnpj) {
        Map<Integer, List<LinhaImposto>> porNp = new HashMap<>();
        for (LinhaImposto l : linhas) {
            if (l.np() != null) {
                porNp.computeIfAbsent(l.np(), k -> new ArrayList<>()).add(l);
            }
        }
        List<Resultado> resultados = new ArrayList<>();
        for (Lancamento lan : lancamentos) {
            List<LinhaImposto> achadas = porNp.getOrDefault(lan.np(), List.of());
            List<Integer> numeros = achadas.stream().map(LinhaImposto::linha).toList();
            if (anosPlanilha != null && !anosPlanilha.contains(lan.ano())) {
                resultados.add(new Resultado(lan, List.of(), false, MOTIVO_OUTRO_ANO + " (" + lan.ano() + ")"));
            } else if (achadas.isEmpty()) {
                resultados.add(new Resultado(lan, List.of(), false, "NP ausente na planilha"));
            } else if (!npsSemCnpj.contains(lan.np())
                    && !achadas.stream().map(LinhaImposto::cnpj).collect(java.util.stream.Collectors.toSet()).equals(Set.of(lan.cnpj()))) {
                resultados.add(new Resultado(lan, numeros, false, "CNPJ diferente"));
            } else if (achadas.stream().mapToLong(LinhaImposto::valorCentavos).sum() != lan.valorCentavos()) {
                resultados.add(new Resultado(lan, numeros, false, "valor diferente"));
            } else {
                resultados.add(new Resultado(lan, numeros, true, null));
            }
        }
        return new Comparacao(resultados, linhas.stream().filter(l -> l.np() == null).toList());
    }

    // ------------------------------------------------------------------ gravação

    /** {@code <nome> - conferido.xlsx}, ou {@code ... (2).xlsx}, {@code (3)} se já existir. */
    public static Path caminhoSaida(Path original) {
        String nome = original.getFileName().toString();
        int ponto = nome.lastIndexOf('.');
        String stem = ponto > 0 ? nome.substring(0, ponto) : nome;
        String base = stem + " - conferido";
        Path candidato = original.resolveSibling(base + ".xlsx");
        int n = 2;
        while (Files.exists(candidato)) {
            candidato = original.resolveSibling(base + " (" + n + ").xlsx");
            n++;
        }
        return candidato;
    }

    public static Path gravarConferido(Path original, List<Resultado> resultados, List<CodigoNP> codigos) {
        return gravarConferido(original, resultados, codigos, List.of(), List.of(), List.of());
    }

    public static Path gravarConferido(Path original, List<Resultado> resultados, List<CodigoNP> codigos,
                                       List<LinhaImposto> semSiafi, List<CodigoNP> recolhedores, List<RegistroReinf> reinf) {
        return gravarConferido(original, resultados, codigos, semSiafi, recolhedores, reinf, PlanilhaImpostos::escrever);
    }

    static Path gravarConferido(Path original, List<Resultado> resultados, List<CodigoNP> codigos,
                                List<LinhaImposto> semSiafi, List<CodigoNP> recolhedores, List<RegistroReinf> reinf,
                                Escritor escritor) {
        semSiafi = semSiafi == null ? List.of() : semSiafi;
        recolhedores = recolhedores == null ? List.of() : recolhedores;
        try (XSSFWorkbook wb = abrir(original)) {
            Sheet ws = abaAtiva(wb);
            new Gravacao(wb, ws).aplicar(resultados, codigos, semSiafi, recolhedores, reinf);
            Path saida = caminhoSaida(original);
            try {
                escritor.gravar(wb, saida);
            } catch (IOException e) {
                try {
                    Files.deleteIfExists(saida);
                } catch (IOException ignorado) {
                    // sem arquivo parcial ou não: o aviso ao usuário é o mesmo
                }
                throw new PlanilhaException("Não consegui gravar: feche a planilha no Excel e tente de novo", e);
            }
            return saida;
        } catch (IOException e) {
            throw new PlanilhaException("Não consegui gravar: feche a planilha no Excel e tente de novo", e);
        }
    }

    private static void escrever(XSSFWorkbook wb, Path destino) throws IOException {
        wb.setForceFormulaRecalculation(true);
        try (OutputStream out = Files.newOutputStream(destino)) {
            wb.write(out);
        }
    }

    /** Linhas existentes na aba (1-based), como o max_row do openpyxl. */
    private static int maxRow(Sheet ws) {
        return ws.getLastRowNum() + 1;
    }

    /** Estado de uma gravação: pasta de trabalho, aba e cache de estilos pintados. */
    private static final class Gravacao {
        private final XSSFWorkbook wb;
        private final Sheet ws;
        private final Map<String, XSSFCellStyle> estilos = new HashMap<>();

        Gravacao(XSSFWorkbook wb, Sheet ws) {
            this.wb = wb;
            this.ws = ws;
        }

        void aplicar(List<Resultado> resultados, List<CodigoNP> codigos, List<LinhaImposto> semSiafi,
                     List<CodigoNP> recolhedores, List<RegistroReinf> reinf) {
            Cell cabecalho = cel(1, COL_CODIGO);
            cabecalho.setCellValue("CÓDIGO DARF");
            cabecalho.setCellStyle(cel(1, 6).getCellStyle());
            for (Resultado r : resultados) {
                for (int l : r.linhas()) {
                    pintar(l, r.confere() ? VERDE : VERMELHO);
                    if (!r.confere() && r.motivo() != null) {
                        anotar(l, r.motivo());
                    }
                }
            }
            for (LinhaImposto linha : semSiafi) {
                pintar(linha.linha(), AMARELO);
                anotar(linha.linha(), "NP não encontrada no GERCOMP");
            }
            gravarCodigos(resultados, codigos);
            gravarRecolhedores(resultados, recolhedores);
            List<CodigoNP> todos = new ArrayList<>(codigos);
            todos.addAll(recolhedores);
            gravarFormulas(todos);
            if (reinf != null && !reinf.isEmpty()) {
                gravarAbaReinf(reinf);
            }
        }

        // --- células

        Cell cel(int linha, int coluna) {
            Row row = ws.getRow(linha - 1);
            if (row == null) {
                row = ws.createRow(linha - 1);
            }
            Cell c = row.getCell(coluna - 1);
            return c == null ? row.createCell(coluna - 1) : c;
        }

        Object valor(int linha, int coluna) {
            return bruto(ws, linha, coluna);
        }

        long centavosDaLinha(int linha) {
            Object v = valor(linha, 5);
            if (v == null) {
                return 0;
            }
            return v instanceof Number n ? Math.round(Math.rint(n.doubleValue() * 100)) : centavos(v, linha);
        }

        void pintar(int linha, String[] cor) {
            for (int col = 1; col <= COL_CODIGO; col++) {
                Cell c = cel(linha, col);
                XSSFCellStyle original = (XSSFCellStyle) c.getCellStyle();
                String chave = original.getIndex() + String.join("", cor);
                c.setCellStyle(estilos.computeIfAbsent(chave, k -> {
                    XSSFCellStyle novo = wb.createCellStyle();
                    novo.cloneStyleFrom(original);
                    byte[] rgb = {(byte) Integer.parseInt(cor[0], 16), (byte) Integer.parseInt(cor[1], 16), (byte) Integer.parseInt(cor[2], 16)};
                    novo.setFillForegroundColor(new XSSFColor(rgb, null));
                    novo.setFillPattern(FillPatternType.SOLID_FOREGROUND);
                    return novo;
                }));
            }
        }

        void anotar(int linha, String texto) {
            Cell c = cel(linha, 6);
            Object atual = bruto(c);
            boolean tem = atual != null && !atual.toString().isEmpty();
            c.setCellValue(tem ? atual + " | " + texto : texto);
        }

        void copiarEstilo(int deLinha, int paraLinha) {
            for (int col = 1; col <= COL_CODIGO; col++) {
                cel(paraLinha, col).setCellStyle(cel(deLinha, col).getCellStyle());
            }
        }

        // --- códigos

        void codigoUnico(List<Integer> linhas, CodigoNP c, boolean confere) {
            if (linhas.size() == 1) {
                cel(linhas.get(0), COL_CODIGO).setCellValue(Integer.parseInt(c.codigo()));
                return;
            }
            if (!confere) {
                return; // NP que diverge: não atribui código a linhas que não sei separar
            }
            Map<Integer, Long> valores = new LinkedHashMap<>();
            linhas.forEach(l -> valores.put(l, centavosDaLinha(l)));
            List<Integer> alvo;
            if (valores.values().stream().mapToLong(Long::longValue).sum() == c.valorCentavos()) {
                alvo = linhas;
            } else {
                alvo = linhas.stream().filter(l -> valores.get(l) == c.valorCentavos()).toList();
                if (alvo.size() != 1) {
                    for (int l : linhas) {
                        pintar(l, VERMELHO);
                        anotar(l, "código " + c.codigo() + " não casou com o valor de nenhuma linha");
                    }
                    return;
                }
            }
            alvo.forEach(l -> cel(l, COL_CODIGO).setCellValue(Integer.parseInt(c.codigo())));
        }

        void gravarCodigos(List<Resultado> resultados, List<CodigoNP> codigos) {
            Map<Integer, List<Integer>> linhasDaNp = new LinkedHashMap<>();
            Map<Integer, Boolean> verde = new HashMap<>();
            for (Resultado r : resultados) {
                linhasDaNp.computeIfAbsent(r.lancamento().np(), k -> new ArrayList<>()).addAll(r.linhas());
                verde.put(r.lancamento().np(), r.confere());
            }
            Map<Integer, List<CodigoNP>> porNp = new LinkedHashMap<>();
            codigos.forEach(c -> porNp.computeIfAbsent(c.np(), k -> new ArrayList<>()).add(c));
            for (var entrada : porNp.entrySet()) {
                int np = entrada.getKey();
                List<CodigoNP> cods = entrada.getValue();
                List<Integer> linhas = linhasDaNp.getOrDefault(np, List.of());
                if (linhas.isEmpty()) {
                    continue;
                }
                boolean confere = verde.get(np);
                if (cods.size() == 1) {
                    codigoUnico(linhas, cods.get(0), confere);
                    continue;
                }
                List<CodigoNP> restantes = new ArrayList<>(cods);
                List<Integer> semPar = new ArrayList<>();
                for (int l : linhas) {
                    long valor = centavosDaLinha(l);
                    CodigoNP par = restantes.stream().filter(c -> c.valorCentavos() == valor).findFirst().orElse(null);
                    if (par != null) {
                        cel(l, COL_CODIGO).setCellValue(Integer.parseInt(par.codigo()));
                        restantes.remove(par);
                    } else {
                        semPar.add(l);
                    }
                }
                if (!confere) {
                    continue; // NP que diverge: não mexe nos valores da planilha, só anota
                }
                for (int l : semPar) {
                    if (restantes.isEmpty()) {
                        break;
                    }
                    CodigoNP c = restantes.remove(0);
                    cel(l, 5).setCellValue(c.valorCentavos() / 100.0);
                    cel(l, COL_CODIGO).setCellValue(Integer.parseInt(c.codigo()));
                    anotar(l, "dividida por código DARF");
                }
                for (CodigoNP c : restantes) {
                    int nova = maxRow(ws) + 1;
                    int modelo = linhas.get(0);
                    copiarEstilo(modelo, nova);
                    for (int col = 1; col <= 4; col++) {
                        copiarValor(modelo, nova, col);
                    }
                    cel(nova, 5).setCellValue(c.valorCentavos() / 100.0);
                    cel(nova, 6).setCellValue("linha criada pelo script (divisão por código DARF)");
                    cel(nova, COL_CODIGO).setCellValue(Integer.parseInt(c.codigo()));
                    pintar(nova, confere ? VERDE : VERMELHO);
                }
            }
        }

        void copiarValor(int deLinha, int paraLinha, int coluna) {
            Object v = valor(deLinha, coluna);
            Cell destino = cel(paraLinha, coluna);
            if (v instanceof Number n) {
                destino.setCellValue(n.doubleValue());
            } else if (v != null) {
                destino.setCellValue(v.toString());
            }
        }

        void gravarRecolhedores(List<Resultado> resultados, List<CodigoNP> recolhedores) {
            Map<Integer, List<CodigoNP>> porNp = new LinkedHashMap<>();
            recolhedores.forEach(c -> porNp.computeIfAbsent(c.np(), k -> new ArrayList<>()).add(c));
            for (Resultado r : resultados) {
                List<CodigoNP> cods = porNp.get(r.lancamento().np());
                if (cods == null || cods.isEmpty() || !r.confere() || r.linhas().isEmpty()) {
                    continue;
                }
                int modelo = r.linhas().get(0);
                for (CodigoNP c : cods) {
                    int nova = maxRow(ws) + 1;
                    copiarEstilo(modelo, nova);
                    copiarValor(modelo, nova, 1);
                    copiarValor(modelo, nova, 2);
                    cel(nova, 3).setCellValue(Long.parseLong(c.cnpj()));
                    copiarValor(modelo, nova, 4);
                    cel(nova, 5).setCellValue(c.valorCentavos() / 100.0);
                    cel(nova, 6).setCellValue("linha criada pelo script (recolhedor)");
                    cel(nova, COL_CODIGO).setCellValue(Integer.parseInt(c.codigo()));
                    pintar(nova, VERDE);
                }
                for (int l : r.linhas()) {
                    cel(l, 1).setBlank();
                    anotar(l, "conta movida para as linhas dos recolhedores");
                }
            }
        }

        // --- fórmulas

        void gravarFormulas(List<CodigoNP> codigos) {
            Map<Integer, Integer> colunas = new LinkedHashMap<>();
            int col = COL_PRIMEIRO_CODIGO;
            while (valor(1, col) instanceof Number n) {
                colunas.put((int) n.doubleValue(), col);
                col++;
            }
            for (CodigoNP c : codigos) {
                int codigo = Integer.parseInt(c.codigo());
                if (!colunas.containsKey(codigo)) {
                    cel(1, col).setCellValue(codigo);
                    cel(1, col).setCellStyle(cel(1, col - 1).getCellStyle());
                    colunas.put(codigo, col);
                    col++;
                }
            }
            int linha = 2;
            while (valor(linha, 9) instanceof Number) {
                for (int coluna : colunas.values()) {
                    String letra = CellReference.convertNumToColString(coluna - 1);
                    cel(linha, coluna).setCellFormula("SUMIFS(E:E,A:A,$I" + linha + ",G:G," + letra + "$1)");
                }
                linha++;
            }
            if ("TOTAL".equals(valor(linha, 9))) {
                for (int coluna : colunas.values()) {
                    String letra = CellReference.convertNumToColString(coluna - 1);
                    cel(linha, coluna).setCellFormula("SUM(" + letra + "2:" + letra + (linha - 1) + ")");
                }
            }
        }

        // --- aba Reinf

        void gravarAbaReinf(List<RegistroReinf> registros) {
            if (wb.getSheet(ABA_REINF) != null) {
                throw new PlanilhaException("A planilha já tem uma aba chamada " + ABA_REINF
                        + ". Renomeie ou apague essa aba e rode de novo.");
            }
            Sheet aba = wb.createSheet(ABA_REINF);
            XSSFCellStyle texto = wb.createCellStyle();
            texto.setDataFormat(wb.createDataFormat().getFormat("@"));
            XSSFCellStyle moeda = wb.createCellStyle();
            moeda.setDataFormat(wb.createDataFormat().getFormat("#,##0.00"));
            Row cab = aba.createRow(0);
            for (int i = 0; i < CABECALHO_REINF.size(); i++) {
                cab.createCell(i).setCellValue(CABECALHO_REINF.get(i));
            }
            int linha = 1;
            for (RegistroReinf r : registros) {
                Row row = aba.createRow(linha++);
                row.createCell(0).setCellValue(r.np());
                row.createCell(1).setCellValue(r.cnpj());
                row.createCell(2).setCellValue(r.natureza());
                row.createCell(3).setCellValue(r.dataEmissao());
                row.createCell(4).setCellValue(r.observacao());
                row.createCell(5).setCellValue(r.baseCentavos() / 100.0);
                row.createCell(6).setCellValue(r.totalCentavos() / 100.0);
                row.createCell(7).setCellValue(r.nome() == null ? "" : r.nome());
                for (int col : new int[] {1, 2, 3}) {
                    row.getCell(col).setCellStyle(texto);
                }
                for (int col : new int[] {5, 6}) {
                    row.getCell(col).setCellStyle(moeda);
                }
            }
            int[] larguras = {10, 18, 14, 14, 60, 16, 16, 40};
            for (int i = 0; i < larguras.length; i++) {
                aba.setColumnWidth(i, larguras[i] * 256);
            }
        }
    }
}
