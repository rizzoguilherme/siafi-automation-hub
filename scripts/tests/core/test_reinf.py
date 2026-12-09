import re

import pytest

from siafi_core.erros import ParouNoSiafi
from siafi_core.seletores import carregar_seletores
from siafi_core.telas import reinf
from siafi_core.telas.reinf import LinhaTotalizador
from tests.conftest import HTML, RAIZ

SEL = carregar_seletores()


def test_ler_totalizador_do_html_real(page):
    page.goto((HTML / "incluir_novo_pagamento_efd_tabela.html").as_uri())
    periodo, cnpj, linhas = reinf.ler_totalizador(page, SEL)
    assert (periodo, cnpj) == ("09/2026", "61111111000122")
    assert linhas == [LinhaTotalizador("17001", "614706", 111, 2)]


def test_ler_inconsistencias_do_html_real(page):
    page.goto((HTML / "INCLUIR_INFORMACOES_EFD.html").as_uri())
    assert reinf.ler_inconsistencias(page) == 3
    page.goto((HTML / "DETALHAMENTO_DOS_PAGAMENTOS_EFD.html").as_uri())
    assert reinf.ler_inconsistencias(page) == 1


def test_ler_inconsistencias_sem_contador_para(page):
    page.set_content("<body>nada</body>")
    with pytest.raises(ParouNoSiafi):
        reinf.ler_inconsistencias(page)


def test_totalizador_com_valor_estranho_para(page):
    page.set_content(
        '<app-evento4020-totalizador><fieldset><div class="data"><span>09/2026</span></div><div class="data"><span>x</span></div>'
        '<div class="data"><span>61.111.111/0001-22</span></div></fieldset>'
        '<table class="dataGrid"><tr><th>a</th></tr><tr><td>17001</td><td>1</td><td>abc</td><td>R$ 1,00</td><td>-</td><td>-</td></tr></table>'
        "</app-evento4020-totalizador>")
    with pytest.raises(ParouNoSiafi, match="formato inesperado"):
        reinf.ler_totalizador(page, SEL)


def test_esperar_totalizador_para_com_mensagem_de_erro(page):
    page.set_content('<app-reinf-mensagens-alerta><div class="message error">MS0001 - Erro qualquer</div></app-reinf-mensagens-alerta>')
    with pytest.raises(ParouNoSiafi, match="Erro qualquer"):
        reinf.esperar_totalizador(page, SEL, 3000)


def test_esperar_totalizador_ignora_mensagem_de_sucesso(page):
    page.set_content('<app-reinf-mensagens-alerta><div class="message success">ok</div></app-reinf-mensagens-alerta>'
                     "<app-evento4020-totalizador></app-evento4020-totalizador>")
    reinf.esperar_totalizador(page, SEL, 3000, espera_linhas_ms=300)


def test_esperar_totalizador_estoura_o_tempo(page):
    page.set_content("<body></body>")
    with pytest.raises(ParouNoSiafi, match="a tempo"):
        reinf.esperar_totalizador(page, SEL, 1000)


# --- formulário simulado: modais com Salvar e Salvar rascunho, para provar qual botão é clicado ---
_FORM = """
<button id="b1" onclick="window.clicouRascunho=true">Salvar rascunho</button>
<button id="b2" onclick="window.clicouEnviar=true">Concluir e enviar</button>
<input id="periodo_apuracao"><select id="tipo_inscricao_estabelecimento"><option value="">S</option><option value="1">1 - CNPJ</option></select>
<input id="num_inscricao_estab"><input id="cnpj_beneficiario">
<button onclick="document.getElementById('nat').style.display='block'">Continuar</button>
<button id="BotaoInclusaoDiv_idePgto" onclick="document.getElementById('modalN').style.display='block'">novo</button>
<div id="modalN" style="display:none"><select id="grupo_rendimento"><option value="">S</option><option value="17">17</option></select>
 <select id="natureza_do_rendimento"><option value="">S</option><option value="17002">17002</option></select>
 <button onclick="window.salvouNatureza=document.getElementById('natureza_do_rendimento').value;this.parentNode.style.display='none'">Salvar</button><button>Cancelar</button></div>
<app-reinf-collapse><details open><summary><div>Natureza de rendimento: 17002 - Energia elétrica</div></summary><div>
<button id="BotaoInclusaoDiv_infoPgto_0" onclick="document.getElementById('modalP').style.display='block'">novo</button></div></details></app-reinf-collapse>
<div id="modalP" style="display:none"><input id="data_do_fato_gerador"><input id="valor_bruto"><input id="vlr_base_agregada"><input id="valor_agregado">
 <input id="valor_base_ir"><input id="valor_ir"><input id="vlr_base_csll"><input id="vlr_csll"><input id="vlr_base_cofins"><input id="vlr_cofins"><input id="vlr_base_pp"><input id="vlr_pp">
 <textarea id="observacoes"></textarea>
 <button onclick="window.pag=Object.fromEntries([...this.parentNode.querySelectorAll('input,textarea')].filter(e=>e.value).map(e=>[e.id,e.value]));this.parentNode.style.display='none'">Salvar</button></div>
"""


def test_incluir_natureza_e_pagamento_usam_o_salvar_do_modal(page):
    page.set_content(_FORM)
    reinf.incluir_natureza(page, SEL, "17", "17002")
    reinf.incluir_pagamento(page, SEL, "17002", "26/08/2026", [("AGREGADA", 175000, 8853)], "DESCRICAO // 2026NE000001")
    assert page.evaluate("window.salvouNatureza") == "17002"
    assert page.evaluate("window.pag") == {
        "data_do_fato_gerador": "26/08/2026", "valor_bruto": "1750,00", "vlr_base_agregada": "1750,00",
        "valor_agregado": "88,53", "observacoes": "DESCRICAO // 2026NE000001"}
    assert page.evaluate("window.clicouRascunho") is None and page.evaluate("window.clicouEnviar") is None


def test_preencher_identificacao(page):
    page.set_content(_FORM)
    reinf.preencher_identificacao(page, SEL, "09/2026", "11222333000181", "61111111000122", timeout_ms=3000)
    assert page.locator("#periodo_apuracao").input_value() == "09/2026"
    assert page.locator("#tipo_inscricao_estabelecimento").input_value() == "1"


def test_campo_que_a_mascara_alterou_para(page):
    page.set_content('<input id="x" oninput="this.value=this.value.slice(0,3)">')
    with pytest.raises(ParouNoSiafi, match="valor esperado"):
        reinf._preencher(page, "#x", "123456", "teste")


def test_opcao_inexistente_para(page):
    page.set_content(_FORM)
    with pytest.raises(ParouNoSiafi, match="não existe"):
        reinf.incluir_natureza(page, SEL, "17", "17999")


def test_modal_que_nao_fecha_para(page):
    page.set_content(_FORM.replace("this.parentNode.style.display='none'", "0"))
    with pytest.raises(ParouNoSiafi, match="não aceitou"):
        reinf.incluir_natureza(page, SEL, "17", "17002")


def test_nenhum_codigo_clica_em_concluir_ou_rascunho():
    """Regra de segurança: o código das telas do Reinf não tem como clicar em Concluir e enviar nem em Salvar rascunho."""
    for arquivo in ("siafi_core/telas/reinf.py", "siafi_core/telas/receita.py", "reinf_impostos/preencher.py"):
        codigo = (RAIZ / "scripts" / arquivo).read_text(encoding="utf-8")
        executavel = "\n".join(l for l in codigo.splitlines() if not l.strip().startswith("#"))
        assert not re.search(r"(click|get_by_role)\([^)]*(Concluir|rascunho)", executavel, re.I), arquivo


def test_pagamento_com_impostos_separados_preenche_cada_par_e_o_bruto_e_a_base_uma_vez(page):
    page.set_content(_FORM)
    reinf.incluir_natureza(page, SEL, "17", "17002")
    partes = [("CSLL", 100000, 100), ("PIS", 100000, 65), ("COFINS", 100000, 300)]
    reinf.incluir_pagamento(page, SEL, "17002", "26/08/2026", partes, "CSLL / PIS / COFINS")
    pag = page.evaluate("window.pag")
    assert pag["valor_bruto"] == "1000,00"  # a base se repete: não é somada
    assert (pag["vlr_base_csll"], pag["vlr_csll"]) == ("1000,00", "1,00")
    assert (pag["vlr_base_cofins"], pag["vlr_cofins"]) == ("1000,00", "3,00")
    assert (pag["vlr_base_pp"], pag["vlr_pp"]) == ("1000,00", "0,65")
    assert "vlr_base_agregada" not in pag and "valor_base_ir" not in pag  # não usa agregada nem IR


def test_bases_diferentes_no_mesmo_detalhamento_param(page):
    page.set_content(_FORM)
    reinf.incluir_natureza(page, SEL, "17", "17002")
    with pytest.raises(ParouNoSiafi, match="bases"):
        reinf.incluir_pagamento(page, SEL, "17002", "26/08/2026", [("CSLL", 1, 1), ("PIS", 2, 1)], "x")


def test_imposto_desconhecido_para(page):
    page.set_content(_FORM)
    reinf.incluir_natureza(page, SEL, "17", "17002")
    with pytest.raises(ParouNoSiafi, match="desconhecido"):
        reinf.incluir_pagamento(page, SEL, "17002", "26/08/2026", [("XYZ", 1, 1)], "x")


def test_campo_desabilitado_para_e_diz_o_estado(page):
    page.set_content('<input id="x" disabled>')
    with pytest.raises(ParouNoSiafi, match="habilitado: false"):
        reinf._preencher(page, "#x", "123", "preencher o estabelecimento")


def test_mascara_que_muda_o_valor_mostra_so_o_formato(page):
    page.set_content('<input id="x" oninput="this.value=this.value.slice(0,3)">')
    with pytest.raises(ParouNoSiafi, match=r"formato esperado: 999999; ficou: 999"):
        reinf._preencher(page, "#x", "123456", "teste")


def test_opcao_que_demora_a_carregar_e_aceita_e_a_inexistente_lista_as_opcoes(page):
    page.set_content('<select id="s"><option value="">Selecione</option></select>'
                     '<script>setTimeout(() => document.getElementById("s").insertAdjacentHTML("beforeend",'
                     '"<option value=1>1 - CNPJ</option>"), 1200)</script>')
    reinf._escolher(page, "#s", "1", "escolher")
    assert page.locator("#s").input_value() == "1"
    page.set_content('<select id="s"><option value="">Selecione</option><option value="2">2 - CPF</option></select>')
    with pytest.raises(ParouNoSiafi, match=r"opções: \(vazio\)=Selecione, 2=2 - CPF"):
        reinf._escolher(page, "#s", "1", "escolher")


def _tipo(html_select: str) -> str:
    return (html_select + '<input id="periodo_apuracao"><input id="num_inscricao_estab"><input id="cnpj_beneficiario">'
            '<button onclick="document.body.insertAdjacentHTML(\'beforeend\',\'<button id=BotaoInclusaoDiv_idePgto>n</button>\')">'
            'Continuar</button>')


def test_tipo_ja_vem_como_cnpj_nao_e_alterado_e_o_cnpj_do_estabelecimento_e_digitado(page):
    page.set_content(_tipo('<select id="tipo_inscricao_estabelecimento" onchange="window.mudou=true">'
                           '<option value="">Selecione</option><option value="1" selected>1 - CNPJ</option></select>'))
    reinf.preencher_identificacao(page, SEL, "09/2026", "11222333000181", "61111111000122", timeout_ms=3000)
    assert page.evaluate("window.mudou") is None
    assert page.locator("#num_inscricao_estab").input_value() == "11222333000181"
    assert page.locator("#cnpj_beneficiario").input_value() == "61111111000122"


def test_select_do_tipo_sem_nenhuma_opcao_segue_sem_escolher(page):
    page.set_content(_tipo('<select id="tipo_inscricao_estabelecimento"></select>'))
    reinf.preencher_identificacao(page, SEL, "09/2026", "11222333000181", "61111111000122", timeout_ms=3000)
    assert page.locator("#num_inscricao_estab").input_value() == "11222333000181"


def test_tipo_diferente_de_cnpj_e_trocado_para_1(page):
    page.set_content(_tipo('<select id="tipo_inscricao_estabelecimento"><option value="2" selected>2 - CPF</option>'
                           '<option value="1">1 - CNPJ</option></select>'))
    reinf.preencher_identificacao(page, SEL, "09/2026", "11222333000181", "61111111000122", timeout_ms=3000)
    assert page.locator("#tipo_inscricao_estabelecimento").input_value() == "1"


def test_campos_achados_pelo_formcontrolname_quando_o_id_muda(page):
    page.set_content(
        '<input formcontrolname="mesAnoEvento"><input formcontrolname="nrInscEstab"><input formcontrolname="cnpjBenef">'
        '<button onclick="document.body.insertAdjacentHTML(\'beforeend\',\'<button id=BotaoInclusaoDiv_idePgto>n</button>\')">'
        "Continuar</button>")
    reinf.preencher_identificacao(page, SEL, "09/2026", "11222333000181", "61111111000122", timeout_ms=3000)
    assert page.locator('[formcontrolname="nrInscEstab"]').input_value() == "11222333000181"


def _quadro_pagamento(textarea_html: str, natureza_antes: bool = True) -> str:
    natureza = '<div id="natureza"><textarea formcontrolname="observ" id="obs_natureza"></textarea></div>' if natureza_antes else ""
    return (
        '<app-reinf-collapse><details open><summary><div>Natureza de rendimento: 17002 - Energia</div></summary><div>'
        '<button id="BotaoInclusaoDiv_infoPgto_0" onclick="document.getElementById(\'modalP\').style.display=\'block\'">novo</button>'
        '</div></details></app-reinf-collapse>'
        + natureza +
        '<div id="modalP" style="display:none"><input id="data_do_fato_gerador"><input id="valor_bruto"><input id="vlr_base_agregada">'
        '<input id="valor_agregado">' + textarea_html +
        '<button onclick="window.obs=this.parentNode.querySelector(\'textarea\').value;this.parentNode.style.display=\'none\'">Salvar</button></div>')


def test_observacao_achada_pelo_data_testid(page):
    page.set_content(_quadro_pagamento('<textarea data-testid="observacoes" formcontrolname="observ"></textarea>'))
    reinf.incluir_pagamento(page, SEL, "17002", "26/08/2026", [("AGREGADA", 100, 1)], "OBS DO PAGAMENTO")
    assert page.evaluate("window.obs") == "OBS DO PAGAMENTO"


def test_observacao_sem_id_nem_testid_usa_o_textarea_do_mesmo_quadro_e_nao_o_da_natureza(page):
    page.set_content(_quadro_pagamento('<textarea formcontrolname="observ"></textarea>'))
    reinf.incluir_pagamento(page, SEL, "17002", "26/08/2026", [("AGREGADA", 100, 1)], "OBS DO PAGAMENTO")
    assert page.evaluate("window.obs") == "OBS DO PAGAMENTO"
    assert page.locator("#obs_natureza").input_value() == ""  # a observação da natureza não foi tocada


def test_abrir_inclusao_ja_no_formulario_nao_navega_de_novo(page):
    page.set_content('<input id="periodo_apuracao">')
    reinf.abrir_inclusao_r4020(page, SEL, timeout_ms=1500)  # sem menu nenhum: não precisa clicar em nada


def test_abrir_inclusao_na_escolha_do_tipo_clica_so_no_r4020(page):
    page.set_content(
        '<div data-testid="botao_inclusao_4020" onclick="document.body.insertAdjacentHTML(\'beforeend\',\'<input id=periodo_apuracao>\')">'
        "R-4020</div>")  # sem o menu R-4000
    reinf.abrir_inclusao_r4020(page, SEL, timeout_ms=3000)
    assert page.locator("#periodo_apuracao").count() == 1


def test_clique_que_nao_completa_para_rapido_e_diz_o_que_esta_por_cima(page):
    page.set_content("<button id='x' style='position:absolute;left:0;top:0;width:100px;height:30px'>b</button>"
                     "<div class='camada' style='position:absolute;left:0;top:0;width:300px;height:300px'></div>")
    with pytest.raises(ParouNoSiafi, match="por cima do centro: div.camada"):
        reinf._clicar(page, "#x", "abrir o quadro", timeout_ms=1500)


def test_incluir_novo_pagamento_espera_a_tela_de_inclusao_voltar(page):
    page.set_content(
        "<button onclick=\"setTimeout(() => document.body.insertAdjacentHTML('beforeend','<input id=periodo_apuracao>'), 1200)\">"
        " Incluir novo pagamento </button>")
    reinf.incluir_novo_pagamento(page, SEL, timeout_ms=5000)
    assert page.locator("#periodo_apuracao").is_visible()


def test_incluir_novo_pagamento_sem_a_tela_voltar_para(page):
    page.set_content("<button> Incluir novo pagamento </button>")
    with pytest.raises(ParouNoSiafi, match="não voltou"):
        reinf.incluir_novo_pagamento(page, SEL, timeout_ms=1000)


def test_esperar_totalizador_espera_as_linhas_da_tabela_que_carregam_depois_da_area(page):
    """Caso real: a área do totalizador aparece antes da tabela; ler cedo vê a tabela vazia."""
    page.set_content(
        '<app-evento4020-totalizador><div class="data"><span>09/2026</span></div><div class="data"><span>x</span></div>'
        '<div class="data"><span>61.111.111/0001-22</span></div><table class="dataGrid"><tr><th>a</th></tr></table>'
        "</app-evento4020-totalizador>"
        "<script>setTimeout(() => document.querySelector('table').insertAdjacentHTML('beforeend',"
        "'<tr><td>17001</td><td>614706</td><td>R$ 1,11</td><td>R$ 0,02</td><td>-</td><td>-</td></tr>'), 1500)</script>")
    reinf.esperar_totalizador(page, SEL, 5000)
    periodo, cnpj, linhas = reinf.ler_totalizador(page, SEL)
    assert linhas == [LinhaTotalizador("17001", "614706", 111, 2)]


_ERRO_429 = ('<app-reinf-mensagens-alerta><div class="message warning">Atenção: MS0020 - Ocorreu uma falha no acesso ao Sistema '
             "de Procuração Eletrônica. [429] Too Many Requests</div></app-reinf-mensagens-alerta>")


def test_com_callback_a_mensagem_de_erro_e_avisada_uma_vez_e_o_script_continua_esperando_o_reenvio(page):
    """O usuário clica em enviar de novo: o totalizador aparece depois do erro."""
    page.set_content(_ERRO_429 + "<script>setTimeout(() => document.body.insertAdjacentHTML('beforeend',"
                     "'<app-evento4020-totalizador></app-evento4020-totalizador>'), 2500)</script>")
    avisos = []
    reinf.esperar_totalizador(page, SEL, 8000, espera_linhas_ms=200, ao_mensagem=avisos.append)
    assert len(avisos) == 1 and "429" in avisos[0]


def test_com_callback_e_sem_reenvio_para_por_tempo_e_lembra_a_ultima_mensagem(page):
    page.set_content(_ERRO_429)
    with pytest.raises(ParouNoSiafi, match=r"não apareceu a tempo.*429"):
        reinf.esperar_totalizador(page, SEL, 2000, ao_mensagem=lambda t: None)


_DUAS_NATUREZAS_MAIS_NOVA_NO_TOPO = """
<app-reinf-collapse><details open><summary><div>Natureza de rendimento: 17002 - Energia elétrica</div></summary><div>
 <button id="BotaoInclusaoDiv_infoPgto_0" onclick="window.alvo='17002';document.getElementById('modalP').style.display='block'">novo</button></div></details></app-reinf-collapse>
<app-reinf-collapse><details open><summary><div>Natureza de rendimento: 17099 - Demais serviços</div></summary><div>
 <button id="BotaoInclusaoDiv_infoPgto_1" onclick="window.alvo='17099';document.getElementById('modalP').style.display='block'">novo</button></div></details></app-reinf-collapse>
<div id="modalP" style="display:none"><input id="data_do_fato_gerador"><input id="valor_bruto"><input id="vlr_base_agregada"><input id="valor_agregado">
 <textarea id="observacoes"></textarea>
 <button onclick="(window.feitos=window.feitos||[]).push(window.alvo);this.parentNode.style.display='none'">Salvar</button></div>
"""


def test_light_cada_pagamento_vai_para_o_bloco_da_sua_natureza_mesmo_com_a_ordem_dos_botoes_invertida(page):
    """Caso real: a natureza mais nova aparece no topo (índice 0). A posição enganaria: o código não."""
    page.set_content(_DUAS_NATUREZAS_MAIS_NOVA_NO_TOPO)
    reinf.incluir_pagamento(page, SEL, "17099", "26/08/2026", [("AGREGADA", 100, 1)], "A")
    reinf.incluir_pagamento(page, SEL, "17002", "26/08/2026", [("AGREGADA", 200, 2)], "B")
    reinf.incluir_pagamento(page, SEL, "17099", "26/08/2026", [("AGREGADA", 300, 3)], "C")
    assert page.evaluate("window.feitos") == ["17099", "17002", "17099"]


def test_natureza_ausente_na_tela_para_e_lista_as_que_existem(page):
    page.set_content(_DUAS_NATUREZAS_MAIS_NOVA_NO_TOPO)
    with pytest.raises(ParouNoSiafi, match=r"bloco da natureza 17028 e achei 0.*17002 - Energia elétrica; Natureza de rendimento: 17099"):
        reinf.incluir_pagamento(page, SEL, "17028", "26/08/2026", [("AGREGADA", 1, 1)], "x")


def test_bloco_recolhido_e_aberto_antes_de_clicar(page):
    page.set_content(_DUAS_NATUREZAS_MAIS_NOVA_NO_TOPO.replace("<details open>", "<details>"))
    reinf.incluir_pagamento(page, SEL, "17099", "26/08/2026", [("AGREGADA", 100, 1)], "A")
    assert page.evaluate("window.feitos") == ["17099"]
