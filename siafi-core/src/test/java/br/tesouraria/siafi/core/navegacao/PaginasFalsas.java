package br.tesouraria.siafi.core.navegacao;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/**
 * Abas falsas de um Chrome (Page e BrowserContext do Playwright feitos com Proxy), sem navegador de verdade. Só
 * respondem ao que fechar as abas alheias usa (url, isClosed, close, bringToFront, navigate, context, pages); qualquer outra
 * chamada falha, para o teste pegar um uso inesperado da página.
 */
public final class PaginasFalsas {
    /** Uma aba: endereço, se foi fechada e quantas vezes veio para a frente. */
    public static final class Aba {
        public final String url;
        public boolean fechada;
        public int trazidaParaFrente;
        public Page pagina;
        /** Endereços para onde a aba foi levada (navigate), na ordem. */
        public final List<String> navegadaPara = new ArrayList<>();
        /** Roda ao fechar esta aba (para simular o usuário fechando outra aba no meio). */
        public Runnable aoFechar = () -> { };
        /** Se não nulo, bringToFront e navigate lançam esta exceção. */
        public RuntimeException falhaAoAbrir;

        Aba(String url) {
            this.url = url;
        }
    }

    private final List<Aba> abas = new ArrayList<>();
    private final BrowserContext contexto;

    public PaginasFalsas() {
        contexto = (BrowserContext) Proxy.newProxyInstance(PaginasFalsas.class.getClassLoader(),
                new Class<?>[] {BrowserContext.class}, (proxy, metodo, args) -> switch (metodo.getName()) {
                    case "pages" -> abas.stream().filter(a -> !a.fechada).map(a -> a.pagina).toList();
                    case "toString" -> "contexto falso";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException("contexto falso: " + metodo.getName());
                });
    }

    /** Abre uma aba falsa com este endereço (na ordem em que o Chrome as lista). */
    public Aba abrir(String url) {
        Aba aba = new Aba(url);
        aba.pagina = (Page) Proxy.newProxyInstance(PaginasFalsas.class.getClassLoader(),
                new Class<?>[] {Page.class}, (proxy, metodo, args) -> switch (metodo.getName()) {
                    case "url" -> aba.url;
                    case "isClosed" -> aba.fechada;
                    case "close" -> {
                        aba.fechada = true;
                        aba.aoFechar.run();
                        yield null;
                    }
                    case "bringToFront" -> {
                        if (aba.falhaAoAbrir != null) throw aba.falhaAoAbrir;
                        aba.trazidaParaFrente++;
                        yield null;
                    }
                    case "navigate" -> {
                        if (aba.falhaAoAbrir != null) throw aba.falhaAoAbrir;
                        aba.navegadaPara.add((String) args[0]);
                        yield null;
                    }
                    case "context" -> contexto;
                    case "setDefaultTimeout" -> null; // o construtor do Navegador chama
                    case "toString" -> "aba falsa";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException("aba falsa: " + metodo.getName());
                });
        abas.add(aba);
        return aba;
    }

    public List<Page> paginas() {
        return contexto.pages();
    }

    public long abertas() {
        return abas.stream().filter(a -> !a.fechada).count();
    }
}
