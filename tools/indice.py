"""Ferramenta do índice do projeto (docs/INDICE.md): mostra o mapa de classes e confere se o índice está em dia.

Uso (da raiz do repositório; sempre com -I para não carregar módulos do diretório atual):
    python -I tools/indice.py classes [modulo]   lista cada classe de src/main (ou src/test com --testes), com linhas e a
                                                  primeira frase do Javadoc: uma visão geral barata, sem abrir arquivos
    python -I tools/indice.py verificar           confere docs/INDICE.md: caminhos que não existem, classes citadas que
                                                  não existem e classes de src/main que o índice não menciona
Código de saída 1 se a verificação achar problema.
"""
import re
import sys
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[1]
MODULOS = ["siafi-core", "siafi-dh", "siafi-impostos", "siafi-app"]
INDICE = RAIZ / "docs" / "INDICE.md"
CRASE = re.compile(r"`([^`\n]+)`")
CLASSE = re.compile(r"^[A-Z][A-Za-z0-9]*$")
JAVADOC = re.compile(r"/\*\*(.*?)\*/", re.S)
TIPO = re.compile(r"^\s*(?:public\s+|final\s+|abstract\s+|sealed\s+|static\s+)*(class|interface|record|enum)\s+(\w+)", re.M)


def arquivos_java(modulo, testes=False):
    base = RAIZ / modulo / "src" / ("test" if testes else "main") / "java"
    return sorted(base.rglob("*.java")) if base.is_dir() else []


def primeira_frase(texto):
    """A primeira frase do Javadoc que precede o primeiro tipo do arquivo (sem asteriscos nem tags)."""
    m = TIPO.search(texto)
    if not m:
        return ""
    antes = texto[: m.start()]
    docs = JAVADOC.findall(antes)
    if not docs:
        return ""
    linhas = [re.sub(r"^\s*\*\s?", "", l).strip() for l in docs[-1].strip().splitlines()]
    corpo = " ".join(l for l in linhas if l and not l.startswith("@"))
    corpo = re.sub(r"\{@\w+\s+([^}]*)\}", r"\1", corpo)
    corpo = re.sub(r"<[^>]+>", "", corpo)
    frase = re.split(r"(?<=[.!?])\s", corpo, maxsplit=1)[0]
    return frase[:140]


def comando_classes(args):
    testes = "--testes" in args
    filtro = [a for a in args if not a.startswith("--")]
    for modulo in (filtro or MODULOS):
        for p in arquivos_java(modulo, testes):
            texto = p.read_text(encoding="utf-8")
            rel = p.relative_to(RAIZ / modulo / "src" / ("test" if testes else "main") / "java").as_posix()
            print(f"{modulo}  {rel}  ({len(texto.splitlines())} linhas)  {primeira_frase(texto)}")
    return 0


def pacotes_existentes():
    """Todos os sufixos de diretório de src/main/java e src/test/java (ex.: dh/regras, app/ui/tema, navegacao)."""
    sufixos = set()
    for modulo in MODULOS:
        for tipo in ("main", "test"):
            base = RAIZ / modulo / "src" / tipo / "java"
            if not base.is_dir():
                continue
            for d in base.rglob("*"):
                if d.is_dir():
                    partes = d.relative_to(base).parts
                    for i in range(len(partes)):
                        sufixos.add("/".join(partes[i:]))
    return sufixos


def nomes_de_classe_existentes():
    todos = set()
    for modulo in MODULOS:
        for testes in (False, True):
            for p in arquivos_java(modulo, testes):
                todos.add(p.stem)
    return todos


def comando_verificar():
    if not INDICE.is_file():
        print("docs/INDICE.md não existe.")
        return 1
    texto = INDICE.read_text(encoding="utf-8")
    problemas = []
    existentes = nomes_de_classe_existentes()
    pacotes = pacotes_existentes()
    citadas = set()
    for m in CRASE.finditer(texto):
        t = m.group(1).strip()
        if any(c in t for c in " <>*%{}|=$#") or t.startswith(("http", "-", ".\\", "\\")):
            continue
        if "/" in t:
            caminho = t.rstrip("/")
            if not (RAIZ / caminho).exists() and caminho not in pacotes:
                problemas.append(f"caminho citado não existe: {t}")
        elif CLASSE.match(t):
            citadas.add(t)
            if t not in existentes:
                problemas.append(f"classe citada não existe: {t}")
    for modulo in MODULOS:
        for p in arquivos_java(modulo, False):
            if p.stem != "package-info" and p.stem not in citadas:
                problemas.append(f"classe de src/main não está no índice: {modulo} {p.stem}")
    for linha in problemas:
        print(linha)
    if problemas:
        print(f"\n{len(problemas)} problema(s). Atualize docs/INDICE.md (tools/indice.py classes mostra o mapa atual).")
        return 1
    print(f"Índice em dia: {len(citadas)} classes citadas, nenhuma classe de src/main faltando.")
    return 0


def main(argv):
    if len(argv) < 2 or argv[1] in ("-h", "--help"):
        print(__doc__)
        return 0
    if argv[1] == "classes":
        return comando_classes(argv[2:])
    if argv[1] == "verificar":
        return comando_verificar()
    print(__doc__)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv))
