package br.tesouraria.siafi.app.dados;

import br.tesouraria.siafi.app.dados.DadosTransferService.Comparacao;
import br.tesouraria.siafi.app.dados.DadosTransferService.ResumoDados;
import br.tesouraria.siafi.dh.NotaFiscal;
import br.tesouraria.siafi.dh.PedidoDh;
import br.tesouraria.siafi.dh.dados.CredorRepository;
import br.tesouraria.siafi.dh.dados.DhLancadaRepository;
import br.tesouraria.siafi.dh.dados.NeRepository;
import br.tesouraria.siafi.dh.catalogo.ClassificacaoNp;
import br.tesouraria.siafi.dh.catalogo.NpCatalogoRepository;
import br.tesouraria.siafi.dh.catalogo.NpCatalogada;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Os dados locais da janela. O banco é aberto e usado numa thread própria (nunca na da interface nem na do SIAFI),
 * então um disco lento não trava nada. Se o banco não abre, vira "sem banco": não lembra nem guarda nada, avisa uma
 * vez e a ferramenta segue como sempre.
 */
public final class Armazenamento implements CredorRepository, NeRepository, DhLancadaRepository, NpCatalogoRepository,
        AutoCloseable {
    private final ExecutorService thread = Executors.newSingleThreadExecutor(tarefa -> {
        Thread t = new Thread(tarefa, "armazenamento-local");
        t.setDaemon(true);
        return t;
    });
    /** Só é lido e escrito dentro da thread de armazenamento. */
    private CredorRepository credores = CredorRepository.semBanco();
    private NeRepository nes = NeRepository.semBanco();
    private DhLancadaRepository dhs = DhLancadaRepository.semBanco();
    private NpCatalogoRepository nps = NpCatalogoRepository.semBanco();
    private SqliteDatabase banco;
    private Path arquivo;

    /** {@code aviso} é chamado (na thread de armazenamento) se o banco não pôde ser aberto. */
    public static Armazenamento abrir(Path arquivo, Consumer<String> aviso) {
        Armazenamento a = new Armazenamento();
        a.arquivo = arquivo;
        a.thread.execute(() -> {
            try {
                a.ligar();
            } catch (BancoIndisponivelException e) {
                aviso.accept(e.getMessage());
            }
        });
        return a;
    }

    /** Abre o banco e liga as portas a ele. Só na thread de armazenamento. */
    private void ligar() {
        banco = SqliteDatabase.abrir(arquivo);
        credores = new SqliteCredorRepository(banco);
        nes = new SqliteNeRepository(banco);
        dhs = new SqliteDhLancadaRepository(banco);
        nps = new SqliteNpCatalogoRepository(banco);
    }

    /** Desliga as portas e fecha o banco (volta a "sem banco"). Só na thread de armazenamento. */
    private void desligar() {
        credores = CredorRepository.semBanco();
        nes = NeRepository.semBanco();
        dhs = DhLancadaRepository.semBanco();
        nps = NpCatalogoRepository.semBanco();
        if (banco != null) {
            banco.close();
            banco = null;
        }
    }

    /**
     * Copia o banco para {@code destino} (substitui o que houver lá). Só na thread de armazenamento; não altera nada
     * nos dados locais.
     */
    public void exportar(Path destino) {
        if (banco == null) {
            throw new BancoIndisponivelException("Não há dados locais abertos para exportar.", null);
        }
        try {
            DadosTransferService.exportar(banco, destino);
        } catch (SQLException | IOException | RuntimeException e) {
            throw new BancoIndisponivelException("Não consegui exportar os dados (" + e.getClass().getSimpleName() + ").", e);
        }
    }

    /** O que o arquivo tem, contra o que o banco de hoje tem, para o usuário confirmar. Só lê; nada muda. */
    public Comparacao compararImportacao(Path origem) {
        Path copia = copiaTemporaria();
        try {
            ResumoDados novo = DadosTransferService.examinar(origem, copia);
            ResumoDados atual = banco == null ? new ResumoDados(0, 0, 0) : DadosTransferService.resumir(banco);
            return new Comparacao(atual, novo);
        } catch (SQLException e) {
            throw new BancoIndisponivelException("Não consegui ler os dados locais (" + e.getClass().getSimpleName() + ").", e);
        } finally {
            DadosTransferService.apagar(copia);
        }
    }

    /**
     * Substitui o banco atual pelo do arquivo, depois de guardar uma cópia de segurança ao lado do banco
     * ({@code dados.db.bak-AAAAMMDD-HHMMSS}). Se algo falhar depois da troca, o banco antigo volta. Devolve o caminho
     * da cópia de segurança (nulo se não havia banco). Só na thread de armazenamento.
     */
    public Path importar(Path origem) {
        Path copia = copiaTemporaria();
        DadosTransferService.examinar(origem, copia);
        Path backup = null;
        try {
            desligar();
            if (Files.exists(arquivo)) {
                backup = arquivo.resolveSibling(arquivo.getFileName() + ".bak-"
                        + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
                Files.copy(arquivo, backup, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(copia, arquivo, StandardCopyOption.REPLACE_EXISTING);
            ligar();
            return backup;
        } catch (IOException | RuntimeException e) {
            desligar();
            try {
                if (backup != null) {
                    Files.copy(backup, arquivo, StandardCopyOption.REPLACE_EXISTING);
                }
                ligar();
            } catch (IOException | RuntimeException ignorado) {
                // fica "sem banco"; o backup continua ao lado do arquivo
            }
            throw new BancoIndisponivelException("Não consegui importar; os dados de antes foram mantidos"
                    + (backup == null ? "." : " (cópia de segurança: " + backup.getFileName() + ")."), e);
        } finally {
            DadosTransferService.apagar(copia);
        }
    }

    private Path copiaTemporaria() {
        return arquivo.toAbsolutePath().resolveSibling("importar-" + System.nanoTime() + ".tmp");
    }

    /** O executor em que todo acesso aos dados deve rodar (o banco abre antes de qualquer tarefa que chegue depois). */
    public java.util.concurrent.Executor executor() {
        return thread;
    }

    @Override
    public Optional<String> apelido(String cnpj) {
        return credores.apelido(cnpj);
    }

    @Override
    public void salvarApelido(String cnpj, String apelido) {
        credores.salvarApelido(cnpj, apelido);
    }

    @Override
    public void salvarNome(String cnpj, String nome) {
        credores.salvarNome(cnpj, nome);
    }

    @Override
    public Optional<String> nome(String cnpj) {
        return credores.nome(cnpj);
    }

    @Override
    public Optional<NeLembrada> ne(String ug, String numeroFormatado) {
        return nes.ne(ug, numeroFormatado);
    }

    @Override
    public void salvar(NeLembrada ne) {
        nes.salvar(ne);
    }

    @Override
    public long registrarPreenchida(PedidoDh pedido, String favorecidoDaNe, String ug) {
        return dhs.registrarPreenchida(pedido, favorecidoDaNe, ug);
    }

    @Override
    public List<NfJaLancada> nfsJaLancadas(String cnpj, List<NotaFiscal> nfs) {
        return dhs.nfsJaLancadas(cnpj, nfs);
    }

    @Override
    public List<DhLancada> listar() {
        return dhs.listar();
    }

    @Override
    public void informarNp(long dhId, String np) {
        dhs.informarNp(dhId, np);
    }

    @Override
    public void marcarNaoRegistrada(long dhId) {
        dhs.marcarNaoRegistrada(dhId);
    }

    @Override
    public void apagar(long dhId) {
        dhs.apagar(dhId);
    }

    @Override
    public long registrarPreenchida(br.tesouraria.siafi.dh.PedidoDh pedido, String favorecidoDaNe, String ug,
                                    br.tesouraria.siafi.dh.regras.TipoDespesa tipo) {
        return dhs.registrarPreenchida(pedido, favorecidoDaNe, ug, tipo);
    }

    /** As lançadas e registradas pelo usuário, mais as NPs que a varredura do CONDH guardou no catálogo. */
    @Override
    public java.util.List<br.tesouraria.siafi.dh.dados.OrigemSugerida> origensSugeridas(String ug, String ne, String cnpj,
            Optional<ClassificacaoNp> exigida, int maximo) {
        return br.tesouraria.siafi.dh.dados.SugestoesDeOrigem.montar(dhs.listar(), nps.todas(), ug, ne, cnpj, exigida, maximo);
    }

    @Override
    public Optional<String> alertaDeClassificacao(String ug, String ne, String cnpj, boolean marcadaNaoOptante) {
        return br.tesouraria.siafi.dh.dados.TravaDeClassificacao.avaliar(marcadaNaoOptante, dhs.listar(), nps.todas(), ug, ne,
                cnpj);
    }

    @Override
    public Optional<String> origemSugerida(String ug, String ne, String cnpj) {
        return dhs.origemSugerida(ug, ne, cnpj);
    }

    @Override
    public Optional<String> origemSugerida(String ug, String ne, String cnpj,
                                           Optional<ClassificacaoNp> exigida) {
        return dhs.origemSugerida(ug, ne, cnpj, exigida);
    }

    @Override
    public Optional<NpCatalogada> np(String ug, String np) {
        return nps.np(ug, np);
    }

    @Override
    public void salvar(NpCatalogada np) {
        nps.salvar(np);
    }

    @Override
    public List<NpCatalogada> optantesDeUmItem(String ug) {
        return nps.optantesDeUmItem(ug);
    }

    @Override
    public int quantas(String ug) {
        return nps.quantas(ug);
    }

    @Override
    public List<NpCatalogada> todas() {
        return nps.todas();
    }

    /**
     * O catálogo de NPs para quem roda em outra thread (a do SIAFI): cada chamada vai para a thread de armazenamento e
     * espera a resposta. Se o banco falhar, a chamada falha com {@link BancoIndisponivelException} e quem chama segue
     * sem catálogo.
     */
    public NpCatalogoRepository catalogoEmOutraThread() {
        Armazenamento dados = this;
        return new NpCatalogoRepository() {
            @Override public Optional<NpCatalogada> np(String ug, String np) {
                return esperar(() -> dados.np(ug, np));
            }

            @Override public void salvar(NpCatalogada np) {
                esperar(() -> {
                    dados.salvar(np);
                    return null;
                });
            }

            @Override public List<NpCatalogada> optantesDeUmItem(String ug) {
                return esperar(() -> dados.optantesDeUmItem(ug));
            }

            @Override public int quantas(String ug) {
                return esperar(() -> dados.quantas(ug));
            }

            @Override public List<NpCatalogada> todas() {
                return esperar(dados::todas);
            }
        };
    }

    private <T> T esperar(java.util.function.Supplier<T> tarefa) {
        try {
            return java.util.concurrent.CompletableFuture.supplyAsync(tarefa, thread).join();
        } catch (java.util.concurrent.CompletionException | java.util.concurrent.RejectedExecutionException e) {
            throw new BancoIndisponivelException("Não consegui usar os dados locais.", e);
        }
    }

    @Override
    public void close() {
        thread.execute(() -> {
            if (banco != null) {
                banco.close();
            }
        });
        thread.shutdown();
    }
}
