# Servidor MCP do Hub

MCP é o jeito padrão de um assistente de IA usar uma ferramenta. O `HubMcp` deixa um assistente consultar o SIAFI pelo mesmo código da janela. Vai dentro do pacote do app, sem dependência nova.

## O que ele faz
| Ferramenta | Escreve no SIAFI? |
|---|---|
| `situacao_siafi`: diz se o Chrome da ferramenta está aberto e logado | — |
| `consultar_ne`: descrição, subelemento e Valor a Liquidar no CONNE | — |
| `listar_dhs_da_ne`: DHs da NE no CONDH (primeira página) | — |
| `detalhar_dh`: observação, situação e empenhos de uma DH da lista | — |
| `conferir_liquidacao`: monta o resumo de uma NP Optante e devolve um código | — |
| `preencher_liquidacao`: preenche o `incdh` e para no Pré-Doc | ✓ |

A `preencher_liquidacao` só existe quando o servidor é iniciado com `--preencher`. O código da conferência vale uma vez.

## Travas
- Verificar Consistência, Salvar Rascunho e Registrar não existem no servidor. São cliques do usuário.
- As consultas abrem o SIAFI sem a transação `incdh` e sem permissão de digitar em campo de escrita.
- Quem loga é o usuário, no Chrome da ferramenta. O servidor não recebe nem guarda PIN ou senha.
- Banco, agência e conta não saem na resposta. O usuário confere na tela.
- Com uma DH em edição, ele não navega.
- Origem de outro credor, aviso que pede resposta, troca de UG e alerta de Optante e Não Optante param com o motivo. O usuário decide na janela do Hub.
- De janeiro a março a NE precisa vir com o ano.
- Só NP Optante, com um subelemento, na UG em que o usuário está logado.

O nome do credor, os valores e o número da NE saem na resposta e vão para o assistente que estiver ligado. Antes de usar, veja se isso é permitido na sua unidade.

## Como ligar
1. Abra o Chrome pelo Hub e faça login no SIAFI. Deixe só essa aba.
2. No assistente, cadastre um servidor MCP do tipo stdio com o comando abaixo, a partir da pasta do pacote:

```
java -cp "app/*" br.tesouraria.siafi.app.mcp.HubMcp
```

De outro computador, o mesmo comando pode ir por SSH.

## Situação
Rodou no SIAFI real em 29/12/2026, sem `--preencher`, com o usuário já logado: `situacao_siafi`, `consultar_ne`,
`listar_dhs_da_ne` e `detalhar_dh` funcionaram, cada uma em 5 a 40 segundos. `conferir_liquidacao` e
`preencher_liquidacao` só foram testadas com dados fictícios. Roteiro em `docs/TESTES-PENDENTES.md`, seção H.

O teste real achou dois defeitos, já corrigidos e repetidos no real:
- O detalhe de um DH aberto só para consulta no CONDH contava como DH em edição e travava as consultas seguintes. Agora
  a trava olha os botões da tela: "Registrar" só existe na edição e "Alterar Documento Hábil" só na consulta. Na dúvida, trava.
- Depois de uma NE não encontrada (AT0053), a consulta seguinte no CONNE parava com o aviso da anterior. A correção é no
  `Navegador.irPara`, então vale também para a janela do Hub.
