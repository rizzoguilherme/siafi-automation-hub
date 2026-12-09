import re
import unicodedata
from urllib.parse import urlparse

from siafi_core.erros import ParouNoSiafi

TELA = "Receita Federal"
PAUSA_APOS_PRIMEIRA_LETRA_MS = 600  # a barra da Receita só "acorda" depois da primeira letra: o resto pode ir rápido
ATRASO_DEMAIS_LETRAS_MS = 25


def _mascara_cnpj(cnpj: str) -> str:
    return f"{cnpj[:2]}.{cnpj[2:5]}.{cnpj[5:8]}/{cnpj[8:12]}-{cnpj[12:]}"


def conectar_receita(playwright, sel: dict, porta: int):
    """Conecta ao Chrome da ferramenta e devolve (contexto, aba) da Receita. Nunca faz login.

    Se a única aba aberta ainda não for da Receita, leva essa mesma aba ao portal (não abre aba nova)."""
    from siafi_core.conexao import conectar_chrome

    browser = conectar_chrome(playwright, porta)
    abas = [p for c in browser.contexts for p in c.pages]
    receita = [p for p in abas if sel["receita_trecho_url"] in p.url]
    if len(receita) == 1:
        return receita[0].context, receita[0]
    if len(receita) > 1 or len(abas) != 1:
        raise ParouNoSiafi(TELA, "achar a aba da Receita",
                           "Deixe só uma aba aberta no Chrome da ferramenta (a da Receita ou a do SIAFI) e rode de novo")
    abas[0].goto(sel["receita_url_inicial"])
    return abas[0].context, abas[0]


def esta_logado(page, sel: dict) -> bool:
    return page.locator(sel["receita_logado"]).count() > 0


def garantir_login(aba, sel: dict, timeout_ms: int = 20000):
    """Confirma a sessão iniciada e devolve a aba logada.

    O login do gov.br pode acontecer em outra aba ou redirecionar: a aba que o script segura pode ainda mostrar a página
    de antes do login. Olha todas as abas da Receita e, se nenhuma mostrar a sessão, recarrega o portal."""
    for p in aba.context.pages:
        if sel["receita_trecho_url"] in p.url and esta_logado(p, sel):
            return p
    aba.goto(sel["receita_url_inicial"])
    try:
        aba.wait_for_selector(sel["receita_logado"], state="attached", timeout=timeout_ms)
    except Exception as erro:
        host = urlparse(aba.url).hostname or "?"
        raise ParouNoSiafi(TELA, "conferir o login", f"Não vi a sessão iniciada na Receita (a aba está em: {host})") from erro
    return aba


def representando(page, sel: dict, cnpj: str) -> bool:
    """A representação atual (quadro 'Procurador de') já é o CNPJ pedido?"""
    atual = page.locator(sel["receita_representacao_atual"])
    return atual.count() > 0 and _mascara_cnpj(cnpj) in atual.first.text_content()


def _representar_pelo_formulario(page, sel: dict, cnpj: str, timeout_ms: int) -> None:
    """Digita o CNPJ, escolhe o perfil (Procurador) e clica em Representar. Para se algo não bater."""
    campo = page.locator(sel["receita_campo_cnpj"])
    if not campo.is_visible():
        page.click(sel["receita_expandir_troca"])
    campo.fill(cnpj)
    if re.sub(r"\D", "", campo.input_value()) != cnpj:
        raise ParouNoSiafi(TELA, "trocar a representação", "O campo do CNPJ não ficou com o valor esperado")
    campo.press("Tab")
    try:
        page.click(sel["receita_perfil_input"], timeout=timeout_ms)
        page.wait_for_selector(sel["receita_perfil_opcao"], timeout=timeout_ms)
    except Exception as erro:
        raise ParouNoSiafi(TELA, "trocar a representação",
                           "A Receita não listou perfis de representação para esse CNPJ") from erro
    opcoes = page.locator(sel["receita_perfil_opcao"])
    textos = [t.strip() for t in opcoes.all_text_contents()]
    nome = sel["receita_perfil_nome"].upper()
    escolha = [i for i, t in enumerate(textos) if t.upper() == nome] or [i for i, t in enumerate(textos) if nome in t.upper()]
    if len(escolha) != 1:
        raise ParouNoSiafi(TELA, "trocar a representação",
                           f"Esperava um perfil '{sel['receita_perfil_nome']}' e a lista tem: {', '.join(textos) or 'nada'}")
    opcoes.nth(escolha[0]).click()


def _esperar_representacao(page, sel: dict, cnpj: str, timeout_ms: int, botao=None) -> None:
    """Espera a representação ficar no CNPJ pedido. Se há `botao` (Representar do formulário), clica nele uma vez, assim
    que ele estiver habilitado: se a Receita pedir captcha, ele só habilita depois que VOCÊ resolver. Nunca resolve captcha."""
    clicou = False
    decorrido = 0
    while decorrido < timeout_ms:
        if representando(page, sel, cnpj):
            return
        if botao is not None and not clicou and botao.count() and botao.first.is_enabled():
            botao.first.click()
            clicou = True
        page.wait_for_timeout(500)
        decorrido += 500
    raise ParouNoSiafi(TELA, "trocar a representação",
                       "A representação não mudou para o CNPJ pedido (se a Receita pediu captcha, ele precisa ser resolvido na tela)")


def fechar_menu(page, sel: dict) -> None:
    """Fecha o menu do usuário pelo X (se estiver aberto), para liberar a barra de pesquisa."""
    botao = page.locator(sel["receita_fechar_menu"])
    for i in range(botao.count()):
        if botao.nth(i).is_visible():
            botao.nth(i).click()
            return


def trocar_representacao(page, sel: dict, cnpj: str, timeout_ms: int = 30000, avisar=None, espera_captcha_ms: int = 180000) -> None:
    """Usuário > Representar no CNPJ pedido. Se já é ele, não faz nada. Usa as Representações Recentes se o CNPJ estiver
    lá; senão digita o CNPJ e escolhe o perfil Procurador (perfil novo da ferramenta não tem recentes). Depois fecha o
    menu pelo X. O captcha, se a Receita pedir, é do usuário: o script espera."""
    avisar = avisar or (lambda texto: None)
    page.click(sel["receita_avatar"])
    try:
        page.wait_for_selector(sel["receita_campo_cnpj"], state="attached", timeout=timeout_ms)
    except Exception as erro:
        raise ParouNoSiafi(TELA, "trocar a representação", "O menu de representação não abriu") from erro
    if representando(page, sel, cnpj):
        fechar_menu(page, sel)
        return
    cartoes = page.locator(sel["receita_cartao_representacao"]).filter(has_text=_mascara_cnpj(cnpj))
    if cartoes.count() > 1:
        raise ParouNoSiafi(TELA, "trocar a representação", "O CNPJ aparece mais de uma vez nas representações recentes")
    aviso_captcha = (f"Se a Receita pedir captcha, resolva-o na tela (eu não resolvo). Aguardo até "
                     f"{espera_captcha_ms // 60000} minutos...")
    if cartoes.count() == 1:
        avisar("Representando pelo cartão das Representações Recentes...")
        cartoes.first.locator(sel["receita_botao_representar"]).click()
        avisar(aviso_captcha)
        _esperar_representacao(page, sel, cnpj, espera_captcha_ms)
    else:
        avisar("O batalhão não está nas Representações Recentes: digitando o CNPJ e escolhendo o perfil Procurador...")
        _representar_pelo_formulario(page, sel, cnpj, timeout_ms)
        avisar(aviso_captcha)
        _esperar_representacao(page, sel, cnpj, espera_captcha_ms, botao=page.locator(sel["receita_botao_representar_form"]))
    fechar_menu(page, sel)


def _diagnostico_busca(page, sel: dict) -> str:
    """O que há com a barra de pesquisa: quantos elementos, o tamanho e o que está por cima do centro dela."""
    try:
        return page.evaluate(
            """s => { const els = document.querySelectorAll(s); if (!els.length) return 'a barra não existe nesta página';
                const r = els[0].getBoundingClientRect();
                const topo = document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2);
                const nome = topo ? topo.tagName.toLowerCase() + '.' + String(topo.className).slice(0, 50) : 'nada';
                return `elementos com esse id: ${els.length}; tamanho: ${Math.round(r.width)}x${Math.round(r.height)}; ` +
                       `por cima do centro: ${nome}`; }""", sel["receita_busca"])
    except Exception:
        return "sem diagnóstico"


def _focar_busca(page, sel: dict):
    """Põe o foco na barra de pesquisa: clique direto; se não der, pela lupa; se não der, foco por script. Nenhuma
    tentativa espera mais de 5 segundos."""
    campo = page.locator(sel["receita_busca"])
    if not campo.count():
        raise ParouNoSiafi(TELA, "pesquisar o serviço", "Não achei a barra de pesquisa da Receita nesta página")
    alvo = campo.first
    try:
        if not alvo.is_visible():
            lupa = page.locator(sel["receita_abrir_busca"] + ":visible")
            if lupa.count():
                lupa.first.click(timeout=5000)
        alvo.click(timeout=5000)
        return alvo
    except Exception:
        pass
    alvo.evaluate("e => e.focus()")  # foco por script; o texto vai pelo teclado
    return alvo


def abrir_reinf(page, sel: dict, texto_servico: str, timeout_ms: int = 60000):
    """Pesquisa o serviço, confere que há um único resultado e o abre. Devolve a aba nova do Reinf."""
    campo = _focar_busca(page, sel)
    # Se já houver texto pesquisado, o teclado escreveria ao lado dele: limpa antes de digitar.
    try:
        campo.fill("", timeout=2000)
    except Exception:
        pass
    page.keyboard.press("Control+A")
    page.keyboard.press("Backspace")
    # Teclas de verdade (a barra reage a keyup/keydown): a primeira letra devagar, com uma pausa; o restante rápido.
    page.keyboard.type(texto_servico[0])
    page.wait_for_timeout(PAUSA_APOS_PRIMEIRA_LETRA_MS)
    page.keyboard.type(texto_servico[1:], delay=ATRASO_DEMAIS_LETRAS_MS)
    page.wait_for_timeout(400)  # deixa a barra assentar (ela filtra sugestões enquanto digita)
    if campo.input_value().strip() != texto_servico:
        raise ParouNoSiafi(TELA, "pesquisar o serviço",
                           "O texto da pesquisa não ficou na barra de pesquisa. " + _diagnostico_busca(page, sel))
    page.keyboard.press("Enter")
    try:
        page.wait_for_selector(sel["receita_bloco_servico"], timeout=timeout_ms)
    except Exception as erro:
        raise ParouNoSiafi(TELA, "pesquisar o serviço",
                           f"A pesquisa não trouxe resultado (a aba está em: {urlparse(page.url).hostname or '?'})") from erro
    blocos = page.locator(sel["receita_bloco_servico"])
    titulos = []
    escolhidos = []
    for i in range(blocos.count()):
        titulo = _normalizar_texto(blocos.nth(i).locator(sel["receita_titulo_servico"]).first.text_content() or "")
        descricao = _normalizar_texto(blocos.nth(i).locator(sel["receita_descricao_servico"]).first.text_content() or "")
        titulos.append(titulo)
        if _normalizar_texto(sel["receita_servico_titulo"]) in titulo and \
                descricao.startswith(_normalizar_texto(sel["receita_servico_descricao"])):
            escolhidos.append(i)
    if len(escolhidos) != 1:
        raise ParouNoSiafi(TELA, "pesquisar o serviço",
                           f"Esperava 1 serviço com '{sel['receita_servico_titulo']}' no título e achei {len(escolhidos)}. "
                           f"Resultados da pesquisa: {'; '.join(titulos)}")
    with page.context.expect_page(timeout=timeout_ms) as nova:
        blocos.nth(escolhidos[0]).locator(sel["receita_titulo_servico"]).first.click()
    return nova.value


def _normalizar_texto(texto: str) -> str:
    """Sem acento, sem diferença de maiúsculas e com os espaços colapsados (para comparar títulos)."""
    sem_acento = unicodedata.normalize("NFKD", texto).encode("ascii", "ignore").decode()
    return re.sub(r"\s+", " ", sem_acento).strip().casefold()


_REGEX_CNPJ = r"\d{2}\.?\d{3}\.?\d{3}/?\d{4}-?\d{2}"


def _forma(texto: str) -> str:
    """Só o formato do texto (letras viram X, dígitos viram 9), para diagnóstico sem expor CNPJ nem nome."""
    return re.sub(r"\d", "9", re.sub(r"[^\W\d_]", "X", re.sub(r"\s+", " ", texto).strip()))[:80]


def conferir_boas_vindas(page, sel: dict, cnpj: str, timeout_ms: int = 90000) -> None:
    """A página do Reinf diz 'Bem vindo !' e, no `app-home`, '<CNPJ> - <nome>' com o CNPJ do batalhão? Senão, para.

    A linha do CNPJ pode chegar depois do 'Bem vindo !' (carrega depois): espera ela aparecer. Aceita o CNPJ com ou sem
    máscara, em qualquer lugar do texto do `app-home`."""
    home = sel["reinf_boas_vindas"]
    try:
        page.wait_for_selector(f"{home}:has-text('Bem')", timeout=timeout_ms)
    except Exception as erro:
        raise ParouNoSiafi("EFD-Reinf", "abrir o Reinf",
                           "A tela de boas-vindas do Reinf não apareceu. Faça a autenticação na aba nova e rode de novo") from erro
    try:
        page.wait_for_function(
            "([s, r]) => { const e = document.querySelector(s); return !!e && new RegExp(r).test(e.textContent); }",
            arg=[home, _REGEX_CNPJ], timeout=min(timeout_ms, 30000))
    except Exception as erro:
        texto = page.locator(home).first.text_content() or ""
        raise ParouNoSiafi("EFD-Reinf", "conferir o contribuinte",
                           f"Não achei, nas boas-vindas do Reinf, o CNPJ do batalhão. Formato lido: {_forma(texto)}") from erro
    texto = page.locator(home).first.text_content() or ""
    lidos = {re.sub(r"\D", "", m.group(0)) for m in re.finditer(_REGEX_CNPJ, texto)}
    if cnpj not in lidos:
        raise ParouNoSiafi("EFD-Reinf", "conferir o contribuinte", "O Reinf abriu para outro CNPJ, não o do batalhão informado")
