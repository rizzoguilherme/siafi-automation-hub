import re
from decimal import Decimal


def para_centavos(texto: str) -> int:
    """'3.671,65' -> 367165. Levanta ValueError se não for um valor em reais."""
    limpo = texto.strip()
    if not re.fullmatch(r"\d{1,3}(\.\d{3})*,\d{2}|\d+,\d{2}", limpo):
        raise ValueError(f"Valor inválido: {texto!r}")
    return int(Decimal(limpo.replace(".", "").replace(",", ".")) * 100)
