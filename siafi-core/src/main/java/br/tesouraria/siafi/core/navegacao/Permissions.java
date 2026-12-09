package br.tesouraria.siafi.core.navegacao;

import java.util.Map;
import java.util.Set;

/**
 * O que uma automação declara que o {@link Navegador} pode fazer, além dos rótulos proibidos (que valem sempre).
 * {@code cliques}, {@code campos}, {@code listas} e {@code transacoes} são de leitura/navegação;
 * as de escrita trazem, para cada clique, o trecho esperado do rótulo (já normalizado). {@code operacoes} são ações
 * sobre o próprio Chrome da ferramenta, fora da página do SIAFI (por exemplo {@link #FECHAR_ABAS_ALHEIAS}).
 */
public record Permissions(Set<String> cliques, Set<String> campos, Set<String> listas, Set<String> transacoes,
                         Map<String, String> cliquesEscrita, Set<String> camposEscrita, Set<String> listasEscrita,
                         Set<String> operacoes) {
    /**
     * Fechar todas as abas do Chrome da ferramenta menos a do SIAFI e trazê-la para a frente ("Retornar ao SIAFI" do
     * cartão 4 dos Impostos). Só os Impostos declaram; a DH não (ela exige aba única e para).
     */
    public static final String FECHAR_ABAS_ALHEIAS = "navegador.fechar_abas_alheias";

    /**
     * Levar uma aba do Chrome da ferramenta ao endereço fixo de login do SIAFI ({@code ConexaoController.URL_LOGIN},
     * nunca um endereço vindo da página ou do usuário), quando não há aba do SIAFI no "Retornar ao SIAFI". É separada
     * de {@link #FECHAR_ABAS_ALHEIAS} porque carregar uma página é outra capacidade (menor privilégio): fechar abas não
     * dá direito a navegar. Só os Impostos declaram; a DH não. A ferramenta continua sem fazer login.
     */
    public static final String ABRIR_SIAFI = "navegador.abrir_siafi";

    /**
     * Troca de UG do SIAFI (Fase C): o menu Configurar Acesso > Trocar UG (navegação), a lista de UGs e o único clique de
     * escrita, "Confirmar Alteração", com o trecho de rótulo esperado. Fonte única: os perfis dos Impostos e da DH chamam
     * {@link #comTrocaDeUg()}. Nunca inclui Verificar Consistência, Salvar Rascunho, Registrar nem Descartar.
     */
    public static final Set<String> TROCAR_UG_CLIQUES = Set.of("trocaug.menu_configurar", "trocaug.menu_trocar");
    public static final Set<String> TROCAR_UG_LISTAS_ESCRITA = Set.of("trocaug.select");
    public static final Map<String, String> TROCAR_UG_CLIQUES_ESCRITA = Map.of("trocaug.confirmar",
            "CONFIRMAR ALTERACAO");

    /** Estas permissões mais as da troca de UG (a união de cada conjunto; o resto não muda). */
    public Permissions comTrocaDeUg() {
        Set<String> novosCliques = new java.util.HashSet<>(cliques);
        novosCliques.addAll(TROCAR_UG_CLIQUES);
        Set<String> novasListasEscrita = new java.util.HashSet<>(listasEscrita);
        novasListasEscrita.addAll(TROCAR_UG_LISTAS_ESCRITA);
        Map<String, String> novosCliquesEscrita = new java.util.HashMap<>(cliquesEscrita);
        novosCliquesEscrita.putAll(TROCAR_UG_CLIQUES_ESCRITA);
        return new Permissions(Set.copyOf(novosCliques), campos, listas, transacoes,
                Map.copyOf(novosCliquesEscrita), camposEscrita, Set.copyOf(novasListasEscrita), operacoes);
    }

    /** Sem operações sobre o Chrome: o perfil de leitura e escrita de sempre. */
    public Permissions(Set<String> cliques, Set<String> campos, Set<String> listas, Set<String> transacoes,
                      Map<String, String> cliquesEscrita, Set<String> camposEscrita, Set<String> listasEscrita) {
        this(cliques, campos, listas, transacoes, cliquesEscrita, camposEscrita, listasEscrita, Set.of());
    }
}
