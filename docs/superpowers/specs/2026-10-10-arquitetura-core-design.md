# Migração para a arquitetura-alvo: especificação

Data: 2026-10-10 · Branch: `arquitetura-core` (cortada da `main` em `fc11a84`) · Decisões de origem: `docs/arquitetura-decisoes.md` (D1, D2, D3) e `docs/migracao-arquitetura.md`.

> **Aprovada pelo usuário em 2026-10-10** (nomes de módulos e pacotes, ordem da migração, Apache POI). O menu da automação de DH se chama **"Liquidações Automáticas"**.

## 1. Objetivo
Transformar o app `siafi-liq` (Java, Swing) num app único que reúne várias automações do SIAFI da Tesouraria, mantendo o comportamento atual. A primeira automação é a de DH NP Optante (a v1 fechada), exibida no menu como "Liquidações Automáticas". A segunda é a conferência de impostos, hoje um script de laboratório em Python.

**Fora desta migração:** `jpackage`, SQLite, melhorias de design, o fluxo de DH Não Optante e qualquer mudança de comportamento do que já funciona.

## 2. Estado de partida (medido em 2026-10-10)
- Um módulo Maven (`siafi-liq`), Java 21, 6 pacotes: `conexao` (403 linhas), `dh` (415), `fluxo` (498), `leitura` (1.823), `preenchimento` (1.160), `ui` (952), mais `Main`.
- 45 arquivos de teste, **312 testes** nesta máquina: 2 falhas (caminhos do Windows em `ControladorConexaoTest`) e 144 pulados (precisam do Chrome, via `NavegadorDeTeste.chromeDisponivel()`).
- Dependências entre pacotes: `conexao` não depende de nada; `leitura → conexao`; `dh → leitura`; `fluxo → dh, leitura, preenchimento`; `preenchimento → conexao, dh, fluxo, leitura` (**ciclo** `fluxo ⇄ preenchimento`); `ui → conexao, fluxo, leitura, preenchimento`.
- `leitura` mistura infraestrutura (`Navegador`, `Seletores`, `SessaoSiafi`, `GuardaDialogos`, `ParouNoSiafi`, `Texto`, `Dinheiro`) com regra de DH (`RegraOrigem`, `RegraSubelemento`, `SelecaoOrigem`, `NumeroNE`) e leitores de telas (`LeitorConne`, `LeitorCondh`).
- O `Navegador` (758 linhas) é o único ponto de acesso à página e já impõe a segurança: listas de cliques, campos, listas e transações permitidos (`CLIQUES_PERMITIDOS`, `CAMPOS_PERMITIDOS`, `LISTAS_PERMITIDAS`, `TRANSACOES_PERMITIDAS`), um `record Permissoes` para as escritas (clique por chave com o trecho esperado do rótulo) e `ROTULOS_PROIBIDOS` (Verificar Consistência, Salvar Rascunho, Registrar, Alterar, Cancelar, Excluir, Descartar). Tudo isso hoje é constante da própria classe, específica da DH.
- `seletores.properties`: 115 chaves num arquivo só (CONNE 18, CONDH 34, INCDH 57, menu 2, SIAFI 3), carregado de `/siafiliq/seletores.properties`.
- `Feriados` copia os arquivos de `/siafiliq/feriados/AAAA.txt` para `%LOCALAPPDATA%\siafi-liq\feriados` sem sobrescrever o que o usuário editou. O script Python lê os mesmos arquivos direto de `src/main/resources/siafiliq/feriados`.
- Os testes carregam as telas fictícias de `Path.of("docs", "telas-siafi")`, **relativo à pasta onde o Maven roda**.

## 3. Arquitetura-alvo

```
pom.xml                    pai: dependencyManagement, surefire, versões
siafi-core/                infraestrutura e telas; nenhuma regra de automação
automacao-dh/              siafi-liq: inclusão de DH NP Optante
automacao-impostos/        conferência de impostos (porte do Python)
app/                       Main, janela com o menu, ligação das automações
```

| Módulo | Pacote raiz | Conteúdo |
|---|---|---|
| `siafi-core` | `siafiliq.core` | `conexao` (Chrome, perfil, porta, aba única, log), `navegacao` (`Navegador`, `Permissoes`, `GuardaDialogos`, `ParouNoSiafi`, `SessaoSiafi`, `ExecutorSiafi`), `seletores`, `texto` (`Texto`, `Dinheiro`, `NumeroNE`, `Html`), `calendario` (`Feriados`), `telas` (CONNE, CONDH, INCDH, GERCOMP, Documento Hábil) |
| `automacao-dh` | `siafiliq.dh` | regras (`RegraOrigem`, `RegraSubelemento`, `RegraTipoDespesa`, `SelecaoOrigem`, `NumeroNE`, `Apelido`, `Observacao`, `Vencimento`…), `fluxo` e `preenchimento` do incdh, painéis da janela (`dh.ui`: formulário, resumo, status, diálogo de origem e o controlador de estado) |
| `automacao-impostos` | `siafiliq.impostos` | períodos, planilha (Apache POI), orquestração, painel |
| `app` | `siafiliq.app` | `Main`, `JanelaPrincipal` (conexão, menu e ligação das automações), registro das automações |

**Por que as telas ficam no núcleo.** A DH e os impostos compartilham telas (o CONDH e o Documento Hábil). Cada tela é uma peça com métodos tipados (ler o resultado, abrir a aba Dedução, navegar o paginador) e seus seletores num arquivo próprio.

**Regras de dependência** (verificadas por teste de arquitetura, como o `test_arquitetura.py` do Python):
- `core` não importa nenhum outro módulo;
- `dh` e `impostos` importam só `core`, nunca um ao outro;
- `app` importa tudo.

### 3.1 Segurança: permissões declaradas por automação
O modelo atual do `Navegador` vira público e configurável:
- `Permissoes` (record público no núcleo) reúne cliques, campos, listas e transações de **leitura** e de **escrita**, cada clique com o trecho esperado do rótulo.
- Cada automação declara a sua (`PermissoesDh`, `PermissoesImpostos`) e a entrega ao `Navegador` ao ser criada. Quem cria o `Navegador` não consegue ampliar as permissões depois.
- `ROTULOS_PROIBIDOS` fica **no núcleo e vale para todas**. Nenhuma automação consegue clicar em Verificar Consistência, Salvar Rascunho, Registrar, Alterar, Cancelar, Excluir ou Descartar, mesmo que declare a chave.
- A conferência de impostos declara só leitura: *Pesquisar* do GERCOMP, os botões *primeira* e *próxima página*, o link da NP, a aba *Dedução* (rótulo "DEDUCAO") e *Retornar*. Isso é **mais estrito** que o script Python, que hoje não tem guarda de rótulo.

### 3.2 Sessão única e contrato das automações
- `ExecutorSiafi` (já existe, thread única para o Playwright) passa para o núcleo e é a única porta para o SIAFI. Duas automações nunca rodam ao mesmo tempo.
- Contrato mínimo de uma automação (`siafiliq.core.Automacao`): `String id()`, `String nome()`, `Permissoes permissoes()` e `JComponent painel(Contexto)`, em que `Contexto` entrega a sessão, o executor, o log e a pasta de dados. O `app` descobre as automações por uma lista explícita (sem varredura de classpath).

### 3.3 Seletores por tela
`seletores.properties` é dividido em `siafiliq/seletores/{menu,conne,condh,incdh,gercomp,documento_habil}.properties`, **sem renomear nenhuma chave** (os chamadores não mudam). `Seletores.padrao()` carrega a lista de telas conhecida do núcleo. Uma chave repetida em duas telas é erro. Uma automação pode acrescentar arquivos próprios por parâmetro.

## 4. Estratégia: pacotes primeiro, módulos depois
Cortar em módulos Maven de uma vez quebraria o que depende de acesso de pacote (`package-private`) e do diretório de execução. Por isso a migração tem duas metades, sempre com a suíte no mesmo resultado da linha de base:

**Metade A, num módulo só: separar por pacote.** Mover cada classe para o pacote final e proibir por teste de arquitetura as dependências erradas. Os testes acompanham as classes (assim o acesso de pacote continua valendo).

**Metade B: cortar em módulos.** Com os pacotes já limpos, o corte é mecânico: mover pastas, criar os `pom.xml` filhos.

## 5. Fases
| # | Fase | Resultado verificável |
|---|---|---|
| 0 | Linha de base: caminho do Chrome configurável (variável de ambiente), para os 144 testes pulados rodarem aqui; as 2 falhas de caminho do Windows isoladas; medir os números | suíte completa roda neste ambiente; contagem registrada |
| 1 | Teste de arquitetura (começa permissivo e vai apertando) e `Permissoes` pública com a lista da DH movida para `PermissoesDh` | suíte igual à linha de base; teste de arquitetura verde |
| 2 | Pacotes do núcleo: `conexao`, `navegacao`, `texto`, `calendario`, `seletores` (divididos por tela) | suíte igual à linha de base |
| 3 | Telas no núcleo: `LeitorConne`/`LeitorCondh` viram `telas`; as regras ficam na DH | suíte igual à linha de base |
| 4 | DH: desfazer o ciclo `fluxo ⇄ preenchimento` (`PreenchimentoManual`, `LeituraManual`, `PaginacaoManual` vão para ferramentas de terminal no `app`) e agrupar o resto em `siafiliq.dh` | ciclo removido; teste de arquitetura no modo estrito |
| 5 | Corte em módulos Maven (`siafi-core`, `automacao-dh`, `app`) | `mvn test` na raiz igual à linha de base |
| 6 | Telas GERCOMP e Documento Hábil no núcleo, com a espera do redesenho (A4J) por requisições, que o Java ainda não tem | testes novos contra as telas fictícias de `docs/telas-siafi` |
| 7 | `automacao-impostos`: período, planilha (POI), orquestração, painel | os 109 casos do Python reproduzidos em JUnit |
| 8 | Menu no `app`: a janela atual vira a entrada "Liquidações Automáticas"; a de impostos entra ao lado | janela abre com as duas |

Cada fase termina com commit e push. **Nada vai para a `main` sem o OK do usuário.**

### Pontos de atenção técnicos
- **Diretório dos testes.** O `pom` pai fixa `workingDirectory` do surefire em `${maven.multiModuleProjectDirectory}`. Assim `Path.of("docs", "telas-siafi")` continua valendo sem mexer em nenhum teste.
- **Ajudante de teste compartilhado.** `NavegadorDeTeste` é usado por vários pacotes. Vira `test-jar` do `siafi-core`, dependência de teste dos outros módulos.
- **Feriados.** Os arquivos `AAAA.txt` passam a viver em `siafi-core/src/main/resources/siafiliq/feriados`. O `PASTA_FERIADOS_PADRAO` do Python (`scripts/siafi_core/calendario.py`) é atualizado **na mesma fase** para o script de laboratório não quebrar.
- **Acesso de pacote.** Onde um teste usa `static final` ou construtor de pacote do `Navegador` ou do `Seletores`, ele muda de lugar junto com a classe, ou a API ganha um ponto público explícito (`Permissoes` público, por exemplo).
- **Windows e OneDrive.** O app roda no Windows; esta máquina é Linux. A cada fase com o app em execução, o usuário faz uma fumaça no Windows (abrir a janela e conectar), e a parte que fala com o SIAFI real só ele valida.

## 6. Critérios de pronto
- A suíte tem o **mesmo resultado** da linha de base em todas as fases (mesmo número de testes, nenhum novo vermelho).
- O teste de arquitetura impede `core` de importar uma automação, uma automação de importar a outra, e ciclos entre pacotes.
- Nenhuma regra de segurança do `CLAUDE.md` é afrouxada. `ROTULOS_PROIBIDOS` vale para todas as automações.
- O script Python continua rodando (os 109 testes passam) até o porte da fase 7 ser validado no SIAFI real.
- O app abre no Windows e a DH funciona como antes.

## 7. Riscos
| Risco | Tratamento |
|---|---|
| Quebrar o fluxo de DH já validado no SIAFI real | pacotes primeiro, sem mudar comportamento; a suíte como rede; o usuário repete um teste supervisionado da DH no fim |
| `Navegador` de 758 linhas misturar SIAFI genérico e DH | só as permissões saem; a mecânica fica; extrações maiores ficam fora desta migração |
| Divergência entre o Python e o Java durante o porte | o script continua até o fim da fase 7; mudanças de regra entram nos dois |
| Custo em tokens | ordem de grandeza de 0,7 a 1,4 milhão no total, quase todo nas fases 2 a 7; a fase 5 tende a ser barata se os pacotes já estiverem limpos |
| Etapa 5 (janela) acoplada à DH | a janela atual vira o painel da DH e não é redesenhada nesta migração |

## 8. Decisões do usuário (2026-10-10)
1. Nomes de módulos e pacotes (seção 3): **aprovados**.
2. Menu: a janela atual vira a entrada **"Liquidações Automáticas"** (a automação de DH NP Optante). A conferência de impostos entra ao lado, com o nome "Conferência de Impostos" (provisório, o usuário pode trocar).
3. **Apache POI** para a planilha: aprovado.
4. Ordem: migração primeiro; `jpackage`, SQLite e design depois.
