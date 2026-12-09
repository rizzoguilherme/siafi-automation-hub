import re
from datetime import date
from pathlib import Path

import pytest

from darf_impostos import preencher
from siafi_core.erros import ParouNoSiafi
from siafi_core.telas import condh, incdh, predoc_darf
from siafi_core.telas import principal_sem_orcamento as pso
from siafi_core.telas.condh import NpCondh

HOJE = date(2026, 10, 14)
SEL = {}  # as telas são simuladas: nenhum seletor é lido


class FakeIO:
    def __init__(self, respostas=(True,)):
        self.textos, self.respostas = [], list(respostas)

    def avisar(self, texto):
        self.textos.append(texto)

    def esperar(self, texto):
        self.textos.append(texto)

    def confirmar(self, texto):
        self.textos.append(texto)
        return self.respostas.pop(0)


@pytest.fixture
def telas(monkeypatch):
    """Substitui cada função de tela por uma que anota a chamada; devolve a lista de chamadas e o estado."""
    chamadas, estado = [], {"situacoes": 1, "total_pso": None, "item_ok": True, "valor_doc": 302010, "parcial": True, "origens": [NpCondh(300, 2026, 5000, 1, 0)]}

    def anota(modulo, nome, retorno=None):
        def falsa(page, sel, *args, **kwargs):
            chamadas.append((nome, args))
            return retorno() if callable(retorno) else retorno
        monkeypatch.setattr(modulo, nome, falsa)

    anota(condh, "buscar_nps_do_credor", lambda: estado["origens"])
    for nome in ("abrir_incdh_limpo", "copiar_de", "conferir_sem_linha_de_origem", "preencher_basicos", "abrir_aba_pagamento"):
        anota(incdh, nome)
    anota(incdh, "ler_valor_documento", lambda: estado["valor_doc"])
    anota(incdh, "ler_ug_emitente", "160777")
    anota(incdh, "preencher_dados_pagamento", lambda: [])
    for nome in ("abrir_aba_pso", "limpar_tela", "informar_situacao", "incluir_item"):
        anota(pso, nome)
    anota(pso, "contar_situacoes", lambda: estado["situacoes"])
    anota(pso, "item_confere", lambda: estado["item_ok"])
    monkeypatch.setattr(pso, "forma_da_area", lambda page, sel: "FORMA 9999")

    def ler_total(page, sel):
        chamadas.append(("ler_total", ()))
        if estado["total_pso"] is not None:
            return estado["total_pso"]
        return sum([100010, 200020, 330, 440, 550, 660][:sum(1 for c in chamadas if c[0] == "item_confere")])
    monkeypatch.setattr(pso, "ler_total", ler_total)

    anota(predoc_darf, "abrir_predoc")
    anota(predoc_darf, "preencher_predoc")

    def ler_predoc(page, sel):
        _, (obs, periodo, doc_n, barras) = next(c for c in reversed(chamadas) if c[0] == "preencher_predoc")
        return predoc_darf.PredocLido(obs, periodo, "VINCULACAO_PAGAMENTO", doc_n, barras)
    monkeypatch.setattr(predoc_darf, "ler_predoc", ler_predoc)
    return chamadas, estado


def _nomes(chamadas):
    return [c[0] for c in chamadas]


def test_fluxo_feliz_chama_as_telas_na_ordem_do_spec(pdf_guia, telas):
    chamadas, _ = telas
    io = FakeIO()
    preencher.executar(None, pdf_guia(), HOJE, io, SEL)
    assert _nomes(chamadas) == (
        ["buscar_nps_do_credor", "abrir_incdh_limpo", "copiar_de", "conferir_sem_linha_de_origem", "preencher_basicos",
         "ler_valor_documento", "abrir_aba_pso", "contar_situacoes", "limpar_tela", "informar_situacao"]
        + ["incluir_item", "item_confere", "ler_total"] * 6
        + ["ler_total", "abrir_aba_pagamento", "ler_ug_emitente", "preencher_dados_pagamento", "abrir_predoc",
           "preencher_predoc"])
    assert [c[1][:1] for c in chamadas if c[0] == "incluir_item"] == [(0,), (1,), (2,), (3,), (4,), (5,)]
    assert dict(chamadas)["copiar_de"] == (300,)
    assert io.textos[0].startswith("Antes de eu começar")


def test_usuario_recusa_a_origem_e_usa_a_proxima(pdf_guia, telas):
    chamadas, estado = telas
    estado["origens"] = [NpCondh(300, 2026, 5000, 1, 0), NpCondh(250, 2026, 4000, 1, 1)]
    preencher.executar(None, pdf_guia(), HOJE, FakeIO([False, True]), SEL)
    assert dict(chamadas)["copiar_de"] == (250,)


def test_todas_as_origens_recusadas_para(pdf_guia, telas):
    chamadas, _ = telas
    with pytest.raises(ParouNoSiafi, match="Nenhuma NP"):
        preencher.executar(None, pdf_guia(), HOJE, FakeIO([False]), SEL)
    assert "abrir_incdh_limpo" not in _nomes(chamadas)


def test_copia_com_mais_de_uma_situacao_para_antes_de_limpar_a_tela(pdf_guia, telas):
    chamadas, estado = telas
    estado["situacoes"] = 2
    with pytest.raises(ParouNoSiafi, match="trouxe 2 situações"):
        preencher.executar(None, pdf_guia(), HOJE, FakeIO(), SEL)
    assert "limpar_tela" not in _nomes(chamadas)


def test_total_do_pso_diferente_para(pdf_guia, telas):
    chamadas, estado = telas
    estado["total_pso"] = 1
    with pytest.raises(ParouNoSiafi, match="total do Principal Sem Orçamento"):
        preencher.executar(None, pdf_guia(), HOJE, FakeIO(), SEL)
    assert "abrir_aba_pagamento" not in _nomes(chamadas)


def test_item_que_nao_confere_na_tela_para(pdf_guia, telas):
    chamadas, estado = telas
    estado["item_ok"] = False
    with pytest.raises(ParouNoSiafi, match="item 1.*FORMA 9999"):
        preencher.executar(None, pdf_guia(), HOJE, FakeIO(), SEL)
    assert _nomes(chamadas).count("incluir_item") == 1


def test_valor_do_documento_diferente_para(pdf_guia, telas):
    chamadas, estado = telas
    estado["valor_doc"] = 5
    with pytest.raises(ParouNoSiafi, match="Valor do Documento"):
        preencher.executar(None, pdf_guia(), HOJE, FakeIO(), SEL)
    assert "abrir_aba_pso" not in _nomes(chamadas)


def test_rascunho_aberto_no_inicio_para_com_orientacao(pdf_guia, telas, monkeypatch):
    chamadas, _ = telas

    def rascunho(page, sel, **kw):
        raise ParouNoSiafi("incdh", "abrir o incdh", "Já existe um rascunho aberto. Descarte-o à mão no SIAFI (Descartar)")
    monkeypatch.setattr(incdh, "abrir_incdh_limpo", rascunho)
    with pytest.raises(ParouNoSiafi, match="Descarte"):
        preencher.executar(None, pdf_guia(), HOJE, FakeIO(), SEL)
    assert "copiar_de" not in _nomes(chamadas)


def test_pdf_ruim_para_antes_de_tocar_no_siafi(pdf_guia, telas):
    from darf_impostos.guia_pdf import ErroGuia
    chamadas, _ = telas
    with pytest.raises(ErroGuia, match="soma dos códigos"):
        preencher.executar(None, pdf_guia(total="3.020,11"), HOJE, FakeIO(), SEL)
    assert chamadas == []


def test_resumo_final_mostra_doc_n_total_codigos_e_vencimento(pdf_guia):
    from darf_impostos.guia_pdf import ler_guia
    texto = preencher.resumo_final(ler_guia(pdf_guia(), HOJE))
    for trecho in ("07991234500000012", "3.020,10", "6147 R$ 1.000,10", "8739 R$ 6,60", "20/10/2026"):
        assert trecho in texto


def test_nunca_chama_verificar_consistencia_nem_registrar():
    raiz = Path(preencher.__file__).parents[1]
    fontes = list((raiz / "darf_impostos").glob("*.py")) + [raiz / "siafi_core" / "telas" / n
                                                           for n in ("incdh.py", "principal_sem_orcamento.py", "predoc_darf.py", "condh.py")]
    for fonte in fontes:
        codigo = fonte.read_text(encoding="utf-8")
        codigo = re.sub(r'""".*?"""', "", codigo, flags=re.S)
        codigo = "\n".join(l for l in codigo.splitlines() if not l.lstrip().startswith("#"))
        for proibido in ("btnVerificarConsistencia", "btnRegistrar", "painel_cancelar", "btnConfirmarTrocaTipoDARF"):
            assert proibido not in codigo, (fonte.name, proibido)


def test_ano_de_origem_pode_ser_o_anterior(pdf_guia, telas, monkeypatch):
    anos = []
    monkeypatch.setattr(condh, "buscar_nps_do_credor", lambda page, sel, credor, ano: anos.append(ano) or [NpCondh(300, ano, 5000, 1, 0)])
    preencher.executar(None, pdf_guia(), HOJE, FakeIO(), SEL, ano_origem=2025)
    assert anos == [2025]


def test_erro_inesperado_vira_parou_sem_traceback(pdf_guia, monkeypatch, capsys):
    monkeypatch.setattr(preencher, "executar", lambda *a, **k: (_ for _ in ()).throw(RuntimeError("x")))
    import playwright.sync_api as pw_api

    class Falso:
        def __enter__(self): return object()
        def __exit__(self, *a): return False
    monkeypatch.setattr(pw_api, "sync_playwright", lambda: Falso())
    import siafi_core.conexao as conexao
    monkeypatch.setattr(conexao, "conectar", lambda pw, porta: None)
    assert preencher.main([str(pdf_guia())]) == 1
    assert "Erro inesperado (RuntimeError)" in capsys.readouterr().out
