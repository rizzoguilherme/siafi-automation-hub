# Dados locais (SQLite): spec para aprovação

Status: **aprovada pelo usuário em 10/10/2026** (respostas na seção 7). **Fases 1 e 2 feitas em 11/10/2026** (seções 9 e 10); **fase 3 feita em 13 e 14/10/2026** (seção 11); **fase 4 (exportar e importar) feita em 17/10/2026** (seção 12), ainda sem teste real. Branch `instalador-sqlite`. Frente A de `docs/proximas-frentes.md`. Escopo escolhido pelo usuário em 10/10/2026: tudo do desenho do `CLAUDE.md` ("Dados locais"), em fases.

## 1. Objetivo
A ferramenta passa a lembrar, por computador, o que já aprendeu: apelido de cada CNPJ, NEs lidas, DHs preenchidas e NFs lançadas. Ganhos para o contador: não redigitar apelido, ver a descrição e a origem sugerida da NE, e ser avisado de NF duplicada.

## 2. Regras que não mudam
- **Nada de dado bancário, senha, PIN ou certificado** no banco. Nem em coluna, nem em texto livre.
- **O Valor a Liquidar nunca vem do banco.** O Conferir sempre relê o CONNE. O banco guarda a última leitura só para exibir ("lido em ...") e para histórico.
- O banco **nunca** decide por si: tudo que ele preenche é sugestão, editável, e o Conferir continua validando contra o SIAFI (origem, tipo de despesa, subelemento, regra de Optante).
- Banco ausente, corrompido ou bloqueado: **a ferramenta funciona como hoje**, avisando uma vez no rodapé. O banco nunca bloqueia Conferir nem Preencher.
- O log técnico continua sem CNPJ, valores, nomes e dados bancários. O banco é dado do usuário, fica só na máquina dele e **nunca** vai para o Git.
- Nenhum acesso ao banco clica ou digita no SIAFI.

## 3. Onde fica
- Arquivo `%LOCALAPPDATA%\siafi-liq\dados.db` (fora do Windows: pasta do usuário, como o perfil do Chrome em `ChromeLauncher.perfilPadrao`). Um usuário por arquivo; sem servidor.
- Dependência: `org.xerial:sqlite-jdbc` (traz o nativo do Windows dentro do jar; confirmar que funciona no pacote do `jpackage`).
- Versão do esquema em `PRAGMA user_version`; migrações em ordem, cada uma numa transação. Banco mais novo que o app: não abrir (somente leitura do aviso).

## 4. Esquema (versão 1; a versão 2, de 14/10/2026, está logo abaixo)
```
credor        (cnpj PK, nome, apelido, atualizado_em)
ne            (numero PK, cnpj, descricao, valor_original, lido_em)
subelemento   (ne, subelemento, valor_a_liquidar, lido_em, PK(ne, subelemento))
dh_lancada    (id PK, ne, cnpj, subelemento, origem, valor_total, np NULL, situacao, criada_em)
nf_lancada    (cnpj, numero_nf, dh_id -> dh_lancada, emissao, valor, PK(cnpj, numero_nf, dh_id))
```
- **Versão 2 (14/10/2026), migração automática sem apagar nada:** `ne.cnpj_favorecido` (o CNPJ do favorecido da NE como o CONNE mostrou) e `dh_lancada.favorecido_ne` (o mesmo, no momento em que a DH foi preenchida); as situações `descartada` passam a `não registrada`. Linhas antigas ficam com as colunas novas nulas ("não verificado"). Uma versão antiga da ferramenta recusa um banco já migrado ("criado por uma versão mais nova").
- Datas em ISO-8601 (texto), valores em texto decimal (`BigDecimal`), nunca `double`.
- `dh_lancada.situacao`: `preenchida` (a ferramenta chegou ao Confirmar do Pré-Doc), `registrada` (o usuário informou o número da NP) ou `não registrada` (o usuário disse que a DH não foi registrada, por exemplo descartou o rascunho ou informou a NP errada; tira a NP e mantém a DH na lista; antes de 14/10/2026 chamava-se `descartada`). A ferramenta **não sabe** se o usuário registrou: só o usuário muda a situação. Há também **Apagar**, que tira a DH e as NFs do banco.
- `credor.nome` vem do favorecido lido no CONNE (nome do favorecido já é lido hoje). Sem dado bancário.

## 5. Arquitetura
- **Portas** (interfaces) em `automacao-dh` (`siafiliq.dh.dados`): `Credores`, `Nes`, `DhsLancadas`. A regra de negócio fala só com as portas; testes usam implementações em memória.
- **Implementação SQLite** no módulo `app` (`siafiliq.app.dados`), com a conexão, as migrações e o JDBC. `siafi-core` e `automacao-dh` não conhecem JDBC (o `ArquiteturaTest` ganha essa regra).
- Acesso ao banco fora da thread da interface e fora da thread do SIAFI (uma thread própria de armazenamento), para um disco lento não travar a janela nem uma leitura do SIAFI.
- Alternativa descartada por enquanto: módulo `siafi-dados` separado. Só vale se o `automacao-impostos` também precisar do banco; refatorar nesse dia.

## 6. Fases (cada uma termina com a suíte verde e é testável sozinha)
**Fase 1: infraestrutura e apelido por CNPJ.**
- Conexão, migrações, `PRAGMA user_version`, thread de armazenamento, modo "sem banco" com aviso.
- Ao digitar o CNPJ (14 dígitos), o campo Apelido é preenchido se o CNPJ é conhecido; editável. O apelido é salvo quando o Conferir termina com sucesso.
- Teste: banco temporário; banco inexistente, corrompido e somente leitura; migração de v0 para v1.

**Fase 2: NEs, subelementos e credores.**
- O Conferir grava a NE (descrição, valor original), o subelemento (valor a liquidar com a data da leitura) e o credor (nome do favorecido).
- Ao digitar a NE, o formulário mostra "descrição em cache, lida em ..." (só exibição). **A sugestão da DH de origem passou para a fase 3**, porque depende das DHs lançadas, que só existem a partir dela (campo editável; o Conferir valida pela regra de Optante como sempre).
- O "NE nova no cache: parar e oferecer cadastrar" do `CLAUDE.md` deixa de ser necessário: o Conferir já lê o CONNE sempre e cadastra a NE. Registrar essa mudança no `CLAUDE.md` quando aprovada.

**Fase 3: DHs e NFs lançadas, aviso de NF duplicada.**
- No fim do Preencher (Confirmar do Pré-Doc), grava a `dh_lancada` como `preenchida` e as `nf_lancada`.
- No Conferir, NF já lançada para o mesmo CNPJ vira **aviso** no resumo ("NF 5070 já lançada em 10/10/2026, DH preenchida"), **sem bloqueio**. Avisos de DH `não registrada` (antes `descartada`) não aparecem; a chave inclui a data de emissão (ver seção 11).
- Lista simples "DHs lançadas" no menu/cabeçalho, onde o usuário informa o número da NP depois de registrar (`registrada`) marca como `não registrada` ou apaga a DH.

**Fase 4: exportar e importar.**
- Exportar: cópia consistente do banco (`VACUUM INTO`) para o arquivo que o usuário escolher.
- Importar: **substitui** o banco atual, depois de pedir confirmação e de guardar uma cópia de segurança (`dados.db.bak` com data). Não há mesclagem na v1.
- Aviso na tela: o arquivo exportado contém CNPJs e NFs; tratar como dado do órgão.

## 7. Decisões do usuário (10/10/2026)
1. **Importar substitui** o banco atual (com backup automático e confirmação). Sem mesclagem.
2. **NF "lançada" = chegou ao Pré-Doc**; o marcador `não registrada` (antes `descartada`) na lista de DHs lançadas cobre o rascunho descartado. Aprovado.
3. **Lista "DHs lançadas": tabela simples**, da mais nova para a mais antiga, sem filtros. Filtro só se a lista crescer muito; não muda o banco.
4. **Um banco por conta do Windows** (`%LOCALAPPDATA%`). Aprovado.
5. **Apelido sugerido pelo nome do favorecido: depois** (fora da fase 1).

## 8. Fora de escopo
Servidor central, sincronização entre computadores, trilha de auditoria, OCR/PDF, criptografia do arquivo (o disco do computador já é do usuário), qualquer coisa que faça o banco decidir no lugar do SIAFI.

## 9. Fase 1: o que foi feito (10/10/2026, branch `instalador-sqlite`)
- **Porta** `siafiliq.dh.dados.Credores` (`apelido`, `salvarApelido`, `semBanco()`) em `automacao-dh`; nenhuma classe de `siafi-core`/`automacao-dh` conhece JDBC (`ArquiteturaTest.jdbcSoNoApp`).
- **Banco** em `siafiliq.app.dados`: `BancoLocal` (arquivo `%LOCALAPPDATA%\siafi-liq\dados.db`, `PRAGMA user_version`, migração em transação; cria **todas** as tabelas do esquema v1 desde já, mas só `credor` é usada), `CredoresSqlite`, `BancoIndisponivel` e `Armazenamento` (thread própria "armazenamento-local"; o banco abre nela, nunca na thread da janela). Arquivo ilegível ou de versão mais nova: **não é apagado nem alterado**, a ferramenta segue "sem banco" e avisa uma vez no rodapé.
- **Janela:** ao completar 14 dígitos no CNPJ, `CoordenadorLiquidacao.cnpjCompleto` consulta o apelido e `EtapaPedido.sugerirApelido` o preenche **só** se o apelido estiver vazio e o CNPJ ainda for o mesmo (resposta atrasada é ignorada). O apelido é salvo quando o Conferir termina com sucesso. Falha do banco: log técnico `BANCO_LOCAL_FALHOU` e um aviso no rodapé; Conferir e Preencher não são afetados.
- **Dependência:** `org.xerial:sqlite-jdbc:3.47.1.0` no módulo `app`.
- **Testes:** `BancoLocalTest`, `CredoresSqliteTest`, `ArmazenamentoTest`, novos casos em `CoordenadorLiquidacaoTest` e `EtapaPedidoTest`; módulo `app` de 124 para 142, suíte toda verde.
- **Windows (verificado pelo usuário em 10/10/2026, rodando pelo Maven):** o banco é criado em `%LOCALAPPDATA%\siafi-liq\dados.db` (45 056 bytes, esquema v1) e o driver carrega a biblioteca nativa; a suíte inteira passa. Ainda sem verificação no Windows: dentro do pacote do `jpackage`, e a gravação do apelido no Conferir (precisa do SIAFI, dia útil). Aviso inofensivo no console: `System::load ... SQLiteJDBCLoader`; para o instalador, acrescentar `--enable-native-access=ALL-UNNAMED` nas opções de Java.
- **Pacote:** verificado no Linux que o SQLite grava e lê dentro do `app-image` com o Java embutido (`java.sql` entra no runtime). **No Windows:** confirmar que o driver extrai a biblioteca nativa (`.dll`) da pasta temporária e grava em `%LOCALAPPDATA%`; sem isso a ferramenta apenas funciona "sem banco".
- **Fora desta fase:** nome do credor, NEs, DH/NF lançadas, lista, exportar/importar (fases 2 a 4); apelido sugerido pelo nome do favorecido (depois).

## 10. Fase 2: o que foi feito (11/10/2026, branch `instalador-sqlite`)
- **Portas** em `automacao-dh`: `Nes` (`NeLembrada`: NE, CNPJ, descrição, subelemento, último Valor a Liquidar visto, data da leitura; `ne()`, `salvar()`, `semBanco()`) e `Credores` ganhou `salvarNome` e `nome`. O `Resumo` ganhou `Resumo.Leitura` (Valor a Liquidar lido, documento e nome do favorecido do CONNE), preenchido pelo `FluxoDh`; o construtor antigo de 5 argumentos continua valendo.
- **Banco** (`siafiliq.app.dados`): `NesSqlite` (grava `ne` e `subelemento` numa transação; relê o subelemento mais recente) e `CredoresSqlite.salvarNome`/`nome` (não apagam o apelido, e vice-versa). `Armazenamento` implementa `Nes`.
- **Conferir com sucesso** grava, na thread de armazenamento: apelido, NE (com subelemento e valor visto) e o **nome do credor, só se o favorecido da NE for o próprio CNPJ do pedido**. `ne.valor_original` fica sem uso (o CONNE lido não traz o valor original da NE; só o total do subelemento).
- **Formulário:** ao digitar uma NE válida (`333`, `NE333` ou `2026NE000333`), uma dica mostra "Descrição lembrada (lida em ...): ... | Último Valor a Liquidar visto: R$ ... em ... (o Conferir relê o CONNE)". Só informação: o Valor a Liquidar **nunca** vem do banco. A tela ignora respostas de outra NE e esconde a dica se a NE é inválida ou desconhecida. A consulta só roda quando a NE válida muda.
- **Falha do banco:** mesmo aviso único no rodapé; Conferir e Preencher seguem normais.
- **Testes:** `NesSqliteTest`, novos casos em `FluxoDhTest`, `CoordenadorLiquidacaoTest` e `EtapaPedidoTest`.
- **Verificada no uso real em 13/10/2026** (após um Conferir real, pelo usuário): apelido por CNPJ, descrição lembrada da NE e dica com o último Valor a Liquidar visto e a data; `dados.db` criado.
- A fase 3 está na seção 11.

## 11. Fase 3: o que foi feito (13 e 14/10/2026)
- **Porta `DhsLancadas`** (`siafiliq.dh.dados`): `registrarPreenchida(pedido, favorecidoDaNe)`, `nfsJaLancadas`, `listar`, `informarNp`, `marcarNaoRegistrada`, `apagar`, `origemSugerida`; `DhsLancadasEmMemoria` (testes) e `DhsLancadasSqlite` (`siafiliq.app.dados`; DH e NFs numa transação). `Armazenamento` a implementa na thread de armazenamento.
- **Quando grava:** no fim do Preencher, só se ele chegou ao Confirmar do Pré-Doc sem parar; a DH entra `preenchida`. Parada no meio, ou Preencher não confirmado, não grava nada. Só o usuário muda a situação.
- **Aviso de NF já lançada** no resumo do Conferir, **sem bloquear**: a chave é CNPJ + número + data de emissão, e DH `não registrada` não avisa. Ex.: "NF 5070 (emitida em 01/10/2026) já foi lançada em 13/10/2026 (DH preenchida, NP ainda não informada)."
- **Lista "DHs lançadas"** (cartão no menu inicial; `TelaDhsLancadas`): tabela centralizada, da mais nova para a mais antiga, com Data, NE, Credor, Valor, **Credor da NE** (`confere`, `DIFERENTE: <CNPJ>` em amarelo, ou `não verificado`), Situação e NP. Botões **Informar NP** (formato `2026NP000555`; vale em qualquer situação, e numa registrada corrige o número), **Marcar não registrada** (tira a NP) e **Apagar** (os dois com confirmação).
- **Credor da NE:** uma DH preenchida com um CNPJ diferente do favorecido da NE (o Conferir só avisa e deixa seguir) é gravada normalmente, agora com o favorecido lido no CONNE; a coluna acima mostra isso. `ne.cnpj_favorecido` guarda o credor da NE lido no CONNE.
- **CNPJ sozinho:** ao digitar uma NE já conhecida, o campo do CNPJ vazio é preenchido com o credor da NE lido no CONNE (nunca o CNPJ digitado antes, que pode ter sido outro); nunca sobrescreve um CNPJ digitado.
- **Sugestão da DH de origem:** com NE e CNPJ válidos, uma dica azul mostra a NP da última DH `registrada` da mesma NE (senão, do mesmo CNPJ), com botão **Usar**; nunca preenche o campo sozinha. É reavaliada ao voltar da lista.
- **Conferir e Preencher mais claros:** faixa de situação ("Tudo certo" ou "N avisos"), um cartão por aviso, o pedido em grade e, no Preencher, um cartão por tela com selos OK, AVISO e INFO (telas com aviso abrem sozinhas). O aviso de correção do Principal diz o que a origem **tinha antes da troca de situação** e sinaliza campo que estava vazio.
- **Fora desta fase:** exportar e importar (fase 4).
- **Verificada no uso real em 13 e 14/10/2026 (pelo usuário):** lista, aviso de NF já lançada (e que outra data de emissão não avisa), recusa de NP fora do formato, dica da DH de origem, avisos claros e os ajustes de 14/10. **Aprovado sem teste real:** informar a NP e ver o aviso passar a "DH registrada, NP ...". **Ainda sem teste real:** CNPJ sozinho pelo credor da NE com uma NE real, Apagar e Marcar não registrada com dados reais.

## 12. Fase 4: o que foi feito (17/10/2026)
- Tela "DHs lançadas": botões **Exportar dados…** e **Importar dados…** (seletor de arquivo `*.db`), com o aviso de que o arquivo tem CNPJs e NFs (dado do órgão).
- **Exportar:** `VACUUM INTO` (`TransferenciaDados.exportar`), cópia consistente com o app aberto; substitui o arquivo de destino (o seletor já confirmou).
- **Importar (substitui, sem mesclar):** o arquivo escolhido só é lido. Uma cópia temporária é conferida (esquema desta ferramenta, `integrity_check`, recusa versão **mais nova** que o app) e migrada para a versão atual (arquivo de versão anterior vale). O usuário vê "Agora: ... / Arquivo: ..." e confirma (Cancelar é o padrão). Depois: backup `dados.db.bak-AAAAMMDD-HHMMSS` ao lado do banco, troca do arquivo e reabertura; se algo falhar, o banco antigo volta.
- Tudo roda na thread de armazenamento; nenhuma ação no SIAFI. Testes: `TransferenciaDadosTest` (ida e volta, arquivo que não é banco, banco de outro assunto, versão mais nova, versão anterior migrada, arquivo inexistente) e caso novo em `TelaDhsLancadasTest`.
