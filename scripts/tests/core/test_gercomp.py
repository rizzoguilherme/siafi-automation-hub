from datetime import date

import pytest

from siafi_core.calendario import Periodo
from siafi_core.erros import ParouNoSiafi
from siafi_core.seletores import carregar_seletores
from siafi_core.telas.gercomp import (
    abrir_np,
    ir_para_gercomp,
    ir_para_pagina,
    ler_todas_as_paginas,
    pagina_atual,
    total_de_paginas,
    ler_resultados,
    pesquisar,
    preencher_filtros,
)
from tests.conftest import HTML

SEL = carregar_seletores()
PAGAMENTO = Periodo(date(2026, 9, 1), date(2027, 11, 30))
VENCIMENTO = Periodo(date(2026, 10, 1), date(2026, 10, 22))
FILTROS = dict(status="REALIZADO", tipo_compromisso="DEDUCAO", agrupamento="FAVORECIDO_RECOLHEDOR",
               pagamento=PAGAMENTO, vencimento=VENCIMENTO)


def _valor(page, id_):
    return page.locator(f'[id="{id_}"]').input_value()


def test_seletores_no_toml():
    for chave in ("menu_comando", "menu_botao_ir", "botao_pesquisar", "combo_status", "combo_tipoCompromisso",
                  "combo_agrupamento", "data_pagamento_de", "data_pagamento_ate", "data_vencimento_de",
                  "data_vencimento_ate", "paginacao", "link_np", "celula_cnpj", "celula_valor", "mensagem_siafi"):
        assert chave in SEL, chave


def test_preencher_filtros(page):
    page.goto((HTML / "gercomp-preenchido.html").as_uri())
    preencher_filtros(page, SEL, **FILTROS)
    assert _valor(page, "formComp:combo_status") == "REALIZADO"
    assert _valor(page, "formComp:combo_tipoCompromisso") == "DEDUCAO"
    assert _valor(page, "formComp:combo_agrupamento") == "FAVORECIDO_RECOLHEDOR"
    assert _valor(page, "formComp:dataInicialPagamento_calendarInputDate") == "01/09/2026"
    assert _valor(page, "formComp:dataFinalPagamento_calendarInputDate") == "30/11/2027"
    assert _valor(page, "formComp:dataInicialVencimento_calendarInputDate") == "01/10/2026"
    assert _valor(page, "formComp:dataFinalVencimento_calendarInputDate") == "22/10/2026"


def test_ler_resultados(page):
    page.goto((HTML / "gercomp-resultado.html").as_uri())
    page.evaluate("document.querySelectorAll('[id^=\"formComp:dataScroller\"]').forEach(e => e.remove())")
    lancamentos = ler_resultados(page, SEL)
    assert len(lancamentos) == 10
    primeiro = lancamentos[0]
    assert (primeiro.np, primeiro.ano, primeiro.cnpj, primeiro.valor_centavos) == (552, 2026, "99000004000100", 8853)


def test_resultado_vazio_para(page):
    page.set_content("<html><body>nada aqui</body></html>")
    with pytest.raises(ParouNoSiafi):
        ler_resultados(page, SEL)


_BOTAO = ('<input type="button" id="formComp:botao_pesquisar" onclick="{js}">')


def test_pesquisar_clica_e_espera_a_tabela(page):
    js = "setTimeout(()=>{document.body.insertAdjacentHTML('beforeend','<table id=\\'formComp:tabelaResultadoPesquisa\\'></table>')},150)"
    page.set_content(_BOTAO.format(js=js))
    pesquisar(page, SEL)
    assert page.locator('[id="formComp:tabelaResultadoPesquisa"]').count() == 1


def test_pesquisar_com_mensagem_de_erro_para(page):
    js = ("document.body.insertAdjacentHTML('beforeend','<div id=\\'mensagens\\'><span class=\\'rich-messages-label\\'>"
          "Periodo invalido</span></div>')")
    page.set_content(_BOTAO.format(js=js))
    with pytest.raises(ParouNoSiafi, match="Periodo invalido"):
        pesquisar(page, SEL)


def test_pesquisar_sem_resposta_para(page):
    page.set_content(_BOTAO.format(js=""))
    with pytest.raises(ParouNoSiafi):
        pesquisar(page, SEL, timeout_ms=300)


def test_ir_para_gercomp_digita_o_comando(page):
    page.set_content(
        '<input id="frmMenu:acessoRapido">'
        '<input type="button" id="frmMenu:botaoAcessoRapidoVerificaTipoTransacao" '
        "onclick=\"window.cliques=(window.cliques||0)+1;document.body.insertAdjacentHTML('beforeend',"
        "'<input id=\\'formComp:botao_pesquisar\\'>')\">"
    )
    ir_para_gercomp(page, SEL)
    assert _valor(page, "frmMenu:acessoRapido") == "gercomp"
    assert page.evaluate("window.cliques") == 1


def test_total_de_paginas(page):
    page.goto((HTML / "gercomp-resultado.html").as_uri())
    assert total_de_paginas(page, SEL) == 3


def test_ler_resultados_traz_pagina_e_posicao_na_pagina(page):
    page.goto((HTML / "gercomp-resultado.html").as_uri())
    lancamentos = ler_resultados(page, SEL)
    assert [l.pagina for l in lancamentos] == [1] * 10
    assert [l.indice for l in lancamentos] == list(range(10))
    assert pagina_atual(page, SEL) == 1


def test_seletores_do_paginador():
    assert "pagina_primeira" in SEL and "pagina_proxima" in SEL


def test_sem_paginador_conta_como_uma_pagina(page):
    page.set_content("<html><body>sem paginador</body></html>")
    assert total_de_paginas(page, SEL) == 1


def test_pesquisar_espera_a_tabela_nova_e_nao_a_antiga(page):
    js = ("setTimeout(()=>{document.getElementById('formComp:tabelaResultadoPesquisa').remove();"
          "document.body.insertAdjacentHTML('beforeend','<table id=\\'formComp:tabelaResultadoPesquisa\\' data-novo=\\'1\\'></table>')},200)")
    page.set_content('<table id="formComp:tabelaResultadoPesquisa"></table>' + _BOTAO.format(js=js))
    pesquisar(page, SEL)
    assert page.locator("[data-novo]").count() == 1


def test_preencher_filtros_para_se_um_valor_nao_ficou(page):
    def opcoes(v):
        return f'<option value="{v}">{v}</option>'
    datas = "".join(f'<input id="formComp:{i}_calendarInputDate">'
                    for i in ("dataFinalPagamento", "dataInicialVencimento", "dataFinalVencimento"))
    page.set_content(
        f'<select id="formComp:combo_status">{opcoes("REALIZADO")}</select>'
        f'<select id="formComp:combo_tipoCompromisso">{opcoes("DEDUCAO")}</select>'
        f'<select id="formComp:combo_agrupamento">{opcoes("FAVORECIDO_RECOLHEDOR")}</select>'
        '<input id="formComp:dataInicialPagamento_calendarInputDate" oninput="this.value=\'\'">' + datas)
    with pytest.raises(ParouNoSiafi, match="não ficou"):
        preencher_filtros(page, SEL, **FILTROS)


_PAGINADO = """
<table id="formComp:dataScrollerCima_table"><tr>
  <td onclick="mover('first')">primeira</td>
  <td onclick="mover('next')">proxima</td>
  <td id="txt">página 1 de 3</td>
</tr></table>
<div id="lista"></div>
<script>
  window.pg = 1; window.aberto = null;
  const nps = {1: 552, 2: 553, 3: 554};
  function mostrar() {
    document.getElementById('txt').textContent = 'página ' + window.pg + ' de 3';
    const np = nps[window.pg];
    document.getElementById('lista').innerHTML =
      '<a id="formComp:tabelaResultadoPesquisa:0:tabelaDadosCompromissos:0:linkNumeroDocHabil" ' +
      'onclick="window.aberto=' + np + '">160777/2026NP000' + np + '</a>' +
      '<span id="formComp:tabelaResultadoPesquisa:0:tabelaDadosCompromissos:0:txtFavorecidoRecolhedor">99000004000100</span>' +
      '<span id="formComp:tabelaResultadoPesquisa:0:tabelaDadosCompromissos:0:txtValor">88,53</span>';
  }
  function mover(onde) {
    if (window.travado) return;
    setTimeout(() => { window.pg = onde === 'first' ? 1 : Math.min(3, window.pg + 1); mostrar(); }, 100);
  }
  mostrar();
</script>
"""


def test_ler_todas_as_paginas(page):
    page.set_content(_PAGINADO)
    lancamentos = ler_todas_as_paginas(page, SEL)
    assert [(l.np, l.pagina, l.indice) for l in lancamentos] == [(552, 1, 0), (553, 2, 0), (554, 3, 0)]


def test_ir_para_pagina_vai_e_volta(page):
    page.set_content(_PAGINADO)
    ir_para_pagina(page, SEL, 3)
    assert pagina_atual(page, SEL) == 3
    ir_para_pagina(page, SEL, 1)
    assert pagina_atual(page, SEL) == 1


def test_pagina_que_nao_muda_para(page):
    page.set_content(_PAGINADO)
    page.evaluate("window.travado = true")
    with pytest.raises(ParouNoSiafi, match="página"):
        ir_para_pagina(page, SEL, 2, timeout_ms=400)


def test_abrir_np_vai_para_a_pagina_da_np(page):
    page.set_content(_PAGINADO)
    with pytest.raises(ParouNoSiafi):  # depois do clique, espera o botão Retornar, que a página falsa não tem
        abrir_np(page, 0, SEL, np=553, ano=2026, pagina=2, timeout_ms=400)
    assert page.evaluate("window.aberto") == 553


_FILTROS_COM_AJAX = """<html><body>
<select id="formComp:combo_status" onchange="ajax()"><option value=""></option><option value="REALIZADO">R</option></select>
<select id="formComp:combo_tipoCompromisso"><option value=""></option><option value="DEDUCAO">D</option></select>
<select id="formComp:combo_agrupamento" onchange="ajax()"><option value=""></option><option value="FAVORECIDO_RECOLHEDOR">F</option></select>
<input id="formComp:dataInicialPagamento_calendarInputDate"><input id="formComp:dataFinalPagamento_calendarInputDate">
<input id="formComp:dataInicialVencimento_calendarInputDate"><input id="formComp:dataFinalVencimento_calendarInputDate">
<script>
  // Como o A4J do SIAFI: a resposta chega depois e redesenha a tela, apagando o Tipo do Compromisso.
  function ajax() { fetch('/ajax').then(() => { document.getElementById('formComp:combo_tipoCompromisso').value = ''; }); }
</script></body></html>"""


@pytest.fixture
def siafi_lento():
    import http.server
    import threading
    import time

    class Handler(http.server.BaseHTTPRequestHandler):
        def do_GET(self):
            if self.path == "/ajax":
                time.sleep(0.3)
                corpo, tipo = b"ok", "text/plain"
            else:
                corpo, tipo = _FILTROS_COM_AJAX.encode("utf-8"), "text/html; charset=utf-8"
            self.send_response(200)
            self.send_header("Content-Type", tipo)
            self.end_headers()
            self.wfile.write(corpo)

        def log_message(self, *a):
            pass

    srv = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    yield f"http://127.0.0.1:{srv.server_address[1]}/filtros.html"
    srv.shutdown()


def test_preencher_filtros_espera_o_ajax_de_status_e_agrupamento(page, siafi_lento):
    page.goto(siafi_lento)
    preencher_filtros(page, SEL, **FILTROS)
    page.wait_for_timeout(700)  # se algum redesenho tardio ainda vier, ele apaga o Tipo agora
    assert _valor(page, "formComp:combo_tipoCompromisso") == "DEDUCAO"
    assert _valor(page, "formComp:combo_status") == "REALIZADO"
    assert _valor(page, "formComp:dataFinalPagamento_calendarInputDate") == "30/11/2027"


def test_ir_para_gercomp_com_a_tela_escondida_para_com_orientacao(page):
    """Caso real: a rodada anterior parou dentro de um Documento Hábil e o GERCOMP antigo ficou escondido na página."""
    page.set_content(
        '<input id="frmMenu:acessoRapido"><input type="button" id="frmMenu:botaoAcessoRapidoVerificaTipoTransacao">'
        '<div style="display:none"><input type="button" id="formComp:botao_pesquisar"></div>')
    with pytest.raises(ParouNoSiafi, match="Retornar"):
        ir_para_gercomp(page, SEL, timeout_ms=1500)
