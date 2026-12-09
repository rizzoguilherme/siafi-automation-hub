from datetime import date

import pytest

from darf_impostos.guia_pdf import CodigoDarf, ErroGuia, campos_barras, ler_guia
from tests.darf_impostos.conftest import BLOCOS, DOC_N, DVS

HOJE = date(2026, 10, 14)


def test_le_a_guia_do_exemplo(pdf_guia):
    g = ler_guia(pdf_guia(), HOJE)
    assert g.doc_n == DOC_N
    assert g.recibo == "50000000000001"
    assert g.periodo_apuracao == "09/2026"
    assert g.vencimento == date(2026, 10, 20)
    assert g.emissao == date(2026, 10, 13)
    assert g.total_centavos == 302010
    assert g.codigos == [CodigoDarf("6147", 100010), CodigoDarf("6190", 200020), CodigoDarf("6228", 330),
                         CodigoDarf("6230", 440), CodigoDarf("6243", 550), CodigoDarf("8739", 660)]
    assert g.barras == [b + dv for b, dv in zip(BLOCOS, DVS)]


def test_campos_barras_tem_8_campos_e_dv_depois_de_cada_bloco(pdf_guia):
    campos = campos_barras(ler_guia(pdf_guia(), HOJE))
    assert len(campos) == 8
    assert campos[0::2] == BLOCOS and campos[1::2] == DVS


_BLOCOS_DOC_ERRADO = [BLOCOS[0], BLOCOS[1], BLOCOS[2][:-1] + "9", BLOCOS[3]]
_BLOCOS_VALOR_ERRADO = ["85800000171"] + BLOCOS[1:]
_BLOCOS_VENC_ERRADO = [BLOCOS[0], BLOCOS[1][:4] + BLOCOS[1][4:].replace("26", "27")] + BLOCOS[2:]


@pytest.mark.parametrize("sobrescritas, hoje, texto", [
    ({"total": "3.020,11"}, HOJE, "soma dos códigos"),
    ({"blocos": _BLOCOS_DOC_ERRADO}, HOJE, "DOC N do código de barras"),
    ({"blocos": _BLOCOS_VALOR_ERRADO}, HOJE, "valor do código de barras"),
    ({"vencimento": "21/10/2026"}, HOJE, "vencimento"),
    ({"pagar_ate": "21/10/2026"}, HOJE, "vencimento"),
    ({"blocos": _BLOCOS_VENC_ERRADO}, HOJE, "vencimento do código de barras"),
    ({}, date(2026, 10, 21), "vencimento passado"),
    ({"paginas": 2}, HOJE, "2 páginas"),
    ({"texto": False}, HOJE, "sem texto"),
    ({"codigos": [("6147", "X", None), ("6190", "Y", "7.500,78")]}, HOJE, "sem valor"),
    ({"codigos": [("6147", "X", "1.000,10"), ("6147", "Y", "2.020,00")]}, HOJE, "repetido"),
    ({"numero_documento": "07.99.12345.000001-2"}, HOJE, "16 dígitos"),
])
def test_falhas_param_com_o_campo(pdf_guia, sobrescritas, hoje, texto):
    with pytest.raises(ErroGuia, match=texto):
        ler_guia(pdf_guia(**sobrescritas), hoje)


def test_le_a_guia_de_exemplo_sanitizada_do_repositorio():
    from tests.conftest import RAIZ
    g = ler_guia(RAIZ / "docs/guias-pdf/guia-exemplo-sanitizada.pdf", HOJE)
    assert g.doc_n == DOC_N and g.total_centavos == 302010 and len(g.codigos) == 6
