import argparse
import sys
from dataclasses import dataclass, field, replace
from datetime import date, timedelta
from pathlib import Path

from conferencia_impostos.periodos import periodo_pagamento, periodo_vencimento
from conferencia_impostos.planilha import (
    MOTIVO_OUTRO_ANO, CodigoNP, ErroPlanilha, Lancamento, RegistroReinf, comparar, gravar_conferida, ler_planilha, linhas_sem_lancamento)
from siafi_core.calendario import PASTA_FERIADOS_PADRAO, FeriadosAusentes
from siafi_core.conexao import PORTA_PADRAO, conectar
from siafi_core.erros import ParouNoSiafi
from siafi_core.seletores import carregar_seletores
from siafi_core.telas.documento_habil import (
    abrir_aba_deducao, abrir_predoc, fechar_predoc, ler_data_emissao, ler_deducoes, ler_predoc, voltar)
from siafi_core.telas.gercomp import abrir_np, ir_para_gercomp, ler_todas_as_paginas, pesquisar, preencher_filtros



@dataclass(frozen=True)
class Resumo:
    saida: Path
    verdes: int
    vermelhos: list[str]
    fora_da_planilha: list[int]
    linhas_nao_np: list[int]
    varios_recolhedores: list[int] = field(default_factory=list)
    de_outro_ano: list[int] = field(default_factory=list)
    na_planilha_sem_siafi: list[int] = field(default_factory=list)
    dar: list[int] = field(default_factory=list)
    mistas: list[int] = field(default_factory=list)
    reinf: int = 0  # linhas gravadas na aba Reinf
    naturezas_corrigidas: list[str] = field(default_factory=list)  # "NP n: lido -> normalizado"
    sem_reinf: list[int] = field(default_factory=list)  # NPs com Natureza que não entraram na aba (divergem da planilha)


def executar(page, planilha: Path, hoje: date, dia_limite: int, pasta_feriados: Path) -> Resumo:
    """Confere o GERCOMP contra a planilha. Só lê o SIAFI. A cópia só é gravada se tudo der certo."""
    sel = carregar_seletores()
    pagamento = periodo_pagamento(hoje, pasta_feriados)
    vencimento = periodo_vencimento(hoje, dia_limite, pasta_feriados)
    linhas_planilha = ler_planilha(planilha)

    ir_para_gercomp(page, sel)
    preencher_filtros(page, sel, status="REALIZADO", tipo_compromisso="DEDUCAO", agrupamento="FAVORECIDO_RECOLHEDOR",
                      pagamento=pagamento, vencimento=vencimento)
    pesquisar(page, sel)
    lidos = [Lancamento(l.np, l.ano, l.cnpj, l.valor_centavos, None, l.pagina, l.indice)
             for l in ler_todas_as_paginas(page, sel)]

    # A mesma NP pode aparecer em mais de uma linha (um DARF por linha): soma e abre uma vez só.
    por_np: dict[tuple[int, int], list[Lancamento]] = {}
    for lan in lidos:
        por_np.setdefault((lan.np, lan.ano), []).append(lan)

    codigos: list[CodigoNP] = []
    recolhedores: list[CodigoNP] = []
    lancamentos: list[Lancamento] = []
    varios_recolhedores: list[int] = []
    dar: list[int] = []
    mistas: list[int] = []
    reinf_por_np: dict[int, list[RegistroReinf]] = {}
    naturezas_corrigidas: list[str] = []
    for (np, ano), itens in por_np.items():
        primeiro = itens[0]
        abrir_np(page, primeiro.indice, sel, np, ano, pagina=primeiro.pagina)
        try:
            data_emissao = ler_data_emissao(page, sel)
            abrir_aba_deducao(page, sel)
            deducoes = ler_deducoes(page, sel)
            registros = _ler_predocs(page, sel, np, data_emissao, deducoes)
        except ParouNoSiafi as erro:
            if f"NP {np}" in erro.mensagem:
                raise
            raise ParouNoSiafi(erro.tela, erro.passo, f"NP {np}: {erro.mensagem}") from erro
        for original, natureza in sorted({(d.natureza_original, d.natureza) for d in deducoes if d.natureza_original}):
            naturezas_corrigidas.append(f"NP {np}: {original} -> {natureza}")
        if registros:
            reinf_por_np[np] = registros
        voltar(page, sel)
        # DAR (imposto municipal) não tem código de recolhimento: a NP é conferida pelo valor, mas não entra em coluna de código.
        sem_codigo = [d for d in deducoes if d.codigo is None]
        deducoes = [d for d in deducoes if d.codigo is not None]
        if sem_codigo and deducoes:
            # NP com um item de DAR (sem código) e outro de DARF: a planilha tem uma linha para cada item e o
            # código vai só para a linha do DARF (casada pelo valor).
            if len({d.recolhedor_cnpj for d in deducoes}) > 1:
                raise ParouNoSiafi("Documento Hábil", "ler a aba Dedução",
                                   f"A NP {np} mistura DAR e DARF e ainda tem vários recolhedores; não sei como separar")
            mistas.append(np)
        elif sem_codigo:
            dar.append(np)
        if len({d.recolhedor_cnpj for d in deducoes}) > 1:
            # Vários recolhedores (CEDAE): compara a SOMA dos recolhedores com o valor da NP na planilha
            # e cria uma linha por recolhedor.
            varios_recolhedores.append(np)
            recolhedores.extend(CodigoNP(np, d.codigo, d.valor_centavos, d.recolhedor_cnpj) for d in deducoes)
            lancamentos.append(Lancamento(np, ano, "", sum(d.valor_centavos for d in deducoes), None))
            continue
        cnpjs = {l.cnpj for l in itens}
        if len(cnpjs) > 1:
            raise ParouNoSiafi("Documento Hábil", "ler a aba Dedução",
                               f"O GERCOMP mostra mais de um recolhedor para a NP {np}, mas a aba Dedução não confirma")
        codigos.extend(CodigoNP(np, d.codigo, d.valor_centavos, d.recolhedor_cnpj) for d in deducoes)
        lancamentos.append(Lancamento(np, ano, cnpjs.pop(), sum(l.valor_centavos for l in itens), None))

    # Em janeiro as NPs do mês anterior são do ano passado: aceita o ano de hoje e o do mês anterior.
    anos = {hoje.year, (hoje.replace(day=1) - timedelta(days=1)).year}
    resultados, nao_np = comparar(lancamentos, linhas_planilha, anos_planilha=anos, nps_sem_cnpj=varios_recolhedores)
    sem_siafi = linhas_sem_lancamento(lidos, linhas_planilha)
    # Só as NPs que conferem com a planilha vão para a aba Reinf: o que diverge precisa de revisão antes de declarar.
    confere = {r.lancamento.np for r in resultados if r.confere}
    nome_da_linha = {l.linha: l.nome for l in linhas_planilha}
    nome_da_np = {r.lancamento.np: next((nome_da_linha[n] for n in r.linhas if nome_da_linha.get(n)), "") for r in resultados}
    reinf = [replace(reg, nome=nome_da_np.get(np, "")) for np, regs in reinf_por_np.items() if np in confere for reg in regs]
    sem_reinf = sorted(np for np in reinf_por_np if np not in confere)
    saida = gravar_conferida(planilha, resultados, codigos, sem_siafi=sem_siafi, recolhedores=recolhedores, reinf=reinf)
    outro_ano = lambda r: (r.motivo or "").startswith(MOTIVO_OUTRO_ANO)
    return Resumo(
        saida=saida,
        verdes=sum(1 for r in resultados if r.confere),
        vermelhos=[f"NP {r.lancamento.np}: {r.motivo}" for r in resultados if not r.confere and r.linhas],
        fora_da_planilha=[r.lancamento.np for r in resultados if not r.confere and not r.linhas and not outro_ano(r)],
        linhas_nao_np=[l.linha for l in nao_np],
        varios_recolhedores=varios_recolhedores,
        de_outro_ano=[r.lancamento.np for r in resultados if outro_ano(r)],
        na_planilha_sem_siafi=sorted({l.np for l in sem_siafi}),
        dar=dar,
        mistas=mistas,
        reinf=len(reinf),
        naturezas_corrigidas=naturezas_corrigidas,
        sem_reinf=sem_reinf,
    )


def _ler_predocs(page, sel: dict, np: int, data_emissao: str, deducoes) -> list[RegistroReinf]:
    """Abre o Pré-Doc de cada dedução com Natureza de Rendimento (uma vez por dedução) e monta os registros do Reinf."""
    registros = []
    for indice in sorted({d.indice for d in deducoes if d.natureza}):
        natureza = next(d.natureza for d in deducoes if d.indice == indice)
        abrir_predoc(page, sel, indice)
        predoc = ler_predoc(page, sel)
        fechar_predoc(page, sel)
        registros.extend(RegistroReinf(np, l.recolhedor_cnpj, natureza, data_emissao, predoc.observacao,
                                       l.base_centavos, l.total_centavos) for l in predoc.linhas)
    return registros


def formatar_resumo(r: Resumo) -> str:
    """Texto para o terminal. Sem CNPJ, sem valores."""
    linhas = [
        "Conferência concluída.",
        f"Planilha gravada em: {r.saida}",
        f"NPs que conferem (verde): {r.verdes}",
        f"NPs que divergem (vermelho): {len(r.vermelhos)}",
        *[f"  - {v}" for v in r.vermelhos],
        f"NPs do GERCOMP fora da planilha: {len(r.fora_da_planilha)}",
        *[f"  - NP {n}" for n in r.fora_da_planilha],
        f"NPs de DAR (sem código de recolhimento; conferidas só por NP, CNPJ e valor): {len(r.dar)}",
        *[f"  - NP {n}" for n in r.dar],
        f"NPs com um item de DAR e outro de DARF (código só na linha do DARF): {len(r.mistas)}",
        *[f"  - NP {n}" for n in r.mistas],
        f"NPs de outro ano (não conferidas): {len(r.de_outro_ano)}",
        *[f"  - NP {n}" for n in r.de_outro_ano],
        f"NPs com mais de um recolhedor (soma conferida, uma linha por recolhedor): {len(r.varios_recolhedores)}",
        *[f"  - NP {n}" for n in r.varios_recolhedores],
        f"NPs da planilha que o GERCOMP não trouxe (amarelo): {len(r.na_planilha_sem_siafi)}",
        *[f"  - NP {n}" for n in r.na_planilha_sem_siafi],
        f"Pagamentos gravados na aba Reinf: {r.reinf}",
        f"Naturezas de Rendimento que o SIAFI mostrou com um zero a mais (normalizadas; corrija no SIAFI se puder): {len(r.naturezas_corrigidas)}",
        *[f"  - {n}" for n in r.naturezas_corrigidas],
        f"NPs com Natureza de Rendimento que NÃO entraram na aba Reinf (divergem da planilha): {len(r.sem_reinf)}",
        *[f"  - NP {n}" for n in r.sem_reinf],
        f"Linhas da planilha que não são NP (não conferidas): {len(r.linhas_nao_np)}",
        *[f"  - linha {n}" for n in r.linhas_nao_np],
        "Confira os valores na tela preta do SIAFI.",
    ]
    return "\n".join(linhas)


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Confere as deduções do GERCOMP contra a planilha de impostos (somente leitura).")
    ap.add_argument("planilha", type=Path)
    ap.add_argument("--dia-vencimento", type=int, help="dia de 20 a 25 do mês atual")
    args = ap.parse_args(argv)

    if not args.planilha.is_file():
        print(f"Planilha não encontrada: {args.planilha}")
        return 2
    dia = args.dia_vencimento
    if dia is None:
        try:
            dia = int(input("Dia de vencimento (20 a 25): "))
        except ValueError:
            dia = 0
    if not 20 <= dia <= 25:
        print("O dia de vencimento deve estar entre 20 e 25.")
        return 2

    from playwright.sync_api import TimeoutError as PlaywrightTimeout
    from playwright.sync_api import sync_playwright

    try:
        with sync_playwright() as pw:
            page = conectar(pw, PORTA_PADRAO)
            resumo = executar(page, args.planilha, date.today(), dia, PASTA_FERIADOS_PADRAO)
    except ParouNoSiafi as erro:
        print(f"PAROU. Nenhuma planilha foi gravada.\n  Tela: {erro.tela}\n  Passo: {erro.passo}\n  O que aconteceu: {erro.mensagem}")
        return 1
    except (ErroPlanilha, FeriadosAusentes) as erro:
        print(f"PAROU. {erro}")
        return 1
    except PlaywrightTimeout as erro:
        print("PAROU. Nenhuma planilha foi gravada.\n  O SIAFI não respondeu a tempo em algum passo. "
              "Confira se o SIAFI está na tela inicial (sem Documento Hábil aberto) e rode de novo.\n"
              f"  Detalhe técnico: {str(erro).splitlines()[0]}")
        return 1
    print(formatar_resumo(resumo))
    return 0


if __name__ == "__main__":
    sys.exit(main())
