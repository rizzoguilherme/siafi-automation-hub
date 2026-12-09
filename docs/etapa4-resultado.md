# Etapa 4: resultado da verificação real supervisionada

Início: 08/10/2026. Fluxo por CNPJ (origem escolhida pela ferramenta), parando no Pré-Doc. Sem dado real neste arquivo (sem CNPJ, NE, DH ou valores).

## Teste 1: caso feliz por CNPJ (uma NF, elemento de consumo)

Funcionou de ponta a ponta. Impresso: tipo de despesa CONSUMO (situação DSP101), vencimento sugerido, tamanho máximo do apelido, origem escolhida com pedido de confirmação (respondido `s`). Telas conferidas com tudo `[ok]`: Copiar de, Dados Básicos, Principal Com Orçamento, Dados de Pagamento, Pré-Doc. Terminou em `PAROU AQUI`; nenhum clique em Verificar/Salvar/Registrar feito pela ferramenta.

- Nenhuma correção de situação/empenho/subelemento/contas foi necessária (situação já vinha correta da origem).
- Aviso esperado: Data de Pagamento diferente do vencimento sugerido, porque o vencimento sugerido já tinha passado (o SIAFI usa a data de hoje). Só avisa.
- Banco (pagador) vazio com conta `UNICA`: comportamento observado, sem efeito.

## Dúvidas da spec (respondidas pelo usuário em 08/10/2026)

| # | Dúvida | Resposta |
|---|---|---|
| 1 | A natureza fica numa `div` logo abaixo de `label[for='natureza-despesa']`? | Sim (confirmado no HTML e no teste 1). Falta testar um elemento de outro tipo. |
| 2 | Trocar a situação reinicia o item? | Sim. *Limpar Tela* apaga tudo e sobra só o campo de Situação. Confere com o desenho da spec. |
| 3 | As contas mudam sozinhas com a situação? | Em parte. Verificado no real (troca forçada, 08/10/2026): depois do Limpar Tela as contas voltam com máscara parcial (A: `1.1.5._.1.__.__`, B: `2.1.3._._.__.00`) e a ferramenta digita só os dígitos que faltam. Empenho, subelemento e Liquidado voltam vazios e são redigitados/selecionados. O campo de subelemento tem máscara (`maskedInput('99')`): `fill` não funciona, só digitação tecla a tecla. |
| 4 | NPs de anos diferentes | A NP de um exercício é sempre daquele ano; só a NE pode ser de outro ano. "Maior número" vale dentro do ano da NP. |
| 5 | Mensagem do SIAFI quando situação e tipo não combinam | **Não há erro.** O SIAFI deixa incluir DSP201 com NE e subelemento de consumo e conta de bens imóveis de consumo. A conferência da ferramenta é a única barreira: nunca confiar no SIAFI para barrar. |
| 6 | CONDH sem filtro de credor | Aceita, mas lista todos os credores, outros tipos de documento hábil (AV, DT) e várias páginas. A busca "qualquer NP Optante" precisa filtrar por tipo NP e paginar. |
| 7 | Origem de outro credor | Traz os dados do **credor antigo**. Dados bancários e todos os dados do credor real precisam ser atualizados, e a ferramenta não digita dados bancários: nesse caso ela deve parar e avisar. |

Observação do usuário: a maioria das NPs de Permanente e Serviço tem Dedução, então a ferramenta já para na origem (regra de Optante) antes de precisar ajustar situação. Pode existir caso sem dedução, mas é raro de achar.

## Seletores ou esperas que falharam

Teste 2 (consumo, 1 NF, origem aceita): preencheu até o Principal Com Orçamento (Valor total conferido) e parou com "Perdi a conexão com a aba do SIAFI (PlaywrightException)". A mensagem do Playwright era descartada; a ferramenta agora imprime a primeira linha dela. Falha ocorre depois do Confirmar do Principal, no início de Dados de Pagamento. Repetir o teste para ler o motivo.

## Teste 3: troca de situação forçada (real, 08/10/2026)

Funcionou: Limpar Tela, advertência, situação redigitada, empenho, subelemento, Liquidado e as duas contas corrigidos, valor total e demais telas conferidos, terminou em `PAROU AQUI`. A origem tinha duas NFs e o fluxo seguiu normal. Correções que o teste exigiu: subelemento com máscara, espera do ajax A4J (indicador `ajaxStatusMainframe.start`), seleção de Liquidado e digitação só dos dígitos faltantes das contas.

## Teste 4: recusar a origem e tentar a próxima NP (real, 08/10/2026)

Funcionou. Recusando (`n`) as duas primeiras candidatas, a ferramenta avisou "foi recusada por você como origem", mostrou o aviso acumulado antes de cada nova pergunta e ofereceu a seguinte (número decrescente). Aceitando a terceira (`s`), o fluxo seguiu até `PAROU AQUI` com a troca de situação forçada, igual ao teste 3. Nada foi clicado em Verificar, Salvar nem Registrar. Isso exercita a repetição da pesquisa no CONDH por candidata. A paginação (mais de uma página de NPs) ainda não foi exercitada no real.

## Teste 5: duas NFs, origem por CNPJ, consumo (real, 09/10/2026)

Funcionou de ponta a ponta com **duas NFs** (valor unitário pequeno, sem milhar), origem por CNPJ aceita com `s`, sem troca de situação (DSP101, conta de estoque correta). As duas linhas de Documentos de Origem foram aceitas (`NF.número.APELIDO`); Valor do Documento, Principal Com Orçamento, Dados de Pagamento e Pré-Doc bateram com a soma das NFs. Observação idêntica nos Dados Básicos e no Pré-Doc, com as NFs separadas por espaço. Favorecido conferido pelo usuário. Terminou em `PAROU AQUI`; nada clicado em Verificar/Salvar/Registrar pela ferramenta. Aviso esperado: Data de Pagamento (hoje) diferente do vencimento sugerido. Falta ainda verificar valor com milhar (`1.234,56`).

## Teste 6: elemento de serviço, troca de empenho e conta (real, 09/10/2026)

Funcionou. Tipo de despesa lido como SERVIÇO (situação DSP001), uma NF, origem por CNPJ (a aceita pelo usuário era a mais nova). A origem tinha outro empenho e outra conta de variação patrimonial diminutiva; a ferramenta corrigiu o empenho e a conta (`3.3.2.3.1.99.00`), conferiu subelemento, Liquidado SIM e valor total, e **avisou cada substituição** na tela (`*** AVISO *** ... corrigido (a origem tinha ...)`, mais o contador de avisos da tela). Observação com "Nº" e acentos copiada sem normalizar, igual nos Dados Básicos e no Pré-Doc. Terminou em `PAROU AQUI`. Falta o elemento 52 (permanente).

Dois ajustes saíram deste teste: a Observação das NPs reais termina em `// OPTANTE.` (com ponto final), então a regra de origem passou a aceitar o ponto opcional; e o clique em Retornar do detalhe do CONDH entrou na lista de cliques permitidos.

## Teste 7: vencimento futuro e Data de Pagamento (real, 09/10/2026)

Com vencimento depois de hoje (15/10/2026), o SIAFI preencheu a Data de Pagamento com o próprio vencimento e **não houve aviso**. A divergência só ocorre com vencimento passado (teste 5: o SIAFI usa a data de hoje). Item 4 da lista: os dois casos foram exercitados.

## Erro ER0289 (real, 09/10/2026)

NF com data de emissão posterior ao ateste: o SIAFI recusa a linha (ER0289, emissão deve ser igual ou menor que o ateste). A ferramenta parou, mas com a mensagem "Valor do Documento (0,00) não bate com a soma das NFs", sem citar o ER0289. Pendente: conferência local (emissão <= ateste) antes de abrir o SIAFI e, se possível, mostrar o texto do erro.

## Teste 8: Retornar no detalhe do CONDH e origem com dois itens (real, 09/10/2026)

**Retornar funcionou.** A primeira candidata foi recusada pelo usuário (`n`); a ferramenta clicou em Retornar, a lista voltou na mesma página, a linha conferiu e a segunda candidata abriu sem repetir a pesquisa. A mensagem de avisos acumulados saiu certa. A conferência de página e linha antes de abrir cada candidata não disparou.

**Situação não coberta na v1 (não será corrigida agora).** A origem aceita (a segunda NP) tem **dois itens** na aba Principal Com Orçamento. Depois de *Copiar de* e dos Dados Básicos (tudo `[ok]`), a ferramenta parou com "Esperava um único item na aba Principal Com Orçamento, mas encontrei 2. A v1 só preenche um subelemento." Nada foi preenchido além dos Dados Básicos. O comportamento está de acordo com a v1 (um subelemento por DH), mas a busca de origem só descobre isso no Principal, depois do *Copiar de*, e a DH fica com rascunho aberto no SIAFI.

Opções para depois (v2): ler a aba Principal na própria busca de origem e recusar, com aviso, a candidata que tem mais de um item; ou suportar mais de um item/situação (ver "Incluir Outra Situação" no `CLAUDE.md`). Por ora, o usuário recusa essa origem (`n`) ou informa outra DH de origem.

## Teste 9: valor com separador de milhar (real, 09/10/2026)

Funcionou. Uma NF de `1.234,56` (argumento `1234.56`): o SIAFI aceitou o valor com milhar em todos os campos (Dados Básicos, Valor do Documento, Principal, Dados de Pagamento e Pré-Doc), e a releitura bateu em cada tela. Terminou em `PAROU AQUI`. Duas NFs (teste 5) e milhar (este) estão verificados, embora ainda não juntos.

## Decisões do usuário (09/10/2026)

- Elemento 52 (DSP201) **não será procurado** para teste: é difícil achar uma NP de permanente sem Dedução. Fica sem verificação real.
- Chrome minimizado durante o `PreenchimentoManual`: testado, não trava.
- Rascunhos dos testes: descartados no SIAFI.

## Teste 10: paginação do CONDH (real, 09/10/2026, `PaginacaoManual`, só leitura)

Passou. Credor com 18 DHs em 2 páginas (10 + 8 linhas): o paginador foi lido ("página 1 de 2"), a ferramenta foi à página 2 pelo campo de página, leu as duas, não houve linha repetida entre as páginas e a leitura terminou de volta na página 1. Reabrindo a página 2, a primeira linha foi a mesma da leitura (a ordem se mantém, que é o que a busca de origem exige). Falta exercitar uma **origem aceita na página 2** (abrir o detalhe de uma linha da página 2 e voltar com Retornar à mesma página); a conferência de página e linha antes de abrir cada candidata cobre o risco, mas não foi disparada no real.

## Teste 11: busca de origem em qualquer credor (real, 09/10/2026)

Credor sem NP Optante aceita: as 18 NPs dele foram avaliadas (paginação em 2 páginas, Retornar entre elas) e todas recusadas por Deduções ou por estado, com o motivo impresso na hora. A busca passou para as NPs de qualquer credor: o CONDH aceitou os filtros (Documento Hábil, NP no campo de texto `tipoDH_input`, ano corrente, caixa Realizado), a lista sem credor tem cerca de 590 NPs em 59 páginas (passava do limite de 30), e a leitura **sob demanda** (uma página por vez, da última para a primeira) achou a candidata logo na primeira página lida, a página 59. A ferramenta avisou que a NP é de OUTRO credor antes da pergunta (respondido `s`).

Copiar de e Dados Básicos `[ok]`. No Principal, a origem era de consumo (DSP101) e sem empenho/subelemento legíveis: a ferramenta trocou a situação para DSP001 (serviço), redigitou empenho, subelemento, Liquidado e as duas contas, e avisou cada correção (seis avisos). Depois do Confirmar do Principal o SIAFI respondeu **AT0132**: o favorecido da NP antiga (outro CNPJ) não consta como favorecido do empenho da NE do pedido. A ferramenta parou com a mensagem do SIAFI, sem repetir nada e sem chegar ao Pré-Doc. Causa (explicada pelo usuário): o Código do Credor nos Dados Básicos continuou o da NP antiga, e o SIAFI o propaga para Dados de Pagamento. Resultado de projeto: no real, origem de outro credor para em **Dados de Pagamento**, antes do Pré-Doc que a spec previa. O rascunho ficou aberto no SIAFI.

Detalhe de mensagem: "a origem tinha " aparece vazio para empenho, subelemento e Liquidado porque a troca de situação (Limpar Tela) já os tinha apagado.

## Teste 12: origem de outro credor com troca de credor e favorecido (real, 09/10/2026)

Funcionou de ponta a ponta. Mesmo CNPJ do teste 11 (sem NP Optante própria). A busca sob demanda achou NPs de outro credor na página 59; a primeira resposta foi digitada com um caractere a mais (`s~`) e a ferramenta tratou como recusa (comportamento correto: só `s` aceita), e a segunda candidata foi aceita.

- **Dados Básicos:** o Código do Credor veio com o CNPJ do credor antigo; a ferramenta trocou pelo CNPJ do pedido, releu e avisou (`Credor: esperado ..., corrigido (a origem tinha ...)`). O SIAFI só troca, sem mensagem.
- **Principal Com Orçamento:** troca de situação (DSP101 para DSP001) com empenho, subelemento, Liquidado e as duas contas corrigidos, seis avisos.
- **Dados de Pagamento:** o Favorecido da linha também veio com o credor antigo; a ferramenta o trocou antes do Confirmar (campo `lista_DPgtoOB:0:codigoFavorecido_input`), releu e avisou. Sem o AT0132 do teste 11.
- **Pré-Doc:** o favorecido ficou o do pedido e o SIAFI trouxe os dados bancários do credor certo sozinho (conferidos pelo usuário). A Observação ficou igual à dos Dados Básicos. Terminou em `PAROU AQUI`; nada clicado em Verificar/Salvar/Registrar.

Consequência de projeto: com o credor e o favorecido corrigidos, o guard do Pré-Doc passa e a origem de outro credor segue o fluxo normal até o Confirmar do Pré-Doc. A ideia da v2 de ler dados bancários pela lupa deixa de ser necessária: o SIAFI recarrega o banco do credor trocado.

Testes que ainda faltam: `docs/TESTES-PENDENTES.md`.
