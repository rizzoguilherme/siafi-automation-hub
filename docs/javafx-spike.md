# Spike do JavaFX neste ambiente (2026-10-10)

- **Versões resolvidas:** `org.openjfx:javafx-controls:21.0.5` (e `javafx-graphics`/`javafx-base`, com a variante `linux` aqui; no Windows o Maven baixa a variante `win`), `org.openjfx:javafx-swing:21.0.5` (só teste, para gravar PNG) e `org.testfx:openjfx-monocle:21.0.2` (só teste, JavaFX sem tela).
- **Roda sem tela?** Sim. O surefire do módulo `siafi-app` usa `-Dglass.platform=Monocle -Dmonocle.platform=Headless -Dprism.order=sw -Djava.awt.headless=true`. `FxTeste.disponivel()` sobe o toolkit uma vez; se não subir, os testes de tela são ignorados (`assumeTrue`).
- **Captura de imagem?** Sim: `FxTeste.capturar(no, png)` usa `Scene.snapshot` e grava em `target/visual/` **da raiz do repositório** (o surefire roda na raiz). O PNG do spike mostrou o texto renderizado. As imagens não são commitadas (`target/` é ignorado).
- **Comando:** `mvn -B -pl siafi-app -am test -Dtest=BaseFxTest -Dsurefire.failIfNoSpecifiedTests=false`.
- **Consequência:** as tarefas de tela têm teste automático e captura para conferência visual aqui; o que continua só no Windows é a janela de verdade, o Chrome/SIAFI reais e a sensação de movimento.
- **Fonte Public Sans:** Regular e Bold (OFL) baixadas de `uswds/public-sans` para `siafi-app/src/main/resources/br/tesouraria/siafi/app/fontes/`, com o `OFL.txt`. O JavaFX registra o SemiBold como outra família, por isso o negrito do tema é o Bold.
- **Resultado final (2026-10-10):** todas as telas têm teste automático e captura; as capturas confirmaram o visual (menu, trilho, formulário, parada, painel de pergunta). Continua só no Windows: a janela de verdade, o Chrome/SIAFI reais e a sensação do movimento.
