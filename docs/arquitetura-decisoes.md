# Decisões de arquitetura

Registro das decisões sobre como o sistema de automações do SIAFI da Tesouraria é organizado. Cada decisão tem data, motivo e o que ela custa.

---

## D1. Todas as automações num único app, em Java (2026-10-09)

**Decisão.** O sistema é um **único app desktop Windows**, em **Java (JavaFX; era Swing até 2026-10-10)**, com instalador `jpackage`. Cada automação é um módulo dele e aparece como uma opção no menu do app. O app já existente (`siafi-liq`, inclusão de DH NP Optante) é a primeira. A conferência de impostos (GERCOMP × planilha) é a segunda.

**Por quê.**
- Os usuários são contadores não técnicos, em vários computadores. O instalador `jpackage` embute o Java e não exige administrador. Python exigiu instalar o Python e pacotes, e isso já deu tropeços.
- O app Java já tem o que todas as automações precisam: conexão com o Chrome (perfil separado, depuração remota), leitura do SIAFI com Playwright, parada com a mensagem do SIAFI, log sem dados sensíveis e a janela.
- Um só lugar para corrigir cada comportamento do SIAFI. Hoje as duas ferramentas duplicam a conexão, os ids do menu, a detecção de mensagem de erro, as regras de segurança, os feriados e a espera pelo redesenho.

**Custo.** Portar o que já foi feito em Python e manter o núcleo com cuidado, porque todas as automações dependem dele.

### Estrutura-alvo (ainda não implementada)

```
siafi-core/          sessão com o Chrome, navegação por comando, espera do redesenho (A4J),
                     mensagens do SIAFI, seletores por tela, feriados, planilha, log, regras de segurança
siafi-dh/        siafi-liq: inclusão de DH NP Optante (conne, condh, incdh)
siafi-impostos/  conferência de impostos (gercomp + planilha)
app/                 janela com o menu das automações e o instalador
```

Princípios do núcleo:
- **Sem regra de negócio.** Só infraestrutura. A regra de cada automação fica no módulo dela.
- **Telas como peças reutilizáveis** (uma para o CONDH, uma para o GERCOMP etc.), com os seletores em um arquivo por tela, fora do código.
- **Segurança no núcleo.** Cada automação declara os cliques que pode fazer, e o núcleo bloqueia o resto. *Verificar Consistência*, *Salvar Rascunho* e *Registrar* ficam proibidos por padrão.
- **Uma sessão do SIAFI por vez.** Duas automações nunca rodam ao mesmo tempo no mesmo Chrome.
- **Dados fictícios.** Nenhum CNPJ, CPF, nome ou token real entra no repositório (ver "Dados de teste" abaixo).

---

## D2. Python como laboratório de testes rápidos (2026-10-09)

**Decisão.** Scripts em Python são permitidos como **laboratório**: servem para descobrir e provar um fluxo no SIAFI real mais rápido do que se faria direto em Java. Eles **não são o produto final**. Quando o fluxo amadurece, é portado para Java dentro do app (D1).

**Por quê.** Na conferência de impostos, o ciclo "ajustar, testar, rodar no SIAFI real" foi muito rápido em Python. Em um dia o script passou pelos HTMLs fictícios e por um teste real supervisionado, e o SIAFI real revelou quatro comportamentos que os HTMLs salvos não mostravam (ver `docs/conferencia-impostos-resultado.md`). Descobrir isso em Java seria bem mais lento.

**Regras para um script de laboratório.**
1. Fica em `scripts/<nome>/`, com testes (`pytest`) e `requirements.txt`. Nunca mexe no código Java.
2. Segue as mesmas regras de segurança do `CLAUDE.md`: só lê o SIAFI, a menos que o usuário autorize o contrário; nunca clica em *Verificar Consistência*, *Salvar Rascunho* nem *Registrar*; não faz login; para na primeira divergência, mostrando onde parou.
3. Usa o mesmo Chrome do app (porta 9222, perfil separado) e **não** abre outro navegador.
4. Dados de teste só fictícios. Para criar telas de teste, salvar o HTML do SIAFI e trocar CNPJ, CPF, nomes e tokens por valores falsos antes de guardar.
5. Cada regra definida pelo usuário e cada achado do teste real entram na especificação do script (em `docs/superpowers/specs/`), com a data.
6. Quem usa o script no dia a dia é a equipe técnica ou o usuário acompanhado. Para os demais contadores, o caminho é o app Java.

**Quando portar para Java.** Todos os itens abaixo:
- o fluxo passou em teste real supervisionado;
- o script foi usado em pelo menos um fechamento de mês sem surpresas;
- as regras de negócio pararam de mudar.

**Como portar.** Os testes do script e as planilhas ou telas fictícias são a **especificação**: o código Java tem de passar nos mesmos casos. O que o script descobriu sobre o SIAFI vai para o `siafi-core`, e a regra de negócio vai para o módulo da automação.

**Custo.** Duas bases de código em paralelo enquanto o script não for portado, e o risco de elas divergirem. Por isso a regra 3 (mesma sessão do Chrome) e a obrigação de registrar cada achado na especificação.

---

## D3. Estratégia de branches e migração (2026-10-09)

**Decisão.** O usuário finaliza as etapas 4 e 5 do `siafi-liq` e as mescla na `main`. Enquanto isso, o script Python de impostos é reestruturado em `siafi_core` + `conferencia_impostos` na própria branch dele (só mexe em `scripts/` e `docs/`). A migração para Java acontece numa **branch nova, `arquitetura-core`, cortada da `main` depois** das junções, porque ela mexe nos mesmos arquivos Java que as etapas 4 e 5 alteram.

**Por quê.** Evitar conflito garantido, manter cada branch com um assunto só e ter a `main` como base única da migração.

**Custo.** A migração espera as etapas 4 e 5 terminarem. Detalhes, ordem de junção, estimativa de tokens e mapa Python para Java em `docs/migracao-arquitetura.md`.

---

## D4. Duas frentes a partir da `interface-javafx` (2026-10-10)

**Decisão.** A interface JavaFX não vai para a `main` sem teste real com uma DH, e o SIAFI fecha nos fins de semana. Para não parar, o trabalho segue em duas branches cortadas da `interface-javafx`: **instalador (`jpackage`) + SQLite** e **porte da conferência de impostos para Java**. Cada uma entra na `main` só depois da `interface-javafx`, com a suíte verde e o OK do usuário.

**Por quê.** As duas frentes não dependem do SIAFI real para avançar, e mexem em partes diferentes (app e persistência; módulo novo `siafi-impostos`). Detalhes, riscos e primeiros passos: `docs/proximas-frentes.md`.

**Custo.** Possível conflito no `pom.xml` raiz, no menu e no `ArquiteturaTest`; e o porte dos impostos ainda deve respeitar os critérios de D2 (teste real, um fechamento de mês sem surpresas, regras estáveis).

---

## Situação em 2026-10-09
| Item | Estado |
|---|---|
| `siafi-liq` (DH NP Optante) | Java, em evolução nas branches de etapa (ver `docs/ESTADO.md` e as branches `etapa*`) |
| Conferência de impostos | Script de laboratório em `scripts/` (`siafi_core` + `conferencia_impostos`), testado no SIAFI real em 2026-10-09 (funcionou); reestruturado no mesmo dia, falta repetir o teste real |
| Núcleo compartilhado em Java (`siafi-core`) | Criado em 2026-10-10 (branch `arquitetura-core`, Fase A): módulos `siafi-core`, `siafi-dh`, `app`; teste de arquitetura impede o núcleo de importar DH/app. Falta o teste real da DH pelo usuário |
| Porte da conferência de impostos para Java | Não iniciado (frente B, D4) |
| Interface JavaFX | Na branch `interface-javafx` (2026-10-10), sem teste real ainda |
| Instalador `jpackage` e SQLite | Planejados (frente A, D4) |

## O que o núcleo precisa absorver (aprendido no teste real)
- Esperar o redesenho (A4J) depois de escolher `Status` e `Agrupar por`, antes de preencher o resto. O `networkidle` do Playwright não serve para isso, porque resolve na hora quando a página já carregou.
- A aba de um Documento Hábil só carrega ao ser aberta (botão com o texto exato "Dedução").
- Depois do *Retornar*, a lista pode voltar em outra página ou ordem: conferir qual NP foi aberta antes de ler.
- O resultado do GERCOMP é paginado (10 por página).
- DAR (imposto municipal) não tem código de recolhimento; o campo é "Código do Município".
- Rótulo desconhecido numa tela: parar, nunca adivinhar.
