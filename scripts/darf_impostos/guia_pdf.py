"""Leitura e validação do PDF da guia DARF numerada (PDF de texto, sem OCR)."""
import re
from dataclasses import dataclass
from datetime import date
from pathlib import Path

from pypdf import PdfReader

from siafi_core.dinheiro import para_centavos

LIMITE_DOC_N = 17


class ErroGuia(Exception):
    """A guia não pôde ser lida ou não passou numa conferência. A mensagem diz o campo."""


@dataclass(frozen=True)
class CodigoDarf:
    codigo: str
    valor_centavos: int


@dataclass(frozen=True)
class Guia:
    doc_n: str
    recibo: str
    periodo_apuracao: str  # MM/AAAA
    vencimento: date
    emissao: date
    total_centavos: int
    codigos: list[CodigoDarf]
    barras: list[str]  # 4 blocos de 12 dígitos (11 + DV)


def _data(texto: str) -> date:
    dia, mes, ano = texto.split("/")
    return date(int(ano), int(mes), int(dia))


def _achar(padrao: str, texto: str, campo: str, flags: int = 0) -> re.Match:
    achou = re.search(padrao, texto, flags)
    if not achou:
        raise ErroGuia(f"não achei {campo} no PDF")
    return achou


def _valor(texto: str, campo: str) -> int:
    try:
        return para_centavos(texto)
    except ValueError as erro:
        raise ErroGuia(f"{campo} em formato inesperado no PDF") from erro


_VALOR = r"[\d.]*\d,\d{2}"


def _ler_codigos(texto: str) -> list[CodigoDarf]:
    """Linhas "6147 PRODUTOS-RETIDO POR ORGAO PUBLICO 9.405,29 9.405,29" (principal e total iguais; multa e juros vazios)."""
    secao = _achar(r"Composi[çc][ãa]o do Documento de Arrecada[çc][ãa]o\s*\n(.*?)\n\s*Totais\b", texto, "a lista de códigos", re.S).group(1)
    codigos = []
    for linha in secao.splitlines():
        achou = re.match(r"(\d{4})\s+(.*)", linha.strip())
        if not achou:
            continue  # "06 DENOMINAÇÃO" (subcódigo) e "PA:09/2026 Vencimento:20/10/2026"
        codigo, resto = achou.groups()
        valores = re.findall(rf"(?<![\d.,]){_VALOR}(?![\d.,])", resto)
        if not valores:
            raise ErroGuia(f"código {codigo} sem valor no PDF")
        if len(valores) != 2 or valores[0] != valores[1]:
            raise ErroGuia(f"código {codigo} com valores inesperados no PDF (multa/juros ou formato diferente)")
        centavos = _valor(valores[0], f"valor do código {codigo}")
        if centavos == 0:
            raise ErroGuia(f"código {codigo} com valor 0,00 no PDF")
        if any(c.codigo == codigo for c in codigos):
            raise ErroGuia(f"código {codigo} repetido no PDF")
        codigos.append(CodigoDarf(codigo, centavos))
    if not codigos:
        raise ErroGuia("não achei nenhum código de receita no PDF")
    return codigos


def ler_guia(caminho: Path, hoje: date) -> Guia:
    leitor = PdfReader(str(caminho))
    if len(leitor.pages) != 1:
        raise ErroGuia(f"o PDF tem {len(leitor.pages)} páginas; esperado 1 (uma guia por execução)")
    texto = leitor.pages[0].extract_text() or ""
    if not texto.strip():
        raise ErroGuia("PDF sem texto (escaneado?); baixe a guia de novo da DCTFWeb")

    doc_n = re.sub(r"\D", "", _achar(r"N[úu]mero do Documento\s+([\d.\-]+)", texto, "o Número do Documento").group(1))
    if len(doc_n) != LIMITE_DOC_N:
        raise ErroGuia(f"DOC N com {len(doc_n)} dígitos; esperado {LIMITE_DOC_N}")
    recibo = _achar(r"Recibo Declara[çc][ãa]o:\s*(\d+)", texto, "o Nº do recibo da declaração").group(1)
    pa = _achar(r"PA:\s*(\d{2}/\d{4})", texto, "o período de apuração (PA)").group(1)
    venc_capa = _data(_achar(r"^[^\W\d_]+/\d{4}\s+(\d{2}/\d{2}/\d{4})\s*$", texto, "o vencimento da capa", re.M).group(1))
    pagar_ate = _data(_achar(r"Pagar este documento at[ée]\s+(\d{2}/\d{2}/\d{4})", texto, "o 'Pagar este documento até'").group(1))
    emissao = _data(_achar(r"(\d{2}/\d{2}/\d{4})\s+\d{2}:\d{2}:\d{2}", texto, "a data de emissão (rodapé)").group(1))
    total = _valor(_achar(r"Valor Total do Documento\s+([\d.]*\d,\d{2})", texto, "o Valor Total").group(1), "Valor Total")
    codigos = _ler_codigos(texto)
    linha_barras = re.search(r"(?<!\d)(?:\d{11}\s\d\s+){3}\d{11}\s\d(?!\d)", texto)
    if not linha_barras:
        raise ErroGuia("não achei os 4 blocos do código de barras (11 dígitos + dígito verificador) no PDF")
    barras = [bloco + dv for bloco, dv in re.findall(r"(\d{11})\s(\d)", linha_barras.group(0))]
    for linha in re.findall(r"Vencimento:\s*(\d{2}/\d{2}/\d{4})", texto):
        if _data(linha) != venc_capa:
            raise ErroGuia("o vencimento de um código da composição não bate com o vencimento da capa")

    if sum(c.valor_centavos for c in codigos) != total:
        raise ErroGuia("a soma dos códigos não bate com o Valor Total do PDF")
    livre = "".join(b[:11] for b in barras[2:])  # blocos 3 e 4
    if doc_n not in livre:
        raise ErroGuia("o DOC N do código de barras não bate com o DOC N da capa")
    codigo44 = "".join(b[:11] for b in barras)
    if int(codigo44[4:15]) != total:
        raise ErroGuia("o valor do código de barras não bate com o Valor Total")
    if venc_capa != pagar_ate:
        raise ErroGuia("o vencimento da capa não bate com o 'Pagar este documento até'")
    # No campo livre: AA + dia juliano do vencimento (20/10/2026 = 26293), antes do DOC N.
    if venc_capa.strftime("%y%j") not in codigo44[15:]:
        raise ErroGuia("o vencimento do código de barras não bate com o vencimento da capa")
    if venc_capa < hoje:
        raise ErroGuia(f"vencimento passado ({venc_capa:%d/%m/%Y}); a guia precisa ser emitida de novo")
    return Guia(doc_n, recibo, pa, venc_capa, emissao, total, codigos, barras)


def campos_barras(guia: Guia) -> list[str]:
    """8 campos da Entrada Manual: de cada bloco de 12 dígitos, os 11 primeiros e depois o dígito verificador."""
    campos = []
    for bloco in guia.barras:
        campos += [bloco[:11], bloco[11:]]
    return campos
