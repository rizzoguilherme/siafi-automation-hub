import re
from datetime import date
from pathlib import Path

import pytest

from siafi_core.erros import ParouNoSiafi
from siafi_core.seletores import carregar_seletores
from siafi_core.telas import incdh
from tests.conftest import HTML

SEL = carregar_seletores()
_MENU = '<input id="frmMenu:acessoRapido"><button id="frmMenu:botaoAcessoRapidoVerificaTipoTransacao">ir</button>'
_PAGAMENTO = HTML / "incdh-dados-pgt-imposto.html"


def test_incdh_com_rascunho_aberto_para(page):
    page.set_content(_MENU + '<input id="form_manterDocumentoHabil:codigoTipoDocHabil_input" value="NP">')
    with pytest.raises(ParouNoSiafi, match="rascunho aberto"):
        incdh.abrir_incdh_limpo(page, SEL, timeout_ms=2000)


def test_incdh_limpo_abre(page):
    page.set_content(_MENU + '<input id="form_manterDocumentoHabil:codigoTipoDocHabil_input">')
    incdh.abrir_incdh_limpo(page, SEL, timeout_ms=2000)
    assert page.locator(SEL["menu_comando"]).input_value() == "incdh"


def test_copiar_de_digita_np_e_o_numero(page):
    page.goto((HTML / "incdh-01-inicial.html").as_uri())
    incdh.copiar_de(page, SEL, 555, timeout_ms=5000)
    assert page.url.endswith("incdh-02-basicos.html")
    assert page.evaluate("window.name").endswith("|Copiar de|Confirmar")


def test_copia_com_linha_de_origem_para(page):
    page.goto((HTML / "incdh-02c-basicos-preenchidos.html").as_uri())
    with pytest.raises(ParouNoSiafi, match="trouxe 1 linha"):
        incdh.conferir_sem_linha_de_origem(page, SEL)
    page.goto((HTML / "incdh-02-basicos.html").as_uri())
    incdh.conferir_sem_linha_de_origem(page, SEL)


def test_basicos_preenche_pela_cadeia_de_telas(page):
    # A tela salva 02c mostra a linha confirmada como "TESTE": é o DOC N desta tela fictícia.
    # A 02c salvou a mensagem ER0272 (Valor do Documento ≠ soma das origens) do SIAFI real; tira-a para seguir a cadeia.
    page.add_init_script("addEventListener('DOMContentLoaded', () => document.querySelectorAll('#mensagens').forEach(e => e.remove()))")
    page.goto((HTML / "incdh-02-basicos.html").as_uri())
    incdh.preencher_basicos(page, SEL, "OBS DE TESTE", date(2026, 10, 20), date(2026, 10, 14), date(2026, 10, 13),
                            "TESTE", 11102, timeout_ms=5000)
    assert page.url.endswith("incdh-02c-basicos-preenchidos.html")
    assert page.evaluate("window.name").endswith("|Incluir|Confirmar|Confirmar Dados Básicos")
    assert page.locator(SEL["incdh_vencimento"]).input_value() == "20/10/2026"
    assert page.locator(SEL["incdh_ateste"]).input_value() == "14/10/2026"
    assert page.locator(SEL["incdh_observacao"]).input_value() == "OBS DE TESTE"


def test_basicos_respeita_o_limite_de_17_digitos_do_doc_n(page):
    page.goto((HTML / "incdh-02-basicos.html").as_uri())
    with pytest.raises(ParouNoSiafi, match="aceita 17"):
        incdh.preencher_basicos(page, SEL, "x", date(2026, 10, 20), date(2026, 10, 14), date(2026, 10, 13),
                                "1" * 18, 100, timeout_ms=5000)


def test_observacao_acima_do_limite_para(page):
    page.goto((HTML / "incdh-02-basicos.html").as_uri())
    with pytest.raises(ParouNoSiafi, match="468"):
        incdh.preencher_basicos(page, SEL, "x" * 469, date(2026, 10, 20), date(2026, 10, 14), date(2026, 10, 13),
                                "1" * 17, 100)


def test_valor_do_documento_lido_confere(page):
    page.goto((HTML / "incdh-02c-basicos-preenchidos.html").as_uri())
    assert incdh.ler_valor_documento(page, SEL) == 11102
    page.set_content('<span id="form_manterDocumentoHabil:valorPrincipalDocumento_output">17.010,39</span>')
    assert incdh.ler_valor_documento(page, SEL) == 1701039


def test_ug_emitente_lida_da_tela(page):
    page.goto(_PAGAMENTO.as_uri())
    assert incdh.ler_ug_emitente(page, SEL) == "160777"
    page.set_content('<span id="form_manterDocumentoHabil:ugEmitente_output">12</span>')
    with pytest.raises(ParouNoSiafi, match="formato inesperado"):
        incdh.ler_ug_emitente(page, SEL)


def _pagamento_simulado(page, soma="17.010,39"):
    """A tela salva tem o A4J real no Confirmar; aqui ele só atualiza o total, como o SIAFI faria."""
    page.goto(_PAGAMENTO.as_uri())
    page.evaluate("""soma => { const b = document.querySelector('[id$="dadosPagto_tabela_recolhimentos_painel_confirmar"]');
        b.onclick = () => { document.querySelector('[id$="soma_valor_recolhimento"]').textContent = soma; return false; }; }""", soma)


def test_pagamento_preenche_e_confere_o_total(page):
    _pagamento_simulado(page)
    avisos = incdh.preencher_dados_pagamento(page, SEL, "160777", 1701039, date(2026, 10, 20))
    assert avisos == []
    assert page.locator(SEL["incdh_pgto_recolhedor"]).input_value() == "160777"
    assert re.sub(r"\D", "", page.locator(SEL["incdh_pgto_valor"]).input_value()) == "1701039"


def test_pagamento_com_data_diferente_do_vencimento_avisa_e_nao_para(page):
    _pagamento_simulado(page)
    avisos = incdh.preencher_dados_pagamento(page, SEL, "160777", 1701039, date(2026, 10, 21))
    assert len(avisos) == 1 and "20/10/2026" in avisos[0]


def test_pagamento_com_multa_diferente_de_zero_para(page):
    _pagamento_simulado(page)
    page.evaluate("document.querySelector('[id$=\"recolhimentos_multa_input\"]').value = '1,00'")
    with pytest.raises(ParouNoSiafi, match="Multa diferente de 0,00"):
        incdh.preencher_dados_pagamento(page, SEL, "160777", 1701039, date(2026, 10, 20))


def test_pagamento_com_total_diferente_para(page):
    _pagamento_simulado(page, soma="1,00")
    with pytest.raises(ParouNoSiafi, match="não bate"):
        incdh.preencher_dados_pagamento(page, SEL, "160777", 1701039, date(2026, 10, 20))


def test_mensagem_do_siafi_depois_do_confirmar_para(page):
    _pagamento_simulado(page)
    page.evaluate("""() => { document.body.insertAdjacentHTML('beforeend', '<div id="mensagens"><span class="rich-messages-label">(ER0287) Data de Vencimento obrigatória</span></div>'); }""")
    with pytest.raises(ParouNoSiafi, match="ER0287"):
        incdh.preencher_dados_pagamento(page, SEL, "160777", 1701039, date(2026, 10, 20))


def test_nenhum_clique_proibido():
    fontes = [Path(incdh.__file__), Path(incdh.__file__).parents[1] / "seletores" / "incdh.toml"]
    for fonte in fontes:
        texto = fonte.read_text(encoding="utf-8")
        # Só código e seletores: os comentários e docstrings que listam o que é proibido não contam.
        codigo = "\n".join(l for l in texto.splitlines() if not l.lstrip().startswith("#"))
        codigo = re.sub(r'""".*?"""', "", codigo, flags=re.S)
        for proibido in ("btnVerificarConsistencia", "btnRegistrar", "painel_cancelar", "SalvarRascunho", "btnCancelar"):
            assert proibido not in codigo, (fonte.name, proibido)


def test_aba_dados_de_pagamento_clica_e_espera_a_tela(page):
    page.set_content(
        '<input type="button" id="form_manterDocumentoHabil:abaDadosPagRecId" onclick="document.body.insertAdjacentHTML('
        "'beforeend','<input id=\\'form_manterDocumentoHabil:dataPrevistaPagamento_calendarInputDate\\'>')\">")
    incdh.abrir_aba_pagamento(page, SEL, timeout_ms=3000)
    assert page.locator(SEL["incdh_pgto_data"]).count() == 1


def test_aba_dados_de_pagamento_com_aviso_do_siafi_para(page):
    page.set_content(
        '<div id="mensagens"></div><input type="button" id="form_manterDocumentoHabil:abaDadosPagRecId" onclick="'
        "document.getElementById('mensagens').innerHTML = '<span class=rich-messages-label>(AT0048) Existem dados nao confirmados</span>'\">")
    with pytest.raises(ParouNoSiafi, match="AT0048"):
        incdh.abrir_aba_pagamento(page, SEL, timeout_ms=3000)
