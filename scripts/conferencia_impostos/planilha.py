import copy
import re
from collections import defaultdict
from dataclasses import dataclass
from pathlib import Path
from typing import Iterable

import openpyxl
from openpyxl.styles import PatternFill
from openpyxl.utils import get_column_letter

from siafi_core.dinheiro import para_centavos


@dataclass(frozen=True)
class LinhaPlanilha:
    linha: int
    conta: int | None
    np: int | None
    cnpj: str
    valor_centavos: int
    obs: str | None
    nome: str = ""  # coluna D: nome do fornecedor


@dataclass(frozen=True)
class Lancamento:
    np: int
    ano: int
    cnpj: str
    valor_centavos: int
    codigo: str | None
    pagina: int = 1  # página do resultado do GERCOMP em que a NP aparece
    indice: int = 0  # posição da NP dentro dessa página


@dataclass(frozen=True)
class Resultado:
    lancamento: Lancamento
    linhas: list[int]
    confere: bool
    motivo: str | None


def normalizar_cnpj(valor) -> str:
    if isinstance(valor, (int, float)):
        return f"{int(valor):014d}"
    return re.sub(r"\D", "", str(valor or "")).zfill(14)


def numero_np(texto: str) -> int:
    achado = re.search(r"NP\s*0*(\d+)\s*$", str(texto).strip())
    if not achado:
        raise ValueError(f"Não é um número de NP: {texto!r}")
    return int(achado.group(1))


def _np_da_planilha(texto) -> int | None:
    try:
        return numero_np(texto) if texto is not None else None
    except ValueError:
        return None


def _centavos(valor, linha: int) -> int:
    if valor is None:
        return 0
    if isinstance(valor, (int, float)):
        return round(float(valor) * 100)
    texto = str(valor).strip()
    if texto.startswith("="):
        raise ErroPlanilha(f"O valor da linha {linha} é uma fórmula. Troque por um número e rode de novo.")
    try:
        return para_centavos(texto)
    except ValueError:
        pass
    try:
        return round(float(texto) * 100)
    except ValueError as erro:
        raise ErroPlanilha(f"Não entendi o valor da linha {linha}. Use um número, como 1234,56.") from erro


def ler_planilha(caminho: Path) -> list[LinhaPlanilha]:
    ws = openpyxl.load_workbook(caminho).active
    linhas = []
    for r in range(2, ws.max_row + 1):
        doc, valor = ws.cell(r, 2).value, ws.cell(r, 5).value
        if doc is None and valor is None:
            continue
        conta = ws.cell(r, 1).value
        obs = ws.cell(r, 6).value
        try:
            conta_int = int(conta) if conta is not None else None
        except (TypeError, ValueError) as erro:
            raise ErroPlanilha(f"Não entendi a conta da linha {r}. Use um número, como 400.") from erro
        linhas.append(LinhaPlanilha(
            linha=r,
            conta=conta_int,
            np=_np_da_planilha(doc),
            cnpj=normalizar_cnpj(ws.cell(r, 3).value),
            valor_centavos=_centavos(valor, r),
            obs=str(obs) if obs is not None else None,
            nome=str(ws.cell(r, 4).value or "").strip(),
        ))
    return linhas


MOTIVO_OUTRO_ANO = "NP de outro ano"


def linhas_sem_lancamento(lancamentos: list[Lancamento], linhas: list[LinhaPlanilha]) -> list[LinhaPlanilha]:
    """Linhas de NP da planilha cuja NP o GERCOMP não trouxe."""
    nps = {l.np for l in lancamentos}
    return [l for l in linhas if l.np is not None and l.np not in nps]


def comparar(lancamentos: list[Lancamento], linhas: list[LinhaPlanilha],
             anos_planilha: Iterable[int] | None = None,
             nps_sem_cnpj: Iterable[int] = ()) -> tuple[list[Resultado], list[LinhaPlanilha]]:
    anos = set(anos_planilha) if anos_planilha is not None else None
    sem_cnpj = set(nps_sem_cnpj)  # NPs com vários recolhedores: só a soma é conferida
    por_np: dict[int, list[LinhaPlanilha]] = defaultdict(list)
    for l in linhas:
        if l.np is not None:
            por_np[l.np].append(l)
    resultados = []
    for lan in lancamentos:
        achadas = por_np.get(lan.np, [])
        numeros = [l.linha for l in achadas]
        if anos is not None and lan.ano not in anos:
            resultados.append(Resultado(lan, [], False, f"{MOTIVO_OUTRO_ANO} ({lan.ano})"))
        elif not achadas:
            resultados.append(Resultado(lan, [], False, "NP ausente na planilha"))
        elif lan.np not in sem_cnpj and {l.cnpj for l in achadas} != {lan.cnpj}:
            resultados.append(Resultado(lan, numeros, False, "CNPJ diferente"))
        elif sum(l.valor_centavos for l in achadas) != lan.valor_centavos:
            resultados.append(Resultado(lan, numeros, False, "valor diferente"))
        else:
            resultados.append(Resultado(lan, numeros, True, None))
    return resultados, [l for l in linhas if l.np is None]


class ErroPlanilha(Exception):
    """Falha ao gravar a planilha conferida."""


@dataclass(frozen=True)
class CodigoNP:
    np: int
    codigo: str
    valor_centavos: int
    cnpj: str


@dataclass(frozen=True)
class RegistroReinf:
    """Um pagamento a declarar no Reinf R-4020: sai de uma linha do Pré-Doc da Dedução de uma NP."""
    np: int
    cnpj: str
    natureza: str
    data_emissao: str  # dd/mm/aaaa
    observacao: str
    base_centavos: int
    total_centavos: int
    nome: str = ""  # nome do fornecedor (coluna D da planilha); serve para achar os Correios


ABA_REINF = "Reinf"
CABECALHO_REINF = ["NP", "CNPJ", "Natureza de rendimento", "Data de emissão", "Observação", "Base de cálculo", "Total recolhido", "Nome"]

_VERDE = PatternFill("solid", fgColor="FFC6EFCE")
_VERMELHO = PatternFill("solid", fgColor="FFFFC7CE")
_AMARELO = PatternFill("solid", fgColor="FFFFEB9C")
_COL_CODIGO = 7  # G
_COL_PRIMEIRO_CODIGO = 11  # K


def caminho_saida(original: Path) -> Path:
    base = original.with_name(f"{original.stem} - conferido")
    candidato = base.with_suffix(".xlsx")
    n = 2
    while candidato.exists():
        candidato = original.with_name(f"{base.name} ({n}).xlsx")
        n += 1
    return candidato


def _pintar(ws, linha: int, cor: PatternFill) -> None:
    for col in range(1, _COL_CODIGO + 1):
        ws.cell(linha, col).fill = cor


def _anotar(ws, linha: int, texto: str) -> None:
    atual = ws.cell(linha, 6).value
    ws.cell(linha, 6).value = f"{atual} | {texto}" if atual else texto


def _gravar_codigo_unico(ws, linhas: list[int], c: CodigoNP, confere: bool) -> None:
    """Um único código na NP. Com várias linhas na planilha, a NP pode misturar DAR (sem código) e DARF:
    o código vai para a linha de mesmo valor, ou para todas se ele cobre a soma delas."""
    if len(linhas) == 1:
        ws.cell(linhas[0], _COL_CODIGO).value = int(c.codigo)
        return
    if not confere:
        return  # NP que diverge: não atribui código a linhas que não sei separar
    valores = {l: round(float(ws.cell(l, 5).value or 0) * 100) for l in linhas}
    if sum(valores.values()) == c.valor_centavos:
        alvo = linhas
    else:
        alvo = [l for l in linhas if valores[l] == c.valor_centavos]
        if len(alvo) != 1:
            for l in linhas:
                _pintar(ws, l, _VERMELHO)
                _anotar(ws, l, f"código {c.codigo} não casou com o valor de nenhuma linha")
            return
    for l in alvo:
        ws.cell(l, _COL_CODIGO).value = int(c.codigo)


def _gravar_codigos(ws, resultados: list[Resultado], codigos: list[CodigoNP]) -> None:
    linhas_da_np: dict[int, list[int]] = {}
    for r in resultados:
        linhas_da_np.setdefault(r.lancamento.np, []).extend(r.linhas)
    cor_da_np = {r.lancamento.np: (_VERDE if r.confere else _VERMELHO) for r in resultados}
    por_np: dict[int, list[CodigoNP]] = defaultdict(list)
    for c in codigos:
        por_np[c.np].append(c)
    for np, cods in por_np.items():
        linhas = linhas_da_np.get(np, [])
        if not linhas:
            continue
        if len(cods) == 1:
            _gravar_codigo_unico(ws, linhas, cods[0], cor_da_np[np] is _VERDE)
            continue
        restantes = list(cods)
        sem_par = []
        for l in linhas:
            valor = round(float(ws.cell(l, 5).value or 0) * 100)
            par = next((c for c in restantes if c.valor_centavos == valor), None)
            if par:
                ws.cell(l, _COL_CODIGO).value = int(par.codigo)
                restantes.remove(par)
            else:
                sem_par.append(l)
        if cor_da_np[np] is not _VERDE:
            continue  # NP que diverge: não mexe nos valores da planilha, só anota
        for l in sem_par:
            if not restantes:
                break
            c = restantes.pop(0)
            ws.cell(l, 5).value = c.valor_centavos / 100
            ws.cell(l, _COL_CODIGO).value = int(c.codigo)
            _anotar(ws, l, "dividida por código DARF")
        for c in restantes:
            nova = ws.max_row + 1
            modelo = linhas[0]
            for col in range(1, _COL_CODIGO + 1):
                ws.cell(nova, col)._style = copy.copy(ws.cell(modelo, col)._style)
            for col in (1, 2, 3, 4):
                ws.cell(nova, col).value = ws.cell(modelo, col).value
            ws.cell(nova, 5).value = c.valor_centavos / 100
            ws.cell(nova, 6).value = "linha criada pelo script (divisão por código DARF)"
            ws.cell(nova, _COL_CODIGO).value = int(c.codigo)
            _pintar(ws, nova, cor_da_np[np])


def _gravar_recolhedores(ws, resultados: list[Resultado], recolhedores: list[CodigoNP]) -> None:
    """NP com mais de um recolhedor que confere: uma linha nova por recolhedor (CNPJ, valor e código).

    A conta passa da linha original (que guarda o total da NP) para as linhas novas, para a coluna
    de total por conta não contar a NP duas vezes.
    """
    por_np: dict[int, list[CodigoNP]] = defaultdict(list)
    for c in recolhedores:
        por_np[c.np].append(c)
    for r in resultados:
        cods = por_np.get(r.lancamento.np)
        if not cods or not r.confere or not r.linhas:
            continue
        modelo = r.linhas[0]
        conta = ws.cell(modelo, 1).value
        for c in cods:
            nova = ws.max_row + 1
            for col in range(1, _COL_CODIGO + 1):
                ws.cell(nova, col)._style = copy.copy(ws.cell(modelo, col)._style)
            ws.cell(nova, 1).value = conta
            ws.cell(nova, 2).value = ws.cell(modelo, 2).value
            ws.cell(nova, 3).value = int(c.cnpj)
            ws.cell(nova, 4).value = ws.cell(modelo, 4).value
            ws.cell(nova, 5).value = c.valor_centavos / 100
            ws.cell(nova, 6).value = "linha criada pelo script (recolhedor)"
            ws.cell(nova, _COL_CODIGO).value = int(c.codigo)
            _pintar(ws, nova, _VERDE)
        for l in r.linhas:
            ws.cell(l, 1).value = None
            _anotar(ws, l, "conta movida para as linhas dos recolhedores")


def _gravar_formulas(ws, codigos: list[CodigoNP]) -> None:
    colunas: dict[int, int] = {}
    col = _COL_PRIMEIRO_CODIGO
    while isinstance(ws.cell(1, col).value, (int, float)):
        colunas[int(ws.cell(1, col).value)] = col
        col += 1
    for c in codigos:
        if int(c.codigo) not in colunas:
            ws.cell(1, col).value = int(c.codigo)
            ws.cell(1, col)._style = copy.copy(ws.cell(1, col - 1)._style)
            colunas[int(c.codigo)] = col
            col += 1
    linha = 2
    while isinstance(ws.cell(linha, 9).value, (int, float)):
        for coluna in colunas.values():
            letra = get_column_letter(coluna)
            ws.cell(linha, coluna).value = f"=SUMIFS(E:E,A:A,$I{linha},G:G,{letra}$1)"
        linha += 1
    if ws.cell(linha, 9).value == "TOTAL":
        for coluna in colunas.values():
            letra = get_column_letter(coluna)
            ws.cell(linha, coluna).value = f"=SUM({letra}2:{letra}{linha - 1})"


def _gravar_aba_reinf(wb, registros: list[RegistroReinf]) -> None:
    """Aba nova com uma linha por pagamento do Reinf. CNPJ e natureza ficam como texto (zeros à esquerda)."""
    if ABA_REINF in wb.sheetnames:
        raise ErroPlanilha(f"A planilha já tem uma aba chamada {ABA_REINF}. Renomeie ou apague essa aba e rode de novo.")
    ws = wb.create_sheet(ABA_REINF)
    ws.append(CABECALHO_REINF)
    for r in registros:
        ws.append([r.np, r.cnpj, r.natureza, r.data_emissao, r.observacao, r.base_centavos / 100, r.total_centavos / 100, r.nome])
    for linha in range(2, ws.max_row + 1):
        for col in (2, 3, 4):
            ws.cell(linha, col).number_format = "@"
        for col in (6, 7):
            ws.cell(linha, col).number_format = "#,##0.00"
    for col, largura in zip("ABCDEFGH", (10, 18, 14, 14, 60, 16, 16, 40)):
        ws.column_dimensions[col].width = largura


def gravar_conferida(original: Path, resultados: list[Resultado], codigos: list[CodigoNP],
                     sem_siafi: list[LinhaPlanilha] | None = None,
                     recolhedores: list[CodigoNP] | None = None,
                     reinf: list[RegistroReinf] | None = None) -> Path:
    wb = openpyxl.load_workbook(original)
    ws = wb.active
    ws.cell(1, _COL_CODIGO).value = "CÓDIGO DARF"
    ws.cell(1, _COL_CODIGO)._style = copy.copy(ws.cell(1, 6)._style)
    for r in resultados:
        for l in r.linhas:
            _pintar(ws, l, _VERDE if r.confere else _VERMELHO)
            if not r.confere and r.motivo:
                _anotar(ws, l, r.motivo)
    for linha in sem_siafi or []:
        _pintar(ws, linha.linha, _AMARELO)
        _anotar(ws, linha.linha, "NP não encontrada no GERCOMP")
    _gravar_codigos(ws, resultados, codigos)
    _gravar_recolhedores(ws, resultados, recolhedores or [])
    _gravar_formulas(ws, codigos + (recolhedores or []))
    if reinf:
        _gravar_aba_reinf(wb, reinf)
    saida = caminho_saida(original)
    try:
        wb.save(saida)
    except PermissionError as erro:
        raise ErroPlanilha("Não consegui gravar: feche a planilha no Excel e tente de novo") from erro
    return saida
