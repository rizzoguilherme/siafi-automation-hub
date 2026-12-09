import tomllib
from pathlib import Path

PASTA = Path(__file__).parent / "seletores"


def carregar_seletores(pasta: Path | None = None) -> dict:
    """Junta os seletores de todas as telas (um arquivo .toml por tela) num dicionário só."""
    seletores: dict = {}
    for arquivo in sorted((pasta or PASTA).glob("*.toml")):
        with open(arquivo, "rb") as f:
            for chave, valor in tomllib.load(f).items():
                if chave in seletores:
                    raise ValueError(f"Seletor repetido em mais de uma tela: {chave}")
                seletores[chave] = valor
    return seletores
