# Melhorias da origem, catálogo de NPs e leitura da NP registrada (17/10/2026)

Aprovado pelo Guilherme em 17/10/2026 ("Implemente 1, 4, 5, 6, 7"). Nenhuma regra de segurança muda: a ferramenta não clica em Verificar Consistência, Salvar Rascunho nem Registrar e nunca repete nada sozinha.

## Decisões do usuário
- **6, onde:** botão "Atualizar catálogo de NPs" no app (tela "DHs lançadas"), rodando para a **Matriz e a Secundária** (UGs de `UnidadesConfig`).
- **6, anos:** só o **ano corrente**.
- **6, o quê:** todas as NPs realizadas, Optante ou não, com a coluna `classificacao` (`OPTANTE`, `NAO_OPTANTE`, `SEM_MARCA`), para o futuro fluxo de Não Optante.
- **4:** só a mensagem de aba extra fica mais clara. **Sem** checagem de Chrome minimizado ("o Chrome minimizado não para de rodar, então é trabalho à toa").
- **7:** "Preferência" (não a lista para escolher).

## 1. Origem com mais de um item
Depois que a candidata passa na regra de Optante, a busca abre a aba Principal Com Orçamento do detalhe no CONDH (`CondhReader.lerPrincipalComOrcamento`, só leitura) e conta os itens. Mais de um: recusa com "Tem N itens no Principal Com Orçamento; a v1 só copia DH de um item." e segue para a próxima. A parada no `incdh` continua como segunda barreira.

## 4. Aba extra
`Navegador.conferirAbaUnica` diz o site de cada aba com página: "Há outra aba com página aberta no Chrome da ferramenta: X. Feche essa aba (abas em branco podem ficar) e clique no mesmo botão de novo." (plural para várias abas).

## 5. NP registrada
Com o Preencher concluído, o botão "Já registrei: ler a nota de pagamento" lê só a mensagem do SIAFI na tela atual (`incdh.registro.mensagem`, `NpRegistradaReader`), descarta o número da DH de origem e aceita só se sobrar exatamente um número de NP. Pergunta "Atualizar índice?"; com Atualizar, grava a NP na DH lançada. Sem número: diz isso e o usuário informa a NP na lista "DHs lançadas". **Pendente:** página salva do SIAFI depois do Registrar, para confirmar o seletor.

## 6. Catálogo de NPs
- Tabela `np_catalogo` (banco v4, migração automática), chave `(ug, np)`: credor, estado, valor líquido, deduções, encargos, classificação, aba Dedução, Observação, situação, itens, NE e subelemento do primeiro item, `lida_em`. Sem dado bancário.
- Varredura (`CatalogoNpService.varrer`): CONDH, NPs realizadas do ano, página por página; abre cada NP (detalhe, Principal Com Orçamento, Retornar) conferindo a linha antes de abrir. Incremental: pula as já conhecidas, a não ser com "Reler também as já conhecidas". Interrompível entre uma NP e outra. Erro: para e mostra onde parou; o lido fica guardado.
- Por unidade: confere a UG logada; se for outra, pergunta antes de trocar (Não = unidade pulada).
- Busca da origem: NP já no catálogo e recusada não é aberta de novo (o aviso cita "Catálogo de NPs, lida em ..."). A NP oferecida é sempre conferida ao vivo; se não passar mais, o catálogo é corrigido. Na busca de qualquer credor, primeiro até 10 Optantes de um item do catálogo (mesmo tipo primeiro), depois a busca página por página de antes.
- Banco ausente ou com falha: a busca funciona como antes.
- **19/10/2026 (pedido do Guilherme depois do teste):** a tela não mostrava o catálogo e a queda parecia perder tudo. Agora: tabela do catálogo em "DHs lançadas" (Unidade, NP, Credor, **Optante: Sim/Não/Sem marca**, Situação, Itens, NE, Lida em; filtros por unidade e Optante; total por unidade); contador ao vivo das NPs guardadas; numa queda a ferramenta para mostrando unidade, página, quantas guardou e o que o SIAFI respondeu, e o botão *Continuar de onde parou* segue daquela página (pulando as já guardadas) e depois para a outra unidade. Nunca tenta de novo sozinha. Cada NP continua gravada logo depois de lida (teste com o banco real em `AtualizacaoCatalogoTest`).

## 7. Preferência pelo mesmo tipo de despesa
A busca oferece a primeira candidata aceita cuja situação combina com o tipo de despesa da NE. As aceitas de outro tipo ficam de reserva e são oferecidas depois, com o aviso de que a situação será corrigida no Principal. A confirmação mostra número, situação, itens e "mesmo tipo".
