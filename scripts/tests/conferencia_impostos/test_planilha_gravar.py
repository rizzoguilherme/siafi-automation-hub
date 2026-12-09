import hashlib

import openpyxl
import pytest

from conferencia_impostos import planilha
from conferencia_impostos.planilha import (
    CodigoNP,
    ErroPlanilha,
    Lancamento,
    caminho_saida,
    comparar,
    gravar_conferida,
    linhas_sem_lancamento,
    ler_planilha,
)

CNPJ = "11111111111111"
VERDE, VERMELHO = "FFC6EFCE", "FFFFC7CE"


def _resultados(modelo, *lancamentos):
    r, _ = comparar(list(lancamentos), ler_planilha(modelo))
    return r


def _abrir(caminho):
    return openpyxl.load_workbook(caminho).active


def test_pinta_verde_e_vermelho(modelo):
    res = _resultados(modelo, Lancamento(552, 2026, CNPJ, 8853, None), Lancamento(550, 2026, CNPJ, 9999, None))
    ws = _abrir(gravar_conferida(modelo, res, []))
    assert ws["A15"].fill.fgColor.rgb == VERDE
    assert ws["A16"].fill.fgColor.rgb == VERMELHO
    assert "valor" in ws["F16"].value


def test_coluna_g_recebe_codigo_como_inteiro(modelo):
    res = _resultados(modelo, Lancamento(552, 2026, CNPJ, 8853, None))
    ws = _abrir(gravar_conferida(modelo, res, [CodigoNP(552, "6190", 8853, CNPJ)]))
    assert ws["G1"].value == "CÓDIGO DARF"
    assert ws["G15"].value == 6190


def test_formulas_sumifs_em_k_e_l_e_originais_preservadas(modelo):
    ws = _abrir(gravar_conferida(modelo, [], []))
    assert ws["K2"].value == "=SUMIFS(E:E,A:A,$I2,G:G,K$1)"
    assert ws["L4"].value == "=SUMIFS(E:E,A:A,$I4,G:G,L$1)"
    assert ws["J2"].value.text == "=SUM(SUMIF(A:A, 400, E:E))"
    assert ws["J5"].value == "=SUM(J2:J4)"


def test_codigo_inedito_cria_coluna(modelo):
    res = _resultados(modelo, Lancamento(552, 2026, CNPJ, 8853, None))
    ws = _abrir(gravar_conferida(modelo, res, [CodigoNP(552, "1708", 8853, CNPJ)]))
    assert ws["M1"].value == 1708
    assert ws["M2"].value == "=SUMIFS(E:E,A:A,$I2,G:G,M$1)"


def test_np_com_dois_codigos_casa_linhas_por_valor(modelo):
    res = _resultados(modelo, Lancamento(564, 2026, CNPJ, 33498, None))
    codigos = [CodigoNP(564, "6190", 11591, CNPJ), CodigoNP(564, "6147", 21907, CNPJ)]
    ws = _abrir(gravar_conferida(modelo, res, codigos))
    assert (ws["G23"].value, ws["G24"].value) == (6147, 6190)
    assert ws.max_row == 27


def test_np_com_um_valor_e_dois_codigos_divide_em_linha_nova_no_fim(modelo):
    res = _resultados(modelo, Lancamento(552, 2026, CNPJ, 8853, None))
    codigos = [CodigoNP(552, "6190", 5000, CNPJ), CodigoNP(552, "6147", 3853, CNPJ)]
    ws = _abrir(gravar_conferida(modelo, res, codigos))
    assert (ws["E15"].value, ws["G15"].value) == (50.0, 6190)
    assert (ws["B28"].value, ws["E28"].value, ws["G28"].value, ws["A28"].value) == ("NP 552", 38.53, 6147, 400)
    assert ws["C28"].value == 11111111111111
    assert ws["I2"].value == 400 and ws["J5"].value == "=SUM(J2:J4)"  # tabela lateral não deslocou


def test_original_intacto_e_saida_nao_sobrescreve(modelo):
    antes = hashlib.sha256(modelo.read_bytes()).hexdigest()
    primeira = gravar_conferida(modelo, [], [])
    segunda = gravar_conferida(modelo, [], [])
    assert hashlib.sha256(modelo.read_bytes()).hexdigest() == antes
    assert primeira.name.endswith(" - conferido.xlsx") and segunda.name.endswith(" - conferido (2).xlsx")
    assert caminho_saida(modelo).name.endswith(" - conferido (3).xlsx")


def test_arquivo_bloqueado(modelo, monkeypatch):
    def bloqueado(self, *a, **k):
        raise PermissionError("em uso")
    monkeypatch.setattr(openpyxl.workbook.Workbook, "save", bloqueado)
    with pytest.raises(ErroPlanilha, match="feche a planilha"):
        gravar_conferida(modelo, [], [])


def test_np_vermelha_nao_tem_valor_sobrescrito_nem_linha_nova(modelo):
    res = _resultados(modelo, Lancamento(552, 2026, CNPJ, 9999, None))  # planilha tem 88,53
    codigos = [CodigoNP(552, "6190", 5000, CNPJ), CodigoNP(552, "6147", 3853, CNPJ)]
    ws = _abrir(gravar_conferida(modelo, res, codigos))
    assert ws["E15"].value == 88.53 and ws["G15"].value is None and ws.max_row == 27


def test_linha_da_planilha_sem_lancamento_fica_amarela_com_observacao(modelo):
    sem = linhas_sem_lancamento([], ler_planilha(modelo))
    ws = _abrir(gravar_conferida(modelo, [], [], sem_siafi=sem))
    assert ws["A2"].fill.fgColor.rgb == "FFFFEB9C" and "GERCOMP" in ws["F2"].value


CEDAE = [CodigoNP(492, "6190", 367165, "99000001000100"), CodigoNP(492, "6190", 257586, "99000002000100")]


def test_recolhedores_viram_linhas_novas_e_a_conta_vai_para_elas(modelo):
    res, _ = comparar([Lancamento(492, 2026, "", 624751, None)], ler_planilha(modelo), nps_sem_cnpj={492})
    ws = _abrir(gravar_conferida(modelo, res, [], recolhedores=CEDAE))
    assert ws.max_row == 29
    for linha, cnpj, valor in ((28, 99000001000100, 3671.65), (29, 99000002000100, 2575.86)):
        assert (ws.cell(linha, 1).value, ws.cell(linha, 2).value) == (499, "NP 492")
        assert (ws.cell(linha, 3).value, ws.cell(linha, 5).value, ws.cell(linha, 7).value) == (cnpj, valor, 6190)
        assert ws.cell(linha, 1).fill.fgColor.rgb == VERDE
    assert ws["E4"].value == 6247.51 and ws["A4"].value is None and "recolhedores" in ws["F4"].value


def test_recolhedores_de_np_que_diverge_nao_criam_linhas(modelo):
    res, _ = comparar([Lancamento(492, 2026, "", 1, None)], ler_planilha(modelo), nps_sem_cnpj={492})
    ws = _abrir(gravar_conferida(modelo, res, [], recolhedores=CEDAE))
    assert ws.max_row == 27 and ws["A4"].value == 499 and ws["A4"].fill.fgColor.rgb == VERMELHO


def test_np_com_dar_e_darf_so_a_linha_do_darf_recebe_o_codigo(modelo):
    # NP 564: linha 23 (219,07) é o DAR, linha 24 (115,91) é o DARF
    res = _resultados(modelo, Lancamento(564, 2026, CNPJ, 33498, None))
    ws = _abrir(gravar_conferida(modelo, res, [CodigoNP(564, "6190", 11591, CNPJ)]))
    assert ws["G23"].value is None and ws["G24"].value == 6190


def test_um_codigo_cobrindo_a_soma_das_linhas_vai_para_todas(modelo):
    res = _resultados(modelo, Lancamento(564, 2026, CNPJ, 33498, None))
    ws = _abrir(gravar_conferida(modelo, res, [CodigoNP(564, "6190", 33498, CNPJ)]))
    assert (ws["G23"].value, ws["G24"].value) == (6190, 6190)


def test_codigo_que_nao_casa_com_nenhuma_linha_fica_vermelho_e_sem_codigo(modelo):
    res = _resultados(modelo, Lancamento(564, 2026, CNPJ, 33498, None))
    ws = _abrir(gravar_conferida(modelo, res, [CodigoNP(564, "6190", 99999, CNPJ)]))
    assert ws["G23"].value is None and ws["G24"].value is None
    assert ws["A24"].fill.fgColor.rgb == VERMELHO and "6190" in ws["F24"].value


def test_np_vermelha_com_varias_linhas_nao_recebe_codigo(modelo):
    res = _resultados(modelo, Lancamento(564, 2026, CNPJ, 1, None))
    ws = _abrir(gravar_conferida(modelo, res, [CodigoNP(564, "6190", 11591, CNPJ)]))
    assert ws["G23"].value is None and ws["G24"].value is None
