import re
from dataclasses import dataclass

from siafi_core import campos
from siafi_core.dinheiro import para_centavos
from siafi_core.erros import ParouNoSiafi

TELA = "EFD-Reinf"


@dataclass(frozen=True)
class LinhaTotalizador:
    natureza: str
    codigo_receita: str
    base_centavos: int
    retido_centavos: int


def _reais(centavos: int) -> str:
    return f"{centavos // 100},{centavos % 100:02d}"


def _numero(texto: str) -> int:
    """'R$ 1.234,56' -> 123456; '-' -> 0."""
    limpo = texto.replace("R$", "").strip()
    return 0 if limpo in ("", "-") else para_centavos(limpo)


def _parar_se_mensagem_de_erro(page, sel: dict, passo: str) -> None:
    for mensagem in page.locator(sel["reinf_mensagens"]).all():
        if "success" not in (mensagem.get_attribute("class") or ""):
            raise ParouNoSiafi(TELA, passo, mensagem.inner_text().strip()[:300])


def _forma(valor: str) -> str:
    return campos.forma(valor)


def _estado_campo(page, seletor: str) -> str:
    return campos.estado_campo(page, seletor)


def _clicar(page, seletor: str, passo: str, timeout_ms: int = 10000) -> None:
    campos.clicar(page, seletor, passo, TELA, timeout_ms)


def _visivel(page, seletor: str) -> bool:
    return campos.visivel(page, seletor)


def _preencher(page, seletor: str, valor: str, passo: str, so_digitos: bool = False) -> None:
    campos.preencher(page, seletor, valor, passo, TELA, so_digitos)


def _escolher(page, seletor: str, valor: str, passo: str) -> None:
    campos.escolher(page, seletor, valor, passo, TELA)


def _garantir_tipo_cnpj(page, sel: dict) -> None:
    """O tipo de inscrição do estabelecimento já vem como '1 - CNPJ' por padrão: só mexe se estiver diferente.
    Se a lista vier vazia (o Reinf mostra o padrão sem listar opções), segue sem escolher."""
    campo = page.locator(sel["reinf_tipo_estab"])
    if not campo.count():
        return
    dados = campo.first.evaluate("e => ({v: e.value, opcoes: [...(e.options || [])].map(o => o.value)})")
    if dados["v"] == "1" or not dados["opcoes"]:
        return
    _escolher(page, sel["reinf_tipo_estab"], "1", "escolher o tipo de inscrição")


def abrir_inclusao_r4020(page, sel: dict, timeout_ms: int = 30000) -> None:
    """Chega ao formulário do R-4020 a partir de onde a tela estiver: já no formulário, na escolha do tipo (R-4010,
    R-4020...) ou em qualquer tela (pelo menu Rendimentos Pagos/Creditados > Incluir pagamento/crédito)."""
    if _visivel(page, sel["reinf_periodo"]):
        return
    if not _visivel(page, sel["reinf_botao_r4020"]):
        try:
            page.hover(sel["reinf_menu_r4000"], timeout=10000)
        except Exception as erro:
            raise ParouNoSiafi(TELA, "abrir o menu R-4000", "Não consegui passar o mouse no menu Rendimentos Pagos/Creditados") from erro
        _clicar(page, sel["reinf_menu_incluir"], "abrir Incluir pagamento/crédito")
    _clicar(page, sel["reinf_botao_r4020"], "escolher o R-4020")
    try:
        page.wait_for_selector(sel["reinf_periodo"], timeout=timeout_ms)
    except Exception as erro:
        raise ParouNoSiafi(TELA, "abrir a inclusão R-4020", "A tela de inclusão do R-4020 não abriu") from erro


def preencher_identificacao(page, sel: dict, periodo: str, cnpj_estab: str, cnpj_benef: str,
                            timeout_ms: int = 30000) -> None:
    """Período, estabelecimento (CNPJ do batalhão) e CNPJ do beneficiário; depois Continuar."""
    _preencher(page, sel["reinf_periodo"], periodo, "preencher o período", so_digitos=True)
    _garantir_tipo_cnpj(page, sel)
    _preencher(page, sel["reinf_num_estab"], cnpj_estab, "preencher o estabelecimento", so_digitos=True)
    _preencher(page, sel["reinf_cnpj_benef"], cnpj_benef, "preencher o CNPJ do beneficiário", so_digitos=True)
    try:
        page.get_by_role("button", name="Continuar", exact=True).click(timeout=10000)
    except Exception as erro:
        raise ParouNoSiafi(TELA, "continuar", "Não consegui clicar em Continuar na identificação do evento") from erro
    try:
        page.wait_for_selector(sel["reinf_incluir_natureza"], timeout=timeout_ms)
    except Exception as erro:
        _parar_se_mensagem_de_erro(page, sel, "continuar")
        raise ParouNoSiafi(TELA, "continuar", "O Reinf não mostrou a área de naturezas de rendimento") from erro


def _salvar_modal(page, campo: str, passo: str) -> None:
    """Clica no 'Salvar' do modal que contém o campo (exato: nunca em 'Salvar rascunho')."""
    modal = page.locator(campo).locator("xpath=ancestor::*[.//button[normalize-space()='Salvar']][1]")
    modal.locator("xpath=.//button[normalize-space()='Salvar']").first.click()
    try:
        page.wait_for_selector(campo, state="hidden", timeout=15000)
    except Exception as erro:
        raise ParouNoSiafi(TELA, passo, "O Reinf não aceitou o que foi preenchido (o quadro continuou aberto)") from erro


def incluir_natureza(page, sel: dict, grupo: str, natureza: str) -> None:
    _clicar(page, sel["reinf_incluir_natureza"], "abrir o quadro da natureza")
    page.wait_for_selector(sel["reinf_grupo"], state="visible")
    _escolher(page, sel["reinf_grupo"], grupo, "escolher o grupo do rendimento")
    _escolher(page, sel["reinf_natureza"], natureza, "escolher a natureza do rendimento")
    _salvar_modal(page, sel["reinf_natureza"], "salvar a natureza do rendimento")


def _abrir_quadro_do_pagamento(page, sel: dict, natureza: str) -> None:
    """Clica no "Incluir Novo" do bloco da natureza `natureza`, achada pelo código. Para se não houver exatamente um bloco."""
    if not re.fullmatch(r"1\d{4}", natureza):
        raise ParouNoSiafi(TELA, "abrir o quadro do detalhamento", "Código de natureza inválido")
    blocos = page.locator(sel["reinf_bloco_natureza"].replace("{codigo}", natureza))
    if blocos.count() != 1:
        presentes = [t.strip() for t in page.locator(sel["reinf_rotulos_naturezas"]).all_text_contents()]
        raise ParouNoSiafi(TELA, "abrir o quadro do detalhamento",
                           f"Esperava 1 bloco da natureza {natureza} e achei {blocos.count()} (naturezas na tela: {'; '.join(presentes) or 'nenhuma'})")
    botao = blocos.first.locator(sel["reinf_botao_pagamento_no_bloco"])
    if botao.count() != 1:
        raise ParouNoSiafi(TELA, "abrir o quadro do detalhamento", f"Não achei o botão Incluir Novo da natureza {natureza}")
    try:
        botao.first.evaluate("b => { const d = b.closest('details'); if (d) d.open = true; }")  # bloco recolhido: abre
        botao.first.click(timeout=10000)
    except Exception as erro:
        raise ParouNoSiafi(TELA, "abrir o quadro do detalhamento", f"Não consegui clicar no Incluir Novo da natureza {natureza}") from erro


def incluir_pagamento(page, sel: dict, natureza: str, data_fato: str, partes: list[tuple[str, int, int]],
                      observacao: str) -> None:
    """Detalhamento sob a natureza de código `natureza` (ex.: '17002'). `partes` = (campo, base, retenção) com campo
    AGREGADA, IR, CSLL, COFINS ou PIS. Valor bruto = a base (os impostos repetem a mesma base; as bases devem ser iguais)."""
    bases = {base for _, base, _ in partes}
    if len(bases) != 1:
        raise ParouNoSiafi(TELA, "preencher o valor bruto", "As bases dos impostos deste detalhamento são diferentes")
    _abrir_quadro_do_pagamento(page, sel, natureza)
    page.wait_for_selector(sel["reinf_data_fato"], state="visible")
    _preencher(page, sel["reinf_data_fato"], data_fato, "preencher a data do fato gerador", so_digitos=True)
    _preencher(page, sel["reinf_valor_bruto"], _reais(bases.pop()), "preencher o valor bruto", so_digitos=True)
    for campo, base, retencao in partes:
        chave = campo.lower()
        if f"reinf_base_{chave}" not in sel:
            raise ParouNoSiafi(TELA, "preencher os impostos", f"Imposto desconhecido: {campo}")
        _preencher(page, sel[f"reinf_base_{chave}"], _reais(base), f"preencher a base ({campo})", so_digitos=True)
        _preencher(page, sel[f"reinf_retencao_{chave}"], _reais(retencao), f"preencher a retenção ({campo})", so_digitos=True)
    obs = sel["reinf_obs_pagamento"] if page.locator(sel["reinf_obs_pagamento"]).count() else sel["reinf_obs_pagamento_no_quadro"]
    _preencher(page, obs, observacao, "preencher a observação")
    _salvar_modal(page, sel["reinf_data_fato"], "salvar o pagamento")


def ler_inconsistencias(page) -> int:
    """'Inconsistências (Total:N)' da tela. Parar se não achar o contador."""
    achado = re.search(r"Inconsist[êe]ncias\s*\(Total:\s*(\d+)\)", page.locator("body").text_content())
    if not achado:
        raise ParouNoSiafi(TELA, "conferir as inconsistências", "Não achei o contador de inconsistências do Reinf")
    return int(achado.group(1))


def _mensagens_de_erro(page, sel: dict) -> list[str]:
    """Textos das mensagens do Reinf que não são de sucesso."""
    textos = []
    for mensagem in page.locator(sel["reinf_mensagens"]).all():
        if "success" not in (mensagem.get_attribute("class") or ""):
            textos.append(re.sub(r"\s+", " ", mensagem.inner_text()).strip()[:400])
    return textos


def esperar_totalizador(page, sel: dict, timeout_ms: int, espera_linhas_ms: int = 20000, ao_mensagem=None) -> None:
    """Espera o totalizador (a tela que aparece depois que o USUÁRIO envia) e as linhas da tabela dele.

    A área do totalizador aparece antes da tabela: sem esperar as linhas, a leitura vê a tabela vazia. Se o Reinf mostrar
    uma mensagem de erro: sem `ao_mensagem`, para; com `ao_mensagem`, avisa cada mensagem nova UMA vez e continua esperando
    (o usuário pode clicar em enviar de novo na mesma tela; o script nunca clica). Se a tabela continuar sem linhas depois
    de `espera_linhas_ms`, devolve do mesmo jeito (quem lê para)."""
    fim = timeout_ms
    vistas: set[str] = set()
    while fim > 0:
        if page.locator(sel["reinf_totalizador"]).count():
            try:
                page.wait_for_selector(sel["reinf_totalizador_linhas"], state="attached", timeout=espera_linhas_ms)
            except Exception:
                pass
            return
        for texto in _mensagens_de_erro(page, sel):
            if ao_mensagem is None:
                raise ParouNoSiafi(TELA, "aguardar o envio", texto)
            if texto not in vistas:
                vistas.add(texto)
                ao_mensagem(texto)
        page.wait_for_timeout(1000)
        fim -= 1000
    ultima = f" (última mensagem do Reinf: {sorted(vistas)[-1]})" if vistas else ""
    raise ParouNoSiafi(TELA, "aguardar o envio", "O totalizador não apareceu a tempo" + ultima)


def ler_totalizador(page, sel: dict) -> tuple[str, str, list[LinhaTotalizador]]:
    """(período, CNPJ do beneficiário só dígitos, linhas) do totalizador."""
    dados = [t.strip() for t in page.locator(sel["reinf_totalizador_dados"]).all_text_contents()]
    if len(dados) < 3:
        raise ParouNoSiafi(TELA, "ler o totalizador", "Os dados de identificação do totalizador estão em formato inesperado")
    celulas = page.evaluate("s => [...document.querySelectorAll(s)].map(tr => [...tr.children].map(td => td.textContent.trim()))",
                            sel["reinf_totalizador_linhas"])
    linhas = []
    for c in celulas:
        if len(c) != 6:
            raise ParouNoSiafi(TELA, "ler o totalizador", "A tabela do totalizador está em formato inesperado")
        try:
            linhas.append(LinhaTotalizador(c[0], c[1], _numero(c[2]), _numero(c[3])))
        except ValueError as erro:
            raise ParouNoSiafi(TELA, "ler o totalizador", "Valor do totalizador em formato inesperado") from erro
    if not linhas:
        raise ParouNoSiafi(TELA, "ler o totalizador", "O totalizador não tem nenhuma linha")
    return dados[0], re.sub(r"\D", "", dados[2]), linhas


def incluir_novo_pagamento(page, sel: dict, timeout_ms: int = 20000) -> None:
    """Botão do totalizador que volta para a inclusão de um novo pagamento (não envia nada). Espera a tela de inclusão
    (formulário ou escolha do tipo) aparecer antes de devolver: o Reinf volta rápido e o próximo passo não pode atropelar."""
    try:
        page.get_by_role("button", name="Incluir novo pagamento").click(timeout=10000)
    except Exception as erro:
        raise ParouNoSiafi(TELA, "incluir novo pagamento", "Não consegui clicar em 'Incluir novo pagamento'") from erro
    try:
        page.wait_for_selector(f"{sel['reinf_periodo']}, {sel['reinf_botao_r4020']}", state="visible", timeout=timeout_ms)
    except Exception as erro:
        raise ParouNoSiafi(TELA, "incluir novo pagamento", "A tela de inclusão não voltou depois de 'Incluir novo pagamento'") from erro
