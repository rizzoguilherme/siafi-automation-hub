# Etapa 5: interface (janela única que substitui o terminal), design

Data: 08/10/2026. Estado: **desenho aprovado pelo usuário em conversa (seções 1 a 3); aguardando revisão desta spec escrita**. Sem código ainda. Branch `etapa5-interface`, criada a partir da `etapa4-fluxo-cnpj` (commit `d771e28`).

## Objetivo

Uma janela Swing, para contadores não técnicos, que faz o que hoje o `PreenchimentoManual` faz pelo terminal: receber os dados da DH, conferir (somente leitura), mostrar um resumo e só então preencher o `incdh`, parando antes de Verificar Consistência, Salvar Rascunho e Registrar. Nenhuma regra de negócio nova e nenhum caminho novo de escrita no SIAFI.

## Decisões do usuário (brainstorming de 08/10/2026)

- **Primeira versão substitui o terminal, sem SQLite.** Todos os campos (inclusive o apelido) são digitados a cada uso. Cache de NEs e credores, apelido lembrado por CNPJ e lista das DHs da sessão ficam para a etapa seguinte.
- **DH de origem opcional.** Campo vazio busca a origem pelo CNPJ (como o `-` do terminal hoje); preenchido usa o modo mesma NE da etapa 3.
- **Uma janela só.** Barra de conexão no topo (Abrir Chrome, Conectar) e o formulário embaixo, liberado depois de conectado.
- **Conferir, depois Preencher.** O botão Conferir só lê (CONNE, tipo de despesa, origem) e mostra o resumo; o Preencher só habilita depois dele e só escreve no SIAFI com o resumo à vista.
- **Abordagem A.** A lógica que hoje está dentro de `PreenchimentoManual.main` sai para uma classe sem interface, usada pelo terminal e pela janela.
- **Sessão aberta durante o uso**, aberta ao conectar e reaberta se cair, com checagem de que está viva antes de cada uso.
- Regras de segurança do `CLAUDE.md` valem sem mudança: nunca clicar em Verificar Consistência, Salvar Rascunho nem Registrar; nunca digitar nem guardar senha, PIN, certificado ou dado bancário; qualquer divergência para, sem repetir sozinha.

## Componentes

### Pacote novo `siafiliq.fluxo` (sem nenhuma classe de tela)

| Peça | Responsabilidade |
|---|---|
| `EntradaDh` | Record com o que o usuário digita: NE (texto), DH de origem (opcional), CNPJ, apelido, subelemento, vencimento (opcional), ateste e lista de NFs. Valida o que dá para validar sem abrir o SIAFI (hoje o `validarAntesDeConectar`): NE nos formatos aceitos, subelemento só dígitos, apelido dentro do limite, NFs e datas bem formadas. |
| `FluxoDh` | `conferir(entrada, confirmador)` lê o CONNE (descrição, subelemento, natureza), confere o subelemento, descobre o tipo de despesa, acha a origem e devolve um `Resumo`; não escreve nada no SIAFI. `preencher(resumo, observador)` chama `PreenchedorDh.preencherTudo` e entrega cada `ResultadoTela` ao observador à medida que sai. |
| `Resumo` | Pedido pronto (`PedidoDh`), tipo e situação, origem (e se é de outro credor), avisos, soma das NFs, vencimento, `NF.número.APELIDO` e Observação. |
| `ConfirmadorOrigem` | Interface com a decisão sobre uma origem encontrada: Usar, Tentar a próxima NP ou Cancelar. É onde terminal e janela se diferenciam. Cancelar interrompe o `conferir` sem preencher nada. |
| `ExecutorSiafi` | Uma única thread que guarda a `SessaoSiafi` e executa todas as chamadas ao SIAFI. O Playwright não é thread-safe: a janela entrega a tarefa e recebe o resultado por callback. Se o confirmador da janela precisar perguntar, a thread do SIAFI espera a resposta sem fechar a sessão. |

### Pacote `siafiliq.ui`

| Peça | Responsabilidade |
|---|---|
| `JanelaPrincipal` | Substitui a `JanelaConexao` como janela inicial. Barra de conexão (reaproveita o `ControladorConexao`) e as três áreas abaixo. Mostra o aviso de aba única de forma fixa. |
| `PainelFormulario` | Campos e tabela de NFs; botões Conferir e Preencher. |
| `PainelResumo` | Mostra o `Resumo` depois do Conferir, somente leitura. |
| `PainelStatus` | Uma linha por tela do `incdh` (Copiar de, Dados Básicos, Principal Com Orçamento, Dados de Pagamento, Pré-Doc) com ok, aviso ou parou, e o texto do SIAFI quando parar. |
| `ControladorJanela` | **Sem nenhuma classe de Swing.** Mantém o estado (quais botões estão habilitados, quando o resumo é invalidado, qual tela está em andamento). Os painéis só repassam eventos e desenham o que ele manda. |

### O que muda no que já existe

- `PreenchimentoManual` vira uma casca fina: lê os argumentos, monta a `EntradaDh`, chama o `FluxoDh` com o confirmador do console e imprime. Continua sendo o plano B e a forma de testar no real. O formato dos argumentos não muda.
- `BuscaDeOrigem` passa a receber o `ConfirmadorOrigem` no lugar do `Predicate<Origem>` atual (a terceira saída, Cancelar, não cabe num booleano). A lógica de busca não muda.
- `Main` abre a `JanelaPrincipal`.
- **Não mudam:** `PreenchedorDh`, `Navegador`, as regras e os seletores.

## Fluxo da janela

1. **Desconectada.** Só a barra de conexão está ativa; o formulário fica bloqueado.
2. **Conectada.** A sessão abre na thread do SIAFI e o formulário é liberado.
3. **Conferir.** Faz só a leitura. Entrada inválida é recusada na própria janela, com a mensagem no campo, antes de abrir o SIAFI. Origem por CNPJ abre o diálogo de origem.
4. **Resumo.** O `PainelResumo` mostra o `Resumo`. O Preencher só habilita aqui. Qualquer mudança no formulário apaga o resumo e volta ao passo 3.
5. **Preencher.** Pede uma última confirmação ("a ferramenta vai escrever no SIAFI e parar no Pré-Doc"). O `PainelStatus` marca cada tela conforme termina.
6. **Concluído.** Mensagem fixa: "Confira a tela e clique você mesmo em Verificar Consistência e Registrar." A janela nunca tem um botão que faça isso.

### Diálogo de origem

Mostra o número da NP, os avisos acumulados (recusadas pela regra ou por você) e, em destaque, se a NP é de outro credor ("favorecido e dados bancários virão dele; a ferramenta vai parar no Pré-Doc"). Botões: Usar, Tentar a próxima NP e Cancelar. O terminal oferece as mesmas três saídas. Cancelar encerra com "nada foi preenchido".

### Parada

Um `ParouNoSiafi` vira um painel vermelho com dois campos fixos, "onde parou" e "o que o SIAFI respondeu" (os mesmos do terminal), e a tela onde parou fica marcada no `PainelStatus`. Conferir e Preencher ficam bloqueados; o único caminho é o usuário conferir o SIAFI e clicar em "Nova DH". Nada é repetido sozinho. Erro inesperado mostra uma mensagem curta e grava no log técnico (`LogErros`), sem CNPJ, valores nem dados bancários.

### Durante uma tarefa

Os botões ficam desabilitados e há um indicador de espera. Fechar a janela com um preenchimento em andamento pede confirmação, porque fechar no meio pode deixar um rascunho aberto no SIAFI. Não há botão Cancelar durante o Preencher (ele só termina no Pré-Doc); o Conferir pode ser cancelado pelo diálogo de origem.

## Testes

- **`EntradaDh`:** unidade, uma por validação (NE em cada formato, subelemento só dígitos, apelido maior que o limite, NF mal formada, data inválida). A maior parte já existe no `PreenchimentoManualTest` e migra para cá.
- **`FluxoDh.conferir`:** Chrome headless com as telas fictícias já usadas nos outros testes. Cobre resumo montado, subelemento divergente, tipo não suportado, origem por CNPJ com Usar, Tentar a próxima e Cancelar, e origem de outro credor.
- **`FluxoDh.preencher`:** reaproveita os testes de fluxo completo existentes; confere que o observador recebe as cinco telas em ordem e que uma parada interrompe tudo.
- **`ExecutorSiafi`:** todas as tarefas rodam na mesma thread; uma exceção chega ao chamador sem derrubar a thread; fechar encerra a sessão.
- **`ControladorJanela`:** unidade, sem tela (botões habilitados em cada estado, invalidação do resumo, bloqueio após parada, confirmação ao fechar no meio de um preenchimento).
- **Painéis Swing:** finos, sem lógica; conferidos por você na prática (Swing não se testa de forma confiável sem tela).
- **Terminal:** continua passando pelos testes atuais. A suíte inteira fica verde a cada passo da refatoração.
- **Teste real:** `docs/etapa5-roteiro.md`, com o passo a passo na janela (conectar, conferir, preencher, forçar uma parada, fechar no meio) e o que conferir em cada passo. Os testes reais são do usuário, sempre parando antes de salvar.

## Ordem de trabalho

1. Refatoração: `EntradaDh`, `Resumo`, `FluxoDh`, `ConfirmadorOrigem`; terminal como casca. Suíte verde.
2. `ExecutorSiafi`.
3. `ControladorJanela`, painéis, `JanelaPrincipal`, `Main` e o roteiro de teste real.

## Fora desta etapa

SQLite (cache de NEs, credores, apelido por CNPJ, NFs duplicadas, lista das DHs da sessão), instalador com `jpackage`, extensão de navegador, leitura do número da NP depois do registro e "atualizar índice", Não Optante, NE com mais de um subelemento.

## Riscos e dúvidas em aberto

- **Thread única e diálogo:** o confirmador da janela roda na thread do SIAFI e precisa bloquear esperando a tela. Exige cuidado para não travar a interface (a pergunta vai à thread de Swing e a resposta volta por um `CompletableFuture`).
- **Sessão que cai:** a checagem antes de cada uso reabre a sessão; se a reabertura falhar, a janela volta ao estado Desconectada com a mensagem.
- **Etapa 4 ainda tem testes reais pendentes** (elemento 52/35/39/40, duas NFs, origem de outro credor, paginação). A interface só chama o que já existe; qualquer ajuste decorrente desses testes entra por rebase da `etapa4-fluxo-cnpj`.
