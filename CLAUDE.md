# Automação guiada do SIAFI Web: inclusão de DH (NP Optante e Não Optante de material)

Este arquivo é a especificação acordada com o usuário. Siga-a. Se algo não estiver aqui, **pergunte** em vez de assumir.

## Objetivo
Aplicativo desktop Windows em **Java (JavaFX)** que preenche no SIAFI Web a inclusão de **Documento Hábil NP (Nota de Pagamento) Optante** e **Não Optante de material** (Não Optante de serviço fica para depois). O usuário digita os dados no formulário da ferramenta, e ela preenche as telas do SIAFI. Roda em vários computadores. Usuários são contadores não técnicos.

## Regras de segurança (inegociáveis)
- A ferramenta **nunca** clica em *Verificar Consistência*, *Salvar Rascunho* ou *Registrar*. Esses cliques são do usuário. Não existe ambiente de treinamento, então qualquer erro afeta dado real.
- **Nunca** digitar nem armazenar: senha, PIN do token, dados do certificado, dados bancários (banco/agência/conta). Dados bancários do favorecido e do pagador são só **exibidos** para conferência.
- A ferramenta **não faz login**. O usuário abre o Chrome por um atalho da ferramenta (perfil separado, depuração remota ligada), faz login com o token A3, e a ferramenta se conecta à sessão aberta.
- Não depender de URLs com parâmetros de usuário. Navegar pelo campo de comando do SIAFI (`incdh`, `condh`, `conne`).
- Qualquer divergência, tela inesperada, mensagem de erro ou sessão caída: **parar, destacar onde parou e o que o SIAFI respondeu**. Nunca tentar de novo sozinha, nunca pular campo, nunca clicar em controle fora do fluxo previsto.
- Se o usuário abrir outra aba do SIAFI durante o `incdh`, o processo reinicia. O painel avisa antes e a ferramenta detecta e para.
- Log técnico de erros por máquina: sem CNPJ, valores, nomes nem dados bancários.

## Stack
- Java, JavaFX (interface só no módulo `siafi-app`; tema em CSS com as cores do SIAFI e movimento que pode ser desligado), distribuição por **zip com Java Temurin assinado + `.cmd`** (perfil Maven `distribuir`; o `.exe` do `jpackage` é bloqueado pelo Controle inteligente de aplicativos do Windows 11, ver `docs/jpackage-spike.md`).
- **Playwright para Java** conectando ao Chrome já aberto (CDP). Plano B: Selenium 4.
- SQLite local por máquina, com exportar/importar. Feriados em arquivo à parte, editável por ano.
- Seletores e mapa de campos de cada tela em **arquivo de configuração separado do código**.

## Arquitetura (decidida em 2026-10-09)
- Um **único app** Java reúne todas as automações do SIAFI da Tesouraria, como módulos de um menu (alvo: `siafi-core`, `siafi-dh`, `siafi-impostos`). Esta especificação continua sendo a da automação de DH NP Optante.
- Scripts em **Python** em `scripts/` são **laboratório de testes rápidos**, nunca o produto final. Seguem as mesmas regras de segurança e são portados para Java depois de validados no SIAFI real.
- **Status das branches e do trabalho em andamento** (interface JavaFX, `instalador-sqlite`, impostos): `docs/ESTADO.md` (ponto de entrada de toda sessão) e `docs/proximas-frentes.md`. Detalhes de arquitetura: `docs/arquitetura-decisoes.md`, `docs/migracao-arquitetura.md`.

## Fluxo de uma DH

### 1. Pré-checagem (somente leitura, na mesma aba)
1. Ler no `conne` o **Valor a Liquidar** do subelemento (clicar em *Total do Subelemento*, popup). Sempre reler, nunca usar o cache para esse valor.
2. Achar a DH de origem no CONDH: *Localizar > Documentos Hábeis contendo documento*, Tipo NE, ano e número da NE. Mostrar o resultado e pedir confirmação ao usuário.
3. Aceitar a origem só se **todas** valerem:
   - Estado *Realizado*, **Deduções = 0,00** e **Encargos = 0,00** na lista (sem encargos significa Optante).
   - O detalhe da DH **não tem a aba Dedução**.
   - A Observação, normalizada, **traz a palavra `OPTANTE` em qualquer ponto do texto, com ou sem `//`** (decidido em 01/12/2026; antes só no fim), fora de "NÃO OPTANTE" e **não contém `NAO OPTANTE`** ("OPTANTE" aparece dentro de "NÃO OPTANTE").
   - Não Optante de material usa regra própria (spec `docs/superpowers/specs/2026-10-22-nao-optante-design.md`, seção 5): Deduções > 0, Encargos = 0,00, aba Dedução presente e Observação trazendo `NÃO OPTANTE` (ou `NÃO-OPTANTE`) em qualquer ponto, sem a palavra Optante solta junto. A busca segue a mesma ordem.
4. Sem DH da mesma NE: usar a NP Optante do mesmo CNPJ de **maior número** (**etapa 4**, spec aprovada em `docs/superpowers/specs/2026-10-07-etapa4-fluxo-cnpj-design.md`). Se a de maior número for recusada pela regra de Optante, **avisar o motivo e tentar a próxima**. Se o CNPJ não tiver nenhuma Optante, usar **qualquer NP Optante**, conferindo e preenchendo tudo conforme o pedido do usuário (a NP traz o credor antigo: a ferramenta troca o Código do Credor dos Dados Básicos e o Favorecido de Dados de Pagamento pelo CNPJ do pedido, avisando; favorecido que continue diferente no Pré-Doc: parar). A candidata também precisa ter **um item só** no Principal Com Orçamento, conferido no próprio CONDH antes do *Copiar de*, e a busca **prefere a do mesmo tipo de despesa** da NE (as de outro tipo ficam de reserva). O **catálogo de NPs** do banco local evita reabrir NPs já lidas; a NP oferecida é sempre conferida ao vivo (spec `docs/superpowers/specs/2026-10-17-melhorias-origem-catalogo-design.md`).
5. NE com mais de um subelemento, ou subelemento diferente do da origem: parar com aviso (v1).

### 2. Resumo para aprovação do usuário
NE, origem, tabela de NFs, soma, saldo atual versus valor a liquidar (**só aviso, sem bloqueio**, exceto NE do tipo **Ordinário**: ver Regras de negócio), vencimento sugerido, `NF.número.APELIDO`, Observação. Tudo editável.

### 3. Preenchimento (uma corrida só)
1. Digitar `incdh`; Tipo de Documento = **NP**; *Copiar de*; informar o número da DH de origem; confirmar. Se a origem é do exercício anterior, a ferramenta também digita o **Ano** e relê (ok do usuário em 29/12/2026); outra diferença de ano para.
2. **Dados Básicos:** *Incluir* uma linha em *Dados de Documentos de Origem* por NF (emitente = CNPJ, data de emissão da NF, número `NF.número.APELIDO`, valor) e confirmar cada uma. Preencher **vencimento** e **ateste**. Ajustar a Observação (ver abaixo). *Confirmar Dados Básicos*. O SIAFI preenche o *Valor do Documento* sozinho: conferir que bate com a soma. A aba Encargo da DH copiada **não é aberta**: Encargos = 0,00 e Deduções = 0,00 já foram conferidos na lista do CONDH ao escolher a origem.
3. **Principal Com Orçamento:** **ler e exibir** a situação e conferir *Tem contrato? NÃO* (sempre), NE esperada, subelemento esperado, *Liquidado SIM*. A situação e a conta A seguem o **tipo de despesa** (ver Regras de negócio). **Mesma NE (etapa 3):** só ler, exibir e **avisar** se situação ou contas divergirem da tabela; não corrigir. **Exceção (decidida em 19/10/2026):** se a origem informada pelo usuário traz o item de **outra NE** (ex.: a sugestão do mesmo CNPJ), a ferramenta avisa "Origem de outra NE" e corrige como no modo por CNPJ, em vez de parar. **Por CNPJ (etapa 4):** primeiro **verificar**; corrigir **só o que divergir** (situação, empenho, subelemento e, se preciso, contas), reler depois de cada correção e parar se algo não pegar. Digitar o valor total e confirmar.
4. **Dados de Pagamento:** a data de pagamento já vem preenchida (comparar com o vencimento e **avisar** se divergir). Digitar o valor do favorecido. Confirmar. Abrir o Pré-Doc.
5. **Pré-Doc (OB Crédito):** preencher a Observação com o mesmo texto dos Dados Básicos. Exibir favorecido, valor e dados bancários para conferência. Confirmar.
6. **Parar.** Depois que o usuário registrar e clicar em "Registrar n° NP" (no rodapé, ao lado de Novo documento hábil), ler o número da NP só na mensagem do SIAFI e perguntar "atualizar índice?".

## Regras de negócio
- **Observação:** `{Descrição da NE, SEM ALTERAÇÃO} // {2026NE000333} // NF: 5070 5071 // OPTANTE` (Não Optante: `// NÃO OPTANTE`). A Descrição vem do `conne` e é copiada como está (inclusive acentos e "Nº"). **Não normalizar a Descrição.** As NFs vão separadas por espaço (padrão confirmado pelo usuário, como nas DHs reais). Se o texto contiver `XX` (modelo da SALC), só **avisar**.
- **Observação da DARF (Pré-Doc da Dedução, Não Optante):** `DARF NF 5070 5071: IR (1,2/100) R$ 2,88 - CSLL (1/100) R$ 2,40`, até 234 caracteres (a dos Dados Básicos aceita 468).
- **Número Doc. Origem:** `NF.número.APELIDO`, respeitando o limite de caracteres lido do próprio campo. O apelido é por CNPJ, sugerido a partir do nome do favorecido, perguntado na primeira vez e editável. Maiúsculas, sem acento nem sufixo (LTDA, ME, EPP, S/A), sem espaço: palavras separadas por traço (`DINO-TRANSP`).
- **Vencimento:** data de emissão contábil + 7 dias; se não for dia útil (fim de semana ou feriado), próximo dia útil. Arquivo de feriados editável por ano, com os que contam para órgãos federais (nacionais, sem pontos facultativos) já preenchidos.
- **Ateste:** digitado pelo usuário (assinatura do Comandante na NF).
- **Tipo da NE (CONNE):** Ordinário, Global ou Estimativo (a tela também pode dizer "Estimativa": os dois valem; decidido em 22/10/2026). Se for **Ordinário**, a soma das NFs tem que ser **exatamente** o Valor a Liquidar; senão o Conferir **para** antes de abrir o `incdh`. Global e Estimativo não têm essa exigência. Se a tela não mostrar o tipo, só avisa.  Seletor `conne.tipo_empenho` (`label[for='tipoEmpenho'] + p`) confirmado na tela real.
- **NFs:** uma DH com N linhas de origem, parcela única, um subelemento por NF. O valor é digitado uma vez nas NFs e reaproveitado e conferido em todas as telas.
- **Formato da NE:** aceitar `333`, `NE333`, `2026NE000333`; normalizar para `2026NE000333`.
- **Optante/Não Optante:** marcação por DH. Não existe DH mista. **Não Optante de material** (elementos 30 e 52) é suportado desde 22/10/2026: copia a DH de uma NP Não Optante e preenche a aba Dedução (IR, CSLL e, conforme o percentual, COFINS e PIS/PASEP) e o Pré-Doc da Dedução (Recurso 3) antes do Pré-Doc final (OB Crédito). Percentual em lista fechada (2,2; 1,24; 5,85; 7,05; 9,45%); a soma dos tributos tem que bater com o Valor da Receita do SIAFI (senão para); Recolhedor = CNPJ do credor; Código (4 dígitos) e Natureza (5 dígitos) do pedido sobrescrevem os copiados, com aviso; **vazios (decidido em 23/10/2026) valem o da NP de origem, só se ela for do mesmo CNPJ do pedido (senão para antes do `incdh`, pedindo os dois)**, e o botão *Usar* sugere os que o catálogo leu na aba Dedução da NP Não Optante (lidos só para isso, só leitura, e a próxima atualização do catálogo completa as já catalogadas lendo só essa aba); datas da dedução = dia 20 do mês seguinte à emissão, ou próximo dia útil. Na aba Dedução só se clica o *Confirmar* da linha, do painel e do popup de cálculo; nunca *Excluir Selecionados*. **Não Optante de serviço** (35, 39, 40) passa a ser suportado (01/12/2026), com a aba **Detacustos** depois do Principal Com Orçamento: o Centro de Custo é **da unidade** (cada UG tem o seu), então nada é fixado nem digitado; a "Copiar de" traz a linha da própria UG e a ferramenta só confere (UG Beneficiada sempre a **principal**: `160` + os três últimos dígitos da UG Emitente, ex.: Emitente 167777 -> Beneficiada 160777; centro e SIORG preenchidos, valor da linha e "a informar" = soma das NFs, uma só linha em edição) e clica só o ✔ da linha; depois exige "informado" = soma. Nunca Descartar nem Incluir Detalhamento. Seletores em `incdh_detacustos.properties`, tela de teste `docs/telas-siafi/incdh_detacustos.html`. Ainda não validado no SIAFI real.
- **Trava de Optante e Não Optante (decidido em 23/10/2026):** a ferramenta não sabe se a NF tem retenção; ela confronta a caixa Não Optante com o **histórico do CNPJ** nos dados locais (NPs do catálogo e DHs lançadas registradas, mesma UG). Marcada Optante e o CNPJ tem **qualquer NP Não Optante**: o Conferir pergunta, antes de ler qualquer tela do SIAFI, se a NF não tem retenção. Marcada Não Optante e o histórico do CNPJ é só Optante: pergunta se a NF tem retenção. Padrão do diálogo = **Corrigir a caixa** (cancela sem tocar no SIAFI). Sem histórico do CNPJ ou com falha do banco, não pergunta. Não cobre CNPJ que nunca foi lançado.
- **Percentual da dedução:** escolhido numa lista com os cinco percentuais e os tributos de cada um (2,2; 1,24; 5,85; 7,05; 9,45), sem digitar.
- **Tipo de despesa** (decidido pelo usuário em 07/10/2026; substitui a antiga regra "a situação não é fixa"). O tipo vem do **elemento** (dois últimos dígitos da natureza da despesa, lida no CONNE em `label[for="natureza-despesa"]`):
  - **30 Consumo:** situação `DSP101`, conta de estoque `1.1.5.6.1.01.00`.
  - **52 Permanente:** situação `DSP201`, conta de estoque `1.2.3.1.1.08.01`.
  - **35, 39, 40 Serviço:** situação `DSP001`, conta de variação patrimonial diminutiva `3.3.2.3.1.99.00`.
  - Em todos os casos a conta a pagar é `2.1.3.1.1.04.00`.
  - Tipo e situação que não combinam **não são barrados pelo SIAFI** (confirmado em 08/10/2026: ele aceita DSP201 com NE e subelemento de consumo): a conferência da ferramenta é a única barreira.
  - Elementos 33, 36 (pessoa física), 37, 38 e qualquer outro: **parar** com "ainda não suportado" (v1).
- **Aba única:** qualquer outra aba aberta no Chrome da ferramenta (de qualquer site) faz a ferramenta parar. Aba **em branco** (nova aba, sem página) é permitida (decisão do usuário em 09/10/2026); uma aba com página (pesquisa, site) trava, e a mensagem cita o site da aba. Se a parada vem antes de qualquer escrita no SIAFI (primeira checagem do Preencher), o resumo continua válido: o usuário fecha a aba e clica em Preencher de novo, sem Nova DH. O usuário é avisado na janela de conexão e na saída dos comandos.
- **NF duplicada:** aviso local (CNPJ + nº da NF), sem bloqueio.
- **NE nova no cache:** como o Conferir sempre lê o `conne`, a NE é cadastrada no banco local no próprio Conferir (decisão de 11/10/2026, na spec do SQLite); não há parada nem botão "reler do conne" separado. O que o banco lembra da NE é só exibição.

## Dados locais (SQLite, v2)
Na `main` (v4, desde 23/10/2026; fases 1 a 4 feitas, banco na versão 7): a janela lembra apelido por CNPJ, descrição e último Valor a Liquidar visto por NE (**só exibição**, com a data; o Valor a Liquidar é **sempre relido do CONNE**), nome do credor e o credor da NE lido no CONNE (preenche o CNPJ sozinho ao digitar uma NE conhecida), em `%LOCALAPPDATA%\siafi-automation-hub\dados.db`. Guarda também as **DHs lançadas** (preenchidas até o Pré-Doc): avisa de NF já lançada (sem bloquear), tem a lista "DHs lançadas" (o usuário informa a NP, marca como não registrada ou apaga; a ferramenta nunca sabe se a DH foi registrada) e sugere até 3 NPs já feitas do mesmo CNPJ (botão Usar), cada uma com o tipo de despesa (Consumo, Permanente, Serviço) e a origem (feita pela ferramenta ou varrida do SIAFI; a varrida do catálogo já foi vista como Realizada). Sem dados bancários; falha do banco nunca atrapalha o fluxo. Exportar e importar (tela "DHs lançadas", importar substitui com backup). Guarda também o **catálogo de NPs** (Matriz e Secundária, ano corrente, com a classificação Optante, Não Optante ou Sem marca; botão "Atualizar catálogo de NPs", que grava NP por NP e tem "Continuar de onde parou"); o catálogo só acelera a busca da origem, e a NP oferecida é sempre relida ao vivo. Spec: `docs/superpowers/specs/2026-10-10-sqlite-design.md`. Texto original com o desenho completo: `docs/referencia-claude-md.md`.

## Testes
Sem ambiente de treinamento. Testar primeiro contra **páginas HTML salvas do SIAFI com dados fictícios** (trocar CNPJ, nomes, contas e números por valores falsos antes de guardar no projeto). Só depois, poucos testes reais supervisionados pelo usuário, sempre parando antes de salvar.

## Fora da v1
NEs com mais de um subelemento, fluxo do zero sem DH de origem, OCR/leitura de PDF, trilha de auditoria, servidor central, atualização automática.

## Onde está cada coisa (leia sob demanda; não carregue tudo)
| Preciso de... | Leia |
|---|---|
| Mapa do código, testes, recursos e documentos a evitar | `docs/INDICE.md` (confira com `python -I tools/indice.py verificar`) |
| Estado atual, branches, comandos, próximo passo | topo de `docs/ESTADO.md` |
| Etapas de entrega 1 a 5, formulário, **ideias para a v2**, **pendências conhecidas** | `docs/referencia-claude-md.md` (texto movido deste arquivo) |
| Teste real da interface | `docs/interface-javafx-roteiro-teste-real.md` |
| Pacote, WiX, assinatura, tamanho do ZIP | `docs/jpackage-spike.md` |

**Pendências que bloqueiam trabalho:** certificado de assinatura de código institucional. Lista completa: `docs/referencia-claude-md.md`, seção Pendências conhecidas.
