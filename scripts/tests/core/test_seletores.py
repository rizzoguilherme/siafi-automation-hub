import pytest

from siafi_core.seletores import carregar_seletores


def test_junta_os_seletores_de_todas_as_telas():
    sel = carregar_seletores()
    assert len(sel) == 156
    for chave in ("menu_comando", "botao_pesquisar", "link_np", "aba_deducao", "botao_retornar", "mensagem_siafi"):
        assert chave in sel


def test_seletor_repetido_em_duas_telas_e_erro(tmp_path):
    (tmp_path / "a.toml").write_text('x = "1"\n', encoding="utf-8")
    (tmp_path / "b.toml").write_text('x = "2"\n', encoding="utf-8")
    with pytest.raises(ValueError, match="x"):
        carregar_seletores(tmp_path)


def test_pasta_sem_telas_devolve_vazio(tmp_path):
    assert carregar_seletores(tmp_path) == {}
