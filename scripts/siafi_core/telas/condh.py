"""CONDH: busca das NPs realizadas de um credor. Só leitura (os filtros digitados são os da pesquisa)."""
import re
from dataclasses import dataclass

from siafi_core import campos
from siafi_core.dinheiro import para_centavos
from siafi_core.erros import ParouNoSiafi
from siafi_core.espera import esperar, executar_e_esperar_ajax

TELA = "CONDH"
MAXIMO_DE_PAGINAS = 30
_PADRAO_NP = re.compile(r"(\d{4})NP0*(\d+)")
_PADRAO_PAGINA = re.compile(r"p[áa]gina\s*(\d+)\s*de\s*(\d+)", re.I)
_SEM_REGISTROS = "AT0053"


@dataclass(frozen=True)
class NpCondh:
    numero: int
    ano: int
    valor_centavos: int
    pagina: int = 1  # página da lista em que a NP aparece
    indice: int = 0  # posição da NP dentro dessa página


def _paginacao(page, sel: dict) -> tuple[int, int]:
    paginador = page.locator(sel["condh_paginador"])
    if not paginador.count():
        return 1, 1
    achou = _PADRAO_PAGINA.search(paginador.first.inner_text())
    if not achou:
        raise ParouNoSiafi(TELA, "ler o paginador", 'Não consegui ler o paginador do CONDH ("página N de M")')
    return int(achou.group(1)), int(achou.group(2))


def _ir_para_pagina(page, sel: dict, pagina: int, total: int) -> None:
    passo = f"ir para a página {pagina} da lista"
    if pagina < 1 or pagina > total:
        raise ParouNoSiafi(TELA, passo, f"A página {pagina} não existe na lista do CONDH (são {total})")
    if _paginacao(page, sel)[0] == pagina:
        return
    campos.preencher(page, sel["condh_pagina_input"], str(pagina), passo, TELA)
    executar_e_esperar_ajax(page, lambda: campos.clicar(page, sel["condh_pagina_botao"], passo, TELA))
    for _ in range(32):  # até 8 s
        if _paginacao(page, sel)[0] == pagina:
            return
        page.wait_for_timeout(250)
    raise ParouNoSiafi(TELA, passo, f"Pedi a página {pagina} do CONDH e o paginador mostra a {_paginacao(page, sel)[0]}")


def _ler_pagina(page, sel: dict, pagina: int) -> list[NpCondh]:
    linhas = page.locator(sel["condh_linhas"])
    lidas = []
    for i in range(linhas.count()):
        linha = linhas.nth(i)
        documento = linha.locator(sel["condh_col_documento_habil"]).inner_text().strip()
        estado = linha.locator(sel["condh_col_estado"]).inner_text().strip()
        valor = linha.locator(sel["condh_col_valor_liquido"]).inner_text().strip()
        achou = _PADRAO_NP.fullmatch(documento)
        if not achou:
            raise ParouNoSiafi(TELA, "ler a lista", f"Linha {i + 1} da página {pagina} sem NP no formato esperado "
                                                    f"(formato lido: {campos.forma(documento)})")
        if estado != "Realizado":
            continue
        try:
            centavos = para_centavos(valor)
        except ValueError:
            raise ParouNoSiafi(TELA, "ler a lista", f"Valor da linha {i + 1} da página {pagina} em formato inesperado "
                                                    f"({campos.forma(valor)})") from None
        lidas.append(NpCondh(int(achou.group(2)), int(achou.group(1)), centavos, pagina, i))
    return lidas


def buscar_nps_do_credor(page, sel: dict, credor: str, ano: int, timeout_ms: int = 60000) -> list[NpCondh]:
    """NPs realizadas do credor no ano, do maior número para o menor, lendo todas as páginas.

    Digita `condh`, filtra (Credor/Devedor, Tipo NP, ano, Realizado) e pesquisa. Para, com o texto do SIAFI, se ele
    responder com mensagem; para também se a lista vier vazia. Termina de volta na página 1."""
    passo = "abrir o CONDH"
    campos.preencher(page, sel["menu_comando"], "condh", passo, TELA)
    campos.clicar(page, sel["menu_botao_ir"], passo, TELA)
    esperar(page, sel, sel["condh_filtro_por_filtros"], TELA, passo, timeout_ms, estado="visible")

    passo = "preencher os filtros"
    executar_e_esperar_ajax(page, lambda: campos.clicar(page, sel["condh_filtro_por_filtros"], passo, TELA))
    # Realizado primeiro: se redesenhar o formulário, o que foi digitado antes se perderia.
    caixa = page.locator(sel["condh_filtro_realizado"])
    if not caixa.is_checked():
        executar_e_esperar_ajax(page, lambda: campos.clicar(page, sel["condh_filtro_realizado"], passo, TELA))
        if not caixa.is_checked():
            raise ParouNoSiafi(TELA, passo, "A caixa Realizado do CONDH não ficou marcada")
    campos.preencher(page, sel["condh_filtro_credor"], credor, "preencher o credor", TELA, so_digitos=True)
    campos.preencher(page, sel["condh_filtro_tipo_dh"], "NP", "preencher o tipo de documento", TELA)
    campos.preencher(page, sel["condh_filtro_ano_dh"], str(ano), "preencher o ano", TELA, so_digitos=True)

    passo = "pesquisar"
    campos.clicar(page, sel["condh_filtro_pesquisar"], passo, TELA)
    try:
        esperar(page, sel, sel["condh_linhas"], TELA, passo, timeout_ms)
    except ParouNoSiafi as erro:
        if _SEM_REGISTROS in erro.mensagem:
            raise ParouNoSiafi(TELA, passo, f"O CONDH não achou NP realizada do credor no ano {ano}: {erro.mensagem}") from erro
        raise

    _atual, total = _paginacao(page, sel)
    if total > MAXIMO_DE_PAGINAS:
        raise ParouNoSiafi(TELA, "ler a lista", f"A lista do CONDH tem {total} páginas (limite: {MAXIMO_DE_PAGINAS})")
    nps: list[NpCondh] = []
    for pagina in range(1, total + 1):
        _ir_para_pagina(page, sel, pagina, total)
        nps += _ler_pagina(page, sel, pagina)
    _ir_para_pagina(page, sel, 1, total)
    nps = [np for np in nps if np.ano == ano]
    if not nps:
        raise ParouNoSiafi(TELA, "ler a lista", f"A lista do CONDH não trouxe nenhuma NP realizada do ano {ano}")
    return sorted(nps, key=lambda np: np.numero, reverse=True)
