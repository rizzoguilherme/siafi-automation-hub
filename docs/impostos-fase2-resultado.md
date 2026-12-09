# Impostos, fase 2: resultado do teste real e o que ficou registrado

Data: 2026-10-13 e 14 · Branch: `claude/python-tax-script-phase-2-3ixqy3` · 251 testes automáticos (`scripts/`, `py -m pytest -q`)

O usuário rodou o fluxo inteiro no SIAFI e no Reinf reais: **18 beneficiários enviados** e conferidos contra a planilha ("fechou, e bateu"). O script nunca clicou em *Concluir e enviar*; esse clique foi sempre do usuário, com o SERPRO aberto.

## O que existe
| Peça | O que faz |
|---|---|
| `py -m conferencia_impostos.conferir <planilha> --dia-vencimento N` (etapa 1) | Só lê o SIAFI. Além de conferir o GERCOMP, lê por NP a data de emissão contábil, a Natureza de Rendimento e o Pré-Doc de cada dedução (Observação, Base de Cálculo, Total Recolhido) e grava a aba **Reinf** na planilha `- conferido`. |
| `py -m reinf_impostos.preencher <planilha - conferido> --periodo MM/AAAA --cnpj-btl <14 números> [--comecar-no N]` (etapa 2) | Receita (representação) > EFD-Reinf > R-4020. Preenche um beneficiário por vez, **para**, espera o usuário enviar, lê o totalizador e compara com a planilha. |
| `scripts/siafi_core/telas/{receita,reinf,documento_habil}.py` e `seletores/*.toml` | Telas e seletores (núcleo neutro; as automações ficam em `conferencia_impostos/` e `reinf_impostos/`). |
| `scripts/reinf_impostos/impostos.toml` | Quem separa impostos no Reinf (hoje `nomes = ["CORREIOS"]`) e as palavras da Observação de cada imposto. |
| `docs/TESTES-PENDENTES.md` | Comandos e testes que faltam (seção C). |

## Regras definidas pelo usuário (valem como especificação)
- O **login** (gov.br, token) e o **captcha** são do usuário. O script espera e nunca resolve captcha.
- O script **nunca clica** em *Concluir e enviar* nem em *Salvar rascunho*. O fechamento **R-4099** no fim também é do usuário.
- **Um beneficiário já enviado não pode ser preenchido de novo** (declaração duplicada). Por isso `--comecar-no N` e o PAROU que diz se o beneficiário em andamento foi ou não enviado.
- Um beneficiário (Reinf) por **CNPJ**; uma natureza por código; um detalhamento por NP/pagamento. Natureza grupo **17**.
- **Valor bruto = a base de cálculo** (uma vez; as bases dos impostos da mesma NP se repetem e não se somam). Se as bases de uma mesma natureza forem diferentes, o script para.
- **Observação** do detalhamento = a Observação do Pré-Doc (campo "Observações" do quadro do detalhamento).
- **Light/CEDAE** e os demais: par **agregada** (base e retenção agregadas).
- **Correios** (achados pelo **nome** na coluna D da planilha, ou por CNPJ): uma NP com **uma dedução por imposto**; cada Pré-Doc diz na Observação qual imposto (CSLL, PIS/PASEP ou COFINS) e cada um vai no seu par de campos do Reinf, no **mesmo** detalhamento.
- **DAR** (imposto municipal) não entra no Reinf: campo B com rótulo "Código de Receita" (ou "da") = sem natureza.
- **Natureza com um zero a mais** no SIAFI (`170002`) é aceita e normalizada para `17002`, e o resumo avisa qual NP corrigir no SIAFI. Ambíguo (`170020`) para.
- Só entram na aba Reinf as NPs que **conferem** com a planilha.

## O que a tela real mostrou e os HTMLs salvos não mostravam
**SIAFI**
- Deixar o SIAFI na **tela inicial** antes de rodar: uma rodada que parou dentro de um Documento Hábil deixa o GERCOMP antigo escondido na página (campo "não visível"). O script agora espera a tela visível e orienta.
- O rótulo do campo B da DAR é "Código de **Receita**" (com "de"), não "da".

**Receita / gov.br**
- O Chrome da ferramenta tem **perfil separado e novo em cada máquina**: sem as extensões do token/SERPRO o login do gov.br não funciona. Instalar as extensões no perfil da ferramenta (uma vez por máquina) ou entrar por CPF/senha e app gov.br. Cookie banner pode cobrir a página.
- O login pode abrir em **outra aba**: o script olha todas as abas da Receita e recarrega o portal.
- Perfil novo **não tem "Representações Recentes"**: digita o CNPJ, escolhe o perfil **Procurador** e clica em Representar. O **captcha** aparece aí (usuário resolve). Depois fecha o menu pelo **X**.
- A barra de pesquisa: clicar nela; **primeira letra devagar, o resto rápido**; limpar o texto antigo antes. A pesquisa traz vários resultados: escolher o que tem **título contendo "EFD-Reinf"** e **descrição começando com "Declare retenções de tributos"**. O Reinf abre em **aba nova**.
- Boas-vindas: o parágrafo "CNPJ - NOME" **carrega depois** do "Bem vindo !" e o CNPJ pode vir **com máscara**.

**Reinf**
- O tipo de inscrição do estabelecimento **já vem "1 - CNPJ"**: não escolher; só digitar o CNPJ do batalhão (e o do beneficiário). Não usar o atributo `_ngcontent-…` do Angular (muda a cada versão): usar `id` ou `formcontrolname`.
- O campo "Observações" do detalhamento tem `data-testid="observacoes"` (o da natureza tem o mesmo `formcontrolname`).
- Com mais de uma natureza, **achar o "Incluir Novo" pelo código da natureza**, não pela posição (a ordem dos blocos engana; foi o caso da Light).
- Depois do envio, a **área** do totalizador aparece antes da **tabela**: esperar as linhas.
- "Incluir novo pagamento" volta rápido: esperar a tela de inclusão antes do próximo passo.
- O Reinf pode devolver **MS0020 / 429 Too Many Requests** (limite do SERPRO) ao enviar. O script agora mostra a mensagem e **continua esperando**, para o usuário reenviar na mesma tela.

## Pendências e ideias para a próxima etapa
- **Beneficiários 3 e 14** não tiveram o totalizador comparado pelo script (o 3 por um erro já corrigido; o 14 foi enviado no momento do 429). O usuário confere à mão.
- **Aviso de "observação cita imposto" para fornecedores fora da lista** gerou ruído (23 NPs numa rodada). Ajustar quando o usuário trouxer o texto das Observações, ou desligar.
- **Log técnico por máquina** (a spec cita; sem CNPJ, valores nem nomes) ainda não existe.
- **Persistir o progresso** (quais beneficiários já foram enviados) em arquivo local, sem dados sensíveis (índice + hash), para o `--comecar-no` ser automático e à prova de erro.
- **Ritmo de envio:** o 429 é limite do SERPRO; se voltar, considerar pausa entre envios.
- **Sanitizador** (`tools/sanitizar_telas.py`): não troca tokens `eyJ…` (JWT). Três telas da Receita traziam um **CPF real** dentro de um deles; foi trocado nos arquivos, mas **continua no histórico do Git** (commit `1108f4d` e anteriores da pasta `docs/telas-siafi/`). Decidir: reescrever o histórico (exige *force-push*, só com autorização) ou aceitar o risco do repositório privado.
- **Telas salvas ainda sem fixture para o fluxo completo:** quadro de natureza duplicada, tela de erro MS0020, perfil "Procurador" real, captcha.
- **Portar para o app Java** (`siafi-impostos`, arquitetura-alvo em `docs/arquitetura-decisoes.md`) só depois de validado: regras acima, seletores (`receita.toml`, `reinf.toml`, `documento_habil.toml`) e os roteiros de teste são o que se reaproveita.
- **Nova máquina:** instalar Python 3.11+ e Git, clonar, `git checkout claude/python-tax-script-phase-2-3ixqy3`, `py -m pip install -r requirements.txt` (em `scripts/`), abrir o Chrome da ferramenta com depuração remota e perfil próprio (`--remote-debugging-port=9222 --remote-debugging-address=127.0.0.1 --user-data-dir=<pasta> --no-first-run --no-default-browser-check`), fazer o login do SIAFI e instalar as extensões do token nesse perfil.
