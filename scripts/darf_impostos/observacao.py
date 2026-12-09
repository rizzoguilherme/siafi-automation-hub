import calendar
from datetime import date

from darf_impostos.guia_pdf import ErroGuia, Guia

LIMITE_OBSERVACAO = 468


def _reais(centavos: int) -> str:
    inteiro = f"{centavos // 100:,}".replace(",", ".")
    return f"{inteiro},{centavos % 100:02d}"


def montar_observacao(guia: Guia) -> str:
    texto = (f"RECOLHIMENTO DARF NUMERADO, DOC N {guia.doc_n}, DECLARAÇÃO N {guia.recibo}, "
             f"PERÍODO DE APURAÇÃO {guia.periodo_apuracao}, VENC {guia.vencimento:%d/%m/%Y} "
             f"NO VALOR DE R$ {_reais(guia.total_centavos)}")
    if len(texto) > LIMITE_OBSERVACAO:
        raise ErroGuia(f"a Observação ficaria com {len(texto)} caracteres; o limite é {LIMITE_OBSERVACAO}")
    return texto


def periodo_predoc(guia: Guia) -> date:
    """Último dia do mês anterior ao do vencimento; precisa coincidir com o último dia do mês do PA do PDF."""
    ano, mes = guia.vencimento.year, guia.vencimento.month - 1
    if mes == 0:
        ano, mes = ano - 1, 12
    periodo = date(ano, mes, calendar.monthrange(ano, mes)[1])
    pa_mes, pa_ano = (int(p) for p in guia.periodo_apuracao.split("/"))
    if (pa_ano, pa_mes) != (periodo.year, periodo.month):
        raise ErroGuia(f"o período de apuração do PDF ({guia.periodo_apuracao}) não coincide com o mês anterior "
                       f"ao vencimento ({periodo:%m/%Y})")
    return periodo
