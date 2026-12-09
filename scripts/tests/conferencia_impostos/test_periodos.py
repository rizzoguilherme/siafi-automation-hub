from datetime import date
from pathlib import Path

import pytest

from conferencia_impostos.periodos import periodo_pagamento, periodo_vencimento
from siafi_core.calendario import FeriadosAusentes, Periodo, carregar_feriados, eh_dia_util

PASTA = Path(__file__).parents[3] / "siafi-core/src/main/resources/br/tesouraria/siafi/feriados"
HOJE = date(2026, 10, 9)


def test_pagamento_outubro_2026():
    assert periodo_pagamento(HOJE, PASTA) == Periodo(date(2026, 9, 1), date(2027, 11, 30))


def test_vencimento_outubro_2026():
    assert periodo_vencimento(HOJE, 22, PASTA) == Periodo(date(2026, 10, 1), date(2026, 10, 22))


def test_pagamento_dezembro_vira_ano():
    assert periodo_pagamento(date(2026, 12, 10), PASTA).de == date(2026, 11, 3)  # 02/11 é Finados


def test_pagamento_dezembro_vai_ate_janeiro_do_segundo_ano_seguinte():
    # 13 meses à frente: dezembro/2026 -> janeiro/2028 (2028.txt não existe: só fim de semana; 31/01/2028 é segunda)
    assert periodo_pagamento(date(2026, 12, 10), PASTA).ate == date(2028, 1, 31)


def test_pagamento_janeiro_vai_ate_fevereiro_do_ano_seguinte():
    # janeiro/2027 -> fevereiro/2028; 29/02/2028 é terça
    assert periodo_pagamento(date(2027, 1, 15), PASTA).ate == date(2028, 2, 29)


def test_feriado_e_fim_de_semana_nao_sao_dia_util():
    f = carregar_feriados(PASTA, [2026])
    assert not eh_dia_util(date(2026, 9, 7), f)
    assert not eh_dia_util(date(2026, 10, 10), f)


def test_dia_limite_fora_de_20_a_25():
    with pytest.raises(ValueError):
        periodo_vencimento(HOJE, 19, PASTA)


def test_ate_do_pagamento_sem_arquivo_do_ano_usa_so_fim_de_semana():
    # 2028.txt não existe: o limite distante do filtro usa só os fins de semana (30/11/2028 é quinta)
    assert periodo_pagamento(date(2027, 10, 9), PASTA).ate == date(2028, 11, 30)


def test_inicio_do_periodo_sem_arquivo_do_ano_para():
    with pytest.raises(FeriadosAusentes):
        periodo_pagamento(date(2028, 2, 10), PASTA)  # o "De" cai em janeiro/2028
