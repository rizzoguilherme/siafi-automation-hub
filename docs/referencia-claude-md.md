# Referência detalhada do CLAUDE.md

Seções movidas **sem alteração de texto** do `CLAUDE.md` para ele ficar enxuto (ele é carregado em toda sessão; este arquivo é lido sob demanda). Se algo aqui conflitar com o `CLAUDE.md`, o `CLAUDE.md` vale. Estado e próximo passo: `docs/ESTADO.md`. Mapa do código: `docs/INDICE.md`.

## Formulário (v1, simples)
Primeira versão (etapa 5): sem cache nem SQLite; todos os campos, inclusive o apelido, são digitados a cada uso (**o apelido e a descrição da NE já voltam sozinhos do banco local, só como sugestão**); botões Conferir e Preencher; a DH de origem é opcional (vazia = busca pelo CNPJ). Versão completa: janela única: NE (com descrição puxada do cache e origem sugerida, editáveis), tabela de NFs (número, data de emissão, valor), marcação Optante/Não Optante, ateste, vencimento sugerido, prévias de `NF.número.APELIDO` e da Observação, botão **Preencher**, painel de status por tela e lista das DHs da sessão.

## Etapas de entrega (testar cada uma antes da próxima)
1. **Conexão:** abrir o Chrome com perfil separado pelo atalho, usuário loga com o token A3, ferramenta só lê o título da página. **É o maior risco.** Se falhar, parar e reavaliar o desenho antes de seguir.
2. **Leitura:** `conne`, CONDH e Dados Básicos, sem escrever nada.
3. **Preenchimento, mesma NE:** fluxo completo com "Copiar de", parando antes de qualquer registro.
4. **Fluxo por CNPJ** (NE sem DH própria) e conferências extras. Código pronto e verificado no real (08 e 09/10/2026): origem por CNPJ com recusa pelo usuário e volta à lista pelo Retornar, troca de situação (Limpar Tela) e correção de empenho, subelemento, Liquidado e contas, elementos de consumo e serviço, duas NFs, valor com milhar, paginação, vencimento passado e futuro, e a busca de NP em qualquer credor (filtros NP, ano e Realizado; leitura de uma página por vez, da mais nova para a mais antiga). Spec: `docs/superpowers/specs/2026-10-07-etapa4-fluxo-cnpj-design.md`; resultados: `docs/etapa4-resultado.md`. Origem de outro credor (teste 12): a ferramenta troca o Código do Credor dos Dados Básicos e o Favorecido de Dados de Pagamento pelo CNPJ do pedido, avisa cada troca, e o SIAFI recarrega os dados bancários do credor certo (só exibidos); segue até o Confirmar do Pré-Doc. **Sem verificação real:** elemento 52 (DSP201, decisão do usuário de não testar) e origem aceita numa página que não é a 1 ou a última.
5. **Interface** (v1 fechada em 09/10/2026; spec: `docs/superpowers/specs/2026-10-08-etapa5-interface-design.md`; roteiro e resultado do teste real: `docs/etapa5-roteiro.md`). Janela única que substitui o terminal: Conectar, Conferir (só leitura, mostra o resumo em tempo real) e Preencher. Sem SQLite na v1. Aprovações e avisos por pop-up: origem (Usar, próxima NP, Cancelar), autorização para buscar origem em outro credor, favorecido da NE diferente do CNPJ e Valor a Liquidar zerado. Caixa Não Optante recusa antes de abrir o SIAFI. Subelemento opcional (vazio = lido do CONNE). Erro no Conferir não exige Nova DH. O que ficou sem verificação real está em `docs/ESTADO.md` e na seção Pendências abaixo.
   **Interface JavaFX (10/10/2026, na `main` desde 14/10/2026, testada pelo usuário):** a janela Swing foi removida; o app tem menu inicial (Liquidação Automática; Pagamento de Imposto "em breve"), quatro etapas guiadas (Conectar, Pedido, Conferir, Preencher), botão *Menu inicial* e botão **Voltar à conexão** (mantém o formulário; só nos estados Conectada e com resumo). Sem Chrome, o Conferir avisa no rodapé que a ferramenta não está conectada e volta à etapa de conexão. *Abrir Chrome* com o Chrome da ferramenta vivo e **sem nenhuma aba** abre uma janela nova no mesmo perfil. Largura de componente vem do pai, nunca do próprio conteúdo. Detalhes e causas: `docs/interface-javafx-alteracoes.md`; roteiro: `docs/interface-javafx-roteiro-teste-real.md`.

## Ideias para a v2
- **Persistência e distribuição** (em planejamento, frente A de `docs/proximas-frentes.md`): SQLite local (NEs, apelidos por CNPJ, DHs e NFs lançadas, aviso de NF duplicada, exportar/importar) e instalador com `jpackage`. Riscos já mapeados: driver Node do Playwright dentro do app, JavaFX no runtime, WiX para `.msi`.
- **Porte da conferência de impostos para Java** (frente B de `docs/proximas-frentes.md`): módulo `siafi-impostos`; o Python em `scripts/` e seus testes são a especificação.
- **Visual:** a janela JavaFX já usa tema com as cores do SIAFI (tokens, Public Sans, movimento desligável); refinamentos ficam para depois do teste real.
- **Renomear o projeto para `app-automacoes-siafi`**: agora só o nome visível; renomear tudo de uma vez (pacotes, Maven, pasta de dados com migração) fica para uma fase própria (`docs/proximas-frentes.md`).
- **Extensão de navegador** em JavaScript com atualização pela loja: decisão de arquitetura ainda não tomada; se for adiante, documentar o que se reaproveita (regras de negócio, seletores, roteiros de teste).
- **Aba extra:** reabilitar o recomeço sem Nova DH (caso G, ver Pendências) e decidir se aba em branco continua permitida.
- **Origem de outro credor:** resolvido na etapa 4 (a ferramenta troca credor e favorecido e o SIAFI traz o banco do credor certo). Fica só como risco: confirmar os dados bancários do Pré-Doc na tela antes de registrar.
- **Incluir Outra Situação** no Principal Com Orçamento (mais de uma situação por DH).
- **Elementos 33, 37 e 38** (passagens, mão de obra, arrendamento): confirmar com o usuário se usam DSP001 e a mesma conta, e liberar.
- **Elemento 36 (pessoa física):** credor sem CNPJ; exige CPF e campos próprios.
- **Não Optante de serviço** (35, 39, 40; exige Detacustos) e **NE com mais de um subelemento**. (O Não Optante de material saiu daqui: implementado em 22/10/2026, roteiro de teste real em `docs/TESTES-PENDENTES.md`, seção G.)
- **Origem com mais de um item no Principal Com Orçamento:** hoje a ferramenta só descobre depois do *Copiar de* e para ("encontrei 2"), deixando rascunho aberto. Ideia: ler a aba Principal na busca e recusar a candidata com aviso, antes de copiar (verificado no real em 09/10/2026, `docs/etapa4-resultado.md`, teste 8).
- **Cache do CONDH no SQLite:** ler o CONDH uma vez, guardar no banco local e buscar a origem nele (hoje cada busca em outro credor percorre as páginas do SIAFI).
- **Origem inteligente:** preferir, entre as NPs do CNPJ, a de mesmo tipo de despesa; deixar o usuário escolher da lista.
- **Corrigir também no modo "mesma NE"** (hoje só avisa).
- **Janela do Chrome minimizada:** testar o `PreenchimentoManual` assim (issue #9) e, se falhar, detectar e avisar.
- **Duas ou mais NFs e valores com milhar** verificados no real (hoje só em telas fictícias).
- **Aviso de aba extra** dizendo qual URL foi encontrada.
- **Leitura do número da NP** depois do registro e pergunta "atualizar índice?".
- **Extensão de navegador** em JavaScript com atualização pela loja (a interface da etapa 5 já existe em JavaFX).
- **Trilha de auditoria**, servidor central, OCR/leitura de PDF, atualização automática.

## Pendências conhecidas
- **Teste real da interface JavaFX e do SQLite** com uma DH (roteiro `docs/interface-javafx-roteiro-teste-real.md`, itens 1 a 21, mais a conferência da dica da NE e do apelido lembrado): feito pelo usuário (informado em 14/10/2026); a junção na `main` foi liberada.
- **Certificado de assinatura de código institucional** (TI ou SERPRO) e computadores com Kaspersky: o pacote `distribuir` funciona sem certificado, mas exige desbloquear o zip baixado; sem assinatura o `.exe` não roda onde o Controle inteligente está ativo.
- **Chrome vivo sem janela no Windows** (hipótese, não reproduzida): confirmar se fechar a janela do Chrome da ferramenta deixa o processo em segundo plano e se *Abrir Chrome* reabre a janela (roteiro, item 19).
- **Caso G (v1):** depois de uma parada por aba extra (antes de qualquer escrita), o segundo Preencher ainda exigiu Nova DH; causa não achada. Detalhes em `docs/ESTADO.md`.
- Sem verificação real: Preencher com a janela do Chrome minimizada; elementos 52 e 35/40; origem aceita fora da página 1 ou última; AT0048/ER0287 como modal.
- Telas novas da etapa 4 já sanitizadas em `docs/telas-siafi/` (08/10/2026). Os `.png` e as pastas `*_files` (exceto `saved_resource.html`) ficam fora do Git. Falta uma tela de CONDH por credor com resultado e com mais de uma página (só existem a de erro `ER0022` e a de "página 1 de 1").
- Nenhuma pendência aberta sobre origem de outro credor (teste 12).
- Confirmar o comportamento do token A3 no perfil separado do Chrome (etapa 1).
- Prints do SIAFI não devem conter CPF, nome de servidor, CNPJ real nem a barra de endereço.

## Arquitetura: status das branches (texto original)
- A migração para a arquitetura-alvo (Fase A) está feita e na `main`: Maven multi-módulo `siafi-core` → `siafi-dh` → `app`. Falta o módulo `siafi-impostos` (porte do script Python).
- A interface JavaFX (menu, etapas guiadas, "Voltar à conexão") e a frente A (pacote de distribuição e SQLite, fases 1 a 3) estão na `main` desde 14/10/2026; a frente B (porte dos impostos para Java) não começou. **Estado completo, comandos e próximo passo: `docs/ESTADO.md`.** Plano e regras de branch: `docs/proximas-frentes.md`.
- Detalhes: `docs/arquitetura-decisoes.md`, `docs/migracao-arquitetura.md`, `docs/interface-javafx-alteracoes.md`.

## Dados locais (SQLite, v2): texto original
Na `main` desde 14/10/2026. **Fases 1 a 3 feitas:** a janela lembra o apelido de cada CNPJ, a descrição e o último Valor a Liquidar visto de cada NE (só exibição, com a data), o nome do credor e o credor da NE lido no CONNE (arquivo `%LOCALAPPDATA%\siafi-automation-hub\dados.db`, um por conta do Windows), guarda as DHs lançadas (aviso de NF já lançada, lista com situação `preenchida`/`registrada`/`não registrada`, apagar, sugestão da DH de origem); falha do banco nunca atrapalha o fluxo e o Valor a Liquidar continua sempre relido do CONNE. Spec aprovada, decisões e progresso: `docs/superpowers/specs/2026-10-10-sqlite-design.md`. **Falta a fase 4 (exportar e importar, importar substitui com backup).** Desenho completo previsto:
NEs (número, favorecido, descrição, valor original, data da leitura); subelementos (NE, subelemento, valor a liquidar com data da leitura); credores (CNPJ, nome, apelido); DHs lançadas (NP, NE, CNPJ, subelemento, valor total, data); NFs lançadas (CNPJ, nº da NF, NP). Sem dados bancários.
