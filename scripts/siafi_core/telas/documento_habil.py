import re
from dataclasses import dataclass

from siafi_core.dinheiro import para_centavos
from siafi_core.erros import ParouNoSiafi
from siafi_core.espera import esperar, executar_e_esperar_ajax

TELA = "Documento Hábil"


@dataclass(frozen=True)
class Deducao:
    codigo: str | None  # None em DAR (imposto municipal): não há código de recolhimento
    recolhedor_cnpj: str
    valor_centavos: int
    natureza: str | None = None  # Natureza de Rendimento (1XXXX); None em DAR e em dedução sem esse campo
    indice: int = 0  # posição da dedução na aba (casa com o botão do Pré-Doc dela)
    natureza_original: str | None = None  # valor como veio do SIAFI, só quando foi preciso normalizar


@dataclass(frozen=True)
class PredocLinha:
    recolhedor_cnpj: str
    base_centavos: int
    total_centavos: int


@dataclass(frozen=True)
class Predoc:
    observacao: str
    linhas: list[PredocLinha]


def abrir_aba_deducao(page, sel: dict, timeout_ms: int = 60000) -> None:
    """Abre a aba Dedução da NP (troca de aba da consulta; não grava nada).

    Só clica no botão que tem exatamente o texto "Dedução" e que ainda não está selecionado.
    """
    botao = page.locator(sel["aba_deducao"])
    if not botao.count():
        raise ParouNoSiafi(TELA, "abrir a aba Dedução", "Esta NP não tem a aba Dedução")
    if botao.first.get_attribute("value") != "Dedução":
        raise ParouNoSiafi(TELA, "abrir a aba Dedução", "O botão da aba Dedução não tem o texto esperado")
    if botao.first.is_disabled():
        return  # já é a aba aberta
    executar_e_esperar_ajax(page, lambda: botao.first.click())
    esperar(page, sel, sel["deducao_carregada"], TELA, "abrir a aba Dedução", timeout_ms)


def voltar(page, sel: dict, timeout_ms: int = 60000) -> None:
    page.click(sel["botao_retornar"])
    esperar(page, sel, sel["tabela_resultado"], "GERCOMP", "voltar para a lista", timeout_ms)


def ler_deducoes(page, sel: dict) -> list[Deducao]:
    prefixo = sel["deducao_prefixo"]
    textos = dict(page.evaluate(
        "p => [...document.querySelectorAll(`[id^=\"${p}\"]`)].map(e => [e.id, e.textContent.trim()])", prefixo))
    indices = sorted(
        int(m.group(1)) for i in textos
        if (m := re.fullmatch(re.escape(prefixo) + r"(\d+):" + re.escape(sel["deducao_codigo"]), i))
    )
    if not indices:
        raise ParouNoSiafi(TELA, "ler a aba Dedução", "Não encontrei dados na aba Dedução desta NP")
    deducoes = []
    for n in indices:
        rotulo = textos.get(f"{prefixo}{n}:{sel['deducao_rotulo_codigo']}")
        if rotulo == sel["rotulo_codigo_darf"]:
            codigo = textos[f"{prefixo}{n}:{sel['deducao_codigo']}"]
        elif rotulo == sel["rotulo_codigo_municipio"]:
            codigo = None  # DAR: o campo é o código do município, não um código de recolhimento
        else:
            raise ParouNoSiafi(TELA, "ler a aba Dedução", f"Campo de código inesperado: {rotulo!r}")
        natureza, original = _ler_natureza(textos, sel, prefixo, n)
        m = 0
        achou = False
        while (id_cnpj := f"{prefixo}{n}:{sel['deducao_tabela']}:{m}:{sel['deducao_recolhedor']}") in textos:
            id_valor = f"{prefixo}{n}:{sel['deducao_tabela']}:{m}:{sel['deducao_valor']}"
            try:
                valor = para_centavos(textos[id_valor])
            except (KeyError, ValueError) as erro:
                raise ParouNoSiafi(TELA, "ler a aba Dedução", "Valor de recolhimento em formato inesperado") from erro
            deducoes.append(Deducao(codigo, re.sub(r"\D", "", textos[id_cnpj]), valor, natureza, n, original))
            achou = True
            m += 1
        if not achou:
            if codigo is not None:
                raise ParouNoSiafi(TELA, "ler a aba Dedução", "Dedução sem recolhedor")
            deducoes.append(Deducao(None, "", 0, natureza, n, original))  # DAR sem tabela de recolhedores: não precisamos dela
    return deducoes


def _normalizar_natureza(valor: str) -> str | None:
    """'17002' fica como está. '170002' (um zero a mais, erro conhecido do SIAFI) vira '17002', mas só se tirar
    qualquer um dos zeros der o mesmo código; se der códigos diferentes é ambíguo e não adivinha (None)."""
    if re.fullmatch(r"1\d{4}", valor):
        return valor
    if re.fullmatch(r"1\d{5}", valor):
        candidatos = {valor[:i] + valor[i + 1:] for i, c in enumerate(valor) if c == "0" and i > 0}
        if len(candidatos) == 1:
            return candidatos.pop()
    return None


def _ler_natureza(textos: dict, sel: dict, prefixo: str, n: int) -> tuple[str | None, str | None]:
    """(natureza normalizada, valor original se foi corrigido). Sem o campo: (None, None)."""
    rotulo = textos.get(f"{prefixo}{n}:{sel['deducao_rotulo_natureza']}")
    if rotulo is None:
        return None, None
    if rotulo in sel["rotulos_codigo_receita"]:
        return None, None  # DAR (imposto municipal): sem Natureza de Rendimento, não vai para o Reinf
    if rotulo != sel["rotulo_natureza"]:
        raise ParouNoSiafi(TELA, "ler a aba Dedução", f"Campo de natureza inesperado: {rotulo!r}")
    lido = textos.get(f"{prefixo}{n}:{sel['deducao_natureza']}", "")
    natureza = _normalizar_natureza(lido)
    if natureza is None:
        # O código da natureza é público (tabela da Receita), não é dado pessoal: pode ir na mensagem.
        raise ParouNoSiafi(TELA, "ler a aba Dedução",
                           f"A Natureza de Rendimento da dedução {n + 1} está em formato inesperado: {lido!r}")
    return natureza, (lido if natureza != lido else None)


def ler_data_emissao(page, sel: dict) -> str:
    """Data de emissão contábil (Dados Básicos), como dd/mm/aaaa. Lê o texto mesmo com a aba escondida."""
    campo = page.locator(sel["data_emissao"])
    texto = campo.first.text_content().strip() if campo.count() else ""
    if not re.fullmatch(r"\d{2}/\d{2}/\d{4}", texto):
        raise ParouNoSiafi(TELA, "ler os Dados Básicos", "Não achei a data de emissão contábil")
    return texto


def abrir_predoc(page, sel: dict, indice: int, timeout_ms: int = 60000) -> None:
    """Abre o Pré-Doc da dedução `indice` (modal só de leitura; não grava nada)."""
    botao = page.locator(f'[id="{sel["deducao_prefixo"]}{indice}:{sel["predoc_botao_sufixo"]}"]')
    if not botao.count():
        raise ParouNoSiafi(TELA, "abrir o Pré-Doc", f"Não achei o botão do Pré-Doc da dedução {indice + 1}")
    executar_e_esperar_ajax(page, lambda: botao.first.click())
    esperar(page, sel, f"{sel['predoc_tabela']}", TELA, "abrir o Pré-Doc", timeout_ms)


def ler_predoc(page, sel: dict) -> Predoc:
    """Lê o Pré-Doc que está aberto: Observação e, por linha, recolhedor, Base de Cálculo e Total Recolhido."""
    celulas = page.evaluate(
        "s => [...document.querySelectorAll(s)].map(tr => [...tr.children].map(td => td.textContent.trim()))",
        sel["predoc_linhas"])
    if not celulas:
        raise ParouNoSiafi(TELA, "ler o Pré-Doc", "O Pré-Doc não tem nenhuma linha")
    linhas = []
    for cols in celulas:
        if len(cols) != 7:  # nº, recolhedor, base, receita, multa, juros, total
            raise ParouNoSiafi(TELA, "ler o Pré-Doc", "A tabela do Pré-Doc está em formato inesperado")
        try:
            linhas.append(PredocLinha(re.sub(r"\D", "", cols[1]), para_centavos(cols[2]), para_centavos(cols[6])))
        except ValueError as erro:
            raise ParouNoSiafi(TELA, "ler o Pré-Doc", "Valor do Pré-Doc em formato inesperado") from erro
    obs = page.locator(sel["predoc_observacao"])
    texto = obs.first.input_value().strip() if obs.count() else ""
    if not texto:
        raise ParouNoSiafi(TELA, "ler o Pré-Doc", "O Pré-Doc está sem Observação")
    return Predoc(texto, linhas)


def fechar_predoc(page, sel: dict, timeout_ms: int = 30000) -> None:
    """Fecha o Pré-Doc pelo Retornar, sem confirmar nada, e espera a tabela sumir."""
    page.click(sel["predoc_retornar"])
    try:
        page.wait_for_selector(sel["predoc_tabela"], state="hidden", timeout=timeout_ms)
    except Exception as erro:
        raise ParouNoSiafi(TELA, "fechar o Pré-Doc", "O Pré-Doc não fechou") from erro
