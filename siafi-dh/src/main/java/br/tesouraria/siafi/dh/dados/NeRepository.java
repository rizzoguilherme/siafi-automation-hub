package br.tesouraria.siafi.dh.dados;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

/**
 * O que a automação lembra de cada NE lida no CONNE. É só informação para o usuário: o Valor a Liquidar guardado
 * serve para exibir "visto em tal data" e nunca substitui a leitura do CONNE, que o Conferir sempre refaz.
 */
public interface NeRepository {
    /**
     * @param ne formato 2026NE000333
     * @param valorALiquidar o último visto no CONNE (pode ser nulo)
     * @param lidoEm data da última leitura no CONNE
     * @param cnpjFavorecido o CNPJ do favorecido da NE como o CONNE mostrou (só dígitos; nulo se não foi lido). É o que
     *        preenche o CNPJ sozinho ao digitar a NE: diferente de {@code cnpj}, que é o que o usuário digitou no pedido.
     * @param ug a UG em que o usuário estava logado quando a NE foi lida (6 dígitos). Duas UGs podem ter o mesmo número
     *        de NE, então a chave da NE é UG + número. Vazia = desconhecida (NE guardada antes de a ferramenta
     *        lembrar da UG).
     */
    record NeLembrada(String ne, String cnpj, String descricao, String subelemento, BigDecimal valorALiquidar,
                      LocalDate lidoEm, String cnpjFavorecido, String ug) {
        public NeLembrada {
            ug = ug == null ? "" : ug.strip();
        }

        /** Sem a UG (desconhecida). */
        public NeLembrada(String ne, String cnpj, String descricao, String subelemento, BigDecimal valorALiquidar,
                          LocalDate lidoEm, String cnpjFavorecido) {
            this(ne, cnpj, descricao, subelemento, valorALiquidar, lidoEm, cnpjFavorecido, "");
        }

        /** Sem o favorecido lido no CONNE (por exemplo, NE guardada antes de a ferramenta lembrar dele) e sem UG. */
        public NeLembrada(String ne, String cnpj, String descricao, String subelemento, BigDecimal valorALiquidar,
                          LocalDate lidoEm) {
            this(ne, cnpj, descricao, subelemento, valorALiquidar, lidoEm, null, "");
        }
    }

    /**
     * O que se lembra da NE nesta UG. Com a UG desconhecida (vazia), só devolve a NE se ela existir em uma única UG:
     * com duas NE de mesmo número em UGs diferentes, não adivinha. Uma NE guardada sem UG vale para qualquer UG.
     */
    Optional<NeLembrada> ne(String ug, String numeroFormatado);

    /** Sem UG conhecida; veja {@link #ne(String, String)}. */
    default Optional<NeLembrada> ne(String numeroFormatado) {
        return ne("", numeroFormatado);
    }

    void salvar(NeLembrada ne);

    /** Sem banco: não lembra de nada e não guarda nada. */
    static NeRepository semBanco() {
        return new NeRepository() {
            @Override
            public Optional<NeLembrada> ne(String ug, String numeroFormatado) {
                return Optional.empty();
            }

            @Override
            public void salvar(NeLembrada ne) {
                // sem banco, nada a guardar
            }
        };
    }
}
