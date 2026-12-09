package br.tesouraria.siafi.dh.dados;

import java.util.Optional;

/**
 * O que a automação sabe lembrar de cada credor (por CNPJ). É só sugestão: nada aqui substitui a leitura do SIAFI.
 * Nunca guarda dado bancário. A implementação em disco fica no módulo da janela; a regra de negócio só vê esta porta.
 */
public interface CredorRepository {
    /** O apelido já usado com este CNPJ (14 dígitos), se houver. */
    Optional<String> apelido(String cnpj);

    void salvarApelido(String cnpj, String apelido);

    /** O nome do credor lido no CONNE (só do favorecido que é o próprio CNPJ). Nunca dado bancário. */
    void salvarNome(String cnpj, String nome);

    Optional<String> nome(String cnpj);

    /** Sem banco: não lembra de nada e não guarda nada. */
    static CredorRepository semBanco() {
        return new CredorRepository() {
            @Override
            public Optional<String> apelido(String cnpj) {
                return Optional.empty();
            }

            @Override
            public void salvarApelido(String cnpj, String apelido) {
                // sem banco, nada a guardar
            }

            @Override
            public void salvarNome(String cnpj, String nome) {
                // sem banco, nada a guardar
            }

            @Override
            public Optional<String> nome(String cnpj) {
                return Optional.empty();
            }
        };
    }
}
