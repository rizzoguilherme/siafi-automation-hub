package br.tesouraria.siafi.dh.fluxo;

import br.tesouraria.siafi.dh.LinhaPco;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.deducao.DadosDeducao;
import br.tesouraria.siafi.core.texto.Dinheiro;
import br.tesouraria.siafi.core.texto.Mascaras;
import br.tesouraria.siafi.core.texto.NumeroNE;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * O que o usuário digita (na janela ou no terminal). Valida o que dá para validar sem abrir o SIAFI.
 * {@code deducao} é nulo para Optante e preenchido só quando a caixa Não Optante está marcada.
 */
public record EntradaDh(String ne, String dhOrigem, String cnpj, String apelido, String subelemento,
                        LocalDate vencimento, LocalDate ateste, List<NotaFiscal> nfs, String ugDaNota,
                        DadosDeducao deducao, List<LinhaDivisao> divisao) {
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /**
     * Uma linha da divisão do valor entre subelementos e NEs, como o usuário informa. {@code ne} vazia vale a NE do pedido.
     */
    public record LinhaDivisao(String ne, String subelemento, BigDecimal valor) {
        public LinhaDivisao {
            ne = ne == null ? "" : ne.strip();
            subelemento = subelemento == null ? "" : subelemento.strip();
        }
    }

    public EntradaDh {
        divisao = divisao == null ? List.of() : List.copyOf(divisao);
        nfs = nfs == null ? List.of() : List.copyOf(nfs);
        ugDaNota = ugDaNota == null ? "" : ugDaNota.strip();
    }

    /** Sem divisão do valor (uma NE, um subelemento). */
    public EntradaDh(String ne, String dhOrigem, String cnpj, String apelido, String subelemento,
                     LocalDate vencimento, LocalDate ateste, List<NotaFiscal> nfs, String ugDaNota,
                     DadosDeducao deducao) {
        this(ne, dhOrigem, cnpj, apelido, subelemento, vencimento, ateste, nfs, ugDaNota, deducao, List.of());
    }

    /** Sem dedução (Optante), com "UG da nota" informada. */
    public EntradaDh(String ne, String dhOrigem, String cnpj, String apelido, String subelemento,
                     LocalDate vencimento, LocalDate ateste, List<NotaFiscal> nfs, String ugDaNota) {
        this(ne, dhOrigem, cnpj, apelido, subelemento, vencimento, ateste, nfs, ugDaNota, null);
    }

    /** Sem "UG da nota": o SIAFI fica na UG em que está (o comportamento de antes da troca de UG). */
    public EntradaDh(String ne, String dhOrigem, String cnpj, String apelido, String subelemento,
                     LocalDate vencimento, LocalDate ateste, List<NotaFiscal> nfs) {
        this(ne, dhOrigem, cnpj, apelido, subelemento, vencimento, ateste, nfs, "");
    }

    /** DH de origem vazia ou "-": a origem é buscada pelo CNPJ. */
    public boolean porCnpj() {
        return dhOrigem == null || dhOrigem.isBlank() || "-".equals(dhOrigem.strip());
    }

    /** Subelemento vazio: vale o da NE no CONNE, sem conferência. */
    public boolean subelementoVazio() {
        return subelemento == null || subelemento.isBlank();
    }

    public Optional<NumeroNE> numeroNe() {
        return NumeroNE.interpretar(ne == null ? "" : ne.strip(), Year.now().getValue());
    }

    /** Vazio se a entrada está correta; senão a mensagem para o usuário. Nada é aberto no SIAFI. */
    public Optional<String> validar() {
        Optional<NumeroNE> numero = numeroNe();
        if (numero.isEmpty()) {
            return Optional.of("\"" + ne + "\" não parece um número de NE (use 333, NE333 ou " + Year.now().getValue() + "NE000333).");
        }
        if (!ugDaNota.isEmpty() && !ugDaNota.matches("\\d{6}")) {
            return Optional.of("a UG da nota deve ter 6 números (ou ficar vazia para usar a UG atual do SIAFI).");
        }
        if (!subelementoVazio() && !subelemento.strip().matches("\\d{1,4}")) {
            return Optional.of("o subelemento deve ser só dígitos (ex.: 17) ou ficar vazio para ler da NE.");
        }
        try {
            new PedidoDh(numero.get(), porCnpj() ? "0" : dhOrigem.strip(), cnpj, apelido, "-",
                    subelementoVazio() ? "" : subelemento.strip(),
                    nfs, vencimento, ateste, deducao, linhasPco(numero.get()));
        } catch (IllegalArgumentException e) {
            return Optional.of(e.getMessage());
        }
        return Optional.empty();
    }

    /**
     * As linhas da divisão como {@link LinhaPco} (NE vazia = a do pedido). Vazio sem divisão. Lança
     * IllegalArgumentException com a mensagem para o usuário.
     */
    public List<LinhaPco> linhasPco(NumeroNE neDoPedido) {
        List<LinhaPco> linhas = new ArrayList<>();
        for (LinhaDivisao l : divisao) {
            NumeroNE neDaLinha = l.ne().isEmpty() ? neDoPedido
                    : NumeroNE.interpretar(l.ne(), Year.now().getValue()).orElseThrow(() -> new IllegalArgumentException(
                            "\"" + l.ne() + "\" não parece um número de NE na divisão do valor."));
            linhas.add(new LinhaPco(neDaLinha, l.subelemento(), l.valor()));
        }
        return linhas;
    }

    /** Devolve esta entrada se estiver correta; senão lança IllegalArgumentException com a mensagem para o usuário. */
    public EntradaDh exigirValida() {
        Optional<String> invalida = validar();
        if (invalida.isPresent()) {
            throw new IllegalArgumentException(invalida.get());
        }
        return this;
    }

    /**
     * Monta a entrada a partir dos textos dos campos. Cada NF é {número, emissão dd/MM/aaaa, valor como 3.075,40}.
     * Linhas de NF totalmente vazias são ignoradas. Lança IllegalArgumentException com mensagem para o usuário.
     */
    public static EntradaDh deTextos(String ne, String dhOrigem, String cnpj, String apelido, String subelemento,
                                     String vencimento, String ateste, List<String[]> nfs) {
        return deTextos(ne, dhOrigem, cnpj, apelido, subelemento, vencimento, ateste, nfs, "");
    }

    public static EntradaDh deTextos(String ne, String dhOrigem, String cnpj, String apelido, String subelemento,
                                     String vencimento, String ateste, List<String[]> nfs, String ugDaNota) {
        return deTextos(ne, dhOrigem, cnpj, apelido, subelemento, vencimento, ateste, nfs, ugDaNota, "", "", "");
    }

    /**
     * Como a forma de 9 argumentos, com os três campos do Não Optante (percentual, código e natureza).
     * Os três vazios = Optante ({@code deducao} nulo). Código ou Natureza sem o Percentual lança IllegalArgumentException.
     */
    public static EntradaDh deTextos(String ne, String dhOrigem, String cnpj, String apelido, String subelemento,
                                     String vencimento, String ateste, List<String[]> nfs, String ugDaNota,
                                     String percentual, String codigo, String natureza) {
        return deTextos(ne, dhOrigem, cnpj, apelido, subelemento, vencimento, ateste, nfs, ugDaNota, percentual, codigo,
                natureza, "", "");
    }

    /** Como a de 12 argumentos, com o vencimento e o pagamento da dedução (dd/MM/aaaa; vazios = padrão do dia 20). */
    public static EntradaDh deTextos(String ne, String dhOrigem, String cnpj, String apelido, String subelemento,
                                     String vencimento, String ateste, List<String[]> nfs, String ugDaNota,
                                     String percentual, String codigo, String natureza,
                                     String vencimentoDeducao, String pagamentoDeducao) {
        return deTextos(ne, dhOrigem, cnpj, apelido, subelemento, vencimento, ateste, nfs, ugDaNota, percentual, codigo,
                natureza, vencimentoDeducao, pagamentoDeducao, List.of());
    }

    /**
     * Como a anterior, com a divisão do valor: cada linha é {ne (vazia = a do pedido), subelemento, valor como 3.075,40}.
     * Linhas totalmente vazias são ignoradas; sem nenhuma linha, não há divisão.
     */
    public static EntradaDh deTextos(String ne, String dhOrigem, String cnpj, String apelido, String subelemento,
                                     String vencimento, String ateste, List<String[]> nfs, String ugDaNota,
                                     String percentual, String codigo, String natureza,
                                     String vencimentoDeducao, String pagamentoDeducao, List<String[]> divisao) {
        List<NotaFiscal> notas = new ArrayList<>();
        for (String[] linha : nfs) {
            if (linha[0].isBlank() && linha[1].isBlank() && linha[2].isBlank()) {
                continue;
            }
            notas.add(new NotaFiscal(linha[0].strip(), data(linha[1], "a emissão da NF " + linha[0].strip()),
                    Dinheiro.tentar(Mascaras.valor(linha[2])).orElseThrow(() -> new IllegalArgumentException(
                            "O valor \"" + linha[2].strip() + "\" da NF " + linha[0].strip()
                                    + " deve estar no formato 3.075,40 (vírgula nos centavos)."))));
        }
        return new EntradaDh(ne.strip(), dhOrigem.strip(), cnpj.replaceAll("\\D", ""), apelido.strip().toUpperCase(),
                subelemento.strip(), vencimento.isBlank() ? null : data(vencimento, "o vencimento"),
                data(ateste, "o ateste"), notas, ugDaNota == null ? "" : ugDaNota.strip(),
                deducao(percentual, codigo, natureza, vencimentoDeducao, pagamentoDeducao), linhasDivisao(divisao));
    }

    private static List<LinhaDivisao> linhasDivisao(List<String[]> textos) {
        List<LinhaDivisao> linhas = new ArrayList<>();
        for (String[] l : textos) {
            if (l[0].isBlank() && l[1].isBlank() && l[2].isBlank()) {
                continue;
            }
            linhas.add(new LinhaDivisao(l[0], l[1], Dinheiro.tentar(l[2]).orElseThrow(() -> new IllegalArgumentException(
                    "O valor \"" + l[2].strip() + "\" da divisão deve estar no formato 3.075,40 (vírgula nos centavos)."))));
        }
        return linhas;
    }

    /**
     * Null se os três estão vazios (Optante). Percentual é obrigatório no Não Optante; Código e Natureza podem ficar
     * vazios (vale o da NP de origem, do mesmo CNPJ).
     */
    private static DadosDeducao deducao(String percentual, String codigo, String natureza, String vencimento,
                                        String pagamento) {
        boolean temPercentual = preenchido(percentual);
        boolean temCodigo = preenchido(codigo);
        boolean temNatureza = preenchido(natureza);
        boolean temDatas = preenchido(vencimento) || preenchido(pagamento);
        if (!temPercentual && !temCodigo && !temNatureza && !temDatas) {
            return null;
        }
        if (!temPercentual) {
            throw new IllegalArgumentException("Preencha o Percentual da dedução (Código e Natureza podem ficar vazios: vale o da NP de origem).");
        }
        return new DadosDeducao(percentual.strip(), codigo.strip(), natureza.strip(),
                preenchido(vencimento) ? data(vencimento, "o vencimento da dedução") : null,
                preenchido(pagamento) ? data(pagamento, "o pagamento da dedução") : null);
    }

    private static boolean preenchido(String texto) {
        return texto != null && !texto.isBlank();
    }

    private static LocalDate data(String texto, String campo) {
        try {
            return LocalDate.parse(Mascaras.data(texto).strip(), DATA);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("A data de " + campo + " deve estar no formato dd/MM/aaaa.");
        }
    }
}
