import re
from pathlib import Path

NUCLEO = Path(__file__).parents[1] / "siafi_core"


def test_o_nucleo_existe():
    assert (NUCLEO / "__init__.py").is_file()


def test_o_nucleo_nunca_importa_uma_automacao():
    fontes = list(NUCLEO.rglob("*.py"))
    assert fontes, "o núcleo não tem código"
    for fonte in fontes:
        texto = fonte.read_text(encoding="utf-8")
        assert not re.search(r"^\s*(from|import)\s+conferencia_impostos", texto, re.M), fonte.name


def test_cada_tela_tem_o_seu_arquivo_de_seletores():
    pasta = NUCLEO / "seletores"
    assert {p.name for p in pasta.glob("*.toml")} == {"menu.toml", "gercomp.toml", "documento_habil.toml", "receita.toml", "reinf.toml",
                                                     "condh.toml", "incdh.toml", "pso.toml",
                                                     "predoc_darf.toml"}
