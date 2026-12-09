# Siafi Automation Hub: automações do SIAFI Web da Tesouraria (DH NP Optante e impostos)

> Cópia pública do projeto que uso na tesouraria de uma organização militar. Todo CNPJ, UG, nome e número de documento aqui é fictício, e o histórico de commits foi reiniciado. A ferramenta não faz login, não guarda senha nem PIN e para no Pré-Doc: conferir e registrar é sempre do usuário.

Aplicativo desktop Windows (Java, JavaFX) que preenche no SIAFI Web a inclusão de Documento Hábil NP Optante. O usuário digita os dados na janela; a ferramenta lê a NE no CONNE, acha a DH de origem no CONDH e preenche as cinco telas do `incdh`, **parando no Pré-Doc**. Verificar Consistência, Salvar Rascunho e Registrar são sempre do usuário.

Regras de segurança e de negócio: `CLAUDE.md`. Estado, pendências e ideias para a v2: `docs/ESTADO.md`.

## Requisitos
- Windows, Java 21 ou superior e Google Chrome.
- Token A3 para o login no SIAFI (a ferramenta não faz login nem guarda senha, PIN ou dado bancário).

## Usar
**Pelo zip (computadores dos usuários):** desbloqueie o `.zip` (botão direito > Propriedades > Desbloquear), descompacte num lugar fixo e dê dois cliques em `Abrir Siafi Automation Hub.cmd`. `Criar atalhos.cmd` cria o atalho no Menu Iniciar e na área de trabalho. Não precisa instalar Java nem ser administrador. Texto completo: `siafi-app/src/dist/LEIA-ME.txt`.

**Pelo código (desenvolvimento):** `.\mvnw.cmd -q -pl siafi-app -am test-compile exec:java` (o `test-compile` é preciso porque os módulos compartilham ajudantes de teste).

**Menu inicial** (setas de voltar e avançar no cabeçalho andam pelas telas visitadas; o botão de modo escuro/claro fica no cabeçalho e a escolha é lembrada):
- **Liquidação Automática:** a DH NP Optante, abaixo.
- **DHs Lançadas:** lista das DHs preenchidas (informar a NP, marcar como não registrada, apagar) e **Exportar dados…** / **Importar dados…** do banco local (importar guarda um backup e pede confirmação), e **Atualizar catálogo de NPs**, que lê as NPs realizadas do ano na Matriz e na Secundária para a busca da origem ficar mais rápida.
- **Impostos Retidos:** quatro cartões em ordem (Planilha, EFD-Reinf, DCTFWeb, Pagamento da DARF), para a unidade Matriz ou Secundária (CNPJ, UG e período guardados por máquina). Roteiro de teste: `docs/TESTES-PENDENTES.md`, seção A.

**Liquidação (DH NP Optante):**
1. Clique em **Abrir Chrome** (perfil separado), faça login com o token e abra o SIAFI. Deixe só uma aba com página no Chrome da ferramenta (aba em branco pode).
2. Clique em **Conectar**.
3. Preencha o formulário: NE, CNPJ (pontuado sozinho), apelido, ateste e as NFs. DH de origem, vencimento e **UG da nota** são opcionais (UG da nota vazia = a UG atual do SIAFI; se for outra, a ferramenta pergunta antes de trocar). O subelemento não se digita: vem da NE e é conferido no CONNE.
4. **Conferir** (só lê o SIAFI) mostra o resumo. Confira.
5. **Preencher** escreve no SIAFI e para no Pré-Doc. Confira a tela e registre você mesmo.
6. **Nova DH** limpa tudo para a próxima.

**Voltar à conexão** (rodapé, nas etapas 2 e 3) volta à etapa de conexão mantendo o formulário, útil se o Chrome da ferramenta foi fechado sem querer. Se o Chrome sumir, o Conferir avisa no rodapé que a ferramenta não está conectada.

**Dados locais:** a janela lembra o apelido de cada CNPJ, a descrição da NE (dica ao digitar a NE), o credor da NE e as DHs lançadas em `%LOCALAPPDATA%\siafi-automation-hub\dados.db` (a primeira abertura copia a pasta antiga `siafi-liq`, sem o perfil do Chrome). O Valor a Liquidar é sempre relido do SIAFI. Sem banco, tudo funciona como antes.

Se a ferramenta parar, a janela diz onde e o que o SIAFI respondeu. Erros no Conferir se corrigem no formulário e se confere de novo, sem Nova DH.

## Desenvolver
- Estrutura (Maven multi-módulo): `siafi-core` (conexão, navegação, seletores, telas, texto, calendário), `siafi-dh` (a automação de DH NP Optante), `siafi-impostos` (conferência de impostos, EFD-Reinf, DARF) e `siafi-app` (janela, banco local e `br.tesouraria.siafi.app.Main`). Nomes antigos de classe e módulo: `docs/renomeacao-2026-10-17.md`. O núcleo nunca importa DH nem app; o `ArquiteturaTest` garante.
- Testes: `$env:PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD="1"; .\mvnw.cmd -q test` (rode da raiz; os testes abrem `docs/telas-siafi` por caminho relativo) (usam o Chrome instalado, em modo headless, contra telas salvas com dados fictícios em `docs/telas-siafi/`).
- Não recompile com a janela aberta.
- Seletores do SIAFI: `siafi-core/src/main/resources/br/tesouraria/siafi/seletores/{menu,conne,condh,incdh}.properties` (um arquivo por tela). Feriados: `siafi-core/src/main/resources/br/tesouraria/siafi/feriados/`.
- Telas novas do SIAFI: troque os dados reais por fictícios antes de commitar (skill `sanitizar-telas-siafi`, que usa `tools/sanitizar_telas.py`; rode sempre com `python -I`).
- Interface JavaFX: só o módulo `siafi-app` (`br.tesouraria.siafi.app.ui.*`) conhece JavaFX. A lógica fica em `LiquidacaoController` (sem toolkit) e o estado em `JanelaController`. Testes de tela rodam sem tela (Monocle). Alterações e causas dos defeitos: `docs/interface-javafx-alteracoes.md`.
- **Distribuição (Windows):** `.\mvnw.cmd -q -DskipTests "-Pdistribuir" "-Djre.zip=CAMINHO_DO_ZIP_DO_TEMURIN_JRE" "-Djre.sha256=SOMA" package -pl siafi-app -am` gera um zip com Java assinado e um `.cmd`, sem `.exe` próprio (o Windows 11 bloqueia `.exe` não assinado). Passo a passo, WiX e a marca de origem de arquivos baixados: `docs/jpackage-spike.md`.
- Estado do projeto e próximos passos: `docs/ESTADO.md`. Frentes e histórico de decisões: `docs/proximas-frentes.md`. O que mudou nesta rodada: `docs/alteracoes-liquidacao.md` e `docs/alteracoes-impostos.md`.
- `scripts/` é o laboratório Python (conferência de impostos, EFD-Reinf, DARF), nunca o produto; o Java é a versão final. Spec da conferência em `docs/superpowers/specs/2026-10-09-conferencia-impostos-design.md`.
