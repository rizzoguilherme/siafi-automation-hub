package br.tesouraria.siafi.dh.dados;

import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.regras.TipoDespesa;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * As DHs que a ferramenta preencheu e as NFs delas. Só informação para o usuário (aviso de NF já lançada, lista e
 * sugestão da DH de origem): a ferramenta não sabe se a DH foi registrada no SIAFI, então só o usuário muda a situação
 * (informando a NP ou marcando como não registrada ou apagando). Nunca guarda dado bancário.
 */
public interface DhLancadaRepository {
    /** Formato do número da NP que o usuário informa depois de registrar. */
    Pattern NP = Pattern.compile("\\d{4}NP\\d{6}");

    /** A classificação que a DH lançada guarda: Não Optante se o pedido tem dedução, senão Optante. */
    static ClassificacaoNp classificacaoDo(PedidoDh pedido) {
        return pedido.naoOptante() ? ClassificacaoNp.NAO_OPTANTE : ClassificacaoNp.OPTANTE;
    }

    /**
     * PREENCHIDA: a ferramenta chegou ao Confirmar do Pré-Doc. REGISTRADA: o usuário informou a NP. NAO_REGISTRADA: o
     * usuário disse que esta DH não foi registrada (por exemplo, descartou o rascunho ou informou a NP errada); ela
     * continua na lista, sem NP, e não gera aviso de NF já lançada.
     */
    enum Situacao {
        PREENCHIDA("preenchida"), REGISTRADA("registrada"), NAO_REGISTRADA("não registrada");

        private final String texto;

        Situacao(String texto) {
            this.texto = texto;
        }

        /** O valor guardado no banco e mostrado ao usuário. */
        public String texto() {
            return texto;
        }

        public static Situacao deTexto(String texto) {
            if ("descartada".equals(texto)) {
                return NAO_REGISTRADA; // nome antigo, de bancos criados antes de 14/10/2026
            }
            for (Situacao s : values()) {
                if (s.texto.equals(texto)) {
                    return s;
                }
            }
            throw new IllegalArgumentException("Situação desconhecida: " + texto);
        }
    }

    /**
     * {@code np} é nula enquanto a DH não foi registrada. {@code favorecidoNe} é o CNPJ do favorecido da NE lido no
     * CONNE quando a DH foi preenchida (nulo se não foi lido, como nas DHs antigas): se for diferente de {@code cnpj},
     * o usuário preencheu a DH com um CNPJ que não é o credor da NE. {@code ug} é a UG logada quando a DH foi
     * preenchida (vazia nas DHs antigas): o mesmo número de NE existe em UGs diferentes. {@code classificacao} é
     * OPTANTE ou NAO_OPTANTE conforme o pedido; nula nas DHs antigas (elas não são oferecidas ao Não Optante).
     * {@code tipo} é o tipo de despesa (Consumo, Permanente, Serviço) conferido no Conferir; nulo nas DHs antigas.
     */
    record DhLancada(long id, String ne, String cnpj, String subelemento, String origem, BigDecimal valorTotal,
                     String np, Situacao situacao, LocalDateTime criadaEm, String favorecidoNe, String ug,
                     ClassificacaoNp classificacao, TipoDespesa tipo) {
        public DhLancada {
            ug = ug == null ? "" : ug;
        }

        /** Sem tipo de despesa (DH anterior à v6 do banco). */
        public DhLancada(long id, String ne, String cnpj, String subelemento, String origem, BigDecimal valorTotal,
                         String np, Situacao situacao, LocalDateTime criadaEm, String favorecidoNe, String ug,
                         ClassificacaoNp classificacao) {
            this(id, ne, cnpj, subelemento, origem, valorTotal, np, situacao, criadaEm, favorecidoNe, ug, classificacao, null);
        }

        /** Sem classificação (DH antiga). */
        public DhLancada(long id, String ne, String cnpj, String subelemento, String origem, BigDecimal valorTotal,
                         String np, Situacao situacao, LocalDateTime criadaEm, String favorecidoNe, String ug) {
            this(id, ne, cnpj, subelemento, origem, valorTotal, np, situacao, criadaEm, favorecidoNe, ug, null);
        }

        /** Sem UG (DH antiga). */
        public DhLancada(long id, String ne, String cnpj, String subelemento, String origem, BigDecimal valorTotal,
                         String np, Situacao situacao, LocalDateTime criadaEm, String favorecidoNe) {
            this(id, ne, cnpj, subelemento, origem, valorTotal, np, situacao, criadaEm, favorecidoNe, "");
        }

        /** O CNPJ do pedido é o do favorecido da NE lido no CONNE; vazio se isso não foi verificado. */
        public java.util.Optional<Boolean> favorecidoConfere() {
            return favorecidoNe == null ? java.util.Optional.empty() : java.util.Optional.of(favorecidoNe.equals(cnpj));
        }
    }

    /** Uma NF do pedido que já aparece em outra DH não marcada como não registrada: serve só para montar o aviso. */
    record NfJaLancada(String numero, LocalDate emissao, LocalDate dhCriadaEm, Situacao situacao, String np) {
        private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

        /** A frase do aviso no resumo do Conferir. É só aviso: nunca bloqueia o Preencher. */
        public String aviso() {
            String dh = situacao == Situacao.REGISTRADA
                    ? "DH registrada, NP " + np
                    : "DH preenchida, NP ainda não informada";
            return "NF " + numero + " (emitida em " + DATA.format(emissao) + ") já foi lançada em "
                    + DATA.format(dhCriadaEm) + " (" + dh + ").";
        }
    }

    /**
     * Grava a DH como PREENCHIDA e as NFs dela, tudo ou nada. {@code favorecidoDaNe} é o CNPJ do favorecido da NE lido
     * no CONNE (nulo ou vazio se não foi lido). Devolve o id da DH.
     */
    default long registrarPreenchida(PedidoDh pedido, String favorecidoDaNe) {
        return registrarPreenchida(pedido, favorecidoDaNe, "");
    }

    /** Como acima, guardando a UG logada em que a DH foi preenchida (vazia = desconhecida). */
    long registrarPreenchida(PedidoDh pedido, String favorecidoDaNe, String ug);

    /** Como acima, guardando também o tipo de despesa (nulo = não verificado). Quem guarda o tipo sobrescreve este. */
    default long registrarPreenchida(PedidoDh pedido, String favorecidoDaNe, String ug, TipoDespesa tipo) {
        return registrarPreenchida(pedido, favorecidoDaNe, ug);
    }

    /** Como {@link #registrarPreenchida(PedidoDh, String)} sem o favorecido da NE (fica "não verificado"). */
    default long registrarPreenchida(PedidoDh pedido) {
        return registrarPreenchida(pedido, null);
    }

    /**
     * As NFs consultadas que já estão em DH não marcada como não registrada do mesmo CNPJ. A chave é CNPJ + número + data de emissão:
     * a mesma NF com outra data de emissão não conta.
     */
    List<NfJaLancada> nfsJaLancadas(String cnpj, List<NotaFiscal> nfs);

    /** Da mais nova para a mais antiga. */
    List<DhLancada> listar();

    /**
     * O usuário registrou a DH e informou a NP (como 2026NP000555): a DH vira REGISTRADA, qualquer que fosse a
     * situação (numa REGISTRADA corrige o número; numa NAO_REGISTRADA volta a registrada). Recusa NP fora do formato e
     * DH inexistente.
     */
    void informarNp(long dhId, String np);

    /**
     * O usuário diz que esta DH não foi registrada: a situação vira NAO_REGISTRADA e a NP é retirada, mas a DH continua
     * na lista (serve para corrigir uma NP informada errada). Fazer de novo não muda nada.
     */
    void marcarNaoRegistrada(long dhId);

    /** Apaga a DH e as NFs dela do banco local. Recusa DH inexistente. */
    void apagar(long dhId);

    /**
     * A NP da DH REGISTRADA mais nova da mesma NE; sem ela, do mesmo CNPJ. Só sugestão. Com a UG conhecida, só vale DH
     * dessa UG (ou sem UG, das antigas); com a UG vazia, não filtra por UG.
     */
    Optional<String> origemSugerida(String ug, String ne, String cnpj);

    /**
     * Como {@link #origemSugerida(String, String, String)}, com filtro de classificação: {@code exigida} vazio = sem
     * filtro (comportamento de antes); presente = só DH com essa classificação (as sem classificação nunca entram).
     * A implementação padrão não sabe filtrar: com filtro, não sugere nada.
     */
    default Optional<String> origemSugerida(String ug, String ne, String cnpj, Optional<ClassificacaoNp> exigida) {
        return exigida.isEmpty() ? origemSugerida(ug, ne, cnpj) : Optional.empty();
    }

    /**
     * Até {@code maximo} NPs já feitas do mesmo CNPJ para o botão "Usar" (veja {@link SugestoesDeOrigem}). Esta versão só
     * conhece as DHs lançadas; quem também guarda o catálogo de NPs sobrescreve para juntar as varridas.
     */
    default List<OrigemSugerida> origensSugeridas(String ug, String ne, String cnpj, Optional<ClassificacaoNp> exigida,
                                                  int maximo) {
        return SugestoesDeOrigem.montar(listar(), List.of(), ug, ne, cnpj, exigida, maximo);
    }

    /**
     * O aviso da {@link TravaDeClassificacao} para o pedido (vazio = nada a avisar). Esta versão só conhece as DHs lançadas;
     * quem também guarda o catálogo de NPs sobrescreve para juntar as varridas.
     */
    default Optional<String> alertaDeClassificacao(String ug, String ne, String cnpj, boolean marcadaNaoOptante) {
        return TravaDeClassificacao.avaliar(marcadaNaoOptante, listar(), List.of(), ug, ne, cnpj);
    }

    /** Sem UG conhecida; veja {@link #origemSugerida(String, String, String)}. */
    default Optional<String> origemSugerida(String ne, String cnpj) {
        return origemSugerida("", ne, cnpj);
    }

    /** Sem banco: não lembra de nada e não guarda nada. */
    static DhLancadaRepository semBanco() {
        return new DhLancadaRepository() {
            @Override
            public long registrarPreenchida(PedidoDh pedido, String favorecidoDaNe, String ug) {
                return 0;
            }

            @Override
            public List<NfJaLancada> nfsJaLancadas(String cnpj, List<NotaFiscal> nfs) {
                return List.of();
            }

            @Override
            public List<DhLancada> listar() {
                return List.of();
            }

            @Override
            public void informarNp(long dhId, String np) {
                // sem banco, nada a guardar
            }

            @Override
            public void marcarNaoRegistrada(long dhId) {
                // sem banco, nada a guardar
            }

            @Override
            public void apagar(long dhId) {
                // sem banco, nada a guardar
            }

            @Override
            public Optional<String> origemSugerida(String ug, String ne, String cnpj) {
                return Optional.empty();
            }

            @Override
            public Optional<String> origemSugerida(String ug, String ne, String cnpj, Optional<ClassificacaoNp> exigida) {
                return Optional.empty();
            }
        };
    }
}
