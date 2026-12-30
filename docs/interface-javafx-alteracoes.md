# Interface JavaFX: alterações e correções (10/10/2026)

Registro do que mudou na branch `interface-javafx` depois do primeiro fechamento da interface, com a causa de cada defeito. Complementa `docs/superpowers/specs/2026-10-10-interface-javafx-design.md` (desenho) e `docs/interface-javafx-roteiro-teste-real.md` (roteiro do teste real). **Nada disto foi verificado no SIAFI real**: os defeitos foram achados pelo usuário usando a janela, e as correções foram verificadas por testes automáticos (JavaFX sem tela, Monocle) e, no item 4, também contra um Chrome real de teste.

## 1. Cartões do menu inicial "andavam" (commit `f58ba16`)
- **Sintoma.** Ao abrir o painel principal (às vezes) ou ao clicar em *Menu inicial*, o cartão de *Pagamento de Imposto* avançava devagar em direção ao de *Liquidação Automática*.
- **Causa.** Em `InicioView.cartao()` a largura do conteúdo do cartão era amarrada à largura do botão (`b.widthProperty() - 48`), e a largura preferida do botão vinha desse conteúdo. Era um laço de realimentação: a cada quadro de renderização a largura mudava 1 px (medido: Liquidação de 420 para 302 px em 120 quadros).
- **Correção.** A largura dos dois cartões passa a vir só da largura da janela: `(largura - 2 × margem - espaço) / 2`, sem depender do conteúdo.
- **Teste.** `InicioViewTest.cartoesNaoMudamDeTamanhoEntreQuadros` (mede entre quadros reais com `AnimationTimer`; falhava antes: 417 → 377 px).

## 2. Cartões não voltavam ao tamanho depois de maximizar (commit `63b074a`)
- **Sintoma.** Maximizar a janela e depois diminuir deixava os cartões grandes.
- **Causa.** A correção 1 tinha amarrado também o `minWidth` dos cartões à largura atual. A largura mínima do menu crescia com a janela e nunca mais diminuía (420 → 740 px e ficava).
- **Correção.** `minWidth` fixo em 0; só `prefWidth` e `maxWidth` seguem a janela.
- **Teste.** `InicioViewTest.cartoesVoltamAoTamanhoOriginalQuandoAJanelaEncolhe`.
- **Lição para a interface.** Largura de componente deve vir do pai, nunca do próprio conteúdo nem de si mesma (nem em `min`, nem em `pref`, nem em `max`).

## 3. Chrome fechado depois de conectar (commit `deab779`)
Três lacunas, achadas lendo o código e reproduzidas com um Chrome real de teste (conectar, matar o Chrome, usar o executor, reabrir e reconectar: a camada de sessão estava correta, o erro vinha em 16 ms e a reconexão levava 0,6 s).

1. **Sem caminho de volta.** Em "Conectada" a etapa Conectar some e *Abrir Chrome* fica inacessível. Com o Chrome fechado sem querer, só errando um Conferir se voltava à conexão. Agora há o botão **Voltar à conexão** no rodapé (etapa Pedido e etapa do resumo). Leva à etapa 1 mantendo o formulário; o resumo, se havia, perde a validade. Não aparece durante Conferir, Preencher ou parada, e não escreve nada no SIAFI.
   - `JanelaController.voltouParaConexao()` e `podeVoltarParaConexao()` (só de `CONECTADA` e `COM_RESUMO`); `LiquidacaoController.voltarParaConexao()`.
2. **Aviso só na etapa Conectar.** Conferir com o Chrome fechado já voltava a "Desconectada", mas a mensagem ficava na etapa 1. Agora também aparece **no rodapé**, em vermelho: "A ferramenta não está conectada ao Chrome. … Clique em Abrir Chrome e depois em Conectar. O que você digitou foi mantido." O aviso some ao conectar ou ao começar um Conferir. Novo método `LiquidacaoView.avisoRodape(texto, tom)`.
3. **Chrome vivo sem janela (hipótese, só no Windows).** Depois de fechar a janela, o Chrome pode seguir em segundo plano com a porta de depuração viva e nenhuma aba. *Abrir Chrome* dizia "já está aberto" e não abria janela, e *Conectar* dizia "nenhuma aba". Agora `ConexaoController.abrirChrome()` consulta `ChromeLauncher.abasDePagina(porta)` (HTTP `/json/list`, sem Playwright) e, se a porta responde com **zero abas de página**, abre o mesmo perfil de novo: o pedido vai para o Chrome que já roda, que abre uma janela nova (não nasce um segundo Chrome). Espera até 10 s por uma aba; se não vier, manda fechar o `chrome.exe` do perfil da ferramenta pelo Gerenciador de Tarefas. **Não foi possível reproduzir no Linux; confirmar no Windows.** Se não era essa a causa do relato do usuário, os itens 1 e 2 já cobrem o caminho de volta.
- **Testes.** `JanelaControllerTest.usuarioVoltaParaAConexaoSoDeConectadaOuComResumo`; `LiquidacaoControllerTest` (`sessaoIndisponivelAvisaNoRodapeQueNaoEstaConectado`, `usuarioPodeVoltarParaAConexaoMantendoOFormulario`, `voltarParaAConexaoNaoFazNadaQuandoJaEstaDesconectada`); `LiquidacaoPaneTest` (botão e aviso do rodapé); `ConexaoControllerTest.chromeVivoSemNenhumaJanelaEhReabertoEmVezDeDizerQueJaEstaAberto`.

## Visual da v5 (29/12/2026)
Pedido do usuário: a janela estava "com cara de IA". Mudou só a aparência, nenhum fluxo.
- **Saíram:** degradês, etiquetas arredondadas, barrinha colorida ao lado dos blocos, caixa dentro de caixa e a versão no cabeçalho.
- **Ficaram:** as cores do SIAFI, o tema escuro e o dourado, agora só no botão principal de cada tela.
- **Início:** os três cartões voltaram lado a lado, com fundo liso (sem degradê), borda fina, cantos quase retos e os três do mesmo tamanho. As pendências ficam em lista simples logo abaixo.
- **Seções:** separadas por uma linha fina. A classe CSS `cartao` continua com esse nome, mas não desenha mais uma caixa.
- **Versão:** no fim de Configurações, sem o "-SNAPSHOT" (`VersaoApp.paraExibir()`).

## 4. Como o diagnóstico foi feito (método)
Para qualquer defeito de interface ou de conexão: reproduzir primeiro com um teste ou medição (JavaFX sem tela, `AnimationTimer` para ver quadro a quadro; Chrome headless real para a conexão), achar a causa, corrigir uma coisa por vez e deixar um teste de regressão que falha sem a correção. Para rodar Chrome como root no Linux, use `--no-sandbox` e `SIAFI_TESTE_CHROME=/caminho/do/chrome`.

## 5. Regras de segurança
Inalteradas. Nenhuma destas mudanças clica em *Verificar Consistência*, *Salvar Rascunho* ou *Registrar*, digita senha/PIN/dado bancário ou toca o SIAFI. *Voltar à conexão* só muda o estado da janela.
