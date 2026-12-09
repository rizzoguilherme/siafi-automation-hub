# Interface JavaFX com etapas guiadas: especificação

Data: 2026-10-10. Branch: `interface-javafx` (cortada da `main` em `b1f937d`). Subprojeto 1 de 3 (os outros: `jpackage` e SQLite, cada um com seu spec e seu plano).

## 1. Objetivo
Trocar a janela Swing por uma interface **JavaFX** com identidade visual inspirada no SIAFI Web (cores e gradientes), fluxo em **etapas guiadas** (Conectar → Pedido → Conferir → Preencher) e movimento discreto. A janela passa a ter dois menus iniciais: **Liquidação Automática** (a automação de DH NP Optante que já existe) e **Pagamento de Imposto** (cartão "em breve", sem fluxo nesta versão).

Quem usa: contadores não técnicos, em vários computadores Windows. O que importa: clareza do que a ferramenta está fazendo e do ponto em que parou, e nenhuma perda das regras de segurança do `CLAUDE.md`.

### Fora do escopo
- Porte da conferência de impostos para Java (fases 6 e 7 do spec `2026-10-10-arquitetura-core-design.md`). O menu "Pagamento de Imposto" só aparece.
- `jpackage` (subprojeto 2) e SQLite (subprojeto 3).
- Comercialização, login e licenças (em espera por decisão do usuário).
- Qualquer mudança no fluxo, nas regras de negócio, nas permissões ou nos seletores.

### Decisões do usuário (2026-10-10)
- JavaFX no lugar do Swing; opção **A** (JavaFX só no módulo `app`, CSS próprio com a paleta do SIAFI). *Ajuste do plano (2026-10-10):* as telas são montadas em código JavaFX, sem FXML, porque os testes consultam os nós diretamente e o FXML acrescentaria uma camada de reflexão e de arquivos sem ganho para telas deste tamanho; o usuário pode pedir FXML na revisão.
- Opção **B** de fluxo: etapas guiadas.
- Dois menus iniciais; "Pagamento de Imposto" como cartão "em breve".
- Todo o trabalho em branch própria; nada na `main` sem o OK do usuário. O fluxo da DH exige novo teste real supervisionado antes da junção.
- Skill de design: `frontend-design`. A skill `Barty-Bart/motion-graphics` foi avaliada e **não serve** para animar UI (gera vídeo B-roll); o movimento segue as regras do `frontend-design`.

## 2. Estado de partida (medido em 2026-10-10)
- UI atual em Swing: `app.ui.JanelaPrincipal` (319 linhas) e, em `automacao-dh`, `dh.ui` com `ControladorJanela` (232), `PainelFormulario` (175), `PainelResumo` (58), `PainelStatus` (77) e `DialogoOrigem` (87).
- `ControladorJanela` é uma máquina de estados **sem dependência de Swing** (`DESCONECTADA`, `CONECTANDO`, `CONECTADA`, `CONFERINDO`, `COM_RESUMO`, `PREENCHENDO`, `CONCLUIDA`, `PAROU`) e contém o fluxo verificado no SIAFI real.
- `DialogoOrigem` implementa `ConfirmadorOrigem` (em `dh.preenchimento`) usando `SwingUtilities.invokeAndWait` e `JOptionPane`; a `JanelaPrincipal` também usa `JOptionPane` (confirmação do Preencher e do fechamento).
- Toda chamada ao SIAFI passa por `ExecutorSiafi` (thread única); a janela só entrega tarefas e recebe resultados.
- JavaFX não está instalado neste ambiente de desenvolvimento (Linux, sem tela); o app roda no Windows.

## 3. Arquitetura

### 3.1 Fronteiras
- `siafi-core` e `automacao-dh` **não** dependem de `javax.swing` nem de `javafx`. O `ArquiteturaTest` ganha essa regra. Ao fim da migração, `javax.swing` também é proibido no `app`.
- JavaFX só no módulo `app`. Dependências OpenJFX 21 (`javafx-controls`, `javafx-fxml`) com a variante da plataforma; a classe de partida (`siafiliq.Main`) **não** estende `Application` (evita o erro "JavaFX runtime components are missing" ao rodar pelo classpath e pelo `jpackage`); ela chama `Application.launch` numa classe separada.
- Sai do projeto no fim: `JanelaPrincipal`, `PainelFormulario`, `PainelResumo`, `PainelStatus`, `DialogoOrigem`. Fica: `ControladorJanela` (renomeação opcional, sem mudar comportamento) e `ConfirmadorOrigem`.
- Pacotes novos no `app`: `app.ui.tema` (tokens de cor e tipografia, CSS, ajudantes de movimento), `app.ui.liquidacao` (as quatro etapas, o resumo e os avisos), `app.ui.imposto` (cartão "em breve"), `app.ui.inicio` (menu).

### 3.2 Etapas derivadas do estado
`ControladorJanela` ganha `etapaAtual()` (função pura sobre `Estado`), **sem alterar nenhuma transição**:

| Etapa | Estados |
|---|---|
| 1 Conectar | `DESCONECTADA`, `CONECTANDO` |
| 2 Pedido | `CONECTADA` |
| 3 Conferir | `CONFERINDO`, `COM_RESUMO` |
| 4 Preencher | `PREENCHENDO`, `CONCLUIDA`, `PAROU` |

Voltar de Conferir para Pedido continua sendo "editar o formulário" (`formularioMudou` apaga o resumo). Não há botão que pule etapa: Avançar só aparece quando `ControladorJanela` permite (`podeConferir`, `podePreencher`).

### 3.3 Telas
- **Início:** dois cartões, "Liquidação Automática" (abre o fluxo) e "Pagamento de Imposto" (desabilitado, com a legenda "Em breve"). Texto de cada cartão em uma frase do que a automação faz.
- **Fluxo de Liquidação Automática:** trilho de etapas no topo; um cartão de conteúdo por etapa; rodapé com Voltar e Avançar.
  - Conectar: Abrir Chrome, Conectar, mensagem de status (mesmo texto de hoje).
  - Pedido: o formulário atual (NE, CNPJ, apelido, ateste, NFs, subelemento opcional, DH de origem opcional, vencimento opcional, caixa Não Optante que recusa antes de abrir o SIAFI).
  - Conferir: resumo que aparece linha a linha enquanto o `Conferir` lê o SIAFI (só leitura).
  - Preencher: as 5 telas do incdh (`ControladorJanela.TELAS`) com o estado de cada uma (pendente, ok, aviso, parou); no fim, "Confira a tela e registre você mesmo" e o botão Nova DH.
- **Avisos e perguntas** viram painéis dentro da janela (sobreposição com o fundo escurecido), com os mesmos botões e textos de hoje: origem (Usar, próxima NP, Cancelar), autorização de outro credor, favorecido da NE diferente do CNPJ, Valor a Liquidar zerado, confirmação do Preencher e fechar a janela com trabalho em andamento. Fechar a janela com um painel aberto responde Cancelar e libera a thread do SIAFI.
- **Parada:** a etapa 4 mostra onde parou e o que o SIAFI respondeu (`ondeParou`, `respostaSiafi`), com destaque, e só oferece Nova DH depois de o usuário conferir o SIAFI (comportamento atual).

### 3.4 Segurança (inalterada, verificada por teste)
- Nenhum botão novo escreve no SIAFI; não existe botão para Verificar Consistência, Salvar Rascunho nem Registrar. Os textos da interface não sugerem que a ferramenta registra.
- Nada sensível é digitado ou guardado: senha, PIN, certificado e dados bancários continuam só exibidos quando já aparecem hoje.
- Log técnico sem CNPJ, valores, nomes nem dados bancários (a interface não loga dados do pedido).
- A janela da ferramenta **não** é aberta no Chrome da ferramenta (a regra de aba única continua valendo).

### 3.5 Threads
- SIAFI: só na thread do `ExecutorSiafi`. Interface: só na thread do JavaFX, via `Platform.runLater`.
- O `ConfirmadorOrigem` em JavaFX é chamado na thread do SIAFI: pede o painel à thread do JavaFX e **bloqueia** até a resposta (`CompletableFuture`), como o diálogo Swing faz hoje. Janela fechada ⇒ resposta Cancelar.
- Animação nunca decide nada: o estado muda na hora e a animação só acompanha; nenhuma ação é atrasada, repetida ou perdida por causa de animação.

## 4. Identidade visual

### 4.1 Cores (tokens)
Extraídas das telas salvas do SIAFI (`docs/telas-siafi/*.html`).

| Token | Valor | Uso |
|---|---|---|
| `marinho-profundo` | `#002b4a` | início do gradiente do cabeçalho, texto de maior contraste |
| `marinho` | `#14344f` | cabeçalho, títulos |
| `aco` | `#3d6689` | fim do gradiente, botões secundários, trilho vazio |
| `petroleo` | `#529cad` | trilho preenchido (início do gradiente), links |
| `petroleo-claro` | `#6badbd` | fim do gradiente do trilho, realces |
| `dourado` | `#e5c64f` | **único** destaque: etapa atual e botão principal |
| `dourado-claro` | `#f0e68c` | fundo do aviso |
| `papel` | `#f3f6f9` (cartões em `#ffffff`) | fundo da janela e dos cartões; contraste com `marinho` acima de AA |
| `ok` / `aviso` / `parou` | `#006400` / `#e5c64f` / `#8b0000` | estados das telas do incdh |

Gradientes: cabeçalho e cartão do menu (`marinho-profundo` → `aco`); trilho preenchido (`petroleo` → `petroleo-claro`). O dourado aparece em um lugar por tela. Toda cor de texto sobre fundo atende contraste AA.

### 4.2 Tipografia
**Public Sans** (OFL), embutida no app com o arquivo de licença. Uma família, pesos regular e negrito (Bold; o JavaFX não liga o SemiBold à mesma família); valores monetários alinhados à direita nas tabelas. Escala em px: 12, 14, 16, 20, 28.

### 4.3 O elemento marcante
O **trilho das etapas**: linha contínua que se enche com o gradiente petróleo; a bolha da etapa ativa (dourada) se expande ao avançar. O resto da interface é sóbrio: sem fileira de cartões idênticos, sem sombras decorativas repetidas.

## 5. Movimento
- Só em resposta a uma ação do usuário ou a uma mudança de estado: troca de etapa (conteúdo desliza 24 px e aparece, ~280 ms, curva de mola), enchimento do trilho, "pop" curto quando uma tela do incdh conclui, entrada do painel de aviso.
- A **parada** é calma: o trilho muda para `parou` numa única transição e a mensagem permanece. Sem tremida nem pulso.
- Durações: 120, 200 e 320 ms (tokens). `Interpolator` de mola próprio, em classe pura (`Mola`), testado sem tela.
- Pode ser desligado: variável de ambiente `SIAFI_SEM_ANIMACAO=1` e opção na janela; com isso, todas as transições viram troca instantânea.
- Sem animação de entrada em cada seção e sem efeito ao passar o mouse em cada cartão.

## 6. Testes e verificação
- Mantidos: todos os testes do `ControladorJanela` e do restante.
- Novos: `etapaAtual()` para cada estado; `Mola` (valor inicial, final, monotonicidade e ausência de oscilação excessiva); `ArquiteturaTest` (sem Swing/JavaFX em `siafi-core` e `automacao-dh`; sem Swing em nenhum módulo ao fim); teste de que nenhum texto da interface contém "Registrar" como ação da ferramenta.
- **Spike no início do plano:** verificar se o JavaFX roda sem tela neste ambiente (Monocle) e se é possível gerar imagens da janela (`Scene.snapshot`). Se sim, uso as imagens para autocrítica visual; se não, a verificação visual é do usuário no Windows, com prints.
- Verificação do usuário no Windows ao fim de cada fatia: a janela abre, as telas aparecem, a conexão funciona. Teste real supervisionado da DH (parando antes de registrar) antes da junção na `main`.

## 7. Fatias de entrega
Cada fatia termina com a suíte verde, commit e push na `interface-javafx`, e um comando para o usuário abrir a janela no Windows.
1. Base JavaFX: dependências, classe de partida, tema (tokens e CSS), menu com os dois cartões e navegação.
2. Etapas Conectar e Pedido (formulário completo).
3. Etapa Conferir e os painéis de aviso e de origem.
4. Etapa Preencher, parada, concluir e Nova DH.
5. Acabamento do movimento e da opção de desligar animação.
6. Remoção do Swing; `ArquiteturaTest` estrito; atualização do `CLAUDE.md` (Stack: Swing → JavaFX), do `README` e do `docs/ESTADO.md`.

## 8. Riscos
| Risco | Mitigação |
|---|---|
| JavaFX depende da plataforma (variantes por sistema no Maven) e este ambiente é Linux | build final e `jpackage` no Windows; as dependências usam a variante do sistema que compila; spike no início |
| Regressão no fluxo da DH ao trocar a tela | `ControladorJanela` e os fluxos ficam como estão; teste real supervisionado antes da `main` |
| Bloqueio da thread do SIAFI à espera do painel de aviso | resposta Cancelar ao fechar a janela; teste do `ConfirmadorOrigem` com resposta e com janela fechada |
| Animação atrapalhar ou mascarar um erro | estado independente da animação; parada sem animação enfeitada; opção de desligar |
| Visual não conferível aqui | spike de captura; senão prints do usuário no Windows ao fim de cada fatia |
| Fonte embutida | usar só Public Sans com licença OFL incluída nos recursos |

## 9. Critérios de pronto
- Janela JavaFX abre no Windows com os dois menus e o fluxo em quatro etapas; "Pagamento de Imposto" aparece como "em breve".
- Todo o comportamento do fluxo da DH igual ao anterior: a suíte tem o mesmo resultado (as 4 falhas de ambiente do `docs/migracao-baseline.md` continuam as únicas) mais os testes novos.
- Sem `javax.swing` em nenhum módulo; sem `javafx` em `siafi-core` e `automacao-dh`.
- Teste real supervisionado da DH aprovado pelo usuário; só então junção na `main`, com o OK dele.
