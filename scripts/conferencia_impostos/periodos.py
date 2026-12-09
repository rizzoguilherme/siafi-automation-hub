from datetime import date
from pathlib import Path

from siafi_core.calendario import (
    FeriadosAusentes,
    Periodo,
    carregar_feriados,
    primeiro_dia_util,
    ultimo_dia_util,
)


def _mes_anterior(hoje: date) -> tuple[int, int]:
    return (hoje.year - 1, 12) if hoje.month == 1 else (hoje.year, hoje.month - 1)


def periodo_pagamento(hoje: date, pasta: Path) -> Periodo:
    ano_de, mes_de = _mes_anterior(hoje)
    meses = hoje.year * 12 + (hoje.month - 1) + 13  # sempre 13 meses à frente (um mês e um ano)
    ano_ate, mes_ate = meses // 12, meses % 12 + 1
    de = primeiro_dia_util(ano_de, mes_de, carregar_feriados(pasta, {ano_de}))
    try:
        feriados_ate = carregar_feriados(pasta, {ano_ate})
    except FeriadosAusentes:
        # O "Até" é só um limite distante do filtro: sem o arquivo do ano, vale só o fim de semana.
        feriados_ate = set()
    return Periodo(de, ultimo_dia_util(ano_ate, mes_ate, feriados_ate))


def periodo_vencimento(hoje: date, dia_limite: int, pasta: Path) -> Periodo:
    if not 20 <= dia_limite <= 25:
        raise ValueError("O dia de vencimento deve estar entre 20 e 25")
    feriados = carregar_feriados(pasta, {hoje.year})
    return Periodo(primeiro_dia_util(hoje.year, hoje.month, feriados), date(hoje.year, hoje.month, dia_limite))
