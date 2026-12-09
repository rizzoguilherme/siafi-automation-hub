import http.server
import socket
import subprocess
import threading
import time
from pathlib import Path

import pytest

from siafi_core.conexao import PORTA_PADRAO, comando_chrome, conectar, porta_responde
from siafi_core.erros import ParouNoSiafi


def _porta_livre() -> int:
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


class _Fake(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        self.send_response(200)
        self.send_header("Content-Type", "text/html")
        self.end_headers()
        self.wfile.write(b'{"Browser":"fake"}' if self.path == "/json/version" else b"<html><body>siafi</body></html>")

    def log_message(self, *a):
        pass


@pytest.fixture
def servidor():
    porta = _porta_livre()
    srv = http.server.ThreadingHTTPServer(("127.0.0.1", porta), _Fake)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    yield porta
    srv.shutdown()


@pytest.fixture
def chrome_com_depuracao(tmp_path):
    porta = _porta_livre()
    proc = subprocess.Popen(
        ["/opt/pw-browsers/chromium", "--headless=new", "--no-sandbox", f"--remote-debugging-port={porta}",
         f"--user-data-dir={tmp_path / 'perfil'}", "about:blank"],
        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    for _ in range(50):
        if porta_responde(porta):
            break
        time.sleep(0.2)
    yield porta
    proc.terminate()
    proc.wait(timeout=10)


def test_comando_chrome():
    cmd = comando_chrome(Path("chrome.exe"), 9222, Path("perfil"))
    assert cmd[0] == "chrome.exe"
    assert "--remote-debugging-port=9222" in cmd
    assert "--remote-debugging-address=127.0.0.1" in cmd
    assert "--user-data-dir=perfil" in cmd
    assert not any("senha" in a.lower() or "pin" in a.lower() for a in cmd)
    assert PORTA_PADRAO == 9222


def test_porta_responde_falso_em_porta_livre():
    assert porta_responde(_porta_livre(), timeout=0.3) is False


def test_porta_responde_verdadeiro_com_servidor_fake(servidor):
    assert porta_responde(servidor) is True


def test_conectar_sem_chrome_para(pw):
    with pytest.raises(ParouNoSiafi, match="atalho"):
        conectar(pw, _porta_livre())


def test_conectar_acha_a_aba_do_siafi(pw, chrome_com_depuracao, servidor):
    browser = pw.chromium.connect_over_cdp(f"http://127.0.0.1:{chrome_com_depuracao}")
    browser.contexts[0].new_page().goto(f"http://127.0.0.1:{servidor}/siafi-teste/")
    pagina = conectar(pw, chrome_com_depuracao, trecho_url="siafi-teste")
    assert "siafi-teste" in pagina.url


def test_conectar_com_duas_abas_do_siafi_para(pw, chrome_com_depuracao, servidor):
    browser = pw.chromium.connect_over_cdp(f"http://127.0.0.1:{chrome_com_depuracao}")
    for _ in range(2):
        browser.contexts[0].new_page().goto(f"http://127.0.0.1:{servidor}/siafi-teste/")
    with pytest.raises(ParouNoSiafi, match="mais de uma aba"):
        conectar(pw, chrome_com_depuracao, trecho_url="siafi-teste")
