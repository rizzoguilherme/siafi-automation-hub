# Impostos, cartão 1 (Planilha): progresso visível, tabela ao vivo e retomada

Data: 2026-10-15 · Branch: `claude/python-tax-script-phase-2-3ixqy3` · Código: `automacao-impostos` (conferência e estado) e `app/ui/impostos` (tela JavaFX).

## Problema (relato do usuário, 15/10/2026)
1. O usuário não vê em que etapa o cartão 1 está.
2. Não vê a planilha sendo preenchida.
3. Se o SIAFI demora e a leitura para, tudo o que já foi lido se perde e ele recomeça do zero.

## Causas no código
- `ConferenciaImpostos.executar` já avisa ("Lendo a NP 123 (4 de 18)"), mas o aviso só vai para `EstadoImpostos.resumo`. O cartão só é redesenhado quando muda de situação, então o texto não atualiza durante a leitura.
- Tudo fica em memória; `PlanilhaImpostos.gravarConferido` só roda no fim. Qualquer `ParouNoSiafi` no meio joga fora as NPs já lidas.
- A sessão do SIAFI dos Impostos abre com limite de 15 s por passo (`Aplicacao.executor()`), curto para o GERCOMP e o Documento Hábil em horário de pico.

## Decisões do usuário
- **Prévia:** tabela ao vivo no app (não um `.xlsx` à parte). O `- conferido.xlsx` continua sendo gravado só no fim, como hoje.
- **Retomada:** botão do usuário, nunca automática (regra de segurança: a ferramenta não tenta de novo sozinha).

## Desenho

### 1. Andamento estruturado
Uma interface `Andamento` (módulo `automacao-impostos`, sem toolkit) substitui o `Consumer<String>` de `ConferenciaImpostos.executar`:
- `etapa(String texto)`: "Abrindo o GERCOMP", "Lendo as deduções da NP 123", "Aguardando o SIAFI há 20 s".
- `total(int nps)`: quantas NPs serão lidas (depois da pesquisa do GERCOMP).
- `npLida(NpLida)`: `np`, `ano`, `favorecido` (nome da planilha, quando houver), `valorCentavos` e `situacao` (CONFERE, DIVERGE, OUTRO_ANO) com `motivo` ("NP ausente na planilha" é DIVERGE). Só dados que já aparecem no resumo; nada de dado bancário.
- A sobrecarga com `Consumer<String>` continua (adaptada), para não quebrar os testes atuais.

`EstadoImpostos` guarda, para o cartão 1, a etapa, o total, as linhas lidas e o tempo desde o último evento. Cada evento chama o mesmo gancho que o controlador já usa (`aoMudar`), e a tela redesenha na thread dela. A espera ("aguardando há N s") vem de um relógio na tela, sem evento novo.

### 2. Tela (JavaFX, `CartaoImpostos` / novo `PainelPlanilha`)
Enquanto o cartão 1 roda: barra de progresso "NP 4 de 18", rótulo da etapa e uma `TableView` com uma linha por NP lida (NP, ano, favorecido, valor, ✓/✗, motivo). Linhas ✗ em destaque (classe de estilo de erro já existente). Ao fim, a tabela fica visível junto do resumo. A tabela é só da sessão: some ao fechar o app.

### 3. Progresso gravado e retomada
- Depois de cada NP lida, a ferramenta grava `<planilha>.progresso` ao lado da planilha, em texto simples escrito por ela mesma (sem dependência nova), com gravação em arquivo temporário e renomeação (nunca deixa arquivo pela metade).
- Conteúdo: versão do formato, caminho e tamanho da planilha, dia de vencimento, os períodos de pagamento e vencimento usados e, por NP lida, os dados que hoje ficam em memória (deduções, códigos, recolhedores, registros do Reinf, flags de DAR, mista e vários recolhedores). É dado do usuário e fica só no computador dele; nada vai para o log técnico.
- Numa parada, o cartão mostra "Parou na NP 17 de 18 (16 já lidas)" e dois botões:
  - **Continuar de onde parou:** refaz a abertura do GERCOMP, os filtros e a pesquisa (leitura, sem custo) e lê só as NPs que não estão no arquivo; depois compara e grava como hoje.
  - **Recomeçar do zero:** apaga o `.progresso` e começa de novo.
- O arquivo só vale se a planilha (caminho e tamanho), o dia de vencimento e os dois períodos forem os mesmos. Outro dia ou outra planilha: descarta e avisa o motivo ("o período mudou desde a última leitura").
- Terminou com sucesso: apaga o `.progresso`. Arquivo ilegível ou de versão antiga: descarta e avisa, nunca trava.
- Fechou o app no meio: o `.progresso` continua lá; ao escolher a mesma planilha, o cartão oferece "Continuar" em vez de "Iniciar".

### 4. SIAFI lento
A sessão dos Impostos passa a abrir com limite maior por passo (60 s em vez de 15 s), só nos Impostos; a Liquidação continua como está. Enquanto espera, o cartão mostra "Aguardando o SIAFI há N s". Esperar mais não é tentar de novo; se estourar o limite, é parada como hoje, agora sem perder o progresso.

## Regras de segurança (inalteradas)
Cartão 1 só lê o SIAFI. Nenhum clique novo no SIAFI: a retomada reexecuta apenas Pesquisar e a abertura de NP que a conferência já faz. A retomada é sempre pedida pelo usuário. Log técnico sem CNPJ, valores nem nomes (a tabela e o `.progresso` não vão para o log).

## Fora do escopo
Prévia em `.xlsx` à parte; retomada do cartão 2 (Reinf, que já tem "começar no beneficiário N"); mudar regras de conferência; mover o limite de 15 s da Liquidação.

## Testes
- `ConferenciaImpostos`: com `Gercomp`/`DocumentoHabil` falsos, falha na NP N e retomada lê só as restantes e dá o mesmo `Resumo` de uma execução sem falha; eventos `etapa/total/npLida` na ordem esperada.
- `ProgressoConferencia` (novo): gravar e ler de volta; arquivo de outra planilha, outro dia de vencimento ou outro período é descartado com motivo; arquivo corrompido ou de versão desconhecida é descartado; gravação atômica.
- `EstadoImpostos`/`ControladorImpostos`: eventos viram estado e chamam `aoMudar`; parada preserva o progresso; "Continuar" e "Recomeçar do zero".
- Tela (`TelaImpostosTest`): barra e etapa mudam com os eventos; a tabela ganha uma linha por NP; os dois botões aparecem só na parada e chamam o controlador; nenhum rótulo proibido.
- Limite da sessão dos Impostos maior que o da Liquidação (teste em `Aplicacao`/`PermissoesImpostos`, sem Chrome).

## Riscos
- Os dados da NP lida precisam ser serializáveis por completo; se faltar algum campo no arquivo, a comparação final diverge da execução sem retomada. O teste "retomada dá o mesmo Resumo" cobre isso.
- A lista do GERCOMP pode mudar entre a parada e a retomada (NP nova); o `.progresso` guarda os índices só por NP e ano, e a retomada relê a lista inteira antes de decidir o que falta.
- Sem teste real ainda: o SIAFI real pode ter outras latências; o limite de 60 s é uma estimativa a confirmar no teste real (`docs/TESTES-PENDENTES.md`).
