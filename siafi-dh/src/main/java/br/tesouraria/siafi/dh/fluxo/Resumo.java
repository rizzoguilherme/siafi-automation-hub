package br.tesouraria.siafi.dh.fluxo;

import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.regras.TipoDespesa;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** O que o Conferir descobriu, pronto para o usuário aprovar. {@code tipo} é nulo quando não foi verificado. */
public record Resumo(PedidoDh pedido, TipoDespesa tipo, boolean porCnpj, boolean outroCredor, List<String> avisos,
                     Leitura leitura, String ugDaNota) {
    /**
     * O que o Conferir leu no CONNE além do pedido: serve só aos dados locais (nunca ao preenchimento).
     * @param valorALiquidar o lido agora no CONNE
     * @param documentoFavorecido só dígitos; vazio se a tela não mostrou o favorecido
     * @param ug a UG em que o usuário estava logado na leitura (6 dígitos); vazia se não foi lida
     */
    public record Leitura(BigDecimal valorALiquidar, String documentoFavorecido, String nomeFavorecido, String ug) {
        public Leitura {
            documentoFavorecido = documentoFavorecido == null ? "" : documentoFavorecido;
            nomeFavorecido = nomeFavorecido == null ? "" : nomeFavorecido;
            ug = ug == null ? "" : ug;
        }

        public Leitura(BigDecimal valorALiquidar, String documentoFavorecido, String nomeFavorecido) {
            this(valorALiquidar, documentoFavorecido, nomeFavorecido, "");
        }

        public static Leitura vazia() {
            return new Leitura(null, "", "", "");
        }
    }

    public Resumo {
        avisos = List.copyOf(avisos);
        leitura = leitura == null ? Leitura.vazia() : leitura;
        ugDaNota = ugDaNota == null ? "" : ugDaNota;
    }

    /** Sem "UG da nota" (o resumo de antes da troca de UG). */
    public Resumo(PedidoDh pedido, TipoDespesa tipo, boolean porCnpj, boolean outroCredor, List<String> avisos,
                  Leitura leitura) {
        this(pedido, tipo, porCnpj, outroCredor, avisos, leitura, "");
    }

    public Resumo(PedidoDh pedido, TipoDespesa tipo, boolean porCnpj, boolean outroCredor, List<String> avisos) {
        this(pedido, tipo, porCnpj, outroCredor, avisos, Leitura.vazia());
    }

    /** Este mesmo resumo com avisos a mais no fim (por exemplo, os que vêm dos dados locais). */
    public Resumo comAvisos(List<String> extras) {
        if (extras.isEmpty()) {
            return this;
        }
        List<String> todos = new ArrayList<>(avisos);
        todos.addAll(extras);
        return new Resumo(pedido, tipo, porCnpj, outroCredor, todos, leitura, ugDaNota);
    }

    /** Este resumo com a UG do SIAFI da Conferir: o Preencher confere que ela não mudou. */
    public Resumo comUgDaNota(String ug) {
        return new Resumo(pedido, tipo, porCnpj, outroCredor, avisos, leitura, ug);
    }

    public BigDecimal soma() {
        return pedido.total();
    }

    /** Se o pedido é Não Optante (tem dedução). */
    public boolean naoOptante() {
        return pedido.naoOptante();
    }

    /** Valor da Receita da dedução (Não Optante); nulo no Optante. */
    public BigDecimal valorDaReceita() {
        return naoOptante() ? pedido.valorDaReceita() : null;
    }

    /** Valor do favorecido no Não Optante (soma das NFs menos a Receita); nulo no Optante. */
    public BigDecimal liquido() {
        return naoOptante() ? pedido.liquido() : null;
    }

    public String observacao() {
        return pedido.observacao();
    }

    public List<String> numerosDocOrigem() {
        return pedido.nfs().stream().map(nf -> pedido.numeroDocOrigem(nf, Integer.MAX_VALUE)).toList();
    }

    /** Sem a Observação, o CNPJ nem os valores: só o que identifica o resumo em mensagens e logs. */
    @Override
    public String toString() {
        return "Resumo[" + pedido.ne().formatado() + ", " + tipo + ", porCnpj=" + porCnpj + ", outroCredor="
                + outroCredor + ", " + pedido.nfs().stream().map(NotaFiscal::numero).toList() + "]";
    }
}
