import pytest

from siafi_core.dinheiro import para_centavos


def test_para_centavos():
    assert para_centavos("3.671,65") == 367165
    assert para_centavos("88,53") == 8853
    assert para_centavos(" 0,66 ") == 66
    assert para_centavos("1.234.567,00") == 123456700


def test_texto_invalido():
    with pytest.raises(ValueError):
        para_centavos("abc")
