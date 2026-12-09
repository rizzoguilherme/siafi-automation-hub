# Plano de junção das branches e migração para a arquitetura-alvo

Complementa `docs/arquitetura-decisoes.md` (D1: app único em Java; D2: Python como laboratório). Data: 2026-10-09.

## 1. Onde estamos

| Branch | Onde está | Situação |
|---|---|---|
| `claude/etapa3-plano`, `claude/siafi-etapa2-fase2-passo10` | GitHub | Já estão dentro da `main`. Podem ser apagadas. |
| `etapa4-fluxo-cnpj` | GitHub | 27 commits à frente da `main`. Cerca de 1.700 linhas de Java e testes; o resto são telas HTML sanitizadas e documentos. Verificada em parte no SIAFI real. O usuário vai finalizá-la. |
| `etapa5-interface` | **Só no outro computador** | Janela única do app. Em desenho em 08/10. O usuário vai finalizá-la e enviá-la ao GitHub. |
| `claude/siafi-tax-verification-script-0z275v` | GitHub | Script Python de conferência de impostos, testado no SIAFI real. Só toca `scripts/` e `docs/`. |

Simulação de junção (sem alterar nada) entre a etapa 4 e a branch de impostos: **zero arquivos em comum, zero conflitos**.

## 2. Estratégia de branches (decidida em 2026-10-09)

**Regra geral:** nada entra na `main` sem o OK do usuário. Cada junção é um pull request.

1. **Agora (usuário):** finalizar as etapas 4 e 5, commitar e enviar as duas ao GitHub (`git push -u origin etapa5-interface`).
2. **Agora (esta branch):** reestruturar o script Python em `siafi_core` + `conferencia_impostos` (seção 4). Só mexe em `scripts/` e `docs/`, então não conflita com as etapas 4 e 5, que são Java.
3. **Junção na `main`, nesta ordem:**
   1. etapa 4;
   2. etapa 5 (a mais provável de conflitar com a 4 em `PreenchimentoManual` e `Navegador`);
   3. branch de impostos;
   4. apagar as branches antigas.
4. **Migração para Java: numa branch nova, `arquitetura-core`, cortada da `main` depois do passo 3.** Não faço a partir desta branch nem das etapas 4 e 5: a migração mexe nos mesmos arquivos Java que elas estão alterando, e fazer em paralelo garante conflito. Cortar da `main` já com tudo junto evita isso.

## 3. Custo estimado em tokens

Ordens de grandeza, não medições. Dependem do tamanho do que for encontrado.

| Trabalho | Estimativa |
|---|---|
| Reestruturar o Python (seção 4), com os 100+ testes como rede de segurança | 100 a 200 mil |
| Juntar etapa 4 e impostos (sem conflito), rodar testes, abrir os pull requests | 20 a 50 mil |
| Juntar a etapa 5 | sem conflito, parecido com a etapa 4; com conflito nos arquivos Java, de 50 a 150 mil a mais. Só dá para dizer depois de ela estar no GitHub |
| Revisão independente do conjunto (opcional) | 100 a 200 mil |
| Migração para Java (seção 5), por fase | 150 a 400 mil cada: núcleo, `siafi-dh`, porte dos impostos, menu |

Como economizar sem perder segurança: não pular a suíte Java depois de cada junção, mas dispensar a revisão independente quando o usuário testar no SIAFI real depois.

## 4. Reestruturação do Python (nesta branch; feita em 2026-10-09)

Objetivo: o pacote Python passa a ter a mesma divisão da arquitetura-alvo, para o porte ser um-para-um e para novos scripts de laboratório reaproveitarem o núcleo.

```
scripts/
  siafi_core/              infraestrutura do SIAFI, sem regra de negócio de nenhuma automação
    erros.py  espera.py  conexao.py  dinheiro.py  calendario.py  seletores.py
    seletores/             um arquivo por tela: menu.toml  gercomp.toml  documento_habil.toml
    telas/                 gercomp.py  documento_habil.py
  conferencia_impostos/    regra de negócio da automação
    periodos.py  planilha.py  conferir.py
  tests/                   core/  conferencia_impostos/
```

Regras:
- **O núcleo nunca importa a automação** (há um teste que garante isso). As telas devolvem estruturas neutras, e a automação converte.
- Os seletores ficam por tela, em arquivos separados do código.
- O comportamento não muda. Só a organização e o comando de execução: agora roda-se a partir da pasta `scripts`, com `py -m conferencia_impostos.conferir ...`.

## 5. Migração para Java (branch `arquitetura-core`, depois da junção)

Mapa de módulos Python para o alvo em Java:

| Python hoje | Destino em Java |
|---|---|
| `siafi_core/conexao.py` | já existe: `ChromeLauncher`, `ConexaoController`, `SelecaoAba` (reaproveitar) |
| `siafi_core/espera.py` (espera do redesenho A4J, mensagens do SIAFI) | `Navegador` do app Java; **somar** a espera de requisições, que o Java ainda não tem |
| `siafi_core/erros.py` | `ParadaNoSiafiException` (já existe) |
| `siafi_core/calendario.py` | `Feriados` (já existe) |
| `siafi_core/dinheiro.py` | `Dinheiro` (já existe) |
| `siafi_core/seletores/*.toml` | `seletores.properties`, dividido por tela |
| `siafi_core/telas/gercomp.py` | nova `GercompPage` no núcleo |
| `siafi_core/telas/documento_habil.py` | nova `DocumentoHabilPage` (hoje o app lê o CONDH; unificar) |
| `conferencia_impostos/periodos.py`, `planilha.py`, `conferir.py` | módulo `siafi-impostos` (planilha com Apache POI) |

Fases, cada uma terminando com a suíte verde:
1. **Núcleo:** extrair do app Java o que é infraestrutura para um módulo `siafi-core` (Maven multi-módulo). Sem mudar comportamento.
2. **`siafi-dh`:** mover o `siafi-liq` para o módulo dele, usando o núcleo.
3. **`siafi-impostos`:** portar a conferência. Os testes do Python e as planilhas fictícias são a especificação.
4. **Menu:** a janela do app lista as automações. As regras de segurança e a sessão única vivem no núcleo.

**Portado em 14/10/2026 (`siafi-impostos`, só com telas fictícias):** planilha (POI), GERCOMP/Documento Hábil, Receita/Reinf, CONDH por credor, `incdh`, Principal Sem Orçamento, Pré-Doc de DARF, leitura do PDF (PDFBox), e os 4 cartões na tela Impostos. Faltam o teste real e o instalador novo (`docs/TESTES-PENDENTES.md`).

Decisões a tomar com o usuário antes da fase 1: nomes dos módulos e pacotes; biblioteca de planilha (Apache POI); como o menu convive com a janela única da etapa 5.

## 6. Riscos e cuidados
- **OneDrive e `worktree`:** a pasta é sincronizada entre computadores e o `.git` de um worktree guarda um caminho absoluto. Se o git disser `not a git repository`, rodar `git worktree repair`. Conferir `git status` antes de trabalhar depois de usar o outro computador.
- **Etapa 5 só no outro computador:** enquanto não for enviada ao GitHub, não existe cópia de segurança dela e eu não consigo simular a junção.
- **Teste real depois da reestruturação do Python:** o comportamento não muda, mas o SIAFI real só confirma depois de uma execução supervisionada.
- **Dados fictícios:** continua valendo a regra de não guardar CNPJ, CPF, nome ou token real no repositório.

## 7. Fase A concluída (2026-10-10, branch `arquitetura-core`)
Fases 0 a 5 do spec `docs/superpowers/specs/2026-10-10-arquitetura-core-design.md`.

- `siafi-core`: `core.conexao`, `core.navegacao` (Navegador, sessão, executor, `Permissions`), `core.seletores` (um arquivo por tela), `core.texto`, `core.calendario`, `core.telas` (leitores do CONNE e CONDH).
- `siafi-dh`: `dh` (pedido, observação, vencimento, `DhPermissions`), `dh.regras`, `dh.fluxo`, `dh.preenchimento`, `dh.ui`.
- `app`: `br.tesouraria.siafi.app.Main`, `app.ui.JanelaPrincipal`, `app.terminal` (comandos manuais de laboratório).
- Segurança: cada automação declara suas permissões (`Permissions`); os rótulos proibidos (Verificar Consistência, Salvar Rascunho, Registrar etc.) continuam valendo para todas e têm teste.
- Testes: 330 (core 64, dh 255, app 11). As 4 falhas da linha de base são só deste ambiente (Chrome com depuração remota). Testes que precisam das permissões da DH ficam em `siafi-dh/src/test` sob os nomes de pacote do núcleo; `NavegadorDeTeste` do núcleo recebe as permissões por parâmetro.
- Comando para rodar o Maven passando por todos os módulos mesmo com falhas de ambiente: `mvn test -Dmaven.test.failure.ignore=true`.
- **Pendente do usuário:** abrir a janela no Windows com o comando novo e fazer um teste supervisionado da DH (parando antes de registrar).
- **Próximo plano:** fases 6 a 8 (telas do GERCOMP/Documento Hábil em `core.telas` com espera de requisições A4J, porte dos impostos para Java com Apache POI, menu "Liquidações Automáticas").

## 8. Interface JavaFX (branch `interface-javafx`, 2026-10-10)
Spec `docs/superpowers/specs/2026-10-10-interface-javafx-design.md`.

- **Só o módulo `siafi-app` conhece JavaFX** (`br.tesouraria.siafi.app.ui.*`): `SiafiAutomationHubApplication`, `tema` (tokens, mola, movimento, CSS, Public Sans), `inicio` (menu) e `liquidacao` (trilho, etapas, painéis de pergunta). `siafi-core` e `siafi-dh` não usam Swing nem JavaFX; o `ArquiteturaTest` garante, e nenhum módulo usa mais Swing.
- **A lógica que era da `JanelaPrincipal`** está em `LiquidacaoController` (sem toolkit, testado com vista e operações falsas). `JanelaController` ganhou só `etapaAtual()`; as transições do fluxo verificado no SIAFI real não mudaram.
- **Perguntas** (origem, outro credor, avisos, confirmar Preencher, fechar com preenchimento em andamento) são painéis dentro da janela (`AvisoPanel`); fechar a janela responde Cancelar e libera a thread do SIAFI.
- **Testes de tela sem tela:** Monocle (ver `docs/javafx-spike.md`); as imagens de conferência vão para `target/visual/`.
- **Pendente do usuário (Windows):** abrir a janela com `.\mvnw.cmd -q -pl siafi-app -am test-compile exec:java`, percorrer as quatro etapas e fazer o teste real supervisionado da DH (parando no Pré-Doc, sem registrar). Só depois, junção na `main`.
- **Fora do escopo desta fatia:** voltar ao menu depois de abrir a Liquidação; fluxo do "Pagamento de Imposto"; `jpackage`; SQLite.

## 9. Correções da interface e próximas frentes (2026-10-10)
- Correções na `interface-javafx` (cartões do menu, volta à conexão, Chrome sem janela): `docs/interface-javafx-alteracoes.md`. Fora do escopo da seção 8, o botão *Menu inicial* já existe.
- O SIAFI fecha nos fins de semana: a `interface-javafx` só vai para a `main` depois do teste real da DH. As fases 6 a 8 da seção 7 e o `jpackage`/SQLite seguem em branches cortadas dela. Plano completo em `docs/proximas-frentes.md`.
- A branch `claude/siafi-tax-verification-script-0z275v` já tinha sido absorvida pela `main` (o script está em `scripts/`) e foi apagada em 2026-10-10.
