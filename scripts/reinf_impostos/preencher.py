import argparse
import re
import sys
from pathlib import Path

from conferencia_impostos.planilha import ErroPlanilha
from reinf_impostos.planilha import Beneficiario, agrupar, avisos_de_impostos, carregar_config, ler_aba_reinf
from siafi_core.conexao import PORTA_PADRAO
from siafi_core.erros import ParouNoSiafi
from siafi_core.seletores import carregar_seletores
from siafi_core.telas import receita, reinf

SERVICO = "Minhas Retenções e Outras Informações Fiscais (EFD-Reinf)"
GRUPO_SUPORTADO = "17"
ESPERA_ENVIO_MS = 15 * 60 * 1000  # tempo que o usuário tem para conferir, enviar com o SERPRO e ver o totalizador


def validar_periodo(periodo: str) -> str:
    if not re.fullmatch(r"(0[1-9]|1[0-2])/\d{4}", periodo):
        raise ErroPlanilha("O período deve estar no formato MM/AAAA, como 09/2026.")
    return periodo


def resumo_do_plano(beneficiarios: list[Beneficiario], periodo: str, avisos: list[str] | None = None) -> str:
    """Texto para o usuário aprovar. Sem CNPJ e sem valores."""
    nats = [n for b in beneficiarios for n in b.naturezas]
    fora_do_periodo = sorted({p.np for n in nats for p in n.pagamentos if p.data_fato[3:] != periodo})
    linhas = [
        f"Período de apuração: {periodo}",
        f"Beneficiários (uma inclusão no Reinf para cada): {len(beneficiarios)}",
        f"Naturezas de rendimento: {len(nats)}",
        f"Detalhamentos de pagamento: {sum(len(n.detalhamentos()) for n in nats)}",
    ]
    separados = sorted({p.np for n in nats for p in n.pagamentos if p.imposto})
    if separados:
        linhas.append(f"NPs com impostos em campos separados (lidos da Observação): {', '.join(map(str, separados))}")
    if avisos:
        linhas.append(f"ATENÇÃO: a observação cita imposto, mas o beneficiário não está na lista do impostos.toml: {', '.join(avisos)}")
    for i, b in enumerate(beneficiarios, 1):
        linhas.append(f"  {i}. naturezas {', '.join(n.codigo for n in b.naturezas)} · {sum(len(n.detalhamentos()) for n in b.naturezas)} detalhamento(s)")
    if fora_do_periodo:
        linhas.append(f"ATENÇÃO: NPs com data de emissão fora do período {periodo}: {', '.join(map(str, fora_do_periodo))}")
    return "\n".join(linhas)


def comparar_totalizador(b: Beneficiario, periodo: str, lido: tuple) -> list[str]:
    """Compara o totalizador (já enviado pelo usuário) com a planilha. Devolve a lista de divergências."""
    periodo_lido, cnpj_lido, linhas = lido
    problemas = []
    if periodo_lido != periodo:
        problemas.append("o período do totalizador é diferente do informado")
    if cnpj_lido != b.cnpj:
        problemas.append("o beneficiário do totalizador é diferente do esperado")
    esperadas = {n.codigo: (n.base_centavos, n.retencao_centavos) for n in b.naturezas}
    lidas: dict[str, list[int]] = {}
    for l in linhas:
        acc = lidas.setdefault(l.natureza, [0, 0])
        acc[0] += l.base_centavos
        acc[1] += l.retido_centavos
    for codigo, esperado in esperadas.items():
        if codigo not in lidas:
            problemas.append(f"a natureza {codigo} não aparece no totalizador")
        elif tuple(lidas[codigo]) != esperado:
            problemas.append(f"a natureza {codigo} tem base ou valor retido diferente da planilha")
    for codigo in lidas.keys() - esperadas.keys():
        problemas.append(f"o totalizador tem a natureza {codigo}, que não estava na planilha")
    return problemas


def preencher_beneficiario(page, sel: dict, b: Beneficiario, periodo: str, cnpj_btl: str) -> None:
    """Preenche TODA a inclusão de um beneficiário. Nunca clica em Salvar rascunho nem em Concluir e enviar."""
    reinf.abrir_inclusao_r4020(page, sel)
    reinf.preencher_identificacao(page, sel, periodo, cnpj_btl, b.cnpj)
    for posicao, natureza in enumerate(b.naturezas):
        if not natureza.codigo.startswith(GRUPO_SUPORTADO):
            raise ParouNoSiafi("EFD-Reinf", "incluir a natureza", f"Só o grupo {GRUPO_SUPORTADO} é suportado nesta versão")
        reinf.incluir_natureza(page, sel, GRUPO_SUPORTADO, natureza.codigo)
        for d in natureza.detalhamentos():
            reinf.incluir_pagamento(page, sel, natureza.codigo, d.data_fato, d.partes, d.observacao)
    pendentes = reinf.ler_inconsistencias(page)
    if pendentes:
        raise ParouNoSiafi("EFD-Reinf", "conferir as inconsistências", f"O Reinf aponta {pendentes} inconsistência(s) antes do envio")


def executar(playwright, planilha: Path, periodo: str, cnpj_btl: str, porta: int, io, comecar_no: int = 1) -> None:
    """`io` tem avisar(texto) e esperar(texto): o usuário aperta Enter. Tudo que é decisão humana passa por ele."""
    sel = carregar_seletores()
    periodo = validar_periodo(periodo)
    registros = ler_aba_reinf(planilha)
    separados, palavras = carregar_config()
    beneficiarios = agrupar(registros, separados, palavras)
    if not 1 <= comecar_no <= len(beneficiarios):
        raise ErroPlanilha(f"--comecar-no deve estar entre 1 e {len(beneficiarios)}.")
    plano = resumo_do_plano(beneficiarios, periodo, avisos_de_impostos(registros, separados, palavras))
    if comecar_no > 1:
        plano += (f"\nCOMEÇANDO NO BENEFICIÁRIO {comecar_no}: os de 1 a {comecar_no - 1} serão PULADOS "
                  "(um beneficiário já enviado não pode ser preenchido de novo).")
    io.avisar(plano)
    io.esperar("Confere? Aperte Enter para começar (Ctrl+C cancela).")

    io.avisar("Conectando ao Chrome da ferramenta...")
    _, aba = receita.conectar_receita(playwright, sel, porta)
    io.avisar("Conectado. Verificando o login na Receita...")
    if not receita.esta_logado(aba, sel):
        io.esperar("Não vi a sessão iniciada. Faça o login com o gov.br na aba do Chrome (mesma maneira do SIAFI) "
                   "e depois aperte Enter AQUI no terminal.")
    aba = receita.garantir_login(aba, sel)
    io.avisar("Login ok. Conferindo a representação do batalhão...")
    receita.trocar_representacao(aba, sel, cnpj_btl, avisar=io.avisar)
    io.avisar("Representação do batalhão ok. Pesquisando o serviço do EFD-Reinf (abre numa aba nova)...")
    page = receita.abrir_reinf(aba, sel, SERVICO)
    io.avisar("Aba do Reinf aberta. Conferindo o contribuinte (pode pedir autenticação nessa aba)...")
    receita.conferir_boas_vindas(page, sel, cnpj_btl)
    io.esperar("O Reinf abriu para o batalhão certo. Abra o SERPRO agora e aperte Enter quando estiver aberto.")

    for i, b in enumerate(beneficiarios, 1):
        if i < comecar_no:
            continue
        etapa = "preenchendo"
        try:
            preencher_beneficiario(page, sel, b, periodo, cnpj_btl)
            etapa = "esperando_envio"
            io.avisar(f"Beneficiário {i} de {len(beneficiarios)} preenchido, 0 inconsistências.\n"
                      "AGORA É COM VOCÊ: confira a tela e clique em 'Concluir e enviar' (com o SERPRO aberto).\n"
                      "Eu espero a tabela do totalizador aparecer. Não clico em nada.")
            reinf.esperar_totalizador(page, sel, ESPERA_ENVIO_MS, ao_mensagem=lambda texto: io.avisar(
                f"O REINF RESPONDEU: {texto}\n"
                "Se o erro for passageiro (ex.: 429 Too Many Requests), espere um pouco e clique em 'Concluir e enviar' de novo "
                "na mesma tela. Eu continuo esperando o totalizador e não clico em nada. Ctrl+C encerra."))
            problemas = comparar_totalizador(b, periodo, reinf.ler_totalizador(page, sel))
            if problemas:
                raise ParouNoSiafi("EFD-Reinf", "conferir o totalizador", "; ".join(problemas))
            io.avisar(f"Totalizador do beneficiário {i} confere com a planilha. "
                      f"(Enviado: se precisar recomeçar, use --comecar-no {i + 1}.)")
            etapa = "enviado"
            if i < len(beneficiarios):
                reinf.incluir_novo_pagamento(page, sel)
        except ParouNoSiafi as erro:
            raise ParouNoSiafi(erro.tela, erro.passo,
                               f"{erro.mensagem} | {_orientacao_de_retomada(i, etapa, len(beneficiarios))}") from erro
    io.avisar("Terminei. Para encerrar, no Reinf: Rendimentos Pagos/Creditados (R-4000) > "
              "Fechamento e reabertura eventos periódicos (R-4099) > Fechar o que está aberto. Esse passo é seu.")


def _orientacao_de_retomada(i: int, etapa: str, total: int) -> str:
    """Para não repetir o que já foi enviado: um beneficiário enviado não pode ser preenchido de novo."""
    if etapa == "preenchendo":
        return (f"O beneficiário {i} NÃO foi enviado (falhou no preenchimento). Os de 1 a {i - 1} já foram enviados e conferidos. "
                f"Para recomeçar sem repetir os enviados: --comecar-no {i}")
    if etapa == "esperando_envio":
        return (f"O beneficiário {i} pode já ter sido enviado por você: confira no Reinf. Se já foi, recomece com "
                f"--comecar-no {min(i + 1, total)}; se não foi, com --comecar-no {i}")
    return (f"O beneficiário {i} já foi enviado e conferido. Para continuar sem repetir os enviados: "
            f"--comecar-no {min(i + 1, total)}")


class TerminalIO:
    def avisar(self, texto: str) -> None:
        print(texto)

    def esperar(self, texto: str) -> None:
        input(f"{texto} ")


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="Preenche o EFD-Reinf R-4020 a partir da aba Reinf da planilha conferida. "
                                             "Não envia: o clique em 'Concluir e enviar' é do usuário.")
    ap.add_argument("planilha", type=Path, help="a planilha '- conferido.xlsx' gerada pela conferência")
    ap.add_argument("--periodo", help="período de apuração MM/AAAA, o mesmo para todo o preenchimento")
    ap.add_argument("--cnpj-btl", help="CNPJ principal do batalhão (só números ou com pontuação)")
    ap.add_argument("--porta", type=int, default=PORTA_PADRAO)
    ap.add_argument("--comecar-no", type=int, default=1,
                    help="número do beneficiário em que recomeçar (pula os anteriores, que já foram enviados)")
    args = ap.parse_args(argv)
    if not args.planilha.is_file():
        print(f"Planilha não encontrada: {args.planilha}")
        return 2
    periodo = args.periodo or input("Período de apuração (MM/AAAA): ").strip()
    cnpj = re.sub(r"\D", "", args.cnpj_btl or input("CNPJ principal do batalhão: "))
    if len(cnpj) != 14:
        print("O CNPJ do batalhão deve ter 14 números.")
        return 2

    from playwright.sync_api import TimeoutError as PlaywrightTimeout
    from playwright.sync_api import sync_playwright

    try:
        with sync_playwright() as pw:
            executar(pw, args.planilha, periodo, cnpj, args.porta, TerminalIO(), args.comecar_no)
    except ParouNoSiafi as erro:
        print(f"PAROU. Eu nunca clico em Concluir e enviar: confira no Reinf o que você já enviou.\n  Tela: {erro.tela}\n  Passo: {erro.passo}\n  O que aconteceu: {erro.mensagem}")
        return 1
    except ErroPlanilha as erro:
        print(f"PAROU. {erro}")
        return 1
    except PlaywrightTimeout as erro:
        print("PAROU. Eu nunca clico em Concluir e enviar: confira no Reinf o que você já enviou.\n"
              "  Uma tela não respondeu a tempo.\n"
              f"  Detalhe técnico: {str(erro).splitlines()[0]}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
