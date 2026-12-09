import re
import tomllib
import unicodedata
from dataclasses import dataclass, field
from pathlib import Path

import openpyxl

from conferencia_impostos.planilha import ABA_REINF, CABECALHO_REINF, ErroPlanilha, RegistroReinf, normalizar_cnpj


CONFIG_PADRAO = Path(__file__).parent / "impostos.toml"
IMPOSTOS = ("IR", "CSLL", "COFINS", "PIS")


@dataclass(frozen=True)
class Pagamento:
    np: int
    data_fato: str  # dd/mm/aaaa
    observacao: str
    base_centavos: int
    retencao_centavos: int
    imposto: str | None = None  # IR, CSLL, COFINS ou PIS; None = par "agregada" (padrão)


@dataclass
class Detalhamento:
    """Um quadro "Detalhamento dos pagamentos" do Reinf. `partes` = (campo, base, retenção); campo é AGREGADA ou um imposto."""
    data_fato: str
    observacao: str
    partes: list[tuple[str, int, int]] = field(default_factory=list)

    @property
    def bruto_centavos(self) -> int:
        """Valor bruto = a base de cálculo. Os impostos da mesma NP repetem a MESMA base (não se soma)."""
        return self.partes[0][1]


@dataclass(frozen=True)
class Natureza:
    codigo: str
    pagamentos: list[Pagamento]

    @property
    def base_centavos(self) -> int:
        return sum(p.base_centavos for p in self.pagamentos)

    @property
    def retencao_centavos(self) -> int:
        return sum(p.retencao_centavos for p in self.pagamentos)

    def detalhamentos(self) -> list[Detalhamento]:
        """Agregada: um quadro por pagamento. Por imposto: os pagamentos da mesma NP e data entram no MESMO quadro,
        cada um no seu par de campos."""
        quadros: list[Detalhamento] = []
        juntos: dict[tuple[int, str], Detalhamento] = {}
        for p in self.pagamentos:
            if p.imposto is None:
                quadros.append(Detalhamento(p.data_fato, p.observacao, [("AGREGADA", p.base_centavos, p.retencao_centavos)]))
                continue
            quadro = juntos.get((p.np, p.data_fato))
            if quadro is None:
                quadro = juntos[(p.np, p.data_fato)] = Detalhamento(p.data_fato, p.observacao)
                quadros.append(quadro)
            elif p.observacao not in quadro.observacao.split(" / "):
                quadro.observacao += f" / {p.observacao}"
            if quadro.partes and quadro.partes[0][1] != p.base_centavos:
                raise ErroPlanilha(f"NP {p.np}: os impostos da mesma natureza têm bases de cálculo diferentes. "
                                   "O valor bruto não fica claro; confira os Pré-Docs.")
            if any(campo == p.imposto for campo, _, _ in quadro.partes):
                raise ErroPlanilha(f"NP {p.np}: o imposto {p.imposto} aparece duas vezes na mesma natureza. Não sei somar sozinho.")
            quadro.partes.append((p.imposto, p.base_centavos, p.retencao_centavos))
        return quadros


@dataclass(frozen=True)
class Beneficiario:
    cnpj: str
    naturezas: list[Natureza]


def _centavos(valor, linha: int) -> int:
    try:
        return round(float(valor) * 100)
    except (TypeError, ValueError) as erro:
        raise ErroPlanilha(f"Não entendi o valor da linha {linha} da aba {ABA_REINF}.") from erro


def _data(valor, linha: int) -> str:
    texto = valor.strftime("%d/%m/%Y") if hasattr(valor, "strftime") else str(valor or "").strip()
    if not re.fullmatch(r"\d{2}/\d{2}/\d{4}", texto):
        raise ErroPlanilha(f"A data de emissão da linha {linha} da aba {ABA_REINF} deve estar como dd/mm/aaaa.")
    return texto


def ler_aba_reinf(caminho: Path) -> list[RegistroReinf]:
    """Lê a aba Reinf que o conferir gravou. Só leitura; qualquer coisa estranha vira ErroPlanilha."""
    wb = openpyxl.load_workbook(caminho, data_only=True)
    if ABA_REINF not in wb.sheetnames:
        raise ErroPlanilha(f"A planilha não tem a aba {ABA_REINF}. Rode a conferência antes e use o arquivo '- conferido'.")
    ws = wb[ABA_REINF]
    if [c.value for c in ws[1]][: len(CABECALHO_REINF)] != CABECALHO_REINF:
        raise ErroPlanilha(f"O cabeçalho da aba {ABA_REINF} não é o esperado. Não edite as colunas da aba.")
    registros = []
    for r in range(2, ws.max_row + 1):
        linha = [ws.cell(r, c).value for c in range(1, 9)]
        if all(v is None for v in linha):
            continue
        np, cnpj, natureza, data, obs, base, total, nome = linha
        natureza = str(natureza or "").strip()
        if not re.fullmatch(r"1\d{4}", natureza):
            raise ErroPlanilha(f"A natureza de rendimento da linha {r} da aba {ABA_REINF} é inválida.")
        if not isinstance(cnpj, (int, float)) and len(re.sub(r"\D", "", str(cnpj or ""))) != 14:
            cnpj = ""  # texto com menos de 14 números: não completar com zeros
        cnpj = normalizar_cnpj(cnpj) if cnpj != "" else ""
        if len(cnpj) != 14 or set(cnpj) == {"0"}:
            raise ErroPlanilha(f"O CNPJ da linha {r} da aba {ABA_REINF} é inválido.")
        if not str(obs or "").strip():
            raise ErroPlanilha(f"A observação da linha {r} da aba {ABA_REINF} está vazia.")
        registros.append(RegistroReinf(int(np), cnpj, natureza, _data(data, r), str(obs).strip(),
                                       _centavos(base, r), _centavos(total, r), str(nome or "").strip()))
    if not registros:
        raise ErroPlanilha(f"A aba {ABA_REINF} não tem nenhuma linha. Nada a declarar.")
    return registros


@dataclass(frozen=True)
class Separacao:
    """Quem tem os impostos em campos separados (Correios): pelo nome do fornecedor (palavra inteira) ou pelo CNPJ."""
    cnpjs: frozenset[str] = frozenset()
    nomes: tuple[str, ...] = ()

    def vale(self, cnpj: str, nome: str) -> bool:
        texto = _normalizar(nome)
        return cnpj in self.cnpjs or any(
            re.search(rf"(?<![A-Z0-9]){re.escape(n)}(?![A-Z0-9])", texto) for n in self.nomes)


def carregar_config(caminho: Path | None = None) -> tuple[Separacao, dict[str, list[str]]]:
    """(quem separa impostos, palavras por imposto) do impostos.toml."""
    with open(caminho or CONFIG_PADRAO, "rb") as f:
        dados = tomllib.load(f)
    separar = dados.get("separar", {})
    cnpjs = frozenset(re.sub(r"\D", "", str(c)) for c in separar.get("cnpjs", []))
    if any(len(c) != 14 for c in cnpjs):
        raise ErroPlanilha("Um CNPJ do impostos.toml não tem 14 números.")
    nomes = tuple(_normalizar(str(n)).strip() for n in separar.get("nomes", []) if str(n).strip())
    palavras = {imp: [_normalizar(t) for t in dados.get("palavras", {}).get(imp, [])] for imp in IMPOSTOS}
    if not all(palavras.values()):
        raise ErroPlanilha("O impostos.toml precisa de palavras para IR, CSLL, COFINS e PIS.")
    return Separacao(cnpjs, nomes), palavras


def _normalizar(texto: str) -> str:
    sem_acento = unicodedata.normalize("NFKD", texto).encode("ascii", "ignore").decode()
    return sem_acento.upper()


def impostos_citados(observacao: str, palavras: dict[str, list[str]]) -> set[str]:
    texto = _normalizar(observacao)
    return {imp for imp, termos in palavras.items()
            if any(re.search(rf"(?<![A-Z0-9]){re.escape(t)}(?![A-Z0-9])", texto) for t in termos)}


def classificar_imposto(np: int, observacao: str, palavras: dict[str, list[str]]) -> str:
    achados = impostos_citados(observacao, palavras)
    if len(achados) != 1:
        raise ErroPlanilha(f"NP {np}: a observação do Pré-Doc deveria citar exatamente um imposto (IR, CSLL, COFINS ou PIS) "
                           f"e citou {len(achados)}. Ajuste as palavras no impostos.toml ou confira a observação.")
    return next(iter(achados))


def agrupar(registros: list[RegistroReinf], separados: Separacao = Separacao(),
            palavras: dict[str, list[str]] | None = None) -> list[Beneficiario]:
    """Um beneficiário por CNPJ (uma inclusão no Reinf), com uma natureza por código e um pagamento por linha.
    Quem está em `separados` (Correios) tem o imposto de cada linha lido da Observação do Pré-Doc."""
    por_cnpj: dict[str, dict[str, list[Pagamento]]] = {}
    for r in registros:
        imposto = classificar_imposto(r.np, r.observacao, palavras) if palavras and separados.vale(r.cnpj, r.nome) else None
        por_cnpj.setdefault(r.cnpj, {}).setdefault(r.natureza, []).append(
            Pagamento(r.np, r.data_emissao, r.observacao, r.base_centavos, r.total_centavos, imposto))
    beneficiarios = [Beneficiario(cnpj, [Natureza(cod, pags) for cod, pags in nats.items()]) for cnpj, nats in por_cnpj.items()]
    for b in beneficiarios:
        for n in b.naturezas:
            n.detalhamentos()  # valida já (imposto repetido) antes de abrir qualquer tela
    return beneficiarios


def avisos_de_impostos(registros: list[RegistroReinf], separados: Separacao, palavras: dict[str, list[str]]) -> list[str]:
    """NPs que NÃO separam impostos mas cuja observação cita um imposto: pode ser um fornecedor que faltou no impostos.toml."""
    return sorted({f"NP {r.np}" for r in registros if not separados.vale(r.cnpj, r.nome) and impostos_citados(r.observacao, palavras)},
                  key=lambda t: int(t[3:]))
