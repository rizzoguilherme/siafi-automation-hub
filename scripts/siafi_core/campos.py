import re

from siafi_core.erros import ParouNoSiafi


def forma(valor: str) -> str:
    """Só o formato (dígitos viram 9, letras X), para diagnóstico sem expor CNPJ, valor nem nome."""
    return re.sub(r"\d", "9", re.sub(r"[^\W\d_]", "X", valor))[:40]


def estado_campo(page, seletor: str) -> str:
    try:
        return page.evaluate(
            """s => { const e = document.querySelector(s); if (!e) return 'o campo não existe na tela';
                const r = e.getBoundingClientRect();
                return `visível: ${r.width > 0 && r.height > 0}; habilitado: ${!e.disabled}; somente leitura: ${!!e.readOnly}`; }""",
            seletor)
    except Exception:
        return "sem diagnóstico"


def por_cima(page, seletor: str) -> str:
    """O que está por cima do centro do elemento (para entender cliques que não completam)."""
    try:
        return page.evaluate(
            """s => { const e = document.querySelector(s); if (!e) return 'o elemento não existe';
                const r = e.getBoundingClientRect(); const t = document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2);
                return t ? t.tagName.toLowerCase() + '.' + String(t.className).slice(0, 50) : 'nada'; }""", seletor)
    except Exception:
        return "sem diagnóstico"


def clicar(page, seletor: str, passo: str, tela: str, timeout_ms: int = 10000) -> None:
    """Clica com espera curta. Se não completar, para dizendo o passo, o estado do elemento e o que está por cima."""
    try:
        page.click(seletor, timeout=timeout_ms)
    except Exception as erro:
        raise ParouNoSiafi(tela, passo, f"Não consegui clicar ({estado_campo(page, seletor)}; "
                                        f"por cima do centro: {por_cima(page, seletor)})") from erro


def visivel(page, seletor: str) -> bool:
    campo = page.locator(seletor)
    return campo.count() > 0 and campo.first.is_visible()


def preencher(page, seletor: str, valor: str, passo: str, tela: str, so_digitos: bool = False) -> None:
    """Preenche e relê o campo. Se a máscara do SIAFI estragou o texto (valores, subelemento, códigos), limpa e digita
    tecla a tecla uma vez; se ainda assim não ficar igual, para (nunca segue com valor errado)."""
    esperado_cmp = re.sub(r"\D", "", valor) if so_digitos else valor

    def lido_cmp() -> tuple[str, str]:
        lido = page.locator(seletor).input_value()
        return (re.sub(r"\D", "", lido) if so_digitos else lido), lido

    try:
        page.fill(seletor, valor, timeout=8000)
        comparavel, lido = lido_cmp()
        if comparavel != esperado_cmp:  # máscara que só aceita teclas: limpa e digita (só os dígitos, se for número)
            page.fill(seletor, "", timeout=8000)
            page.locator(seletor).press_sequentially(esperado_cmp if so_digitos else valor, timeout=8000)
            comparavel, lido = lido_cmp()
    except Exception as erro:
        raise ParouNoSiafi(tela, passo, f"Não consegui preencher o campo ({estado_campo(page, seletor)})") from erro
    if comparavel != esperado_cmp:
        raise ParouNoSiafi(tela, passo,
                           f"Um campo não ficou com o valor esperado depois de preencher (formato esperado: {forma(valor)}; "
                           f"ficou: {forma(lido)})")


def escolher(page, seletor: str, valor: str, passo: str, tela: str) -> None:
    """Escolhe a opção `valor` do select. Espera até 5 s as opções carregarem; se não vier, lista as opções que existem."""
    leitura = "els => els.map(e => [e.value, e.textContent.trim()])"
    opcoes = []
    for _ in range(10):
        opcoes = page.locator(seletor).first.locator("option").evaluate_all(leitura)
        if any(v == valor for v, _t in opcoes):
            break
        page.wait_for_timeout(500)
    else:
        existentes = ", ".join(f"{v or '(vazio)'}={t}" for v, t in opcoes) or "nenhuma opção"
        raise ParouNoSiafi(tela, passo, f"A opção '{valor}' não existe na lista (opções: {existentes}; "
                                        f"{estado_campo(page, seletor)})")
    try:
        page.select_option(seletor, value=valor, timeout=8000)
    except Exception as erro:
        raise ParouNoSiafi(tela, passo, f"Não consegui escolher a opção ({estado_campo(page, seletor)})") from erro
