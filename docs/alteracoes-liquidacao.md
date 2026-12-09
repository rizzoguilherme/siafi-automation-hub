# Alterações em liquidação na main-paralela

> **Desde 19/10/2026 tudo isto está na `main` (v3).** A `main-paralela` e as branches das PRs 13 a 22 foram juntadas nela; o texto abaixo continua valendo como histórico do que mudou em relação à v2.

Branch `main-paralela`, montada em 17/10/2026 a partir da `main` (tag e branch `v2`, commit `3ea471d`). Aqui está o que mudou na **automação de DH NP Optante (`siafi-dh`, `app`, núcleo)** em relação à `main`. Nada disso foi testado no SIAFI real.

## O que entrou
| Origem | O quê |
|---|---|
| Branch dos impostos, `9513e73` | **Velocidade do `incdh`:** `contarExatamente` espera só o elemento esperado e lê `count()` uma vez (antes `contar()` esperava 1,5 s de ausência, cerca de 6 s por NF); a mensagem do SIAFI é lida sem duas esperas de 400 ms. `-Dsiafi.tempos=true` imprime a duração das esperas (só chave e ms). |
| Branch dos impostos, `40895cd` e `368bc40` | **Campo UG da nota** na Conferir: a ferramenta garante a UG antes de ler o CONNE, **só com o Sim do usuário** (padrão Não trocar); o Preencher para antes de escrever se a UG do SIAFI mudou depois. Se a troca para, a mensagem mostra o que o SIAFI respondeu. |
| PR 14, `1e40904` | **Não abre mais a aba Encargo da DH copiada.** Encargos 0,00 e Deduções 0,00 já são conferidos na lista do CONDH (`OrigemRule`), então depois de *Confirmar Dados Básicos* o fluxo segue direto para Principal Com Orçamento. Removidos `conferirEncargoVazio`, a permissão e os seletores `incdh.encargos.*`; CLAUDE.md, mapa da tela e tela fictícia 02c ajustados. |
| PR 13, `2df8f0f` | **Banco local v3: a UG logada entra na chave da NE.** `ne` e `subelemento` passam a ter chave UG + número; `dh_lancada` guarda a UG, que é lida do cabeçalho do SIAFI no Conferir (só leitura, `UgReader`). Linhas antigas ficam com UG vazia e são adotadas pela primeira UG que reler a mesma NE. **Atenção:** a migração é automática e uma versão antiga da ferramenta recusa um banco já migrado; faça backup do `dados.db` antes do teste. |
| PR 15, `03eff7b` | **Exportar e importar o banco (fase 4 do SQLite).** Na tela "DHs lançadas": *Exportar dados…* copia o banco com consistência (`VACUUM INTO`); *Importar dados…* confere o arquivo (esquema, `integrity_check`, recusa versão mais nova que o app, migra versão anterior na cópia), mostra o banco de hoje contra o do arquivo, pede confirmação (Cancelar é o padrão), guarda `dados.db.bak-AAAAMMDD-HHMMSS` e substitui; se algo falhar, o banco antigo volta. Classe nova `DadosTransferService`. Sem teste real no Windows. |

## Conflito resolvido
PR 13 e o campo UG da nota mexiam no mesmo trecho de `DhService.conferir`. Resolvi juntando os dois: `Resumo.Leitura` ganhou a UG logada lida do cabeçalho (PR 13) e o `Resumo` continua levando `ugDaNota` (campo UG da nota). Os testes cobrem os dois. `docs/INDICE.md` também conflitou; mantive a versão dos impostos e acrescentei `UgReader`. O PR 15 entrou depois sem conflito de código (a importação usa a migração do `SqliteDatabase` v3 do PR 13; só `docs/ESTADO.md` conflitou, nos itens de "O que fazer agora", e juntei os dois).

## Os PRs
PR 13 e PR 14 **continuam abertos e não foram alterados**. A `main-paralela` os recebeu por merge (não rebase), sem fechá-los.

## Testes (17/10/2026)
- Compila; suíte inteira roda. Sem Chrome: `siafi-core` 308 testes, `siafi-dh` 302, `siafi-impostos` 414, `app` 325 (com o PR 15), sem falhas. Os ignorados são os que precisam de Chrome (`SIAFI_TESTE_CHROME`).
- **Falha que existia antes e foi anotada:** `SeletoresPorTelaTest.padraoTemAsMesmasChavesEValoresDeAntes` falhava na branch dos impostos (e passa na `main`) porque o arquivo `seletores-v1-golden.properties` não tinha 8 chaves novas de impostos. Foi corrigido acrescentando as chaves (detalhe em `docs/alteracoes-impostos.md`).
- **Rodada com Chrome (`SIAFI_TESTE_CHROME` apontando para o Chromium da nuvem):** `siafi-dh` 302 (1 ignorado de diagnóstico), `siafi-impostos` 414 e `app` 317 passam. Em `siafi-core` 310 testes, **4 falham só na nuvem**: `SessaoSiafiTest` (2) e `SiafiConnectionTest` (2), todos esperando 20 s o Chrome abrir com depuração remota. São as 4 falhas de ambiente já registradas em `docs/migracao-baseline.md` e em `docs/ESTADO.md`; não têm relação com os merges e rodam no Windows.

## Depois da montagem (17/10/2026)
- **Renomeação para Siafi Automation Hub** (PR 16): pacote `br.tesouraria.siafi`, módulos `siafi-core`, `siafi-dh`, `siafi-impostos`, `siafi-app`, pasta de dados `%LOCALAPPDATA%\siafi-automation-hub`. De → para: `docs/renomeacao-2026-10-17.md`. Os nomes de módulo e classe deste documento já estão no padrão novo.
- **Visual novo** (PR 17): ícone, tema claro e escuro (Grafite e safira, botão no cabeçalho), menu inicial com os cartões Liquidação Automática, DHs Lançadas e Impostos Retidos, setas de voltar e avançar no lugar do botão Menu inicial, CNPJ pontuado sozinho, dicas nos campos e botões, nomes por extenso. **Na Liquidação o campo de subelemento saiu do formulário:** ele sempre vem da NE e é conferido no CONNE. Nenhuma regra de segurança mudou.
- **Zip:** cerca de 115,8 MB com os impostos (`docs/jpackage-spike.md`, seção de 17/10/2026).
- **Limpeza de documentos e código morto** (PR 18): removidos os 7 planos já executados (`docs/superpowers/plans`), 17 telas fictícias sem uso em `docs/telas-siafi`, `ResumoTexto` (resto da janela Swing), `tools/mover_classes.py` (ferramenta de uma migração já concluída) e os testes dos dois; referências a documentos que não existem mais foram corrigidas.
- **Melhorias da origem e catálogo** (PR 18): origem com mais de um item recusada no CONDH, antes do *Copiar de*; preferência pela NP do mesmo tipo de despesa; mensagem de aba extra mais clara; botão "Já registrei: ler a nota de pagamento"; catálogo de NPs (tabela `np_catalogo`, banco v4) com o botão "Atualizar catálogo de NPs" em "DHs lançadas". Spec: `docs/superpowers/specs/2026-10-17-melhorias-origem-catalogo-design.md`; roteiro: seção B2 de `docs/TESTES-PENDENTES.md`.

## Para o teste único
1. Backup do `dados.db` (o banco vira v4): em `%LOCALAPPDATA%\siafi-automation-hub\` ou, se for a primeira abertura do app novo, em `%LOCALAPPDATA%\siafi-liq\` (a ferramenta copia a pasta antiga para a nova e deixa a antiga intacta).
2. Liquidação: um Conferir com UG da nota diferente da logada (a ferramenta pergunta antes de trocar) e uma DH até o Pré-Doc, medindo o tempo por NF (esperado: cerca de 6 s a menos por NF).
3. Confirmar que o fluxo Optante segue direto do Confirmar Dados Básicos para o Principal Com Orçamento.
4. Melhorias de 17/10/2026: seção B2 de `docs/TESTES-PENDENTES.md`.
5. Impostos: seção A de `docs/TESTES-PENDENTES.md`.
