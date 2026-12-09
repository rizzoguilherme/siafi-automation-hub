package br.tesouraria.siafi.dh;

import br.tesouraria.siafi.core.texto.NumeroNE;
import br.tesouraria.siafi.dh.deducao.DadosDeducao;
import br.tesouraria.siafi.dh.deducao.TributosDeducao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Set;

/**
 * Pedido de uma DH. {@code deducao} é nulo para Optante e preenchido só para Não Optante (a validação dos
 * campos da dedução fica em {@link DadosDeducao}).
 */
public record PedidoDh(NumeroNE ne, String numeroDhOrigem, String cnpj, String apelido, String descricaoNe,
                       String subelementoEsperado, List<NotaFiscal> nfs, LocalDate vencimento, LocalDate ateste,
                       DadosDeducao deducao, List<LinhaPco> linhasPco) {
    private static final Pattern ORIGEM_COM_ANO = Pattern.compile("^(\\d{4})NP(\\d{1,6})$");
    private static final Pattern ORIGEM_SO_NUMERO = Pattern.compile("^\\d{1,6}$");

    /** Sem divisão do valor: uma NE, um subelemento (a linha única é montada de {@link #linhas()}). */
    public PedidoDh(NumeroNE ne, String numeroDhOrigem, String cnpj, String apelido, String descricaoNe,
                    String subelementoEsperado, List<NotaFiscal> nfs, LocalDate vencimento, LocalDate ateste,
                    DadosDeducao deducao) {
        this(ne, numeroDhOrigem, cnpj, apelido, descricaoNe, subelementoEsperado, nfs, vencimento, ateste, deducao,
                List.of());
    }

    /** Pedido de Optante (sem dedução): a forma de sempre. */
    public PedidoDh(NumeroNE ne, String numeroDhOrigem, String cnpj, String apelido, String descricaoNe,
                    String subelementoEsperado, List<NotaFiscal> nfs, LocalDate vencimento, LocalDate ateste) {
        this(ne, numeroDhOrigem, cnpj, apelido, descricaoNe, subelementoEsperado, nfs, vencimento, ateste, null);
    }

    public PedidoDh {
        if (numeroDhOrigem == null
                || !(ORIGEM_COM_ANO.matcher(numeroDhOrigem).matches() || ORIGEM_SO_NUMERO.matcher(numeroDhOrigem).matches())) {
            throw new IllegalArgumentException(
                    "A DH de origem deve ser como 2026NP000555 ou só o número (1 a 6 dígitos).");
        }
        if (cnpj == null || !cnpj.matches("\\d{11}|\\d{14}")) {
            throw new IllegalArgumentException("O CPF ou CNPJ deve ter 11 ou 14 dígitos, sem pontuação.");
        }
        if (apelido == null || !apelido.matches("[A-Z0-9]+(-[A-Z0-9]+)*")) {
            throw new IllegalArgumentException(
                    "O apelido deve ter só letras maiúsculas sem acento, dígitos e traços, sem espaço e sem traço nas pontas.");
        }
        if (nfs == null || nfs.isEmpty()) {
            throw new IllegalArgumentException("Informe ao menos uma NF.");
        }
        Set<String> vistos = new HashSet<>();
        for (NotaFiscal nf : nfs) {
            if (!vistos.add(nf.numero())) {
                throw new IllegalArgumentException("A NF " + nf.numero() + " está repetida.");
            }
        }
        if (ateste != null) {
            for (NotaFiscal nf : nfs) {
                if (nf.emissao().isAfter(ateste)) {
                    // O SIAFI recusa com ER0289; avisar antes evita deixar um rascunho aberto.
                    throw new IllegalArgumentException("A NF " + nf.numero() + " foi emitida em "
                            + nf.emissao().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                            + ", depois do ateste (" + ateste.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                            + "). O SIAFI exige emissão igual ou anterior ao ateste (ER0289).");
                }
            }
        }
        int maximo = Apelido.tamanhoMaximo(NumeroDocOrigem.LIMITE_PADRAO, nfs);
        if (apelido.length() > maximo) {
            throw new IllegalArgumentException("O apelido pode ter no máximo " + maximo
                    + " caracteres para estas NFs, porque NF.número.apelido deve caber em "
                    + NumeroDocOrigem.LIMITE_PADRAO + ".");
        }
        nfs = List.copyOf(nfs);
        linhasPco = linhasPco == null ? List.of() : List.copyOf(linhasPco);
        if (!linhasPco.isEmpty()) {
            BigDecimal soma = nfs.stream().map(NotaFiscal::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal dividido = linhasPco.stream().map(LinhaPco::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (soma.compareTo(dividido) != 0) {
                throw new IllegalArgumentException("A soma da divisão (" + dividido.toPlainString()
                        + ") tem que ser igual à soma das NFs (" + soma.toPlainString() + ").");
            }
            if (!linhasPco.get(0).ne().equals(ne)) {
                throw new IllegalArgumentException("A primeira linha da divisão tem que ser da NE do pedido.");
            }
            Set<String> chaves = new HashSet<>();
            for (LinhaPco linha : linhasPco) {
                if (!linha.subelemento().matches("\\d{1,2}")) {
                    throw new IllegalArgumentException("O subelemento de cada linha da divisão deve ter 1 ou 2 dígitos.");
                }
                if (!chaves.add(linha.ne().formatado() + "/" + linha.subelementoSemZeros())) {
                    throw new IllegalArgumentException("A divisão repete a " + linha.ne().formatado() + " com o subelemento "
                            + linha.subelemento() + ".");
                }
            }
        }
    }

    /**
     * As linhas do Principal Com Orçamento. Sem divisão: uma linha só, da NE e do subelemento do pedido, com a soma das
     * NFs.
     */
    public List<LinhaPco> linhas() {
        return linhasPco.isEmpty() ? List.of(new LinhaPco(ne, subelementoEsperado, total())) : linhasPco;
    }

    /** As NEs distintas das linhas, na ordem em que aparecem. */
    public List<NumeroNE> nes() {
        return linhas().stream().map(LinhaPco::ne).distinct().toList();
    }

    /** O pedido tem mais de uma linha no Principal Com Orçamento. */
    public boolean dividido() {
        return linhasPco.size() > 1;
    }

    /** O ano da DH de origem, se foi informado (2026NP000555); vazio se só o número foi dado (vale o Ano da tela). */
    public OptionalInt anoOrigem() {
        Matcher m = ORIGEM_COM_ANO.matcher(numeroDhOrigem);
        return m.matches() ? OptionalInt.of(Integer.parseInt(m.group(1))) : OptionalInt.empty();
    }

    /** Só os dígitos do número de sequência da DH de origem, sem preenchimento de zeros (é o que o campo recebe). */
    public String sequenciaOrigem() {
        Matcher m = ORIGEM_COM_ANO.matcher(numeroDhOrigem);
        String digitos = m.matches() ? m.group(2) : numeroDhOrigem;
        return digitos.replaceFirst("^0+(?=\\d)", "");
    }

    public BigDecimal total() {
        return nfs.stream().map(NotaFiscal::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public boolean naoOptante() {
        return deducao != null;
    }

    public String observacao() {
        return Observacao.montar(descricaoNe, nes(), nfs, naoOptante());
    }

    /** Valor da Receita da dedução (base = soma bruta das NFs). Só existe no Não Optante. */
    public BigDecimal valorDaReceita() {
        if (!naoOptante()) {
            throw new IllegalStateException("Só o pedido Não Optante tem Valor da Receita.");
        }
        return TributosDeducao.de(deducao.percentual(), total()).valorDaReceita();
    }

    /** Valor do favorecido no Não Optante: soma das NFs menos o Valor da Receita. */
    public BigDecimal liquido() {
        return total().subtract(valorDaReceita());
    }

    public String numeroDocOrigem(NotaFiscal nf, int limite) {
        return NumeroDocOrigem.montar(nf.numero(), apelido, limite);
    }
}
