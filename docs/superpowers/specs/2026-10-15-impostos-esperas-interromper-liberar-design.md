# Impostos: esperas mais curtas, tempo por NP, Interromper, Recomeçar imediato e cartões liberados com confirmação

Data: 2026-10-15 · Branch: `claude/python-tax-script-phase-2-3ixqy3` · Continua `2026-10-15-impostos-planilha-progresso-design.md` (que fica valendo, exceto o limite de 60 s, que este spec troca por 30 s).

## Origem (primeiro teste real do usuário, 15/10/2026)
1. A leitura leva ~15 s por NP e o usuário quer medir e controlar o tempo.
2. A etapa "Abrindo o GERCOMP e pesquisando as deduções." aparece duas vezes no cartão.
3. Se o campo de comando do SIAFI não está na tela, o app ainda espera o limite inteiro (60 s) antes de avisar.
4. O usuário saiu para o painel do usuário no meio da conferência e o app esperou ~74 s.
5. "Recomeçar do zero" não zera a tela de imediato: a tabela continua visível até o usuário clicar em Iniciar.
6. Não existe botão para interromper a execução da planilha.
7. Para fazer o EFD-Reinf em outro dia, o app exige ter concluído o cartão 1 na mesma sessão, sem NP divergente.

## Decisões do usuário
- **Recomeçar do zero:** limpa na hora tudo o que a tela mostra do cartão 1 (tabela, barra, etapa, avisos) e apaga o arquivo de progresso. Iniciar continua sendo um clique do usuário.
- **Cartões:** qualquer cartão pode ser iniciado, com confirmação explícita quando o anterior não foi concluído na sessão.

## Desenho

### 1. Esperas
- **Pré-checagem rápida:** antes do primeiro passo da conferência, `TelaGercomp.irPara` confere em até 3 s se o campo de comando do SIAFI (`menu.comando`) está visível. Se não estiver, para com `ParouNoSiafi`: "o SIAFI não está na tela inicial (campo de comando); volte à tela inicial e clique em Continuar". O progresso gravado continua valendo. O novo método do `Navegador` (`existeAgora(chave, Duration)`, ou o `aguardarVisivel` já existente com espera curta) vale para qualquer tela e não muda o comportamento da Liquidação.
- **Limite por passo dos Impostos: 30 s** (`Aplicacao.limiteDaSessao`, antes 60 s; a Liquidação continua com 15 s). A espera longa fica só nos passos que realmente demoram (Pesquisar, abrir NP, redesenho A4J).
- **Teto até o primeiro aviso:** em `irPara` + pré-checagem, o pior caso passa de ~74 s para no máximo ~35 s.

### 2. Tempo por NP e texto
- A conferência cronometra, com `System.nanoTime`, cada NP lida no SIAFI e suas etapas (abrir NP, aba Dedução, Pré-Doc, voltar). `Andamento.NpLida` ganha `duracaoMs` (0 para NP reaproveitada da retomada). `Andamento` ganha o evento `tempos(Map<String, Long> msPorEtapa)` ao fim de cada NP lida.
- `AndamentoPlanilha` acumula `somaMs` e `lidasNaExecucao` (só NPs lidas no SIAFI nesta execução). A tela mostra "média 14 s/NP, faltam ~3 min 10 s" quando há pelo menos 1 NP lida nesta execução (estimativa = faltam × média).
- O resumo final do cartão traz tempo total, média por NP e as 3 etapas mais lentas. Só na tela, nunca no log técnico e sem dado sensível.
- **Texto repetido:** `AcaoPlanilha` deixa de copiar o texto da etapa para `estado.resumo`; só o rótulo da etapa do painel o mostra. O `resumo` do cartão fica só para o resultado final.

### 3. Interromper
- `ControladorImpostos.interromper(Fase)` liga uma bandeira `interrompida` no estado (sincronizada). `ConferenciaImpostos` a consulta **só entre NPs** (depois do `voltar()`, com o SIAFI de volta à lista do GERCOMP) e também antes de começar a próxima etapa grande (pesquisa, leitura da lista). Ao ver a bandeira, lança `ParouNoSiafi("Planilha: interrompido por você; o progresso foi guardado", null)`, que vira "Parou", com o progresso gravado e o Continuar disponível.
- O botão **Interromper** só aparece enquanto o cartão 1 está em andamento e fica "Interrompendo… (termina a NP atual)" depois do clique. Não interrompe no meio de um passo no SIAFI (para nunca deixar o Documento Hábil aberto).
- A bandeira é zerada em `iniciar`.

### 4. Recomeçar do zero imediato
- `ControladorImpostos.recomecarDoZero(Path)` passa a: recusar se `ocupado()`; apagar o `.progresso`; zerar o andamento do cartão 1 (tabela, barra, etapa, avisos, tempos) e voltar o cartão a PENDENTE (via `estado.refazer(PLANILHA)` + limpeza do andamento); e notificar a tela. O `Iniciar` seguinte começa uma conferência nova.

### 5. Cartões liberados com confirmação
- `EstadoImpostos.aberta(f)` continua dizendo "o anterior está concluído" (agora é "recomendado", não "permitido"). `ControladorImpostos.podeExecutar(f)` passa a depender só de `!ocupado()`. O controlador ganha `String motivoDeForaDeOrdem(Fase f)` (vazio se `aberta(f)`; senão, uma frase como "O cartão 1 não foi concluído nesta sessão." ou "O cartão 1 ficou aguardando você por NP divergente.").
- Na tela, clicar no botão de um cartão com `motivoDeForaDeOrdem` não vazio abre uma pergunta no `PainelAviso`: "<motivo> Executar o cartão N mesmo assim?" com **Executar mesmo assim** e **Cancelar** (padrão: Cancelar). Só depois da confirmação a tela chama o controlador. A confirmação é do usuário; nada é confirmado sozinho.
- **Cartão 2 (Reinf):** novo botão **Escolher planilha conferida…** (filtro `*.xlsx`). A ferramenta valida que o arquivo tem a aba "Reinf" (`PlanilhaReinf.ler`) antes de aceitar; inválido, recusa com a mensagem do erro e não muda nada. Se a planilha escolhida for diferente da guardada, `estado.planilhaConferida(...)` e `estado.reiniciarBeneficiarios()`. Aceita também a planilha conferida que o cartão 1 deixou na sessão.
- **Cartão 4 (Guia → NP):** novo botão **Informar PDF da guia…** quando `estado.guiaPdf()` está vazio (nenhum cartão 3 nesta sessão); guarda em `estado.guiaPdf`.
- **Cartão 3 (DCTFWeb):** pode ser aberto fora de ordem pela mesma confirmação; continua exigindo os 5 passos e o PDF.
- NP divergente deixa de travar: o cartão 1 continua "Aguardando você", mas o 2 e os seguintes podem ser iniciados com a confirmação. A aba Reinf já só traz NPs que conferem.

## Regras de segurança (inalteradas)
O cartão 1 só lê o SIAFI. Nenhuma ação nova no SIAFI. Interromper só para entre NPs. A retomada e a execução fora de ordem são sempre do usuário e a segunda exige confirmação. Log técnico sem CNPJ, valores nem nomes; tempos e estimativas só na tela.

## Fora do escopo
Otimizar passos específicos (depende dos tempos medidos no teste real); mudar a Liquidação; cache de leitura do CONDH/GERCOMP; confirmação ao clicar em Recomeçar do zero (o usuário pediu imediatismo).

## Testes
- **Esperas:** `irPara` com o campo de comando ausente falha em poucos segundos (fake com limite curto) e a mensagem manda voltar à tela inicial; `limiteDaSessao` dos Impostos é 30 s e o da Liquidação 15 s.
- **Tempo:** com um relógio injetado, a duração de cada NP e a média/estimativa saem certas; NP reaproveitada não entra na média; o resumo final lista as 3 etapas mais lentas; nada disso chega ao log.
- **Texto:** a etapa não aparece duas vezes no texto do cartão.
- **Interromper:** com a bandeira ligada no meio de uma NP, a conferência termina a NP atual, grava o progresso e para; `Continuar` retoma; a bandeira some em `iniciar`; o botão só aparece em andamento.
- **Recomeçar:** zera tabela, barra, etapa, avisos e tempos na hora, apaga o `.progresso`, o cartão volta a PENDENTE; recusa quando ocupado.
- **Fora de ordem:** o controlador deixa executar cartão não aberto; a tela pergunta antes (Cancelar não executa; Executar mesmo assim executa); o motivo cita a causa certa; planilha conferida sem aba Reinf é recusada sem mudar o estado; trocar de planilha zera os beneficiários; PDF da guia informado no cartão 4 é usado.
- **Arquitetura e rótulos:** `ArquiteturaTest` verde; nenhum controle com rótulo proibido (Registrar, Verificar Consistência, Salvar Rascunho, Concluir e enviar, Descartar).

## Riscos
- A pré-checagem de 3 s pode dar falso negativo em SIAFI muito lento no primeiro passo; a mensagem diz para tentar de novo (nada é perdido) e o limite de 3 s fica em constante ajustável.
- Liberar cartões fora de ordem pode levar o usuário a rodar o Reinf com uma planilha desatualizada; a confirmação e a escolha explícita do arquivo reduzem o risco, e o nome do arquivo escolhido aparece no cartão.
- Os tempos por etapa só valem com o SIAFI real; os limites (30 s, 3 s) são estimativas a confirmar no próximo teste real (`docs/TESTES-PENDENTES.md`).
