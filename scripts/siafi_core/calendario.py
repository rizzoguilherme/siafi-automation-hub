import calendar
from dataclasses import dataclass
from datetime import date, timedelta
from pathlib import Path
from typing import Iterable


class FeriadosAusentes(Exception):
    """Falta o arquivo de feriados de algum ano necessário."""


@dataclass(frozen=True)
class Periodo:
    de: date
    ate: date


def carregar_feriados(pasta: Path, anos: Iterable[int]) -> set[date]:
    feriados: set[date] = set()
    for ano in sorted(set(anos)):
        arquivo = pasta / f"{ano}.txt"
        if not arquivo.is_file():
            raise FeriadosAusentes(f"Falta o arquivo de feriados de {ano}: {arquivo}")
        for linha in arquivo.read_text(encoding="utf-8").splitlines():
            texto = linha.split("#", 1)[0].strip()
            if texto:
                feriados.add(date.fromisoformat(texto))
    return feriados


def eh_dia_util(d: date, feriados: set[date]) -> bool:
    return d.weekday() < 5 and d not in feriados


def primeiro_dia_util(ano: int, mes: int, feriados: set[date]) -> date:
    d = date(ano, mes, 1)
    while not eh_dia_util(d, feriados):
        d += timedelta(days=1)
    return d


def ultimo_dia_util(ano: int, mes: int, feriados: set[date]) -> date:
    d = date(ano, mes, calendar.monthrange(ano, mes)[1])
    while not eh_dia_util(d, feriados):
        d -= timedelta(days=1)
    return d




PASTA_FERIADOS_PADRAO = Path(__file__).parents[2] / "siafi-core/src/main/resources/br/tesouraria/siafi/feriados"
