import re
from dataclasses import dataclass

from playwright.sync_api import TimeoutError as PlaywrightTimeout

from siafi_core.calendario import Periodo
from siafi_core.dinheiro import para_centavos
from siafi_core.erros import ParouNoSiafi
from siafi_core.espera import esperar, executar_e_esperar_ajax

TELA = "GERCOMP"
_PADRAO_NP = re.compile(r"(\d{4})NP0*(\d+)")


@dataclass(frozen=True)
class LinhaGercomp:
    """Uma NP na lista de resultados do GERCOMP. Neutra: não conhece nenhuma automação."""
    np: int
    ano: int
    cnpj: str
    valor_centavos: int
    pagina: int = 1  # página do resultado em que a NP aparece
    indice: int = 0  # posição da NP dentro dessa página


def _data(d) -> str:
    return d.strftime("%d/%m/%Y")


def ir_para_gercomp(page, sel: dict, timeout_ms: int = 30000) -> None:
    page.fill(sel["menu_comando"], "gercomp")
    page.click(sel["menu_botao_ir"])
    try:
        # Visível, não só presente: uma tela GERCOMP antiga pode estar escondida na página enquanto outra tela aparece.
        esperar(page, sel, sel["botao_pesquisar"], TELA, "abrir a tela GERCOMP", timeout_ms, estado="visible")
    except ParouNoSiafi as erro:
        if erro.mensagem != "O SIAFI não respondeu a tempo":
            raise
        raise ParouNoSiafi(TELA, "abrir a tela GERCOMP",
                           "A tela do GERCOMP não apareceu. Se o SIAFI estiver parado dentro de um Documento Hábil, "
                           "clique em Retornar (ou volte à tela inicial do SIAFI) e rode de novo") from erro


def preencher_filtros(page, sel: dict, *, status: str, tipo_compromisso: str, agrupamento: str,
                      pagamento: Periodo, vencimento: Periodo) -> None:
    esperados = {
        "combo_status": status,
        "combo_tipoCompromisso": tipo_compromisso,
        "combo_agrupamento": agrupamento,
        "data_pagamento_de": _data(pagamento.de),
        "data_pagamento_ate": _data(pagamento.ate),
        "data_vencimento_de": _data(vencimento.de),
        "data_vencimento_ate": _data(vencimento.ate),
    }
    # Status e Agrupar por redesenham a tela (A4J) e apagariam o que já foi preenchido: cada um é seguido da
    # espera do redesenho. Tipo do Compromisso e as datas não disparam AJAX, então vão depois.
    for chave in ("combo_status", "combo_agrupamento"):
        executar_e_esperar_ajax(page, lambda c=chave: page.select_option(sel[c], value=esperados[c]))
    page.select_option(sel["combo_tipoCompromisso"], value=esperados["combo_tipoCompromisso"])
    for chave in ("data_pagamento_de", "data_pagamento_ate", "data_vencimento_de", "data_vencimento_ate"):
        page.fill(sel[chave], esperados[chave])
    # O SIAFI pode redesenhar a tela depois de um combo e apagar um campo: confere tudo antes de pesquisar.
    for chave, valor in esperados.items():
        if page.locator(sel[chave]).input_value() != valor:
            raise ParouNoSiafi(TELA, "preencher os filtros", f"O filtro '{chave}' não ficou com o valor esperado")


def pesquisar(page, sel: dict, timeout_ms: int = 60000) -> None:
    # Marca a tabela que já estiver na tela, para esperar a NOVA e não ler resultado de outra pesquisa.
    page.evaluate("s => document.querySelectorAll(s).forEach(e => e.setAttribute('data-antigo', '1'))",
                  sel["tabela_resultado"])
    page.click(sel["botao_pesquisar"])
    esperar(page, sel, f"{sel['tabela_resultado']}:not([data-antigo])", TELA, "pesquisar", timeout_ms)


def total_de_paginas(page, sel: dict) -> int:
    return _numeros_do_paginador(page, sel)[1]


def _numeros_do_paginador(page, sel: dict) -> tuple[int, int]:
    """(página atual, total de páginas). Sem paginador, é 1 de 1."""
    paginador = page.locator(sel["paginacao"])
    if not paginador.count():
        return 1, 1
    achado = re.search(r"página\s+(\d+)\s+de\s+(\d+)", paginador.first.inner_text())
    if not achado:
        raise ParouNoSiafi(TELA, "ler resultados", "O paginador do resultado está em formato inesperado")
    return int(achado.group(1)), int(achado.group(2))


def pagina_atual(page, sel: dict) -> int:
    return _numeros_do_paginador(page, sel)[0]


def _esperar_pagina(page, sel: dict, numero: int, timeout_ms: int) -> None:
    try:
        page.wait_for_function(
            r"([s, n]) => { const e = document.querySelector(s); return !!e && new RegExp('página\\s+' + n + '\\s').test(e.innerText); }",
            arg=[sel["paginacao"], numero], timeout=timeout_ms)
    except PlaywrightTimeout as erro:
        mensagem = page.locator(sel["mensagem_siafi"])
        texto = mensagem.first.inner_text().strip() if mensagem.count() else f"O SIAFI não foi para a página {numero}"
        raise ParouNoSiafi(TELA, "mudar de página", texto) from erro


def ir_para_pagina(page, sel: dict, numero: int, timeout_ms: int = 60000) -> None:
    """Navega pelo paginador do resultado (só os botões primeira e próxima). Só muda a página que se vê."""
    atual = pagina_atual(page, sel)
    if numero == atual:
        return
    if numero < atual:
        page.click(sel["pagina_primeira"])
        _esperar_pagina(page, sel, 1, timeout_ms)
        atual = 1
    while atual < numero:
        page.click(sel["pagina_proxima"])
        atual += 1
        _esperar_pagina(page, sel, atual, timeout_ms)


def ler_todas_as_paginas(page, sel: dict) -> list[LinhaGercomp]:
    total = total_de_paginas(page, sel)
    ir_para_pagina(page, sel, 1)
    lancamentos = []
    for numero in range(1, total + 1):
        ir_para_pagina(page, sel, numero)
        lancamentos.extend(ler_resultados(page, sel))
    return lancamentos


def ler_resultados(page, sel: dict) -> list[LinhaGercomp]:
    """Lê as NPs da página que está na tela."""
    pagina = pagina_atual(page, sel)
    linhas = page.evaluate(
        """([link, cnpj, valor]) => [...document.querySelectorAll(link)].map(a => {
            const pre = a.id.slice(0, a.id.lastIndexOf(':') + 1);
            const ler = suf => { const e = document.getElementById(pre + suf); return e ? e.textContent.trim() : null; };
            return [a.textContent.trim(), ler(cnpj), ler(valor)];
        })""",
        [sel["link_np"], sel["celula_cnpj"], sel["celula_valor"]],
    )
    if not linhas:
        raise ParouNoSiafi(TELA, "ler resultados", "A pesquisa não trouxe nenhuma linha")
    lancamentos = []
    for indice, (texto_np, cnpj, valor) in enumerate(linhas):
        achado = _PADRAO_NP.search(texto_np or "")
        if not achado or not cnpj or not valor:
            raise ParouNoSiafi(TELA, "ler resultados", "Linha do resultado em formato inesperado")
        try:
            centavos = para_centavos(valor)
        except ValueError as erro:
            raise ParouNoSiafi(TELA, "ler resultados", "Valor em formato inesperado") from erro
        lancamentos.append(LinhaGercomp(int(achado.group(2)), int(achado.group(1)), re.sub(r"\D", "", cnpj), centavos, pagina, indice))
    return lancamentos


def abrir_np(page, indice: int, sel: dict, np: int, ano: int, pagina: int = 1, timeout_ms: int = 60000) -> None:
    """Abre o Documento Hábil da NP que está na posição `indice` da `pagina` do resultado."""
    ir_para_pagina(page, sel, pagina, timeout_ms)  # depois do Retornar a lista pode voltar para a página 1
    links = page.locator(sel["link_np"])
    if links.count() <= indice:
        raise ParouNoSiafi(TELA, "abrir a NP", f"Não achei o link da NP número {indice + 1} na lista")
    achado = _PADRAO_NP.search(links.nth(indice).inner_text())
    if not achado or (int(achado.group(2)), int(achado.group(1))) != (np, ano):
        raise ParouNoSiafi(TELA, "abrir a NP",
                           f"A lista mudou: na posição {indice + 1} não está a NP {np} que eu esperava")
    links.nth(indice).click()
    esperar(page, sel, sel["botao_retornar"], "Documento Hábil", "abrir a NP", timeout_ms)
