# Próximas frentes (planejadas em 10/10/2026; atualizado em 11/10/2026)

> **Documento histórico.** Em 17/10/2026 as frentes A (instalador e SQLite, fases 1 a 4) e B (impostos em Java) estão feitas e aguardam o teste real; a renomeação para Siafi Automation Hub também. Estado atual e branches: `docs/ESTADO.md`. Os nomes antigos de pasta e pacote abaixo (`siafi-liq`, `siafiliq`, "SIAFI Liquidação") valiam na época; veja `docs/renomeacao-2026-10-17.md`.

**Resumo em 11/10/2026:** a frente A avançou muito (pacote de distribuição verificado em dois computadores; SQLite fases 1 e 2 feitas) e está **pausada** até o teste real da DH. A frente B não começou. O estado completo e o próximo passo estão em `docs/ESTADO.md`.

O SIAFI fecha nos fins de semana, então o teste real da interface JavaFX com uma DH só pode acontecer num dia útil, das 8h30 às 22h30. Até lá, **a `main` não recebe nada da interface JavaFX**. Para não parar, o trabalho segue em duas frentes cortadas da `interface-javafx`.

## Regras de branch
- **A `main` recebeu a interface JavaFX e o SQLite (fases 1 a 3) em 14/10/2026**, depois do teste real feito pelo usuário. Branches novas partem da `main`; as antigas `interface-javafx` e `instalador-sqlite` ficam só como histórico.
- Cada frente tem sua branch e um assunto só. Nomes sugeridos: `instalador-sqlite` e `impostos-java`.
- As duas frentes mexem em partes diferentes: a primeira em `app` (e um pacote novo de persistência), a segunda no novo módulo `siafi-impostos`. Pontos de contato possíveis: o `pom.xml` raiz (lista de módulos), o menu em `InicioView`/`SiafiAutomationHubApplication` e `ArquiteturaTest`. Quem integrar primeiro resolve o conflito.
- Cada frente nova entra na `main` mesclada sobre a `main` atualizada, com a suíte inteira verde e o OK do usuário.
- A branch `claude/siafi-tax-verification-script-0z275v` (só repetia a `interface-javafx`) foi apagada pelo usuário em 11/10/2026. O script Python já está na `main`, em `scripts/`.

## Frente A: instalador (`jpackage`) e SQLite
Objetivo: o contador instala o app sem Java, sem admin, e a ferramenta lembra o que já aprendeu (apelidos, NEs, NFs lançadas).

**Instalador.**
- `jpackage` com Java embutido (`jlink`), sem exigir administrador (instalação por usuário). Alvo: Windows, ícone e nome "SIAFI Liquidação".
- **Riscos a resolver primeiro:** (1) o Playwright para Java traz um pacote com Node (`driver-bundle`, grande) que precisa ir dentro do app e achar o caminho fora do JAR; (2) o JavaFX para Windows tem de entrar no runtime (módulos `javafx.controls`/`graphics`); (3) o pacote `.exe`/`.msi` pede WiX no computador de quem constrói, enquanto um `app-image` (pasta) não pede; (4) o Chrome continua sendo o do usuário, não vai embutido; (5) `PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1` já é passado pela ferramenta.
- **Decisão do usuário (10/10/2026): entrega por instalador `.exe`/`.msi`**. **Superada em 11/10/2026 pela descoberta do Controle inteligente de aplicativos**, que bloqueia o `.exe` não assinado do `jpackage`: a entrega recomendada passou a ser o **zip com Java Temurin assinado + `.cmd`** (perfil `distribuir`). O instalador `.exe` só serve onde o Controle inteligente está desativado, ou depois de um certificado de assinatura institucional. Atualização automática continua **fora** (CLAUDE.md, "Fora da v1").
- **Feito (10/10/2026):** spike e perfil Maven `-Pempacotar` (`.\mvnw.cmd -q -DskipTests -Pempacotar package -pl siafi-app -am`), provados no Linux (janela abre; Playwright conecta usando só o Java embutido). Resultado, tamanho e decisões em `docs/jpackage-spike.md`. **Falta provar no Windows**, sem Java instalado. Perfil `instalador` (`.exe` por usuário, atalho, UUID fixo; precisa de WiX 3.14) gerou e instalou no Windows em 11/10/2026, mas o **Controle inteligente de aplicativos bloqueia o `.exe` (não assinado)**. Alternativa **provada em outro computador** (11/10/2026): Java assinado + `.cmd` (perfil `distribuir`, zip sem `.exe` nosso), desde que o zip seja desbloqueado (marca de origem do arquivo baixado). Detalhes em `docs/jpackage-spike.md`. Próximos: reduzir o `driver-bundle` (204 MB) para só o Windows; ícone; certificado institucional (perguntar à TI ou ao SERPRO); computadores da TI com Kaspersky.

**SQLite (v2, desenho já no CLAUDE.md, "Dados locais").**
- Tabelas: NEs, subelementos (valor a liquidar com data da leitura), credores (CNPJ, nome, apelido), DHs lançadas, NFs lançadas. **Sem dados bancários e sem senha/PIN/certificado.**
- Banco local por máquina, em `%LOCALAPPDATA%\siafi-liq\`, com exportar/importar. Dependência: `org.xerial:sqlite-jdbc`.
- Funções que entram: apelido por CNPJ guardado, aviso de NF duplicada (CNPJ + nº da NF, só aviso), descrição da NE vinda do cache, botão "reler do CONNE". **O Valor a Liquidar nunca vem do cache** (regra do CLAUDE.md: sempre reler).
- O log técnico continua sem CNPJ, valores, nomes e dados bancários; o banco é dado do usuário e fica só na máquina dele.
- Camada de persistência isolada em interface (para testar com banco em memória). O núcleo `siafi-core` não conhece o banco.
- **Escopo escolhido (10/10/2026): o desenho completo**, em quatro fases (apelido, NEs/credores, DHs e NFs lançadas com aviso de duplicada, exportar/importar). Spec para aprovação: `docs/superpowers/specs/2026-10-10-sqlite-design.md`. Spec aprovada em 10/10/2026. **Fases 1 e 2 feitas** (apelido por CNPJ; NE, subelemento, nome do credor e dica da NE); **faltam as fases 3 (DHs e NFs lançadas, NF duplicada, sugestão da DH de origem, lista com situação) e 4 (exportar e importar).** Resumo e pendências no Windows: spec, seções 9 e 10.

## Melhorias futuras (registradas em 11/10/2026)
- **Renomear tudo de uma vez:** **feito em 17/10/2026** com o nome **Siafi Automation Hub** (escolhido pelo usuário no lugar de `app-automacoes-siafi`), na branch `claude/project-thread-va18en`: pacotes `br.tesouraria.siafi.*`, módulos `siafi-*`, classes com sufixo de papel, zip, atalhos e pasta de dados com cópia da antiga. De → para: `docs/renomeacao-2026-10-17.md`.
- **Reduzir mais o ZIP:** Java sob medida com `jlink` (menos ~20 a 30 MB; exige conferir a assinatura do `javaw.exe` e testar no Windows). Ver `docs/jpackage-spike.md`.
- **Organização das pastas e dos scripts Python**, e **documentos de contexto na `main`** (ponteiro claro de v1 e v2): pedidos pelo usuário em 11/10/2026, ainda sem plano.

## Frente B: porte do script de impostos para Java (`siafi-impostos`)
Objetivo: a conferência de impostos (GERCOMP × planilha) vira a segunda automação do menu ("Pagamento de Imposto", hoje "Em breve").

- **O Python em `scripts/` é a especificação.** Os testes de `scripts/tests/` e as planilhas fictícias são o critério: o Java tem de passar nos mesmos casos. Spec do script: `docs/superpowers/specs/2026-10-09-conferencia-impostos-design.md`; achados do teste real: `docs/conferencia-impostos-resultado.md`; roteiro: `docs/conferencia-impostos-roteiro-teste-real.md`; mapa Python → Java: `docs/migracao-arquitetura.md`, seção 5.
- Por D2 de `docs/arquitetura-decisoes.md`, o porte só vale depois de teste real supervisionado, de uso em pelo menos um fechamento de mês sem surpresas e das regras pararem de mudar. **Confirmar com o usuário se esses critérios já foram atendidos antes de gastar o porte.** Sem isso, a frente pode começar só pelo núcleo que ela exige (fase 6 abaixo).
- Fases (cada uma termina com a suíte verde):
  1. **`core.telas` do GERCOMP e do Documento Hábil** em `siafi-core`, com a **espera de requisições A4J** (o `networkidle` do Playwright não serve; ver "O que o núcleo precisa absorver" em `docs/arquitetura-decisoes.md`). Seletores em `.properties` por tela. O núcleo continua sem regra de negócio e sem importar `siafi-dh` nem `siafi-impostos`.
  2. **Regra de negócio** no módulo `siafi-impostos`: períodos, leitura da planilha (Apache POI), conferência. Porta `periodos.py`, `planilha.py`, `conferir.py`.
  3. **Permissões** próprias do módulo (`Permissions`), com os rótulos proibidos valendo como em todo o núcleo, e teste.
  4. **Interface**: etapas guiadas próprias dentro do app, no mesmo estilo da Liquidação (coordenador sem toolkit + vista JavaFX), e o cartão do menu deixa de ser "Em breve".
- Regras de segurança do script continuam: só lê o SIAFI; nunca clica em Verificar Consistência, Salvar Rascunho nem Registrar; para na primeira divergência; Chrome e sessão únicos com a Liquidação (nunca duas automações ao mesmo tempo).
- Dados de teste só fictícios; telas novas passam pela skill `sanitizar-telas-siafi`.

## Antes de começar qualquer frente
1. Decidir com o usuário a ordem (A, B, ou as duas em sessões separadas).
2. Cortar a branch da `interface-javafx` mais recente (`git fetch origin` e `git switch -c <nome> origin/interface-javafx`).
3. Escrever o spec da frente e esperar o OK do usuário (regra do projeto: se não está na especificação, perguntar).
4. Rodar a suíte inteira antes do primeiro commit para ter a linha de base (4 testes de `siafi-core` falham só na nuvem, esperando o Chrome com depuração remota; rodam no Windows).
