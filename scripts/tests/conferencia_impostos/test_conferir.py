import hashlib
import re
from datetime import date

import openpyxl
import pytest

from conferencia_impostos import conferir
from siafi_core.erros import ParouNoSiafi
from siafi_core.telas.documento_habil import Deducao, Predoc, PredocLinha
from conferencia_impostos.planilha import Lancamento
from tests.conftest import RAIZ

CNPJ = "11111111111111"
FERIADOS = RAIZ / "siafi-core/src/main/resources/br/tesouraria/siafi/feriados"
HOJE = date(2026, 10, 9)


@pytest.fixture
def siafi(monkeypatch):
    """Troca os passos que falam com o SIAFI (já testados contra o HTML real) por fakes que gravam as chamadas."""
    estado = {"chamadas": [], "lancamentos": [], "deducoes": {}, "predocs": {}}

    monkeypatch.setattr(conferir, "ir_para_gercomp", lambda page, sel: estado["chamadas"].append("ir"))
    monkeypatch.setattr(conferir, "preencher_filtros",
                        lambda page, sel, **kw: estado.update(pag=kw["pagamento"], ven=kw["vencimento"]))
    monkeypatch.setattr(conferir, "pesquisar", lambda page, sel: estado["chamadas"].append("pesquisar"))
    monkeypatch.setattr(conferir, "ler_todas_as_paginas", lambda page, sel: list(estado["lancamentos"]))
    monkeypatch.setattr(conferir, "abrir_np", lambda page, i, sel, np, ano, pagina=1: estado["chamadas"].append(("abrir", i, pagina)))
    monkeypatch.setattr(conferir, "voltar", lambda page, sel: estado["chamadas"].append("voltar"))
    monkeypatch.setattr(conferir, "abrir_aba_deducao", lambda page, sel: estado["chamadas"].append("aba"))

    monkeypatch.setattr(conferir, "ler_data_emissao", lambda page, sel: "26/08/2026")
    monkeypatch.setattr(conferir, "abrir_predoc", lambda page, sel, indice: estado["chamadas"].append(("predoc", indice)))
    monkeypatch.setattr(conferir, "fechar_predoc", lambda page, sel: estado["chamadas"].append("fechar_predoc"))
    monkeypatch.setattr(conferir, "ler_predoc", lambda page, sel: estado["predocs"][[c for c in estado["chamadas"] if isinstance(c, tuple) and c[0] == "predoc"][-1][1]])

    def deducoes(page, sel):
        ultimo = [c for c in estado["chamadas"] if isinstance(c, tuple) and c[0] == "abrir"][-1][1]
        return estado["deducoes"][ultimo]

    monkeypatch.setattr(conferir, "ler_deducoes", deducoes)
    return estado


def _rodar(modelo):
    return conferir.executar(None, modelo, HOJE, 22, FERIADOS)


def test_executar_feliz(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None), Lancamento(999, 2026, CNPJ, 100, None, indice=1)]
    siafi["deducoes"] = {0: [Deducao("6190", CNPJ, 8853)], 1: [Deducao("6190", CNPJ, 100)]}
    antes = hashlib.sha256(modelo.read_bytes()).hexdigest()
    r = _rodar(modelo)
    assert r.saida.name.endswith(" - conferido.xlsx") and r.saida.exists()
    assert (r.verdes, r.fora_da_planilha, r.linhas_nao_np) == (1, [999], [6])
    assert openpyxl.load_workbook(r.saida).active["G15"].value == 6190
    assert hashlib.sha256(modelo.read_bytes()).hexdigest() == antes
    assert siafi["chamadas"][:2] == ["ir", "pesquisar"]
    assert [c for c in siafi["chamadas"] if isinstance(c, tuple) and c[0] == "abrir"] == [("abrir", 0, 1), ("abrir", 1, 1)]
    assert siafi["pag"].ate == date(2027, 11, 30) and siafi["ven"].ate == date(2026, 10, 22)


def test_np_repetida_no_gercomp_soma_e_abre_uma_vez(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(564, 2026, CNPJ, 21907, None), Lancamento(564, 2026, CNPJ, 11591, None)]
    siafi["deducoes"] = {0: [Deducao("6147", CNPJ, 21907), Deducao("6190", CNPJ, 11591)]}
    r = _rodar(modelo)
    assert r.verdes == 1 and r.vermelhos == []
    assert [c for c in siafi["chamadas"] if isinstance(c, tuple) and c[0] == "abrir"] == [("abrir", 0, 1)]


def test_divergencia_vira_vermelha_e_entra_no_resumo(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 9999, None)]
    siafi["deducoes"] = {0: [Deducao("6190", CNPJ, 9999)]}
    r = _rodar(modelo)
    assert r.verdes == 0 and r.vermelhos == ["NP 552: valor diferente"]


def test_np_de_outro_ano_aparece_separada_de_ausente(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(552, 2027, CNPJ, 8853, None)]
    siafi["deducoes"] = {0: [Deducao("6190", CNPJ, 8853)]}
    r = _rodar(modelo)
    assert r.de_outro_ano == [552] and r.fora_da_planilha == []


def test_para_sem_gravar_quando_gercomp_falha(modelo, siafi, monkeypatch):
    def falha(page, sel):
        raise ParouNoSiafi("GERCOMP", "ler resultados", "sem linhas")
    monkeypatch.setattr(conferir, "ler_todas_as_paginas", falha)
    with pytest.raises(ParouNoSiafi):
        _rodar(modelo)
    assert not list(modelo.parent.glob("*conferido*"))


def test_para_no_meio_das_nps_nao_grava(modelo, siafi, monkeypatch):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None), Lancamento(550, 2026, CNPJ, 3859, None, indice=1)]
    siafi["deducoes"] = {0: [Deducao("6190", CNPJ, 8853)]}
    def deducoes(page, sel):
        i = [c for c in siafi["chamadas"] if isinstance(c, tuple) and c[0] == "abrir"][-1][1]
        if i == 1:
            raise ParouNoSiafi("Documento Hábil", "ler a aba Dedução", "sem dados")
        return siafi["deducoes"][i]
    monkeypatch.setattr(conferir, "ler_deducoes", deducoes)
    with pytest.raises(ParouNoSiafi):
        _rodar(modelo)
    assert not list(modelo.parent.glob("*conferido*"))


def test_resumo_nao_contem_cnpj_nem_valores(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None), Lancamento(999, 2026, CNPJ, 100, None, indice=1)]
    siafi["deducoes"] = {0: [Deducao("6190", CNPJ, 8853)], 1: [Deducao("6190", CNPJ, 100)]}
    texto = conferir.formatar_resumo(_rodar(modelo))
    assert not re.search(r"\d{14}", texto) and not re.search(r"\d+,\d{2}", texto)
    assert "999" in texto


def test_main_rejeita_dia_fora_do_intervalo(modelo):
    assert conferir.main([str(modelo), "--dia-vencimento", "30"]) == 2


def test_main_rejeita_planilha_inexistente(tmp_path):
    assert conferir.main([str(tmp_path / "nao-existe.xlsx"), "--dia-vencimento", "22"]) == 2


def test_em_janeiro_aceita_nps_do_ano_anterior(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None)]
    siafi["deducoes"] = {0: [Deducao("6190", CNPJ, 8853)]}
    r = conferir.executar(None, modelo, date(2027, 1, 15), 22, FERIADOS)
    assert r.verdes == 1 and r.de_outro_ano == []


def _cedae(siafi, valores=(367165, 257586)):
    siafi["lancamentos"] = [Lancamento(492, 2026, "99000001000100", valores[0], None),
                            Lancamento(492, 2026, "99000002000100", valores[1], None, indice=1)]
    siafi["deducoes"] = {0: [Deducao("6190", "99000001000100", valores[0]), Deducao("6190", "99000002000100", valores[1])]}


def test_np_com_dois_recolhedores_soma_e_cria_duas_linhas(modelo, siafi):
    _cedae(siafi)
    r = _rodar(modelo)
    assert r.varios_recolhedores == [492] and r.verdes == 1 and r.vermelhos == []
    assert [c for c in siafi["chamadas"] if isinstance(c, tuple) and c[0] == "abrir"] == [("abrir", 0, 1)]  # NP aberta uma vez só
    ws = openpyxl.load_workbook(r.saida).active
    assert (ws["C28"].value, ws["E28"].value, ws["G28"].value) == (99000001000100, 3671.65, 6190)
    assert (ws["C29"].value, ws["E29"].value, ws["G29"].value) == (99000002000100, 2575.86, 6190)
    assert ws["E4"].value == 6247.51


def test_np_com_dois_recolhedores_cuja_soma_diverge_fica_vermelha(modelo, siafi):
    _cedae(siafi, valores=(367165, 257585))
    r = _rodar(modelo)
    assert r.verdes == 0 and r.vermelhos == ["NP 492: valor diferente"]
    assert openpyxl.load_workbook(r.saida).active.max_row == 27


def test_gercomp_com_dois_cnpjs_mas_deducao_com_um_para(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(492, 2026, "99000001000100", 367165, None),
                            Lancamento(492, 2026, "99000002000100", 257586, None, indice=1)]
    siafi["deducoes"] = {0: [Deducao("6190", "99000001000100", 624751)]}
    with pytest.raises(ParouNoSiafi):
        _rodar(modelo)


def test_navega_para_a_pagina_da_np(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None, pagina=2, indice=3)]
    siafi["deducoes"] = {3: [Deducao("6190", CNPJ, 8853)]}
    _rodar(modelo)
    assert [c for c in siafi["chamadas"] if isinstance(c, tuple) and c[0] == "abrir"] == [("abrir", 3, 2)]


def test_planilha_com_np_que_o_gercomp_nao_trouxe(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None)]
    siafi["deducoes"] = {0: [Deducao("6190", CNPJ, 8853)]}
    r = _rodar(modelo)
    assert 490 in r.na_planilha_sem_siafi and 552 not in r.na_planilha_sem_siafi
    ws = openpyxl.load_workbook(r.saida).active
    assert ws["A2"].fill.fgColor.rgb == "FFFFEB9C" and "GERCOMP" in ws["F2"].value


def test_abre_a_aba_deducao_depois_da_np_e_antes_de_ler(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None)]
    siafi["deducoes"] = {0: [Deducao("6190", CNPJ, 8853)]}
    _rodar(modelo)
    ordem = [c for c in siafi["chamadas"] if c != "ir" and c != "pesquisar"]
    assert ordem == [("abrir", 0, 1), "aba", "voltar"]


def test_np_de_dar_e_conferida_mas_nao_entra_em_codigo(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None)]
    siafi["deducoes"] = {0: [Deducao(None, CNPJ, 8853)]}
    r = _rodar(modelo)
    assert r.verdes == 1 and r.dar == [552]
    ws = openpyxl.load_workbook(r.saida).active
    assert ws["G15"].value is None and ws["A15"].fill.fgColor.rgb == "FFC6EFCE"


def test_np_que_mistura_dar_e_darf_so_grava_codigo_na_linha_do_darf(modelo, siafi):
    # NP 564 na planilha: linha 23 = 219,07 (DAR) e linha 24 = 115,91 (DARF)
    siafi["lancamentos"] = [Lancamento(564, 2026, CNPJ, 21907, None), Lancamento(564, 2026, CNPJ, 11591, None)]
    siafi["deducoes"] = {0: [Deducao(None, CNPJ, 21907), Deducao("6190", CNPJ, 11591)]}
    r = _rodar(modelo)
    assert r.verdes == 1 and r.mistas == [564] and r.dar == []
    ws = openpyxl.load_workbook(r.saida).active
    assert ws["G23"].value is None and ws["G24"].value == 6190


def test_np_mista_com_varios_recolhedores_para(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(564, 2026, "99000001000100", 21907, None),
                            Lancamento(564, 2026, "99000002000100", 11591, None, indice=1)]
    siafi["deducoes"] = {0: [Deducao(None, "99000001000100", 21907),
                             Deducao("6190", "99000001000100", 5000), Deducao("6190", "99000002000100", 6591)]}
    with pytest.raises(ParouNoSiafi, match="DAR"):
        _rodar(modelo)


def test_resumo_lista_as_nps_de_dar(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None)]
    siafi["deducoes"] = {0: [Deducao(None, CNPJ, 8853)]}
    assert "DAR" in conferir.formatar_resumo(_rodar(modelo))


def test_reinf_le_um_predoc_por_natureza_e_grava_a_aba(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None)]
    siafi["deducoes"] = {0: [Deducao("6190", CNPJ, 8853, "17002", 0)]}
    siafi["predocs"] = {0: Predoc("DESCRICAO DA NE", [PredocLinha(CNPJ, 175000, 8853)])}
    r = _rodar(modelo)
    assert [c for c in siafi["chamadas"] if c == "fechar_predoc" or (isinstance(c, tuple) and c[0] == "predoc")] == [("predoc", 0), "fechar_predoc"]
    assert siafi["chamadas"].index("fechar_predoc") < siafi["chamadas"].index("voltar")
    ws = openpyxl.load_workbook(r.saida)["Reinf"]
    assert [c.value for c in ws[1]][:3] == ["NP", "CNPJ", "Natureza de rendimento"]
    assert [c.value for c in ws[2]] == [552, CNPJ, "17002", "26/08/2026", "DESCRICAO DA NE", 1750.0, 88.53, "teste"]
    assert (r.reinf, r.sem_reinf) == (1, [])
    assert "Pagamentos gravados na aba Reinf: 1" in conferir.formatar_resumo(r)


def test_reinf_duas_naturezas_na_mesma_np_geram_dois_pre_docs(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None)]
    siafi["deducoes"] = {0: [Deducao("6190", CNPJ, 5000, "17099", 0), Deducao("6147", CNPJ, 3853, "17002", 1)]}
    siafi["predocs"] = {0: Predoc("A", [PredocLinha(CNPJ, 100000, 5000)]), 1: Predoc("B", [PredocLinha(CNPJ, 80000, 3853)])}
    r = _rodar(modelo)
    ws = openpyxl.load_workbook(r.saida)["Reinf"]
    assert [(c[2].value, c[4].value) for c in ws.iter_rows(min_row=2)] == [("17099", "A"), ("17002", "B")]


def test_reinf_np_que_diverge_nao_entra_na_aba(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 1, None)]  # valor diferente da planilha
    siafi["deducoes"] = {0: [Deducao("6190", CNPJ, 1, "17002", 0)]}
    siafi["predocs"] = {0: Predoc("A", [PredocLinha(CNPJ, 10, 1)])}
    r = _rodar(modelo)
    assert "Reinf" not in openpyxl.load_workbook(r.saida).sheetnames
    assert (r.reinf, r.sem_reinf) == (0, [552])


def test_reinf_erro_no_predoc_nao_grava_planilha(modelo, siafi, monkeypatch):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None)]
    siafi["deducoes"] = {0: [Deducao("6190", CNPJ, 8853, "17002", 0)]}
    def falha(page, sel, indice):
        raise ParouNoSiafi("Documento Hábil", "abrir o Pré-Doc", "sem botão")
    monkeypatch.setattr(conferir, "abrir_predoc", falha)
    with pytest.raises(ParouNoSiafi):
        _rodar(modelo)
    assert not list(modelo.parent.glob("* - conferido*"))


def test_reinf_aba_ja_existente_para(modelo, siafi):
    wb = openpyxl.load_workbook(modelo)
    wb.create_sheet("Reinf")
    wb.save(modelo)
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None)]
    siafi["deducoes"] = {0: [Deducao("6190", CNPJ, 8853, "17002", 0)]}
    siafi["predocs"] = {0: Predoc("A", [PredocLinha(CNPJ, 10, 8853)])}
    with pytest.raises(conferir.ErroPlanilha, match="Reinf"):
        _rodar(modelo)


def test_erro_na_leitura_da_np_diz_qual_np(modelo, siafi, monkeypatch):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None)]
    def falha(page, sel):
        raise ParouNoSiafi("Documento Hábil", "ler a aba Dedução", "A Natureza está em formato inesperado: 'X'")
    monkeypatch.setattr(conferir, "ler_deducoes", falha)
    with pytest.raises(ParouNoSiafi, match=r"NP 552: A Natureza .* 'X'"):
        _rodar(modelo)


def test_natureza_corrigida_aparece_no_resumo_e_a_aba_usa_a_normalizada(modelo, siafi):
    siafi["lancamentos"] = [Lancamento(552, 2026, CNPJ, 8853, None)]
    siafi["deducoes"] = {0: [Deducao("6190", CNPJ, 8853, "17002", 0, "170002")]}
    siafi["predocs"] = {0: Predoc("A", [PredocLinha(CNPJ, 175000, 8853)])}
    r = _rodar(modelo)
    assert r.naturezas_corrigidas == ["NP 552: 170002 -> 17002"]
    assert openpyxl.load_workbook(r.saida)["Reinf"]["C2"].value == "17002"
    assert "NP 552: 170002 -> 17002" in conferir.formatar_resumo(r)
