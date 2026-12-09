"""Principal Sem Orçamento do incdh (situações de recolhimento de DARF).

Cliques desta tela: Limpar Tela (+ Confirmar do modal), Incluir Outra Situação e o Confirmar de cada situação.
Nunca Descartar (lista_PSO_painel_cancelar)."""
import re

from siafi_core import campos
from siafi_core.dinheiro import para_centavos
from siafi_core.erros import ParouNoSiafi
from siafi_core.espera import esperar, executar_e_esperar_ajax, parar_se_mensagem

TELA = "Principal Sem Orçamento"
SITUACAO_DARF = "PSO060"
NOME_SITUACAO_DARF = "PAGAMENTO DARF NUMERADO - DCTFWEB"
FONTE_RECURSO = "1491980007"
CATEGORIA_GASTO = "P"


def _reais(centavos: int) -> str:
    return f"{centavos // 100},{centavos % 100:02d}"


def _centavos(texto: str, passo: str) -> int:
    try:
        return para_centavos(texto.strip())
    except ValueError:
        raise ParouNoSiafi(TELA, passo, f"Valor em formato inesperado na tela (formato: {campos.forma(texto)})") from None


def _texto(page, seletor: str, passo: str, o_que: str) -> str:
    campo = page.locator(seletor)
    if not campo.count():
        raise ParouNoSiafi(TELA, passo, f"Não achei {o_que} na tela")
    return campo.first.inner_text().strip()


def _clicar_e_esperar(page, sel: dict, chave: str, passo: str) -> None:
    executar_e_esperar_ajax(page, lambda: campos.clicar(page, sel[chave], passo, TELA))
    parar_se_mensagem(page, sel, TELA, passo)


def abrir_aba_pso(page, sel: dict, timeout_ms: int = 60000) -> None:
    passo = "abrir a aba Principal Sem Orçamento"
    botao = page.locator(sel["pso_aba"])
    if not botao.count():
        raise ParouNoSiafi(TELA, passo, "Não achei a aba Principal Sem Orçamento")
    if not botao.first.is_disabled():  # desabilitada = já é a aba aberta
        _clicar_e_esperar(page, sel, "pso_aba", passo)
    esperar(page, sel, sel["pso_nome_situacao"], TELA, passo, timeout_ms, estado="visible")


def contar_situacoes(page, sel: dict) -> int:
    return page.locator(sel["pso_abas_situacoes"]).count()


def limpar_tela(page, sel: dict, timeout_ms: int = 30000) -> None:
    """Limpar Tela e Confirmar do modal: só altera o rascunho da DH."""
    passo = "limpar a tela do Principal Sem Orçamento"
    _clicar_e_esperar(page, sel, "pso_limpar_tela", passo)
    esperar(page, sel, sel["pso_limpar_tela_confirmar"], TELA, passo, timeout_ms, estado="visible")
    _clicar_e_esperar(page, sel, "pso_limpar_tela_confirmar", passo)


def informar_situacao(page, sel: dict, timeout_ms: int = 30000) -> None:
    """Situação PSO060 (depois do Limpar Tela) e confere o nome lido."""
    passo = "informar a situação"
    if campos.visivel(page, sel["pso_situacao_input"]):
        campos.preencher(page, sel["pso_situacao_input"], SITUACAO_DARF, passo, TELA)
        _clicar_e_esperar(page, sel, "pso_situacao_confirmar", passo)
    esperar(page, sel, sel["pso_nome_situacao"], TELA, passo, timeout_ms, estado="visible")
    situacao = _texto(page, sel["pso_codigo_situacao"], passo, "a Situação")
    nome = _texto(page, sel["pso_nome_situacao"], passo, "o Nome da Situação")
    if situacao != SITUACAO_DARF or nome != NOME_SITUACAO_DARF:
        raise ParouNoSiafi(TELA, passo, f"A situação da tela ({situacao}, {nome}) não é {SITUACAO_DARF} ({NOME_SITUACAO_DARF})")


def incluir_item(page, sel: dict, indice: int, codigo: str, valor_centavos: int, timeout_ms: int = 30000) -> None:
    """Um item da situação (um código de DARF): Fonte de Recurso, Categoria de Gasto, Código, Valor e Confirmar.
    A partir do segundo item, clica em Incluir para abrir o formulário do item."""
    passo = f"preencher o item {indice + 1}"
    fonte = sel["pso_item_fonte_recurso"].format(n=indice)
    if not campos.visivel(page, fonte):
        _clicar_e_esperar(page, sel, "pso_item_incluir", f"incluir o item {indice + 1}")
        esperar(page, sel, fonte, TELA, f"incluir o item {indice + 1}", timeout_ms, estado="visible")
    campos.preencher(page, fonte, FONTE_RECURSO, "preencher a Fonte de Recurso", TELA)
    campos.escolher(page, sel["pso_item_categoria_gasto"].format(n=indice), CATEGORIA_GASTO, "escolher a Categoria de Gasto", TELA)
    campos.preencher(page, sel["pso_item_codigo_darf"].format(n=indice), codigo, "preencher o Código de Recolhimento DARF", TELA, so_digitos=True)
    campos.preencher(page, sel["pso_item_valor"].format(n=indice), _reais(valor_centavos), "preencher o valor do item", TELA, so_digitos=True)
    _clicar_e_esperar(page, sel, "pso_confirmar", f"confirmar o item {indice + 1}")


_TEXTOS_DA_AREA = """raiz => [raiz, ...raiz.querySelectorAll('*:not(script):not(style)')].map(e =>
    (e.innerText || '') + ' ' + [...e.querySelectorAll('input,select')].map(i => i.value).join(' ')).filter(t => t.length < 3000)"""


def _textos_da_area(page, sel: dict) -> list[str]:
    area = page.locator(sel["pso_area"])
    return area.first.evaluate(_TEXTOS_DA_AREA) if area.count() else []


def item_confere(page, sel: dict, indice: int, codigo: str, valor_centavos: int) -> bool:
    """Depois do Confirmar a linha vira texto (ids de leitura ainda não mapeados): confere se algum trecho da área do
    Principal Sem Orçamento mostra, juntos, o código e o valor do item. `indice` só entra na mensagem de quem chama."""
    for texto in _textos_da_area(page, sel):
        if not re.search(rf"(?<![\d.,]){re.escape(codigo)}(?![\d.,])", texto):
            continue
        if valor_centavos in {int(re.sub(r"\D", "", v)) for v in re.findall(r"(?<![\d.,])\d[\d.]*,\d{2}(?![\d.,])", texto)}:
            return True
    return False


def forma_da_area(page, sel: dict) -> str:
    """Só a forma do texto visível da área (dígitos viram 9), para diagnóstico sem expor valores nem códigos."""
    area = page.locator(sel["pso_area"])
    if not area.count():
        return "área do Principal Sem Orçamento não encontrada"
    texto = area.first.evaluate("e => (e.innerText || '') + ' || ' + [...e.querySelectorAll('input,select')].map(i => (i.id.split(':').pop()) + '=' + i.value).join(' ')")
    return re.sub(r"\d", "9", re.sub(r"\s+", " ", texto))[:900]


def ler_total(page, sel: dict) -> int:
    return _centavos(_texto(page, sel["pso_total"], "ler o total", "o total do Principal Sem Orçamento"), "ler o total")
