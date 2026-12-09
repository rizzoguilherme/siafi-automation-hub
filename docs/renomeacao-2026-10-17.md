# Renomeação de 17/10/2026: Siafi Automation Hub

Pedido do usuário (17/10/2026): um nome só para o app, sem `siafiliq` repetido nos caminhos, e classes com os nomes de
papel usados em Java (Service, Repository, Controller...). Branch `claude/project-thread-va18en`, a partir da
`main-paralela`. Proposta aprovada: `/mnt/project-files/renomeacao/proposta-nomes-e-zip.md` (pasta do projeto).

**Regra de nomes:** o assunto continua em português (vocabulário do negócio: NE, DH, Credor, Vencimento); o papel técnico
vira o sufixo padrão em inglês (`Service`, `Repository`, `Controller`, `Page`, `Reader`, `Rule`, `View`, `Panel`,
`Step`, `Exception`, `Permissions`, `Config`). Sem prefixo `I` em interface. Só ganha sufixo o papel que já existe no
código; nenhuma camada nova foi criada.

## Nome, pacote, módulos e pastas
| Antes | Depois |
|---|---|
| nome visível "SIAFI Liquidação" / "SIAFI Liquidacao" | **Siafi Automation Hub** (janela, atalhos, menu, LEIA-ME) |
| `groupId` `siafiliq`, `artifactId` raiz `siafi-liq` | `br.tesouraria.siafi`, `siafi-automation-hub` |
| pacote `siafiliq.*` (pastas `.../java/siafiliq/core/...`) | `br.tesouraria.siafi.*` (`.../java/br/tesouraria/siafi/core/...`) |
| recursos `/siafiliq/...` | `/br/tesouraria/siafi/...` |
| `siafiliq.Main` | `br.tesouraria.siafi.app.Main` |
| módulos `automacao-dh`, `automacao-impostos`, `app` | `siafi-dh`, `siafi-impostos`, `siafi-app` (`siafi-core` mantido) |
| zip `SiafiLiquidacao-0.1.0-windows.zip`, pasta `SiafiLiquidacao\` | `siafi-automation-hub-0.1.0-windows.zip`, pasta `siafi-automation-hub\` |
| `Abrir SIAFI Liquidacao.cmd`, atalho "SIAFI Liquidacao" | `Abrir Siafi Automation Hub.cmd`, atalho "Siafi Automation Hub" (o `Criar atalhos.cmd` apaga os antigos) |
| pasta de dados `%LOCALAPPDATA%\siafi-liq` | `%LOCALAPPDATA%\siafi-automation-hub` (ver abaixo) |
| propriedade `-Dsiafiliq.forcarTroca` | `-Dbr.tesouraria.siafi.forcarTroca` |

**Mantido de propósito:** os testes de `siafi-dh` que ficam em pacotes do núcleo (`core.navegacao`, `core.telas`): eles
testam o núcleo com as permissões da DH e usam partes de pacote do núcleo, então mudá-los exigiria abrir a API do núcleo.
Os nomes de pacote (`navegacao`, `telas`, `dados`...) também ficaram como estavam.

## Pasta de dados (compatibilidade)
`PastaLocal` (`siafi-core`, pacote `core.local`) resolve a pasta de todos os arquivos locais (banco, feriados,
unidades, log, perfil do Chrome). Na abertura do app (`Main`), se a pasta nova não existe e a antiga existe, **copia** a
antiga para a nova (menos o `chrome-perfil`, que o Chrome recria; o login é refeito), primeiro numa pasta temporária e só
no fim renomeada. A antiga **nunca é apagada nem alterada**. Se a cópia falhar, a ferramenta segue usando a antiga e
grava `PASTA_LOCAL_NAO_COPIADA` no log; a próxima abertura tenta de novo. Testes: `PastaLocalTest`.

## Classes (de → para)
| Antes | Depois |
|---|---|
| `Aplicacao` | `SiafiAutomationHubApplication` |
| `BancoIndisponivel` | `BancoIndisponivelException` |
| `BancoLocal` | `SqliteDatabase` |
| `BuscaDeOrigem` | `BuscaOrigemService` |
| `CanceladoPeloUsuario` | `CanceladoPeloUsuarioException` |
| `ConferenciaImpostos` | `ConferenciaImpostosService` |
| `ConfigUnidades` | `UnidadesConfig` |
| `ControladorConexao` | `ConexaoController` |
| `ControladorImpostos` | `ImpostosController` |
| `ControladorJanela` | `JanelaController` |
| `CoordenadorLiquidacao` | `LiquidacaoController` |
| `Credores` | `CredorRepository` |
| `CredoresSqlite` | `SqliteCredorRepository` |
| `DhsLancadas` | `DhLancadaRepository` |
| `DhsLancadasEmMemoria` | `InMemoryDhLancadaRepository` |
| `DhsLancadasSqlite` | `SqliteDhLancadaRepository` |
| `ErroGuia` | `GuiaException` |
| `ErroPlanilha` | `PlanilhaException` |
| `EtapaConectar` | `ConectarStep` |
| `EtapaConferir` | `ConferirStep` |
| `EtapaPedido` | `PedidoStep` |
| `EtapaPreencher` | `PreencherStep` |
| `FluxoDarf` | `DarfService` |
| `FluxoDh` | `DhService` |
| `FluxoLiquidacao` | `LiquidacaoPane` |
| `FluxoReinf` | `ReinfService` |
| `LeitorCondh` | `CondhReader` |
| `LeitorConne` | `ConneReader` |
| `LeitorUg` | `UgReader` |
| `LeituraDeTela` | `TelaReader` |
| `Nes` | `NeRepository` |
| `NesSqlite` | `SqliteNeRepository` |
| `PainelAviso` | `AvisoPanel` |
| `PainelPassos` | `PassosPanel` |
| `PainelPlanilha` | `PlanilhaPanel` |
| `PainelUnidade` | `UnidadePanel` |
| `ParouNoSiafi` | `ParadaNoSiafiException` |
| `Permissoes` | `Permissions` |
| `PermissoesDh` | `DhPermissions` |
| `PermissoesImpostos` | `ImpostosPermissions` |
| `PreenchedorDh` | `PreenchimentoDhService` |
| `RegraOrigem` | `OrigemRule` |
| `RegraSubelemento` | `SubelementoRule` |
| `RegraTipoDespesa` | `TipoDespesaRule` |
| `SessaoIndisponivel` | `SessaoIndisponivelException` |
| `TelaDhsLancadas` | `DhsLancadasView` |
| `TelaDocumentoHabil` | `DocumentoHabilPage` |
| `TelaGercomp` | `GercompPage` |
| `TelaImpostos` | `ImpostosView` |
| `TelaIncdh` | `IncdhPage` |
| `TelaInicio` | `InicioView` |
| `TelaPredocDarf` | `PredocDarfPage` |
| `TelaPrincipalSemOrcamento` | `PrincipalSemOrcamentoPage` |
| `TelaReceita` | `ReceitaPage` |
| `TelaReinf` | `ReinfPage` |
| `TelaTrocarUg` | `TrocarUgPage` |
| `TransferenciaDados` | `DadosTransferService` |
| `VistaLiquidacao` | `LiquidacaoView` |

Testes renomeados junto: `AplicacaoTest` → `SiafiAutomationHubApplicationTest`, `BancoLocalTest` → `SqliteDatabaseTest`, `BuscaDeOrigemTest` → `BuscaOrigemServiceTest`, `ConferenciaImpostosTest` → `ConferenciaImpostosServiceTest`, `ConfigUnidadesTest` → `UnidadesConfigTest`, `ControladorConexaoTest` → `ConexaoControllerTest`, `ControladorImpostosTest` → `ImpostosControllerTest`, `ControladorJanelaTest` → `JanelaControllerTest`, `CoordenadorLiquidacaoTest` → `LiquidacaoControllerTest`, `CredoresSqliteTest` → `SqliteCredorRepositoryTest`, `DhsLancadasEmMemoriaTest` → `InMemoryDhLancadaRepositoryTest`, `DhsLancadasSqliteTest` → `SqliteDhLancadaRepositoryTest`, `EtapaConectarTest` → `ConectarStepTest`, `EtapaConferirTest` → `ConferirStepTest`, `EtapaPedidoTest` → `PedidoStepTest`, `EtapaPreencherTest` → `PreencherStepTest`, `FluxoDarfTest` → `DarfServiceTest`, `FluxoDhTest` → `DhServiceTest`, `FluxoLiquidacaoTest` → `LiquidacaoPaneTest`, `FluxoReinfTest` → `ReinfServiceTest`, `LeitorCondhCredorTest` → `CondhReaderCredorTest`, `LeitorCondhTest` → `CondhReaderTest`, `LeitorConneTest` → `ConneReaderTest`, `LeitorUgTest` → `UgReaderTest`, `NesSqliteTest` → `SqliteNeRepositoryTest`, `PainelAvisoTest` → `AvisoPanelTest`, `PainelPassosTest` → `PassosPanelTest`, `PainelUnidadeTest` → `UnidadePanelTest`, `PermissoesDhTest` → `DhPermissionsTest`, `PermissoesImpostosTest` → `ImpostosPermissionsTest`, `PermissoesTest` → `PermissionsTest`, `RegraOrigemTest` → `OrigemRuleTest`, `RegraSubelementoTest` → `SubelementoRuleTest`, `RegraTipoDespesaTest` → `TipoDespesaRuleTest`, `TelaDhsLancadasTest` → `DhsLancadasViewTest`, `TelaDocumentoHabilTest` → `DocumentoHabilPageTest`, `TelaGercompTest` → `GercompPageTest`, `TelaImpostosTest` → `ImpostosViewTest`, `TelaIncdhTest` → `IncdhPageTest`, `TelaInicioTest` → `InicioViewTest`, `TelaPredocDarfTest` → `PredocDarfPageTest`, `TelaReceitaTest` → `ReceitaPageTest`, `TelaReinfTest` → `ReinfPageTest`, `TelaTrocarUgTest` → `TrocarUgPageTest`, `TransferenciaDadosTest` → `DadosTransferServiceTest`.
