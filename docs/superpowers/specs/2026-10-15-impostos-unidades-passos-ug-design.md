# Impostos: unidades (Matriz e Secundária), etapas visuais e troca de UG

Data: 2026-10-15 · Branch: `claude/python-tax-script-phase-2-3ixqy3` · Continua `2026-10-15-impostos-esperas-interromper-liberar-design.md` e `2026-10-15-impostos-planilha-progresso-design.md`.

## Origem (teste real do usuário, 15/10/2026)
1. Toda unidade do Exército tem **dois CNPJ** (matriz e secundário). O secundário está cadastrado na **UG 167xxx**. **Cada CNPJ é um processo à parte**: sua planilha, sua rodada no Reinf, no DCTFWeb e no `incdh`. Hoje o CNPJ do batalhão e o período são perguntados só no cartão 2, em caixa de diálogo, e não dá para redefinir.
2. **Etapas ilegíveis.** Durante o cartão 2 a ferramenta mostra o que faz (naturezas de rendimento, detalhamentos, etc.) em texto corrido e aglomerado; o usuário não técnico não lê tudo. As informações não aparecem na hora em que acontecem: o aviso do captcha continua na tela depois que ele já passou para a aba do EFD-Reinf.
3. **Trocar a UG** no SIAFI fica na tela inicial: *Configurar Acesso > Trocar UG* (o usuário vai salvar o HTML da tela). Isso também entra na **Liquidação**, porque pode haver notas da UG 167.

## Decisões do usuário
- Cada CNPJ roda **separado**, com planilha, progresso de beneficiários, guia e `incdh` próprios.
- CNPJ e período são definidos **no começo** (topo da tela de Impostos), uma vez.
- A troca de UG existe nos Impostos **e** na Liquidação; fica para uma fase posterior, depois do HTML.
- Este spec inclui o item "etapas visuais".

## Fase A: Unidades e estado por CNPJ

**Configuração da unidade** (`siafiliq.impostos.Unidade`, arquivo `%LOCALAPPDATA%\siafi-liq\unidades.properties`, por máquina, escrito pela própria ferramenta; sem banco, senha, PIN nem dado bancário):
- `Unidade { MATRIZ, SECUNDARIA }`, cada uma com `cnpj` (14 números, validado), `ug` (6 números, opcional até a Fase C) e `periodo` (MM/AAAA).
- Arquivo ausente ou ilegível: valores vazios e aviso, nunca erro. O CNPJ é dado do usuário na máquina dele; **não vai para o log técnico**.

**Estado por unidade:** um `EstadoImpostos` e um `ControladorImpostos` por unidade (cartões, andamento, planilha conferida, guia e beneficiários separados). `AcaoReinf` e as demais ações recebem CNPJ e período da unidade; o Reinf **deixa de perguntar** (se faltar, para com "defina o CNPJ e o período no topo").

**Tela (topo da tela de Impostos):** seletor **Matriz | Secundária**, campos **CNPJ** e **UG** da unidade escolhida e **Período (MM/AAAA)**, com **Aplicar**. Validação na hora (14 números, MM/AAAA). Os campos ficam editáveis quando nada roda. Mudar o CNPJ ou o período da unidade zera o progresso de beneficiários dela, com aviso. Trocar o seletor mostra os cartões da outra unidade, sem perder nada de nenhuma.

**Uma execução por vez no total:** há uma só sessão do SIAFI/Chrome; enquanto uma unidade executa, a outra não inicia (o seletor pode ser trocado só para olhar). `ocupado()` considera as duas.

**Conferências por unidade (barreiras de segurança):**
- A Receita é representada com o CNPJ **da unidade escolhida**, e o Reinf confere as boas-vindas com ele (já existe `conferirBoasVindas`).
- Cartão 4: o PDF da guia **traz o CNPJ** (confirmado em 15/10/2026 numa guia real da secundária: o texto tem a linha "CNPJ Razão Social" com o CNPJ mascarado `NN.NNN.NNN/NNNN-NN`, e o nome do arquivo é `GuiaPagamento_<CNPJ de 14 números>_<data e hora>.pdf`). O `GuiaPdf` passa a ler esse CNPJ e o cartão 4 **para antes de tocar no SIAFI** se ele for diferente do CNPJ da unidade escolhida (a mensagem diz qual unidade a guia parece ser). O nome do arquivo só serve de dica, nunca de prova.
- Antes de qualquer cartão que usa o SIAFI, a tela avisa "confira que o SIAFI está na UG de <unidade>" (aviso até a Fase C trocar a UG de verdade).

## Fase B: Etapas visuais para o usuário não técnico

**Modelo (módulo `automacao-impostos`, sem toolkit):** cada cartão tem uma **lista fixa de passos**, cada um com `titulo` curto em português simples, `estado` (`PENDENTE`, `EM_CURSO`, `ESPERANDO_VOCE`, `OK`, `ERRO`) e `detalhe` (uma frase curta). Os fluxos emitem `passo(Fase, id, Estado, detalhe)` no lugar das frases soltas. **O que é seu agora** é um campo do passo `ESPERANDO_VOCE`: some sozinho quando o passo termina.

**Passos por cartão:**
- **1 Planilha:** Ler a planilha · Abrir o GERCOMP e pesquisar · Ler cada NP (n de m, com a tabela atual) · Comparar com a planilha · Gravar o `- conferido.xlsx`.
- **2 EFD-Reinf:** Conferir o login na Receita · **Resolver o captcha (você)** · Representar o CNPJ da unidade · Abrir o EFD-Reinf · **por beneficiário** (n de m): Preencher naturezas e detalhamentos · **Enviar (você, "Concluir e enviar")** · Conferir o totalizador. Resumo curto por beneficiário: "2 naturezas · 5 detalhamentos".
- **3 DCTFWeb:** os 5 passos do roteiro como lista de marcar (já existe), com o mesmo visual.
- **4 Guia → NP:** Ler e conferir o PDF · **Escolher a NP de origem (você)** · Copiar a NP · Dados Básicos · Principal Sem Orçamento · Dados de Pagamento · Pré-Doc · **Conferir e registrar (você)**.

**Tela:** um componente `PainelPassos` por cartão: lista vertical com ícone de estado (○ pendente, ◔ em curso, ✓ feito, ✋ é com você, ✗ erro), título do passo e a frase de detalhe ao lado; passo em curso e `ESPERANDO_VOCE` em destaque; os concluídos recolhem para uma linha. A caixa **"Agora é com você"** aparece **uma só** por cartão, só no passo `ESPERANDO_VOCE` (captcha, SERPRO, Concluir e enviar, escolher NP) e tem o botão **Continuar** (e **Cancelar**) dentro do cartão, no lugar da pergunta que cobre a janela inteira. Quando o passo avança, a caixa some (some o aviso do captcha ao acessar a aba do Reinf).
O texto corrido de hoje (`textoDoCartao`) é substituído pelos passos; o resumo final (conferência, tempos, divergências) continua numa área própria.

**Parada:** o passo com erro mostra `ERRO` com o motivo em português claro (incluindo `MensagensReinf`) e o texto técnico (Tela, Passo, resposta do SIAFI) recolhido em "Detalhes técnicos".

## Fase C: Trocar UG no SIAFI (Impostos e Liquidação) — depende do HTML

- Nova tela `TelaTrocarUg` no `siafi-core` (seletores em `.properties`), para *Configurar Acesso > Trocar UG* na tela inicial do SIAFI. O usuário vai salvar o HTML (a sanitizar antes de guardar em `docs/telas-siafi/`). **A Fase C só começa com o HTML e um teste real supervisionado.**
- Operações: ler a UG atual; se difere da desejada, **pedir confirmação do usuário** ("trocar a UG do SIAFI de X para Y?") e trocar; conferir depois que a UG ficou a esperada, senão parar. Nunca troca sozinha nem tenta de novo.
- Permissões: as chaves de clique/campo da troca entram em `PermissoesImpostos` e `PermissoesDh` **só** para esta operação; nada de Verificar Consistência, Salvar Rascunho, Registrar nem Descartar.
- **Impostos:** o seletor de unidade com a UG preenchida chama "garantir UG" antes do cartão 1 e do cartão 4. **Liquidação:** o formulário ganha o campo "UG da nota" (padrão: a UG atual lida do SIAFI) e a Conferir garante a UG antes de ler; notas da UG 167 usam isso.
- Risco a verificar no HTML/teste real: a troca recarrega a sessão ou pede nova autenticação (token), e o que acontece com a aba única.

## Regras de segurança (inalteradas)
A ferramenta nunca clica em Verificar Consistência, Salvar Rascunho, Registrar nem Concluir e enviar; não faz login; não resolve captcha; não digita senha, PIN nem dado bancário. Trocar a UG só com confirmação explícita do usuário. Log técnico sem CNPJ, valores nem nomes (a configuração de unidades, os passos e a tabela não vão para o log).

## Fora do escopo
Mais de duas unidades por máquina; cadastro de unidades por banco/SQLite; otimização dos tempos de Pré-Doc e aba Dedução (o usuário trouxe: Pré-Doc 8 s, aba Dedução 7 s, abrir NP 4 s por NP; olhar esperas fixas é outra tarefa); trocar a UG da Liquidação sem o HTML.

## Testes
- **Unidades:** gravar/ler `unidades.properties` (arquivo ausente, ilegível, CNPJ inválido, período inválido); estados independentes por unidade (planilha, beneficiários, guia); `ocupado()` cruzado; mudar CNPJ/período zera os beneficiários só da unidade; o Reinf usa o CNPJ da unidade e para sem ele; seletor troca os cartões sem perder o andamento.
- **Passos:** cada fluxo emite a sequência esperada (testes com Gercomp/DocumentoHabil/Telas falsos); `ESPERANDO_VOCE` mostra a caixa e some ao avançar; captcha → representar → abrir Reinf apaga o aviso do captcha; erro mostra motivo claro e detalhes técnicos recolhidos; nenhum rótulo proibido; tabela e tempos do cartão 1 continuam.
- **UG (Fase C):** com telas falsas: UG igual não faz nada; diferente pede confirmação (Cancelar não troca) e confere o resultado; falha para.
- `ArquiteturaTest` verde (módulo `automacao-impostos` sem toolkit).

## Ordem sugerida
A (unidades) → B (passos) → C (UG, depois do HTML). Cada fase termina com suíte verde e teste real supervisionado antes da próxima.

## Riscos e pontos em aberto
- O formato do CNPJ no PDF pode variar entre guias (máscara, quebra de linha): o leitor deve ser testado também com a guia sanitizada de `docs/guias-pdf/`.
- A troca de UG pode derrubar a sessão ou a regra de aba única (Fase C).
- A reorganização para dois estados mexe em `Aplicacao`, `TelaImpostos` e nos testes dos cartões; fazer a Fase A antes da B evita retrabalho.
- As frases dos passos e o visual (ícones, recolher concluídos) são a primeira versão e devem ser ajustados no teste real.

## Adendo: Retornar ao SIAFI e PDF opcional (decisões de 15/10/2026)
- **PDF opcional no cartão 3 (DCTFWeb):** o *Pronto* vale com os 5 passos marcados; o PDF da guia é opcional ali ("PDF da guia (opcional; pode informar no cartão 4)"), porque o cartão 4 já tem *Informar PDF da guia…*. Um PDF escolhido precisa existir. Concluir sem PDF não apaga uma guia já informada. O cartão 4 sem nenhum PDF continua parando com a mensagem de sempre (`AcaoGuia`).
- **Botão "Retornar ao SIAFI" (só no cartão 4):** depois dos cartões 2 e 3 o Chrome da ferramenta fica com as abas da Receita, do EFD-Reinf e da DCTFWeb, e a automação do SIAFI exige uma única aba com página. O botão pergunta antes ("Tem certeza? Essa ação fechará as abas abertas e retornará ao SIAFI.", com *Fechar abas e retornar* e *Cancelar*, que é o padrão) e só então fecha todas as abas menos a do SIAFI (abas em branco também) e traz a do SIAFI para a frente.
  - No core: `Navegador.fecharAbasAlheias()` (lógica em `AbasAlheias`), liberada só pela operação `navegador.fechar_abas_alheias` de `Permissoes.operacoes()`, que existe apenas em `PermissoesImpostos` (padrão e DARF). A DH não a tem. Não chama `conferirAbaUnica` (o objetivo é sair de várias abas).
  - Segurança: a aba ligada à sessão precisa ser reconhecidamente a do SIAFI (`SelecaoAba.ehSiafi`: site `siafi.tesouro.gov.br`; a sessão agora prefere essa aba ao escolher entre várias). Se não for, ou se já foi fechada, nada é fechado ("Não achei a aba do SIAFI; nada foi fechado."). Nunca fecha a aba do SIAFI nem a última aba. A mensagem traz só a contagem ("Abas fechadas: N. O Chrome está de volta ao SIAFI."), sem endereço nem título.
  - No controlador: `ControladorImpostos.retornarAoSiafi()` roda pelo executor com as permissões do cartão 4, recusa com execução em andamento, segura tudo enquanto roda e não muda a situação nem os passos de nenhum cartão. Erro vira mensagem ("Não consegui fechar as abas: <classe>").
