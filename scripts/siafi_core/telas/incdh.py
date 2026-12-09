"""incdh: inclusão de Documento Hábil. Copiar de, Dados Básicos e Dados de Pagamento (recolhimento).

Nunca clica em Verificar Consistência, Salvar Rascunho, Registrar nem Descartar."""
import re
from datetime import date

from siafi_core import campos
from siafi_core.dinheiro import para_centavos
from siafi_core.erros import ParouNoSiafi
from siafi_core.espera import esperar, executar_e_esperar_ajax, parar_se_mensagem

TELA = "incdh"
LIMITE_OBSERVACAO = 468


def _reais(centavos: int) -> str:
    return f"{centavos // 100},{centavos % 100:02d}"


def _data(d: date) -> str:
    return d.strftime("%d/%m/%Y")


def _centavos(texto: str, passo: str) -> int:
    try:
        return para_centavos(texto)
    except ValueError:
        raise ParouNoSiafi(TELA, passo, f"Valor em formato inesperado na tela (formato: {campos.forma(texto)})") from None


def _clicar_e_esperar(page, sel: dict, chave: str, passo: str) -> None:
    executar_e_esperar_ajax(page, lambda: campos.clicar(page, sel[chave], passo, TELA))
    parar_se_mensagem(page, sel, TELA, passo)


def abrir_incdh_limpo(page, sel: dict, timeout_ms: int = 60000) -> None:
    """Digita `incdh`. Para se a tela mostrar um rascunho aberto (Tipo de Documento já preenchido): descartar é com o usuário."""
    passo = "abrir o incdh"
    campos.preencher(page, sel["menu_comando"], "incdh", passo, TELA)
    campos.clicar(page, sel["menu_botao_ir"], passo, TELA)
    esperar(page, sel, sel["incdh_tipo_documento"], TELA, passo, timeout_ms, estado="visible")
    if page.locator(sel["incdh_tipo_documento"]).input_value().strip():
        raise ParouNoSiafi(TELA, passo, "Já existe um rascunho aberto no incdh (Tipo de Documento preenchido). "
                                        "Descarte-o à mão no SIAFI (Descartar) e rode de novo; a ferramenta não descarta")


def copiar_de(page, sel: dict, numero_dh: int, timeout_ms: int = 60000) -> None:
    """Tipo de Documento NP, Copiar de, número da NP de origem, Confirmar."""
    passo = "informar o tipo NP"
    campos.preencher(page, sel["incdh_tipo_documento"], "NP", passo, TELA)
    passo = "abrir o Copiar de"
    _clicar_e_esperar(page, sel, "incdh_botao_copiar_de", passo)
    esperar(page, sel, sel["incdh_copiar_de_numero"], TELA, passo, timeout_ms, estado="visible")
    campos.preencher(page, sel["incdh_copiar_de_numero"], str(numero_dh), "informar o número da NP de origem", TELA, so_digitos=True)
    passo = "confirmar o Copiar de"
    _clicar_e_esperar(page, sel, "incdh_copiar_de_confirmar", passo)
    esperar(page, sel, sel["incdh_observacao"], TELA, passo, timeout_ms, estado="visible")


def conferir_sem_linha_de_origem(page, sel: dict) -> None:
    """A cópia não deve trazer linha de Documentos de Origem; se trouxe, para antes de alterar."""
    linhas = page.locator(sel["incdh_origem_numero_confirmado"]).count()
    if linhas:
        raise ParouNoSiafi(TELA, "conferir a cópia", f"A cópia trouxe {linhas} linha(s) de Documentos de Origem; esperado nenhuma")


def preencher_basicos(page, sel: dict, observacao: str, vencimento: date, ateste: date, emissao_origem: date,
                      doc_n: str, valor_centavos: int, timeout_ms: int = 60000) -> None:
    """Linha de origem (DOC N), vencimento, ateste, Observação e Confirmar Dados Básicos."""
    if len(observacao) > LIMITE_OBSERVACAO:
        raise ParouNoSiafi(TELA, "preencher a Observação", f"A Observação tem {len(observacao)} caracteres; o limite é {LIMITE_OBSERVACAO}")

    passo = "incluir a linha de origem"
    _clicar_e_esperar(page, sel, "incdh_origem_botao_incluir", passo)
    esperar(page, sel, sel["incdh_origem_numero"], TELA, passo, timeout_ms, estado="visible")
    limite = page.locator(sel["incdh_origem_numero"]).first.get_attribute("maxlength")
    if limite and len(doc_n) > int(limite):
        raise ParouNoSiafi(TELA, passo, f"O DOC N tem {len(doc_n)} dígitos e o campo aceita {limite}")
    campos.preencher(page, sel["incdh_origem_data_emissao"], _data(emissao_origem), "preencher a data de emissão da origem", TELA, so_digitos=True)
    campos.preencher(page, sel["incdh_origem_numero"], doc_n, "preencher o Número Doc. Origem", TELA)
    campos.preencher(page, sel["incdh_origem_valor"], _reais(valor_centavos), "preencher o valor da origem", TELA, so_digitos=True)
    passo = "confirmar a linha de origem"
    _clicar_e_esperar(page, sel, "incdh_origem_botao_confirmar", passo)
    esperar(page, sel, sel["incdh_origem_numero_confirmado"], TELA, passo, timeout_ms, estado="visible")
    if page.locator(sel["incdh_origem_numero_confirmado"]).first.inner_text().strip() != doc_n:
        raise ParouNoSiafi(TELA, passo, "O Número Doc. Origem confirmado na tabela não é o digitado")

    campos.preencher(page, sel["incdh_vencimento"], _data(vencimento), "preencher o vencimento", TELA, so_digitos=True)
    campos.preencher(page, sel["incdh_ateste"], _data(ateste), "preencher o ateste", TELA, so_digitos=True)
    campos.preencher(page, sel["incdh_observacao"], observacao, "preencher a Observação", TELA)

    passo = "confirmar os Dados Básicos"
    _clicar_e_esperar(page, sel, "incdh_basicos_confirmar", passo)


def ler_valor_documento(page, sel: dict) -> int:
    """Valor do Documento (o SIAFI preenche sozinho depois do Confirmar Dados Básicos)."""
    passo = "ler o Valor do Documento"
    texto = page.locator(sel["incdh_valor_documento_texto"])
    if texto.count():
        return _centavos(texto.first.inner_text().strip(), passo)
    campo = page.locator(sel["incdh_valor_documento"])
    if not campo.count():
        raise ParouNoSiafi(TELA, passo, "Não achei o campo Valor do Documento")
    return _centavos(campo.first.input_value().strip(), passo)


def ler_ug_emitente(page, sel: dict) -> str:
    passo = "ler a UG Emitente"
    campo = page.locator(sel["incdh_ug_emitente"])
    if not campo.count():
        raise ParouNoSiafi(TELA, passo, "Não achei o Código da UG Emitente na tela")
    ug = campo.first.inner_text().strip()
    if not re.fullmatch(r"\d{6}", ug):
        raise ParouNoSiafi(TELA, passo, f"Código da UG Emitente em formato inesperado (formato: {campos.forma(ug)})")
    return ug


def abrir_aba_pagamento(page, sel: dict, timeout_ms: int = 60000) -> None:
    """Clica na aba Dados de Pagamento (o Confirmar do Principal não muda de aba). Se o SIAFI responder com aviso
    (AT0048, ER0287...), para e mostra o texto."""
    passo = "abrir a aba Dados de Pagamento"
    botao = page.locator(sel["incdh_pgto_aba"])
    if not botao.count():
        raise ParouNoSiafi(TELA, passo, "Não achei a aba Dados de Pagamento")
    if not botao.first.is_disabled():  # desabilitada = já é a aba aberta
        _clicar_e_esperar(page, sel, "incdh_pgto_aba", passo)
    esperar(page, sel, sel["incdh_pgto_data"], TELA, passo, timeout_ms, estado="visible")


def preencher_dados_pagamento(page, sel: dict, ug_recolhedor: str, valor_centavos: int, vencimento: date) -> list[str]:
    """Linha única de recolhimento: Recolhedor, Base 0,00, Valor, Multa/Juros 0,00 (conferidos). Devolve avisos."""
    avisos = []
    passo = "conferir a data de pagamento"
    data_pagamento = page.locator(sel["incdh_pgto_data"]).input_value().strip()
    if data_pagamento != _data(vencimento):
        avisos.append(f"A data prevista de pagamento ({data_pagamento}) é diferente do vencimento ({_data(vencimento)})")

    passo = "localizar a linha de recolhimento"
    linhas = page.locator(sel["incdh_pgto_recolhedor"]).count()
    if linhas != 1:
        raise ParouNoSiafi(TELA, passo, f"Encontrei {linhas} linha(s) de recolhimento nos Dados de Pagamento; esperado 1")

    campos.preencher(page, sel["incdh_pgto_recolhedor"], ug_recolhedor, "preencher o Recolhedor", TELA, so_digitos=True)
    for chave, nome in (("incdh_pgto_base", "Base de Cálculo"), ("incdh_pgto_multa", "Multa"), ("incdh_pgto_juros", "Juros")):
        lido = page.locator(sel[chave]).input_value().strip()
        if _centavos(lido, f"ler {nome}") != 0:
            if chave == "incdh_pgto_base":
                campos.preencher(page, sel[chave], "0,00", f"preencher {nome}", TELA, so_digitos=True)
            else:
                raise ParouNoSiafi(TELA, f"conferir {nome}", f"{nome} diferente de 0,00 nos Dados de Pagamento")
    campos.preencher(page, sel["incdh_pgto_valor"], _reais(valor_centavos), "preencher o Valor do Recolhimento", TELA, so_digitos=True)

    passo = "confirmar os Dados de Pagamento"
    _clicar_e_esperar(page, sel, "incdh_pgto_confirmar", passo)
    soma = _centavos(page.locator(sel["incdh_pgto_soma_valor"]).inner_text().strip(), "ler o total do recolhimento")
    if soma != valor_centavos:
        raise ParouNoSiafi(TELA, passo, "O total do recolhimento na tela não bate com o Valor Total da guia")
    return avisos
