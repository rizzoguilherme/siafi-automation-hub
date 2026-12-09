"""Fase 3 dos impostos: inclui no SIAFI (incdh) a NP de recolhimento da DARF a partir do PDF da guia.

Para ANTES de Verificar Consistência, Salvar Rascunho e Registrar: esses cliques são do usuário."""
import argparse
import sys
from datetime import date
from pathlib import Path

from darf_impostos.guia_pdf import ErroGuia, Guia, campos_barras, ler_guia
from darf_impostos.observacao import montar_observacao, periodo_predoc
from siafi_core.conexao import PORTA_PADRAO
from siafi_core.erros import ParouNoSiafi
from siafi_core.seletores import carregar_seletores
from siafi_core.telas import condh, incdh, predoc_darf
from siafi_core.telas import principal_sem_orcamento as pso

CREDOR_ORIGEM = "170010"
TELA = "Impostos fase 3"

ORIENTACAO_DCTFWEB = """\
Antes de eu começar, faça a DCTFWeb à mão (eu não opero a Receita):
  1. Na página inicial da Receita Federal, pesquise "dctfweb" e abra o primeiro resultado.
  2. Confira se o Débito apurado bate com o total da planilha.
  3. Clique em Editar; Expandir/Contrair duas vezes; confira os valores (ex.: 6147-06 PRODUTOS-RETIDO POR ORGAO PUBLICO).
  4. Se conferir: Voltar, Transmitir Declaração, Transmitir sem efetuar vinculações.
  5. Baixe o PDF da guia de pagamento (é o arquivo que você informou ao me chamar).
Quando o PDF estiver baixado, digite pronto."""


def _reais(centavos: int) -> str:
    inteiro = f"{centavos // 100:,}".replace(",", ".")
    return f"{inteiro},{centavos % 100:02d}"


def resumo_final(guia: Guia) -> str:
    """Texto para o usuário conferir na tela do SIAFI (terminal; é o único lugar com DOC N, total e códigos)."""
    codigos = "; ".join(f"{c.codigo} R$ {_reais(c.valor_centavos)}" for c in guia.codigos)
    return (f"Parei com o rascunho preenchido. Confira na tela do SIAFI e faça você mesmo Verificar Consistência e Registrar.\n"
            f"  DOC N: {guia.doc_n}\n  Total: R$ {_reais(guia.total_centavos)}\n  Códigos: {codigos}\n"
            f"  Vencimento: {guia.vencimento:%d/%m/%Y}")


def _escolher_origem(page, sel: dict, ano: int, io) -> int:
    nps = condh.buscar_nps_do_credor(page, sel, CREDOR_ORIGEM, ano)
    for np in nps:
        if io.confirmar(f"Origem: NP {np.ano}NP{np.numero:06d}, valor R$ {_reais(np.valor_centavos)}. Usar esta NP como origem?"):
            return np.numero
    raise ParouNoSiafi(TELA, "escolher a NP de origem", "Nenhuma NP do credor de origem foi aceita")


def _conferir(condicao: bool, passo: str, mensagem: str) -> None:
    if not condicao:
        raise ParouNoSiafi(TELA, passo, mensagem)


def executar(page, caminho_pdf: Path, hoje: date, io, sel: dict | None = None, ano_origem: int | None = None) -> None:
    sel = sel or carregar_seletores()
    io.avisar(ORIENTACAO_DCTFWEB)
    io.esperar("Digite pronto quando o PDF estiver baixado e aperte Enter:")

    guia = ler_guia(caminho_pdf, hoje)
    observacao = montar_observacao(guia)
    periodo = periodo_predoc(guia)
    if len(observacao) > predoc_darf.LIMITE_OBSERVACAO:
        raise ErroGuia(f"a Observação tem {len(observacao)} caracteres e a do Pré-Doc aceita {predoc_darf.LIMITE_OBSERVACAO}")
    barras = campos_barras(guia)
    io.avisar(f"PDF lido e conferido: {len(guia.codigos)} código(s), vencimento {guia.vencimento:%d/%m/%Y}.")

    numero_origem = _escolher_origem(page, sel, ano_origem or hoje.year, io)

    incdh.abrir_incdh_limpo(page, sel)
    incdh.copiar_de(page, sel, numero_origem)
    incdh.conferir_sem_linha_de_origem(page, sel)
    incdh.preencher_basicos(page, sel, observacao, guia.vencimento, hoje, guia.emissao, guia.doc_n, guia.total_centavos)
    _conferir(incdh.ler_valor_documento(page, sel) == guia.total_centavos, "conferir o Valor do Documento",
              "O Valor do Documento no SIAFI não bate com o Valor Total da guia")
    io.avisar("Dados Básicos preenchidos e confirmados.")

    pso.abrir_aba_pso(page, sel)
    situacoes = pso.contar_situacoes(page, sel)
    _conferir(situacoes == 1, "conferir as situações copiadas",
              f"A cópia trouxe {situacoes} situações no Principal Sem Orçamento; esperada 1. Nada foi alterado ali")
    pso.limpar_tela(page, sel)
    pso.informar_situacao(page, sel)
    soma = 0
    for i, codigo in enumerate(guia.codigos):
        pso.incluir_item(page, sel, i, codigo.codigo, codigo.valor_centavos)
        _conferir(pso.item_confere(page, sel, i, codigo.codigo, codigo.valor_centavos), f"conferir o item {i + 1}",
                  f"O item {i + 1} lido na tela não mostra o código {codigo.codigo} com o valor da guia. "
                  f"Forma do texto da área (dígitos como 9): {pso.forma_da_area(page, sel)}")
        soma += codigo.valor_centavos
        _conferir(pso.ler_total(page, sel) == soma, f"conferir o total depois do item {i + 1}",
                  f"O total do Principal Sem Orçamento depois do item {i + 1} não bate com a soma dos itens já confirmados")
    _conferir(pso.ler_total(page, sel) == guia.total_centavos, "conferir o total do Principal Sem Orçamento",
              "O total do Principal Sem Orçamento não bate com o Valor Total da guia")
    io.avisar(f"Principal Sem Orçamento preenchido: situação PSO060 com {len(guia.codigos)} item(ns).")

    incdh.abrir_aba_pagamento(page, sel)
    for aviso in incdh.preencher_dados_pagamento(page, sel, incdh.ler_ug_emitente(page, sel), guia.total_centavos, guia.vencimento):
        io.avisar(f"ATENÇÃO: {aviso}")
    io.avisar("Dados de Pagamento preenchidos e confirmados.")

    predoc_darf.abrir_predoc(page, sel)
    predoc_darf.preencher_predoc(page, sel, observacao, periodo, guia.doc_n, barras)
    lido = predoc_darf.ler_predoc(page, sel)
    esperado = predoc_darf.PredocLido(observacao, periodo, predoc_darf.RECURSO, guia.doc_n, barras)
    _conferir(lido == esperado, "conferir o Pré-Doc", "O Pré-Doc lido de volta não bate com o que foi preenchido")

    io.avisar(resumo_final(guia))


class TerminalIO:
    def avisar(self, texto: str) -> None:
        print(texto)

    def esperar(self, texto: str) -> None:
        input(f"{texto} ")

    def confirmar(self, texto: str) -> bool:
        return input(f"{texto} (s/n) ").strip().lower() in ("s", "sim")


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Inclui no SIAFI a NP de recolhimento da DARF a partir do PDF da guia. "
                                             "Não verifica nem registra: esses cliques são do usuário.")
    ap.add_argument("guia", type=Path, help="o PDF da guia de pagamento (DARF numerada) baixado da DCTFWeb")
    ap.add_argument("--porta", type=int, default=PORTA_PADRAO)
    ap.add_argument("--ano-origem", type=int, help="ano das NPs do credor de origem (padrão: ano corrente; em janeiro, se ainda não houver NP no ano novo, use o anterior)")
    args = ap.parse_args(argv)
    if not args.guia.is_file():
        print(f"PDF não encontrado: {args.guia}")
        return 2

    from playwright.sync_api import TimeoutError as PlaywrightTimeout
    from playwright.sync_api import sync_playwright

    from siafi_core.conexao import conectar

    aviso = "PAROU. Eu nunca clico em Verificar Consistência, Salvar Rascunho nem Registrar. Se houver rascunho aberto no SIAFI, descarte-o à mão antes de rodar de novo."
    try:
        with sync_playwright() as pw:
            executar(conectar(pw, args.porta), args.guia, date.today(), TerminalIO(), ano_origem=args.ano_origem)
    except ParouNoSiafi as erro:
        print(f"{aviso}\n  Tela: {erro.tela}\n  Passo: {erro.passo}\n  O que aconteceu: {erro.mensagem}")
        return 1
    except ErroGuia as erro:
        print(f"PAROU. A guia não passou na conferência: {erro}")
        return 1
    except PlaywrightTimeout as erro:
        print(f"{aviso}\n  Uma tela não respondeu a tempo.\n  Detalhe técnico: {str(erro).splitlines()[0]}")
        return 1
    except Exception as erro:  # sessão caída, Chrome fechado, PDF corrompido: nunca um traceback sem o aviso
        print(f"{aviso}\n  Erro inesperado ({type(erro).__name__}): confira se o Chrome da ferramenta e o SIAFI continuam abertos e se o PDF abre.")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
