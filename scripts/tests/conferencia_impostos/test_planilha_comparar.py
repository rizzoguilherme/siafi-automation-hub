from conferencia_impostos.planilha import (
    Lancamento,
    ler_planilha,
    ErroPlanilha,
    comparar,
    linhas_sem_lancamento,
    normalizar_cnpj,
    numero_np,
)
import openpyxl
import pytest

from tests.conftest import MODELO

CNPJ = "11111111111111"


def test_ler_modelo():
    linhas = ler_planilha(MODELO)
    assert len(linhas) == 26
    assert linhas[0].np == 490
    assert linhas[0].cnpj == CNPJ
    assert linhas[0].valor_centavos == 83788


def test_np_552_confere():
    r, _ = comparar([Lancamento(552, 2026, CNPJ, 8853, None)], ler_planilha(MODELO))
    assert r[0].confere and r[0].linhas == [15]


def test_np_564_soma_duas_linhas():
    r, _ = comparar([Lancamento(564, 2026, CNPJ, 33498, None)], ler_planilha(MODELO))
    assert r[0].confere and r[0].linhas == [23, 24]


def test_valor_diferente_motivo():
    r, _ = comparar([Lancamento(552, 2026, CNPJ, 8854, None)], ler_planilha(MODELO))
    assert not r[0].confere and "valor" in r[0].motivo


def test_cnpj_diferente_motivo():
    r, _ = comparar([Lancamento(552, 2026, "99000001000100", 8853, None)], ler_planilha(MODELO))
    assert not r[0].confere and "CNPJ" in r[0].motivo


def test_np_ausente_na_planilha():
    r, _ = comparar([Lancamento(999, 2026, CNPJ, 100, None)], ler_planilha(MODELO))
    assert not r[0].confere and r[0].linhas == [] and "ausente" in r[0].motivo


def test_np_de_outro_ano_nao_casa_com_a_planilha():
    r, _ = comparar([Lancamento(552, 2027, CNPJ, 8853, None)], ler_planilha(MODELO), anos_planilha={2026})
    assert not r[0].confere and "ano" in r[0].motivo


def test_linha_fl_e_sinalizada_nao_comparada():
    _, nao_np = comparar([], ler_planilha(MODELO))
    assert [l.linha for l in nao_np] == [6]


def test_normalizar_cnpj():
    assert normalizar_cnpj(11111111111111.0) == CNPJ
    assert normalizar_cnpj("11.111.111/1111-11") == CNPJ
    assert normalizar_cnpj("11111111111111") == CNPJ


def test_numero_np():
    assert numero_np("160777/2026NP000552") == 552
    assert numero_np("NP 552") == 552


def test_valor_em_texto_br_e_aceito(modelo):
    wb = openpyxl.load_workbook(modelo)
    wb.active["E2"] = "837,88"
    wb.save(modelo)
    assert ler_planilha(modelo)[0].valor_centavos == 83788


def test_valor_com_formula_para_com_erro_claro(modelo):
    wb = openpyxl.load_workbook(modelo)
    wb.active["E3"] = "=100+200"
    wb.save(modelo)
    with pytest.raises(ErroPlanilha, match="linha 3"):
        ler_planilha(modelo)


def test_linhas_da_planilha_que_o_gercomp_nao_trouxe():
    sem = linhas_sem_lancamento([Lancamento(552, 2026, CNPJ, 8853, None)], ler_planilha(MODELO))
    nps = {l.np for l in sem}
    assert 490 in nps and 552 not in nps and None not in nps


def test_np_com_varios_recolhedores_compara_so_a_soma(modelo):
    # NP 492 na planilha: 6.247,51 com o CNPJ do fornecedor; os recolhedores têm outros CNPJs
    linhas = ler_planilha(modelo)
    r, _ = comparar([Lancamento(492, 2026, "", 624751, None)], linhas, nps_sem_cnpj={492})
    assert r[0].confere and r[0].linhas == [4]
    r, _ = comparar([Lancamento(492, 2026, "", 624750, None)], linhas, nps_sem_cnpj={492})
    assert not r[0].confere and "valor" in r[0].motivo
