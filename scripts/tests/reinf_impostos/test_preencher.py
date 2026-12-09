import pytest

from reinf_impostos import preencher
from reinf_impostos.planilha import Beneficiario, Natureza, Pagamento
from siafi_core.erros import ParouNoSiafi
from siafi_core.telas import receita, reinf
from siafi_core.telas.reinf import LinhaTotalizador

BTL = "12345678000195"
A = "11111111000111"


def _pag(np=1, base=100000, ret=1500, data="26/08/2026"):
    return Pagamento(np, data, f"OBS {np}", base, ret)


def _benef(cnpj=A, *naturezas):
    return Beneficiario(cnpj, list(naturezas) or [Natureza("17002", [_pag()])])


def test_periodo_valido_e_invalido():
    assert preencher.validar_periodo("09/2026") == "09/2026"
    for ruim in ("9/2026", "13/2026", "2026-09", ""):
        with pytest.raises(Exception, match="MM/AAAA"):
            preencher.validar_periodo(ruim)


def test_resumo_do_plano_nao_mostra_cnpj_nem_valor_e_avisa_data_fora_do_periodo():
    bs = [_benef(A, Natureza("17002", [_pag(1), _pag(2, data="03/10/2026")]), Natureza("17099", [_pag(3)]))]
    texto = preencher.resumo_do_plano(bs, "08/2026")
    assert "Detalhamentos de pagamento: 3" in texto and "17002, 17099" in texto
    assert "NPs com data de emissão fora do período 08/2026: 2" in texto
    assert A not in texto and "1000" not in texto


def _lido(periodo="09/2026", cnpj=A, linhas=None):
    return periodo, cnpj, linhas if linhas is not None else [LinhaTotalizador("17002", "6190", 100000, 1500)]


def test_totalizador_que_confere():
    assert preencher.comparar_totalizador(_benef(), "09/2026", _lido()) == []


def test_totalizador_soma_linhas_de_codigos_de_receita_diferentes_da_mesma_natureza():
    linhas = [LinhaTotalizador("17002", "6190", 60000, 900), LinhaTotalizador("17002", "6147", 40000, 600)]
    assert preencher.comparar_totalizador(_benef(), "09/2026", _lido(linhas=linhas)) == []


@pytest.mark.parametrize("lido,trecho", [
    (_lido(periodo="08/2026"), "período"),
    (_lido(cnpj="22222222000122"), "beneficiário"),
    (_lido(linhas=[LinhaTotalizador("17002", "6190", 100001, 1500)]), "17002"),
    (_lido(linhas=[LinhaTotalizador("17002", "6190", 100000, 1499)]), "17002"),
    (_lido(linhas=[LinhaTotalizador("17099", "6190", 100000, 1500)]), "17099"),
])
def test_totalizador_que_diverge(lido, trecho):
    problemas = preencher.comparar_totalizador(_benef(), "09/2026", lido)
    assert problemas and any(trecho in p for p in problemas)


# --- fluxo completo com as telas simuladas ---
class IO:
    def __init__(self, ordem):
        self.ordem, self.textos = ordem, []

    def avisar(self, texto):
        self.ordem.append("avisar")
        self.textos.append(texto)

    def esperar(self, texto):
        self.ordem.append("esperar:" + texto[:25])


@pytest.fixture
def fluxo(monkeypatch, tmp_path):
    ordem, estado = [], {"logado": True, "inconsistencias": 0, "totalizador": None}
    monkeypatch.setattr(preencher, "ler_aba_reinf", lambda c: [])
    monkeypatch.setattr(preencher, "agrupar", lambda *a: estado["beneficiarios"])
    monkeypatch.setattr(receita, "conectar_receita", lambda pw, sel, porta: ordem.append("conectar") or (None, "aba"))
    monkeypatch.setattr(receita, "esta_logado", lambda p, s: estado["logado"])
    def garantir(aba, sel):
        if not estado["logado"]:
            raise ParouNoSiafi("Receita Federal", "conferir o login", "Não vi a sessão iniciada na Receita")
        return aba

    monkeypatch.setattr(receita, "garantir_login", garantir)
    monkeypatch.setattr(receita, "trocar_representacao", lambda p, s, c, **kw: ordem.append("representar"))
    monkeypatch.setattr(receita, "abrir_reinf", lambda p, s, t: ordem.append("abrir_reinf") or "reinf")
    monkeypatch.setattr(receita, "conferir_boas_vindas", lambda p, s, c: ordem.append("boas_vindas"))
    monkeypatch.setattr(reinf, "abrir_inclusao_r4020", lambda p, s: ordem.append("r4020"))
    monkeypatch.setattr(reinf, "preencher_identificacao", lambda p, s, per, est, ben: ordem.append(("ident", per, est, ben)))
    monkeypatch.setattr(reinf, "incluir_natureza", lambda p, s, g, n: ordem.append(("natureza", g, n)))
    monkeypatch.setattr(reinf, "incluir_pagamento", lambda p, s, nat, d, partes, o: ordem.append(("pagamento", nat, partes, o)))
    monkeypatch.setattr(reinf, "ler_inconsistencias", lambda p: estado["inconsistencias"])
    monkeypatch.setattr(reinf, "esperar_totalizador", lambda p, s, t, **kw: ordem.append("espera_totalizador"))
    monkeypatch.setattr(reinf, "ler_totalizador", lambda p, s: estado["totalizador"].pop(0))
    monkeypatch.setattr(reinf, "incluir_novo_pagamento", lambda p, s: ordem.append("novo_pagamento"))
    return ordem, estado


def _rodar(fluxo_ordem):
    preencher.executar(None, None, "09/2026", BTL, 9222, IO(fluxo_ordem))


def test_fluxo_feliz_com_dois_beneficiarios(fluxo):
    ordem, estado = fluxo
    b1 = _benef(A, Natureza("17002", [_pag(1), _pag(2, 50000, 750)]), Natureza("17099", [_pag(3, 200, 3)]))
    b2 = _benef("22222222000122")
    estado["beneficiarios"] = [b1, b2]
    estado["totalizador"] = [
        ("09/2026", A, [LinhaTotalizador("17002", "6190", 150000, 2250), LinhaTotalizador("17099", "6147", 200, 3)]),
        ("09/2026", "22222222000122", [LinhaTotalizador("17002", "6190", 100000, 1500)]),
    ]
    _rodar(ordem)
    assert ordem[0].startswith("esperar:Confere") or ordem[0] == "avisar"
    assert [o for o in ordem if isinstance(o, tuple)] == [
        ("ident", "09/2026", BTL, A), ("natureza", "17", "17002"), ("pagamento", "17002", [("AGREGADA", 100000, 1500)], "OBS 1"),
        ("pagamento", "17002", [("AGREGADA", 50000, 750)], "OBS 2"), ("natureza", "17", "17099"), ("pagamento", "17099", [("AGREGADA", 200, 3)], "OBS 3"),
        ("ident", "09/2026", BTL, "22222222000122"), ("natureza", "17", "17002"), ("pagamento", "17002", [("AGREGADA", 100000, 1500)], "OBS 1"),
    ]
    # o SERPRO só é pedido depois de o Reinf conferir; o novo pagamento só depois do totalizador do primeiro
    assert ordem.index("boas_vindas") < [i for i, o in enumerate(ordem) if str(o).startswith("esperar:O Reinf abriu")][0]
    assert ordem.index("espera_totalizador") < ordem.index("novo_pagamento") < ordem.index("r4020", ordem.index("novo_pagamento"))
    assert ordem.count("novo_pagamento") == 1  # não há "novo pagamento" depois do último


def test_para_se_o_reinf_aponta_inconsistencias_e_nao_pede_o_envio(fluxo):
    ordem, estado = fluxo
    estado["beneficiarios"], estado["inconsistencias"] = [_benef()], 2
    with pytest.raises(ParouNoSiafi, match="2 inconsistência"):
        _rodar(ordem)
    assert "espera_totalizador" not in ordem


def test_para_se_o_totalizador_diverge_e_nao_segue_para_o_proximo(fluxo):
    ordem, estado = fluxo
    estado["beneficiarios"] = [_benef(), _benef("22222222000122")]
    estado["totalizador"] = [("09/2026", A, [LinhaTotalizador("17002", "6190", 1, 1)])]
    with pytest.raises(ParouNoSiafi, match="17002"):
        _rodar(ordem)
    assert "novo_pagamento" not in ordem and ordem.count("r4020") == 1


def test_pede_login_se_nao_estiver_logado_e_para_se_continuar_sem_login(fluxo):
    ordem, estado = fluxo
    estado["beneficiarios"], estado["logado"] = [_benef()], False
    with pytest.raises(ParouNoSiafi, match="sessão"):
        _rodar(ordem)
    assert "representar" not in ordem


def test_natureza_fora_do_grupo_17_para_antes_de_preencher_a_natureza(fluxo):
    ordem, estado = fluxo
    estado["beneficiarios"] = [_benef(A, Natureza("12001", [_pag()]))]
    with pytest.raises(ParouNoSiafi, match="grupo 17"):
        _rodar(ordem)
    assert not any(isinstance(o, tuple) and o[0] == "natureza" for o in ordem)


def test_correios_separa_impostos_em_um_quadro_por_np_e_resumo_avisa(fluxo):
    ordem, estado = fluxo
    b = _benef(A, Natureza("17006", [Pagamento(7, "26/08/2026", "RETENCAO CSLL", 100000, 100, "CSLL"),
                                      Pagamento(7, "26/08/2026", "RETENCAO PIS/PASEP", 100000, 65, "PIS")]))
    estado["beneficiarios"] = [b]
    estado["totalizador"] = [("09/2026", A, [LinhaTotalizador("17006", "5979", 100000, 100), LinhaTotalizador("17006", "5990", 100000, 65)])]
    preencher.executar(None, None, "09/2026", BTL, 9222, io := IO(ordem))
    pagamentos = [o for o in ordem if isinstance(o, tuple) and o[0] == "pagamento"]
    assert pagamentos == [("pagamento", "17006", [("CSLL", 100000, 100), ("PIS", 100000, 65)], "RETENCAO CSLL / RETENCAO PIS/PASEP")]
    assert "NPs com impostos em campos separados (lidos da Observação): 7" in io.textos[0]


def test_comecar_no_pula_os_ja_enviados_e_o_resumo_avisa(fluxo):
    ordem, estado = fluxo
    estado["beneficiarios"] = [_benef(), _benef("22222222000122"), _benef("33333333000133")]
    estado["totalizador"] = [("09/2026", "33333333000133", [LinhaTotalizador("17002", "6190", 100000, 1500)])]
    io = IO(ordem)
    preencher.executar(None, None, "09/2026", BTL, 9222, io, comecar_no=3)
    assert [o for o in ordem if isinstance(o, tuple) and o[0] == "ident"] == [("ident", "09/2026", BTL, "33333333000133")]
    assert "COMEÇANDO NO BENEFICIÁRIO 3" in io.textos[0] and "PULADOS" in io.textos[0]


def test_comecar_no_fora_da_faixa_para(fluxo):
    ordem, estado = fluxo
    estado["beneficiarios"] = [_benef()]
    with pytest.raises(Exception, match="entre 1 e 1"):
        preencher.executar(None, None, "09/2026", BTL, 9222, IO(ordem), comecar_no=2)


def test_falha_no_preenchimento_do_terceiro_diz_para_recomecar_nele_sem_repetir_os_enviados(fluxo, monkeypatch):
    ordem, estado = fluxo
    estado["beneficiarios"] = [_benef(), _benef("22222222000122"), _benef("33333333000133")]
    estado["totalizador"] = [("09/2026", A, [LinhaTotalizador("17002", "6190", 100000, 1500)]),
                             ("09/2026", "22222222000122", [LinhaTotalizador("17002", "6190", 100000, 1500)])]
    chamadas = []

    def abrir(p, s):
        chamadas.append(1)
        if len(chamadas) == 3:
            raise ParouNoSiafi("EFD-Reinf", "abrir Incluir pagamento/crédito", "Não consegui clicar")
        ordem.append("r4020")

    monkeypatch.setattr(reinf, "abrir_inclusao_r4020", abrir)
    with pytest.raises(ParouNoSiafi, match=r"NÃO foi enviado.*--comecar-no 3"):
        _rodar(ordem)


def test_falha_depois_do_aviso_de_envio_diz_que_pode_ter_sido_enviado(fluxo, monkeypatch):
    ordem, estado = fluxo
    estado["beneficiarios"] = [_benef(), _benef("22222222000122")]
    monkeypatch.setattr(reinf, "esperar_totalizador", lambda p, s, t, **kw: (_ for _ in ()).throw(
        ParouNoSiafi("EFD-Reinf", "aguardar o envio", "O totalizador não apareceu a tempo")))
    with pytest.raises(ParouNoSiafi, match=r"pode já ter sido enviado.*--comecar-no 2.*--comecar-no 1"):
        _rodar(ordem)
