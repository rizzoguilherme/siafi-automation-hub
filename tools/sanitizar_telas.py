#!/usr/bin/env python3
"""Sanitiza telas salvas do SIAFI (HTML) trocando dados reais por valores falsos, no padrao dos fixtures do projeto.

Uso (sempre com -I):
  python -I tools/sanitizar_telas.py --pasta docs/telas-siafi --backup DIR_FORA_DO_REPO a.html b.html
  python -I tools/sanitizar_telas.py --pasta docs/telas-siafi --verificar a.html b.html
  (--extra "TEXTO REAL=SUBSTITUTO" pode ser repetido para trechos que a sanitizacao automatica nao pegou)

Nada e impresso com valores reais: so contagens e mascaras.
"""
import argparse
import html as htmllib
import pathlib
import re
import shutil
import subprocess
import sys

FAKE_CNPJ = ["11222333000181", "61111111000122", "55666777000100", "44555666000177", "33444555000166",
             "22333444000155", "77888999000133", "88999000000144"]
TIPOS_DOC = "NE|NP|NC|NS|NL|OB|DH|PF|RP|DF|DR|GR|PC|ND"
DOC_INICIAL = {"NE": (999, -1), "NP": (555, -1)}
FALSO_DESCRICAO = "DESCRICAO DA NE"
FALSO_NF = "5070"

RE_CNPJ_PLANO = re.compile(r"(?<!\d)\d{14}(?!\d)")
RE_CNPJ_FMT = re.compile(r"(?<!\d)(\d{2})\.(\d{3})\.(\d{3})/(\d{4})-(\d{2})(?!\d)")
RE_CPF_FMT = re.compile(r"(?<!\d)\d{3}\.\d{3}\.\d{3}-\d{2}(?!\d)")
RE_EMAIL = re.compile(r"[\w.+-]+@[\w-]+\.[\w.-]+")
RE_JSESSION = re.compile(r"(?i)(jsessionid=)[^\"'&;\s\]]+")
RE_USUARIO_URL = re.compile(r"(?i)(usuario=)[^\"'&;\s\]>]+")
RE_HEX_LONGO = re.compile(r"(?<![0-9A-Za-z])[0-9a-f]{24,}(?![0-9A-Za-z])")
RE_INFO_USER = re.compile(r'(<div id="infoUser">\s*<div>)([^<]*)(</div>)')
RE_DOC = re.compile(r"(?<!\d)(\d{4})(" + TIPOS_DOC + r")(\d{6})(?!\d)")
RE_NF_ORIGEM = re.compile(r"NF[-.]\d+\.[A-Z0-9][A-Z0-9.\-]*")
RE_NF_OBS = re.compile(r"(NF:\s*)\d+(?:\s+\d+)*")
RE_TEXTAREA = re.compile(r"(<textarea[^>]*>)([^<]*)(</textarea>)")
RE_ID_NOME_ORG = r"nome(?:UgEmitente|UgPagadora|UGEmpenho|PagadoraRecebedora|Ug\w*)"
RE_ID_NOME_FORN = r"(?:nomeCredorDevedor|nomeFavorecido|favorecido_outputNomeFavorecido|nomeCredor\w*)"
RE_UG_HEADER = re.compile(r"(C[oó]digo da UG:\s*<[^>]*>\s*)(\d{6})")
RE_UG_CONTEXTO = re.compile(r"(?i)\b(?:UGP?|UG)\s*[-:]?\s*(\d{6})\b")
RE_UG_CAMPO = re.compile(r'id="[^"]*(?:[Uu][Gg][A-Za-z_]*)"[^>]*?value="(\d{6})"')
CAMPOS_BANCO = [(r"favorecido_banco_input", "001"), (r"favorecido_agencia_input", "0001"),
                (r"favorecido_conta_input", "12345")]


def texto_do_elemento(texto, regex_id):
    achados = []
    for m in re.finditer(r'<[^>]*id="[^"]*' + regex_id + r'"[^>]*>([^<]+)<', texto):
        achados.append(m.group(1).strip())
    for m in re.finditer(r'<[^>]*id="[^"]*' + regex_id + r'"[^>]*?value="([^"]+)"', texto):
        achados.append(m.group(1).strip())
    return [a for a in achados if a]


def valores_de_campo(texto, sufixo_id):
    return [m.group(1) for m in re.finditer(
        r'<input[^>]*\bid="[^"]*' + sufixo_id + r'"[^>]*?\bvalue="([^"]*)"', texto) if m.group(1).strip()]


def ordenados(seq):
    visto = {}
    for item in seq:
        visto.setdefault(item, len(visto))
    return list(visto)


class Coleta:
    """Valores reais encontrados em todos os arquivos, para que o mesmo valor real vire sempre o mesmo falso."""

    def __init__(self, textos):
        self.cnpjs, self.docs, self.ugs, self.orgs, self.forns, self.descricoes, self.bancos = [], [], [], [], [], [], []
        for texto in textos.values():
            ug = RE_UG_HEADER.search(texto)
            if ug:
                self.ugs.append(ug.group(2))
        for texto in textos.values():
            self.cnpjs += [m.group(0) for m in RE_CNPJ_PLANO.finditer(texto) if len(set(m.group(0))) > 1]
            self.cnpjs += ["".join(m.groups()) for m in RE_CNPJ_FMT.finditer(texto)]
            self.docs += [m.group(0) for m in RE_DOC.finditer(texto)]
            self.ugs += RE_UG_CONTEXTO.findall(texto) + RE_UG_CAMPO.findall(texto)
            self.ugs += re.findall(r"(?<!\d)16\d{4}(?!\d)", texto)
            self.orgs += texto_do_elemento(texto, RE_ID_NOME_ORG)
            self.forns += texto_do_elemento(texto, RE_ID_NOME_FORN)
            for sufixo, _ in CAMPOS_BANCO:
                self.bancos += valores_de_campo(texto, sufixo)
            for m in RE_TEXTAREA.finditer(texto):
                conteudo = m.group(2).strip()
                if len(conteudo) > 15:
                    corte = list(re.finditer(r"\s//\s*\d{4}NE\d{6}", conteudo))
                    self.descricoes.append(conteudo[:corte[-1].start()].strip() if corte else conteudo)
        self.cnpjs, self.docs = ordenados(self.cnpjs), ordenados(self.docs)
        self.ugs, self.orgs = ordenados(self.ugs), ordenados(self.orgs)
        self.forns, self.descricoes = ordenados(self.forns), ordenados(self.descricoes)
        self.bancos = ordenados(self.bancos)

    def mapa_cnpj(self):
        return {c: FAKE_CNPJ[i % len(FAKE_CNPJ)] for i, c in enumerate(self.cnpjs)}

    def mapa_doc(self):
        contagem, mapa = {}, {}
        for doc in self.docs:
            m = RE_DOC.fullmatch(doc)
            tipo = m.group(2)
            k = contagem.get(tipo, 0)
            contagem[tipo] = k + 1
            inicio, passo = DOC_INICIAL.get(tipo, (1, 1))
            mapa[doc] = f"{m.group(1)}{tipo}{inicio + passo * k:06d}"
        return mapa

    def mapa_ug(self):
        return {ug: f"99900{i + 1}" if i < 9 else f"9990{i + 1}" for i, ug in enumerate(self.ugs)}

    def mapa_nomes(self):
        mapa = {}
        for i, nome in enumerate(self.orgs):
            mapa[nome] = "UNIDADE GESTORA EXEMPLO" + ("" if i == 0 else f" {i + 1}")
        for i, nome in enumerate(self.forns):
            mapa[nome] = "FORNECEDOR EXEMPLO" + ("" if i == 0 else f" {i + 1}")
        return mapa


class Sanitizador:
    def __init__(self, coleta, extras):
        self.cnpj, self.doc, self.ug = coleta.mapa_cnpj(), coleta.mapa_doc(), coleta.mapa_ug()
        self.nomes = coleta.mapa_nomes()
        self.descricoes = coleta.descricoes
        self.extras = extras
        self.tokens = []

    def tok(self, valor):
        self.tokens.append(valor)
        return f"\x00{len(self.tokens) - 1}\x00"

    def literais(self, texto, pares):
        """Troca trechos exatos, do mais longo para o mais curto, sem que um falso volte a ser trocado."""
        for real, falso in sorted(pares, key=lambda p: -len(p[0])):
            if not real:
                continue
            variantes = {real, htmllib.escape(real, quote=False), htmllib.unescape(real)}
            for v in variantes:
                texto = texto.replace(v, self.tok(falso))
        return texto

    def aplicar(self, texto):
        self.tokens = []
        texto = RE_JSESSION.sub(lambda m: m.group(1) + self.tok("SESSAO"), texto)
        texto = RE_USUARIO_URL.sub(lambda m: m.group(1) + self.tok("USUARIO"), texto)
        texto = RE_HEX_LONGO.sub(lambda m: self.tok("0" * len(m.group(0))), texto)
        texto = RE_INFO_USER.sub(lambda m: m.group(1) + self.tok("USUARIO ") + m.group(3), texto)
        texto = re.sub(r'(?i)(name="javax\.faces\.ViewState"[^>]*?value=")[^"]*(")',
                       lambda m: m.group(1) + self.tok("j_id1") + m.group(2), texto)
        texto = re.sub(r'(?i)(value=")https?://[^"]*(/pix[^"]*|pix[^"]*)(")',
                       lambda m: m.group(1) + self.tok("http://exemplo.invalid/pix") + m.group(3), texto)
        texto = RE_EMAIL.sub(lambda m: self.tok("email@exemplo.invalid"), texto)
        texto = RE_CPF_FMT.sub(lambda m: self.tok("000.000.000-00"), texto)
        # textareas (Observacao): a descricao real e tudo o que vem antes da NE
        def textarea(m):
            conteudo = m.group(2)
            if len(conteudo.strip()) <= 15:
                return m.group(0)
            corte = list(re.finditer(r"\s//\s*\d{4}NE\d{6}", conteudo))
            cauda = conteudo[corte[-1].start():] if corte else ""
            return m.group(1) + self.tok(FALSO_DESCRICAO) + cauda + m.group(3)
        texto = RE_TEXTAREA.sub(textarea, texto)
        texto = self.literais(texto, [(d, FALSO_DESCRICAO) for d in self.descricoes])
        texto = self.literais(texto, list(self.nomes.items()))
        texto = self.literais(texto, self.extras)
        texto = RE_CNPJ_FMT.sub(lambda m: self.tok(self.formatar_cnpj(self.cnpj.get("".join(m.groups()), "11222333000181"))), texto)
        texto = RE_CNPJ_PLANO.sub(
            lambda m: self.tok(self.cnpj[m.group(0)]) if m.group(0) in self.cnpj else m.group(0), texto)
        texto = RE_DOC.sub(lambda m: self.tok(self.doc.get(m.group(0), m.group(1) + m.group(2) + "000001")), texto)
        texto = RE_NF_ORIGEM.sub(lambda m: self.tok("NF-1234.EXEMPLO.C"), texto)
        texto = RE_NF_OBS.sub(lambda m: m.group(1) + self.tok(FALSO_NF), texto)
        for ug, falso in self.ug.items():
            texto = re.sub(r"(?<!\d)" + re.escape(ug) + r"(?!\d)", lambda m, f=falso: self.tok(f), texto)
        for sufixo, falso in CAMPOS_BANCO:
            texto = re.sub(r'(<input[^>]*\bid="[^"]*' + sufixo + r'"[^>]*?\bvalue=")[^"]*(")',
                           lambda m, f=falso: m.group(1) + self.tok(f) + m.group(2), texto)
        return re.sub(r"\x00(\d+)\x00", lambda m: self.tokens[int(m.group(1))], texto)

    @staticmethod
    def formatar_cnpj(c):
        return f"{c[0:2]}.{c[2:5]}.{c[5:8]}/{c[8:12]}-{c[12:14]}"


def palavras(texto):
    limpo = re.sub(r"<[^>]*>", " ", texto)
    return {p for p in re.findall(r"[A-ZÀ-Ú][A-ZÀ-Ú0-9]{3,}", htmllib.unescape(limpo).upper())}


def palavras_seguras(raiz):
    """Palavras que ja existem nos fixtures rastreados (sanitizados): nao contam como dado sensivel."""
    saida = subprocess.run(["git", "-C", str(raiz), "ls-files", "docs/telas-siafi/*.html"],
                           capture_output=True, text=True, check=True).stdout.split()
    seguras = set()
    for arquivo in saida:
        seguras |= palavras((raiz / arquivo).read_text(encoding="utf-8", errors="replace"))
    return seguras


def verificar(textos, coleta, raiz, extras):
    problemas = 0
    sensiveis = set()
    for fonte in coleta.orgs + coleta.forns + coleta.descricoes + [r for r, _ in extras]:
        sensiveis |= palavras(fonte)
    sensiveis -= palavras_seguras(raiz)
    reais_literais = set(coleta.cnpjs) | set(coleta.docs) | set(coleta.ugs) | set(coleta.bancos)
    for nome, texto in textos.items():
        achou = []
        for c in RE_CNPJ_PLANO.findall(texto):
            if len(set(c)) > 1 and c not in FAKE_CNPJ:
                achou.append("cnpj nao ficticio")
        achou += ["doc real" for m in RE_DOC.findall(texto) if "".join(m) in coleta.docs]
        achou += ["codigo de UG real" for ug in coleta.ugs if re.search(r"(?<!\d)" + ug + r"(?!\d)", texto)]
        for sufixo, falso in CAMPOS_BANCO:
            achou += ["valor bancario real" for v in valores_de_campo(texto, sufixo) if v != falso]
        achou += ["usuario na url" for m in RE_USUARIO_URL.finditer(texto) if m.group(0).split("=", 1)[1] != "USUARIO"]
        achou += ["hex longo" for h in RE_HEX_LONGO.findall(texto) if set(h) != {"0"}]
        achou += ["nome do usuario" for m in RE_INFO_USER.finditer(texto) if m.group(2).strip() != "USUARIO"]
        achou += ["cpf" for _ in RE_CPF_FMT.findall(texto)] + ["email" for _ in RE_EMAIL.findall(texto)]
        achou += ["jsessionid" for m in re.finditer(r"(?i)jsessionid=(?!SESSAO)", texto)]
        for palavra in sorted(sensiveis):
            n = len(re.findall(r"(?<![A-Za-zÀ-ú0-9])" + re.escape(palavra) + r"(?![A-Za-zÀ-ú0-9])", texto))
            if n:
                achou.append(f"palavra sensivel '{palavra[0]}...' ({len(palavra)} letras) x{n}")
        problemas += len(achou)
        print(f"  {nome}: " + ("limpo" if not achou else "; ".join(sorted(set(achou)))))
    return problemas


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--pasta", required=True)
    ap.add_argument("--backup")
    ap.add_argument("--verificar", action="store_true")
    ap.add_argument("--extra", action="append", default=[])
    ap.add_argument("arquivos", nargs="+")
    a = ap.parse_args()
    pasta = pathlib.Path(a.pasta).resolve()
    raiz = pasta.parent.parent
    extras = [tuple(e.split("=", 1)) for e in a.extra]
    textos = {n: (pasta / n).read_text(encoding="utf-8") for n in a.arquivos}
    coleta = Coleta(textos)
    print(f"Coletado: {len(coleta.cnpjs)} CNPJ, {len(coleta.docs)} documentos, {len(coleta.ugs)} UG, "
          f"{len(coleta.orgs)} nomes de UG, {len(coleta.forns)} nomes de fornecedor, "
          f"{len(coleta.descricoes)} descricoes, {len(coleta.bancos)} valores bancarios.")
    if a.verificar:
        return 1 if verificar(textos, coleta, raiz, extras) else 0
    if not a.backup:
        sys.exit("informe --backup com uma pasta FORA do repositorio")
    backup = pathlib.Path(a.backup).resolve()
    if raiz in backup.parents or backup == raiz:
        sys.exit("o backup tem de ficar fora do repositorio")
    backup.mkdir(parents=True, exist_ok=True)
    for n in a.arquivos:
        shutil.copy2(pasta / n, backup / n)
    san = Sanitizador(coleta, extras)
    novos = {}
    for n, texto in textos.items():
        novos[n] = san.aplicar(texto)
        (pasta / n).write_text(novos[n], encoding="utf-8", newline="")
    print("Sanitizado. Verificando o resultado:")
    return 1 if verificar(novos, coleta, raiz, extras) else 0


if __name__ == "__main__":
    sys.exit(main())
