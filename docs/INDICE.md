# Índice do projeto (mapa para gastar poucos tokens)

Leia **este arquivo** e abra só o que a tarefa pede. Estado e próximo passo: `docs/ESTADO.md` (só o topo basta). Regras de segurança e fluxo da DH: `CLAUDE.md`. Para confirmar que este índice está em dia: `python -I tools/indice.py verificar`. Para ver o mapa vivo de classes (linhas e Javadoc de cada uma): `python -I tools/indice.py classes [siafi-core|siafi-dh|app]`.

## Quero mexer em... leia
| Tarefa | Onde |
|---|---|
| Regra de negócio da DH (vencimento, observação, NF, origem, tipo de despesa) | `siafi-dh/src/main/java/br/tesouraria/siafi/dh/` e `dh/regras/` |
| Ordem das telas do `incdh` e o que se digita | `PreenchimentoDhService` (669 linhas: abra por trechos) |
| O que o Conferir lê e monta | `DhService`, `Resumo`, `EntradaDh` |
| Achar a DH de origem no CONDH | `BuscaOrigemService` (regra de Optante e de Não Optante, um item no Principal, preferência pelo tipo de despesa, catálogo), `SelecaoOrigem`, `OrigemRule`, `OrigemNaoOptanteRule` |
| Não Optante de material: aba Dedução, Pré-Doc da Dedução, percentuais, datas, Observação da DARF | `siafi-dh/src/main/java/br/tesouraria/siafi/dh/deducao/` (`TributosDeducao`, `DatasDeducao`, `ObservacaoDeducao`, `DadosDeducao`), `siafi-dh/src/main/java/br/tesouraria/siafi/dh/preenchimento/PreenchimentoDeducao.java`; telas `DeducaoIncdhPage` e `PredocDeducaoIncdhPage` (siafi-core `telas/`); seletores `incdh_deducao.properties` e `incdh_predoc_deducao.properties`; spec `docs/superpowers/specs/2026-10-22-nao-optante-design.md` |
| Catálogo de NPs (varredura e banco) | `CatalogoNpService`, `NpCatalogada`, `ClassificacaoNp`, `NpCatalogoRepository` (porta do banco, em `dh/catalogo`; `emMemoria()` nos testes); tela: `CatalogoNpPanel`, `CatalogoNpTabela` (tabela com a coluna Optante), `AtualizacaoCatalogo` (guarda onde parou e continua dali); spec `docs/superpowers/specs/2026-10-17-melhorias-origem-catalogo-design.md` |
| Clicar, digitar, esperar, parar no SIAFI | `Navegador` (701 linhas: use Grep e leia por trechos) |
| Seletores de uma tela do SIAFI | `siafi-core/src/main/resources/br/tesouraria/siafi/seletores/` (`menu`, `conne`, `condh`, `incdh`, `incdh_darf`, `incdh_deducao`, `incdh_predoc_deducao`) |
| Janela (etapas, botões, estados) | `siafi-app/src/main/java/br/tesouraria/siafi/app/ui/liquidacao/`; estado em `JanelaController`; lógica em `LiquidacaoController` |
| Tema, cores (claro e escuro), ícone, dicas, animação | `siafi-app/src/main/java/br/tesouraria/siafi/app/ui/tema/`, `siafi-app/src/main/resources/br/tesouraria/siafi/app/tema.css` e `siafi-app/src/main/resources/br/tesouraria/siafi/app/icone/` (SVG e PNGs; o `.ico` do atalho fica em `siafi-app/src/dist/`) |
| Conexão com o Chrome, perfil, porta | `siafi-core/src/main/java/br/tesouraria/siafi/core/conexao/` |
| Banco local (apelido, NE, credor) | `siafi-app/src/main/java/br/tesouraria/siafi/app/dados/`; portas em `siafi-dh/src/main/java/br/tesouraria/siafi/dh/dados/`; spec `docs/superpowers/specs/2026-10-10-sqlite-design.md` |
| Pacote, WiX, Controle inteligente, tamanho do ZIP | `docs/jpackage-spike.md`; perfis em `siafi-app/pom.xml`; arquivos do pacote em `siafi-app/src/dist/` |
| Teste real no SIAFI | `docs/interface-javafx-roteiro-teste-real.md`; Não Optante de material: `docs/TESTES-PENDENTES.md`, seção G |
| Nome antigo de classe, pacote, módulo ou pasta (antes de 17/10/2026) | `docs/renomeacao-2026-10-17.md` (de → para completo) |
| Impostos (Python) | `scripts/` (ver abaixo) |

## Módulos e classes (`br.tesouraria.siafi.core` → `br.tesouraria.siafi.dh` → `br.tesouraria.siafi.app`)
O núcleo nunca importa DH nem app; só o `siafi-app` conhece JavaFX e JDBC (`ArquiteturaTest` garante).

**`siafi-core`** (`siafi-core/src/main/java/br/tesouraria/siafi/core/`)
| Pacote | Classes |
|---|---|
| `navegacao/` | `Navegador` (único acesso à página: clicar, digitar, esperar, parar), `Permissions` (o que cada automação pode fazer), `ParadaNoSiafiException` (parada com onde e o que o SIAFI disse), `SessaoIndisponivelException`, `SessaoSiafi` (conexão com o Chrome), `ExecutorSiafi` (thread única do SIAFI), `GuardaDialogos`, `AbasAlheias` (Retornar ao SIAFI: fecha as outras abas, só com a permissão dos Impostos) |
| `conexao/` | `ChromeLauncher` (abre o Chrome, porta, abas), `ChromeLocator`, `EstadoDoChrome` (o que a lista de abas diz do Chrome, sem se ligar a ele), `UltimaUg` (última UG lida, só para mostrar), `ConexaoController` (Abrir Chrome e Conectar), `SiafiConnection`, `ResultadoConexao`, `AbaInfo`, `SelecaoAba`, `LogErros`, `AguardaUsuario` (a ferramenta não segue sem o usuário, por exemplo o login: diz o que fazer e espera o Continuar), `ResultadoLogin` (resultado de conferir o login da Receita; a ferramenta nunca faz login), `SessaoReceita` (Receita/EFD-Reinf no mesmo Chrome e na mesma aba do SIAFI) |
| `telas/` | `ConneReader` (NE, natureza, favorecido), `UgReader` (UG logada, do cabeçalho), `CondhReader` (lista e detalhe da DH), `DetalheDh`, `DeducaoDarf` (Código DARF e Natureza da aba Dedução do CONDH), `ItemEmpenho`, `LinhaDh`, `PrincipalOrcamento`, `NpCondh` (NP realizada da lista do CONDH por credor), `AcoesDeTela` (cliques e campos comuns às telas do `incdh`), `CamposDePagina` (cliques e campos fora do SIAFI: Receita e EFD-Reinf), `TelaReader` (leitores de texto do GERCOMP e do Documento Hábil), `GercompPage` (filtros, leitura das NPs, abrir NP), `DocumentoHabilPage` (DH aberta do GERCOMP: aba Dedução, Pré-Doc, Retornar), `IncdhPage` (abrir limpo, Copiar de, Dados Básicos e de Pagamento de recolhimento), `PrincipalSemOrcamentoPage` (situações de recolhimento de DARF), `PredocDarfPage` (Pré-Doc da DARF: código de barras manual), `ReceitaPage` (Portal da Receita: representação, abrir o EFD-Reinf), `ReinfPage` (formulário do R-4020 e totalizador), `TrocarUgPage` (menu Configurar Acesso > Trocar UG: lê a UG atual e a lista, clica em Confirmar Alteração), `GarantirUg` (lê, pergunta ao usuário, troca uma vez e confere a UG do cabeçalho), `TrocarUgManual` (comando do teste real da troca de UG), `NpRegistradaReader` (número da NP na mensagem do SIAFI depois do Registrar, só leitura), `DetacustosIncdhPage` (aba Detacustos do `incdh`, serviço: lê a linha de centro de custo copiada e clica só o ✔ dela; seletores `incdh_detacustos.properties`), `DeducaoIncdhPage` (aba Dedução do `incdh`: lê a copiada, edita a linha do Recolhedor, popup de cálculo da receita, Confirmar da linha e do painel), `PredocDeducaoIncdhPage` (Pré-Doc da Dedução: Recurso, Período, Observação e Confirmar) |
| `seletores/`, `texto/`, `calendario/` | `Seletores`; `Dinheiro`, `NumeroNE`, `Texto`, `Mascaras` (completa data e valor digitados só com números); `Feriados`, `ArquivosDeFeriados` (inclui e tira feriado do arquivo do ano), `FeriadosAusentesException` |
| `local/` | `PastaLocal` (%LOCALAPPDATA%\siafi-automation-hub; copia uma vez a pasta `siafi-liq` das versões antigas, sem o perfil do Chrome, e usa a antiga enquanto a cópia não sair) |

**`siafi-dh`** (`siafi-dh/src/main/java/br/tesouraria/siafi/dh/`)
| Pacote | Classes |
|---|---|
| raiz | `PedidoDh` (o pedido validado), `LinhaPco` (uma linha do Principal Com Orçamento: NE, subelemento e valor), `NotaFiscal`, `Observacao`, `NumeroDocOrigem`, `Apelido`, `Vencimento`, `DhPermissions` |
| `fluxo/` | `DhService` (Conferir e Preencher sem tela), `EntradaDh` (o que o usuário digita), `Resumo` (e `Resumo.Leitura`), `DivisaoNecessariaException` (NE com vários subelementos e pedido sem a divisão do valor) |
| `preenchimento/` | `PreenchimentoDhService` (as 5 telas do `incdh`; ramo Não Optante), `PreenchimentoDeducao` (aba Dedução e Pré-Doc da Dedução), `BuscaOrigemService`, `AjustesPrincipal`, `ConfirmadorOrigem`, `CanceladoPeloUsuarioException`, `Conferencia`, `ResultadoTela` |
| `deducao/` | `DadosDeducao` (percentual, código e natureza do pedido Não Optante), `TributosDeducao` (tributos do percentual, valor de cada um e soma), `DatasDeducao` (vencimento e pagamento da dedução: dia 20 com avanço de dia útil), `ObservacaoDeducao` (Observação da DARF, limite 234) |
| `catalogo/` | `CatalogoNpService` (varredura do CONDH: lê e guarda cada NP realizada do ano), `NpCatalogada` (uma NP do catálogo), `ClassificacaoNp` (Optante, Não Optante, Sem marca) |
| `regras/` | `OrigemRule` (Optante), `OrigemNaoOptanteRule` (Não Optante de material), `RegraDeOrigem` (interface das duas), `MotivosDeOrigem` (todos os motivos de recusa de uma DH), `SelecaoOrigem`, `SubelementoRule`, `TipoDespesaRule`, `TipoDespesa`, `Avaliacao` |
| `ui/` | `JanelaController` (estados e botões), `Etapa`, `AvisoDoResumo` (título curto de cada aviso do resumo) |
| `dados/` | `CredorRepository`, `NeRepository`, `DhLancadaRepository` (portas do banco local; `InMemoryDhLancadaRepository` é a versão de teste, fase 3 do SQLite; `TravaDeClassificacao` (avisa quando o histórico do CNPJ contradiz a caixa Não Optante), `OrigemSugerida` e `SugestoesDeOrigem` montam as até 3 NPs do botão Usar) |

**`siafi-impostos`** (`siafi-impostos/src/main/java/br/tesouraria/siafi/impostos/`)
| Pacote | Classes |
|---|---|
| raiz | `Unidade` (Matriz ou Secundária), `DadosUnidade` (CNPJ, UG e período da unidade, validados), `UnidadesConfig` (arquivo `unidades.properties` por máquina; recusa o mesmo CNPJ nas duas unidades), `Periodos` (períodos dos filtros do GERCOMP/CONDH), `ImpostosPermissions` (o que os Impostos podem fazer no SIAFI), `RegistroDoMes` (os vários pagamentos de imposto do mesmo mês: o que já foi declarado e pago, só com resumos SHA-256) |
| `conferencia/` | `ConferenciaImpostosService` (confere o GERCOMP contra a planilha e grava a cópia "- conferido.xlsx"), `LeituraNp` (o que a conferência tirou do SIAFI por NP), `ProgressoConferencia` (arquivo de progresso para retomar depois de parada), `Andamento` (o que a conferência conta enquanto trabalha) |
| `planilha/` | `PlanilhaImpostos` (leitura, comparação e gravação do `.xlsx`), `PlanilhaReinf` (lê a aba Reinf e agrupa por beneficiário), `RegistroReinf`, `LinhaImposto`, `Lancamento` (NP lida do GERCOMP), `Resultado` e `Comparacao` (saída da comparação), `CodigoNP`, `PlanilhaException` |
| `reinf/` | `ReinfService` (cartão 2: preenche o R-4020 por beneficiário e confere o totalizador), `MensagensReinf` (traduz mensagens do Reinf para o usuário) |
| `darf/` | `DarfService` (cartão 4: NP de recolhimento da DARF até o Pré-Doc), `GuiaPdf` (leitura e validação do PDF da guia), `Guia`, `CodigoDarf`, `ObservacaoDarf` (Observação e período do Pré-Doc), `GuiaException`, `DiagnosticoGuia` (mostra o que o PDFBox extrai, sem expor dados) |
| `ui/` | `GarantiaDeUg` (a troca de UG do SIAFI como os cartões a usam, injetável), `UgDaUnidade` (o passo "Conferir a UG do SIAFI" dos cartões 1 e 4: pergunta ao usuário e troca), `UnidadesImpostos` (os dois controladores, só uma execução por vez, grava os dados das unidades), `ImpostosController` (lógica da tela, roda a ação do cartão no `ExecutorSiafi`), `EstadoImpostos` (estado em memória dos 4 cartões), `AcaoFase` (ação injetada no controlador), `AcaoPlanilha`, `AcaoReinf`, `AcaoGuia` (ações dos cartões 1, 2 e 4), `OrientacaoDctfweb` (cartão 3: só orientação), `DialogoImpostos` (o que os fluxos pedem ao usuário no meio da execução), `Entrada` (o que o usuário informou para a ação), `Fase` (os quatro cartões), `Situacao` (estado mostrado no cartão), `Parada` (onde parou e o que o SIAFI respondeu), `TempoTexto` (durações para o usuário), `CatalogoDePassos` (lista fixa de passos de cada cartão), `Passo` (um passo: título, estado, detalhe, se é do usuário), `EstadoPasso` (pendente, em curso, esperando você, feito, erro) |

**`app`** (`siafi-app/src/main/java/br/tesouraria/siafi/`)
| Pacote | Classes |
|---|---|
| raiz | `Main` (não estende a classe Application do JavaFX, de propósito) |
| `app/ui/` | `SiafiAutomationHubApplication` (janela, menu, setas de voltar e avançar), `Historico` (telas visitadas), `VersaoApp` (versão em execução), `CampoCnpj` (pontua o CNPJ sozinho), `CampoMascara` (pontua data e valor ao sair do campo) |
| `app/ui/conexao/` | `BarraConexao` (faixa fixa com Chrome, SIAFI, última UG e o único botão Abrir Chrome) |
| `app/ui/configuracoes/` | `ConfiguracoesView` (a tela), `UnidadesConfigPanel` (CNPJ e UG), `FeriadosPanel`, `BackupPanel` (exportar e importar o banco) |
| `app/ui/inicio/` | `InicioView` (menu com os cartões e as pendências), `Pendencias` (documentos sem NP e imposto do período, só dos dados locais) |
| `app/ui/lancadas/` | `DhsLancadasView` (tela Documentos Lançados: busca e filtro por situação, informar a NP, marcar não registrada, apagar, coluna Credor da NE; só dados locais), `CatalogoNpPanel` (quadro "Catálogo de notas de pagamento"), `AtualizacaoCatalogo` (varre Matriz e Secundária, trocando a UG só com o Sim do usuário) |
| `app/mcp/` | `HubMcp` (entrada do servidor MCP), `ServidorMcp` (protocolo), `Ferramenta`, `FerramentasSiafi` (o que ele sabe fazer). Ver `docs/mcp.md` |
| `app/ui/liquidacao/` | `LiquidacaoPane` (trilho, etapa atual, rodapé), `LiquidacaoController` (lógica sem toolkit), `LiquidacaoView`, `OperacoesDh`, `ConectarStep`, `PedidoStep`, `ConferirStep`, `PreencherStep`, `AvisoPanel`, `ConfirmadorOrigemFx`, `Trilho`, `Tons` |
| `app/ui/impostos/` | `CaixaDoUsuario` ("Agora é com você" dentro do cartão em execução, com os botões da pergunta), `PassosPanel` (lista de passos do cartão), `UnidadePanel` (seletor Matriz/Secundária, CNPJ, UG, período e o sinal "espera você" da outra unidade), `ImpostosView` (a tela: abrir o Chrome e os 4 cartões em ordem), `CartaoImpostos` (um cartão: situação, passos, caixa, resumo), `PagamentosPanel` (qual pagamento do mês está em uso, "Novo pagamento neste mês" e a volta), `PlanilhaPanel` (andamento ao vivo da conferência), `DialogoFx` (perguntas dos fluxos na caixa do cartão), `Confirmador` (perguntas da tela ao usuário, só na thread da interface) |
| `app/ui/tema/` | `Tema` (CSS, tema escuro, ícone), `Tokens`, `Mola`, `Movimento`, `OpcaoMovimento`, `OpcaoTema`, `Preferencias` (tema, animações e dia de vencimento guardados na máquina), `Dicas`, `Contraste` |
| `app/dados/` | `SqliteDatabase` (SQLite, esquema v1), `Armazenamento` (thread própria), `SqliteCredorRepository`, `SqliteNeRepository`, `SqliteDhLancadaRepository`, `BancoIndisponivelException`, `DadosTransferService` (exportar e importar), `SqliteNpCatalogoRepository` (tabela `np_catalogo`, esquema v4) |
| `app/terminal/` | `LeituraManual`, `PaginacaoManual`, `PreenchimentoManual` (comandos de laboratório, plano B) |

## Testes
Um `*Test.java` por classe, ao lado do módulo dela (`siafi-core` 37, `siafi-dh` 50, `app` 38 arquivos; `siafi-impostos` 24). **Atenção:** testes de classes do núcleo que precisam das permissões da DH ficam em `siafi-dh/src/test/java/br/tesouraria/siafi/core/` (`navegacao/` e `telas/`). Auxiliares: `NavegadorDeTeste` (Chrome headless, sem scripts, estilos nem internet) em `siafi-core/src/test/`; `FxTeste` (JavaFX sem tela) em `siafi-app/src/test/`. Testes de arquitetura: `siafi-app/src/test/java/br/tesouraria/siafi/ArquiteturaTest.java`.

## Recursos e telas salvas
- Seletores: `siafi-core/src/main/resources/br/tesouraria/siafi/seletores/*.properties`. Feriados por ano: `siafi-core/src/main/resources/br/tesouraria/siafi/feriados/` (`2026.txt`, `2027.txt`).
- Telas fictícias do SIAFI usadas pelos testes: `docs/telas-siafi/` (36 arquivos: `conne-*`, `condh-*`, `incdh-*`, `gercomp-*`). Mapa dos campos do `incdh`: `docs/telas-siafi/incdh-mapa.md`. **Não abra os `.html` inteiros** (são grandes); use Grep por um id ou rótulo.
- Pacote de distribuição: `siafi-app/src/dist/` (`Abrir Siafi Automation Hub.cmd`, `Criar atalhos.cmd`, `LEIA-ME.txt`).

## Scripts Python (laboratório; o produto é o Java)
`scripts/siafi_core/` (infraestrutura: conexão, espera, calendário, seletores por tela, telas), `scripts/conferencia_impostos/` (`periodos.py`, `planilha.py`, `conferir.py`), `scripts/tests/`. `tools/` tem utilitários do repositório: `tools/indice.py` (este índice), `tools/sanitizar_telas.py` (trocar dados reais por fictícios; rodar com `python -I`).

## Documentos: o que ler e o que evitar
| Ler quando | Arquivo |
|---|---|
| Sempre, no começo (só o topo, ~40 linhas) | `docs/ESTADO.md` |
| A tarefa mexe em regras da DH | `CLAUDE.md` (seções Fluxo e Regras de negócio) |
| Branches, frentes, o que falta | `docs/proximas-frentes.md` |
| Arquitetura e decisões | `docs/arquitetura-decisoes.md` (D1 a D4), `docs/migracao-arquitetura.md` |
| Interface JavaFX (causas das correções) | `docs/interface-javafx-alteracoes.md` |
| **Evitar, salvo pedido explícito** | `docs/etapa*-resultado.md` (históricos), `docs/telas-siafi/*.html` |

## Comandos
Windows: `.\mvnw.cmd`; nuvem Linux: `sh ./mvnw`. Testes: `PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1 sh ./mvnw -q test` (sem saída = passou). Abrir a janela: `.\mvnw.cmd -q -pl siafi-app -am test-compile exec:java`. Pacote: ver `docs/ESTADO.md`, tabela "Comandos essenciais". No PowerShell, argumento com vírgula leva aspas.

## Ao mudar o projeto, mantenha o índice
Classe nova, movida ou removida, ou documento novo: atualize a linha correspondente aqui e rode `python -I tools/indice.py verificar` (sai com erro se faltar classe ou se citar caminho inexistente).
