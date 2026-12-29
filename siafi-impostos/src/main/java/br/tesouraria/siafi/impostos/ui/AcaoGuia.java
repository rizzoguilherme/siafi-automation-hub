package br.tesouraria.siafi.impostos.ui;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import br.tesouraria.siafi.core.navegacao.Navegador;
import br.tesouraria.siafi.core.navegacao.ParadaNoSiafiException;
import br.tesouraria.siafi.impostos.Unidade;
import br.tesouraria.siafi.impostos.darf.Guia;
import br.tesouraria.siafi.impostos.darf.GuiaException;
import br.tesouraria.siafi.impostos.darf.DarfService;

/**
 * Ação do cartão 4 (Guia → NP): lê o PDF informado no cartão 3 e monta a NP de recolhimento no incdh até o Pré-Doc.
 * Para antes de Verificar Consistência e Registrar: o cartão fica "Aguardando você" com o resumo para conferência.
 */
public final class AcaoGuia implements AcaoFase {
    /** O fluxo em si (o real é {@link DarfService#executar}); separado para os testes. */
    @FunctionalInterface
    public interface Fluxo {
        void executar(Navegador navegador, Path pdf, LocalDate hoje, int anoOrigem, String cnpjDaUnidade,
                      DarfService.Dialogo dialogo);
    }

    private final Fluxo fluxo;
    private final DarfService.Dialogo dialogo;
    private final java.util.function.Supplier<LocalDate> relogio;
    private final Function<String, Optional<Unidade>> unidadeDoCnpj;
    private final GarantiaDeUg garantiaDeUg;

    /** Sem a troca de UG (as unidades dos testes antigos não têm UG). */
    public AcaoGuia(Fluxo fluxo, DarfService.Dialogo dialogo, java.util.function.Supplier<LocalDate> relogio,
                    Function<String, Optional<Unidade>> unidadeDoCnpj) {
        this(fluxo, dialogo, relogio, unidadeDoCnpj, GarantiaDeUg.NUNCA);
    }

    /**
     * {@code unidadeDoCnpj}: qual unidade tem esse CNPJ (14 números), para dizer onde a guia deveria estar.
     * {@code garantiaDeUg}: a troca de UG do SIAFI (Fase C), chamada pelo fluxo depois de conferir o PDF.
     */
    public AcaoGuia(Fluxo fluxo, DarfService.Dialogo dialogo, java.util.function.Supplier<LocalDate> relogio,
                    Function<String, Optional<Unidade>> unidadeDoCnpj, GarantiaDeUg garantiaDeUg) {
        this.garantiaDeUg = Objects.requireNonNull(garantiaDeUg);
        this.unidadeDoCnpj = Objects.requireNonNull(unidadeDoCnpj);
        this.fluxo = Objects.requireNonNull(fluxo);
        this.dialogo = Objects.requireNonNull(dialogo);
        this.relogio = Objects.requireNonNull(relogio);
    }

    public static AcaoGuia real(DialogoImpostos dialogos, Function<String, Optional<Unidade>> unidadeDoCnpj) {
        return new AcaoGuia((nav, pdf, hoje, ano, cnpj, dialogo) -> DarfService.executar(DarfService.real(nav), pdf, hoje,
                ano, cnpj, dialogo), dialogos, LocalDate::now, unidadeDoCnpj, GarantiaDeUg.real());
    }

    @Override
    public void executar(EstadoImpostos estado, Entrada entrada, Navegador navegador) {
        Path pdf = estado.guiaPdf().orElseThrow(() -> new ParadaNoSiafiException(
                "Cartão 4: conclua o cartão 3 (DCTFWeb) e informe o PDF da guia. Nada foi aberto no SIAFI.", null));
        String cnpj = estado.dados().cnpj();
        if (cnpj.isBlank()) {
            throw new ParadaNoSiafiException("Guia: defina o CNPJ da unidade no topo da tela e clique em Aplicar. "
                    + "Nada foi aberto no SIAFI.", null);
        }
        LocalDate hoje = relogio.get();
        try {
            fluxo.executar(navegador, pdf, hoje, hoje.getYear(), cnpj, mostrando(estado, navegador));
        } catch (GuiaException.DeOutroCnpj e) {
            Optional<Unidade> outra = unidadeDoCnpj.apply(e.cnpjDaGuia());
            throw new ParadaNoSiafiException("Guia: esta guia não é do CNPJ da unidade " + estado.unidade().rotulo()
                    + (outra.isPresent() ? "; parece ser da unidade " + outra.get().rotulo() : "")
                    + ". Nada foi aberto no SIAFI.", null);
        } catch (GuiaException e) {
            // O motivo vai no passo (aparece no passo e em Detalhes técnicos); não foi o SIAFI que respondeu.
            // As mensagens de GuiaException não trazem CNPJ (DeOutroCnpj tem tratamento próprio, acima).
            throw new ParadaNoSiafiException("Guia: a guia não passou na conferência: " + e.getMessage()
                    + ". Nada foi alterado no SIAFI.", null);
        }
        estado.passo(Fase.GUIA_NP, "registrar", EstadoPasso.ESPERANDO_VOCE,
                "confira o rascunho no SIAFI e registre você mesmo");
        estado.aguardarUsuario(Fase.GUIA_NP, "conferir o rascunho na tela do SIAFI e fazer você mesmo Verificar "
                + "Consistência e Registrar.");
    }

    /** Cada aviso do fluxo também vai para o resumo do cartão, que o usuário lê enquanto o SIAFI trabalha. */
    private DarfService.Dialogo mostrando(EstadoImpostos estado, Navegador navegador) {
        StringBuilder historico = new StringBuilder();
        return new DarfService.Dialogo() {
            public void avisar(String texto) {
                historico.append(historico.length() == 0 ? "" : "\n").append(texto);
                estado.resumo(Fase.GUIA_NP, historico.toString());
                dialogo.avisar(texto);
            }

            public void esperarUsuario(String texto) { dialogo.esperarUsuario(texto); }

            public void passo(String id, String detalhe) { estado.avancarPara(Fase.GUIA_NP, id, detalhe); }

            /** O PDF já passou (CNPJ incluído): agora, e só agora, a UG do SIAFI da unidade. */
            public void antesDeTocarNoSiafi() {
                UgDaUnidade.garantir(estado, Fase.GUIA_NP, navegador, garantiaDeUg, dialogo); // o do usuário, não o "origem"
            }

            /** A mesma guia duas vezes viraria dois pagamentos: só segue com um Sim. */
            public void antesDeUsarGuia(Guia guia) {
                var antes = estado.pagamentoDaGuia(guia.docN());
                if (antes.isEmpty()) return;
                String pergunta = "Esta guia já foi preenchida no SIAFI por esta ferramenta (" + antes.getAsInt()
                        + "º pagamento do mês). Se a NP dela foi registrada, preencher de novo paga a mesma DARF duas "
                        + "vezes. Preencher mesmo assim?";
                estado.passo(Fase.GUIA_NP, "guia", EstadoPasso.ESPERANDO_VOCE, pergunta);
                if (!dialogo.confirmar(pergunta)) {
                    throw new ParadaNoSiafiException("Guia: esta DARF já foi preenchida no " + antes.getAsInt()
                            + "º pagamento do mês. Informe o PDF da nova guia. Nada foi aberto no SIAFI.", null);
                }
                estado.passo(Fase.GUIA_NP, "guia", EstadoPasso.OK, "");
            }

            public void guiaPreenchida(Guia guia) { estado.guiaPreenchida(guia.docN()); }

            public boolean confirmar(String pergunta) {
                estado.passo(Fase.GUIA_NP, "origem", EstadoPasso.ESPERANDO_VOCE, pergunta);
                boolean sim = dialogo.confirmar(pergunta);
                if (sim) estado.passo(Fase.GUIA_NP, "origem", EstadoPasso.OK, "");
                return sim;
            }
        };
    }
}
