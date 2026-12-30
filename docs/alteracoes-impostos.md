# Alterações em impostos na main-paralela

> **Desde 19/10/2026 tudo isto está na `main` (v3).** O texto abaixo é histórico do que mudou em relação à v2.

Branch `main-paralela`, montada em 17/10/2026 a partir da `main` (tag e branch `v2`, commit `3ea471d`). Aqui está tudo o que a **automação de impostos (`siafi-impostos`)** traz a mais que a `main`. **Nada disso foi verificado no SIAFI real**, a não ser o que está marcado como verificado. O que falta testar fica em `docs/TESTES-PENDENTES.md`.

## De onde vem
- Branch `claude/python-tax-script-phase-2-3ixqy3`, inteira (151 commits à frente da `main`), com o merge da própria `main` de 14/10/2026 já feito lá.
- Branch `claude/project-thread-v1qpnp`: correção do Pré-Doc do cartão 4 (sem PR).
- Nenhum conflito entre as duas e a `main` além dos citados no documento de liquidação.

## O que é novo
**Módulo `siafi-impostos`** (menu inicial, Pagamento de Imposto), com a tela JavaFX em `app/ui/impostos`. Quatro cartões guiados:
1. **Planilha:** confere a planilha de impostos contra o GERCOMP. Mostra tabela ao vivo, barra e etapa; guarda arquivo de progresso (`.progresso`), com **Continuar de onde parou** e **Recomeçar do zero**; tempo por NP e estimativa; **Interromper** entre NPs; limite de 60 s por passo no SIAFI.
2. **EFD-Reinf (R-4020):** lê Natureza, data de emissão e Pré-Doc, grava a aba Reinf e preenche o formulário na Receita; para antes de *Concluir e enviar*. Espera o captcha do usuário. **Continuar de onde parou (benef. N)** acha a aba do EFD já aberta, confere o contribuinte e pergunta se o beneficiário N já foi enviado. Usa CNPJ e período da unidade em vez de perguntar.
3. **DCTFWeb:** só orientação manual; aceita o PDF da guia como opcional.
4. **Guia → NP (DARF):** lê o PDF da guia (PDFBox, independente da ordem do texto), confere o CNPJ da guia com o da unidade e para se for outro, e inclui a NP de recolhimento (`incdh`, Principal Sem Orçamento, Pré-Doc de DARF). Mostra o motivo da guia recusada e tem o botão **Retornar ao SIAFI**.

**Unidades Matriz e Secundária:** CNPJ, UG e período guardados por máquina, um estado e um controlador por unidade, uma execução por vez no total, cada unidade com seus cartões. Antes de agir, os cartões 1 e 4 **conferem a UG da unidade e, só com o Sim do usuário, trocam** (padrão Não trocar).

**Qualquer cartão pode ser iniciado**, com confirmação quando está fora de ordem. Há a caixa "Agora é com você" (só com a pergunta), lista de passos por cartão e resumo em painel próprio.

**Núcleo (`siafi-core`) que os impostos usam:** `CondhReader` por credor (NP de maior número), `IncdhPage`, `PrincipalSemOrcamentoPage`, `PredocDarfPage`, `GercompPage`, `DocumentoHabilPage`, `ReceitaPage`, `ReinfPage`, `SessaoReceita` (Receita no mesmo Chrome), `AguardaUsuario`, `AbasAlheias` (Retornar ao SIAFI: fecha as outras abas, só com a permissão dos Impostos), `TrocarUgPage`, `GarantirUg`, `TrocarUgManual`. Seletores novos em `reinf`, `receita`, `gercomp`, `documento_habil`, `incdh_darf`, `pso`, `predoc_darf` e `trocaug`.

## Mudanças de 17/10/2026 (PR 17, visual)
O cartão 4 passou a se chamar **Pagamento da DARF** e o menu inicial chama a tela de **Impostos Retidos**. Cada cartão ganhou uma dica do que a ferramenta faz e do que fica com o usuário. No painel da unidade, **Aplicar** fica na linha dos campos e Matriz/Secundária é um seletor segmentado; o CNPJ é pontuado sozinho. Rótulos, colunas e passos usam nomes por extenso (nota de empenho, nota de pagamento, nota fiscal, documento hábil, unidade gestora). Nenhuma regra de segurança mudou.

## Correção do Pré-Doc do cartão 4 (v1qpnp, 55b9ec5)
O `DarfService` relia o Pré-Doc depois do *Confirmar*, mas o painel já tinha fechado: a leitura esperava os 30 s e parava com "não consegui ler predoc_darf.periodo a tempo". Agora `PredocDarfPage.preencher` **não clica mais**; a leitura de volta vem antes e `confirmar()` é o clique, dado só depois da conferência. Regra de segurança mantida: a ferramenta nunca clica em Verificar, Salvar ou Registrar.

## Já verificado no real (antes desta branch)
Python em `scripts/` (laboratório), fase 2 (EFD-Reinf) e fase 3 (NP da DARF) em 14/10/2026. O porte para Java e as telas de unidades, troca de UG, retomada e passos **ainda não foram testados no real**.

## Mudanças que fiz nesta montagem
- `siafi-core/src/test/resources/seletores-v1-golden.properties`: acrescentei 8 chaves que a branch de impostos criou e o arquivo não tinha (`reinf.legenda_contribuinte`, `reinf.url_caminho`, `reinf.url_site`, `trocaug.confirmar`, `trocaug.menu_configurar`, `trocaug.menu_trocar`, `trocaug.select`, `trocaug.ug_atual`). Sem isso `SeletoresPorTelaTest.padraoTemAsMesmasChavesEValoresDeAntes` falhava (já falhava na branch de impostos; na `main` passa). Nenhum valor antigo mudou.

## Mais de um pagamento de imposto no mesmo mês (29/12/2026, sem teste no real)
Antes, cada unidade guardava uma planilha e uma guia só, e o cartão 3 orientava sempre a declaração original. Agora:
- **Painel "Nº pagamento de imposto de MM/AAAA"**, abaixo da unidade. **Novo pagamento neste mês** pergunta, guarda o anterior e limpa os cartões; **Voltar ao pagamento anterior** desfaz só enquanto o novo estiver vazio.
- **EFD-Reinf:** as notas de pagamento já declaradas no mês ficam de fora. Beneficiário já enviado que ganhou nota nova **não é preenchido**: a ferramenta avisa e ele fica para o usuário retificar à mão. Sem nada novo, para antes de abrir a Receita.
- **DCTFWeb (cartão 3, manual):** do 2º pagamento em diante, 6 passos da **retificadora** (reabrir e fechar o R-4099, conferir o total do mês inteiro, vincular a DARF já paga, emitir só a diferença).
- **Pagamento da DARF:** guia que já chegou ao Pré-Doc no mês gera pergunta antes de abrir o `incdh`; o padrão é parar.
- **Registro do mês (`RegistroDoMes`):** arquivo `impostos-<unidade>-AAAA-MM-<resumo>.properties` ao lado do `unidades.properties`. Guarda só o número do pagamento e resumos SHA-256, sem CNPJ, valor nem número de documento. Arquivo ilegível: avisa, não sobrescreve e o fluxo segue.
- **Limite:** o registro começa vazio. O que foi declarado ou pago antes desta versão, ou em outro computador, ele não conhece.
