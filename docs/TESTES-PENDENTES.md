# Testes manuais pendentes

Este é o **único** arquivo de roteiro de testes reais. Tudo o que já foi verificado no SIAFI/Receita reais saiu daqui; o que está abaixo ainda precisa ser conferido, com o usuário olhando a tela (token A3, SIAFI só das 8h30 às 22h30).

Regras que valem em qualquer teste: a ferramenta nunca clica em *Verificar Consistência*, *Salvar Rascunho*, *Registrar*, *Descartar* nem *Concluir e enviar* (Reinf); não faz login; não digita senha, PIN nem dado bancário. Rascunhos deixados no SIAFI são descartados à mão pelo usuário. Se a ferramenta parar, anotar **Tela, Passo e O que aconteceu** (sem CNPJ, valores nem nomes).

## Preparar um computador (qualquer um)
1. Instalar Git, Google Chrome, JDK 21 (app Java) e, só para o laboratório Python, Python 3.11+ (marcar "Add to PATH").
2. Um clone só, **fora do OneDrive**:
   ```powershell
   git clone https://github.com/rizzoguilherme/siafi-automation-hub.git
   cd siafi-automation-hub
   git checkout main   # a v3 (19/10/2026); para testar outra branch, troque o nome
   ```
   Se o git disser `not a git repository`, a pasta é cópia sem `.git` ou você está fora dela: clone de novo numa pasta limpa.
3. App Java (inclui Liquidação e Impostos, interface JavaFX): `.\mvnw.cmd -q -pl siafi-app -am test-compile exec:java`. Verificação rápida: `.\mvnw.cmd -q test` (no Windows, tudo verde).
4. Abrir o Chrome pelo botão **Abrir Chrome** do app (na Liquidação, *Conectar*; na tela Impostos o próprio cartão conecta ao rodar) (perfil separado, depuração remota). Em cada máquina o perfil é novo: instalar nele as extensões do token A3 e do SERPRO e logar no SIAFI. **Uma aba só** (aba em branco é permitida).

## A. Tela Impostos do app Java (nada testado no real)
Menu inicial > cartão **Pagamento de Imposto** (botão *Menu inicial* volta sem perder o estado): 4 cartões em ordem; o seguinte só abre quando o anterior fecha, e um cartão fechado pode ser refeito. O andamento dos cartões fica só em memória (o número do pagamento e o que já foi declarado no mês ficam guardados): se fechar o app, recomece pelo cartão 2 com "começar no beneficiário N". Os cartões 2 e 4 abrem o SIAFI antes de rodar.

| # | Cartão | A ferramenta | O usuário | Fecha quando |
|---|---|---|---|---|
| 1 | Planilha | Confere a planilha contra GERCOMP/CONDH (só leitura) e grava `- conferido.xlsx` com a aba Reinf | Escolhe a planilha (fechada no Excel) e o dia de vencimento (20 a 25) | Sem NP divergente |
| 2 | EFD-Reinf | Preenche o R-4020 por beneficiário e confere o totalizador | Login gov.br/SERPRO; **Concluir e enviar** em cada beneficiário, depois **Continuar** | Último totalizador conferido |
| 3 | DCTFWeb | Só a orientação (5 passos) | Transmitir e baixar o PDF da guia | 5 passos marcados (PDF opcional; pode ir no cartão 4) |
| 4 | Guia → NP | Lê o PDF e monta a NP de recolhimento até o Pré-Doc | Confirma a NP de origem; **Verificar Consistência e Registrar** | "Aguardando você" com o resumo |

### Conferir primeiro: unidades (Fase A)
0. **Matriz e Secundária:** no topo da tela, definir CNPJ, UG e período (MM/AAAA) da Matriz e **Aplicar**; escolher **Secundária**, definir os dados dela e **Aplicar** (CNPJ com ou sem máscara; valor inválido mostra o erro em vermelho e não muda nada). Fechar e abrir o app: os dados voltam. O Reinf roda sem perguntar CNPJ nem período. Mudar o CNPJ ou o período de uma unidade avisa que os beneficiários **dela** foram zerados (a outra unidade não muda). A guia (cartão 4) de um CNPJ da outra unidade é recusada, dizendo em que unidade ela deveria estar. O seletor troca os cartões sem perder tabela, resumo nem andamento de nenhuma das duas. Durante uma execução, em qualquer unidade, os campos e o **Aplicar** ficam travados e o seletor continua livre. O aviso "Confira que o SIAFI está na UG de..." aparece sempre; a troca de UG só acontece nos cartões 1 e 4, com o Sim do usuário (seções F2 e F3).

### Conferir mais de um pagamento no mesmo mês (29/12/2026)
- **Abrir o 2º:** depois do 1º pagamento, clicar em **Novo pagamento neste mês** e confirmar. Os cartões ficam vazios, o título muda para "2º pagamento" e o cartão 3 mostra os 6 passos da retificadora. Fechar e abrir o app: continua no 2º.
- **Reinf do 2º:** usar uma planilha com notas já declaradas e notas novas. O plano deve listar só as novas; beneficiário já enviado com nota nova aparece como "retificar à mão". Conferir isso **antes** de Concluir e enviar.
- **Guia repetida:** informar a DARF do 1º pagamento no cartão 4. A ferramenta pergunta e, no Não, para sem abrir o SIAFI.
- **Primeiro uso:** o registro começa vazio, então o que foi pago antes desta versão não é reconhecido.

### Conferir os passos e a caixa "Agora é com você" (Fase B)
- **Passos dos cartões 1, 2 e 4:** cada cartão mostra a lista de passos (○ pendente, ◔ em curso, ✓ feito, ✋ é com você, ✗ erro); o passo em curso e o seu ficam em destaque; os feitos do começo recolhem em "✓ n passos feitos" (um clique abre). No cartão 1 a lista fica acima da barra e da tabela, sem repetir a etapa. O cartão 3 mantém as caixas de marcar (ficam verdes ao marcar).
- **Caixa dentro do cartão:** no Reinf (plano "Confere?", login, SERPRO, Concluir e enviar) e no cartão 4 (escolher a NP de origem) a pergunta aparece **dentro do cartão**, com Continuar/Cancelar ou Sim/Não, e nada cobre a janela. Enquanto ela espera, nenhum outro cartão (nem da outra unidade) pode iniciar. Respondida, a caixa some. A pergunta "Executar mesmo assim?" e os avisos da tela continuam no painel por cima.
- **Captcha:** quando a Receita pede o captcha, o passo "Resolver o captcha" fica com ✋ e a frase, sem botão; ao chegar na aba do Reinf o ✋ some sozinho.
- **Resumo curto do beneficiário:** no Reinf, o passo "Conferir o totalizador" mostra "n de m: 2 naturezas · 5 detalhamentos".
- **Sem texto repetido no cartão 2 (e no 4):** no "Confere?" inicial do Reinf, a ordem é situação, passos, caixa "Agora é com você" só com a pergunta curta e, por fim, "Resumo e histórico" (aberto, recolhível) com o plano uma única vez; a recomendação "conclua o cartão anterior" é uma linha logo abaixo do título.
- **Parada:** o passo onde parou fica ✗ com o motivo em português claro; "Detalhes técnicos" (Tela, Passo, O SIAFI respondeu) aparece recolhido só quando parou. O texto do cartão não tem mais "Agora é seu:"; a situação e o resumo (resultado, divergências, tempos) continuam. Refazer ou Recomeçar do zero volta os passos a pendente.

### Conferir em cada cartão
1. **Planilha (progresso e retomada):** durante a leitura a barra e a etapa mudam; a tabela ganha uma linha por NP; numa parada, **Continuar de onde parou** não relê as NPs já lidas; **Recomeçar do zero** apaga o `.progresso`; fechar o app no meio e voltar oferece Continuar; o `.progresso` (ao lado da planilha) some ao concluir. Ao retomar, se o GERCOMP mudou as linhas (valor ou CNPJ) de uma NP já lida, ela é lida de novo e o cartão avisa em amarelo; o aviso de progresso descartado ou de falha ao gravar também fica visível até o fim.
   **Planilha (esperas, tempo e controle):** (a) com o SIAFI fora da tela inicial (saia para outra tela no meio), a conferência deve avisar em ~2 s "o SIAFI não está na tela inicial… clique em Continuar" e o Continuar retoma sem perder as NPs lidas; (b) o limite por passo agora é 30 s: esperas normais (Pesquisar, abrir NP) não podem dar falso alarme; se derem, me diga qual passo; (c) a barra mostra "média N s/NP · faltam ~X" e o resumo final traz o tempo total, a média e as 3 etapas mais lentas: **me mande esses números** para otimizarmos o que pesa; (d) **Interromper** termina a NP em curso e para, com o SIAFI de volta à lista, e o Continuar funciona; (e) **Recomeçar do zero** limpa tabela, barra, etapa e avisos no mesmo clique; (f) a etapa não aparece repetida no texto do cartão.
   **Planilha (resultado):** o resumo traz "Pagamentos gravados na aba Reinf"; NPs divergentes não entram na aba. Comparar 2 ou 3 linhas da aba Reinf com o Pré-Doc na tela (Natureza, Observação, Base, Total). Cabeçalho da planilha com texto diferente do esperado (ex.: "DOCUMENTO HÁBIL", "VALOR (R$)") pode ser recusado: se acontecer, anotar o cabeçalho.
2. **Reinf:** usa o CNPJ e o período da unidade escolhida no topo da tela, sem perguntar nada. Primeiro teste: **um** beneficiário com uma natureza. Beneficiário enviado nunca é preenchido de novo (usar "começar no beneficiário N"). Divergência no totalizador para no beneficiário. No fim, o fechamento R-4099 é do usuário.
   **Cartões fora de ordem:** todos os botões ficam habilitados. Fora de ordem aparece "Executar mesmo assim?" (Cancelar é o padrão; dois cliques seguidos geram uma pergunta só). Reinf em outro dia: **Escolher planilha conferida…** (recusa arquivo sem aba Reinf ou vazio, com a mensagem; trocar de planilha zera o progresso dos beneficiários). Cartão 4: **Informar PDF da guia…** quando o cartão 3 não foi feito na sessão. Confira também se os botões novos dos cartões 2 e 4 aparecem inteiros na janela (não vi esses dois cartões em imagem, só o 1).
   **Continuar de onde parou na aba do EFD-Reinf (caminho feliz verificado no real em 15/10/2026; os casos de parada abaixo ainda não foram forçados):** com 2 ou 3 beneficiários, deixar o fluxo parar no meio de um beneficiário N (ex.: fechar à mão um quadro, ou esperar uma recusa do Reinf no "salvar o pagamento"). **Não feche a aba do EFD-Reinf** nem volte à Receita. No cartão 2 deve aparecer **Continuar de onde parou (benef. N)** ao lado do Iniciar (o Iniciar continua lá, com o caminho de sempre). Clicar: (a) passos "Conferir o login", "Resolver o captcha", "Representar", "Abrir o EFD-Reinf" e "Abrir o SERPRO" aparecem ✓ com "já feito (aba do EFD reaproveitada)" e nenhuma aba é aberta nem fechada; (b) o "Resumo e histórico" começa com "Retomando no beneficiário N de M"; (c) a ferramenta abre um formulário **novo** do R-4020 pelo menu (Rendimentos Pagos/Creditados > Incluir pagamento/crédito > R-4020), sem clicar em cancelar, descartar nem limpar no formulário que ficou pela metade; (d) **confere o contribuinte** na legenda "Informações de identificação do evento (Contribuinte : …)" antes de digitar qualquer coisa; (e) **pergunta**, na caixa "Agora é com você" do cartão 2, "Retomar no beneficiário N de M. Confira no Reinf que o beneficiário N AINDA NÃO foi enviado. Pode preencher o beneficiário N?" com **Sim/Não** (Não é o padrão; o passo "Preencher" fica com ✋ enquanto espera) e nada foi digitado até aqui; (f) com **Sim**, preenche o beneficiário N do zero e segue como sempre (Concluir e enviar é seu). Testar também o **Não**: o cartão para com "EFD-Reinf: retomada cancelada por você; nada foi preenchido." e o formulário aberto pelo menu fica em branco. Anotar se o Reinf mostrou algum aviso ao sair do formulário pela metade (ex.: "deseja sair sem salvar?"): a ferramenta não responde a ele e deve parar dizendo que não conseguiu abrir o R-4020.
   Casos de parada da retomada (nada pode ser digitado no Reinf): ainda não forçados; ver a seção **E. Casos ainda não forçados no real (15/10/2026)**, grupo 1.
3. **DCTFWeb:** "Pronto" habilita com os 5 passos marcados; o PDF é **opcional** aqui (o rótulo diz "PDF da guia (opcional; pode informar no cartão 4)"). Se escolher um PDF, ele precisa existir. Concluir sem PDF não apaga uma guia já informada no cartão 4. O cartão 4 sem nenhum PDF continua parando com a mensagem de sempre.
4. **Guia → NP:** o PDF é conferido antes de tocar no SIAFI (soma, DOC N, vencimentos, 1 página). Pede confirmação da NP de maior número do credor 170010 (recusa → próxima). Copia a NP, confere que não veio linha de origem, preenche Dados Básicos, Principal Sem Orçamento (PSO060, um item por código), Dados de Pagamento e Pré-Doc, lê de volta e **para**. Conferir DOC N, total, códigos e vencimento.
   **Se parar em "Ler e conferir o PDF"** (o passo agora diz o motivo, ex.: "a guia não passou na conferência: não achei o Número do Documento no PDF"), rode o diagnóstico na pasta do repositório (PowerShell) e me mande a saída. Ele mostra o texto que a ferramenta lê do PDF com **todo número trocado por 9** e o motivo da recusa; não mostra o nome do arquivo. Copie antes o PDF para uma pasta sem espaços (ex.: `C:\guia\guia.pdf`):
   ```powershell
   .\mvnw.cmd -q -pl siafi-impostos -am install -DskipTests
   .\mvnw.cmd -q -pl siafi-impostos exec:java "-Dexec.mainClass=br.tesouraria.siafi.impostos.darf.DiagnosticoGuia" "-Dexec.args=C:\guia\guia.pdf"
   (Caminho com espaços, como `C:\Users\Nome Sobrenome\Downloads\x.pdf`, agora também funciona; se der "não achei o arquivo", copie o PDF para `C:\dev\guia.pdf` e use esse caminho.)
   ```
   Confira a saída antes de mandar: não deve haver nenhum número diferente de 9 (a razão social aparece; apague essa linha se preferir).
5. **Retornar ao SIAFI (cartão 4) (verificado no real em 15/10/2026: funcionou, com e sem a aba do SIAFI; os casos de erro estão na seção E):** (a) **com a aba do SIAFI aberta:** com as abas da Receita, do EFD-Reinf e da DCTFWeb abertas além da do SIAFI, clicar em **Retornar ao SIAFI** e confirmar em **Fechar abas e retornar**: só a aba do SIAFI fica aberta, na frente, e o aviso diz "Abas fechadas: N. O Chrome está de volta ao SIAFI." (N = quantas fechou).
   (b) **sem a aba do SIAFI** (você a fechou para abrir a Receita; no teste de 15/10/2026 o botão respondia "Não achei a aba do SIAFI; nada foi fechado."): com 2 ou 3 abas abertas (Receita, EFD-Reinf, uma em branco), confirmar: fica **uma** aba só, que vai para a página de login do SIAFI, e o aviso diz "Abas fechadas: N. Abri o SIAFI; se pedir login, entre com o token A3.". A ferramenta **não** faz login nem escolhe o certificado. **Anote o que o SIAFI mostrou:** a tela de login (pedindo o token A3) ou direto a tela inicial (sessão ainda válida). Se o aviso disser "Fechei N abas, mas não consegui abrir o SIAFI: …", anote o nome que vem depois dos dois-pontos.
   Clicar em **Retornar ao SIAFI** e escolher **Cancelar** (o padrão): nenhuma aba é fechada. Os casos de erro (Chrome fechado, aba que não fecha, aba do SIAFI já fechada) estão na seção **E**, grupo 2.

### Pontos sem verificação real
- Cartão 1: o limite de **60 s por passo** no SIAFI é estimativa; retomada com o GERCOMP real (a lista mudou entre a parada e a retomada); texto "aguardando o SIAFI há N s".
- Reinf com paginação do totalizador; Reinf digitando com `fill` e caindo para tecla a tecla se a máscara estragar.
- PDF real da DCTFWeb lido pelo PDFBox (VERIFICADO em 15/10/2026: a guia certa, com recibo, passou na conferência; abaixo o histórico): no primeiro teste real parou com "não achei o Número do Documento" (causa provável, não confirmada no PDF real: o PDFBox entrega a capa como tabela, rótulos numa linha e valores na outra). A leitura passou a procurar o DOC N no texto todo (capa e rodapé, um só valor), aceitar texto depois do vencimento da capa e usar o rodapé ("Pagar até:", "Valor:") quando o valor não vem logo depois do rótulo; testado só com PDFs fictícios nos dois arranjos. **Testar de novo com o PDF real**; se parar, rodar o diagnóstico do cartão 4 (acima) e mandar a saída.
- Cartão 4: rótulo `INCLUIR` (`lista_PSO_painel_incluir`) e o Confirmar da situação PSO; ER0272 ao confirmar a linha de origem; valor da linha de origem = Valor Total; cópia da NP do 170010 sem linha de origem; seletor `ugEmitente_output` como Recolhedor; limite de **234** caracteres da Observação do Pré-Doc (a ferramenta para se passar).
- CONDH por credor com mais de uma página (só há tela sintética).
- Mensagens do SIAFI em modal (AT0048, ER0287).
- Rascunho aberto detectado só pelo Tipo de Documento.
- Alternar SIAFI e Receita no mesmo Chrome com a regra de aba única.
- Continuar de onde parou no Reinf (só com páginas salvas e servidor local): o endereço real da aba (`https://www3.cav.receita.fazenda.gov.br/reinfweb/#/...`, reconhecido pelo site `cav.receita.fazenda.gov.br` com ponto e o caminho `/reinfweb`); se a legenda "Contribuinte : …" existe também no formulário em branco aberto pelo menu no Reinf real (nas páginas salvas existe); se o menu R-4000 funciona saindo de um formulário pela metade sem pedir confirmação; se o SERPRO ainda está aberto (a retomada não pede de novo; o pedido de envio lembra dele).
- Os passos e a caixa redesenham a cada evento do fluxo e uma vez por segundo; conferir se não pisca nem perde o foco do botão Continuar.
- `ImpostosPermissions` (módulo) e `TelasImpostosTeste` (núcleo) repetem os mesmos conjuntos: mudar um exige mudar o outro.

## B. App Java de DH (v1 fechada; só o que faltou)
- **Caso G:** com aba com página aberta, o Preencher para (correto); depois de fechar a aba, o segundo Preencher ainda exigiu Nova DH. Esperado: recomeçar sem Nova DH. Se repetir, copiar a mensagem inteira.
- Preencher com a **janela do Chrome minimizada** (a leitura funcionou; o preenchimento não foi testado).
- Elementos **52** (DSP201; o usuário decidiu não testar) e **35/40** (o 39 passou com DSP001).
- Origem aceita numa página do CONDH que **não é a 1 nem a última**.
- AT0048 e ER0287 como modal (alerta nativo ou painel?).
- Duas ou mais NFs e valor com milhar já passaram no teste 5; sem pendência.
- Falha não explicada: "Perdi a conexão com a aba do SIAFI (PlaywrightException)" logo após o Confirmar do Principal Com Orçamento; se voltar, copiar a linha completa.
- Descartar os rascunhos dos testes antigos no SIAFI (só o usuário pode).

### B2. Melhorias de 17/10/2026 (PR 18; nada testado no real)
Antes: copie o `dados.db` (o banco passa para a v4 na primeira abertura).
1. **Catálogo:** em "DHs lançadas", *Atualizar catálogo de NPs*. Ele roda na Matriz e na Secundária (pergunta antes de trocar a UG; Não pula a unidade). Conferir o andamento, o resumo por unidade, *Interromper* entre uma NP e outra e que a segunda rodada só lê as NPs novas. Anotar quanto tempo levou a primeira. A **tabela do catálogo** (abaixo dos botões) mostra as NPs com a coluna Optante (Sim, Não, Sem marca), os filtros e o total por unidade. **Queda no meio** (fechar o SIAFI ou tirar a rede durante a leitura): a ferramenta para dizendo unidade, página e quantas NPs guardou; as NPs aparecem na tabela; *Continuar de onde parou* segue daquela página e depois vai para a Secundária.
2. **Origem com dois itens** no Principal Com Orçamento: a busca por CNPJ recusa com "Tem 2 itens..." e vai para a próxima, antes do *Copiar de*.
3. **Preferência:** credor com NPs de tipos diferentes; a oferecida deve ser a do mesmo tipo da NE. Sem nenhuma do mesmo tipo, aparece o aviso e a situação é corrigida no Principal.
4. **Aba extra:** abrir uma aba com um site; a mensagem cita o site e diz para fechar e clicar de novo.
5. **Já registrei:** depois de registrar no SIAFI, clicar em "Registrar n° NP" (rodapé, ao lado de Novo documento hábil). Deve mostrar a NP nova (não a de origem) e perguntar "Atualizar índice?". **Salve essa página do SIAFI** (Ctrl+S, "Página da Web, completa") para o seletor ser conferido.
6. Chrome minimizado: decidido que não há checagem (o Chrome minimizado continua rodando).

## C. Laboratório Python (`scripts/`, opcional)
Já verificado no real em 14/10/2026 (conferência, Reinf com 18 beneficiários e DARF até o Pré-Doc). Comandos, em `scripts/` depois de `py -m pip install -r requirements.txt`:
```powershell
py -m conferencia_impostos.conferir "C:\...\planilha.xlsx" --dia-vencimento 22
py -m reinf_impostos.preencher "C:\...\planilha - conferido.xlsx" --periodo MM/AAAA --cnpj-btl <14 dígitos> [--comecar-no N]
py -m darf_impostos.preencher "C:\...\guia.pdf"
```
Pendências: beneficiários 3 e 14 do teste do Reinf (totalizador conferido à mão); Reinf dos Correios com totalizador em uma linha por imposto; aviso "observação cita imposto" ruidoso (23 NPs; ajustar com o texto das Observações); NP mista (DAR + DARF) com vários recolhedores para o script; CPF de recolhedor (11 dígitos) é comparado como CNPJ.

## D. Decisões abertas (não são testes)
- Cartão 1, pré-checagem de ~1,5 s do campo de comando: se aparecer o aviso "o SIAFI não está na tela inicial" logo depois de login ou navegação, com o SIAFI na tela inicial, é falso alarme (dá para subir o tempo da checagem). Me avise.
- O limite de 30 s agora vale para todos os cartões dos Impostos (antes 60 s): confira os cartões 2 e 4 em latência normal; um passo lento do cartão 4 (escrita no `incdh`) para a execução e pode deixar rascunho aberto para você descartar.
- Escolher planilha conferida lê o `.xlsx` na thread da janela (pode travar um instante em arquivo grande); arquivo aberto no Excel pode estar desatualizado. Menores adiados: Interromper termina como "Parou" e grava uma linha no log técnico.
- Retomada do cartão 1: a "impressão" que decide reaproveitar uma NP lida cobre só as linhas do GERCOMP (CNPJ e valor). Se a dedução ou o Pré-Doc mudar sem o GERCOMP mudar, a NP reaproveitada não percebe; na dúvida, use **Recomeçar do zero**. Outras observações menores da revisão: Recomeçar sem confirmação, leitura do arquivo de progresso na thread da tela a cada segundo (pode pesar em OneDrive), progresso sem a data da leitura.
- Sanitizador de telas não troca tokens `eyJ…` (JWT); um CPF real ficou no histórico do Git (commit `1108f4d` e anteriores, `docs/telas-siafi/`). Reescrever histórico (force-push, só com autorização) ou aceitar o risco do repositório privado.
- Log técnico por máquina (sem CNPJ, valores nem nomes) ainda não existe no laboratório Python.
- Cartão 1: **Recomeçar do zero** sem confirmação (apaga o `.progresso` direto).
- **Unidades (Matriz e Secundária):** o que foi digitado nos campos CNPJ, UG e Período e não foi aplicado (botão Aplicar) é descartado ao trocar de unidade; confira no teste real se isso surpreende. O cartão 2 aceita qualquer arquivo "- conferido" sem amarrar a planilha ao CNPJ da unidade (lacuna conhecida; ver seção E, grupo 4). Se a outra unidade esperar uma resposta sua (por exemplo, enviar o beneficiário no Reinf), aparece "✋ Matriz espera você" ao lado do seletor.
- **Passos (Fase B):** as frases dos passos, os ícones e o recolher dos feitos são a primeira versão; anotar no teste real o que ajustar (frase confusa, ícone que a fonte do Windows não mostra, destaque fraco).
- Persistir o progresso do Reinf em arquivo local para o "começar no beneficiário N" ser automático.

## E. Casos ainda não forçados no real (15/10/2026)
Tudo o que só foi testado em unidade (páginas salvas, servidor local, JUnit) e **ainda não foi exercitado** no SIAFI, na Receita ou no Reinf reais. Marcar cada item e remover daqui quando verificado. Em todos, o resultado esperado inclui: nada digitado, nada enviado, nenhuma aba fechada além do previsto.

**1. Continuar de onde parou no EFD-Reinf (paradas)**
- [ ] Sem aba do EFD-Reinf aberta: para com "Não achei a aba do EFD-Reinf aberta. Use Iniciar, que passa pela Receita."
- [ ] EFD-Reinf aberto em outro contribuinte (representação de outro CNPJ): para em "conferir o contribuinte" dizendo que é de outro contribuinte; nada preenchido.
- [ ] Aba extra com página (pesquisa, SIAFI) além da Receita e do EFD-Reinf: para pedindo para fechá-la.
- [ ] Duas abas do EFD-Reinf: para pedindo para deixar só uma.
- [ ] Modal "deseja sair sem salvar?" na frente do menu ao abrir o R-4020: a ferramenta não responde a ele e para dizendo que não conseguiu abrir o R-4020. Anotar o texto exato do modal.
- [ ] Pergunta Sim/Não "o beneficiário N ainda não foi enviado" respondida **Não**: para com "EFD-Reinf: retomada cancelada por você; nada foi preenchido." e o formulário aberto pelo menu fica em branco. Se o fluxo tinha parado depois do Concluir e enviar (esperando o totalizador), o N pode já ter sido enviado: responder Não e anotar se a pergunta apareceu e se o texto ficou claro.

**2. Retornar ao SIAFI (erros)**
- [ ] Chrome da ferramenta fechado: "Não consegui falar com o Chrome da ferramenta; nada foi fechado."
- [ ] Uma aba que não fecha no meio do caminho: para e avisa qual falhou; as outras abas ficam como estavam; nada é reaberto sozinho.
- [ ] Aba ligada não é a do SIAFI mas existe outra aba do SIAFI aberta: a mensagem hoje é imprecisa; anotar o texto e o que ficou aberto.
- [ ] Depois de reabrir o SIAFI: anotar se veio a página de login ou direto a tela inicial (sessão ainda válida); o aviso é "Abas fechadas: N. Abri o SIAFI; se pedir login, entre com o token A3."
- [ ] Prompt do certificado A3 ao reabrir: a ferramenta não escolhe o certificado nem faz login; o usuário responde. Se o aviso disser "Fechei N abas, mas não consegui abrir o SIAFI: …", anotar o que vem depois dos dois-pontos.
- [ ] Com a aba do SIAFI já fechada (só Receita e outras): "Não achei a aba do SIAFI; nada foi fechado." (na sessão em que a aba existe, o caminho feliz já passou).

**3. Cartão 1 (Planilha)**: itens ainda abertos, detalhados na seção D e em "Pontos sem verificação real".
- [ ] Falso alarme da pré-checagem de ~1,5 s ("o SIAFI não está na tela inicial") logo depois de login ou navegação.
- [ ] Limite de 30 s por passo em latência normal, nos cartões 1, 2 e 4: sem falso alarme; se parar, anotar o passo.
- [ ] Retomada com o GERCOMP real alterado entre a parada e a retomada: a NP com linha mudada é relida e o cartão avisa em amarelo.
- [ ] Texto "aguardando o SIAFI há N s".
- [ ] **Recomeçar do zero** (sem confirmação, apaga o `.progresso`): limpa tabela, barra, etapa e avisos no mesmo clique; conferir se a falta de confirmação surpreende.
- [ ] Retomada reaproveitando NP cuja dedução ou Pré-Doc mudou sem o GERCOMP mudar: a ferramenta não percebe (lacuna conhecida); na dúvida, Recomeçar do zero.

**4. Unidades (Matriz e Secundária)**
- [ ] Guia (cartão 4) de um CNPJ da outra unidade: recusada, dizendo em que unidade deveria estar.
- [ ] Mesmo CNPJ nas duas unidades: recusado ao aplicar, com o erro em vermelho; nada muda.
- [ ] Mudar CNPJ ou período de uma unidade: avisa que os beneficiários **dela** foram zerados; a outra unidade não muda.
- [ ] Duas unidades com planilhas, tabelas, resumos e andamento independentes; o seletor troca os cartões sem perder nada de nenhuma.
- [ ] Texto digitado e não aplicado é descartado ao trocar de unidade: conferir se surpreende.
- [ ] "✋ Matriz espera você" aparece ao lado do seletor quando a outra unidade espera uma resposta.
- [ ] Lacuna conhecida: o cartão 2 aceita qualquer arquivo "- conferido" sem amarrar a planilha ao CNPJ da unidade. Esperado hoje: **aceita**; o usuário confere que a planilha é da unidade selecionada. Não tratar como defeito do teste.

**5. Interface (Fase B)**
- [ ] Glifos ○ ◔ ✓ ✋ ✗ na fonte do Windows: os cinco aparecem (se algum virar quadrado, anotar qual).
- [ ] `PassosPanel` redesenha uma vez por segundo e a cada evento: o botão Continuar não perde o foco nem pisca.
- [ ] **Recomeçar do zero** e **Refazer** voltam os passos do cartão a pendente.
- [ ] Botões novos dos cartões 2 e 4 aparecem inteiros na janela (só o cartão 1 foi visto em imagem).
- [ ] Frases dos passos, destaque do passo em curso e recolher dos feitos: anotar o que ajustar.

## Como registrar o resultado
Marcar aqui, sem dado real, o que passou e o que falhou, e **remover o item daqui** quando estiver verificado (mover a regra, se houver, para `CLAUDE.md` ou `docs/ESTADO.md`).

## F. Fase C, teste real supervisionado da troca de UG (porta de entrada das Tasks 3 e 4 do plano)

Só a operação sozinha, sem ligar nada aos cartões ainda. Com o Chrome da ferramenta aberto, **logado no SIAFI e na tela inicial**, uma aba só (a do SIAFI), no PowerShell, na pasta do repositório:
```powershell
git pull
.\mvnw.cmd -q -pl siafi-core -am install -DskipTests
.\mvnw.cmd -q -pl siafi-core exec:java "-Dexec.mainClass=br.tesouraria.siafi.core.telas.TrocarUgManual" "-Dexec.args=<UG de 6 números>"
```
A ferramenta nunca troca sozinha: ela pergunta no console **"Trocar a UG do SIAFI de X para Y? (s/N)"** e só troca com **s**.
1. **UG igual à atual** (use a que aparece no cabeçalho): deve dizer "O SIAFI já estava na UG pedida; nada foi feito." e **não abrir nenhuma tela**.
2. **UG da outra unidade, respondendo N** (ou só Enter): deve parar com "Troca de UG cancelada por você; nada foi trocado." (o menu Configurar Acesso > Trocar UG pode ter sido aberto; a UG do cabeçalho não muda).
3. **UG da outra unidade, respondendo s:** troca e confere ("UG trocada e conferida no cabeçalho do SIAFI."). Volte para a UG original do mesmo jeito.
4. **UG que não está na lista:** deve parar antes de perguntar ("A UG da unidade não está entre as que o seu acesso permite").
**Me conte (sem CNPJ):** (a) o submenu abriu com o mouse e o Trocar UG foi clicado? (b) o `select` listou as UGs? (c) depois de Confirmar Alteração o SIAFI recarregou, voltou ao painel, pediu autenticação (token A3)? (d) a regra de aba única foi afetada (abriu outra aba)? (e) depois da troca a tela inicial com o campo de comando continua disponível? Se algo disso for diferente do esperado, o `GarantirUg` (e o plano) são ajustados antes de ligar aos cartões 1 e 4 e à Liquidação.

### F2. Troca de UG ligada aos cartões 1 e 4 (Fase C, Task 3; nada testado no real ainda)
Com a UG preenchida no topo da tela para a unidade escolhida (por exemplo, Matriz 160xxx e Secundária 167xxx):
1. **Cartão 1** com o SIAFI numa UG **diferente** da unidade: o primeiro passo "Conferir a UG do SIAFI" fica ✋ com a pergunta "Trocar a UG do SIAFI de X para Y (unidade …)?" **dentro do cartão**. **Não**: o cartão para ali ("Troca de UG cancelada por você; nada foi trocado") e nada é lido. **Sim**: troca, o passo vira ✓ "UG trocada e conferida" e a conferência segue.
2. **Cartão 1 com a UG já certa:** o passo vira ✓ "o SIAFI já estava na UG da unidade", sem pergunta.
3. **Unidade sem UG** (campo UG vazio): o passo vira ✓ "sem UG definida; confira a UG do SIAFI à mão" e tudo segue como antes.
4. **Cartão 4:** a ordem é "Ler e conferir o PDF" → "Conferir a UG do SIAFI" → "Escolher a NP de origem". Com a guia **de outra unidade** o cartão para no PDF **antes** de qualquer pergunta de UG. Com a unidade certa e a UG errada no SIAFI, pergunta e troca como no cartão 1; **Não** não deixa nada aberto no `incdh`.
5. Depois da troca, confira que o cartão segue normalmente (a tela inicial do SIAFI com o campo de comando continua disponível) e que **a aba única** não foi afetada.

### F3. "UG da nota" na Liquidação (Fase C, Task 4; nada testado no real ainda)
Campo novo **"UG da nota"** no formulário da Liquidação (6 números; vazio = a UG atual do SIAFI, como sempre foi):
1. **Vazio:** tudo como antes; nenhuma tela de troca de UG abre.
2. **UG igual à do SIAFI:** a Conferir segue sem pergunta (a ferramenta só lê o cabeçalho).
3. **UG diferente** (ex.: uma nota da UG 167): a Conferir pergunta, na janela, **"Trocar a UG do SIAFI de X para Y agora?"** com **Trocar a UG** / **Não trocar** (padrão **Não trocar**; Esc e fechar a janela também não trocam). **Não trocar**: a Conferir para com "Troca de UG cancelada por você; nada foi trocado" e **nada é lido** do CONNE. **Trocar a UG**: troca, confere o cabeçalho e só então lê a NE.
4. **UG com formato errado** (5 números, letras): a Conferir recusa na hora, antes de abrir qualquer tela.
5. **Preencher depois de trocar a UG no SIAFI à mão** (entre a Conferir e o Preencher): o Preencher **para antes de escrever** ("a UG do SIAFI não é mais a UG da nota que foi conferida… rode a Conferir de novo").
6. Confira que o CONNE, o CONDH e o `incdh` seguem normais depois da troca (a tela inicial com o campo de comando, a aba única).

## G. Não Optante de material (22/10/2026; nada testado no real)

Spec `docs/superpowers/specs/2026-10-22-nao-optante-design.md`; plano `docs/superpowers/plans/2026-10-22-nao-optante.md`. Só material (elementos 30 e 52, com DH de origem Não Optante). Serviço (35, 39, 40) segue recusado, porque exige Detacustos. **Sempre parar antes de salvar**: nada de *Verificar Consistência*, *Salvar Rascunho* ou *Registrar*. Na aba Dedução só se clica o *Confirmar* da linha, do painel e do popup de cálculo. Se a ferramenta parar, anotar **Tela, Passo e O que aconteceu** (sem CNPJ, valores nem nomes).

Antes de qualquer teste: no Pedido, marcar **Não Optante** e conferir que aparecem Percentual, Código de Recolhimento e Natureza de Rendimento (e somem ao desmarcar). Percentual fora da lista (2,2; 1,24; 5,85; 7,05; 9,45) ou código/natureza com tamanho errado devem ser recusados antes de abrir o SIAFI.

1. **Material 30 e 52 (DSP101 e DSP201):** Conferir uma NE de consumo (30) e uma de permanente (52). No Resumo: percentual, tributos com valores, Valor da Receita, líquido, datas da dedução (dia 20 do mês seguinte à emissão, ou o próximo dia útil) e o saldo (usa o valor bruto, só aviso). Preencher até o Pré-Doc final e parar. Anotar se o SIAFI aceitou DSP201 com a NE de 52 (o 52 não foi testado nem na Optante).
2. **Percentuais 2,2% e 9,45%:** em 2,2 (IR 1,2; CSLL 1) e em 9,45 (IR 4,8; CSLL 1; COFINS 3; PIS/PASEP 0,65), conferir que o popup de cálculo devolve o mesmo Valor da Receita que a ferramenta calculou. Se for diferente, a ferramenta para mostrando a diferença: anotar o valor do SIAFI e o esperado.
3. **Uma NF e duas NFs:** Observação dos Dados Básicos com `// NÃO OPTANTE` no fim. Observação do Pré-Doc da Dedução, por exemplo `DARF NF 4730: IR (1,2/100) R$ 2,88 - CSLL (1/100) R$ 2,40` (uma NF) e `DARF NF 5070 5071: ...` (duas NFs, números separados por espaço). Anotar se o campo aceitou o texto inteiro.
4. **Origem do mesmo CNPJ e de outro CNPJ:** sem DH da mesma NE, a sugestão deve ser a NP Não Optante de maior número do mesmo CNPJ (recusadas avisam o motivo e a próxima é tentada). Sem nenhuma do CNPJ: qualquer Não Optante, com aviso de troca do Código do Credor dos Dados Básicos, do Favorecido de Dados de Pagamento e do Recolhedor pelo CNPJ do pedido. O favorecido do Pré-Doc tem que bater com o CNPJ do pedido (se não, parar).
5. **Origem informada à mão:** com uma DH Não Optante real (aceita) e com uma DH Optante (deve parar com o motivo "NAO OPTANTE" e nada escrito). **Nota:** a DH informada é procurada nas NPs realizadas do ano, da última página para trás, nas **últimas 30 páginas** da lista (limite da v1); DH mais antiga que isso para com "limite da v1". Anotar em qual página achou, se a ferramenta mostrou.
6. **Código e natureza divergentes (sobrescrita):** uma origem com código ou natureza diferentes do pedido. A ferramenta digita o do pedido, relê e avisa. Anotar se o SIAFI mostrou alguma mensagem ao trocar.
7. **Soma diferente do Valor da Receita (parada):** só se acontecer naturalmente (por exemplo, arredondamento do SIAFI). Não forçar valores. A ferramenta tem que parar sem *Confirmar* do popup, mostrando a diferença.
8. **Fecho `// NÃO OPTANTE` com acento:** NPs reais com `NÃO OPTANTE` (acento) devem ser aceitas como Não Optante; a Optante com `// OPTANTE` não passa nessa regra. Ponto final no fim é opcional. Anotar a Observação exata (sem CNPJ) se recusar uma NP que deveria passar.
9. **Observação da DARF e limite 234:** com duas NFs, o texto deve caber e o SIAFI não deve cortar. Acima de 234 caracteres a ferramenta **recusa antes de digitar** (mensagem "A Observação da DARF tem N caracteres; o limite é 234"): anotar se foi isso.
10. **Recurso 3, Período e ids do Pré-Doc da Dedução:** o Recurso deve ser 3 e o Período a data de emissão contábil. Os ids são **inferidos** do Pré-Doc de DARF (`predocDarfModal_recursoItens`, `predocDarfModal_periodoApuracao_calendarInputDate`, Observação `observacaoPredoc`, *Confirmar* `btnConfirmarPredoc`), porque a tela salva da dedução é só de consulta. Se a ferramenta não achar um campo, ela para: anotar o campo e a mensagem.
11. **Clique que abre a edição do Recolhedor (hipótese):** a hipótese é que clicar no texto do Recolhedor copiado abre a linha em edição (sem *Alterar Selecionados*). Se o campo não aparecer, a ferramenta para com "O campo do Recolhedor não entrou em edição depois do clique". Se a lista não tiver linha, ela clica no *Incluir* da lista de recolhedores. Anotar o que o SIAFI mostrou.
12. **Cliques novos sem Tentar Novamente:** os cliques da aba Dedução e do Pré-Doc da Dedução (*Confirmar* da linha, do painel e do popup, *Confirmar* do Pré-Doc, Incluir da lista de recolhedores) **não usam** o botão Tentar Novamente, porque a retomada não foi ligada a eles. Se um clique não responder, a ferramenta deve parar e dizer onde, sem reclicar. Testar só se acontecer (ou com rede lenta).
13. **Incluir do favorecido:** em uma NP sem favorecido na lista de Dados de Pagamento, a ferramenta usa *Incluir* (o SIAFI preenche o favorecido). O valor do favorecido deve ser a soma das NFs menos o Valor da Receita; conferir na tela antes de *Confirmar*.
14. **Pré-Doc final (OB Crédito):** se o tipo de OB não vier como OB Crédito, a ferramenta seleciona OB Crédito e confirma a troca só pelo botão liberado para isso (`incdh.predoc.tipo_ob_confirmar`). Dados bancários do favorecido e do pagador só para conferência; o usuário preenche os bancários. Parar antes de *Registrar*.
15. **Código DARF e Natureza no catálogo (23/10/2026):** em "Atualizar catálogo de NPs", uma NP Não Optante nova deve ser guardada com o Código e a Natureza da aba Dedução (os seletores `condh.deducao.codigo` e `condh.deducao.natureza` vêm de uma tela real, mas a leitura nunca rodou no SIAFI). As NPs Não Optantes já catalogadas ficam sem esses dois campos até a próxima atualização, que abre cada uma e lê **só a aba Dedução** (o andamento diz "li só a aba Dedução"). Anotar se a aba abriu, se os números batem com a tela e se a ferramenta não clicou em mais nada.
16. **Usar com Não Optante:** com a caixa Não Optante marcada, o botão *Usar* de uma NP do catálogo preenche Código e Natureza (só os campos vazios; o que foi digitado fica). Código e Natureza **vazios** no Preencher: a ferramenta usa os da NP copiada e mostra "o da NP de origem" na tela Dedução, sem digitar nada. Origem de **outro CNPJ** com os campos vazios: tem que parar antes do `incdh`, pedindo Código e Natureza.
17. **Trava de Optante e Não Optante (23/10/2026):** com um CNPJ que já tem NP Não Optante no catálogo ou nas DHs registradas, deixar a caixa **desmarcada** e clicar em Conferir: tem que aparecer o aviso "Você marcou OPTANTE" antes de qualquer leitura no SIAFI, e *Corrigir a caixa* não pode abrir nada. Com um CNPJ só de Optantes, **marcar** Não Optante: aviso "Você marcou NÃO OPTANTE". CNPJ sem histórico: nenhum aviso. Anotar se o texto ajudou a decidir e se apareceu aviso desnecessário.
18. **Lista de percentuais:** com a caixa Não Optante marcada, a lista mostra os cinco percentuais com os tributos de cada um; escolher um e conferir que o Resumo e a aba Dedução usam o mesmo percentual.

Ao final de cada caso, o que o usuário deve anotar: valores que a ferramenta mostrou (sem CNPJ, nomes nem bancários), mensagem exata do SIAFI e em qual passo parou.

- [ ] Origem informada (Não Optante) pelo filtro Número do CONDH (`condh.filtro.numero_dh`, ao lado de Tipo): confirmar que o id `formConsultarDH:numeroDH_input` aceita o número sem zeros à esquerda e traz só a NP.
- [ ] Tipo da NE no CONNE (`conne.tipo_empenho`): para NE Ordinária com NFs diferentes do Valor a Liquidar, o Conferir deve parar.
- [ ] Origem informada conhecida pelo catálogo (Realizado): a pesquisa pelo número abre o detalhe e a ferramenta não aperta Retornar; desconhecida: aperta Retornar e lê o estado na lista da NP.

## H. Virada do ano, vários pagamentos e MCP (29/12/2026; no real, só as consultas do MCP)
- [ ] **NE do ano passado em janeiro:** digitar só `333` mostra "Vai valer a 2027NE000333" abaixo do campo, sem mudar o texto. Digitar `2026NE000333` tira o aviso.
- [ ] **Origem do ano passado:** com DH de origem de 2026 e o Ano do "Copiar de" em 2027, a ferramenta digita 2026 nesse campo, relê, e só então digita o número (decisão do usuário em 29/12/2026). Conferir que a DH copiada é a de 2026, na liquidação e na DARF. Qualquer outra diferença de ano continua parando.
- [ ] **Vários pagamentos do mesmo imposto no mês:** conferir na DARF do segundo pagamento se o valor e o vencimento são os dele.
- [x] **MCP, só consultas (sem `--preencher`), 29/12/2026:** `situacao_siafi`, `consultar_ne`, `listar_dhs_da_ne` e `detalhar_dh` rodaram com uma NE e um DH reais. Os valores fecham entre si (total do subelemento menos o valor a liquidar = líquido mais deduções do DH).
- [x] **MCP, uma consulta depois da outra, 29/12/2026:** detalhe de DH seguido de NE, e NE inexistente (AT0053) seguida de NE existente.
- [ ] **Janela do Hub depois de NE não encontrada:** digitar uma NE que não existe, corrigir e conferir de novo. Não pode repetir o AT0053.
- [ ] **MCP, `conferir_liquidacao`:** o resumo é igual ao do Conferir da janela para o mesmo pedido.
- [ ] **MCP com `--preencher`:** só depois dos dois acima, com o usuário olhando a tela. Tem que parar no Pré-Doc.

## I. Telas da v5 (29/12/2026; nada testado no Windows nem com o SIAFI aberto)
- [ ] **Visual novo:** passar por todas as telas no claro e no escuro, com a janela pequena e maximizada. Todo texto dá para ler, nada fica cortado e a versão aparece só no fim de Configurações.
- [ ] **Barra de conexão:** com o Chrome da ferramenta fechado, a barra diz isso em todas as telas e o Abrir Chrome funciona de qualquer uma. Depois do login, ela mostra o SIAFI aberto. Fechar o Chrome: a barra muda sozinha.
- [ ] **UG na barra:** aparece depois que a ferramenta lê a UG numa tela do SIAFI e é a mesma do cabeçalho do SIAFI. Trocar a UG pelo cartão dos Impostos: a barra acompanha.
- [ ] **Barra durante uma automação:** conferir uma liquidação do começo ao fim com a barra ligada. Ela não pode atrapalhar nem fazer a ferramenta parar.
- [ ] **Configurações, unidades:** o CNPJ e a UG já guardados aparecem; mudar e guardar vale na tela Impostos.
- [ ] **Configurações, feriados:** incluir um feriado e conferir se o vencimento sugerido na Liquidação pula esse dia. Tirar o feriado depois.
- [ ] **Configurações, dia de vencimento, tema e animações:** fechar e abrir o app; as escolhas continuam.
- [ ] **Configurações, cópia de segurança:** exportar num arquivo e importar de volta; a lista de documentos continua igual.
- [ ] **Impostos:** só a etapa atual fica aberta; ao concluir uma, a próxima abre. Dá para abrir as outras à mão.
- [ ] **Pendências no Início:** documento sem NP e imposto do período aparecem e abrem a tela certa. Só vale o que passou pela ferramenta e o período guardado em cada unidade.
- [ ] **Documentos Lançados:** buscar por NE, credor, CNPJ, NP e valor; trocar o filtro com um documento escolhido e conferir que a escolha não passa para outro.
