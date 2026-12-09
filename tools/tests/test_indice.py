import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import indice  # noqa: E402


def _projeto(tmp_path, monkeypatch, texto_indice, classes=("Foo", "Bar")):
    base = tmp_path / "siafi-core" / "src" / "main" / "java" / "br" / "tesouraria" / "siafi" / "core" / "navegacao"
    base.mkdir(parents=True)
    for c in classes:
        (base / f"{c}.java").write_text(f"package x;\n\n/** Faz {c}. Detalhe. */\npublic class {c} {{}}\n", encoding="utf-8")
    (tmp_path / "docs").mkdir()
    (tmp_path / "docs" / "INDICE.md").write_text(texto_indice, encoding="utf-8")
    monkeypatch.setattr(indice, "RAIZ", tmp_path)
    monkeypatch.setattr(indice, "INDICE", tmp_path / "docs" / "INDICE.md")


def test_indice_em_dia_passa(tmp_path, monkeypatch, capsys):
    _projeto(tmp_path, monkeypatch, "| `navegacao/` | `Foo`, `Bar` |\n")
    assert indice.comando_verificar() == 0
    assert "em dia" in capsys.readouterr().out


def test_classe_de_main_fora_do_indice_falha(tmp_path, monkeypatch, capsys):
    _projeto(tmp_path, monkeypatch, "| `navegacao/` | `Foo` |\n")
    assert indice.comando_verificar() == 1
    assert "Bar" in capsys.readouterr().out


def test_classe_citada_que_nao_existe_falha(tmp_path, monkeypatch, capsys):
    _projeto(tmp_path, monkeypatch, "| `Foo`, `Bar`, `Fantasma` |\n")
    assert indice.comando_verificar() == 1
    assert "Fantasma" in capsys.readouterr().out


def test_caminho_inexistente_falha_e_pacote_relativo_passa(tmp_path, monkeypatch, capsys):
    _projeto(tmp_path, monkeypatch, "`Foo` `Bar` `docs/nao-existe.md` `navegacao/`\n")
    assert indice.comando_verificar() == 1
    saida = capsys.readouterr().out
    assert "docs/nao-existe.md" in saida
    assert "navegacao/" not in saida


def test_indice_ausente_falha(tmp_path, monkeypatch, capsys):
    _projeto(tmp_path, monkeypatch, "x")
    (tmp_path / "docs" / "INDICE.md").unlink()
    assert indice.comando_verificar() == 1


def test_primeira_frase_do_javadoc():
    assert indice.primeira_frase("package a;\n\n/** Faz tudo. Detalhe. */\npublic class A {}\n") == "Faz tudo."
    assert indice.primeira_frase("package a;\n\npublic class A {}\n") == ""
