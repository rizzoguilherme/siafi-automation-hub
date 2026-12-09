import pytest

from siafi_core.erros import ParouNoSiafi
from siafi_core.seletores import carregar_seletores
from siafi_core.telas.receita import (
    abrir_reinf, conferir_boas_vindas, esta_logado, garantir_login, representando, trocar_representacao)
from tests.conftest import HTML

SEL = carregar_seletores()
BTL = "11222333000181"  # CNPJ fictício das telas salvas
OUTRO = "55666777000100"  # a outra representação recente (fictícia)


def test_representando_le_o_quadro_representacao_atual(page):
    page.goto((HTML / "clique_para_representar.html").as_uri())
    assert representando(page, SEL, BTL)
    assert not representando(page, SEL, OUTRO)  # aparece só na lista de recentes, não na atual


def test_esta_logado(page):
    page.goto((HTML / "PESQUISADO-EFD.html").as_uri())
    assert esta_logado(page, SEL)
    page.set_content("<html></html>")
    assert not esta_logado(page, SEL)


def test_trocar_representacao_ja_no_cnpj_nao_clica_em_representar(page):
    page.goto((HTML / "clique_para_representar.html").as_uri())
    page.evaluate("document.addEventListener('click', e => { if (e.target.closest('card-representacao button')) window.clicou = true; })")
    trocar_representacao(page, SEL, BTL, timeout_ms=3000, espera_captcha_ms=1500)
    assert page.evaluate("window.clicou") is None


def test_trocar_representacao_que_nao_muda_para(page):
    page.goto((HTML / "clique_para_representar.html").as_uri())
    with pytest.raises(ParouNoSiafi, match="não mudou"):
        trocar_representacao(page, SEL, OUTRO, timeout_ms=1500, espera_captcha_ms=1500)


# Perfil novo da ferramenta: sem Representações Recentes. A tela simula o formulário real (ids/classes das telas salvas).
_FORMULARIO = """
<representacao-atual>Procurador de: OUTRA UNIDADE 99.999.999/0001-99</representacao-atual>
<button id="avatar-dropdown-trigger">avatar</button>
<form onsubmit="return false">
 <input id="input-representar-cpfcnpj" type="text" onchange="window.cnpjDigitado=this.value">
 <br-select name="perfil-select"><div class="ng-select-container" onclick="window.abriu=true;document.getElementById('lista').style.display='block'"><div class="ng-placeholder">Digite um perfil</div><input role="combobox"></div>
  <div id="lista" class="ng-dropdown-panel" style="display:none">{opcoes}</div></br-select>
 <button type="submit" id="rep" disabled onclick="document.querySelector('representacao-atual').textContent='Procurador de: BATALHAO 11.222.333/0001-81'">Representar</button>
</form>
<script>document.querySelectorAll('.ng-option').forEach(o => o.onclick = () => {{ window.perfil = o.textContent.trim();
  document.getElementById('lista').style.display = 'none'; document.getElementById('rep').disabled = false; }});</script>
"""


def _opcoes(*nomes):
    return "".join(f'<div class="ng-option">{n}</div>' for n in nomes)


def test_trocar_representacao_sem_recentes_digita_o_cnpj_escolhe_procurador_e_representa(page):
    page.set_content(_FORMULARIO.format(opcoes=_opcoes("Procurador", "Sócio")))
    avisos = []
    trocar_representacao(page, SEL, BTL, timeout_ms=3000, avisar=avisos.append, espera_captcha_ms=5000)
    assert page.evaluate("window.perfil") == "Procurador"
    assert BTL in page.locator("#input-representar-cpfcnpj").input_value().replace(".", "").replace("/", "").replace("-", "")
    assert page.locator("representacao-atual").text_content() == "Procurador de: BATALHAO 11.222.333/0001-81"
    assert any("Procurador" in a for a in avisos)


def test_perfil_procurador_ausente_para_e_lista_os_perfis(page):
    page.set_content(_FORMULARIO.format(opcoes=_opcoes("Sócio", "Dirigente")))
    with pytest.raises(ParouNoSiafi, match="Sócio, Dirigente"):
        trocar_representacao(page, SEL, BTL, timeout_ms=3000, espera_captcha_ms=1500)


def test_perfil_ambiguo_para(page):
    page.set_content(_FORMULARIO.format(opcoes=_opcoes("Procurador A", "Procurador B")))
    with pytest.raises(ParouNoSiafi, match="Esperava um perfil"):
        trocar_representacao(page, SEL, BTL, timeout_ms=3000, espera_captcha_ms=1500)


def test_trocar_representacao_cnpj_fora_da_lista_usa_o_formulario_e_para_se_nao_listar_perfis(page):
    page.goto((HTML / "clique_para_representar.html").as_uri())  # HTML estático: o formulário não carrega perfis
    with pytest.raises(ParouNoSiafi, match="perfis|Procurador|disponível"):
        trocar_representacao(page, SEL, "99999999000199", timeout_ms=1500, espera_captcha_ms=1500)


def test_boas_vindas_do_cnpj_certo(page):
    page.goto((HTML / "TELA_INICIAL_EFD.html").as_uri())
    conferir_boas_vindas(page, SEL, BTL, timeout_ms=3000)


def test_boas_vindas_de_outro_cnpj_para(page):
    page.goto((HTML / "TELA_INICIAL_EFD.html").as_uri())
    with pytest.raises(ParouNoSiafi, match="outro CNPJ"):
        conferir_boas_vindas(page, SEL, "99999999000199", timeout_ms=3000)


def test_boas_vindas_ausente_para(page):
    page.set_content("<html></html>")
    with pytest.raises(ParouNoSiafi, match="boas-vindas"):
        conferir_boas_vindas(page, SEL, BTL, timeout_ms=500)


def _busca(*servicos: tuple[str, str]) -> str:
    """Página de busca: Enter mostra os resultados (título + descrição); o clique em um deles abre uma aba nova."""
    blocos = "".join(
        '<div class="servico-busca"><p class="grupo servico-busca-titulo"><a href="#" '
        f"onclick=\"window.open('about:blank');window.escolhido='{t}';return false\">{t}</a></p>"
        f'<p class="servico text-up-01">{d}</p></div>' for t, d in servicos)
    return ('<input id="searchbox" onkeydown="if(event.key===\'Enter\')document.getElementById(\'r\').innerHTML='
            f'document.getElementById(\'t\').innerHTML"><div id="r"></div><template id="t">{blocos}</template>')


_QUATRO = (("Outro serviço", "Consulte algo"), ("EFD-Reinf", "Declare retenções de tributos e outras informações."),
           ("EFD-Reinf - Ajuda", "Veja como usar"), ("Minhas Retenções", "Consulta de retenções"))


def test_abrir_reinf_escolhe_pelo_titulo_e_pela_descricao_entre_varios_resultados(page):
    page.set_content(_busca(*_QUATRO))
    nova = abrir_reinf(page, SEL, "EFD-Reinf", timeout_ms=5000)
    assert nova is not page and page.evaluate("window.escolhido") == "EFD-Reinf"


def test_abrir_reinf_sem_o_servico_para_e_lista_os_resultados(page):
    page.set_content(_busca(("Outro serviço", "x"), ("EFD-Reinf", "Descrição diferente")))
    with pytest.raises(ParouNoSiafi, match="achei 0.*outro servico"):
        abrir_reinf(page, SEL, "x", timeout_ms=3000)


def test_abrir_reinf_com_dois_iguais_para(page):
    page.set_content(_busca(("EFD-Reinf", "Declare retenções de tributos A"), ("EFD-Reinf", "Declare retenções de tributos B")))
    with pytest.raises(ParouNoSiafi, match="achei 2"):
        abrir_reinf(page, SEL, "x", timeout_ms=3000)


def test_garantir_login_acha_outra_aba_da_receita_ja_logada(_browser):
    """O login abriu em outra aba: a aba que o script segura ainda mostra a página de antes."""
    contexto = _browser.new_context()
    segurada, outra = contexto.new_page(), contexto.new_page()
    outra.goto((HTML / "PESQUISADO-EFD.html").as_uri())
    segurada.set_content("<html></html>")
    sel = {**SEL, "receita_trecho_url": "PESQUISADO-EFD"}
    assert garantir_login(segurada, sel, timeout_ms=2000) is outra
    contexto.close()


def test_garantir_login_recarrega_o_portal_e_ve_a_sessao(page):
    sel = {**SEL, "receita_url_inicial": (HTML / "PESQUISADO-EFD.html").as_uri(), "receita_trecho_url": "nenhuma-aba"}
    page.set_content("<html></html>")
    assert garantir_login(page, sel, timeout_ms=3000) is page


def test_garantir_login_sem_sessao_para_e_diz_onde_a_aba_esta(page):
    sel = {**SEL, "receita_url_inicial": (HTML / "TELA_INICIAL_EFD.html").as_uri(), "receita_trecho_url": "nenhuma-aba"}
    page.set_content("<html></html>")
    with pytest.raises(ParouNoSiafi, match="sessão iniciada"):
        garantir_login(page, sel, timeout_ms=800)


_FORM_COM_CAPTCHA = """
<representacao-atual>Procurador de: OUTRA UNIDADE 99.999.999/0001-99</representacao-atual>
<button id="avatar-dropdown-trigger">avatar</button>
<button aria-label="Fechar Menu" onclick="window.fechou=true">x</button>
<form onsubmit="return false">
 <input id="input-representar-cpfcnpj" type="text">
 <br-select name="perfil-select"><div class="ng-select-container" style="width:200px;height:30px" onclick="document.getElementById('lista').style.display='block'">perfil</div>
  <div id="lista" class="ng-dropdown-panel" style="display:none"><div class="ng-option" id="opt">Procurador</div></div></br-select>
 <button type="submit" id="rep" disabled onclick="window.cliques=(window.cliques||0)+1;document.querySelector('representacao-atual').textContent='Procurador de: BATALHAO 11.222.333/0001-81'">Representar</button>
</form>
<script>
 document.getElementById('opt').onclick = () => { document.getElementById('lista').style.display = 'none';
   setTimeout(() => document.getElementById('rep').disabled = false, 1500); };  // o "captcha": só habilita depois de um tempo
</script>
"""


def test_captcha_e_do_usuario_o_botao_so_e_clicado_depois_que_habilita_e_o_menu_fecha(page):
    page.set_content(_FORM_COM_CAPTCHA)
    avisos = []
    trocar_representacao(page, SEL, BTL, timeout_ms=3000, avisar=avisos.append, espera_captcha_ms=8000)
    assert page.evaluate("window.cliques") == 1  # clicou uma vez, só depois de habilitar
    assert page.evaluate("window.fechou") is True
    assert any("captcha" in a and "eu não resolvo" in a for a in avisos)


def test_menu_ja_na_representacao_certa_fecha_pelo_x(page):
    page.goto((HTML / "clique_para_representar.html").as_uri())  # já mostra a representação do batalhão
    page.evaluate("document.addEventListener('click', e => { const b = e.target.closest('button'); "
                  "if (b && b.getAttribute('aria-label') === 'Fechar Menu') window.fechou = true; })")
    trocar_representacao(page, SEL, BTL, timeout_ms=3000, espera_captcha_ms=1500)
    assert page.evaluate("window.fechou") is True


def test_abrir_reinf_abre_a_barra_de_pesquisa_pela_lupa_antes_de_digitar(page):
    page.set_content(
        "<button aria-label='Abrir Busca' onclick=\"document.getElementById('searchbox').style.display='block'\">lupa</button>"
        "<input id='searchbox' style='display:none' onkeydown=\"if(event.key==='Enter')document.getElementById('r').innerHTML="
        "'<div class=servico-busca><p class=servico-busca-titulo><a href=# onclick=window.open()>EFD-Reinf</a></p>"
        "<p class=servico>Declare retenções de tributos</p></div>'\"><div id='r'></div>")
    nova = abrir_reinf(page, SEL, "EFD-Reinf", timeout_ms=5000)
    assert nova is not page


def test_abrir_reinf_digita_as_teclas_e_so_pesquisa_no_enter(page):
    """A barra só reage a keyup (como as barras Angular): colar o texto de uma vez não faria nada."""
    page.set_content(
        "<input id='searchbox' onkeyup=\"window.teclas=(window.teclas||0)+1\" "
        "onkeydown=\"if(event.key==='Enter')document.getElementById('r').innerHTML="
        "'<div class=servico-busca><p class=servico-busca-titulo><a href=# onclick=window.open()>EFD-Reinf</a></p>"
        "<p class=servico>Declare retenções de tributos</p></div>'\"><div id='r'></div>")
    abrir_reinf(page, SEL, "EFD-Reinf", timeout_ms=5000)
    assert page.evaluate("window.teclas") >= len("EFD-Reinf")


def test_busca_visivel_e_clicada_direto_sem_precisar_da_lupa(page):
    page.set_content(
        "<input id='searchbox' onkeydown=\"if(event.key==='Enter')document.getElementById('r').innerHTML="
        "'<div class=servico-busca><p class=servico-busca-titulo><a href=# onclick=window.open()>EFD-Reinf</a></p>"
        "<p class=servico>Declare retenções de tributos</p></div>'\"><div id='r'></div>")  # sem botão de lupa nenhum
    assert abrir_reinf(page, SEL, "EFD-Reinf", timeout_ms=5000) is not page


def test_busca_escondida_e_sem_lupa_foca_por_script_e_digita(page):
    page.set_content(
        "<input id='searchbox' style='width:0;height:0;border:0;padding:0' onkeydown=\"if(event.key==='Enter')window.enter=this.value\">")
    with pytest.raises(ParouNoSiafi, match="resultado"):  # não achou resultados, mas chegou a digitar e dar Enter
        abrir_reinf(page, SEL, "EFD-Reinf", timeout_ms=1500)


def test_sem_barra_de_pesquisa_para_rapido_e_diz_o_que_falta(page):
    page.set_content("<html></html>")
    with pytest.raises(ParouNoSiafi, match="barra de pesquisa"):
        abrir_reinf(page, SEL, "EFD-Reinf", timeout_ms=1500)


def test_barra_coberta_por_camada_cai_para_o_foco_e_o_erro_diz_o_que_esta_por_cima(page):
    """Uma camada transparente cobre a barra: o clique não completa, o foco por script não deixa o texto entrar
    (campo somente leitura) e o erro mostra quem está por cima."""
    page.set_content(
        "<input id='searchbox' readonly style='position:absolute;left:10px;top:10px;width:300px;height:30px'>"
        "<div class='search-results-backdrop' style='position:absolute;left:0;top:0;width:500px;height:300px'></div>")
    with pytest.raises(ParouNoSiafi, match="por cima do centro: div.search-results-backdrop"):
        abrir_reinf(page, SEL, "EFD-Reinf", timeout_ms=1500)


def test_primeira_letra_devagar_e_o_restante_rapido(page):
    page.set_content(
        "<input id='searchbox' onkeyup=\"if (event.key.length === 1 && !event.ctrlKey) (window.t = window.t || []).push(performance.now())\">")
    from siafi_core.telas.receita import PAUSA_APOS_PRIMEIRA_LETRA_MS
    with pytest.raises(ParouNoSiafi):  # sem resultados, mas já digitou
        abrir_reinf(page, SEL, "EFD-Reinf", timeout_ms=1000)
    t = page.evaluate("window.t")
    intervalos = [b - a for a, b in zip(t, t[1:])]
    assert len(t) >= len("EFD-Reinf")
    assert intervalos[0] >= PAUSA_APOS_PRIMEIRA_LETRA_MS * 0.8  # pausa depois da primeira letra
    assert sum(intervalos[1:]) / len(intervalos[1:]) < 100  # o restante entra rápido


def test_abrir_reinf_aceita_o_titulo_completo_do_servico_quando_so_ele_aparece(page):
    page.set_content(_busca(("Minhas Retenções e Outras Informações Fiscais (EFD-Reinf)",
                             "Declare retenções de tributos e outras informações sujeitas à EFD-Reinf.")))
    nova = abrir_reinf(page, SEL, "Minhas Retenções e Outras Informações Fiscais (EFD-Reinf)", timeout_ms=5000)
    assert nova is not page


def _boas_vindas(linha: str) -> str:
    return f"<app-home><p>Bem vindo !</p><p>{linha}</p><br><p> A Escrituração Fiscal Digital - EFD-Reinf é um módulo do SPED. </p></app-home>"


@pytest.mark.parametrize("linha", ["11222333000181 - UNIDADE GESTORA EXEMPLO", "11.222.333/0001-81 - UNIDADE GESTORA EXEMPLO",
                                    "  11.222.333/0001-81  -  BTL DE SUPR - ARMAMENTO  ", "11222333000181&nbsp;&ndash;&nbsp;BTL",
                                    "CNPJ: 11.222.333/0001-81 | BTL"])
def test_boas_vindas_com_ou_sem_mascara_hifen_no_nome_e_outros_separadores(page, linha):
    page.set_content(_boas_vindas(linha))
    conferir_boas_vindas(page, SEL, BTL, timeout_ms=2000)


def test_boas_vindas_espera_a_linha_do_cnpj_que_carrega_depois_do_bem_vindo(page):
    page.set_content("<div><div><app-home><p>Bem vindo !</p></app-home></div></div>"
                     "<script>setTimeout(() => document.querySelector('app-home').insertAdjacentHTML('beforeend',"
                     "'<p>11222333000181 - BTL</p>'), 1500)</script>")
    conferir_boas_vindas(page, SEL, BTL, timeout_ms=5000)


def test_boas_vindas_mascarada_de_outro_cnpj_para(page):
    page.set_content(_boas_vindas("99.999.999/0001-99 - OUTRA UNIDADE"))
    with pytest.raises(ParouNoSiafi, match="outro CNPJ"):
        conferir_boas_vindas(page, SEL, BTL, timeout_ms=2000)


def test_boas_vindas_sem_cnpj_para_e_mostra_so_o_formato(page):
    page.set_content("<app-home><p>Bem vindo !</p><p>Contribuinte 12 BATALHAO</p></app-home>")
    with pytest.raises(ParouNoSiafi, match=r"Formato lido: X+ X+ !X+ 99 X+"):
        conferir_boas_vindas(page, SEL, BTL, timeout_ms=1500)


def test_barra_com_texto_antigo_e_limpa_antes_de_digitar(page):
    page.set_content(
        "<input id='searchbox' value='pesquisa antiga' onkeydown=\"if(event.key==='Enter')window.valor=this.value\">")
    with pytest.raises(ParouNoSiafi):  # sem resultados, mas o que foi digitado tem que ser só o texto novo
        abrir_reinf(page, SEL, "EFD-Reinf", timeout_ms=1000)
    assert page.evaluate("window.valor") == "EFD-Reinf"
