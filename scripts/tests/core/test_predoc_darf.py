import re
from datetime import date
from pathlib import Path

import pytest

from siafi_core.erros import ParouNoSiafi
from siafi_core.seletores import carregar_seletores
from siafi_core.telas import predoc_darf
from tests.conftest import HTML

SEL = carregar_seletores()
BARRAS = ["85800000170", "0", "10390001001", "1", "07162628603", "2", "61329120102", "3"]
OBS = "RECOLHIMENTO DARF NUMERADO, DOC N 07162628603613291"
F = "form_manterDocumentoHabil:"


def _tela_real(page):
    """A tela salva tem o A4J real nos botões; o Confirmar vira um marcador."""
    page.goto((HTML / "incdh-pre-doc-imposto.html").as_uri())
    page.evaluate(f"""() => {{ document.getElementById('{F}btnConfirmarPredoc').onclick = () => {{ document.body.dataset.confirmou = 'sim'; return false; }}; }}""")


def test_preenche_os_8_campos_de_barras_na_ordem(page):
    _tela_real(page)
    predoc_darf.preencher_predoc(page, SEL, OBS, date(2026, 9, 30), "07162628603613291", BARRAS)
    for n, valor in enumerate(BARRAS, start=1):
        assert page.locator(f'[id="{F}codigoBarraManual{n}_input"]').input_value() == valor
    assert page.evaluate("document.body.dataset.confirmou") == "sim"


def test_le_de_volta_e_confere_tudo(page):
    _tela_real(page)
    predoc_darf.preencher_predoc(page, SEL, OBS, date(2026, 9, 30), "07162628603613291", BARRAS)
    lido = predoc_darf.ler_predoc(page, SEL)
    assert lido == predoc_darf.PredocLido(OBS, date(2026, 9, 30), "VINCULACAO_PAGAMENTO", "07162628603613291", BARRAS)


def test_campo_que_a_mascara_alterou_para(page):
    _tela_real(page)
    page.evaluate(f"""() => {{ const e = document.getElementById('{F}codigoBarraManual3_input'); e.oninput = () => {{ e.value = e.value.slice(0, 5); }}; }}""")
    with pytest.raises(ParouNoSiafi, match="formato esperado: 99999999999; ficou: 99999"):
        predoc_darf.preencher_predoc(page, SEL, OBS, date(2026, 9, 30), "07162628603613291", BARRAS)
    assert page.evaluate("document.body.dataset.confirmou") is None


def test_observacao_acima_do_limite_do_predoc_para(page):
    _tela_real(page)
    with pytest.raises(ParouNoSiafi, match="aceita 234"):
        predoc_darf.preencher_predoc(page, SEL, "x" * 235, date(2026, 9, 30), "07162628603613291", BARRAS)


def test_entrada_manual_desmarcada_para(page):
    _tela_real(page)
    page.evaluate(f"document.getElementById('{F}radioCodigoBarra:0').checked = false")
    with pytest.raises(ParouNoSiafi, match="Entrada Manual"):
        predoc_darf.preencher_predoc(page, SEL, OBS, date(2026, 9, 30), "07162628603613291", BARRAS)


def test_abrir_predoc_confere_o_tipo_de_darf(page):
    page.goto((HTML / "incdh-pre-doc-imposto.html").as_uri())
    page.evaluate(f"""() => {{ const b = document.getElementById('{F}itensDadosPagto:0:btnPredoc'); b.onclick = () => false; }}""")
    predoc_darf.abrir_predoc(page, SEL, timeout_ms=3000)
    page.evaluate(f"document.getElementById('{F}tipoDARF_out').textContent = 'DARF Preto'")
    with pytest.raises(ParouNoSiafi, match="DARF Preto"):
        predoc_darf.abrir_predoc(page, SEL, timeout_ms=3000)


def test_nao_usa_trocar_tipo_darf():
    for fonte in (Path(predoc_darf.__file__), Path(predoc_darf.__file__).parents[1] / "seletores" / "predoc_darf.toml"):
        codigo = "\n".join(l for l in fonte.read_text(encoding="utf-8").splitlines() if not l.lstrip().startswith("#"))
        codigo = re.sub(r'""".*?"""', "", codigo, flags=re.S)
        for proibido in ("btnConfirmarTrocaTipoDARF", "btnExcluirPredoc", "btnRetornarPredoc", "btnVerificarConsistencia", "btnRegistrar"):
            assert proibido not in codigo, (fonte.name, proibido)
