from pathlib import Path

import pytest

RAIZ = Path(__file__).parents[2]
MODELO = RAIZ / "docs/modelo-planilha/DARF Limite de Saque (2).xlsx"
HTML = RAIZ / "docs/telas-siafi"


@pytest.fixture
def modelo(tmp_path):
    copia = tmp_path / MODELO.name
    copia.write_bytes(MODELO.read_bytes())
    return copia


@pytest.fixture(scope="session")
def pw():
    from playwright.sync_api import sync_playwright

    with sync_playwright() as p:
        yield p


@pytest.fixture(scope="session")
def _browser(pw):
    browser = pw.chromium.launch(executable_path="/opt/pw-browsers/chromium", args=["--no-sandbox"])
    yield browser
    browser.close()


@pytest.fixture
def page(_browser):
    """Página isolada; só aceita arquivos locais (nada de rede)."""
    pagina = _browser.new_page()
    pagina.route("**/*", lambda r: r.continue_() if r.request.url.startswith(("file:", "about:", "data:", "http://127.0.0.1:")) else r.abort())
    pagina.set_default_timeout(5000)
    yield pagina
    pagina.close()
