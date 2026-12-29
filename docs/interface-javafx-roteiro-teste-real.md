# Interface JavaFX: roteiro do teste real no Windows

Sem dado real neste arquivo (sem CNPJ, NE, DH ou valores). O SIAFI só abre das 8h30 às 22h30. **Sempre pare antes de Verificar Consistência, Salvar Rascunho e Registrar** (a ferramenta nunca clica neles) e descarte o rascunho no SIAFI no fim.

## 1. Preparar o computador (uma vez)
- Windows com **Java 21 ou mais novo** (`java -version` no PowerShell) e **Google Chrome**.
- **Git** instalado. A pasta do projeto é a que tem o arquivo `pom.xml` e o `mvnw.cmd` (a raiz, não a pasta `app`).
- Internet na primeira execução: o Maven baixa o JavaFX para Windows sozinho. Pode demorar alguns minutos.
- Token A3 funcionando, como no uso normal.

## 2. Trazer o código da branch
No PowerShell, **dentro da pasta do projeto**:
```
git status
git fetch origin
git switch interface-javafx
git pull
```
Se o `git status` mostrar alterações suas não salvas, **pare** e me avise antes do `git switch`. Se a pasta está no OneDrive e o git disser `not a git repository`, rode `git worktree repair`.

## 3. Abrir a janela
Ainda na pasta do projeto:
```
.\mvnw.cmd -q -pl siafi-app -am test-compile exec:java
```
A janela "Siafi Automation Hub" abre com o menu. Para fechar, use o X da janela. **Não recompile com a janela aberta.**

Se aparecer erro de Maven ou Java, copie a mensagem inteira (sem dados reais) e me mande.

## 4. O que conferir
Marque cada item. Para qualquer "não", pare e anote o passo e a mensagem.

### 4.1 Visual e navegação (não toca o SIAFI)
| # | Passo | O que conferir |
|---|---|---|
| 1 | Abrir a janela. | Menu com dois cartões: **Liquidação Automática** (azul, botão "Abrir") e **Pagamento de Imposto** (branco, "Em breve", sem clique). O texto está legível. |
| 2 | Clicar em Liquidação Automática. | Aparece o trilho com 4 etapas (1 Conectar em dourado), o aviso de aba única e o botão Conectar. O Abrir Chrome fica na barra do topo, em todas as telas. No cabeçalho aparece **Menu inicial**. |
| 3 | Clicar em Menu inicial e depois em Liquidação Automática de novo. | Volta ao menu (o botão some) e reabre a Liquidação como estava. |
| 4 | Em Configurações, marcar "Reduzir animações" e trocar de tela. | As trocas ficam instantâneas. Desmarcar: voltam a deslizar suavemente. |

### 4.2 Conexão e fluxo (toca o SIAFI só para ler até o passo 9)
| # | Passo | O que conferir |
|---|---|---|
| 5 | Sem o Chrome da ferramenta aberto, clicar em Conectar. | Mensagem vermelha "PAROU: O Chrome da ferramenta não está aberto...". Continua na etapa 1. |
| 6 | Abrir Chrome (barra do topo). | Enquanto abre, Abrir Chrome, Conectar e **Menu inicial** ficam desabilitados; clicar rápido duas vezes **não** abre duas janelas. Faça login com o token e abra o SIAFI. |
| 7 | Conectar. | "Conectado. Página: ..." e a janela passa sozinha para a etapa 2 (Pedido). Durante o Conectar o Menu inicial fica desabilitado. |
| 8 | Preencher NE de consumo, CNPJ, apelido, ateste e uma NF; DH de origem vazia; Conferir. | Aparece a pergunta de origem (Usar, Tentar a próxima NP, Cancelar) por cima da janela, com o fundo escurecido; Tab não alcança os botões de trás. Etapa 3 mostra o resumo aparecendo linha a linha. |
| 9 | Usar. Depois, em "Voltar" na etapa 3. | O resumo aparece com NE, tipo/situação, origem, soma, vencimento, `NF.número.APELIDO` e Observação. Voltar leva ao Pedido e o resumo some. |

### 4.3 Preencher (escreve no SIAFI; pare no Pré-Doc)
| # | Passo | O que conferir |
|---|---|---|
| 10 | Conferir de novo e clicar em Preencher. | Pergunta "A ferramenta vai escrever no SIAFI e parar no Pré-Doc..."; OK segue, Cancelar não faz nada. |
| 11 | Acompanhar a etapa 4. | As 5 telas passam a "Ok" (ou "Aviso") uma a uma; no fim: "PAROU AQUI. Confira a tela e clique você mesmo em Verificar Consistência e Registrar." **Nada** foi clicado em Verificar, Salvar ou Registrar. |
| 12 | Durante o Preencher, tentar fechar a janela pelo X. | Pergunta "Há um preenchimento em andamento... Fechar mesmo assim?". Responder **Cancelar**. O botão Menu inicial fica desabilitado durante o Preencher. |
| 13 | Terminado, conferir o Pré-Doc no SIAFI e **descartar o rascunho**. Na janela, clicar em Nova DH. | Volta à etapa 2 com o formulário limpo. |

### 4.4 Paradas (a mensagem tem de aparecer em qualquer etapa)
| # | Passo | O que conferir |
|---|---|---|
| 14 | Informar um subelemento errado e Conferir. | Faixa vermelha **acima do formulário** (etapa 2) com "PAROU: ..." e o que o SIAFI respondeu. O formulário continua editável; corrigir e Conferir de novo, sem Nova DH. |
| 15 | Abrir uma segunda aba com página no Chrome da ferramenta e clicar em Preencher. | A ferramenta para **antes de escrever**: faixa vermelha na etapa 3 dizendo que há outra aba. Fechar a aba e clicar em Preencher de novo (esse era o caso G, que falhou na versão Swing: anote se agora funciona sem Nova DH). |
| 16 | Marcar Não Optante e Conferir. | Recusa sem abrir o SIAFI, com a mensagem na etapa 2. |
| 17 | Fechar o Chrome da ferramenta e clicar em Conferir. | Volta à etapa 1 com "PAROU: ... Clique em Abrir Chrome e depois em Conectar. O que você digitou foi mantido." O que você digitou continua no formulário. |

### 4.5 Correções de 10/10/2026 (conexão e menu)
| # | Passo | O que conferir |
|---|---|---|
| 18 | Etapa 2 (Pedido) com a Conexão feita: olhar o rodapé e clicar em **Voltar à conexão**. | O botão aparece na etapa 2 e no resumo (etapa 3), e não durante Conferir, Preencher ou parada. Leva à etapa 1 com o texto "O que você digitou foi mantido"; o formulário continua preenchido; Conectar de novo volta à etapa 2. |
| 19 | Conectado, fechar **a janela** do Chrome da ferramenta (sem querer). Clicar em Abrir Chrome (e depois Conectar). | Abre uma janela nova do Chrome da ferramenta, sem pedir para fechar nada e sem dizer só "já está aberto". Anote se o processo `chrome.exe` do perfil da ferramenta continuava vivo no Gerenciador de Tarefas antes do clique (confirma a hipótese do Chrome sem janela). |
| 20 | Conectado, fechar o Chrome da ferramenta e clicar em Conferir. | Aviso **no rodapé**, em vermelho, dizendo que a ferramenta não está conectada ao Chrome, e a janela volta à etapa 1. Ao conectar de novo, o aviso do rodapé some. |
| 21 | Abrir o menu várias vezes (abrir a janela, *Menu inicial*, abrir a Liquidação de novo); maximizar e voltar ao tamanho normal. | Os dois cartões ficam parados, lado a lado e com a mesma largura. Depois de maximizar e diminuir, voltam ao tamanho original. |

### 4.6 Dados locais (SQLite; só na branch `instalador-sqlite`, depois de um Conferir real)
| # | Passo | O que conferir |
|---|---|---|
| 22 | Conferir uma NE com sucesso. Depois **Nova DH** e digitar a mesma NE (`333`, `NE333` ou `2026NE000333`). | Aparece uma dica abaixo do formulário: "Descrição lembrada (lida em ...): ... \| Último Valor a Liquidar visto: R$ ... em ... (o Conferir relê o CONNE)". A descrição bate com a do CONNE. |
| 23 | Em **Nova DH**, digitar o mesmo CNPJ do passo anterior, com o campo Apelido vazio. | O apelido volta sozinho. Se digitar outro apelido antes, ele **não** é sobrescrito. |
| 24 | Digitar uma NE nunca conferida. | Nenhuma dica aparece e nada quebra. |
| 25 | Conferir de novo a mesma NE depois de o saldo mudar. | O Valor a Liquidar do resumo é o **lido agora** no CONNE (nunca o do banco); a dica passa a mostrar o novo valor e a nova data. |

## 5. Como me mandar o resultado
Escreva "passou" ou "falhou" para cada número, com o texto da mensagem quando falhar. Se mandar prints, **não** podem ter CPF, nome de servidor, CNPJ real nem a barra de endereço.
