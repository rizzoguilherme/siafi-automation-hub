# Estado do projeto

**Leia este arquivo primeiro numa sessão nova**, depois o `CLAUDE.md` (especificação e regras de segurança; vale mais que este arquivo). Atualize ao fechar cada fase. Última atualização: 29/12/2026 (**a v5 está em branches, à espera do OK do usuário**; ver Branches). Antes, em 23/10/2026 (**a `main` passou a ser a v4**: Não Optante de material, Código DARF e Natureza no catálogo, trava de Optante e Não Optante, percentual em lista).

Repositório: https://github.com/rizzoguilherme/siafi-automation-hub

## Em uma frase
App desktop Windows em Java/JavaFX que preenche no SIAFI Web a inclusão de DH NP Optante (e Não Optante de material, ainda sem teste real) e **para no Pré-Doc** (Verificar Consistência, Salvar Rascunho e Registrar são sempre do usuário). A v1 (janela Swing) foi verificada no SIAFI real em 09/10/2026. Em 14/10/2026 a **interface JavaFX, o banco local SQLite (fases 1 a 3) e o pacote de distribuição entraram na `main`**, depois do teste real feito pelo usuário.

## O que fazer agora
**A `main` é a v4 desde 23/10/2026** (a v3, de 19/10/2026, fica na branch `v3` e na tag `v3.0`; a v4 acrescenta o Não Optante de material, o Código DARF e a Natureza no catálogo, a trava de Optante e Não Optante e o percentual em lista; banco na v7). O usuário testou no SIAFI real a leitura das NPs para o catálogo e as atualizações recentes (emitente, Pré-Doc, origem de outra NE) e aprovou. Roteiro do que ainda falta testar: `docs/TESTES-PENDENTES.md`. Trabalho novo parte da `main`.
1. **Liquidação (DH NP Optante):** `incdh` mais rápido, campo **UG da nota**, fluxo sem a aba Encargo, banco local com UG na chave da NE, emitente da linha de origem como texto, Pré-Doc que espera o botão habilitar, espera única de "pronto" antes de cada clique, origem de outra NE corrigida com aviso (decisão de 19/10/2026), botão **Tentar Novamente** (só para clique sem resposta; não reclica), botão **Registrar n° NP** no rodapé. Detalhes: `docs/alteracoes-liquidacao.md`.
2. **Impostos (`siafi-impostos`):** 4 cartões (Planilha, EFD-Reinf, DCTFWeb, Pagamento da DARF), Matriz e Secundária, troca de UG. Detalhes: `docs/alteracoes-impostos.md`.
3. **Banco local v4:** exportar e importar; catálogo de NPs com a coluna Optante (tabela em "DHs lançadas", contador ao vivo, "Continuar de onde parou"). Faça uma cópia do `dados.db` antes de abrir a v3 pela primeira vez. **Banco na v5** (classificação Optante ou Não Optante em cada DH lançada, para a sugestão do Não Optante): faça uma cópia do `dados.db` antes de abrir a v5 pela primeira vez; a migração só acrescenta a coluna `classificacao` e as DHs antigas ficam sem classificação (não são oferecidas ao Não Optante). **Banco na v6** (tipo de despesa de cada DH lançada, para o botão Usar): copie o `dados.db` antes de abrir a v6; só acrescenta a coluna `tipo`. **Banco na v7** (23/10/2026: Código DARF e Natureza de Rendimento da aba Dedução de cada NP Não Optante do catálogo, só para o botão Usar sugerir no Pedido): copie o `dados.db` antes de abrir a v7; só acrescenta as colunas `codigo_darf` e `natureza_rendimento`.
4. **Siafi Automation Hub:** nome novo, pacote `br.tesouraria.siafi`, zip de 115,8 MB, tema claro e escuro (`docs/renomeacao-2026-10-17.md`, `docs/jpackage-spike.md`). Pendência: abrir o zip no Windows (a primeira abertura copia os dados de `%LOCALAPPDATA%\siafi-liq`).
5. **NP Não Optante de material (30 e 52), 22/10/2026:** Tarefas 1 a 9 do plano (`docs/superpowers/plans/2026-10-22-nao-optante.md`) integradas à `main` na v4 (23/10/2026). Pedido com a caixa Não Optante e três campos (percentual, código, natureza); origem própria (`OrigemNaoOptanteRule`); aba Dedução, Pré-Doc da Dedução (Recurso 3) e Dados de Pagamento antes do Pré-Doc final. **Sem teste real ainda:** roteiro na seção G de `docs/TESTES-PENDENTES.md`. Não Optante de serviço (35, 39, 40) segue recusado (exige Detacustos). **Banco v5** (ver item 3): o Não Optante usa a classificação das DHs lançadas. **23/10/2026:** o catálogo lê a aba Dedução das NPs Não Optantes (Código DARF e Natureza, só leitura; as já catalogadas são completadas lendo só essa aba), o *Usar* sugere os dois no Pedido, e Código ou Natureza **vazios** valem o da NP de origem (só do mesmo CNPJ; senão para antes do `incdh`). Testes reais: itens 15 e 16 da seção G de `docs/TESTES-PENDENTES.md`. **Também 23/10/2026:** trava de Optante e Não Optante no Conferir (histórico do CNPJ contradiz a caixa: pergunta antes de ler o SIAFI) e percentual escolhido em lista (itens 17 e 18).
6. **Em aberto:** trocar as esperas fixas de 1,5 s de `sairDoCampo` (depende de teste); salvar a página do SIAFI depois do *Registrar* para conferir o seletor da mensagem; teste do Tentar Novamente com rede lenta; certificado institucional.

## Branches (29/12/2026)
Antes de uma versão nova entrar na `main`, a `main` atual é guardada numa branch `vN` e numa tag `vN.0`.

| Branch | Situação |
|---|---|
| `main` | **v4**, o produto atual (desde 23/10/2026). |
| `v4` e tag `v4.0` (`1930bc2`) | Cópia da `main` v4 como está em 29/12/2026, feita antes de a v5 entrar. **Backup:** não apagar. |
| `v3` e tag `v3.0` (`af853d7`) | A `main` anterior, a v3 encerrada em 23/10/2026. **Backup:** não apagar. |
| `v2` (`3ea471d`) | A `main` anterior (interface JavaFX + SQLite fases 1 a 3). **Backup:** não apagar. |
| `v1` e tag `v1.0` (`b1f937d`) | Manutenção da v1 (janela Swing). Só para correção da v1. |
| `melhorias/varios-pagamentos-virada-do-ano` (29/12/2026) | Impostos com mais de um pagamento no mês, aviso do ano da NE em janeiro, Ano da origem digitado no *Copiar de* e servidor MCP (`docs/mcp.md`). PR aberto, à espera do OK do usuário para entrar na `main`. Roteiro real: `docs/TESTES-PENDENTES.md`, seção H. |
| `melhorias/telas-v5` (29/12/2026) | Continua a branch de cima. Barra de conexão em todas as telas, tela Configurações, Impostos com só a etapa atual aberta, pendências no Início e busca e filtro em Documentos Lançados. Visual refeito, mais sóbrio (`docs/interface-javafx-alteracoes.md`). PR empilhado no anterior, à espera do OK do usuário. Com as duas na `main`, ela passa a ser a **v5**. |
| Demais (`main-paralela`, `interface-javafx`, `instalador-sqlite`, `impostos-java`, `arquitetura-core`, `claude/*`) | Já estão dentro da `main`; histórico. Podem ser apagadas pelo usuário (a nuvem não apaga branch). |

## Comandos essenciais
Windows (PowerShell, na raiz; na nuvem Linux, `sh ./mvnw` no lugar de `.\mvnw.cmd`). **No PowerShell, argumento com vírgula leva aspas:** `"-Pempacotar,instalador"`.
| O quê | Comando |
|---|---|
| Testes | `$env:PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD="1"; .\mvnw.cmd -q test` (sem saída = passou) |
| Abrir a janela | `.\mvnw.cmd -q -pl siafi-app -am test-compile exec:java` (não recompile com a janela aberta) |
| Pacote **recomendado** (zip, Java assinado, sem `.exe` nosso) | `.\mvnw.cmd -q -DskipTests "-Pdistribuir" "-Djre.zip=$jre" "-Djre.sha256=$soma" package -pl siafi-app -am` (precisa do zip do Temurin JRE para Windows x64; ver `docs/jpackage-spike.md`) |
| `app-image` (pasta com `.exe` do jpackage) | `.\mvnw.cmd -q -DskipTests -Pempacotar package -pl siafi-app -am` |
| Instalador `.exe` (precisa de WiX 3.14) | `.\mvnw.cmd -q -DskipTests "-Pempacotar,instalador" package -pl siafi-app -am` |

**Testes (22/10/2026, com `SIAFI_TESTE_CHROME` apontando para o Chromium):** `siafi-core` 335 (4 falhas de CDP, aceitas: `SessaoSiafiTest` 2 e `SiafiConnectionTest` 2, esperam 20 s o Chrome com depuração remota), `siafi-dh` 423 (1 ignorado: teste de diagnóstico, só com `-Ddiag=true`), `siafi-impostos` 414 (1 falha aceita: `DiagnosticoGuiaTest`) e `app` 374, sem erro. Todos os testes que abrem o Chrome rodaram (nenhum ignorado por falta da variável). As falhas de CDP só ocorrem na nuvem, não no Windows.

**Em andamento (29/12/2026):** mais de um pagamento de imposto no mesmo mês, ainda fora da `main` e **sem teste no SIAFI nem na Receita reais** (`docs/alteracoes-impostos.md`, última seção). Suíte no Linux sem Chrome: `siafi-core` 337 (226 pulados), `siafi-dh` 487 (192 pulados), `siafi-impostos` 437, `app` 384, sem falha.

## Verificado e não verificado
- **No SIAFI real:** só a v1 (etapas 1 a 5; `docs/etapa*-resultado.md`). **Interface JavaFX: nada ainda.** **SQLite fases 2 e 3 (13 e 14/10/2026, uso real do usuário):** apelido por CNPJ, descrição e último Valor a Liquidar lembrados, `dados.db` criado; lista "DHs lançadas"; aviso de NF já lançada (e outra data de emissão não avisa); recusa de NP fora do formato; dica da DH de origem (funciona e pula o CONDH, checando o CONNE); avisos claros do Conferir e do Preencher; ajustes de 14/10 (não registrada, Apagar, coluna Credor da NE, CNPJ sozinho) aprovados. Falta conferir só que o Conferir relê o valor do CONNE (a regra é por código e testada).
- **No Windows do usuário, sem SIAFI (10 e 11/10):** suíte inteira verde; janela abre; `dados.db` criado e driver nativo do SQLite carrega; perfil `instalador` gera e instala; **pacote `distribuir` abre e roda em dois computadores Windows 11 com Controle inteligente ativo** (incluindo atalhos e banco), desde que o zip seja desbloqueado.
- **Não verificado:** informar a NP e ver o aviso virar "DH registrada" (aprovado sem teste real); CNPJ sozinho com uma NE real; Apagar e Marcar não registrada com dados reais; gravação do nome do credor no Conferir real; computadores da TI com Kaspersky; Chrome vivo sem janela no Windows (roteiro 19); as pendências da v1 abaixo.

## Decisões e descobertas desta fase (onde ler)
- **Controle inteligente de aplicativos (Smart App Control, Windows 11) bloqueia o `.exe` do `jpackage`** (não assinado; sem botão "executar assim mesmo"). O certificado do token A3 não serve para assinar código (falta o uso `1.3.6.1.5.5.7.3.3`). Saída adotada: pacote `.zip` com **Java Temurin assinado** + `.cmd`, sem `.exe` nosso. Arquivos baixados (WhatsApp, e-mail) ganham a **marca de origem** e o Windows bloqueia o `.cmd`: desbloquear o zip antes de extrair, ou `Unblock-File`, ou entregar por pasta de rede ou pendrive. Detalhes: `docs/jpackage-spike.md` e o `LEIA-ME.txt` do pacote (`siafi-app/src/dist/`). **Caminho definitivo:** certificado institucional (perguntar à TI ou ao SERPRO), ainda aberto.
- **Teste que falhava só no Windows** (`CondhReaderTest.pesquisarPorCredor...`): o CSS das pastas `*_files` (fora do Git) escondia o botão. Corrigido bloqueando estilos no `NavegadorDeTeste`.
- **Interface JavaFX:** causas e correções (cartões do menu, "Voltar à conexão", Chrome sem janela) em `docs/interface-javafx-alteracoes.md`. Regra aprendida: largura de componente vem do pai, nunca do próprio conteúdo.
- **SQLite:** spec aprovada (`docs/superpowers/specs/2026-10-10-sqlite-design.md`). Decisões: importar substitui; NF "lançada" = chegou ao Pré-Doc, com marcador `não registrada` (antes `descartada`); lista simples sem filtros; um banco por conta do Windows; apelido sugerido pelo nome do favorecido **depois**. **Fases 1 a 3 feitas** (seções 9, 10 e 11 da spec): apelido por CNPJ, NE, subelemento com último Valor a Liquidar visto, nome do credor, dica da NE, DHs e NFs lançadas, aviso de NF já lançada (chave CNPJ + número + emissão), lista "DHs lançadas" (situações `preenchida`, `registrada`, `não registrada`; botões Informar NP, Marcar não registrada e Apagar; coluna Credor da NE), CNPJ sozinho pelo credor da NE lido no CONNE e sugestão da DH de origem com botão Usar. **O Valor a Liquidar nunca vem do banco.** **O banco está na versão 3** (migração automática; uma versão antiga da ferramenta recusa um banco já migrado). **A UG logada (cabeçalho do SIAFI, lida no Conferir) faz parte da chave da NE** (`ne` e `subelemento`: UG + número; `dh_lancada` guarda a UG): o mesmo número de NE em UGs diferentes são NEs diferentes. Linhas antigas ficam com UG vazia e são adotadas pela primeira UG que reler a mesma NE; antes do primeiro Conferir da sessão a UG é desconhecida e a dica da NE só aparece se ela existe em uma única UG. **Falta a fase 4:** exportar e importar (importar substitui, com backup).
- **Arquitetura:** `siafi-core` → `siafi-dh` → `siafi-app` (`docs/migracao-arquitetura.md`, `docs/arquitetura-decisoes.md`). Só o `siafi-app` conhece JavaFX e JDBC (`ArquiteturaTest`). A regra de negócio fala com portas (`br.tesouraria.siafi.dh.dados.CredorRepository`, `NeRepository` e `DhLancadaRepository`).

## Decisões de 11/10/2026 (organização do projeto)
- **A `main` passou a ser a v2 em 14/10/2026** (interface JavaFX + SQLite fases 1 a 3), após o teste real do usuário; a v1 Swing fica na branch `v1` e na tag `v1.0`.
- **Novo nome do projeto: `app-automacoes-siafi`** (o app reúne as automações do SIAFI da Tesouraria; "siafi-liq" era só a Liquidação). **Alcance decidido: só o nome visível** (repositório no GitHub, título da janela, nome do ZIP e do atalho, README e documentos), **sem** mexer em pacotes Java, `artifactId` Maven nem na pasta de dados `%LOCALAPPDATA%\siafi-liq` (para não perder o `dados.db`). **Melhoria futura registrada: renomear tudo de uma vez** (pacotes `siafiliq.*`, `artifactId`/`groupId`, pasta de dados com migração do `dados.db`, nome do ZIP/jpackage), numa fase própria, com a suíte verde e um passo de migração dos dados. **O renome visível ainda não foi feito.** **Atualização de 17/10/2026:** o usuário escolheu o nome **Siafi Automation Hub** e pediu a renomeação completa; feita na branch `claude/project-thread-va18en` (`docs/renomeacao-2026-10-17.md`).
- **Frentes que o usuário listou e ainda não foram feitas:** documentos de contexto na `main` (ponteiro v1/v2 para uma sessão nova não caçar pastas), scripts Python em `scripts/`, melhor organização das pastas do código, renome visível. Só a **análise e redução do ZIP** foi feita (abaixo).
- **ZIP: 287 MB → 103 MB medidos no Windows** (estimativa era 105): o perfil `distribuir` enxuga o driver do Playwright e o `sqlite-jdbc` para só o Windows. Mecanismo provado na nuvem com Linux (Playwright conecta e SQLite grava). **Ainda falta o usuário confirmar no pacote enxuto do Windows: abrir o app, o `dados.db` e o Abrir Chrome e Conectar** (só o tamanho foi informado). Detalhes: `docs/jpackage-spike.md`.

## Frentes abertas (plano em `docs/proximas-frentes.md`)
- **A. Instalador e SQLite:** pacote pronto e verificado (a redução do tamanho do ZIP falta conferir no Windows); falta a SQLite fase 4 (exportar e importar), ícone, reduzir o `driver-bundle` do Playwright (204 MB, só o do Windows) e a decisão sobre certificado institucional. Pendência de build: rodar o empacotamento duas vezes seguidas pode falhar ao apagar `siafi-app\target\empacotar\...` (arquivo preso, OneDrive ou antivírus) e deixar a pasta pela metade.
- **B. Impostos em Java (`siafi-impostos`):** **porte feito em 14/10/2026** (Planilha, EFD-Reinf, DCTFWeb manual e Guia → NP), só com telas fictícias; a tela é JavaFX (`app/ui/impostos`), com os avisos no painel da janela. No cartão 1: progresso e retomada, tabela ao vivo, tempo por NP, Interromper e Recomeçar imediato (15/10/2026); qualquer cartão pode ser iniciado com confirmação. Falta o teste real: `docs/TESTES-PENDENTES.md`, seção A. O Python em `scripts/` continua como laboratório e referência.
  - Cartão 1 (Planilha): progresso ao vivo (tabela, barra, etapa), `.progresso` com **Continuar de onde parou** / **Recomeçar do zero** e limite de 60 s por passo no SIAFI. Feito em 15/10/2026 e testado só com fakes; falta o teste real.

## Pendências da v1 (nada bloqueia o uso)
Sem verificação no SIAFI real:
- **Caso G:** depois de uma parada por aba extra (antes de qualquer escrita), o segundo Preencher ainda exigiu Nova DH; causa não achada. Contorno: fechar a aba extra e clicar em Nova DH. O item 15 do roteiro da interface verifica se a versão JavaFX já resolve.
- **Preencher com a janela do Chrome minimizada.**
- **Elementos 52 (DSP201; o usuário decidiu não testar) e 35/40.** O 39 passou.
- **Origem aceita numa página do CONDH que não é a 1 nem a última.**
- **AT0048 e ER0287** como modal.
- **Falha não explicada** "Perdi a conexão com a aba do SIAFI (PlaywrightException)", uma vez, depois do Confirmar do Principal Com Orçamento. Se voltar, copiar a linha completa.
- Aba em branco no Chrome da ferramenta é permitida; aba com página trava.
A ferramenta recusa, antes de abrir o SIAFI, NF emitida depois do ateste (ER0289).

## Regras de domínio confirmadas pelo usuário
- Observação: NFs separadas por **espaço** (`NF: 5070 5071`).
- A situação (DSP101 etc.) segue o tipo de despesa pelo elemento da natureza; o SIAFI não barra situação incompatível, então a conferência da ferramenta é a única barreira.
- "Tem contrato?" é **sempre NÃO**.
- Consulta no CONDH sem resultado pode mostrar AT0053 (tratado como "sem registros"); no CONNE o AT0053 para a ferramenta.
- Nunca clicar em Verificar Consistência, Salvar Rascunho ou Registrar. Nunca digitar nem guardar senha, PIN, certificado ou dado bancário.

## Como trabalhar aqui
- **Windows:** Java 21 (JDK 25 instalado), Maven Wrapper `.\mvnw.cmd`, PowerShell, caminhos absolutos, arquivos sem BOM. **Nuvem (Linux):** `sh ./mvnw`; Chrome para os testes via `SIAFI_TESTE_CHROME=/caminho/chrome` (como root, `--no-sandbox`); JavaFX roda sem tela (Monocle); a rede da nuvem bloqueia `adoptium.net`, `github.com` e a exclusão de branch (downloads grandes e exclusões de branch são feitos pelo usuário; a branch obsoleta `claude/siafi-tax-verification-script-0z275v` foi apagada por ele em 11/10/2026).
- **Diagnóstico de teste que falha só numa máquina:** o log do Playwright diz o motivo (o `Navegador` o resume). Escreva um teste de diagnóstico, gated por `-Ddiag=true`, que imprima a mensagem do `PlaywrightException`, a versão do Chrome e o elemento sob o ponto.
- **OneDrive atrapalha o Git e o Maven** (pastas `.git/objects` e `target` presas). Se o git pedir para apagar pastas, responder `n`; `git config gc.auto 0` evita. `git worktree repair` resolve `not a git repository`. Melhor: o projeto fora do OneDrive. `git status` antes de trabalhar.
- `gh` está em `C:\Users\SEU-USUARIO\AppData\Local\Microsoft\WinGet\Packages\GitHub.cli_Microsoft.Winget.Source_8wekyb3d8bbwe\bin\gh.exe` (pode não estar no PATH). Conta: `rizzoguilherme`.
- Telas reais, prints e mapas de sanitização **nunca** vão para o Git (`.gitignore` barra PNG e `*_files`). Antes de commitar tela nova, skill `sanitizar-telas-siafi`. Prints do SIAFI sem CPF, nome de servidor, CNPJ real nem barra de endereço.
- **Economia de contexto (medido em 11/10/2026):** o `CLAUDE.md` foi enxuto (20 KB para 11 KB; o texto removido está em `docs/referencia-claude-md.md`, sem alteração) e há um índice do código em `docs/INDICE.md`. Uma skill que mandava ler o índice antes de cada pergunta foi testada com agentes (5 perguntas, com e sem a skill) e **não reduziu tokens** (+1% a +4%, mesmo acerto): o custo de uma sessão é quase todo fixo (~60 mil tokens) e o `Grep` já acha o ponto rápido neste repositório. A skill foi removida. Prefira `Grep` + `Read` com `offset`/`limit`; arquivos acima de ~300 linhas (`Navegador.java`, `PreenchimentoDhService.java`) não se leem inteiros.
- Uma branch por fase; merge na `main` só com OK do usuário. Se algo não está no `CLAUDE.md`, perguntar em vez de assumir.
- O SIAFI só abre das 8h30 às 22h30; testes reais só com o usuário (token A3).

## Mapa de documentos
| Para quê | Arquivo |
|---|---|
| Regras e especificação | `CLAUDE.md` |
| Mapa do código (tarefas, classes, testes, recursos, documentos a evitar) | `docs/INDICE.md` (conferido por `python -I tools/indice.py verificar`) |
| Etapas de entrega 1 a 5, formulário, ideias da v2, pendências conhecidas (movidos do `CLAUDE.md`) | `docs/referencia-claude-md.md` |
| Como usar o app | `README.md` |
| Teste real da interface | `docs/interface-javafx-roteiro-teste-real.md` |
| Alterações e causas da interface | `docs/interface-javafx-alteracoes.md` |
| Pacote, WiX, assinatura, marca de origem | `docs/jpackage-spike.md` |
| Banco local (spec e progresso) | `docs/superpowers/specs/2026-10-10-sqlite-design.md` |
| Frentes A e B, regras de branch | `docs/proximas-frentes.md` |
| Arquitetura e decisões (D1 a D4) | `docs/arquitetura-decisoes.md`, `docs/migracao-arquitetura.md` |
| Resultados da etapa 4 e da fase 2 dos impostos | `docs/etapa4-resultado.md`, `docs/impostos-fase2-resultado.md` (as demais etapas da v1 estão em `docs/referencia-claude-md.md`) |
| Impostos (Java e Python) | `docs/alteracoes-impostos.md`, `docs/TESTES-PENDENTES.md`, `docs/superpowers/specs/2026-10-09-conferencia-impostos-design.md` |
| Renomeação de 17/10/2026 (de → para) | `docs/renomeacao-2026-10-17.md` |
| O que mudou na liquidação e nos impostos | `docs/alteracoes-liquidacao.md`, `docs/alteracoes-impostos.md` |
