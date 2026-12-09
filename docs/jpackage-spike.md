# Spike do `jpackage` (10/10/2026, branch `instalador-sqlite`)

> **Nota de 17/10/2026:** nome, pasta e arquivos deste documento anteriores à seção de 17/10/2026 usam o nome antigo (SIAFI Liquidação, `SiafiLiquidacao`, `siafi-liq`). Hoje: Siafi Automation Hub, `siafi-automation-hub`.

Objetivo: provar que dá para empacotar o app com o Java embutido, sem exigir Java instalado nem administrador. Frente A de `docs/proximas-frentes.md`.

## Comando
Na raiz do projeto (no Windows, para gerar o pacote do Windows):
```
.\mvnw.cmd -q -DskipTests -Pempacotar package -pl siafi-app -am
```
Saída: `siafi-app\target\empacotar\SiafiLiquidacao\` (um `app-image`: pasta com `SiafiLiquidacao.exe`, `app\` e `runtime\`). O perfil `empacotar` está em `siafi-app/pom.xml`; o build normal e os testes não mudam. Para abrir: `siafi-app\target\empacotar\SiafiLiquidacao\SiafiLiquidacao.exe`. No Linux o executável é `bin/SiafiLiquidacao`.

Não precisa de WiX nem de privilégio de administrador: `app-image` é só uma pasta. O `.exe`/`.msi` instalador do `jpackage` precisa do WiX Toolset no computador de quem constrói (decisão pendente, abaixo).

## Instalador `.exe` (perfil `instalador`, 11/10/2026)
```
.\mvnw.cmd -q -DskipTests -Pempacotar,instalador package -pl siafi-app -am
```
Saída: `siafi-app\target\empacotar-instalador\SiafiLiquidacao-0.1.0.exe`. O instalador é **por usuário** (sem administrador), cria atalho no Menu Iniciar (grupo "SIAFI Liquidação") e na área de trabalho, e usa um UUID de atualização fixo no `siafi-app/pom.xml` (uma versão nova instalada por cima substitui a anterior; **nunca trocar o UUID**). O Java do app recebe `--enable-native-access=ALL-UNNAMED` (evita o aviso do driver SQLite).

**WiX (só no computador que constrói; quem instala não precisa):** o `jpackage` usa o **WiX Toolset 3.x**. O `winget` lista o `WiXToolset.WiXToolset` 3.14.1 (use este) e o `WiXToolset.WiXCLI` 7.0 (outra geração, **não** usar com este perfil sem testar).
```
winget install WiXToolset.WiXToolset
candle -?          # deve responder; se não achar, abra um PowerShell novo
```
O WiX 3 pede o recurso **.NET Framework 3.5** do Windows (PowerShell como administrador, uma vez): `DISM /Online /Enable-Feature /FeatureName:NetFx3 /All`.

Estado: perfil montado e conferido só até a chamada do `jpackage` (no Linux o `--win-*` é recusado, como esperado). **Falta rodar no Windows.** Itens a verificar: gera o `.exe`; instala sem pedir administrador; atalho abre a janela; o `dados.db` é criado; instalar uma segunda vez por cima atualiza em vez de duplicar; desinstalar pelo "Aplicativos instalados" remove o app e **não** apaga `%LOCALAPPDATA%\siafi-liq` (os dados do usuário).

## Verificado no Windows (11/10/2026)
- WiX 3.14.1 (`winget install WiXToolset.WiXToolset`, como administrador; depois `$env:Path += ";C:\Program Files (x86)\WiX Toolset v3.14\bin"` na janela do Maven). No PowerShell, o perfil leva aspas: `"-Pempacotar,instalador"` (a vírgula é separador de lista).
- O `.exe` foi gerado: `SiafiLiquidacao-0.1.0.exe`, 278 MB.
- Instalou por usuário em `%LOCALAPPDATA%\SiafiLiquidacao`, sem pedir administrador.
- **O app instalado foi bloqueado pelo Controle inteligente de aplicativos do Windows 11 (Smart App Control):** "bloqueou um aplicativo que pode não ser seguro... não conseguimos verificar seu fornecedor". Só há "OK" (sem "Executar assim mesmo"). Causa: o `SiafiLiquidacao.exe` do `jpackage` **não é assinado**. O SmartScreen comum permite "Executar assim mesmo"; este controle não.
- Contornar desativando o Smart App Control **não é reversível** sem reinstalar o Windows; só em computador de teste.
- **Não é possível assinar com o certificado do token A3 do SIAFI:** a verificação (`Get-ChildItem Cert:\CurrentUser\My` com `EnhancedKeyUsageList`) mostrou só os usos `1.3.6.1.5.5.7.3.2` (autenticação de cliente) e `1.3.6.1.5.5.7.3.4` (e-mail); falta `1.3.6.1.5.5.7.3.3` (assinatura de código). Regra do projeto: a ferramenta nunca toca em senha, PIN nem certificado; qualquer assinatura seria feita pelo usuário com o `signtool`.
- **Saídas, em ordem:** (1) certificado de assinatura de código **institucional** (perguntar à TI do órgão ou ao SERPRO; não se sabe se a raiz da ICP-Brasil é aceita pelo Windows, só testando); (2) TI libera o instalador por política (em computadores gerenciados o Smart App Control costuma estar inativo); (3) plano B técnico: atalho que chama o `javaw.exe` de um Java com assinatura reconhecida, em vez do `.exe` do `jpackage`. Decisão depende de como são os computadores dos contadores (Windows 10 ou 11, gerenciados pela TI, Smart App Control ativo).
- Ainda sem verificação: instalar por cima atualiza, desinstalar preserva `%LOCALAPPDATA%\siafi-liq`, atalho abre o app, banco dentro do pacote. Dependem de um computador sem o Smart App Control.
- Nota de build: rodar o empacotamento duas vezes seguidas pode falhar ao apagar `siafi-app\target\empacotar\SiafiLiquidacao\SiafiLiquidacao.exe` (arquivo preso, provavelmente OneDrive ou antivírus) e deixar a pasta pela metade. A limpeza deve falhar antes de apagar qualquer coisa; pendente.

## Pacote sem `.exe` próprio: perfil `distribuir` (11/10/2026)
**Por quê.** O Controle inteligente de aplicativos bloqueia o `.exe` do `jpackage` (não assinado). Teste no Windows do usuário (11/10/2026): rodar os `.jar` do app instalado com o `javaw.exe` **assinado** do Java instalado **abre a janela** sem bloqueio (`javaw ... -cp "%LOCALAPPDATA%\SiafiLiquidacao\app\*" br.tesouraria.siafi.app.Main`), e um arquivo `.cmd` com a mesma linha também abre. O bloqueio pega só o `.exe` nosso, não o conteúdo (JavaFX, SQLite e Playwright carregam normalmente). Por isso o pacote leva um **Java assinado** (Eclipse Temurin) e um `.cmd`, em vez de um `.exe` nosso. O `jlink` do `jpackage` remove o `java.exe` do runtime, então não dá para reaproveitá-lo.

**Como gerar** (no Windows; o JavaFX e o SQLite entram na versão do sistema onde se constrói):
1. Baixe **uma vez** o zip do Java em https://adoptium.net: Temurin **JRE**, Windows x64, formato **.zip** (`OpenJDK25U-jre_x64_windows_hotspot_25.x.zip`; a 21 também serve). O app é compilado para Java 21 e roda em 21 e em 25; a **25 é a provada no computador do usuário** (o `javaw.exe` do Teste 1 era 25). O perfil só exige `bin\javaw.exe` no zip. Confira a soma SHA-256 na página.
2. ```
   $env:PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD="1"
   .\mvnw.cmd -q -DskipTests "-Pdistribuir" "-Djre.zip=C:\caminho\OpenJDK21U-jre_x64_windows_hotspot_21.x.zip" "-Djre.sha256=SOMA_DA_PAGINA" package -pl siafi-app -am
   ```
   Saída: `siafi-app\target\SiafiLiquidacao-0.1.0-windows.zip` (~230 MB). Sem `-Djre.sha256` o build só mostra a soma calculada; com ela, recusa um zip adulterado ou errado. Recusa também zip sem `bin\javaw.exe`.

**Conteúdo do zip:** `SiafiLiquidacao\jre\` (Temurin), `app\*.jar`, `Abrir SIAFI Liquidacao.cmd`, `Criar atalhos.cmd` (atalho no Menu Iniciar e na área de trabalho, apontando para o `javaw.exe` do `jre`) e `LEIA-ME.txt`. Os arquivos ficam em `siafi-app/src/dist/`. Atualizar = apagar a pasta e descompactar a nova; os dados em `%LOCALAPPDATA%\siafi-liq` ficam.

**Verificado no Windows (11/10/2026):** o pacote foi gerado com o Temurin JRE 25.0.4.1 (soma SHA-256 conferida com a do site oficial), `SiafiLiquidacao-0.1.0-windows.zip` com 287 MB, e o `jre\bin\javaw.exe` dentro dele tem **assinatura Authenticode válida** (`Get-AuthenticodeSignature`: `Valid`, assinante `CN=Eclipse Foundation`). Ainda por testar: abrir pelo `.cmd` e pelo atalho a partir do zip descompactado, o `dados.db`, e o zip recebido por e-mail ou rede (marca de origem do Windows).

**Verificado antes, na nuvem:** a montagem (estrutura do zip, recusa de soma errada e de zip sem `javaw.exe`), na nuvem com um Java de mentira. **Falta no Windows:** gerar com o Temurin de verdade; abrir pelo `.cmd` e pelo atalho; o zip **baixado** (e-mail, rede, navegador) carrega a marca "Mark of the Web", que pode gerar aviso do SmartScreen no `.cmd`; ver se o Controle inteligente bloqueia o `.cmd` ou o atalho nesse caso.

## Verificado em outro computador (11/10/2026): a marca de origem
O zip foi enviado por WhatsApp para outro computador (Windows 11 com o Controle inteligente de aplicativos). Baixado e extraído, o **`Abrir SIAFI Liquidacao.cmd` e o `Criar atalhos.cmd` não rodaram** (aviso do Controle inteligente). Diagnóstico: o `.cmd` tinha o fluxo alternativo `Zone.Identifier` (a **marca de origem** que o Windows põe em arquivo baixado e que passa para tudo extraído do zip). Depois de `Get-ChildItem -Recurse | Unblock-File` na pasta, **o app abriu**. Confirma a hipótese: no computador de quem gerou o pacote o `.cmd` passou porque foi criado ali, sem a marca.
- **Entrega:** (1) pasta de rede ou pendrive em vez de WhatsApp, e-mail ou navegador (não recebem a marca); (2) desbloquear o `.zip` antes de extrair (Propriedades → Desbloquear); (3) `Unblock-File` na pasta. As instruções estão no topo do `LEIA-ME.txt` do pacote.
- **Resultado:** o pacote com Java assinado funciona num computador de fora com o Controle inteligente ativo, **sem certificado de assinatura**, desde que a marca de origem seja removida. O `.exe` do `jpackage` (perfil `instalador`) continua bloqueado e não serve nesses computadores.
- **Verificado também no outro computador:** o `Criar atalhos.cmd` criou os atalhos e o `dados.db` foi criado (SQLite funciona no pacote, com o Java do Temurin). Pendente: computadores gerenciados pela TI com Kaspersky (a TI pode ter política própria); o `LEIA-ME.txt` novo só vai no próximo zip gerado.

## Tamanho do ZIP: análise e redução (11/10/2026)
**Problema:** o `SiafiLiquidacao-0.1.0-windows.zip` tinha 287 MB. **Medição** (jars de `app\`, tamanho comprimido):
| Peça | Tamanho | Observação |
|---|---|---|
| `driver-bundle` do Playwright | **204 MB** | Node de 5 sistemas: `win32_x64` 35,0 MB, `linux` 44,6, `linux-arm64` 44,3, `mac` 40,7, `mac-arm64` 39,3 |
| `sqlite-jdbc` | 14,3 MB | bibliotecas nativas de 24 plataformas; `Windows/x86_64` tem só 0,55 MB |
| Java (Temurin JRE 25, no `.zip` do Adoptium) | ~50 a 60 MB | não medido; é o que vem do zip oficial |
| JavaFX (3 jars) + demais | ~12 MB | |

**Redução feita (perfil `distribuir`):** depois de copiar os jars, o build deixa no `driver-bundle` só a plataforma `driver/${distribuir.driver.plataforma}` (padrão `win32_x64`) e no `sqlite-jdbc` só `org/sqlite/native/${distribuir.sqlite.nativo}` (padrão `Windows/x86_64`). O build **falha com mensagem** se a plataforma pedida não existir no jar. O zip final usa compressão máxima. **Estimativa para o Windows: 287 MB → cerca de 105 MB; medido pelo usuário em 11/10/2026: 103 MB** (driver 204 → 35 MB, sqlite 14,3 → 0,55 MB).
**Verificado na nuvem (Linux):** com `-Ddistribuir.driver.plataforma=linux -Ddistribuir.sqlite.nativo=Linux/x86_64`, o driver caiu de 204 para 44 MB e o sqlite de 14,3 para 0,8 MB; **o Playwright conectou ao Chrome e leu o título da página e o SQLite gravou e leu**, usando só os jars enxutos. **Falta no Windows:** regerar o pacote e conferir tamanho, abertura, banco e o Conectar ao Chrome (item novo do roteiro de pacote).
**O que ainda poderia reduzir (não feito, ordem de ganho):** (1) Java sob medida com `jlink` só com os módulos usados (talvez 20 a 30 MB a menos; exige confirmar que o `javaw.exe` do `jlink` continua com assinatura válida e rodar tudo de novo no Windows); (2) o Node do Playwright é ~94 MB descomprimidos e é o grosso do que sobra; (3) `driver-1.63.0.jar` (3 MB) e os jars do JavaFX são pequenos. Não vale arriscar a assinatura do Java por menos de ~30 MB sem necessidade.

## Tamanho do ZIP com os impostos (17/10/2026)
Nome novo do pacote: `siafi-automation-hub-0.1.0-windows.zip`, pasta `siafi-automation-hub\`, `Abrir Siafi Automation Hub.cmd` (renomeação: `docs/renomeacao-2026-10-17.md`).
**Medido na nuvem** com o Temurin JRE 25.0.1+8 real para Windows x64 (`OpenJDK25U-jre_x64_windows_hotspot_25.0.1_8.zip`, 58,4 MB, SHA-256 `317ffcdd88eec2914506ba8456a6d1717f8efb9b148d2214ae793cfa9ec7b54d`) e `-Djavafx.platform=win`:
| Peça (comprimida no zip) | Tamanho |
|---|---|
| Java (Temurin JRE 25): `lib/modules` 30,7 MB, `jvm.dll` 5,5 MB, 4 arquivos de CDS de 3,8 MB cada | ~57 MB (46 MB depois da redução abaixo) |
| Node do Playwright (`driver-bundle`, só `node.exe` do Windows) | 34,8 MB |
| Impostos: POI (`poi`, `poi-ooxml`, `poi-ooxml-lite`, `xmlbeans`, `commons-*`, `log4j-api`, `curvesapi`, `SparseBitSet`) | 17,5 MB |
| Impostos: PDFBox (`pdfbox`, `fontbox`, `pdfbox-io`) | 3,6 MB |
| JavaFX (Windows) | 8,5 MB |
| Playwright Java (`driver` 3,2 MB, `playwright`, `gson`) | 4,1 MB |
| Nossos 4 jars | 0,8 MB |
**Resultado:** sem a redução nova o zip daria ~127,5 MB (os 103 MB de 11/10 eram sem os impostos, que somam ~21 MB). **Redução feita:** o perfil `distribuir` apaga do Java os 3 arquivos de CDS que o app não usa (`classes_nocoops.jsa`, `classes_coh.jsa`, `classes_nocoops_coh.jsa`: só servem a heap acima de 32 GB e a cabeçalhos compactos) e o `lib/jvm.lib` (para compilar C). Nenhum `.exe` nem `.dll` é tocado, então a assinatura do `javaw.exe` continua a mesma. **Zip medido: 115,8 MB.** Falta conferir no Windows: abrir pelo `.cmd`, o atalho e o Conectar.
**Não feito (avaliado):** tirar `commons-math3` do POI (2 MB; risco de erro em caminho não testado), o visualizador de traces do Playwright (`driver/package/lib/vite`, 1,2 MB; risco de o driver precisar dele), trocar o POI por biblioteca menor (a gravação edita a planilha do usuário no lugar, o que só o POI faz). **O próximo ganho grande seria o `jlink`** (o `lib/modules` cairia de 30,7 MB para algo como 12 a 15 MB), mas exige provar no Windows que o `javaw.exe` gerado mantém a assinatura válida e passa no Controle inteligente.

## O que foi provado (Linux, nuvem)
| Verificação | Resultado |
|---|---|
| `jpackage --type app-image` com os jars do módulo `siafi-app` (classpath, sem módulos Java) | gera o pacote com o Java embutido (`runtime/`, 157 MB) |
| Abrir a janela do pacote (Xvfb, 8 s) | abre e continua rodando; só o aviso conhecido do JavaFX ("classes loaded from unnamed module"), sem efeito |
| Playwright dentro do pacote, usando **só o Java embutido**, conectando a um Chrome com depuração remota e lendo o título da página | `Conectado[titulo=...]`: o driver do Playwright se extrai sozinho e os módulos Java que o jpackage escolheu bastam |
| Build normal (`mvnw test`) com o perfil no `pom.xml` | inalterado, sem falhas |

| SQLite (`sqlite-jdbc`) dentro do pacote, usando só o Java embutido | grava e lê o apelido; `java.sql` entra no runtime (fase 1 do SQLite) |

## O que só dá para provar no Windows (pendente)
- Gerar o pacote com os jars de JavaFX **win** (o Maven escolhe pelo sistema) e abrir o `.exe` num computador **sem Java instalado**.
- Abrir o Chrome pelo botão e conectar de verdade (token A3, SIAFI).
- Antivírus/SmartScreen: um `.exe` sem assinatura digital pode gerar aviso no primeiro uso.
- Onde o Playwright extrai o driver (`%TEMP%`) e se a política do computador permite executá-lo de lá. Se não permitir, apontar o diretório com a propriedade do Playwright para uma pasta do usuário.

## Tamanho
App-image de ~364 MB: `runtime` 157 MB + `app` 207 MB. Quase todo o `siafi-app` é o `driver-bundle` do Playwright (**204 MB**, traz o Node de Linux, macOS e Windows). Como cada computador só usa o do próprio sistema, dá para reduzir bastante regerando esse jar só com a pasta `driver/win32_x64`. Fica como a próxima etapa, depois que o pacote comprovadamente rodar no Windows. O runtime também pode encolher com `--add-modules` explícito ou `jlink` próprio.

## Decisões do usuário (10/10/2026)
1. **Formato de entrega: instalador `.exe`/`.msi`** com atalho no Menu Iniciar (instalação por usuário, sem administrador). Quem constrói precisa do **WiX Toolset** no Windows. Próximo passo: perfil `empacotar-instalador` com `--type exe` (ou `msi`), `--win-per-user-install`, `--win-menu`, `--win-shortcut` e `--win-upgrade-uuid` fixo (para uma versão nova substituir a anterior em vez de instalar ao lado). O `app-image` continua como saída intermediária e como plano B.
2. **Ícone e nome** do app: pendentes (hoje "SiafiLiquidacao", ícone padrão do Java).
3. **Atualização:** continua manual (instalar a versão nova por cima). Atualização automática segue fora do escopo.
