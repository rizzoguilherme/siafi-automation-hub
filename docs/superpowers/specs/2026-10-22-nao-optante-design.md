# DH NP Não Optante (material): design

Data: 22/10/2026. Status: aguardando revisão do usuário. Substitui a recusa atual de Não Optante ("ainda não suportado") **apenas para material** (elementos 30 e 52). Fonte do fluxo: documento enviado pelo usuário em 22/10/2026 (`Fluxo_Não_Optante.md`). As regras de segurança do `CLAUDE.md` valem sem mudança.

## 1. Objetivo e escopo
Preencher no SIAFI a inclusão de uma NP **Não Optante** de **material** (Consumo 30, DSP101; Permanente 52, DSP201), copiando de uma NP Não Optante e acrescentando o preenchimento da aba **Dedução** (retenção de IR/CSLL e, conforme o percentual, COFINS e PIS/PASEP). Para na tela de Pré-Doc, como a Optante.

**Fora desta fase:** Não Optante de **serviço** (35, 39, 40), que exige Detacustos; percentuais fora da lista fechada; qualquer clique em *Verificar Consistência*, *Salvar Rascunho* ou *Registrar*.

**Princípio de isolamento:** o fluxo das Optantes **não muda**. Nada do que existe hoje para Optante é alterado em comportamento; o Não Optante entra por regras e ramos novos, escolhidos só quando o Pedido marca Não Optante.

## 2. Decisões do usuário (22/10/2026)
1. Ao marcar *Não Optante* no Pedido aparecem três campos: **Percentual**, **Código de Recolhimento** e **Natureza de Rendimento**. Ao desmarcar, somem e são limpos.
2. **Código** = exatamente 4 dígitos. **Natureza** = exatamente 5 dígitos.
3. Percentual é uma **lista fechada** (seção 4). Qualquer outro valor é recusado no Pedido, antes de abrir o SIAFI.
4. A aba Dedução vem copiada da origem com UG Pagadora, Código, Natureza e Recolhedor. A ferramenta **sempre confere, sobrescreve e avisa** (Código e Natureza pelo que o usuário digitou; Recolhedor pelo CNPJ do credor do pedido).
5. **Recolhedor = CNPJ do credor.**
6. Data de Vencimento e de Pagamento da Dedução: **dia 20 do mês seguinte à emissão contábil**; se não for dia útil (fim de semana ou feriado, pelo arquivo de feriados existente), avança 21, 22... até o primeiro dia útil. As duas datas são iguais.
7. Só material nesta fase.

## 3. Pedido (`siafi-app`, `PedidoStep`) e validação (`siafi-dh`)
- A caixa passa a se chamar "Não Optante" (sai o "(ainda não suportado)"). Os três campos ficam num bloco que só aparece com a caixa marcada; desmarcar limpa e esconde.
- `EntradaDh`/`PedidoDh` ganham um dado opcional de dedução (`DadosDeducao`: percentual, código, natureza), presente **só** quando Não Optante. Validação no `PedidoDh`:
  - código: `\d{4}`; natureza: `\d{5}`; percentual: um dos cinco valores da seção 4;
  - elemento diferente de 30 e 52 com Não Optante: recusa com "Não Optante de serviço ainda não suportado (exige Detacustos)" (o elemento só é conhecido no Conferir, que já lê a natureza da despesa no CONNE; a recusa vem ali, antes de qualquer escrita);
  - Optante com dado de dedução preenchido: impossível pela tela; se acontecer, é erro de programação (exceção).
- O `LiquidacaoController` deixa de barrar Não Optante e repassa o pedido.

## 4. Percentuais e tributos
Lista fechada (percentual total, tributos que o compõem):

| Percentual | Composição |
|---|---|
| 2,2% | IR 1,2 / CSLL 1 |
| 1,24% | IR 0,24 / CSLL 1 |
| 5,85% | IR 1,2 / CSLL 1 / COFINS 3 / PIS/PASEP 0,65 |
| 7,05% | IR 2,4 / CSLL 1 / COFINS 3 / PIS/PASEP 0,65 |
| 9,45% | IR 4,8 / CSLL 1 / COFINS 3 / PIS/PASEP 0,65 |

Classe nova `TributosDeducao` (em `siafi-dh`), imutável: dado o percentual e a base, devolve a lista (nome, alíquota, valor) e a soma. Valor por tributo = base × alíquota, `HALF_UP` a 2 casas. **A soma dos tributos precisa ser igual ao Valor da Receita que o SIAFI calcula no popup; se divergir, a ferramenta para e mostra a diferença** (não ajusta sozinha).

## 5. Origem (regras novas; as das Optantes ficam como estão)
- Nova `OrigemNaoOptanteRule` (ao lado de `OrigemRule`, que não é tocada). Aceita só se todas valerem:
  - estado *Realizado*; **Deduções > 0** e **Encargos = 0,00** na lista do CONDH;
  - o detalhe **tem** a aba Dedução;
  - a Observação normalizada **termina em `// NAO OPTANTE`**, com ou sem ponto final;
  - principal com um único item (conferido antes do *Copiar de*, como hoje).
- `BuscaOrigemService` e o catálogo de NPs recebem o tipo (`OPTANTE` ou `NAO_OPTANTE`), com `OPTANTE` como padrão em todas as chamadas existentes. O catálogo já guarda `ClassificacaoNp.NAO_OPTANTE`; a busca por tipo usa essa classificação, e a NP oferecida continua sendo **sempre relida ao vivo**.
- Ordem de busca igual à Optante: DH da mesma NE; depois a Não Optante de maior número do mesmo CNPJ (recusadas avisam o motivo e tentam a próxima); depois qualquer Não Optante (troca do credor dos Dados Básicos, do Favorecido e do Recolhedor pelo CNPJ do pedido, com aviso). Preferência pelo mesmo tipo de despesa da NE.
- Sugestão do banco local ("Usar"): só oferece DH classificada como Não Optante quando o Pedido é Não Optante, e vice-versa.

## 6. Resumo para aprovação
Além do que o resumo mostra hoje: percentual, tributos com valores, **Valor da Receita (dedução)**, **Valor líquido** (soma das NFs − dedução), datas de Vencimento e Pagamento da Dedução, e os avisos de sobrescrita previstos (Código, Natureza, Recolhedor). Tudo editável como já é. O saldo versus Valor a Liquidar continua só aviso e usa o valor **bruto** (soma das NFs).

## 7. Preenchimento (`PreenchimentoDhService`, ramo Não Optante)
Dados Básicos e Principal Com Orçamento seguem o fluxo atual (valor do documento e valor do Principal = soma das NFs, bruta; Encargos 0,00). Depois:

1. **Aba Dedução** (item DDF055, já copiado):
   1. Ler UG Pagadora, Código, Natureza e Recolhedor. Onde divergir do esperado, sobrescrever e **avisar** (ler de volta depois de cada correção; parar se não pegar).
   2. Digitar Data de Vencimento e Data de Pagamento (seção 2, item 6).
   3. Na linha do Recolhedor: Recolhedor = CNPJ do credor; Base de Cálculo = soma das NFs; abrir o popup do botão `%`, conferir a base, digitar o percentual, *Calcular*, esperar o Valor da Receita aparecer, ler e **conferir** com a seção 4, *Confirmar* do popup.
   4. *Confirmar* da linha e depois o *Confirmar* do painel Dedução (os dois são botões da própria DH e fazem parte do fluxo; nunca os de consistência, rascunho ou registro).
2. **Pré-Doc da Dedução:** Recurso **3**; Período de Apuração = data de emissão contábil; Observação no formato
   `DARF NF {números das NFs separados por espaço}: IR (1,2/100) R$ 2,88 - CSLL (1/100) R$ 2,40` (um trecho por tributo, na ordem da seção 4, separados por ` - `; alíquota sem zeros à direita e com vírgula; limite de 234 caracteres do campo Observação do Pré-Doc da Dedução, o `textAreaMaxLength` da tela; os Dados Básicos aceitam 468). Confirmar.
3. **Dados de Pagamento:** se não houver favorecido, *Incluir* (o SIAFI preenche o favorecido); valor do favorecido = soma das NFs − Valor da Receita; conferir contra a tela; *Confirmar*.
4. **Pré-Doc final (OB Crédito):** se o tipo de OB não estiver como esperado, selecionar *OB Crédito*; Observação = a mesma dos Dados Básicos; exibir favorecido, valor e dados bancários **só para conferência** (o usuário preenche os bancários); *Confirmar*.
5. **Parar.** O usuário verifica, salva/registra e clica em "Registrar n° NP" como hoje.

Qualquer divergência, tela inesperada ou mensagem do SIAFI: parar, mostrar onde e o que o SIAFI disse, sem repetir sozinha nem pular campo.

## 8. Dados locais
`dh_lancada` e o catálogo seguem como estão. A DH lançada Não Optante guarda o mesmo que a Optante (sem dados bancários). Sem mudança de esquema nesta fase; se a lista "DHs lançadas" precisar mostrar o tipo, será decisão do plano.

## 9. Testes
- Unitários: `TributosDeducao` (cinco percentuais, arredondamento, soma), validação de código/natureza/percentual no `PedidoDh`, `OrigemNaoOptanteRule` (aceita/recusa por cada condição), data da Dedução (dia 20, fim de semana, feriado, virada de ano), formato da Observação (alíquotas, várias NFs, milhar, limite de 234).
- **Regressão das Optantes:** os testes existentes de `OrigemRule`, `BuscaOrigemService`, `PedidoStep` e `LiquidacaoController` continuam passando sem alteração; testes novos garantem que o caminho Optante não usa nenhum ramo Não Optante.
- Integração com Chrome headless sobre as telas sanitizadas de `docs/telas-siafi/` (`incdh_aba_deducao*.html`, `incdh_dados_pgt_nao_optante.html`, `incdh_nao_optante_pre_doc.html`), via `NavegadorDeTeste`. Os seletores novos (aba Dedução, popup de cálculo, linha de Recolhedor, Recurso e Período do Pré-Doc) entram no arquivo de seletores, nunca no código.
- Interface: `PedidoStepTest` cobre o bloco que aparece, some e limpa.
- Teste real supervisionado pelo usuário, parando antes de salvar (entra em `docs/TESTES-PENDENTES.md`).

## 10. O que não está verificado (entra no plano e no teste real)
- Campos exatos de Recurso e Período de Apuração no Pré-Doc da Dedução (as telas salvas mostram o Pré-Doc de pagamento; confirmar no HTML da dedução ao montar os seletores).
- Formato da Observação da DARF com **mais de uma NF** (o exemplo do usuário tem uma NF).
- Comportamento do SIAFI quando o Código/Natureza copiados divergem do Pedido.
- Se o Valor da Receita do SIAFI e o cálculo `HALF_UP` por tributo sempre coincidem.
- Elementos 30 e 52 com Não Optante no SIAFI real (o 52 ainda não foi testado nem na Optante).

## 11. Documentos a atualizar na implementação
`CLAUDE.md` (a regra "Não Optante é recusado na v1" passa a valer só para serviço), `docs/ESTADO.md`, `docs/INDICE.md` (classes novas; rodar `python -I tools/indice.py verificar`), `docs/TESTES-PENDENTES.md`, `docs/referencia-claude-md.md` (fora da v1).
