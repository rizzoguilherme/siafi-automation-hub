package br.tesouraria.siafi.core.navegacao;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitUntilState;
import br.tesouraria.siafi.core.conexao.ConexaoController;
import br.tesouraria.siafi.core.conexao.SelecaoAba;

import java.util.List;

/**
 * "Retornar ao SIAFI" (cartão 4 dos Impostos), depois da confirmação do usuário. Dois casos:
 * <ul>
 *   <li>A aba à qual a sessão está ligada é a do SIAFI ({@link SelecaoAba#ehSiafi}): fecha todas as outras (inclusive
 *       em branco) e traz a do SIAFI para a frente.</li>
 *   <li>Nenhuma aba aberta é do SIAFI (o usuário a fechou para abrir a da Receita): fica uma aba só (a ligada, se
 *       ainda está aberta e não é em branco/interna; senão a primeira aberta), as outras são fechadas e a que fica é
 *       levada ao endereço fixo {@link ConexaoController#URL_LOGIN} (nunca a um endereço vindo da página ou do
 *       usuário). A ferramenta não faz login: se o SIAFI pedir, o usuário entra com o token A3.</li>
 * </ul>
 * Se a aba ligada não é do SIAFI mas outra aba é, não fecha nada (a sessão está ligada à aba errada). Nunca fecha a
 * aba que vai ficar nem a última que resta: antes de cada fechamento confere que a que fica continua aberta, e para se
 * não estiver. Não confere a aba única (o objetivo é justamente chegar nela). Só é chamada pelo {@link Navegador}, que
 * exige {@link Permissions#FECHAR_ABAS_ALHEIAS} e, no segundo caso, {@link Permissions#ABRIR_SIAFI}. As mensagens trazem
 * só a contagem e, num erro, a classe da exceção: nada de endereço ou título de aba.
 */
public final class AbasAlheias {
    public static final String SEM_SIAFI = "Não achei a aba do SIAFI; nada foi fechado.";
    public static final String SEM_ABAS = "Não achei nenhuma aba do Chrome; nada foi fechado.";

    /** {@code ok} falso: algo não deu certo (veja {@code fechadas}). {@code mensagem} é para o usuário. */
    public record Resultado(boolean ok, int fechadas, String mensagem) {}

    private static final List<String> INTERNOS = List.of(
            "about:", "chrome://", "devtools://", "chrome-extension://", "chrome-untrusted://");

    private AbasAlheias() {}

    /** Sem nenhuma aba do SIAFI aberta (mas com alguma aba aberta): o retorno vai abrir o login do SIAFI. */
    public static boolean precisaAbrirSiafi(List<Page> todas) {
        List<Page> abertas = abertas(todas);
        return !abertas.isEmpty() && abertas.stream().noneMatch(p -> SelecaoAba.ehSiafi(p.url()));
    }

    /** {@code todas}: as abas do Chrome da ferramenta; {@code ligada}: a aba à qual a sessão está ligada. */
    public static Resultado fechar(List<Page> todas, Page ligada) {
        List<Page> abertas = abertas(todas);
        if (abertas.isEmpty()) {
            return new Resultado(false, 0, SEM_ABAS);
        }
        boolean ligadaAberta = ligada != null && abertas.stream().anyMatch(p -> p == ligada);
        if (ligadaAberta && SelecaoAba.ehSiafi(ligada.url())) {
            return fecharEAbrir(abertas, ligada, false, "a aba do SIAFI",
                    ". O Chrome está de volta ao SIAFI.");
        }
        if (abertas.stream().anyMatch(p -> SelecaoAba.ehSiafi(p.url()))) {
            return new Resultado(false, 0, SEM_SIAFI);
        }
        Page fica = ligadaAberta && !interna(ligada.url()) ? ligada : abertas.get(0);
        return fecharEAbrir(abertas, fica, true, "a aba que ia abrir o SIAFI",
                ". Abri o SIAFI; se pedir login, entre com o token A3.");
    }

    private static Resultado fecharEAbrir(List<Page> abertas, Page fica, boolean navegar, String nomeDaQueFica,
                                          String sucesso) {
        int fechadas = 0;
        for (Page outra : abertas) {
            if (outra == fica || outra.isClosed()) {
                continue;
            }
            if (fica.isClosed()) { // o usuário fechou a que ia ficar: fechar mais poderia fechar a última aba
                return new Resultado(false, fechadas, "Fechei " + fechadas + " abas, mas " + nomeDaQueFica
                        + " foi fechada no meio; parei. Clique em Retornar ao SIAFI de novo.");
            }
            outra.close();
            fechadas++;
        }
        if (fica.isClosed()) {
            return new Resultado(false, fechadas, "Fechei " + fechadas + " abas, mas " + nomeDaQueFica
                    + " foi fechada no meio; parei. Clique em Retornar ao SIAFI de novo.");
        }
        try {
            if (navegar) {
                // COMMIT: não espera a página carregar (o Chrome pode pedir o certificado ao usuário antes)
                fica.navigate(ConexaoController.URL_LOGIN,
                        new Page.NavigateOptions().setWaitUntil(WaitUntilState.COMMIT));
            }
            fica.bringToFront();
        } catch (RuntimeException e) {
            return new Resultado(false, fechadas, "Fechei " + fechadas + " abas, mas não consegui abrir o SIAFI: "
                    + e.getClass().getSimpleName());
        }
        return new Resultado(true, fechadas, "Abas fechadas: " + fechadas + sucesso);
    }

    private static List<Page> abertas(List<Page> todas) {
        return todas.stream().filter(p -> p != null && !p.isClosed()).toList();
    }

    private static boolean interna(String url) {
        return url == null || INTERNOS.stream().anyMatch(url::startsWith);
    }
}
