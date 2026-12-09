from pathlib import Path

import pytest
from reportlab.lib.pagesizes import A4
from reportlab.pdfgen import canvas

# Guia fictícia com a MESMA estrutura de texto do PDF real da DCTFWeb (SENDA 1.8.0, DARF numerada), com CNPJ, nome,
# DOC N, recibo, valores e código de barras trocados por falsos. O código de barras tem a mesma anatomia do real:
# 858 + DV + valor (11) + órgão (4) + livre (25) = AA + dia juliano do vencimento (26293 = 20/10/2026) + DOC N + "026".
DOC_N = "07991234500000012"
_LIVRE = "26" + "293" + DOC_N + "026"
_CODIGO = "858" + "0" + "00000302010" + "0385" + _LIVRE
BLOCOS = [_CODIGO[i:i + 11] for i in range(0, 44, 11)]
DVS = ["0", "5", "9", "9"]
MESES = ["janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"]

PADRAO = {
    "cnpj": "11.222.333/0001-81",
    "razao": "BATALHAO EXEMPLO DE TESTE",
    "numero_documento": "07.99.12345.0000001-2",
    "recibo": "50000000000001",
    "pa": "09/2026",
    "vencimento": "20/10/2026",
    "pagar_ate": "20/10/2026",
    "emissao": "13/10/2026 18:58:18",
    "total": "3.020,10",
    "codigos": [("6147", "PRODUTOS-RETIDO POR ORGAO PUBLICO", "1.000,10"),
                ("6190", "SERVICOS-RETIDO POR ORGAO PUBLICO", "2.000,20"),
                ("6228", "CSLL - RET FONTE PAGTO ORGAO PUBLICO PJ", "3,30"),
                ("6230", "PIS - RET FONTE PAGTO ORGAO PUBLICO A PJ", "4,40"),
                ("6243", "COFINS - RET FONTE PAGTO ORGAO PUBLICO PJ", "5,50"),
                ("8739", "GASOL/DIESEL/GLP E ALCOOL NO VAREJO-R ORG PUB", "6,60")],
    "blocos": BLOCOS,
    "dvs": DVS,
    "paginas": 1,
    "texto": True,
}


def linhas_da_guia(d: dict) -> list[str]:
    mes = MESES[int(d["pa"][:2]) - 1]
    linhas = [
        "Documento de Arrecadação",
        "de Receitas Federais",
        " ",
        f"{d['cnpj']} {d['razao']}",
        "Período de Apuração Data de Vencimento Número do Documento",
        f"{d['numero_documento']} Pagar este documento até",
        f"{d['pagar_ate']}Observações",
        f"Nº Recibo Declaração: {d['recibo']} Valor Total do Documento",
        d["total"],
        "CNPJ Razão Social",
        f"{mes}/{d['pa'][3:]} {d['vencimento']}",
        "Código PrincipalDenominação TotalMulta Juros",
        "Composição do Documento de Arrecadação",
    ]
    for codigo, nome, valor in d["codigos"]:
        linhas.append(f"{codigo} {nome} {valor} {valor}" if valor else f"{codigo} {nome}")
        linhas += [f"06 {nome}", f"PA:{d['pa']} Vencimento:{d['vencimento']}"]
    blocos = " ".join(f"{b} {dv}" for b, dv in zip(d["blocos"], d["dvs"]))
    linhas += [
        f"Totais {d['total']} {d['total']}",
        f"SENDA (Versão:1.8.0) {d['emissao']}1 1Página: /",
        f"{blocos} AUTENTICAÇÃO MECÂNICA",
        "Documento de Arrecadação de Receitas Federais",
        " ".join(f"{b} {dv}" for b, dv in list(zip(d["blocos"], d["dvs"]))[:3]),
        " ",
        d["cnpj"],
        f"Número: {d['numero_documento']}",
        f"Pagar até: {d['pagar_ate']}",
        f"Valor: {d['total']}",
        f"{d['blocos'][3]} {d['dvs'][3]} CNPJ:",
        "Pague com o PIX",
    ]
    return linhas


def gravar_pdf(caminho: Path, **sobrescritas) -> Path:
    d = {**PADRAO, **sobrescritas}
    c = canvas.Canvas(str(caminho), pagesize=A4)
    for _ in range(d["paginas"]):
        if d["texto"]:
            y = 800
            for linha in linhas_da_guia(d):
                c.drawString(30, y, linha)
                y -= 14
        else:
            c.rect(40, 700, 200, 50)  # só desenho, sem texto (PDF escaneado)
        c.showPage()
    c.save()
    return caminho


@pytest.fixture
def pdf_guia(tmp_path):
    def fazer(**sobrescritas) -> Path:
        return gravar_pdf(tmp_path / "guia.pdf", **sobrescritas)
    return fazer
