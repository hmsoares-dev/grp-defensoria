package br.gov.sp.defensoria.grp.comum.copia;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Escolha, na tela, de onde a cópia é gravada: mostra as pastas do computador em que o GRP roda (só os nomes) e testa a
 * pasta antes de gravar a regra. Só onde o GRP cuida da própria cópia.
 */
@Service
class PastasDasCopias {

    private static final String MOTIVO = "Escolhida na tela Cópia de segurança.";

    enum Qual {
        PRINCIPAL(RegraSistema.COPIA_PASTA), SEGUNDA(RegraSistema.COPIA_SEGUNDA_PASTA);

        private final RegraSistema regra;

        Qual(RegraSistema regra) {
            this.regra = regra;
        }
    }

    record Pasta(String nome, String caminho) {
    }

    /**
     * @param caminho a pasta aberta; null na lista de lugares por onde começar
     * @param acima a pasta que contém esta; null na raiz de um disco
     */
    record Conteudo(String caminho, String acima, List<Pasta> pastas) {
    }

    private final CopiasDeSeguranca copias;
    private final RegrasDoSistema regras;

    PastasDasCopias(CopiasDeSeguranca copias, RegrasDoSistema regras) {
        this.copias = copias;
        this.regras = regras;
    }

    Conteudo abrir(String caminho) {
        exigirAtiva();
        if (caminho == null || caminho.isBlank()) {
            return new Conteudo(null, null, lugares());
        }
        Path pasta = completa(caminho);
        Path acima = pasta.getParent();
        return new Conteudo(pasta.toString(), acima == null ? null : acima.toString(), dentroDe(pasta));
    }

    void escolher(Qual qual, String informada) {
        exigirAtiva();
        LocalDate hoje = LocalDate.now();
        String valor = qual.regra.texto().padrao();
        if (informada != null && !informada.isBlank()) {
            Path pasta = completa(informada);
            Path outra = qual == Qual.PRINCIPAL ? copias.segundaPasta().orElse(null) : copias.pasta();
            testar(pasta);
            if (outra != null && mesma(pasta, outra)) {
                throw new RegraNegocioException("As duas cópias não podem ficar na mesma pasta.");
            }
            valor = pasta.toString();
        }
        if (!valor.equals(regras.valor(qual.regra, hoje))) {
            regras.mudar(qual.regra, valor, hoje, MOTIVO);
        }
    }

    private void exigirAtiva() {
        if (!copias.ativa()) {
            throw new RegraNegocioException("A cópia de segurança pelo GRP está desligada neste servidor.");
        }
    }

    private static Path completa(String caminho) {
        try {
            Path p = Path.of(caminho.trim());
            if (p.isAbsolute()) {
                return p.normalize();
            }
        } catch (InvalidPathException e) {
            // cai na mensagem abaixo
        }
        throw new RegraNegocioException("Informe o caminho completo da pasta, como E:\\copias-grp.");
    }

    /** Cria a pasta, se preciso, e grava um arquivo de teste: melhor saber agora do que na hora da cópia. */
    private static void testar(Path pasta) {
        try {
            Files.createDirectories(pasta);
            Files.delete(Files.createTempFile(pasta, "grp-teste", ".tmp"));
        } catch (IOException | RuntimeException e) {
            throw new RegraNegocioException("O GRP não consegue gravar em " + pasta
                    + ". Veja se o disco ou pendrive está ligado, ou escolha outra pasta.");
        }
    }

    private static boolean mesma(Path a, Path b) {
        try {
            return a.equals(b) || Files.exists(b) && Files.isSameFile(a, b);
        } catch (IOException e) {
            return false;
        }
    }

    /** Pastas do usuário que costumam servir (OneDrive, Documentos) e os discos ligados. */
    private static List<Pasta> lugares() {
        List<Pasta> lugares = new ArrayList<>();
        Path casa = Path.of(System.getProperty("user.home"));
        for (Pasta p : Files.isDirectory(casa) ? dentroDe(casa) : List.<Pasta>of()) {
            if (p.nome().startsWith("OneDrive")) {
                lugares.add(p);
            } else if (p.nome().equals("Documents")) {
                lugares.add(new Pasta("Documentos", p.caminho()));
            }
        }
        for (Path raiz : FileSystems.getDefault().getRootDirectories()) {
            if (Files.isDirectory(raiz)) {
                String nome = raiz.toString();
                lugares.add(new Pasta(nome.length() == 3 ? "Disco " + nome.substring(0, 2) : nome, nome));
            }
        }
        return lugares;
    }

    private static List<Pasta> dentroDe(Path pasta) {
        List<Pasta> pastas = new ArrayList<>();
        try (DirectoryStream<Path> itens = Files.newDirectoryStream(pasta, PastasDasCopias::mostrar)) {
            itens.forEach(p -> pastas.add(new Pasta(p.getFileName().toString(), p.toString())));
        } catch (IOException | RuntimeException e) {
            throw new RegraNegocioException("Não foi possível abrir a pasta " + pasta + ".");
        }
        pastas.sort(Comparator.comparing(Pasta::nome, String.CASE_INSENSITIVE_ORDER));
        return pastas;
    }

    private static boolean mostrar(Path p) {
        try {
            String nome = p.getFileName().toString();
            return Files.isDirectory(p) && !Files.isHidden(p) && !nome.startsWith(".") && !nome.startsWith("$");
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
