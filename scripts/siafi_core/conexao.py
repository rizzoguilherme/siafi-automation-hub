import urllib.request
from pathlib import Path

from siafi_core.erros import ParouNoSiafi

PORTA_PADRAO = 9222
TELA = "Conexão"
_TRECHO_SIAFI = "siafi.tesouro.gov.br"


def comando_chrome(chrome: Path, porta: int, perfil: Path) -> list[str]:
    """Mesmos flags do ChromeLauncher.java do app Java. Usado só para documentar/abrir pelo atalho."""
    return [
        str(chrome),
        f"--remote-debugging-port={porta}",
        "--remote-debugging-address=127.0.0.1",
        f"--user-data-dir={perfil}",
        "--no-first-run",
        "--no-default-browser-check",
    ]


def porta_responde(porta: int, timeout: float = 1.0) -> bool:
    try:
        with urllib.request.urlopen(f"http://127.0.0.1:{porta}/json/version", timeout=timeout) as resposta:
            return resposta.status == 200
    except OSError:
        return False


def conectar_chrome(playwright, porta: int = PORTA_PADRAO):
    """Conecta ao Chrome da ferramenta (sem escolher aba). Nunca abre o Chrome nem faz login."""
    if not porta_responde(porta):
        raise ParouNoSiafi(
            TELA, "conectar ao Chrome",
            "Não achei o Chrome da ferramenta. Abra o Chrome pelo atalho da ferramenta, faça o login e rode de novo.")
    return playwright.chromium.connect_over_cdp(f"http://127.0.0.1:{porta}")


def conectar(playwright, porta: int = PORTA_PADRAO, trecho_url: str = _TRECHO_SIAFI):
    """Conecta ao Chrome já aberto e logado e devolve a única aba do SIAFI. Nunca abre o Chrome nem faz login."""
    if not porta_responde(porta):
        raise ParouNoSiafi(
            TELA, "conectar ao Chrome",
            "Não achei o Chrome da ferramenta. Abra o Chrome pelo atalho da ferramenta, faça o login com o token A3 e rode de novo.")
    browser = playwright.chromium.connect_over_cdp(f"http://127.0.0.1:{porta}")
    abas = [p for contexto in browser.contexts for p in contexto.pages if trecho_url in p.url]
    if not abas:
        raise ParouNoSiafi(TELA, "achar a aba do SIAFI", "Não há nenhuma aba do SIAFI aberta no Chrome da ferramenta")
    if len(abas) > 1:
        raise ParouNoSiafi(TELA, "achar a aba do SIAFI",
                           "Há mais de uma aba do SIAFI aberta. Feche as outras: abrir outra aba durante a operação reinicia o processo")
    return abas[0]
