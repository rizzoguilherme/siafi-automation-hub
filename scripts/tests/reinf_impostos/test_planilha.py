import openpyxl
import pytest

from conferencia_impostos.planilha import ErroPlanilha, RegistroReinf, _gravar_aba_reinf
from reinf_impostos.planilha import (
    Beneficiario, Natureza, Pagamento, Separacao, agrupar, avisos_de_impostos, carregar_config, classificar_imposto,
    ler_aba_reinf)

A, B = "11111111000111", "22222222000122"


def _reg(np, cnpj, nat, base=1000, total=15, obs="OBS", nome=""):
    return RegistroReinf(np, cnpj, nat, "26/08/2026", obs, base, total, nome)


def _planilha(tmp_path, registros):
    wb = openpyxl.Workbook()
    wb.active.title = "Planilha1"
    _gravar_aba_reinf(wb, registros)
    caminho = tmp_path / "p.xlsx"
    wb.save(caminho)
    return caminho


def test_ida_e_volta_com_a_aba_gravada_pelo_conferir(tmp_path):
    regs = [_reg(552, A, "17002", 87545, 5121), _reg(553, A, "17099", 100, 1)]
    assert ler_aba_reinf(_planilha(tmp_path, regs)) == regs


def test_cnpj_com_zeros_a_esquerda_sobrevive(tmp_path):
    regs = [_reg(1, "00123456000199", "17002")]
    assert ler_aba_reinf(_planilha(tmp_path, regs))[0].cnpj == "00123456000199"


def test_agrupa_por_cnpj_e_natureza_na_ordem_de_chegada():
    regs = [_reg(1, A, "17002"), _reg(2, B, "17002"), _reg(3, A, "17099"), _reg(4, A, "17002", 500, 7)]
    grupos = agrupar(regs)
    assert [g.cnpj for g in grupos] == [A, B]
    assert [(n.codigo, [p.np for p in n.pagamentos]) for n in grupos[0].naturezas] == [("17002", [1, 4]), ("17099", [3])]
    assert grupos[0].naturezas[0].base_centavos == 1500 and grupos[0].naturezas[0].retencao_centavos == 22


def test_sem_aba_reinf_para(tmp_path):
    wb = openpyxl.Workbook()
    caminho = tmp_path / "p.xlsx"
    wb.save(caminho)
    with pytest.raises(ErroPlanilha, match="conferido"):
        ler_aba_reinf(caminho)


def test_cabecalho_alterado_para(tmp_path):
    caminho = _planilha(tmp_path, [_reg(1, A, "17002")])
    wb = openpyxl.load_workbook(caminho)
    wb["Reinf"]["C1"] = "Outro"
    wb.save(caminho)
    with pytest.raises(ErroPlanilha, match="cabeçalho"):
        ler_aba_reinf(caminho)


@pytest.mark.parametrize("coluna,valor,trecho", [("C", "ABC", "natureza"), ("B", "123", "CNPJ"), ("E", "", "observação"),
                                                  ("D", "2026-08-26", "data"), ("F", "abc", "valor")])
def test_linha_invalida_para(tmp_path, coluna, valor, trecho):
    caminho = _planilha(tmp_path, [_reg(1, A, "17002")])
    wb = openpyxl.load_workbook(caminho)
    wb["Reinf"][f"{coluna}2"] = valor or None
    wb.save(caminho)
    with pytest.raises(ErroPlanilha, match=trecho):
        ler_aba_reinf(caminho)


def test_aba_vazia_para(tmp_path):
    caminho = _planilha(tmp_path, [_reg(1, A, "17002")])
    wb = openpyxl.load_workbook(caminho)
    wb["Reinf"].delete_rows(2)
    wb.save(caminho)
    with pytest.raises(ErroPlanilha, match="nenhuma linha"):
        ler_aba_reinf(caminho)


PALAVRAS = carregar_config()[1]


def test_config_padrao_separa_os_correios_pelo_nome_e_tem_palavras_dos_4_impostos():
    separados, palavras = carregar_config()
    assert separados.nomes == ("CORREIOS",) and set(palavras) == {"IR", "CSLL", "COFINS", "PIS"}


def test_separacao_por_nome_acha_correios_e_ignora_outros():
    sep = Separacao(nomes=("CORREIOS",))
    assert sep.vale(A, "EMPRESA BRASILEIRA DE CORREIOS E TELÉGRAFOS")
    assert sep.vale(A, "ect - correios")
    assert not sep.vale(A, "LIGHT SERVICOS DE ELETRICIDADE") and not sep.vale(A, "ANTICORREIOSA LTDA") and not sep.vale(A, "")


def test_separacao_por_cnpj_continua_valendo():
    assert Separacao(cnpjs=frozenset({A})).vale(A, "QUALQUER") and not Separacao(cnpjs=frozenset({A})).vale(B, "QUALQUER")


def test_nome_vai_e_volta_pela_aba_reinf(tmp_path):
    regs = [_reg(1, A, "17002", nome="EMPRESA BRASILEIRA DE CORREIOS")]
    assert ler_aba_reinf(_planilha(tmp_path, regs))[0].nome == "EMPRESA BRASILEIRA DE CORREIOS"


def test_agrupa_correios_so_pelo_nome_sem_lista_de_cnpj():
    sep, palavras = carregar_config()
    regs = [_reg(1, A, "17006", obs="CSLL", nome="EMPRESA BRASILEIRA DE CORREIOS"), _reg(2, B, "17002", obs="x", nome="OUTRA LTDA")]
    grupos = agrupar(regs, sep, palavras)
    assert grupos[0].naturezas[0].pagamentos[0].imposto == "CSLL" and grupos[1].naturezas[0].pagamentos[0].imposto is None


@pytest.mark.parametrize("obs,imposto", [("RETENCAO DE IRRF s/ servicos", "IR"), ("Retenção da CSLL", "CSLL"),
                                         ("COFINS retida", "COFINS"), ("PIS/PASEP", "PIS"), ("imposto de renda", "IR")])
def test_classifica_o_imposto_pela_observacao(obs, imposto):
    assert classificar_imposto(1, obs, PALAVRAS) == imposto


@pytest.mark.parametrize("obs", ["SEM IMPOSTO NENHUM", "IRRF E CSLL", "ESPIRITO"])  # nenhum, dois, e "IR" dentro de palavra não conta
def test_observacao_que_nao_cita_exatamente_um_imposto_para(obs):
    with pytest.raises(ErroPlanilha, match="exatamente um imposto"):
        classificar_imposto(5, obs, PALAVRAS)


def test_so_quem_esta_na_lista_separa_por_imposto():
    regs = [_reg(1, A, "17006", obs="IRRF"), _reg(1, A, "17006", obs="CSLL"), _reg(2, B, "17002", obs="IRRF")]
    grupos = agrupar(regs, Separacao(frozenset({A})), PALAVRAS)
    assert [p.imposto for p in grupos[0].naturezas[0].pagamentos] == ["IR", "CSLL"]
    assert grupos[1].naturezas[0].pagamentos[0].imposto is None  # B não está na lista: agregada
    assert avisos_de_impostos(regs, Separacao(frozenset({A})), PALAVRAS) == ["NP 2"]  # avisa o esquecimento


def test_mesma_np_vira_um_quadro_com_varios_pares_e_o_bruto_e_a_base_uma_vez():
    regs = [_reg(7, A, "17006", 100000, 100, "CSLL"), _reg(7, A, "17006", 100000, 65, "PIS/PASEP"),
            _reg(7, A, "17006", 100000, 300, "COFINS")]
    [natureza] = agrupar(regs, Separacao(frozenset({A})), PALAVRAS)[0].naturezas
    [quadro] = natureza.detalhamentos()
    assert quadro.partes == [("CSLL", 100000, 100), ("PIS", 100000, 65), ("COFINS", 100000, 300)]
    assert quadro.bruto_centavos == 100000 and quadro.observacao == "CSLL / PIS/PASEP / COFINS"


def test_bases_diferentes_na_mesma_np_e_natureza_param():
    regs = [_reg(7, A, "17006", 100000, 100, "CSLL"), _reg(7, A, "17006", 90000, 65, "PIS")]
    with pytest.raises(ErroPlanilha, match="bases de cálculo diferentes"):
        agrupar(regs, Separacao(frozenset({A})), PALAVRAS)


def test_nps_diferentes_ou_agregada_continuam_um_quadro_por_pagamento():
    regs = [_reg(7, A, "17006", obs="IRRF"), _reg(8, A, "17006", obs="IRRF")]
    assert len(agrupar(regs, Separacao(frozenset({A})), PALAVRAS)[0].naturezas[0].detalhamentos()) == 2
    regs = [_reg(7, B, "17002", obs="x"), _reg(7, B, "17002", obs="y")]
    assert len(agrupar(regs)[0].naturezas[0].detalhamentos()) == 2


def test_mesmo_imposto_duas_vezes_na_mesma_np_e_natureza_para():
    regs = [_reg(7, A, "17006", obs="IRRF"), _reg(7, A, "17006", obs="IR retido")]
    with pytest.raises(ErroPlanilha, match="duas vezes"):
        agrupar(regs, Separacao(frozenset({A})), PALAVRAS)
