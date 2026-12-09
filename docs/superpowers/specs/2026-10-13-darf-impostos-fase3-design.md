# Impostos, fase 3: NP de recolhimento da DARF (DCTFWeb → SIAFI) — especificação

Data: 2026-10-13 · Branch: `claude/python-tax-script-phase-2-3ixqy3` · Laboratório Python (`scripts/`), nunca o produto final; portar para o app Java (`automacao-impostos`) só depois de validado no SIAFI real.

## Objetivo
Depois da fase 2 (Reinf R-4020 enviado), o usuário transmite a DCTFWeb e baixa a **guia de pagamento (DARF numerada) em PDF**. O script lê o PDF e inclui no SIAFI a **NP de recolhimento** dessa DARF (`incdh`, copiando a última NP do credor 170010), parando **antes** de *Verificar Consistência*, *Salvar Rascunho* e *Registrar* (cliques do usuário).

## Regras de segurança (herdadas do CLAUDE.md, valem inteiras)
- Nunca clicar em *Verificar Consistência*, *Salvar Rascunho*, *Registrar*, nem em *Descartar*.
- A ferramenta **não faz login** e **não opera a Receita/DCTFWeb**: a parte da DCTFWeb é do usuário (o script só orienta). Nunca transmite declaração.
- Nunca digitar senha, PIN, dados do certificado nem dados bancários (banco/agência/conta). **O código de barras da DARF não é dado bancário** e é digitado (autorizado pelo usuário em 2026-10-13, ver "Decisões").
- Divergência, tela inesperada, mensagem do SIAFI ou sessão caída: **parar**, destacar onde parou e o que o SIAFI respondeu. Sem nova tentativa automática, sem pular campo.
- Aba única: qualquer outra aba com página no Chrome da ferramenta faz o script parar (aba em branco é permitida).
- Log técnico por máquina sem CNPJ, valores, nomes, DOC N, recibo nem código de barras.
- Cliques novos autorizados por esta fase (só no `incdh`): *Incluir Outra Situação* (Principal Sem Orçamento) e *Limpar Tela* com o modal *Confirmar*. Ambos só alteram o rascunho da DH.

## Fluxo

### 1. Orientação da DCTFWeb (nenhum clique do script)
O script imprime o passo a passo e espera o usuário digitar "pronto":
1. Página inicial da Receita Federal, pesquisar `dctfweb`, abrir o primeiro resultado.
2. Conferir se **Débito apurado** bate com o total da planilha.
3. Editar; *Expandir/Contrair* duas vezes; conferir os valores (ex.: `6147-06 PRODUTOS-RETIDO POR ORGAO PUBLICO`).
4. Se conferir: Voltar, *Transmitir Declaração*, *Transmitir sem efetuar vinculações*.
5. Baixar o PDF da guia de pagamento e informar o caminho (aqui ou no cartão 4).

### 2. Leitura e validação do PDF (`darf_impostos/guia_pdf.py`)
O PDF é de texto (sem OCR). Campos extraídos (exemplo real de 13/10/2026, valores abaixo são os do exemplo):

| Campo | No PDF | Uso |
|---|---|---|
| DOC N | `Número do Documento 07.16.26286.0361329-1` → 17 dígitos `07162628603613291` | Observação; Número Doc. Origem; Processo do Pré-Doc |
| Recibo da declaração | `Nº Recibo Declaração: 50000538022685` | Observação (DECLARAÇÃO N) |
| Período de Apuração | `setembro/2026` / `PA:09/2026` | Observação (`MM/AAAA`) |
| Vencimento | `20/10/2026` (e "Pagar este documento até") | Vencimento dos Dados Básicos; Observação (VENC) |
| Data de emissão | rodapé `13/10/2026 18:58:18` | Data de emissão da linha de origem |
| Valor Total | `17.010,39` | Observação; Valor da linha de origem; Valor do Documento; valor do recolhimento |
| Códigos | `6147 9.405,29 · 6190 7.500,78 · 6228 1,55 · 6230 1,01 · 6243 4,65 · 8739 97,11` | uma situação do Principal Sem Orçamento por código |
| Código de barras | 4 blocos `11 dígitos + DV` (`85800000170 0` …) | 8 campos da Entrada Manual (cada bloco = 11 dígitos num campo e o DV no seguinte) |

Conferências que **param** o script se falharem:
- soma dos códigos = Valor Total (ao centavo);
- DOC N do código de barras (blocos 3 e 4) bate com o DOC N da capa;
- valor do código de barras (bloco 1) bate com o Valor Total;
- vencimento da capa = "Pagar até" = vencimento do código de barras;
- vencimento ainda não passou; PDF com 1 página e todos os campos achados; cada código com valor;
- Observação final ≤ 468 caracteres; DOC N com 17 dígitos (limite do campo Número Doc. Origem e do Processo).

### 3. Origem no CONDH
`condh`, Credor/Devedor `170010`, Tipo NP, ano corrente, Realizado; escolher a NP de **maior número**. Mostrar ao usuário (número, valor, data) e pedir confirmação. Recusado → próxima NP da lista (mesmo critério da etapa 4). Módulo novo `siafi_core/telas/condh.py` (a lógica de busca já existe no app Java; telas em `docs/telas-siafi/condh-*.html`).

### 4. Preenchimento (`incdh`)
Seletores do `incdh` já mapeados em `docs/telas-siafi/incdh-mapa.md`; telas novas desta fase: `incdh_principal_sem_orcamento.html`, `incdh-dados-pgt-imposto.html`, `incdh-pre-doc-imposto.html`.

1. `incdh`; Tipo de Documento `NP`; *Copiar de*; número da NP de origem; confirmar.
2. **Dados Básicos** (conferir antes que a cópia **não** trouxe linha de origem; se trouxe, parar):
   - Observação (≤ 468): `RECOLHIMENTO DARF NUMERADO, DOC N <DOC N>, DECLARAÇÃO N <recibo>, PERÍODO DE APURAÇÃO <MM/AAAA>, VENC <dd/mm/aaaa> NO VALOR DE R$ <total>`.
   - Vencimento = o do PDF. Ateste = data de hoje (dia do preenchimento).
   - *Incluir* uma linha de origem: data de emissão = a do PDF; Número Doc. Origem = DOC N; valor = Valor Total; Emitente não é alterado. *Confirmar* a linha.
   - *Confirmar Dados Básicos*. Conferir que o *Valor do Documento* lido = Valor Total.
3. **Principal Sem Orçamento** (aba `form_manterDocumentoHabil:abaPrincipalSemOrcamentoId`). A cópia traz **uma** situação (a do mês anterior); se vier mais de uma aba de situação, parar. Um item por situação (não existe "incluir linha"):
   - *Limpar Tela* + *Confirmar* do modal.
   - Para cada código, na ordem do PDF: Situação `PSO060` ("PAGAMENTO DARF NUMERADO - DCTFWEB"; conferir o nome lido), Fonte de Recurso `1491980007`, Categoria de Gasto `P`, Código de Recolhimento DARF, Valor; *Confirmar*; reler e conferir (código, valor, total da situação). Entre um código e o seguinte, *Incluir Outra Situação*.
   - Ao final conferir o total do Principal Sem Orçamento = Valor Total.
4. **Dados de Pagamento:** conferir a data prevista de pagamento (deve ser o vencimento; se divergir, **avisar**); linha única: Recolhedor = Código da UG Emitente (lido da tela do `incdh`, não digitado pelo usuário; `160777` no exemplo), Base de Cálculo `0,00`, Valor do Recolhimento = Valor Total, Multa e Juros `0,00` (conferir; divergente: parar). *Confirmar*. Abrir o Pré-Doc.
5. **Pré-Doc (DARF):** Observação igual à dos Dados Básicos; Período de Apuração = último dia do mês anterior ao do vencimento (deve coincidir com o último dia do mês do PA do PDF, senão parar); Recurso `3` (`VINCULACAO_PAGAMENTO`); Processo = DOC N; código de barras em **Entrada Manual** (rádio `radioCodigoBarra:0`, que já vem marcado), 8 campos `codigoBarraManual1..8`. Ler de volta tudo e conferir. *Confirmar*.
6. **Parar.** Mostrar o resumo final (DOC N, total, códigos, vencimento) para o usuário conferir na tela e fazer *Verificar Consistência* e *Registrar* por conta própria.

## Estrutura
```
scripts/
  darf_impostos/
    guia_pdf.py        leitura e validação do PDF (texto), dataclass Guia
    observacao.py      monta a Observação e o Período de apuração
    preencher.py       orquestra: orientação, PDF, CONDH, incdh; main/CLI (TerminalIO)
  siafi_core/
    telas/condh.py              busca da NP de maior número por credor
    telas/incdh.py              copiar de, Dados Básicos (origem), Dados de Pagamento
    telas/principal_sem_orcamento.py  Limpar Tela, situações, Incluir Outra Situação
    telas/predoc_darf.py        Pré-Doc de DARF (barras, recurso, processo, período)
    seletores/{condh,incdh,pso,predoc_darf}.toml
  tests/darf_impostos/  tests/core/test_{condh,incdh,pso,predoc_darf}.py
```
Dependência nova: biblioteca de leitura de texto de PDF (a definir no plano; `pypdf` ou `pdfplumber`). O núcleo (`siafi_core`) continua sem importar automação.

Comando: `py -m darf_impostos.preencher <guia.pdf>`.

## Testes
- PDF sintético com a **mesma estrutura** do real e dados falsos; casos de falha de cada conferência (soma, DOC N, vencimento, valor do código de barras, PDF vencido).
- Telas salvas servidas pelo teste (padrão dos testes de `siafi_core`) para cada tela nova, incluindo as regras de parada (mais de uma situação na cópia, mensagem do SIAFI, Multa/Juros ≠ 0).
- Teste de arquitetura (núcleo não importa automação) continua valendo.
- Depois, **teste real supervisionado pelo usuário**, parando antes de qualquer registro. Roteiro em `docs/impostos-fase3-roteiro-teste-real.md` (a escrever no plano).

## Decisões do usuário (2026-10-13)
- A DCTFWeb é feita à mão; o script só orienta e espera o PDF.
- Uma situação `PSO060` por código; a cópia traz uma situação e se usa *Limpar Tela*.
- Recolhedor = Código da UG Emitente da própria tela; Ateste = data do preenchimento; PDF ilegível/ausente = parar.
- Código de barras digitado em Entrada Manual (não é dado bancário).

## Pontos a confirmar na revisão desta spec ou no primeiro teste real
- Valor da linha de origem dos Dados Básicos = Valor Total (não dito explicitamente pelo usuário).
- A cópia da NP do 170010 não traz linha de origem (se trouxer, o script para e mostra).
- O SIAFI aceita *Confirmar* de uma situação sem sair da aba e *Incluir Outra Situação* abre nova aba/situação com os campos vazios (a tela salva só mostra a primeira situação).
- Seletor do "Código da UG Emitente" para ler o recolhedor (a definir no plano a partir das telas; se não achar, parar).
- Mensagens do SIAFI (AT0048/ER0287 e outras) como modal: já tratadas como "parar e mostrar".
- O módulo de CONDH por credor em Python ainda não existe; depende de telas já salvas, e a ausência de uma tela de CONDH por credor com resultado e várias páginas está registrada nas pendências do CLAUDE.md.

## Fora desta fase
Operar a DCTFWeb/Receita, transmissão, pagamento da DARF, leitura do número da NP depois do registro, NPs de impostos que não sejam DARF numerada (DAR, GPS), mais de uma guia por execução.
