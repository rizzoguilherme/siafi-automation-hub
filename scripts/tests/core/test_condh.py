import json

import pytest

from siafi_core.erros import ParouNoSiafi
from siafi_core.seletores import carregar_seletores
from siafi_core.telas.condh import NpCondh, buscar_nps_do_credor
from tests.conftest import HTML

SEL = carregar_seletores()

# FALTA uma tela real do CONDH por credor com várias linhas e várias páginas (só existem a de erro ER0022 e a de
# "página 1 de 1"): as telas abaixo são sintéticas, com os ids reais de condh-pesquisado.html.
_FORM = """
<input id="frmMenu:acessoRapido"><button id="frmMenu:botaoAcessoRapidoVerificaTipoTransacao">ir</button>
<div id="mensagens"></div>
<input type="radio" id="formConsultarDH:rbtTipoConsulta:0">
<input id="formConsultarDH:credorDevedor_input"><input id="formConsultarDH:tipoDH_input">
<input id="formConsultarDH:anoDH_input"><input type="checkbox" id="formConsultarDH:chkRealizado">
<button id="formConsultarDH:btnConsultar" onclick="{pesquisar}">Pesquisar</button>
<div id="lista"></div>
<input id="formConsultarDH:inputPagina1_input"><button id="formConsultarDH:btnPagina1" onclick="mostrar(+document.getElementById('formConsultarDH:inputPagina1_input').value)">ir</button>
<script>
const PAGINAS = {paginas};
function mostrar(n) {{
  const linhas = PAGINAS[n - 1].map((l, i) => `<tr><td id="formConsultarDH:elementList:${{i}}:tb_doc_habil"><a>${{l[0]}}</a></td>`
    + `<td id="formConsultarDH:elementList:${{i}}:tb_estado">${{l[1]}}</td><td id="formConsultarDH:elementList:${{i}}:tb_vlr_liquido">${{l[2]}}</td></tr>`).join('');
  document.getElementById('lista').innerHTML = `<table><tbody id="formConsultarDH:elementList:tb">${{linhas}}</tbody></table>`
    + `<table class="rich-dtascroller-table"><tbody><tr><td>página ${{n}} de ${{PAGINAS.length}}</td></tr></tbody></table>`;
}}
</script>
"""


def _tela(paginas, pesquisar="mostrar(1)"):
    return _FORM.format(paginas=json.dumps(paginas), pesquisar=pesquisar)


def test_le_a_lista_e_ordena_do_maior_numero_para_o_menor(page):
    paginas = [[("2026NP000100", "Realizado", "1.000,00"), ("2026NP000300", "Realizado", "3.075,40")],
               [("2026NP000200", "Realizado", "2,50"), ("2025NP000900", "Realizado", "9,00"),
                ("2026NP000400", "Em andamento", "4,00")]]
    page.set_content(_tela(paginas))
    nps = buscar_nps_do_credor(page, SEL, "170010", 2026, timeout_ms=3000)
    assert nps == [NpCondh(300, 2026, 307540, 1, 1), NpCondh(200, 2026, 250, 2, 0), NpCondh(100, 2026, 100000, 1, 0)]
    assert page.locator("table.rich-dtascroller-table").inner_text().strip() == "página 1 de 2"  # termina na página 1
    assert page.locator(SEL["condh_filtro_credor"]).input_value() == "170010"
    assert page.locator(SEL["condh_filtro_tipo_dh"]).input_value() == "NP"
    assert page.locator(SEL["condh_filtro_realizado"]).is_checked()


def test_le_a_tela_real_salva_de_uma_pagina(page):
    page.goto((HTML / "condh-pesquisado.html").as_uri())
    # Esta tela é de "contendo documento": não tem os campos Tipo do DH e Ano do DH (existem em condh-falha-credor.html);
    # entram aqui à mão.
    page.evaluate("document.body.insertAdjacentHTML('beforeend', "
                  "'<input id=\"formConsultarDH:tipoDH_input\"><input id=\"formConsultarDH:anoDH_input\">')")
    # Os cliques reais chamariam o A4J do SIAFI (inexistente aqui) e apagariam a lista salva.
    page.evaluate("document.querySelectorAll('#formConsultarDH input, #formConsultarDH button').forEach(e => { e.onclick = null; e.onchange = null; });"
                  "document.getElementById('formConsultarDH').addEventListener('submit', e => e.preventDefault())")
    nps = buscar_nps_do_credor(page, SEL, "170010", 2026, timeout_ms=3000)
    assert nps == [NpCondh(555, 2026, 307540, 1, 0)]


def test_mensagem_do_siafi_para_e_mostra_o_texto(page):
    page.goto((HTML / "condh-falha-credor.html").as_uri())
    with pytest.raises(ParouNoSiafi, match=r"ER0022.*não cadastrado"):
        buscar_nps_do_credor(page, SEL, "170010", 2026, timeout_ms=3000)


def test_sem_resultado_para(page):
    aviso = ("document.getElementById('mensagens').innerHTML = "
             "'<span class=rich-messages-label>(AT0053) Nenhum registro encontrado.</span>'")
    page.set_content(_tela([[("2026NP000100", "Realizado", "1,00")]], pesquisar=aviso))
    with pytest.raises(ParouNoSiafi, match="AT0053"):
        buscar_nps_do_credor(page, SEL, "170010", 2026, timeout_ms=3000)


def test_so_nps_de_outro_ano_para(page):
    page.set_content(_tela([[("2025NP000100", "Realizado", "1,00")]]))
    with pytest.raises(ParouNoSiafi, match="ano 2026"):
        buscar_nps_do_credor(page, SEL, "170010", 2026, timeout_ms=3000)


def test_linha_que_nao_e_np_para(page):
    page.set_content(_tela([[("2026NE000100", "Realizado", "1,00")]]))
    with pytest.raises(ParouNoSiafi, match="sem NP"):
        buscar_nps_do_credor(page, SEL, "170010", 2026, timeout_ms=3000)
