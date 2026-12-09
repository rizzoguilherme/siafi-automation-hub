package br.tesouraria.siafi.core.conexao;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class SelecaoAba {
    private static final List<String> INTERNOS = List.of(
            "chrome://", "devtools://", "about:", "chrome-extension://", "chrome-untrusted://");

    private static final String SITE_SIAFI = "siafi.tesouro.gov.br";

    private SelecaoAba() {}

    /**
     * A aba à qual a sessão se liga: a primeira do SIAFI ({@link #ehSiafi}) se houver; senão a primeira de página que
     * não é interna do Chrome (telas salvas nos testes, ou o SIAFI num endereço que ainda não reconhecemos).
     */
    public static Optional<AbaInfo> escolher(List<AbaInfo> abas) {
        List<AbaInfo> candidatas = abas.stream()
                .filter(a -> a.url() != null && INTERNOS.stream().noneMatch(a.url()::startsWith))
                .toList();
        return candidatas.stream().filter(a -> ehSiafi(a.url())).findFirst()
                .or(() -> candidatas.stream().findFirst());
    }

    /** Endereço do SIAFI Web: o site {@code siafi.tesouro.gov.br} (ou um subdomínio dele). */
    public static boolean ehSiafi(String url) {
        if (url == null) {
            return false;
        }
        try {
            String host = URI.create(url).getHost();
            if (host == null) {
                return false;
            }
            host = host.toLowerCase(Locale.ROOT);
            return host.equals(SITE_SIAFI) || host.endsWith("." + SITE_SIAFI);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Abas que têm página de verdade (http ou file). Abas em branco e internas do Chrome não contam. */
    public static List<AbaInfo> comPagina(List<AbaInfo> abas) {
        return abas.stream()
                .filter(a -> a.url() != null && (a.url().startsWith("http") || a.url().startsWith("file:")))
                .toList();
    }
}
