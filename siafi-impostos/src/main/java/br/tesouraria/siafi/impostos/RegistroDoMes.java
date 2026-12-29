package br.tesouraria.siafi.impostos;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Properties;
import java.util.TreeMap;
import br.tesouraria.siafi.impostos.planilha.RegistroReinf;

/**
 * O que a ferramenta já declarou no EFD-Reinf e já preencheu no SIAFI num mês (um CNPJ, um período), por número do
 * pagamento. Serve para o mês com mais de uma DARF: o segundo pagamento costuma vir dias depois, com o programa já
 * fechado, por isso fica num arquivo pequeno por máquina.
 *
 * <p>O arquivo não traz CNPJ, valor nem número de documento: só o número do pagamento e resumos SHA-256. Falha de
 * leitura ou gravação nunca atrapalha o fluxo: vira {@link #aviso()}. Arquivo ilegível não é sobrescrito. Não é
 * sincronizado: quem usa é o {@code EstadoImpostos}, sob o bloqueio dele.
 */
public final class RegistroDoMes {
    static final String SEM_LEITURA = "Não consegui ler o registro dos pagamentos deste mês. Confira você mesmo o que já foi "
            + "declarado e pago; o que for feito agora vale só até fechar o programa.";
    static final String SEM_GRAVACAO = "Não consegui guardar o registro dos pagamentos deste mês: ele vale só até fechar o "
            + "programa.";
    private static final String GUIA = "guia.";
    private static final String NP = "np.";
    private static final String BENEFICIARIO = "beneficiario.";

    private final Path arquivo;
    private int numero = 1;
    /** Chave (com o prefixo) e o número do pagamento em que apareceu pela primeira vez. */
    private final Map<String, Integer> itens = new TreeMap<>();
    private String aviso = "";

    private RegistroDoMes(Path arquivo) { this.arquivo = arquivo; }

    /** Sem arquivo: vale só enquanto o programa está aberto. */
    public static RegistroDoMes emMemoria() { return new RegistroDoMes(null); }

    /** O registro da unidade no período. Sem pasta, CNPJ ou período: só em memória. Nunca lança. */
    public static RegistroDoMes abrir(Path pasta, Unidade unidade, DadosUnidade dados) {
        if (pasta == null || !dados.prontoParaReinf()) return emMemoria();
        Path arquivo = pasta.resolve("impostos-" + (unidade == Unidade.MATRIZ ? "matriz" : "secundaria") + "-"
                + dados.periodo().substring(3) + "-" + dados.periodo().substring(0, 2) + "-"
                + resumo(dados.cnpj()).substring(0, 12) + ".properties");
        RegistroDoMes registro = new RegistroDoMes(arquivo);
        if (!Files.exists(arquivo)) return registro;
        try {
            registro.ler();
            return registro;
        } catch (IOException | RuntimeException e) {
            RegistroDoMes vazio = emMemoria(); // não grava por cima do arquivo que não deu para ler
            vazio.aviso = SEM_LEITURA;
            return vazio;
        }
    }

    /** Número do pagamento em curso no mês (1 no primeiro). */
    public int numero() { return numero; }

    /** Falha de leitura ou gravação, para mostrar na tela; vazio se está tudo certo. */
    public String aviso() { return aviso; }

    /** Até onde a ferramenta registrou o pagamento em curso. */
    public enum Andamento { NADA, REINF, DARF }

    /** DARF: a guia já foi preenchida no SIAFI. REINF: há beneficiário declarado, mas nenhuma guia. */
    public Andamento andamentoDoAtual() {
        if (contar(GUIA, numero) > 0) return Andamento.DARF;
        return temAlgoNoAtual() ? Andamento.REINF : Andamento.NADA;
    }

    /** Já há algo registrado no pagamento em curso. */
    public boolean temAlgoNoAtual() { return itens.containsValue(numero); }

    /** Há algum pagamento anterior a este com beneficiário declarado pela ferramenta. */
    public boolean temDeclaradoAntes() {
        return itens.entrySet().stream().anyMatch(e -> e.getKey().startsWith(BENEFICIARIO) && e.getValue() < numero);
    }

    public void novoPagamento() {
        numero++;
        gravar();
    }

    /** Desfaz um {@link #novoPagamento} aberto por engano. Só vale sem nada registrado no pagamento em curso. */
    public void voltarAoAnterior() {
        if (numero == 1 || temAlgoNoAtual()) throw new IllegalStateException("não há pagamento vazio para desfazer");
        numero--;
        gravar();
    }

    /** Em qual pagamento esta guia (número do documento) já foi preenchida no SIAFI; vazio se em nenhum. */
    public OptionalInt pagamentoDaGuia(String docN) { return em(GUIA + resumo(docN)); }

    public void guiaPreenchida(String docN) {
        itens.putIfAbsent(GUIA + resumo(docN), numero);
        gravar();
    }

    /** Em qual pagamento esta linha da aba Reinf já foi declarada (qualquer campo diferente é outra linha). */
    public OptionalInt pagamentoDaLinha(RegistroReinf linha) { return em(chave(linha)); }

    /** Em qual pagamento este beneficiário foi declarado pela primeira vez no mês. */
    public OptionalInt pagamentoDoBeneficiario(String cnpj) { return em(BENEFICIARIO + resumo(cnpj)); }

    /** Linhas já enviadas pelo usuário no Reinf. */
    public void declaradas(List<RegistroReinf> linhas) {
        for (RegistroReinf linha : linhas) {
            itens.putIfAbsent(chave(linha), numero);
            itens.putIfAbsent(BENEFICIARIO + resumo(linha.cnpj()), numero);
        }
        gravar();
    }

    /** Uma linha por pagamento anterior, sem CNPJ nem valor. */
    public List<String> resumoDosAnteriores() {
        List<String> linhas = new ArrayList<>();
        for (int n = 1; n < numero; n++) {
            long declarados = contar(BENEFICIARIO, n);
            long guias = contar(GUIA, n);
            List<String> partes = new ArrayList<>();
            if (declarados > 0) {
                partes.add(declarados + (declarados == 1 ? " beneficiário declarado" : " beneficiários declarados") + " no Reinf");
            }
            if (guias > 0) partes.add(guias == 1 ? "DARF preenchida no SIAFI" : guias + " DARF preenchidas no SIAFI");
            linhas.add(n + "º pagamento: " + (partes.isEmpty() ? "nada registrado por esta ferramenta"
                    : String.join(", ", partes)) + ".");
        }
        return linhas;
    }

    // ---- internos ----

    private long contar(String prefixo, int pagamento) {
        return itens.entrySet().stream().filter(e -> e.getKey().startsWith(prefixo) && e.getValue() == pagamento).count();
    }

    private OptionalInt em(String chave) {
        Integer n = itens.get(chave);
        return n == null ? OptionalInt.empty() : OptionalInt.of(n);
    }

    private static String chave(RegistroReinf r) {
        return NP + resumo(r.np() + "|" + r.cnpj() + "|" + r.natureza() + "|" + r.dataEmissao() + "|" + r.baseCentavos()
                + "|" + r.totalCentavos());
    }

    private static String resumo(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // todo Java tem SHA-256
        }
    }

    private void ler() throws IOException {
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(arquivo, StandardCharsets.UTF_8)) {
            p.load(r);
        }
        int lido = Integer.parseInt(p.getProperty("pagamento", ""));
        if (lido < 1) throw new IllegalArgumentException("pagamento inválido");
        for (String k : p.stringPropertyNames()) {
            if (k.equals("pagamento")) continue;
            int n = Integer.parseInt(p.getProperty(k));
            if (n < 1 || n > lido) throw new IllegalArgumentException("item inválido");
            itens.put(k, n);
        }
        numero = lido;
    }

    private void gravar() {
        if (arquivo == null) return;
        Properties p = new Properties();
        p.setProperty("pagamento", String.valueOf(numero));
        itens.forEach((k, n) -> p.setProperty(k, String.valueOf(n)));
        Path tmp = arquivo.resolveSibling(arquivo.getFileName() + ".tmp");
        try {
            Files.createDirectories(arquivo.toAbsolutePath().getParent());
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                p.store(w, null);
            }
            Files.move(tmp, arquivo, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            aviso = "";
        } catch (IOException | RuntimeException e) {
            aviso = SEM_GRAVACAO;
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignorado) {
                // nada a fazer
            }
        }
    }
}
