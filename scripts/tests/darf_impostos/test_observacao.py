from dataclasses import replace
from datetime import date

import pytest

from darf_impostos.guia_pdf import CodigoDarf, ErroGuia, Guia
from darf_impostos.observacao import montar_observacao, periodo_predoc


def _guia(**mudancas) -> Guia:
    base = Guia("07162628603613291", "50000538022685", "09/2026", date(2026, 10, 20), date(2026, 10, 13),
                1701039, [CodigoDarf("6147", 1701039)], ["x"] * 4)
    return replace(base, **mudancas)


def test_observacao_do_exemplo():
    assert montar_observacao(_guia()) == (
        "RECOLHIMENTO DARF NUMERADO, DOC N 07162628603613291, DECLARAÇÃO N 50000538022685, "
        "PERÍODO DE APURAÇÃO 09/2026, VENC 20/10/2026 NO VALOR DE R$ 17.010,39")


def test_observacao_acima_de_468_para():
    with pytest.raises(ErroGuia, match="468"):
        montar_observacao(_guia(recibo="9" * 450))


def test_periodo_predoc_30_09_2026():
    assert periodo_predoc(_guia()) == date(2026, 9, 30)


def test_periodo_predoc_em_janeiro_vira_dezembro_do_ano_anterior():
    g = _guia(vencimento=date(2027, 1, 20), periodo_apuracao="12/2026")
    assert periodo_predoc(g) == date(2026, 12, 31)


def test_periodo_que_nao_coincide_com_o_pa_para():
    with pytest.raises(ErroGuia, match="período"):
        periodo_predoc(_guia(periodo_apuracao="08/2026"))
