# Etapa 4: fluxo por CNPJ (NE sem DH própria), design

Data: 07/10/2026. Estado: **aprovada pelo usuário em 07/10/2026**, com os três pontos de revisão resolvidos (ver "Decisões"). Próximo passo: plano de implementação. Sem código ainda.

## Objetivo

Preencher a NP Optante de uma NE que **não tem DH própria**. A ferramenta usa como origem do "Copiar de" a NP Optante de **maior número** do mesmo CNPJ (de outra NE), e no Principal Com Orçamento **verifica e corrige** situação, empenho, subelemento e contas conforme o tipo da despesa. Continua parando antes de Verificar Consistência, Salvar Rascunho e Registrar.

## Decisões do usuário (07/10/2026)

- Abordagem A: estender o `PreenchedorDh` da etapa 3, sem classe nova.
- "Mais recente" = a NP com **maior número**, sem preferência por mesmo tipo de despesa.
- **Se a de maior número for recusada** pela regra de Optante, a ferramenta **avisa o motivo e tenta a próxima** (número decrescente), do mesmo CNPJ. **Se o CNPJ não tiver nenhuma NP Optante**, usa **qualquer NP Optante** (de outro credor), conferindo e preenchendo todos os dados conforme as informações do usuário (ver "Origem de outro credor").
- No modo "mesma NE" (etapa 3) a ferramenta **só avisa** quando situação ou contas divergem da tabela; não corrige.
- No modo por CNPJ, as contas A e B **são corrigidas por digitação** se divergirem da tabela (antes eram só exibidas).
- A ferramenta **primeiro verifica** o Principal Com Orçamento e **corrige só se divergir** da tabela.
- Tipo da despesa vem do CONNE: a natureza fica na `div` logo abaixo de `label[for="natureza-despesa"]`; vale o **elemento** (dois últimos dígitos).
- Fora da v1: Incluir Outra Situação, Não Optante, NE com mais de um subelemento, elementos 33, 36, 37 e 38.

## Regras de negócio

| Tipo | Elemento | Situação | Conta A | Rótulo da conta A |
|---|---|---|---|---|
| Consumo | 30 | DSP101 | `1.1.5.6.1.01.00` | Estoque |
| Permanente | 52 | DSP201 | `1.2.3.1.1.08.01` | Estoque |
| Serviço | 35, 39, 40 | DSP001 | `3.3.2.3.1.99.00` | Variação Patrimonial Diminutiva |

- Conta a pagar (campo B): `2.1.3.1.1.04.00` em todos os casos.
- Elemento fora da tabela (inclusive 33, 36, 37, 38): a ferramenta **para** com "tipo de despesa ainda não suportado", antes de abrir o `incdh`.
- Situação de serviço em NE de consumo ou permanente (e o contrário) **não é barrada pelo SIAFI** (confirmado em 08/10/2026: ele aceita DSP201 com NE e subelemento de consumo); a ferramenta é a única barreira e confere **antes** de confirmar.
- Tabela em arquivo de recursos editável (`siafiliq/tipos-despesa.properties`), não no código.

## Fluxo

1. **Pré-checagem (somente leitura).** `LeitorConne` abre a NE e lê descrição, subelemento, valores e **natureza**. `RegraTipoDespesa` converte o elemento em tipo; se não houver tipo, para.
2. **Origem.** `LeitorCondh` filtra por credor (`formConsultarDH:credorDevedor_input`), lista as NPs realizadas e ordena por número decrescente. `RegraOrigem` (etapa 2) avalia uma a uma; cada recusada (não Optante, tem dedução ou encargo) é **avisada com o motivo** e a próxima é tentada. A primeira aceita é a origem. Se **nenhuma NP do CNPJ for Optante**, cai na busca sem filtro de credor (NPs realizadas, número decrescente) e usa a primeira Optante aceita. O CLI mostra a origem escolhida, **diz se é do mesmo credor ou de outro**, e só segue com confirmação do usuário.
3. **Preenchimento** (reaproveita `iniciarComCopiarDe`, `preencherDadosBasicos`, etc.). A única mudança está em `preencherPrincipalComOrcamento` quando o pedido está no modo "por CNPJ":
   1. Ler situação, NE, subelemento, contas A e B, "Tem contrato" e "Liquidado".
   2. Comparar com o esperado (tabela + NE + subelemento do pedido).
   3. Corrigir **só o que divergir**, nesta ordem: situação, empenho, subelemento. Reler tudo depois de cada correção. **Trocar a situação** é: clicar *Limpar Tela* (`botoes_situacao_PCO_btn_limpar_tela`), confirmar a advertência `(AT0004) Deseja realmente limpar a tela?` (`modal_limpar_tela_pco_confirmar`; nunca *Retornar*), digitar a situação em `campo_situacao_input` e confirmar em `botao_ConfirmarSituacao`. *Limpar Tela* **apaga o item**, então depois da troca tudo é relido e o que divergir (empenho, subelemento, contas) é digitado de novo; *Tem Contrato?* tem de continuar NÃO. A ferramenta nunca clica em *Incluir Outra Situação*.
   4. Se as contas A e B ainda divergirem da tabela depois da troca da situação, corrigir digitando e reler.
   5. Se algo não "pegar" depois de corrigido, ou aparecer mensagem do SIAFI, **parar** mostrando o que o SIAFI respondeu.
   6. Só então digitar o valor total e confirmar.
4. **Demais telas** (Dados de Pagamento, Pré-Doc): iguais à etapa 3. Termina em `PAROU AQUI`.

Modo "mesma NE" (etapa 3) não muda de comportamento, exceto por um **aviso** se situação ou contas lidas divergirem da tabela. Não corrige nada.

## Componentes

| Peça | Mudança |
|---|---|
| `dh/TipoDespesa` (novo) | enum Consumo, Permanente, Serviço, com situação, conta A e rótulo |
| `dh/RegraTipoDespesa` (novo) | `porElemento(String)` devolve `Optional<TipoDespesa>`, lendo o arquivo de recursos |
| `leitura/LeitorConne` | `DadosNE` ganha `natureza`; extrai o elemento dos dois últimos dígitos |
| `leitura/LeitorCondh` | `pesquisarPorCredor(navegador, cnpj)` e `maiorNumero(lista)` |
| `dh/PedidoDh` | **não muda**: o tipo e o modo entram pelo novo construtor do `PreenchedorDh` (evita tocar em ~200 testes) |
| `preenchimento/PreenchedorDh` | construtor `(navegador, pedido, tipo, corrigir)`; ramo "por CNPJ" em `preencherPrincipalComOrcamento`; troca de situação; favorecido do Pré-Doc |
| `preenchimento/PreenchimentoManual` | DH de origem `-` significa "achar por CNPJ"; pede confirmação da origem |
| `seletores.properties` | `conne.natureza`, `condh.filtro.credor`, `incdh.principal.situacao`, `incdh.principal.situacao_confirmar`, empenho e subelemento editáveis |
| `leitura/Permissoes` | novos campos e botão de escrita na lista permitida (a ferramenta nunca clica em Verificar, Salvar nem Registrar) |

## Origem de outro credor (caso extremo)

Quando a origem é de outro credor, nada que veio do "Copiar de" vale por si: a ferramenta confere, **contra o pedido do usuário**, cada dado antes de seguir. Além da verificação do Principal Com Orçamento:
- Dados de Pagamento: o **favorecido** lido deve ser o CNPJ do pedido; se for outro, **parar**.
- Pré-Doc: favorecido igual ao CNPJ do pedido, valor igual à soma; dados bancários **só exibidos**, nunca digitados (regra inegociável). Se o favorecido não for o do pedido, parar.
- Observação, número do documento de origem, vencimento, ateste e valores: sempre digitados pela ferramenta a partir do pedido (já é assim na etapa 3).
- Se a ferramenta não conseguir deixar o favorecido certo sem digitar dados bancários, **parar** e avisar; nunca contornar.

## Paradas (nunca tenta de novo sozinha)

Natureza ilegível; elemento fora da tabela; nenhuma NP Optante encontrada em lugar nenhum; favorecido diferente do CNPJ do pedido; mensagem do SIAFI ao trocar situação; campo que não guardou o valor; contas divergentes depois da correção; segunda aba; Chrome fechado.

## Testes

- Unidade: `RegraTipoDespesa` (cada elemento, fora da tabela, 33/36/37/38), escolha do maior número, extração do elemento.
- Telas fictícias sanitizadas: Principal Com Orçamento antes e depois da troca, troca de situação, CONNE com natureza, CONDH por credor. **Pré-requisito:** sanitizar as telas novas com a skill `sanitizar-telas-siafi` e obter uma tela de CONDH por credor com resultado (hoje só existe a de erro `ER0022`).
- Verificação real supervisionada, parando antes de registrar.

## A confirmar no SIAFI real (não dá para saber pelas telas salvas)

1. Formato exato da `div` da natureza (se é irmã direta do `label`).
2. Trocar a situação reinicia empenho, subelemento, valor ou contas do item?
3. As contas A e B mudam sozinhas com a situação, ou precisam ser digitadas?
4. Formato da lista do CONDH por credor e o ano da NP (NP de anos diferentes: maior número vale dentro do mesmo exercício?).
5. Mensagem exata do SIAFI quando situação e tipo não combinam.
6. O CONDH aceita buscar NPs sem filtro de credor (campos obrigatórios `ER0007`)? Se não, como listar "qualquer NP Optante".
7. Com origem de outro credor, o "Copiar de" traz o favorecido e os dados bancários do credor antigo, ou o SIAFI os refaz a partir do emitente das linhas de origem digitadas?
