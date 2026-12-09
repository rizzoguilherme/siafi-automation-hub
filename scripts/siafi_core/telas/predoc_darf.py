"""Pré-Doc de DARF numerada (incdh). Entrada Manual do código de barras (8 campos).

Nunca clica em Trocar tipo de DARF, Excluir Pré-Doc, Retornar, Verificar Consistência nem Registrar."""
import re
from dataclasses import dataclass
from datetime import date

from siafi_core import campos
from siafi_core.erros import ParouNoSiafi
from siafi_core.espera import esperar, executar_e_esperar_ajax, parar_se_mensagem

TELA = "Pré-Doc de DARF"
RECURSO = "VINCULACAO_PAGAMENTO"  # rótulo "3" na lista
LIMITE_OBSERVACAO = 234  # textAreaMaxLength da Observação do Pré-Doc (a dos Dados Básicos aceita 468)
TIPO_DARF = "DARF Numerado"
CAMPOS_BARRAS = 8


@dataclass(frozen=True)
class PredocLido:
    observacao: str
    periodo: date
    recurso: str
    processo: str
    barras: list[str]


def abrir_predoc(page, sel: dict, timeout_ms: int = 60000) -> None:
    passo = "abrir o Pré-Doc"
    executar_e_esperar_ajax(page, lambda: campos.clicar(page, sel["darf_predoc_botao_abrir"], passo, TELA))
    esperar(page, sel, sel["darf_predoc_observacao"], TELA, passo, timeout_ms, estado="visible")
    tipo = page.locator(sel["darf_predoc_tipo_darf"])
    lido = tipo.first.inner_text().strip() if tipo.count() else "(não achei)"
    if lido != TIPO_DARF:
        raise ParouNoSiafi(TELA, passo, f"O tipo de DARF do Pré-Doc é '{lido}'; esperado '{TIPO_DARF}'. A ferramenta não troca o tipo")


def _data(d: date) -> str:
    return d.strftime("%d/%m/%Y")


def preencher_predoc(page, sel: dict, observacao: str, periodo: date, doc_n: str, barras: list[str]) -> None:
    """Recurso 3, Processo = DOC N, Período de Apuração, Observação e os 8 campos de código de barras; Confirmar."""
    if len(barras) != CAMPOS_BARRAS:
        raise ParouNoSiafi(TELA, "preencher o código de barras", f"Esperados {CAMPOS_BARRAS} campos de código de barras; recebi {len(barras)}")
    if len(observacao) > LIMITE_OBSERVACAO:
        raise ParouNoSiafi(TELA, "preencher a Observação", f"A Observação tem {len(observacao)} caracteres e a do Pré-Doc aceita {LIMITE_OBSERVACAO}")
    if not page.locator(sel["darf_predoc_entrada_manual"]).is_checked():
        raise ParouNoSiafi(TELA, "conferir a Entrada Manual", "A Entrada Manual do código de barras não está marcada")

    campos.escolher(page, sel["darf_predoc_recurso"], RECURSO, "escolher o Recurso", TELA)
    campos.preencher(page, sel["darf_predoc_processo"], doc_n, "preencher o Processo", TELA)
    campos.preencher(page, sel["darf_predoc_periodo"], _data(periodo), "preencher o Período de Apuração", TELA, so_digitos=True)
    campos.preencher(page, sel["darf_predoc_observacao"], observacao, "preencher a Observação", TELA)
    for n, valor in enumerate(barras, start=1):
        campos.preencher(page, sel["darf_predoc_barras"].format(n=n), valor, f"preencher o campo {n} do código de barras", TELA, so_digitos=True)

    passo = "confirmar o Pré-Doc"
    executar_e_esperar_ajax(page, lambda: campos.clicar(page, sel["darf_predoc_confirmar"], passo, TELA))
    parar_se_mensagem(page, sel, TELA, passo)


def ler_predoc(page, sel: dict) -> PredocLido:
    passo = "ler o Pré-Doc"
    data = page.locator(sel["darf_predoc_periodo"]).input_value().strip()
    achou = re.fullmatch(r"(\d{2})/(\d{2})/(\d{4})", data)
    if not achou:
        raise ParouNoSiafi(TELA, passo, f"Período de Apuração em formato inesperado (formato: {campos.forma(data)})")
    recurso = page.locator(sel["darf_predoc_recurso"]).evaluate("e => e.options[e.selectedIndex] ? e.options[e.selectedIndex].value : ''")
    return PredocLido(
        observacao=page.locator(sel["darf_predoc_observacao"]).input_value(),
        periodo=date(int(achou.group(3)), int(achou.group(2)), int(achou.group(1))),
        recurso=recurso,
        processo=page.locator(sel["darf_predoc_processo"]).input_value().strip(),
        barras=[page.locator(sel["darf_predoc_barras"].format(n=n)).input_value().strip() for n in range(1, CAMPOS_BARRAS + 1)])
