from playwright.sync_api import TimeoutError as PlaywrightTimeout

from siafi_core.erros import ParouNoSiafi


def esperar(page, sel: dict, esperado: str, tela: str, passo: str, timeout_ms: int, estado: str = "attached") -> None:
    """Espera o elemento esperado; para se aparecer mensagem do SIAFI ou se nada acontecer.

    `estado="visible"` quando o elemento pode já existir escondido (tela anterior ainda no código da página)."""
    try:
        page.wait_for_selector(f"{esperado}, {sel['mensagem_siafi']}", timeout=timeout_ms, state=estado)
    except PlaywrightTimeout as erro:
        raise ParouNoSiafi(tela, passo, "O SIAFI não respondeu a tempo") from erro
    mensagem = page.locator(sel["mensagem_siafi"])
    if mensagem.count():
        raise ParouNoSiafi(tela, passo, mensagem.first.inner_text().strip())


def executar_e_esperar_ajax(page, acao, quieto_ms: int = 600, limite_ms: int = 20000) -> None:
    """Executa a ação (ex.: escolher um combo) e espera o SIAFI terminar de redesenhar a tela.

    O A4J redesenha a tela depois do clique. Se o próximo campo for preenchido antes disso, a resposta tardia o
    apaga. Acompanha as requisições da página e só devolve quando não há nenhuma aberta e passou um tempo quieto.
    Passado o limite, devolve do mesmo jeito: quem chama confere os valores antes de seguir.
    """
    import time

    estado = {"abertas": 0, "ultimo": time.monotonic()}

    def ao_iniciar(_):
        estado["abertas"] += 1
        estado["ultimo"] = time.monotonic()

    def ao_terminar(_):
        estado["abertas"] = max(0, estado["abertas"] - 1)
        estado["ultimo"] = time.monotonic()

    page.on("request", ao_iniciar)
    page.on("requestfinished", ao_terminar)
    page.on("requestfailed", ao_terminar)
    try:
        acao()
        estado["ultimo"] = time.monotonic()
        fim = time.monotonic() + limite_ms / 1000
        while time.monotonic() < fim:
            if estado["abertas"] == 0 and (time.monotonic() - estado["ultimo"]) * 1000 >= quieto_ms:
                return
            page.wait_for_timeout(50)
    finally:
        page.remove_listener("request", ao_iniciar)
        page.remove_listener("requestfinished", ao_terminar)
        page.remove_listener("requestfailed", ao_terminar)


def parar_se_mensagem(page, sel: dict, tela: str, passo: str) -> None:
    """Para, com o texto, se o SIAFI está mostrando mensagem de erro ou aviso (AT0048, ER0287, outras)."""
    mensagem = page.locator(sel["mensagem_siafi"])
    if mensagem.count():
        raise ParouNoSiafi(tela, passo, mensagem.first.inner_text().strip()[:300])
