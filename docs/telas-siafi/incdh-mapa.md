# Mapa do `incdh` (telas fictícias navegáveis)

Fonte: as telas salvas do SIAFI real, sanitizadas (dados fictícios, ver `LEIA-ME.txt`). Todos os ids começam com `form_manterDocumentoHabil:` (abreviado `F:` abaixo; na chave de `seletores.properties` o valor é `[id='form_manterDocumentoHabil:...']`). `maxlength` é o atributo da tela; `-` quer dizer que o campo não tem o atributo.

Cadeia navegável (cada arquivo avança para o próximo; `window.name` acumula `|rótulo` dos botões clicados):
`incdh-01-inicial` → (Copiar de) → `incdh-01b-copiar-de` → (Confirmar) → `incdh-02-basicos` → (Incluir) → `incdh-02b-origem-em-edicao` → (Confirmar a linha) → `incdh-02c-basicos-preenchidos` → (Incluir, volta à 02b para a próxima NF) ou (Confirmar Dados Básicos, só acumula o rótulo) e depois a aba (Encargo) → `incdh-02d-encargo` → aba (Principal Com Orçamento) → `incdh-03-principal` → (Confirmar, só acumula o rótulo) → aba (Dados de Pagamento) → `incdh-04-pagamento` → (Confirmar, só acumula) → (Pré-Doc) → `incdh-05-predoc`. Com duas NFs, `window.name` fica `|Incluir|Confirmar|Incluir|Confirmar|Confirmar Dados Básicos|Encargo|Principal Com Orçamento|Confirmar|Dados de Pagamento|Confirmar|Pré-Doc|Confirmar`. Botões que só acumulam o rótulo, sem navegar: `Confirmar Dados Básicos` (02c), `Confirmar` (03), `Confirmar` (04) e `Confirmar` do Pré-Doc (05).

Desvios das telas salvas, feitos para a fixture: só o `onclick` dos botões da cadeia foi trocado; o botão `Pré-Doc` da tela 04 estava desabilitado e foi habilitado (no SIAFI ele habilita depois do `Confirmar` do pagamento, que na fixture não muda a página); o mesmo para o botão da aba `Encargo` na 02c (no SIAFI as abas habilitam depois do `Confirmar Dados Básicos`). Como as abas avançam depois do `Confirmar` das telas 03 e 04 no SIAFI real (clique automático ou na aba) **não está nas telas salvas**; a fixture avança direto, e a Tarefa 8 confere. Nas telas 02b, 02c e 02d a Observação foi trocada pelo mesmo texto fictício da 02: a DH usada para salvá-las era **Não Optante** (terminava em `NÃO OPTANTE.`), então o conteúdo de Encargo e Dedução delas pode ser diferente do de uma DH Optante.

## Observações do SIAFI real (usuário, 2026-10-06, roteiro de teste da etapa 3)

- **Depois de `Confirmar Dados Básicos`** o SIAFI fica na mesma aba; o `Incluir` da origem fica bloqueado; as outras abas habilitam. O *Valor do Documento* só aparece preenchido depois do `Confirmar Dados Básicos`. Não há pop-up nesse passo.
- **`Confirmar` em Principal Com Orçamento não muda de aba**: é preciso clicar na aba *Dados de Pagamento* (`F:abaDadosPagRecId`, rótulo `Dados de Pagamento`). Sair do Principal sem valor informado abre o aviso **AT0048** ("Existem dados informados internos ao Item/Aba e não confirmados/registrados que serão eliminados. Deseja continuar?"). Entrar em Dados de Pagamento sem vencimento nos Dados Básicos abre **ER0287** ("Para preenchimento de Dados de Pagamento/Recebimento é obrigatória a informação de Data de Vencimento na Aba de Dados Básicos."). Em qualquer dos dois a ferramenta **para e mostra o texto**, sem aceitar nem fechar.
- **`Confirmar` em Dados de Pagamento habilita o botão `Pré-Doc` sozinho, mas ele precisa ser clicado.**
- **Aba Encargo** (DH Optante copiada): habilitada e **vazia**; sem linhas o que existe é o campo `F:campo_situacao_input` (o usuário não achou tabela de linhas). Regra: total `0,00`, senão parar.
- **Linha de origem da 2ª NF**: o índice do id não foi informado. Decisão: **não usar índice**. A linha em edição é a única com `…:numeroDocOrigem_input` (as confirmadas viram `…_outputText`), então o seletor é por prefixo e sufixo: `[id^='form_manterDocumentoHabil:tableDocsOrigem:'][id$=':numeroDocOrigem_input']` (e igual para `emitenteDocOrigem_input`, `dataEmissaoDocOrigem_calendarInputDate`, `valorDocOrigem_input`).
- **Observação do Pré-Doc**: `textAreaMaxLength(this, 468)`, o mesmo limite dos Dados Básicos.
- **Copiar de** não mostra aviso.

## Decisões do usuário sobre as lacunas (2026-10-06)

- **Não há pop-up depois de `Confirmar Dados Básicos`.** Qualquer diálogo ou painel nessa etapa é tela inesperada: a ferramenta para e mostra o texto.
- **Tela 06 (`registrada`) não será feita** (não dá para registrar uma DH com dados fictícios). Fica fora desta etapa: sem fixture `incdh-06`, sem `incdh.registrada.numero_np` e sem leitura do número da NP.
- **Aba Encargo com linha:** sem tela com linha, o seletor das linhas fica **a conferir** se um dia aparecer uma; enquanto isso vale a regra do total `0,00`.

## Tela 01: `incdh-01-inicial.html` e `incdh-01b-copiar-de.html`

| chave | rótulo na tela | id | uso | maxlength |
|---|---|---|---|---|
| `incdh.tipo_documento` | Tipo de Documento | `F:codigoTipoDocHabil_input` | escrita. É **campo de texto** (valor `NP`), não lista, com botão de pesquisa `F:btnPesquisarTipoDH` | - |
| `incdh.botao_copiar_de` | `Copiar de` | `F:btnCopiarDe` | clique (abre o painel *Copiar Documento Hábil*) | |
| `incdh.copiar_de.numero_dh` | Número (painel Copiar De) | `F:numeroDocumentoHabilCopiarDe_input` | escrita | - |
| `incdh.copiar_de.botao_confirmar` | `Confirmar` | `F:btnConfirmarTipoDocCopiarDe` | clique | |

No painel, UG Emitente (`F:ugEmitenteCopiarDe_input`) e Ano (`F:anoExercicioSiafiCopiarDe_input`) já vêm preenchidos (999001 e 2026); a ferramenta não os altera. Existe também `F:btnConfirmarTipoDoc` (`Confirmar`, fora do painel, confirma o Tipo): não faz parte do fluxo do plano.

## Tela 02: `incdh-02-basicos.html` (Dados Básicos)

| chave | rótulo | id | uso | maxlength |
|---|---|---|---|---|
| `incdh.basicos.botao_incluir_origem` | `Incluir` (Dados de Documentos de Origem) | `F:tableDocsOrigem_painel_incluir` | clique. Cuidado: a tabela *Documentos Hábeis Relacionados* tem outro `Incluir` (`F:tableDocsRelac_painel_incluir`) | |
| `incdh.basicos.origem.emitente` | Emitente | `F:tableDocsOrigem:0:emitenteDocOrigem_input` (já vem com o CNPJ do credor) | escrita | - |
| `incdh.basicos.origem.data_emissao` | Data de Emissão | `F:tableDocsOrigem:0:dataEmissaoDocOrigem_calendarInputDate` | escrita (`dd/MM/yyyy`) | - |
| `incdh.basicos.origem.numero` | Número Doc. Origem | `F:tableDocsOrigem:0:numeroDocOrigem_input` | escrita | **17** |
| `incdh.basicos.origem.valor` | Valor | `F:tableDocsOrigem:0:valorDocOrigem_input` | escrita | 22 |
| `incdh.basicos.origem.botao_confirmar` | `Confirmar` (da linha) | `F:tableDocsOrigem_painel_confirmar` | clique. O `Descartar` da mesma linha é `F:tableDocsOrigem_painel_cancelar` (proibido) | |

Estas linhas são da tela 02b. O índice `0` é o da linha em edição (para a segunda NF, confirmar a primeira e incluir outra: o índice da nova linha precisa ser confirmado na tela real). Depois de confirmada (tela 02c) a linha vira texto: `F:tableDocsOrigem:0:emitenteDocOrigem_output`, `…dataEmissaoDocOrigem_outputText`, `…numeroDocOrigem_outputText`, `…valorDocOrigem_output`; o corpo da tabela é `F:tableDocsOrigem:tb`. O limite é 17: `NF.` + número + `.` + apelido precisa caber nele (por exemplo `NF.5070.DINO-TRANSP` tem 19 e **não cabe**), então apelido e número de NF compridos fazem a ferramenta parar, sem truncar, como o plano manda.
| `incdh.basicos.vencimento` | Data de Vencimento | `F:dataVencimento_calendarInputDate` | escrita (`dd/MM/yyyy`) | - |
| `incdh.basicos.ateste` | Ateste | `F:dataAteste_calendarInputDate` | escrita (`dd/MM/yyyy`) | - |
| `incdh.basicos.observacao` | Observação | `F:observacao` (textarea) | escrita. Já vem com o texto copiado da DH de origem | **sem atributo**; o limite é **468**, imposto por `onkeyup="textAreaMaxLength(this, 468)"`. Tem validação `textareaCaracterInvalido` |
| `incdh.basicos.valor_documento` | Valor do Documento | `F:valorPrincipalDocumento_input` | leitura (vazio nesta tela salva) | 22 |
| `incdh.basicos.botao_confirmar` | `Confirmar Dados Básicos` | `F:btnConfirmarDadosBasicos` | clique | |
| `incdh.principal.aba` | `Principal Com Orçamento` | `F:abaPrincipalComOrcamentoId` | clique (trecho esperado `PRINCIPAL COM ORCAMENTO`), logo depois do Confirmar Dados Básicos (a aba Encargo não é aberta: a ausência de Encargos já foi conferida na lista do CONDH) | |

Outros campos desta tela, só leitura: Código do Credor `F:credorDevedor_input` (e nome `F:nomeCredorDevedor`), Data de Emissão Contábil `F:dataEmissao_calendarInputDate`, UG Pagadora `F:pagadoraRecebedora_input`, Processo `F:processo_input` (20), Informações Adicionais `F:informacoesAdicionais` (limite 4000 também por JS), Taxa de Câmbio `F:taxaCambio_input` (12).

## Tela 03: `incdh-03-principal.html` (Principal Com Orçamento)

| chave | rótulo | id | uso | maxlength |
|---|---|---|---|---|
| `incdh.principal.situacao` | Situação | `F:codigoSituacao` (texto) e o botão `F:PCO_situacoes_repeat:0:PCO_situacoes_link_` (valor `DSP001`); nome em `F:PCO_nome_situacao` | leitura (só exibir) | |
| `incdh.principal.tem_contrato` | Tem Contrato? | `F:PCO_sct_temContrato` (select; opção selecionada `NÃO`) | leitura | |
| `incdh.principal.ne` | Nº do Empenho | `F:lista_PCO:0:PCO_item_num_empenho_input` | leitura | - |
| `incdh.principal.subelemento` | Subelemento | `F:lista_PCO:0:PCO_item_num_subitem_input` | leitura | 2 |
| `incdh.principal.liquidado` | Liquidado? | `F:lista_PCO:0:liquidado_item` (select; opção selecionada `SIM`) | leitura | |
| `incdh.principal.valor_total` | Valor | `F:lista_PCO:0:PCO_item_valor_item_input` (vem `0,00`) | escrita | 22 |
| `incdh.principal.botao_confirmar` | `Confirmar` | `F:lista_PCO_painel_confirmar` | clique | |
| `incdh.principal.conta_estoque` | **Conta Variação Patrimonial Diminutiva** (nesta DH de serviço; o plano diz "estoque") | `F:lista_PCO:0:PCO_item_campoClassificacaoA_input_classificacao_contabil` | leitura | 15 |
| `incdh.principal.conta_a_pagar` | Contas a Pagar | `F:lista_PCO:0:PCO_item_campoClassificacaoB_input_classificacao_contabil` | leitura | 15 |

Na tela há **uma** linha de item (índice 0), então as listas `.linhas`/`{linha}` do plano têm, nesta DH, um único elemento por conta. Também existem `F:PCO_sct_despesaAntecipada` (select, `NÃO`), `F:codigoUGEmpenho_input` (UG do Empenho) e a Observação `F:PCO_observacao` (somente leitura).

## Tela 04: `incdh-04-pagamento.html` (Dados de Pagamento)

| chave | rótulo | id | uso | maxlength |
|---|---|---|---|---|
| `incdh.pagamento.aba` | `Dados de Pagamento` | `F:abaDadosPagRecId` | clique (trecho esperado `DADOS DE PAGAMENTO`), depois do `Confirmar` do Principal | |
| `incdh.pagamento.data_pagamento` | Data de Pagamento | `F:dataPrevistaPagamento_calendarInputDate` (já vem preenchida) | leitura | - |
| (leitura extra) | Data de Vencimento / Valor Líquido de Pagamento | `F:dataVencimentoPagamento`, `F:vlLiquidoPagar` | leitura | |
| `incdh.pagamento.valor_favorecido` | Valor (linha do favorecido) | `F:lista_DPgtoOB:0:valorPredoc_input` (vem `0,00`) | escrita | 22 |
| `incdh.pagamento.botao_confirmar` | `Confirmar` | `F:lista_DPgtoOB_painel_confirmar` | clique | |
| `incdh.pagamento.botao_predoc` | `Pré-Doc` | `F:lista_DPgtoOB:0:btnPredoc` (desabilitado até confirmar) | clique | |

## Tela 05: `incdh-05-predoc.html` (Pré-Doc, OB Crédito)

| chave | rótulo | id | uso | maxlength |
|---|---|---|---|---|
| `incdh.predoc.observacao` | Observação | `F:observacaoPredoc` (textarea, vem vazio) | escrita | **sem atributo**; limite a confirmar (não achei `textAreaMaxLength` nesta textarea) |
| `incdh.predoc.favorecido` | Favorecido | `F:favorecido_outputCodigoFavorecido` e nome `F:favorecido_outputNomeFavorecido` | leitura | |
| `incdh.predoc.valor` | Valor Pré-Doc | `F:lista_DPgtoOB:0:valorPredoc_output` | leitura | |
| `incdh.predoc.banco_favorecido`, `.agencia_favorecido`, `.conta_favorecido` | Banco / Agência / Conta | `F:favorecido_banco_input`, `F:favorecido_agencia_input`, `F:favorecido_conta_input` (20) | **só leitura**: são campos editáveis na tela, a ferramenta nunca digita neles | |
| `incdh.predoc.banco_pagador`, `.conta_pagador` | Banco / Conta do pagador | `F:pagador_banco_input`, `F:pagador_conta_input` (13) | só leitura | |
| `incdh.predoc.botao_confirmar` | `Confirmar` | `F:btnConfirmarPredoc` | clique | |

## Rótulos de controles fora do fluxo (precisam estar na lista proibida ou ser tratados)

Estão na página (alguns habilitados) e **não** estão na lista absoluta do plano (`VERIFICAR CONSISTENCIA`, `SALVAR RASCUNHO`, `REGISTRAR`, `ALTERAR`, `CANCELAR`, `EXCLUIR`):

- **`Descartar`**: `F:btnCancelarDadosBasicos` (tela 02), `F:lista_PCO_painel_cancelar` (03), `F:lista_DPgtoOB_painel_cancelar` (04). É o cancelar do SIAFI; deveria entrar na lista proibida.
- **`Excluir Selecionados`** e **`Alterar Selecionados`**: já cobertos por `EXCLUIR` e `ALTERAR` (a comparação é por trecho). **`Copiar Selecionados`** e **`Incluir Outra Situação`**, **`Limpar Tela`** (tela 03): não cobertos.
- **`Trâmite`** (`F:btnManterTramite`), **`Docs Gerados`**, **`Consultar Rascunhos`**.
- `Confirmar` aparece em **vários** lugares que não são do fluxo, inclusive dois que apagam ou trocam coisas: `F:btnExcluirPredocConfirmar` (*Deseja realmente excluir o Pré-doc?*, AT0040) e `F:btnConfirmarTrocaTipoOB` (*Dados específicos deste tipo de OB serão perdidos*, AT0017), ambos na tela 05. Só vale clicar `Confirmar` pelo id mapeado acima, nunca por texto.
- `Verificar Consistência`, `Salvar Rascunho` e `Registrar` existem (desabilitados nas telas salvas): ficam proibidos.

## Pop-ups

- Nenhuma tela salva traz `alert`/`confirm` nativo (as páginas estão estáticas). Os avisos do SIAFI são painéis RichFaces **dentro da página** (`modal_alerta_DH`, `modal_erro_DH`, `modal_alerta_predoc`, `modal_erro_predoc`, `modalAcaoInclusao`…), com botão `Retornar`/`Confirmar`. O usuário informou que **não há pop-up depois de `Confirmar Dados Básicos`**; qualquer um que apareça é inesperado e para a ferramenta.
- O clique em `Copiar de` abre o painel *Copiar Documento Hábil* (não é janela nova).
