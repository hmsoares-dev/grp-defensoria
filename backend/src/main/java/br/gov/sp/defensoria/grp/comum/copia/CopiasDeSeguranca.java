package br.gov.sp.defensoria.grp.comum.copia;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Cópia de segurança do banco: faz, confere, guarda na segunda pasta, apaga as que passaram do prazo e diz o que há de
 * errado. O horário, as pastas e os prazos são regras do sistema.
 */
@Service
public class CopiasDeSeguranca {

    private static final Logger LOG = LoggerFactory.getLogger(CopiasDeSeguranca.class);
    private static final DateTimeFormatter NOME = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");
    private static final String PARCIAL = ".parcial";
    /** Nunca apaga as mais recentes, mesmo que o GRP fique meses desligado. */
    private static final int SEMPRE_GUARDADAS = 3;
    /** Depois de uma falha, espera antes de tentar de novo sozinho. */
    private static final Duration NOVA_TENTATIVA = Duration.ofHours(1);
    /** Ao ligar o GRP depois de dias parado, dá tempo de a cópia atrasada ser feita antes de avisar. */
    private static final Duration FOLGA_AO_LIGAR = Duration.ofMinutes(15);

    private final RegistroCopias registro;
    private final FerramentaPostgres postgres;
    private final RegrasDoSistema regras;
    private final boolean ativa;
    private final Path pastaPadrao;
    private final Instant ligadoEm = Instant.now();
    private final ReentrantLock emAndamento = new ReentrantLock();

    CopiasDeSeguranca(RegistroCopias registro, FerramentaPostgres postgres, RegrasDoSistema regras,
            @Value("${grp.copia.ativa:false}") boolean ativa, @Value("${grp.copia.pasta:copias-seguranca}") String pastaPadrao) {
        this.registro = registro;
        this.postgres = postgres;
        this.regras = regras;
        this.ativa = ativa;
        // como texto: o Spring trata Path como recurso e recusa "../"
        this.pastaPadrao = Path.of(pastaPadrao).toAbsolutePath().normalize();
    }

    /** Se este GRP cuida da própria cópia. Num servidor, ela pode ser do serviço de banco de dados. */
    public boolean ativa() {
        return ativa;
    }

    public Path pasta() {
        String p = regra(RegraSistema.COPIA_PASTA);
        return p.equals(RegraSistema.COPIA_PASTA.padrao()) ? pastaPadrao : Path.of(p);
    }

    public Optional<Path> segundaPasta() {
        return Optional.of(regra(RegraSistema.COPIA_SEGUNDA_PASTA))
                .filter(p -> !p.equals(RegraSistema.COPIA_SEGUNDA_PASTA.padrao())).map(Path::of);
    }

    public boolean automatica() {
        return RegraSistema.PERMITE.equals(regra(RegraSistema.COPIA_AUTOMATICA));
    }

    public int horario() {
        return inteiro(RegraSistema.COPIA_HORARIO);
    }

    public List<CopiaSeguranca> ultimas() {
        return registro.ultimas(100);
    }

    /** A cópia pedida na tela. Uma falha também volta como resultado e fica registrada. */
    public CopiaSeguranca fazerAgora(String login) {
        if (!ativa) {
            throw new RegraNegocioException("A cópia de segurança pelo GRP está desligada neste servidor.");
        }
        if (!emAndamento.tryLock()) {
            throw new RegraNegocioException("Já há uma cópia sendo feita. Aguarde um instante.");
        }
        try {
            return fazer(false, login);
        } finally {
            emAndamento.unlock();
        }
    }

    /** Chamado de tempos em tempos: faz a cópia do dia quando chega a hora, ou logo depois de ligar, se a hora já passou. */
    void fazerSeEstiverNaHora() {
        if (!ativa || !automatica() || !emAndamento.tryLock()) {
            return;
        }
        try {
            Instant hora = ultimoHorario(LocalDateTime.now(), horario()).atZone(ZoneId.systemDefault()).toInstant();
            if (registro.ultimaBoa().filter(c -> !c.iniciadaEm().isBefore(hora)).isPresent()) {
                return;
            }
            Instant limite = Instant.now().minus(NOVA_TENTATIVA);
            if (registro.ultimas(1).stream().anyMatch(c -> !c.boa() && c.terminadaEm().isAfter(limite))) {
                return;
            }
            fazer(true, "sistema");
        } finally {
            emAndamento.unlock();
        }
    }

    /** O horário de cópia mais recente que já passou: hoje ou ontem. */
    static LocalDateTime ultimoHorario(LocalDateTime agora, int hora) {
        LocalDateTime hoje = agora.toLocalDate().atTime(hora, 0);
        return hoje.isAfter(agora) ? hoje.minusDays(1) : hoje;
    }

    private CopiaSeguranca fazer(boolean automatica, String login) {
        Instant inicio = Instant.now();
        CopiaSeguranca copia;
        try {
            Path pasta = pasta();
            Files.createDirectories(pasta);
            limparParciais(pasta);
            Path arquivo = pasta.resolve("grp-" + LocalDateTime.now().format(NOME) + ".dump");
            Path parcial = pasta.resolve(arquivo.getFileName() + PARCIAL);
            try {
                postgres.copiar(parcial);
                postgres.conferir(parcial);
                mover(parcial, arquivo);
            } finally {
                Files.deleteIfExists(parcial);
            }
            String resumo = sha256(arquivo);
            String segundo = null;
            String erroSegunda = null;
            Optional<Path> outra = segundaPasta();
            if (outra.isPresent()) {
                try {
                    segundo = copiarParaSegunda(arquivo, outra.get(), resumo).toString();
                } catch (IOException | RuntimeException e) {
                    LOG.error("Cópia de segurança não foi para a segunda pasta", e);
                    erroSegunda = explicar(e);
                }
            }
            copia = new CopiaSeguranca(null, inicio, Instant.now(), automatica, login, arquivo.toString(), Files.size(arquivo),
                    resumo, null, segundo, erroSegunda, null);
        } catch (IOException | RuntimeException e) {
            LOG.error("Cópia de segurança falhou", e);
            copia = falha(inicio, automatica, login, explicar(e));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            copia = falha(inicio, automatica, login, "o GRP foi desligado durante a cópia");
        }
        registro.gravar(copia);
        if (copia.boa()) {
            LOG.info("Cópia de segurança feita e conferida: {} ({} bytes)", copia.arquivo(), copia.tamanho());
            apagarAntigas();
        }
        return copia;
    }

    private static CopiaSeguranca falha(Instant inicio, boolean automatica, String login, String erro) {
        return new CopiaSeguranca(null, inicio, Instant.now(), automatica, login, null, null, null, erro, null, null, null);
    }

    private static Path copiarParaSegunda(Path arquivo, Path pasta, String resumo) throws IOException {
        Files.createDirectories(pasta);
        if (Files.isSameFile(pasta, arquivo.getParent())) {
            throw new IOException("a segunda pasta é a mesma da primeira");
        }
        limparParciais(pasta);
        Path destino = pasta.resolve(arquivo.getFileName().toString());
        Path parcial = pasta.resolve(arquivo.getFileName() + PARCIAL);
        try {
            Files.copy(arquivo, parcial, StandardCopyOption.REPLACE_EXISTING);
            if (!sha256(parcial).equals(resumo)) {
                throw new IOException("o arquivo gravado na segunda pasta ficou diferente do original");
            }
            mover(parcial, destino);
        } finally {
            Files.deleteIfExists(parcial);
        }
        return destino;
    }

    /** Só apaga arquivos que o próprio GRP registrou; as cópias feitas à mão na mesma pasta ficam. */
    private void apagarAntigas() {
        try {
            for (CopiaSeguranca c : vencidas(registro.guardadas(), LocalDate.now(), inteiro(RegraSistema.COPIA_GUARDA_DIAS),
                    inteiro(RegraSistema.COPIA_GUARDA_MESES))) {
                Files.deleteIfExists(Path.of(c.arquivo()));
                if (c.segundoArquivo() != null) {
                    Files.deleteIfExists(Path.of(c.segundoArquivo()));
                }
                registro.marcarApagada(c.id());
            }
        } catch (IOException | RuntimeException e) {
            // a cópia de hoje está boa; tenta apagar de novo na próxima
            LOG.warn("Não foi possível apagar cópias antigas", e);
        }
    }

    /** As que saem: passaram dos dias de guarda e não são a última de um mês ainda guardado. */
    static List<CopiaSeguranca> vencidas(List<CopiaSeguranca> daMaisNova, LocalDate hoje, int dias, int meses) {
        List<CopiaSeguranca> saem = new ArrayList<>();
        Set<YearMonth> mesesVistos = new HashSet<>();
        for (int i = 0; i < daMaisNova.size(); i++) {
            LocalDate dia = daMaisNova.get(i).iniciadaEm().atZone(ZoneId.systemDefault()).toLocalDate();
            YearMonth mes = YearMonth.from(dia);
            boolean ultimaDoMes = mesesVistos.add(mes);
            boolean mesGuardado = ultimaDoMes && !mes.isBefore(YearMonth.from(hoje).minusMonths(meses));
            if (i >= SEMPRE_GUARDADAS && dia.isBefore(hoje.minusDays(dias)) && !mesGuardado) {
                saem.add(daMaisNova.get(i));
            }
        }
        return saem;
    }

    /** O que o Administrador precisa saber; vazio quando está tudo certo. */
    public List<String> avisos() {
        if (!ativa) {
            return List.of();
        }
        List<String> avisos = new ArrayList<>();
        CopiaSeguranca ultima = registro.ultimas(1).stream().findFirst().orElse(null);
        CopiaSeguranca boa = registro.ultimaBoa().orElse(null);
        if (ultima != null && !ultima.boa()) {
            avisos.add("A cópia de segurança de " + quando(ultima) + " falhou. "
                    + (boa == null ? "Ainda não há nenhuma cópia boa." : "A última boa é de " + quando(boa) + "."));
        } else if (Duration.between(ligadoEm, Instant.now()).compareTo(FOLGA_AO_LIGAR) > 0
                && (boa == null || boa.iniciadaEm().isBefore(Instant.now().minus(Duration.ofDays(inteiro(RegraSistema.COPIA_AVISO_DIAS)))))) {
            avisos.add((boa == null ? "O GRP ainda não tem cópia de segurança." : "A última cópia de segurança é de " + quando(boa) + ".")
                    + (automatica() ? "" : " A cópia automática está desligada."));
        }
        if (boa != null && boa.erroSegunda() != null) {
            avisos.add("A cópia de segurança de " + quando(boa) + " não foi para a segunda pasta.");
        }
        if (boa != null && !intacta(boa)) {
            avisos.add("O arquivo da última cópia de segurança, de " + quando(boa) + ", sumiu da pasta ou foi alterado.");
        }
        return avisos;
    }

    /** Se o arquivo continua na pasta com o mesmo tamanho. */
    public boolean intacta(CopiaSeguranca c) {
        try {
            return c.arquivo() != null && c.apagadaEm() == null && Files.size(Path.of(c.arquivo())) == c.tamanho();
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private String regra(RegraSistema r) {
        return regras.valor(r, LocalDate.now());
    }

    private int inteiro(RegraSistema r) {
        return regras.inteiro(r, LocalDate.now());
    }

    private static String quando(CopiaSeguranca c) {
        return c.iniciadaEm().atZone(ZoneId.systemDefault()).format(DATA_HORA);
    }

    private static String explicar(Exception e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        if (e instanceof java.nio.file.FileSystemException) {
            m = "não foi possível gravar na pasta: " + m;
        }
        return m.length() > 1000 ? m.substring(0, 1000) : m;
    }

    private static void mover(Path de, Path para) throws IOException {
        try {
            Files.move(de, para, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(de, para);
        }
    }

    /** Restos de uma cópia interrompida (GRP desligado no meio). */
    private static void limparParciais(Path pasta) throws IOException {
        try (DirectoryStream<Path> restos = Files.newDirectoryStream(pasta, "grp-*.dump" + PARCIAL)) {
            for (Path p : restos) {
                Files.deleteIfExists(p);
            }
        }
    }

    private static String sha256(Path arquivo) throws IOException {
        try (InputStream in = Files.newInputStream(arquivo)) {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            byte[] bloco = new byte[1 << 16];
            for (int n = in.read(bloco); n >= 0; n = in.read(bloco)) {
                d.update(bloco, 0, n);
            }
            return HexFormat.of().formatHex(d.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
