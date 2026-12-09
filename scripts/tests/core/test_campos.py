import pytest

from siafi_core import campos
from siafi_core.erros import ParouNoSiafi

TELA = "Tela X"


def test_clicar_que_nao_completa_diz_passo_estado_e_o_que_esta_por_cima(page):
    page.set_content("<button id='x' style='position:absolute;left:0;top:0;width:100px;height:30px'>b</button>"
                     "<div class='camada' style='position:absolute;left:0;top:0;width:300px;height:300px'></div>")
    with pytest.raises(ParouNoSiafi, match="por cima do centro: div.camada") as erro:
        campos.clicar(page, "#x", "abrir o quadro", TELA, timeout_ms=1500)
    assert erro.value.tela == TELA and erro.value.passo == "abrir o quadro"


def test_preencher_com_mascara_que_muda_o_valor_mostra_so_o_formato(page):
    page.set_content('<input id="x" oninput="this.value=this.value.slice(0,3)">')
    with pytest.raises(ParouNoSiafi, match=r"formato esperado: 999999; ficou: 999"):
        campos.preencher(page, "#x", "123456", "teste", TELA)


def test_preencher_campo_desabilitado_diz_o_estado(page):
    page.set_content('<input id="x" disabled>')
    with pytest.raises(ParouNoSiafi, match="habilitado: false"):
        campos.preencher(page, "#x", "123", "teste", TELA)


def test_escolher_espera_a_opcao_carregar(page):
    page.set_content('<select id="s"><option value="">Selecione</option></select>'
                     '<script>setTimeout(() => document.getElementById("s").insertAdjacentHTML("beforeend",'
                     '"<option value=1>1 - CNPJ</option>"), 1200)</script>')
    campos.escolher(page, "#s", "1", "escolher", TELA)
    assert page.locator("#s").input_value() == "1"
    page.set_content('<select id="s"><option value="">Selecione</option><option value="2">2 - CPF</option></select>')
    with pytest.raises(ParouNoSiafi, match=r"opções: \(vazio\)=Selecione, 2=2 - CPF"):
        campos.escolher(page, "#s", "1", "escolher", TELA)


def test_visivel_false_para_campo_escondido(page):
    page.set_content('<input id="a"><input id="b" style="display:none">')
    assert campos.visivel(page, "#a") is True
    assert campos.visivel(page, "#b") is False
    assert campos.visivel(page, "#nao-existe") is False


def test_preencher_mascara_que_so_aceita_teclas_digita_tecla_a_tecla(page):
    # Como a máscara de valor do SIAFI: um texto colado de uma vez vira lixo, tecla a tecla funciona.
    page.set_content("""<input id="x" value="0,00" oninput="if (event.data && event.data.length > 1) this.value = '9,9999999,99'">""")
    campos.preencher(page, "#x", "17010,39", "teste", TELA, so_digitos=True)
    assert page.locator("#x").input_value().replace(",", "").replace(".", "") == "1701039"
