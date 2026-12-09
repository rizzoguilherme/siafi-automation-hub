import re
from pathlib import Path

import pytest

from siafi_core.erros import ParouNoSiafi
from siafi_core.seletores import carregar_seletores
from siafi_core.telas import principal_sem_orcamento as pso
from tests.conftest import HTML

SEL = carregar_seletores()
F = "form_manterDocumentoHabil:"

# A tela real salva só tem a primeira situação (já registrada); a inclusão de outras é sintética, com os mesmos ids.
_SINTETICA = f"""
<div id="mensagens"></div>
<input id="{F}abaPrincipalSemOrcamentoId" type="button" value="Principal Sem Orçamento">
<span id="{F}PSO_nome_situacao"></span><span id="{F}PSO_codigoSituacao"></span>
<input id="{F}campo_situacao_input"><input type="button" id="{F}botao_ConfirmarSituacao" onclick="
  document.getElementById('{F}PSO_codigoSituacao').textContent = document.getElementById('{F}campo_situacao_input').value;
  document.getElementById('{F}PSO_nome_situacao').textContent = '@@NOME@@';">
<span id="{F}panel_PSO_principal"><div id="itens"></div></span>
<input type="button" id="{F}lista_PSO_painel_incluir" onclick="novoItem()">
<input type="button" id="{F}lista_PSO_painel_confirmar" onclick="confirmarItem(); @@CONFIRMAR@@">
<span id="{F}collapseTotaisPSO_valor_total">0,00</span>
<input type="button" id="{F}botoes_situacao_PSO_btn_limpar_tela" onclick="document.getElementById('modal').style.display='block'">
<div id="modal" style="display:none"><input type="button" id="{F}modal_limpar_tela_pso_confirmar" onclick="document.body.dataset.limpou='sim'"></div>
<script>
let n = 0;
function novoItem() {{
  document.getElementById('itens').insertAdjacentHTML('beforeend', `<div id="{F}lista_PSO:${{n}}:painel_collapse_PSO">
   <input id="{F}lista_PSO:${{n}}:item_pso_fonte_recurso_input">
   <select id="{F}lista_PSO:${{n}}:item_pso_categoria_gasto"><option></option><option value="A">A</option><option value="P">P</option></select>
   <input id="{F}lista_PSO:${{n}}:PSO_item_campoInscricaoA_input_darf_input">
   <input id="{F}lista_PSO:${{n}}:PSO_item_valor_item_input" value="0,00"></div>`);
}}
function confirmarItem() {{   // a linha vira texto, como no SIAFI real
  const p = document.getElementById('{F}lista_PSO:' + n + ':painel_collapse_PSO');
  const v = id => p.querySelector('[id$="' + id + '"]').value;
  const codigo = v(':PSO_item_campoInscricaoA_input_darf_input'), valor = v(':PSO_item_valor_item_input');
  p.innerHTML = `<span>Código ${{codigo}}</span> <span>Valor ${{valor}}</span>`;
  n++;
}}
novoItem();
</script>
"""


def _tela(page, nome=pso.NOME_SITUACAO_DARF, ao_confirmar="document.body.dataset.confirmou='sim'"):
    page.set_content(_SINTETICA.replace("@@NOME@@", nome).replace("@@CONFIRMAR@@", ao_confirmar))


def test_contar_situacoes_da_tela_salva_e_1(page):
    page.goto((HTML / "incdh_principal_sem_orcamento.html").as_uri())
    assert pso.contar_situacoes(page, SEL) == 1


def test_ler_total_da_tela_salva(page):
    page.goto((HTML / "incdh_principal_sem_orcamento.html").as_uri())
    assert pso.ler_total(page, SEL) == 0


def test_aba_ja_aberta_nao_clica(page):
    page.goto((HTML / "incdh_principal_sem_orcamento.html").as_uri())
    pso.abrir_aba_pso(page, SEL, timeout_ms=2000)


def test_informar_situacao_pso060_e_confere_o_nome(page):
    _tela(page)
    pso.informar_situacao(page, SEL, timeout_ms=3000)
    assert page.locator(f'[id="{F}PSO_codigoSituacao"]').inner_text() == "PSO060"


def test_nome_da_situacao_diferente_de_pagamento_darf_para(page):
    _tela(page, nome="OUTRA COISA")
    with pytest.raises(ParouNoSiafi, match="não é PSO060"):
        pso.informar_situacao(page, SEL, timeout_ms=3000)


def test_incluir_item_preenche_os_campos_confirma_e_o_texto_confere(page):
    _tela(page)
    pso.incluir_item(page, SEL, 0, "6147", 940529, timeout_ms=3000)
    assert page.evaluate("document.body.dataset.confirmou") == "sim"
    assert pso.item_confere(page, SEL, 0, "6147", 940529)
    assert not pso.item_confere(page, SEL, 0, "6190", 940529)
    assert not pso.item_confere(page, SEL, 0, "6147", 940530)
    assert "9999" in pso.forma_da_area(page, SEL) or "999" in pso.forma_da_area(page, SEL)
    assert "6147" not in pso.forma_da_area(page, SEL)


def test_segundo_item_clica_em_incluir_antes_de_preencher(page):
    _tela(page)
    pso.incluir_item(page, SEL, 0, "6147", 940529, timeout_ms=3000)
    pso.incluir_item(page, SEL, 1, "6190", 750078, timeout_ms=3000)
    assert pso.item_confere(page, SEL, 0, "6147", 940529) and pso.item_confere(page, SEL, 1, "6190", 750078)


def test_limpar_tela_clica_confirmar_do_modal(page):
    _tela(page)
    pso.limpar_tela(page, SEL, timeout_ms=3000)
    assert page.evaluate("document.body.dataset.limpou") == "sim"


def test_mensagem_do_siafi_apos_confirmar_para(page):
    _tela(page, ao_confirmar="document.getElementById('mensagens').innerHTML = "
                             "'<span class=rich-messages-label>(ER0001) Fonte de Recurso inválida</span>'")
    with pytest.raises(ParouNoSiafi, match="ER0001"):
        pso.incluir_item(page, SEL, 0, "6147", 100, timeout_ms=3000)


def test_nao_clica_em_descartar():
    for fonte in (Path(pso.__file__), Path(pso.__file__).parents[1] / "seletores" / "pso.toml"):
        codigo = "\n".join(l for l in fonte.read_text(encoding="utf-8").splitlines() if not l.lstrip().startswith("#"))
        codigo = re.sub(r'""".*?"""', "", codigo, flags=re.S)
        for proibido in ("painel_cancelar", "btnVerificarConsistencia", "btnRegistrar"):
            assert proibido not in codigo, (fonte.name, proibido)
