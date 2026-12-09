import pytest

from siafi_core.erros import ParouNoSiafi
from siafi_core.seletores import carregar_seletores
from siafi_core.telas.documento_habil import (
    Deducao, Predoc, PredocLinha, abrir_aba_deducao, abrir_predoc, fechar_predoc, ler_data_emissao, ler_deducoes,
    ler_predoc, voltar)
from siafi_core.telas.gercomp import abrir_np
from tests.conftest import HTML

SEL = carregar_seletores()


def test_light(page):
    page.goto((HTML / "gercomp-light-exemplo.html").as_uri())
    assert ler_deducoes(page, SEL) == [
        Deducao("6190", "99000003000100", 44113, "17099", 0),
        Deducao("6147", "99000003000100", 32433, "17002", 1),
    ]


def test_cedae(page):
    page.goto((HTML / "gercomp-cedae-exemplo.html").as_uri())
    assert ler_deducoes(page, SEL) == [
        Deducao("6190", "99000001000100", 367165, "17028", 0),
        Deducao("6190", "99000002000100", 257586, "17028", 1),
    ]


def test_sem_aba_deducao_para(page):
    page.set_content("<html><body>sem dedução</body></html>")
    with pytest.raises(ParouNoSiafi):
        ler_deducoes(page, SEL)


def test_rotulo_inesperado_para(page):
    p = "form_manterDocumentoHabil:listaDeducao:0:"
    page.set_content(
        f'<span id="{p}campoInscricaoA_deducao_rotulo">Outro campo</span>'
        f'<span id="{p}campoInscricaoA_deducao_output">1234</span>'
    )
    with pytest.raises(ParouNoSiafi, match="Outro campo"):
        ler_deducoes(page, SEL)


_LINK = "formComp:tabelaResultadoPesquisa:0:tabelaDadosCompromissos:{i}:linkNumeroDocHabil"


def test_abrir_np_clica_o_link_do_indice(page):
    links = "".join(
        f'<a id="{_LINK.format(i=i)}" onclick="window.aberto={i};document.body.insertAdjacentHTML('
        f"'beforeend','<input id=\\'form_manterDocumentoHabil:btnRetornarConsulta\\'>')\">160777/2026NP00055{i}</a>"
        for i in range(2)
    )
    page.set_content(links)
    abrir_np(page, 1, SEL, np=551, ano=2026)
    assert page.evaluate("window.aberto") == 1


def test_abrir_np_inexistente_para(page):
    page.set_content("<html></html>")
    with pytest.raises(ParouNoSiafi):
        abrir_np(page, 0, SEL, np=1, ano=2026)


def test_voltar_clica_retornar_e_espera_a_lista(page):
    page.set_content(
        '<input type="button" id="form_manterDocumentoHabil:btnRetornarConsulta" '
        "onclick=\"document.body.insertAdjacentHTML('beforeend','<table id=\\'formComp:tabelaResultadoPesquisa\\'></table>')\">"
    )
    voltar(page, SEL)
    assert page.locator('[id="formComp:tabelaResultadoPesquisa"]').count() == 1


def test_abrir_np_para_se_a_lista_mudou_de_ordem(page):
    page.set_content(f'<a id="{_LINK.format(i=0)}" onclick="window.aberto=0">160777/2026NP000552</a>')
    with pytest.raises(ParouNoSiafi, match="lista"):
        abrir_np(page, 0, SEL, np=999, ano=2026)
    assert page.evaluate("window.aberto") is None


_ABA = "form_manterDocumentoHabil:abaDeducaoId"
_LISTA = "form_manterDocumentoHabil:listaDeducao:0:campoInscricaoA_deducao_output"


def _dh(js_clique, atributos="", valor="Dedução"):
    return (f'<input type="button" id="{_ABA}" value="{valor}" {atributos} '
            f'onclick="window.cliques=(window.cliques||0)+1;{js_clique}">')


def test_seletores_da_aba_deducao():
    assert "aba_deducao" in SEL and "deducao_carregada" in SEL


def test_abrir_aba_deducao_clica_e_espera_o_painel(page):
    mostrar = ("setTimeout(()=>document.body.insertAdjacentHTML('beforeend',"
               f"'<span id=\\'{_LISTA}\\'>6190</span>'),150)")
    page.set_content(_dh(mostrar))
    abrir_aba_deducao(page, SEL)
    assert page.evaluate("window.cliques") == 1
    assert page.locator(f'[id="{_LISTA}"]').count() == 1


def test_aba_deducao_ja_selecionada_nao_e_clicada(page):
    page.set_content(_dh("", atributos="disabled") + f'<span id="{_LISTA}">6190</span>')
    abrir_aba_deducao(page, SEL)
    assert page.evaluate("window.cliques") is None


def test_aba_deducao_com_texto_diferente_nao_e_clicada(page):
    page.set_content(_dh("", valor="Resumo"))
    with pytest.raises(ParouNoSiafi, match="Dedução"):
        abrir_aba_deducao(page, SEL)
    assert page.evaluate("window.cliques") is None


def test_np_sem_a_aba_deducao_para(page):
    page.set_content("<html><body>sem aba</body></html>")
    with pytest.raises(ParouNoSiafi, match="aba Dedução"):
        abrir_aba_deducao(page, SEL)


def test_aba_deducao_com_mensagem_do_siafi_para(page):
    erro = ("document.body.insertAdjacentHTML('beforeend','<div id=\\'mensagens\\'><span class=\\'rich-messages-label\\'>"
            "Sem permissao</span></div>')")
    page.set_content(_dh(erro))
    with pytest.raises(ParouNoSiafi, match="Sem permissao"):
        abrir_aba_deducao(page, SEL)


def test_aba_deducao_na_tela_real_salva_ja_esta_aberta(page):
    page.goto((HTML / "gercomp-cedae-exemplo.html").as_uri())
    abrir_aba_deducao(page, SEL)  # no HTML salvo o botão já está selecionado/desabilitado: não clica
    assert len(ler_deducoes(page, SEL)) == 2


_DED0 = "form_manterDocumentoHabil:listaDeducao:0:"


def _dar(recolhedor=True):
    tabela = (f'<span id="{_DED0}deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_recolhedor_outputText">99000009000100</span>'
              f'<span id="{_DED0}deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_valor_recolhimento_output">150,00</span>'
              if recolhedor else "")
    return (f'<span id="{_DED0}campoInscricaoA_deducao_rotulo">Código do Município</span>'
            f'<span id="{_DED0}campoInscricaoA_deducao_output">7107</span>' + tabela)


def test_dar_nao_tem_codigo_de_recolhimento(page):
    page.set_content(_dar())
    assert ler_deducoes(page, SEL) == [Deducao(None, "99000009000100", 15000)]


def test_dar_sem_tabela_de_recolhedores_devolve_uma_deducao_vazia(page):
    page.set_content(_dar(recolhedor=False))
    assert ler_deducoes(page, SEL) == [Deducao(None, "", 0)]


def test_natureza_em_formato_inesperado_para(page):
    p = "form_manterDocumentoHabil:listaDeducao:0:"
    page.set_content(
        f'<span id="{p}campoInscricaoA_deducao_rotulo">Código de Recolhimento DARF</span>'
        f'<span id="{p}campoInscricaoA_deducao_output">6190</span>'
        f'<span id="{p}campoInscricaoB_deducao_rotulo">Natureza de Rendimento (1XXXX)</span>'
        f'<span id="{p}campoInscricaoB_deducao_output">ABC</span>'
        f'<span id="{p}deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_recolhedor_outputText">99000003000100</span>'
        f'<span id="{p}deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_valor_recolhimento_output">1,00</span>'
    )
    with pytest.raises(ParouNoSiafi, match=r"dedução 1 .*'ABC'"):
        ler_deducoes(page, SEL)


def test_ler_data_emissao(page):
    page.goto((HTML / "condh-deducao-abas.html").as_uri())
    assert ler_data_emissao(page, SEL) == "26/08/2026"


def test_ler_data_emissao_ausente_para(page):
    page.set_content("<html></html>")
    with pytest.raises(ParouNoSiafi, match="emissão"):
        ler_data_emissao(page, SEL)


def test_ler_predoc_do_html_real(page):
    page.goto((HTML / "predoc_deducao.html").as_uri())
    predoc = ler_predoc(page, SEL)
    assert predoc.observacao == "DESCRICAO DA NE"
    assert predoc.linhas == [PredocLinha("44555666000177", 875455, 51214)]


def _modal(linhas="", obs="OBS DO PREDOC"):
    return (
        '<input type="button" id="form_manterDocumentoHabil:listaDeducao:1:btnPredoc" '
        "onclick=\"document.getElementById('m').style.display='block'\">"
        '<div id="m" style="display:none"><table id="form_manterDocumentoHabil:lista_PredocDARF">'
        f'<tbody id="form_manterDocumentoHabil:lista_PredocDARF:tb">{linhas}</tbody></table>'
        f'<textarea id="form_manterDocumentoHabil:observacaoPredoc">{obs}</textarea>'
        '<input type="button" id="form_manterDocumentoHabil:btnRetornarPredoc" '
        "onclick=\"document.getElementById('m').style.display='none'\"></div>"
    )


_LINHA = ("<tr><td>1</td><td>11222333000181</td><td>1.000,00</td><td>15,00</td><td>0,00</td><td>0,00</td>"
          "<td>15,00</td></tr>")


def test_abrir_ler_e_fechar_predoc(page):
    page.set_content(_modal(_LINHA))
    abrir_predoc(page, SEL, 1)
    assert ler_predoc(page, SEL) == Predoc("OBS DO PREDOC", [PredocLinha("11222333000181", 100000, 1500)])
    fechar_predoc(page, SEL)
    assert not page.locator('[id="form_manterDocumentoHabil:lista_PredocDARF"]').is_visible()


def test_predoc_sem_botao_para(page):
    page.set_content("<html></html>")
    with pytest.raises(ParouNoSiafi, match="Pré-Doc"):
        abrir_predoc(page, SEL, 0)


def test_predoc_sem_linhas_para(page):
    page.set_content(_modal(""))
    with pytest.raises(ParouNoSiafi, match="nenhuma linha"):
        ler_predoc(page, SEL)


def test_predoc_com_coluna_a_menos_para(page):
    page.set_content(_modal("<tr><td>1</td><td>11222333000181</td><td>1,00</td></tr>"))
    with pytest.raises(ParouNoSiafi, match="formato inesperado"):
        ler_predoc(page, SEL)


def test_predoc_sem_observacao_para(page):
    page.set_content(_modal(_LINHA, obs=""))
    with pytest.raises(ParouNoSiafi, match="Observação"):
        ler_predoc(page, SEL)


def _dedução_com_natureza(natureza):
    p = "form_manterDocumentoHabil:listaDeducao:0:"
    return (
        f'<span id="{p}campoInscricaoA_deducao_rotulo">Código de Recolhimento DARF</span>'
        f'<span id="{p}campoInscricaoA_deducao_output">6190</span>'
        f'<span id="{p}campoInscricaoB_deducao_rotulo">Natureza de Rendimento (1XXXX)</span>'
        f'<span id="{p}campoInscricaoB_deducao_output">{natureza}</span>'
        f'<span id="{p}deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_recolhedor_outputText">99000003000100</span>'
        f'<span id="{p}deducao_tabela_recolhimentos:0:deducao_tabela_recolhimentos_valor_recolhimento_output">1,00</span>'
    )


def test_natureza_com_um_zero_a_mais_e_normalizada_e_guarda_o_original(page):
    page.set_content(_dedução_com_natureza("170002"))
    [d] = ler_deducoes(page, SEL)
    assert (d.natureza, d.natureza_original) == ("17002", "170002")


def test_natureza_correta_nao_tem_original(page):
    page.set_content(_dedução_com_natureza("17002"))
    [d] = ler_deducoes(page, SEL)
    assert (d.natureza, d.natureza_original) == ("17002", None)


def test_natureza_de_seis_digitos_ambigua_para(page):
    page.set_content(_dedução_com_natureza("170020"))  # tirar o 1º ou o 2º zero dá códigos diferentes
    with pytest.raises(ParouNoSiafi, match="170020"):
        ler_deducoes(page, SEL)


@pytest.mark.parametrize("rotulo", ["Código de Receita", "Código da Receita"])  # o real é "de"
def test_dar_com_codigo_da_receita_no_campo_b_nao_tem_natureza_e_nao_para(page, rotulo):
    p = "form_manterDocumentoHabil:listaDeducao:0:"
    page.set_content(
        f'<span id="{p}campoInscricaoA_deducao_rotulo">Código do Município</span>'
        f'<span id="{p}campoInscricaoA_deducao_output">6001</span>'
        f'<span id="{p}campoInscricaoB_deducao_rotulo">{rotulo}</span>'
        f'<span id="{p}campoInscricaoB_deducao_output">12345</span>'
    )
    [d] = ler_deducoes(page, SEL)
    assert (d.codigo, d.natureza, d.natureza_original) == (None, None, None)
