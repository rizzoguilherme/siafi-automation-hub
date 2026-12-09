# DH NP Não Optante (material) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Preencher no SIAFI a inclusão de DH NP Não Optante de material (elementos 30 e 52), com a aba Dedução, parando no Pré-Doc.

**Architecture:** O fluxo das Optantes não muda. O Não Optante entra por classes e ramos novos, escolhidos só quando o `PedidoDh` traz `DadosDeducao`: uma regra de origem própria (estratégia `RegraDeOrigem` injetada na busca), um cálculo de tributos, páginas novas em `siafi-core` para a aba Dedução e o Pré-Doc da Dedução, e um ramo `NaoOptante` no `PreenchimentoDhService`. A interface só ganha o bloco de três campos.

**Tech Stack:** Java 21, JavaFX (só `siafi-app`), Playwright (Chrome headless nos testes), JUnit 5, Maven (`sh ./mvnw`).

**Spec:** `docs/superpowers/specs/2026-10-22-nao-optante-design.md`

## Global Constraints
- A ferramenta **nunca** clica em *Verificar Consistência*, *Salvar Rascunho* nem *Registrar*. Os únicos botões novos permitidos são os listados nas Tasks 5, 6 e 7 (inclui o *Incluir* do favorecido no pagamento, previsto no fluxo do usuário), cada um com rótulo normalizado estrito em `DhPermissions`.
- Nunca digitar nem guardar senha, PIN, certificado ou dados bancários; dados bancários só são exibidos.
- Seletores só em `siafi-core/src/main/resources/br/tesouraria/siafi/seletores/*.properties`, nunca no código.
- **Código de Recolhimento = 4 dígitos (`\d{4}`); Natureza de Rendimento = 5 dígitos (`\d{5}`).**
- Percentuais aceitos (lista fechada): 2,2 / 1,24 / 5,85 / 7,05 / 9,45; outro valor é recusado no Pedido, antes de abrir o SIAFI.
- Composição: 2,2 = IR 1,2 + CSLL 1; 1,24 = IR 0,24 + CSLL 1; 5,85 = IR 1,2 + CSLL 1 + COFINS 3 + PIS/PASEP 0,65; 7,05 = IR 2,4 + CSLL 1 + COFINS 3 + PIS/PASEP 0,65; 9,45 = IR 4,8 + CSLL 1 + COFINS 3 + PIS/PASEP 0,65.
- Valor por tributo = base × alíquota, `RoundingMode.HALF_UP` a 2 casas; a soma tem que ser igual ao Valor da Receita calculado pelo SIAFI, senão parar mostrando a diferença.
- Data de Vencimento e de Pagamento da Dedução: dia 20 do mês seguinte à emissão contábil; se não for dia útil (arquivo de feriados), avança 21, 22... até o primeiro dia útil. As duas datas são iguais.
- Só material: elementos 30 (DSP101) e 52 (DSP201). Serviço (35, 39, 40) e os demais: parar com "Não Optante de serviço ainda não suportado (exige Detacustos)".
- Observação da Dedução: `DARF NF {números separados por espaço}: IR (1,2/100) R$ 2,88 - CSLL (1/100) R$ 2,40` (tributos na ordem da composição acima, alíquota com vírgula e sem zeros à direita, máximo 234 caracteres no Pré-Doc da Dedução; os Dados Básicos aceitam 468; valor com milhar sai como `R$ 1.234,56`).
- Recurso do Pré-Doc da Dedução = `3`; Período de Apuração = data de emissão contábil.
- Valor do Documento e valor do Principal Com Orçamento = soma das NFs (bruta); valor do favorecido em Dados de Pagamento = soma das NFs − Valor da Receita.
- Recolhedor = CNPJ do credor do pedido. A ferramenta sempre confere a aba Dedução, sobrescreve o que divergir (Código, Natureza, Recolhedor) e avisa.
- **O caminho das Optantes não pode mudar de comportamento:** toda assinatura pública existente continua válida (novos parâmetros entram por sobrecarga, com o comportamento Optante como padrão).
- Testes: `PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1 sh ./mvnw -q test` (sem saída = passou). Testes que abrem o Chrome só rodam com `SIAFI_TESTE_CHROME` apontando para o Chromium; sem ela ficam ignorados. Telas fictícias: `docs/telas-siafi/`; não abra os `.html` inteiros (use Grep por id).

## Review Focus
- Optante com `DadosDeducao` nulo: nenhum ramo Não Optante pode executar (teste de regressão em `OrigemRule`, `BuscaOrigemService`, `PreenchimentoDhService`, `PedidoStep`).
- Vários NFs: base da Dedução = soma das NFs e Observação com todos os números de NF.
- Emissão contábil em dezembro: o dia 20 cai em janeiro do ano seguinte (e pode precisar do feriado de 2027).
- Percentual digitado com ponto (`2.2`) ou sem vírgula (`2,20`): normalizar para a lista fechada ou recusar com mensagem clara.
- Desmarcar Não Optante depois de preencher os campos: limpa e esconde, e o pedido volta a ser Optante sem resíduo.
- Aba Dedução sem linha de Recolhedor, ou com mais de uma: parar (não adivinhar qual linha ajustar).
- Soma dos tributos diferente do Valor da Receita do SIAFI por centavos: parar com a diferença.

---

### Task 1: `DadosDeducao` e `TributosDeducao`

**Files:**
- Create: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/deducao/DadosDeducao.java`
- Create: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/deducao/TributosDeducao.java`
- Test: `siafi-dh/src/test/java/br/tesouraria/siafi/dh/deducao/DadosDeducaoTest.java`, `TributosDeducaoTest.java`

**Interfaces:**
- Produces:
  - `public record DadosDeducao(String percentual, String codigo, String natureza)` com construtor compacto que normaliza e valida: `percentual` aceita `2,2`, `2.2`, `2,20`, `2,2%` e guarda a forma canônica (`2,2`, `1,24`, `5,85`, `7,05`, `9,45`); `codigo` `\d{4}`; `natureza` `\d{5}`; lança `IllegalArgumentException` com mensagem para o usuário. Método `TributosDeducao tributos()`.
  - `public final class TributosDeducao` com `public record Tributo(String nome, BigDecimal aliquota, BigDecimal valor)`, `static TributosDeducao de(String percentualCanonico, BigDecimal base)`, `List<Tributo> tributos()`, `BigDecimal valorDaReceita()` (soma dos valores), `static List<String> percentuaisAceitos()`.

- [ ] **Step 1: Write the failing tests**
  - `TributosDeducaoTest.doisVirgulaDois_sobre240` : `de("2,2", new BigDecimal("240.00"))` → tributos `[IR 1,2 → 2,88; CSLL 1 → 2,40]`, `valorDaReceita()` = `5,28`.
  - `noveVirgulaQuarentaECinco_sobre1000` : IR 48,00; CSLL 10,00; COFINS 30,00; PIS/PASEP 6,50; receita 94,50.
  - `umVirgulaVinteEQuatro_sobre100` : IR 0,24; CSLL 1,00; receita 1,24.
  - `arredondaMeioCentavoParaCima` : `de("2,2", new BigDecimal("0.50"))` → IR 0,01 (0,006), CSLL 0,01 (0,005).
  - `DadosDeducaoTest`: `2.2`, `2,20` e `2,2%` viram `2,2`; `3,0` lança; codigo `614` e `61470` lançam; natureza `1700` e `170011` lançam; `new DadosDeducao("2,2","6147","17001")` é válido.
- [ ] **Step 2: Run** `sh ./mvnw -q -pl siafi-dh -am test -Dsurefire.failIfNoSpecifiedTests=false -Dmaven.test.failure.ignore=true -Dtest='TributosDeducaoTest,DadosDeducaoTest'` — Expected: FAIL (classes inexistentes).
- [ ] **Step 3: Implement** as duas classes nos arquivos acima. Tabela de composição como mapa imutável percentual → lista de (nome, alíquota); nomes: `IR`, `CSLL`, `COFINS`, `PIS/PASEP`.
- [ ] **Step 4: Run** o mesmo comando — Expected: PASS.
- [ ] **Step 5: Commit** `git add siafi-dh && git commit -m "feat(dh): dados e tributos da dedução do Não Optante"`

### Task 2: Data da Dedução e Observação da DARF

**Files:**
- Create: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/deducao/DatasDeducao.java`
- Create: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/deducao/ObservacaoDeducao.java`
- Test: `siafi-dh/src/test/java/br/tesouraria/siafi/dh/deducao/DatasDeducaoTest.java`, `ObservacaoDeducaoTest.java`

**Interfaces:**
- Consumes: `Feriados.ehDiaUtil(LocalDate)` (`siafi-core`), `TributosDeducao` (Task 1), `NotaFiscal`.
- Produces: `DatasDeducao.vencimento(LocalDate emissaoContabil, Feriados feriados): LocalDate`; `ObservacaoDeducao.montar(List<NotaFiscal> nfs, TributosDeducao tributos): String`; `ObservacaoDeducao.LIMITE = 234`.

- [ ] **Step 1: Write the failing tests** (usar `Feriados` carregado dos arquivos reais 2026/2027, como `VencimentoTest`)
  - `emissaoEmOutubro_dia20ENovembroEFeriado_vaiPara23` : emissão 2026-10-29 → 2026-11-23 (20/11/2026 é Consciência Negra; 21 e 22 são fim de semana).
  - `dia20Domingo_vaiParaSegunda21` : emissão 2026-11-05 → 2026-12-21 (20/12/2026 é domingo).
  - `dia20Util_naoAvanca` : emissão 2026-12-10 não serve; usar emissão 2026-07-03 → 2026-08-20 (quinta-feira, dia útil).
  - `dezembroVaiParaJaneiro` : emissão 2026-12-10 → 2027-01-20 (quarta-feira).
  - `ObservacaoDeducaoTest.umaNf` : NF 4730, base 240,00, `2,2` → `DARF NF 4730: IR (1,2/100) R$ 2,88 - CSLL (1/100) R$ 2,40`.
  - `varias NFs` : NFs 4730 e 4731 → começa com `DARF NF 4730 4731: `.
  - `quatroTributos` : `9,45` sobre 1000,00 → `... IR (4,8/100) R$ 48,00 - CSLL (1/100) R$ 10,00 - COFINS (3/100) R$ 30,00 - PIS/PASEP (0,65/100) R$ 6,50`.
  - `acimaDoLimite` : texto com mais de 234 caracteres lança `IllegalArgumentException`.
- [ ] **Step 2: Run** `sh ./mvnw -q -pl siafi-dh -am test -Dsurefire.failIfNoSpecifiedTests=false -Dmaven.test.failure.ignore=true -Dtest='DatasDeducaoTest,ObservacaoDeducaoTest'` — Expected: FAIL.
- [ ] **Step 3: Implement.** `vencimento`: `YearMonth.from(emissao).plusMonths(1).atDay(20)`, avança com `plusDays(1)` até `ehDiaUtil`. Valores com vírgula e `R$ `; alíquota via `stripTrailingZeros().toPlainString()` com vírgula.
- [ ] **Step 4: Run** — Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(dh): data da dedução (dia 20) e Observação da DARF"`

### Task 3: Pedido e entrada com `DadosDeducao`

**Files:**
- Modify: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/PedidoDh.java`
- Modify: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/fluxo/EntradaDh.java`
- Modify: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/Observacao.java`
- Test: `PedidoDhTest`, `EntradaDhTest`, `ObservacaoTest` (existentes, em `siafi-dh/src/test/...`) mais casos novos

**Interfaces:**
- Consumes: `DadosDeducao` (Task 1).
- Produces:
  - `PedidoDh` ganha o último componente `DadosDeducao deducao` (nulo = Optante). **Manter o construtor atual de 9 argumentos** (delegando com `null`). Novos: `boolean naoOptante()`; `observacao()` usa o fecho conforme `naoOptante()`; `BigDecimal valorDaReceita()` (só Não Optante; lança `IllegalStateException` se Optante); `BigDecimal liquido()` = `total()` − receita.
  - `EntradaDh` ganha o último componente `DadosDeducao deducao` (nulo = Optante), mantendo todos os construtores e `deTextos` atuais; novo `deTextos(..., String ugDaNota, String percentual, String codigo, String natureza)` — os três textos vazios = Optante; algum preenchido sem os outros = `IllegalArgumentException("Preencha Percentual, Código e Natureza.")`. `validar()` repassa `deducao` ao `PedidoDh`.
  - `Observacao.montar(String descricaoNe, NumeroNE ne, List<NotaFiscal> nfs, boolean naoOptante)`; a forma de 3 argumentos continua devolvendo o fecho `// OPTANTE`. Fecho Não Optante: `// NÃO OPTANTE` (com acento, como no CLAUDE.md; **confirmar com o usuário no teste real** que as NPs Não Optantes reais terminam assim; a regra de origem normaliza e aceita as duas grafias).

- [ ] **Step 1: Write the failing tests**
  - `PedidoDhTest.optanteContinuaIgual` : pedido de 9 argumentos tem `naoOptante()` falso e `observacao()` igual à de hoje (termina em `// OPTANTE`).
  - `PedidoDhTest.naoOptanteTemFechoELiquido` : NF 240,00 + `DadosDeducao("2,2","6147","17001")` → `observacao()` termina em `// NÃO OPTANTE`, `valorDaReceita()` = `5,28`, `liquido()` = `234,72`.
  - `EntradaDhTest.deTextosComTresCamposVazios_eOptante` e `...comPercentualSemCodigo_lanca` e `...comCodigoDe3Digitos_lanca`.
  - `ObservacaoTest.fechoNaoOptante`.
- [ ] **Step 2: Run** `sh ./mvnw -q -pl siafi-dh -am test -Dsurefire.failIfNoSpecifiedTests=false -Dmaven.test.failure.ignore=true -Dtest='PedidoDhTest,EntradaDhTest,ObservacaoTest'` — Expected: FAIL.
- [ ] **Step 3: Implement** como descrito. Records: acrescentar o componente e as sobrecargas; `PedidoDh` compacto não valida nada novo (a validação está em `DadosDeducao`).
- [ ] **Step 4: Run** o comando acima e depois `sh ./mvnw -q -pl siafi-dh -am test` — Expected: PASS (toda a suíte do módulo, provando que as Optantes não mudaram).
- [ ] **Step 5: Commit** `git commit -m "feat(dh): pedido e entrada com dados de dedução (Não Optante)"`

### Task 4: Regra de origem Não Optante e busca por tipo

**Files:**
- Create: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/regras/OrigemNaoOptanteRule.java`
- Create: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/regras/RegraDeOrigem.java`
- Modify: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/preenchimento/BuscaOrigemService.java` (usos de `OrigemRule` nas linhas ~271, ~404, ~421; `motivosDoCatalogo`; textos "Optante" das mensagens)
- Modify: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/fluxo/DhService.java` (passar a regra ao `Contexto`)
- Test: `OrigemNaoOptanteRuleTest`, `BuscaOrigemNaoOptanteTest` (novos); `OrigemRuleTest`, `BuscaOrigemPreferenciaTest`, `ClassificacaoNpTest` **sem alteração**

**Interfaces:**
- Produces:
  - `interface RegraDeOrigem { Avaliacao avaliar(LinhaDh, DetalheDh); Avaliacao avaliarLista(LinhaDh); List<String> motivosDoCatalogo(NpCatalogada); String rotulo(); }` com constantes `RegraDeOrigem.OPTANTE` (delega às funções atuais de `OrigemRule` e a `BuscaOrigemService.motivosDoCatalogo`, rótulo `Optante`) e `RegraDeOrigem.NAO_OPTANTE` (`OrigemNaoOptanteRule`, rótulo `Não Optante`).
  - `OrigemNaoOptanteRule.avaliar/avaliarLista` aceitam só se: documento é NP e o detalhe é o da lista; estado `REALIZADO`; **Deduções > 0**; **Encargos = 0,00**; o detalhe **tem** a aba Dedução; a Observação normalizada termina em `// NAO OPTANTE` (com ou sem ponto final). Lista todos os motivos de recusa, como `OrigemRule`.
  - `BuscaOrigemService.Contexto` ganha o componente `RegraDeOrigem regra` (nulo = `OPTANTE`); construtor de 4 argumentos e `Contexto.NENHUM` continuam. O catálogo filtra por `regra`: Optante mantém a conferência atual; Não Optante só considera `ClassificacaoNp.NAO_OPTANTE` com `temAbaDeducao()` verdadeiro e deduções > 0.
  - `DhService` passa `RegraDeOrigem.NAO_OPTANTE` no `Contexto` quando `entrada.deducao() != null`.

- [ ] **Step 1: Write the failing tests**
  - `OrigemNaoOptanteRuleTest`: aceita `LinhaDh` Realizada, Deduções `5,28`, Encargos `0,00`, detalhe com aba Dedução e Observação `... // NÃO OPTANTE`; recusa (um teste por motivo, todos os motivos listados juntos quando há mais de um): Deduções `0,00`; Encargos `1,00`; sem aba Dedução; Observação terminando em `// OPTANTE`; estado diferente de Realizado.
  - `BuscaOrigemNaoOptanteTest` (usa `escolherEntre` com o `Abridor` em memória, como `BuscaOrigemPreferenciaTest`): com `Contexto(regra = NAO_OPTANTE)`, uma Não Optante é aceita e uma Optante é recusada; com `Contexto.NENHUM`, uma Optante é aceita e uma Não Optante é recusada (**regressão**).
  - `regraOptantePadraoNaoMudaMensagens`: `RegraDeOrigem.OPTANTE.motivosDoCatalogo(np)` devolve a mesma lista que o método atual para os três valores de `ClassificacaoNp`.
- [ ] **Step 2: Run** `sh ./mvnw -q -pl siafi-dh -am test -Dsurefire.failIfNoSpecifiedTests=false -Dmaven.test.failure.ignore=true -Dtest='OrigemNaoOptanteRuleTest,BuscaOrigemNaoOptanteTest'` — Expected: FAIL.
- [ ] **Step 3: Implement.** As mensagens de `BuscaOrigemService` que dizem "Optante" passam a usar `regra.rotulo()`; com `OPTANTE` o texto continua idêntico (confirmar pelos testes existentes).
- [ ] **Step 4: Run** `sh ./mvnw -q -pl siafi-dh -am test` — Expected: PASS, incluindo `OrigemRuleTest`, `BuscaOrigemPreferenciaTest` e `ClassificacaoNpTest` sem edição.
- [ ] **Step 5: Commit** `git commit -m "feat(dh): regra de origem Não Optante e busca por tipo"`

### Task 5: Aba Dedução no `incdh` (`siafi-core`)

**Files:**
- Create: `siafi-core/src/main/resources/br/tesouraria/siafi/seletores/incdh_deducao.properties`
- Modify: `siafi-core/src/main/java/br/tesouraria/siafi/core/seletores/Seletores.java:20-21` (acrescentar `"incdh_deducao"` em `TELAS`)
- Create: `siafi-core/src/main/java/br/tesouraria/siafi/core/telas/DeducaoIncdhPage.java`
- Modify: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/DhPermissions.java` (novas chaves, abaixo)
- Test: `siafi-dh/src/test/java/br/tesouraria/siafi/core/telas/DeducaoIncdhPageTest.java`; `DhPermissionsTest` (existente) ganha casos

**Interfaces:**
- Produces (`DeducaoIncdhPage(Navegador)`):
  - `void abrirAba()` — clica `incdh.deducao.aba` e espera o painel (`id^='form_manterDocumentoHabil:listaDeducao:'`).
  - `record CamposDeducao(String ugPagadora, String codigo, String natureza, int linhasDeRecolhedor, String recolhedor)`; `CamposDeducao ler()`.
  - `void digitarCodigo(String)`, `void digitarNatureza(String)`, `void digitarDatas(LocalDate vencimento, LocalDate pagamento)`.
  - `void editarRecolhedor(String cnpj, BigDecimal base)` — digita o recolhedor e a base de cálculo na linha em edição.
  - `BigDecimal calcularReceita(String percentualCanonico)` — abre o popup `%`, confere a base, digita o percentual, clica Calcular, espera o valor em Receita, lê e devolve; **não** confirma.
  - `void confirmarCalculo()` — Confirmar do popup; `void confirmarLinha()` — Confirmar da linha; `void confirmarPainel()` — Confirmar do painel Dedução.
  - `void abrirPredocDaDeducao()` — clica `listaDeducao:0:btnPredoc` (só habilita depois dos dois Confirmar).
- Chaves novas em `DhPermissions` (rótulo normalizado estrito): cliques `incdh.deducao.aba` = `DEDUCAO`, `incdh.deducao.popup_calcular` = `CALCULAR`, `incdh.deducao.popup_confirmar` = `CONFIRMAR`, `incdh.deducao.linha_confirmar` = `CONFIRMAR`, `incdh.deducao.painel_confirmar` = `CONFIRMAR`, `incdh.deducao.botao_predoc` = `PRE-DOC`, `incdh.deducao.abrir_calculo` (botão `%`, sem texto: a permissão fixa o id); campos `incdh.deducao.codigo`, `incdh.deducao.natureza`, `incdh.deducao.data_vencimento`, `incdh.deducao.data_pagamento`, `incdh.deducao.recolhedor`, `incdh.deducao.base`, `incdh.deducao.popup_percentual`. Nunca o Descartar do painel, o Excluir Selecionados, `modal_limpar_*` nem `btnExcluirAcrescimos`.
- Seletores (ids da tela `incdh_aba_deducao*.html`, prefixo `form_manterDocumentoHabil:`): aba `abaDeducaoId`; código `listaDeducao:0:campoInscricaoA_deducao_input_darf_input`; natureza `listaDeducao:0:campoInscricaoB_deducao_input_inscr_input`; datas `listaDeducao:0:dataVencimentoDeducao_calendarInputDate` e `...dataPagamentoDeducao_calendarInputDate`; recolhedor `...deducao_tabela_recolhimentos_recolhedor_input`; base `...deducao_tabela_recolhimentos_base_calculo_input`; botão `%` `...deducao_tabela_recolhimentos_showModalCalcReceita`; popup `listaDeducao:0:valorPercentualModalReceita_input`, `...valorBaseCalculoModalReceita_input`, `...botaoCalcularValorReceita`, `...botaoConfirmarCalculoValorReceita`; linha `...deducao_tabela_recolhimentos_painel_confirmar`; painel `listaDeducao_painel_confirmar`; valor da receita `...deducao_tabela_recolhimentos_valor_recolhimento_input`. **Confirmar cada id contra o HTML com Grep antes de gravar**; onde a linha em edição tiver índice, usar prefixo/sufixo como já feito em `incdh_darf.properties`.

- [ ] **Step 1: Write the failing tests** (`NavegadorDeTeste`, ignorados sem `SIAFI_TESTE_CHROME`)
  - `lerNaAbaCopiada`: com `incdh_aba_deducao.html`, `ler()` devolve código `6147`, natureza `17001`, a UG pagadora que a fixture sanitizada mostra (ler o valor da própria fixture com Grep) e `linhasDeRecolhedor` = 1.
  - `lerDepoisDosDoisConfirmados`: com `incdh_aba_deducao_depois_dos_dois_confirmados.html`, o botão do Pré-Doc existe e `abrirPredocDaDeducao()` não lança.
  - `popupCalculo`: com `incdh_aba_deducao_pop_up_calculo_de_receita.html`, `calcularReceita("2,2")` com a página fixa devolve o valor exibido (a fixture é estática: o teste só prova que os seletores do popup resolvem e que o valor é lido; o cálculo real fica para o teste real).
  - `DhPermissionsTest`: as chaves novas estão permitidas com os rótulos acima; `btnVerificarConsistencia`, `salvarRascunho_botao`, `btnRegistrar`, `listaDeducao_painel_cancelar` e `deducao_tabela_recolhimentos_painel_limpar` **não** são permitidos.
- [ ] **Step 2: Run** `SIAFI_TESTE_CHROME=... sh ./mvnw -q -pl siafi-dh -am test -Dsurefire.failIfNoSpecifiedTests=false -Dmaven.test.failure.ignore=true -Dtest='DeducaoIncdhPageTest,DhPermissionsTest'` — Expected: FAIL.
- [ ] **Step 3: Implement** seletores, permissões e a página. Seguir `IncdhPage`/`AcoesDeTela` para esperas e parada (`ParadaNoSiafiException` com onde parou e o que o SIAFI disse). Linha de Recolhedor ausente ou duplicada: parar.
- [ ] **Step 4: Run** o comando — Expected: PASS (testes de Chrome ignorados se a variável não existir; dizer isso no relato).
- [ ] **Step 5: Commit** `git commit -m "feat(core): aba Dedução do incdh (seletores, permissões e página)"`

### Task 6: Pré-Doc da Dedução e Pré-Doc de pagamento (OB Crédito)

**Files:**
- Create: `siafi-core/src/main/resources/br/tesouraria/siafi/seletores/incdh_predoc_deducao.properties` (registrar em `Seletores.TELAS`)
- Create: `siafi-core/src/main/java/br/tesouraria/siafi/core/telas/PredocDeducaoIncdhPage.java`
- Modify: `siafi-core/src/main/java/br/tesouraria/siafi/core/telas/IncdhPage.java` (método de seleção do tipo de OB, se faltar)
- Modify: `DhPermissions` (chaves abaixo)
- Test: `PredocDeducaoIncdhPageTest`; `DhPermissionsTest`

**Interfaces:**
- Produces:
  - `PredocDeducaoIncdhPage(Navegador)`: `void preencher(String recurso, LocalDate periodoApuracao, String observacao)`; `record Lido(String recurso, LocalDate periodo, String observacao)`; `Lido ler()`; `void confirmar()` (só o Confirmar do Pré-Doc, `btnConfirmarPredoc`).
  - `IncdhPage.garantirTipoOb(String rotulo)` — se `tipoOBSelect` não mostra `OB Crédito`, seleciona-o e confirma a troca (`btnConfirmarTrocaTipoOB`); nunca `btnExcluirPredocConfirmar`.
- Seletores: partir de `predoc_darf.properties` (`predocDarfModal_recursoItens`, `predocDarfModal_periodoApuracao_calendarInputDate`, `observacaoPredoc`, `btnConfirmarPredoc`) e da fixture `docs/telas-siafi/predoc_deducao.html`; tipo de OB `tipoOBSelect`.

- [ ] **Step 1: Write the failing tests** (Chrome, ignorados sem a variável)
  - `preencherNaFixtureDoPredocDaDeducao`: com `predoc_deducao.html`, `preencher("3", LocalDate.of(2026,10,29), "DARF NF 4730: IR (1,2/100) R$ 2,88 - CSLL (1/100) R$ 2,40")` seguido de `ler()` devolve os mesmos valores (se a fixture não aceitar escrita, o teste prova que os seletores resolvem).
  - `garantirTipoObComFixtureDoPredoc`: com `incdh_nao_optante_pre_doc.html`, `garantirTipoOb("OB Crédito")` não clica em nenhum botão proibido.
  - `DhPermissionsTest`: `incdh.predoc_deducao.confirmar` = `CONFIRMAR`; recurso, período e observação nos campos permitidos; `btnExcluirPredocConfirmar` continua proibido.
- [ ] **Step 2: Run** `... -Dtest='PredocDeducaoIncdhPageTest,DhPermissionsTest'` — Expected: FAIL.
- [ ] **Step 3: Implement.** **Antes de gravar os seletores, confirmar com Grep em `predoc_deducao.html` que os ids de Recurso e Período são os de `predoc_darf.properties`; se forem outros, usar os da fixture e registrar a diferença no relato.**
- [ ] **Step 4: Run** — Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(core): Pré-Doc da Dedução e tipo de OB Crédito"`

### Decisões do usuário depois das Tarefas 1 a 6 (22/10/2026; valem para as tarefas 7 em diante)
- **Edição da linha de Recolhedor:** a linha entra em edição com o *Incluir* da Lista de Recolhedores e fica editável até o primeiro *Confirmar*; para alterar um campo, clica-se em cima dele. Nunca *Alterar Selecionados* (rótulo proibido no Navegador). Logo, `DeducaoIncdhPage.editarRecolhedor` passa a: usar o `input` se ele já existe; senão clicar no texto do campo a alterar (chave nova, permitida) e conferir que o `input` apareceu; se a Lista de Recolhedores não tem linha, clicar *Incluir* (chave nova, permitida); se o `input` não aparecer, parar. Esse ajuste em `DeducaoIncdhPage`, `incdh_deducao.properties` e `DhPermissions` faz parte da Task 7.
- **Sem modal de confirmação:** o primeiro *Confirmar* trava a linha em edição; o segundo trava aquela situação específica e habilita o Pré-Doc. Qualquer modal que aparecer é inesperado: parar sem clicar.
- **`incdh.principal.limpar_tela_confirmar` NÃO muda:** é o Confirmar do modal "Limpar Tela" que a Optante usa de propósito na troca de situação do Principal. A regra "nunca `modal_limpar`" deste plano vale só para a aba Dedução (o `Excluir Selecionados` e seus modais), que não têm chave permitida.
- **Limite da Observação do Pré-Doc da Dedução = 234** (tela); Dados Básicos = 468. Já aplicado em `ObservacaoDeducao.LIMITE`.
- **Milhar** na Observação da DARF é aceito (`R$ 1.234,56`).
- **Exceção de segurança aceita:** `btnConfirmarTrocaTipoOB` liberado só para `incdh.predoc.tipo_ob_confirmar`; `btnExcluirPredocConfirmar` segue proibido em todas.
- **Período editável do Pré-Doc da Dedução:** id inferido do Pré-Doc de DARF; confirmar no teste real.
- **Origem informada ("mesma NE") para Não Optante:** passa a ser conferida pela `OrigemNaoOptanteRule` (Task 7b). Para Optante o comportamento atual não muda.
- **Sugestão "Usar" do banco local:** para Não Optante só oferece DH lançada classificada como Não Optante (Task 7c); para Optante continua sem filtro.

### Task 7: Ramo Não Optante no `PreenchimentoDhService` e no `DhService`

**Files:**
- Modify: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/preenchimento/PreenchimentoDhService.java` (751 linhas: abrir por trechos; passos em `preencherDadosBasicos` ~124, `preencherPrincipalComOrcamento` ~191, `preencherDadosDePagamento` ~267, `preencherPreDoc` ~318, `preencherTudo` ~427)
- Modify: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/fluxo/DhService.java` (`conferir` ~199, `preencher` ~307)
- Modify: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/fluxo/Resumo.java`
- Create: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/preenchimento/PreenchimentoDeducao.java`
- Test: `PreenchimentoDeducaoTest`, `DhServiceNaoOptanteTest` (novos); testes existentes de `PreenchimentoDhService` e `DhService` sem alteração

**Interfaces:**
- Consumes: Tasks 1–6.
- Produces:
  - `Resumo` ganha `BigDecimal valorDaReceita()` e `BigDecimal liquido()` (delegam ao `pedido`; nulos/`null` para Optante), `boolean naoOptante()`; `avisos` ganha, quando Não Optante, o aviso fixo `"Código, Natureza e Recolhedor da aba Dedução serão conferidos e, se diferentes do pedido, sobrescritos (você vê o aviso na tela Dedução)."` (os avisos de divergência real saem no Preencher, porque dependem da aba copiada; isto é um ajuste em relação ao spec seção 6).
  - `DhService.conferir`: com `entrada.deducao() != null` e tipo de despesa que não seja `CONSUMO` nem `PERMANENTE`, lança `ParadaNoSiafiException` (ou o mesmo tipo de recusa que o Conferir já usa para elemento não suportado) com `"Não Optante de serviço ainda não suportado (exige Detacustos)."`, antes de qualquer escrita.
  - `PreenchimentoDeducao(Navegador, PedidoDh, Feriados, LocalDate emissaoContabil)` com `ResultadoTela preencherDeducao()` e `ResultadoTela preencherPreDocDaDeducao()`.
  - `PreenchimentoDhService`: quando `pedido.naoOptante()`, `preencherTudo` executa, nesta ordem: iniciar, Dados Básicos (Observação com fecho Não Optante), Principal, **Dedução**, **Pré-Doc da Dedução**, Dados de Pagamento (valor do favorecido = `pedido.liquido()`; *Incluir* só se não houver favorecido), Pré-Doc final (`garantirTipoOb("OB Crédito")`, Observação = a dos Dados Básicos); Optante segue exatamente a ordem atual.
- Passos da Dedução (em `preencherDeducao`), cada conferência vira um `Conferencia` (OK, INFO ou AVISO) e cada leitura depois de correção confere que "pegou":
  1. `abrirAba`; `ler()` → comparar código, natureza (do pedido) e recolhedor (CNPJ do pedido); onde diferir, digitar, reler e emitir AVISO; UG pagadora só exibida.
  2. `DatasDeducao.vencimento(emissao, feriados)` → `digitarDatas(d, d)`.
  3. `editarRecolhedor(cnpj, pedido.total())`; `calcularReceita(percentual)`; comparar com `pedido.valorDaReceita()` — diferente: `ParadaNoSiafiException` com a diferença; igual: `confirmarCalculo()`.
  4. `confirmarLinha()`, `confirmarPainel()`; conferir "Valor Incluído" = receita (parar se divergir).
- Passos do Pré-Doc da Dedução: `abrirPredocDaDeducao()`; `preencher("3", emissao, ObservacaoDeducao.montar(nfs, tributos))`; `ler()` e conferir; `confirmar()`.

- [ ] **Step 1: Write the failing tests** (navegador falso/`NavegadorDeTeste` como os testes atuais do serviço)
  - `ordemDoNaoOptante`: com um `Navegador`/páginas simuladas que registram chamadas, `preencherTudo` executa as telas na ordem [Dados Básicos, Principal, Dedução, Pré-Doc da Dedução, Dados de Pagamento, Pré-Doc].
  - `ordemDaOptanteNaoMudou`: com pedido sem dedução, a ordem é a de hoje e nenhuma página da Dedução é tocada.
  - `receitaDivergenteParaComDiferenca`: o popup devolve `5,27` para base 240,00 a `2,2` → `ParadaNoSiafiException` cuja mensagem contém `0,01` e nada foi confirmado depois.
  - `codigoDivergenteSobrescreveEAvisa`: a aba traz código `6190`, o pedido `6147` → o código é digitado, relido e o resultado tem um AVISO.
  - `servicoEhRecusadoNoConferir`: elemento 39 com dedução → parada com a frase da spec, sem nenhuma escrita.
  - `valorDoFavorecidoELiquido`: Dados de Pagamento recebe `234,72` para NF 240,00 a `2,2`.
- [ ] **Step 2: Run** `sh ./mvnw -q -pl siafi-dh -am test -Dsurefire.failIfNoSpecifiedTests=false -Dmaven.test.failure.ignore=true -Dtest='PreenchimentoDeducaoTest,DhServiceNaoOptanteTest'` — Expected: FAIL.
- [ ] **Step 3: Implement.** Extrair o mínimo para o ramo; não reescrever os métodos das Optantes. `Resumo` mantém todos os construtores atuais.
- [ ] **Step 4: Run** `sh ./mvnw -q -pl siafi-dh -am test` — Expected: PASS (suíte inteira de `siafi-core`/`siafi-dh`).
- [ ] **Step 5: Commit** `git commit -m "feat(dh): preenchimento do Não Optante (Dedução, Pré-Docs e pagamento)"`

### Task 7b: Conferir a origem informada (Não Optante)

**Files:**
- Modify: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/preenchimento/BuscaOrigemService.java`, `siafi-dh/src/main/java/br/tesouraria/siafi/dh/fluxo/DhService.java` (`conferir`, ramo `!porCnpj`, e `LocalizadorOrigem`)
- Test: `BuscaOrigemNaoOptanteTest` (acrescentar), `DhServiceTest` / `DhServiceNaoOptanteTest` (acrescentar)

**Interfaces:**
- Produces: `BuscaOrigemService.conferirInformada(Navegador navegador, String numeroDh, int ano, RegraDeOrigem regra): List<String>` — abre a DH informada no CONDH (mesma pesquisa "Documentos Hábeis contendo documento" já usada), lê a linha da lista e o detalhe, aplica `regra.avaliar` e devolve os avisos; recusa lança `ParadaNoSiafiException` listando todos os motivos. `LocalizadorOrigem` ganha o método default correspondente (a implementação padrão não faz nada, como hoje).
- Regra de escopo: **só** quando `entrada.deducao() != null` e `!entrada.porCnpj()`. Optante não muda (nenhum teste existente pode ser alterado).

- [ ] **Step 1: Write the failing tests** — Não Optante com DH informada Optante → parada com o motivo "A Observação não termina em ... NAO OPTANTE" e sem nenhuma escrita; Não Optante com DH informada Não Optante → segue; Optante com DH informada → o localizador **não** é chamado (regressão).
- [ ] **Step 2: Run** `sh ./mvnw -q -pl siafi-dh -am test -Dsurefire.failIfNoSpecifiedTests=false -Dmaven.test.failure.ignore=true -Dtest='BuscaOrigemNaoOptanteTest,DhServiceNaoOptanteTest'` — Expected: FAIL; confira o relatório do Surefire de `siafi-dh`.
- [ ] **Step 3: Implement** reaproveitando o leitor do CONDH da busca existente (somente leitura; as chaves de clique já permitidas em `DhPermissions`).
- [ ] **Step 4: Run** a suíte do módulo — Expected: PASS em `siafi-dh`.
- [ ] **Step 5: Commit** `git commit -m "feat(dh): conferir a origem informada do Não Optante"`

### Task 7c: Banco local guarda a classificação da DH lançada

**Files:**
- Modify: `siafi-dh/src/main/java/br/tesouraria/siafi/dh/dados/DhLancadaRepository.java`, `InMemoryDhLancadaRepository.java`, `siafi-app/src/main/java/br/tesouraria/siafi/app/dados/SqliteDhLancadaRepository.java`, `SqliteDatabase.java` (migração v4→v5), `Armazenamento.java`, `LiquidacaoController.java:232` (chamada da sugestão e do registro)
- Test: `SqliteDhLancadaRepositoryTest`, `SqliteDatabaseTest`, `InMemoryDhLancadaRepositoryTest`, `LiquidacaoControllerTest` (acrescentar casos)

**Interfaces:**
- Produces: coluna `classificacao` (texto `OPTANTE`, `NAO_OPTANTE` ou vazio) em `dh_lancada`; banco na versão 5 (migração automática; linhas antigas ficam vazias); `DhLancadaRepository.origemSugerida(String ug, String ne, String cnpj, Optional<ClassificacaoNp> exigida): Optional<String>` (vazio em `exigida` = sem filtro, comportamento de hoje; o método de 3 argumentos continua e delega). Ao registrar uma DH lançada, grava `NAO_OPTANTE` se o pedido tem `deducao()`, senão `OPTANTE`.
- Regra: a janela pede `Optional.of(NAO_OPTANTE)` só com a caixa Não Optante marcada; linhas antigas (classificação vazia) não são oferecidas ao Não Optante. A sugestão é recalculada ao marcar ou desmarcar a caixa.

- [ ] **Step 1: Write the failing tests** — migração v4→v5 preserva as linhas e deixa a coluna vazia; `origemSugerida(..., Optional.of(NAO_OPTANTE))` ignora DH `OPTANTE` e DH de classificação vazia; sem filtro devolve a mesma DH de antes (regressão); registrar um pedido com dedução grava `NAO_OPTANTE`; exportar e importar (`DadosTransferService`) leva a coluna junto e importa banco v4 sem erro.
- [ ] **Step 2: Run** `sh ./mvnw -q -pl siafi-app -am test -Dsurefire.failIfNoSpecifiedTests=false -Dmaven.test.failure.ignore=true -Dtest='SqliteDhLancadaRepositoryTest,SqliteDatabaseTest,InMemoryDhLancadaRepositoryTest,LiquidacaoControllerTest'` — Expected: FAIL.
- [ ] **Step 3: Implement** como descrito. **Segurança dos dados:** a migração não apaga nada e o texto de aviso sobre "faça cópia do `dados.db`" em `docs/ESTADO.md` ganha uma linha para a v5.
- [ ] **Step 4: Run** a suíte do `siafi-app` — Expected: PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(app): banco guarda a classificação da DH lançada"`

### Task 8: Interface (Pedido, Conferir e controlador)

**Files:**
- Modify: `siafi-app/src/main/java/br/tesouraria/siafi/app/ui/liquidacao/PedidoStep.java` (caixa `naoOptante` ~46, 84–86, 249–272)
- Modify: `siafi-app/src/main/java/br/tesouraria/siafi/app/ui/liquidacao/LiquidacaoController.java:329-335` (remover o bloqueio)
- Modify: `LiquidacaoView.java`, `LiquidacaoPane.java` (expor os três textos), `ConferirStep.java` (mostrar dedução e líquido)
- Test: `PedidoStepTest`, `LiquidacaoControllerTest`, `ConferirStepTest` (existentes) com casos novos

**Interfaces:**
- Consumes: `EntradaDh.deTextos(..., ugDaNota, percentual, codigo, natureza)` (Task 3), `Resumo.valorDaReceita()/liquido()` (Task 7).
- Produces: `PedidoStep.percentual(): String`, `codigoRecolhimento(): String`, `naturezaRendimento(): String`; bloco com os três campos visível só com a caixa marcada (`setVisible`/`setManaged`), limpo ao desmarcar; a caixa passa a ser chamada "Não Optante". `LiquidacaoView` ganha `String percentual()`, `String codigoRecolhimento()`, `String naturezaRendimento()`.

- [ ] **Step 1: Write the failing tests**
  - `PedidoStepTest.blocoAparecePorMarcar`: bloco invisível e não gerenciado com a caixa desmarcada; visível ao marcar.
  - `PedidoStepTest.desmarcarLimpaEEsconde`: digita `2,2`, `6147`, `17001`, desmarca → campos vazios e bloco escondido; marcar de novo mostra vazio.
  - `LiquidacaoControllerTest.naoOptanteNaoEMaisBloqueado`: com a caixa marcada e os três campos válidos, o Conferir é chamado (a mensagem "ainda não é suportada" não aparece); sem preencher os campos, mostra a mensagem de `EntradaDh`.
  - `LiquidacaoControllerTest.optanteContinuaIgual`: caixa desmarcada → `deTextos` recebe três textos vazios.
  - `ConferirStepTest`: com resumo Não Optante, aparecem "Valor da Receita" e "Valor líquido"; com Optante, não aparecem.
- [ ] **Step 2: Run** `sh ./mvnw -q -pl siafi-app -am test -Dtest='PedidoStepTest,LiquidacaoControllerTest,ConferirStepTest'` — Expected: FAIL.
- [ ] **Step 3: Implement.** Seguir os estilos de `PedidoStep` (largura vem do pai; campos com `Dicas`); remover o texto "(ainda não suportado)".
- [ ] **Step 4: Run** `PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1 sh ./mvnw -q test` — Expected: PASS (suíte inteira; ArquiteturaTest inclusive).
- [ ] **Step 5: Commit** `git commit -m "feat(app): bloco Não Optante no Pedido e no Conferir"`

### Task 9: Documentação, índice e verificação final

**Files:**
- Modify: `CLAUDE.md` (a linha "Não Optante é recusado na v1" vale agora só para serviço; "Fora da v1" idem), `docs/ESTADO.md` (item 5 "Em aberto"), `docs/INDICE.md` (classes novas), `docs/TESTES-PENDENTES.md` (roteiro do teste real do Não Optante), `docs/referencia-claude-md.md`

- [ ] **Step 1:** Atualizar os documentos listados; o roteiro do teste real lista: material 30 e 52, percentuais 2,2 e 9,45, uma NF e duas NFs, origem do mesmo CNPJ e de outro CNPJ, código/natureza divergentes (sobrescrita), soma diferente da receita (parada), fecho `// NÃO OPTANTE`, Observação da DARF com duas NFs, Recurso 3 e Período; sempre parar antes de salvar.
- [ ] **Step 2:** Run `python -I tools/indice.py verificar` — Expected: sai sem erro.
- [ ] **Step 3:** Run `PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1 sh ./mvnw -q test` — Expected: sem saída (passou).
- [ ] **Step 4:** Rodar a suíte com `SIAFI_TESTE_CHROME` apontando para o Chromium, se disponível, e relatar quantos testes de Chrome rodaram e quantos ficaram ignorados.
- [ ] **Step 5: Commit** `git commit -m "docs: Não Optante (material) no CLAUDE.md, ESTADO, INDICE e roteiro de teste real"`

---

## Self-review (feita ao escrever)
- **Cobertura da spec:** Pedido e validação (Tasks 1, 3, 8); percentuais e tributos (1); data (2); origem e catálogo e sugestão do banco (4 — a sugestão "Usar" do banco local está em `DhService`/`SqliteDhLancadaRepository`; Task 4 passa a regra, e o filtro por classificação da sugestão é conferido no Step 3 da Task 4; se a sugestão não filtrar por classificação, acrescentar o filtro lá); resumo (7, 8); preenchimento (5, 6, 7); dados locais (nada a mudar); testes (todas); documentos (9). O aviso real de sobrescrita sai no Preencher, não no Resumo (ajuste anotado na Task 7).
- **Tipos:** `DadosDeducao`, `TributosDeducao.de`, `DatasDeducao.vencimento`, `ObservacaoDeducao.montar`, `RegraDeOrigem`, `Contexto.regra`, `DeducaoIncdhPage`, `PredocDeducaoIncdhPage` e `PreenchimentoDeducao` têm as mesmas assinaturas onde são consumidos.
- **Pontos que dependem de confirmação no teste real:** fecho `// NÃO OPTANTE` (com acento) das NPs reais; formato da Observação com mais de uma NF; ids de Recurso/Período do Pré-Doc da Dedução (conferir em `predoc_deducao.html`); índice da linha em edição do Recolhedor.
