# Conferência de impostos (GERCOMP × planilha) — especificação

Data: 2026-10-09 · Branch: `claude/siafi-tax-verification-script-0z275v`

## Objetivo
Script Python, **somente leitura no SIAFI**, que confere as deduções (DARF) do mês no GERCOMP contra a planilha Excel de controle de impostos, pinta a planilha (verde = confere, vermelho = diverge) e totaliza os valores por código de recolhimento. O usuário confere o resultado na tela preta do SIAFI.

## Regras de segurança (herdadas do CLAUDE.md)
- Nunca clicar em *Verificar Consistência*, *Salvar Rascunho*, *Registrar* nem em qualquer controle de gravação.
- Cliques permitidos: *Pesquisar* (GERCOMP), link da NP (`linkNumeroDocHabil`), *Retornar* (`btnRetornarConsulta`) os botões *primeira página* e *próxima página* do paginador do resultado (autorizados pelo usuário em 2026-10-09, só para ler) e o botão da aba *Dedução* da NP aberta (`form_manterDocumentoHabil:abaDeducaoId`, só se tiver o texto "Dedução" e não estiver selecionado; achado no 1º teste real: a aba só carrega ao ser aberta). Nada além disso.
- Não faz login, não digita senha, PIN ou dado do certificado. O usuário abre o Chrome (perfil separado, porta 9222), faz login com o token A3, e o script se conecta à sessão aberta.
- Qualquer divergência, tela inesperada, mensagem de erro ou sessão caída: **parar**, mostrar onde parou e o que o SIAFI respondeu. Nunca tentar de novo sozinho, nunca pular campo.
- Log técnico por máquina sem CNPJ, valores, nomes nem dados bancários.
- Nunca sobrescrever a planilha original: grava `<nome> - conferido.xlsx`.

## Stack
Python 3, Playwright para Python (CDP), `openpyxl`, `pytest`. Seletores em arquivo separado do código (`seletores.toml`). Feriados lidos de `src/main/resources/siafiliq/feriados/AAAA.txt` (mesmo arquivo do app Java).

## Estrutura
Reestruturada em 2026-10-09 para espelhar a arquitetura-alvo (`docs/arquitetura-decisoes.md`, D1): núcleo reutilizável + regra de negócio da automação.
```
scripts/
  siafi_core/                 núcleo: nunca importa uma automação (há teste que garante)
    erros.py  espera.py  conexao.py  dinheiro.py  calendario.py  seletores.py
    seletores/                um .toml por tela: menu  gercomp  documento_habil
    telas/gercomp.py          navegar, filtros, Pesquisar, paginador, ler resultados, abrir a NP
    telas/documento_habil.py  aba Dedução, ler deduções, Retornar
  conferencia_impostos/       regra de negócio da automação
    periodos.py  planilha.py  conferir.py
  tests/                      core/  conferencia_impostos/  test_arquitetura.py
```
Comando: na pasta `scripts`, `py -m conferencia_impostos.conferir <planilha> --dia-vencimento 22`.

## Filtros do GERCOMP (ids reais dos HTMLs salvos)
| Campo | Id | Valor |
|---|---|---|
| Status | `formComp:combo_status` | `REALIZADO` |
| Pagamento De / Até | `formComp:dataInicialPagamento_calendarInputDate` / `dataFinalPagamento_calendarInputDate` | ver períodos |
| Vencimento De / Até | `formComp:dataInicialVencimento_calendarInputDate` / `dataFinalVencimento_calendarInputDate` | ver períodos |
| Tipo do Compromisso | `formComp:combo_tipoCompromisso` | `DEDUCAO` |
| Agrupar por | `formComp:combo_agrupamento` | `FAVORECIDO_RECOLHEDOR` |
| Botão | `formComp:botao_pesquisar` | clicar e esperar carregar |

UG Pagadora já vem preenchida. Datas no formato `dd/mm/aaaa`. Os valores padrão da tela (data de hoje no pagamento, agrupamento por data) devem ser sobrescritos.

## Períodos (exemplo com hoje = 09/10/2026)
- **Pagamento:** De = 1º dia útil do **mês anterior** (01/09/2026). Até = último dia útil do mês **13 meses à frente** (um mês e um ano; 30/11/2027). Em dezembro de 2026, o "Até" cai em janeiro de 2028. Definido pelo usuário em 2026-10-09. Se faltar o arquivo de feriados do ano do "Até", vale só o fim de semana.
- **Vencimento:** De = 1º dia útil do **mês atual** (01/10/2026). Até = dia 20 a 25 do mês atual, **digitado pelo usuário** a cada execução.
- Dia útil = não é sábado, domingo nem feriado do arquivo de feriados. Se faltar o arquivo do ano necessário, parar com aviso (como o app Java).

## Leitura dos resultados
O resultado vem em páginas (ex.: "página 1 de 3"). O script lê todas, guardando a página de cada NP, e navega até a página certa antes de abrir uma NP (o *Retornar* pode voltar para a página 1).

Cada grupo mostra `Favorecido/Recolhedor: <CNPJ>` e `Total`. Cada linha traz: opção de realização, UG pagadora, data de pagamento, CNPJ, NP (`linkNumeroDocHabil`, ex.: `160777/2026NP000552`), documento de origem, processamento (DF), tipo, documento de realização e valor. Ids terminam em `txtFavorecidoRecolhedor`, `txtValor`, `txtDocumentoOrigem` etc.

## Comparação com a planilha
Planilha-modelo: colunas `CONTA`, `DOC. HÁBIL` (ex.: `NP 552`), `CNPJ`, `NOME`, `VALOR`, `OBS`; tabela lateral `VALOR POR CONTA` (colunas I a L) com `SUMIF` por conta e cabeçalhos de código (6147, 6190…) em K1, L1….
- **Chave:** NP + CNPJ + valor iguais. O número da NP é extraído do sufixo `NP000552` → `552` e comparado com `NP 552`.
- Se a mesma NP tiver mais de uma linha na planilha, os valores são somados (ex.: NP 564 = 219,07 + 115,91).
- Confere → linha verde. NP ausente, CNPJ ou valor diferente → linha vermelha, com o motivo na coluna `OBS`.
- Linhas que não são NP (ex.: `FL`) não são tocadas, apenas sinalizadas no resumo.
- NPs do GERCOMP que não estão na planilha entram no resumo (não são inseridas automaticamente).

## Aba Dedução de cada NP
Para cada dedução (`form_manterDocumentoHabil:listaDeducao:N`) ler:
- Código de Recolhimento DARF (`campoInscricaoA_deducao_output`).
- Recolhedores e valores (`deducao_tabela_recolhimentos_recolhedor_outputText`, `…_valor_recolhimento_output`).

Regras:
- Os códigos lidos vão para uma coluna auxiliar `CÓDIGO DARF` (G).
- **Light:** NP com dois códigos (6190 e 6147) vira duas linhas na planilha, uma por código, com o valor de cada dedução.
- **Vários recolhedores (ex.: CEDAE), regra definida pelo usuário em 2026-10-09:** a **soma** dos valores dos recolhedores (aba Dedução) é comparada com o valor da NP que já está na planilha (o CNPJ do fornecedor não é comparado). Se bater, o script cria uma linha nova por recolhedor (CNPJ, valor e código DARF) e a conta passa da linha original, que guarda o total, para as linhas novas, para o total por conta não contar a NP duas vezes. Se não bater, a linha fica vermelha e nada é criado.
- **DAR (imposto municipal), regra definida pelo usuário no 2º teste real:** o campo da dedução é "Código do Município" e não há código de recolhimento. A NP continua na planilha e é conferida por NP + CNPJ + valor, mas **não entra em nenhuma coluna de código** (coluna G fica vazia). Outro rótulo desconhecido: o script para. **NP que mistura DAR e DARF (3º teste real, NP com duas linhas na planilha):** a planilha tem uma linha para cada item; o código DARF vai só para a linha de mesmo valor (a do DAR fica sem código). Se nenhuma linha tiver o valor do DARF, as linhas ficam vermelhas com a observação e sem código. NP mista com vários recolhedores: o script para.
- Código sem coluna na tabela lateral: criar coluna nova ao lado das existentes.
- Totais por código e conta: fórmulas `SUMIFS(E:E, A:A, <conta>, G:G, <código>)` nas colunas de código. O script não grava valores calculados, só fórmulas, para a planilha continuar recalculando sozinha.
- O código DARF aparece na própria aba Dedução; abrir a Situação só se o teste real mostrar que é necessário.

## Fluxo de execução
1. Conectar ao Chrome (ou abrir e aguardar o login com o token A3).
2. Pedir o dia de vencimento (20 a 25) e o caminho da planilha.
3. Digitar `gercomp` no campo de comando, preencher os filtros, clicar *Pesquisar*, aguardar.
4. Ler a tabela de resultados e comparar com a planilha.
5. Para cada NP: abrir, ler a aba Dedução, voltar.
6. Gravar a cópia da planilha com cores, coluna G, linhas novas e fórmulas.
7. Imprimir o resumo para o usuário conferir na tela preta.

## Erros e parada
Exceção específica `ParouNoSiafi` com a tela, o passo e a mensagem do SIAFI. O script não repete o passo. Se parar no meio, a planilha original continua intacta e a cópia só é gravada ao final.

## Testes
- `periodos`: dias úteis com fim de semana e feriado; virada de dezembro; falta de arquivo de feriados.
- `planilha`: comparação com a planilha-modelo (NP 552 = 88,53 confere; NP 564 soma duas linhas; `FL` ignorada; divergência vira vermelha com motivo); fórmulas `SUMIFS`; coluna nova para código inédito.
- `gercomp` e `np_deducao`: Playwright carregando os HTMLs fictícios de `docs/telas-siafi/` (`gercomp-preenchido`, `gercomp-resultado`, `gercomp-light-exemplo`, `gercomp-cedae-exemplo`) e conferindo os seletores.
- Depois dos testes locais, poucos testes reais supervisionados, sempre somente leitura.

## Etapas de entrega
1. Planilha, períodos e leitura dos HTMLs (sem SIAFI).
2. Conexão e filtros no SIAFI real, só leitura.
3. Leitura das NPs.
4. Fluxo completo com a planilha.

## Pendências
- Testar no SIAFI real o retorno da NP para a lista (`btnRetornarConsulta`) e se o resultado da pesquisa se mantém.
- Confirmar com o usuário o formato de saída das linhas da Light e da CEDAE na planilha real.
- Confirmar se a Situação precisa ser aberta.
