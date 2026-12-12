// guarda da politica de conteudo confere que nenhuma pagina volta a ter script ou estilo embutido
package com.example.CampusLink.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

// paginas sem codigo embutido esta classe varre os templates porque o csp sem unsafe-inline bloquearia esse codigo
class TemplatesSemCodigoEmbutidoTests {

    private static final Path TEMPLATES = Path.of("src/main/resources/templates");

    // emails nao passam pelo navegador do site e precisam de estilo embutido para os clientes de email
    private static final Path EMAILS = TEMPLATES.resolve("Emails");

    private static final Pattern SCRIPT_EMBUTIDO = Pattern.compile("<script(?![^>]*\\s(th:)?src=)[^>]*>");
    private static final Pattern ESTILO_EMBUTIDO = Pattern.compile("<style|\\sstyle=|th:style=");
    private static final Pattern EVENTO_EMBUTIDO = Pattern.compile("\\s(th:)?on[a-z]+=|javascript:");
    private static final Pattern CDN_SEM_SRI = Pattern.compile("<(script|link)[^>]*cdn\\.jsdelivr\\.net(?![^>]*integrity=)[^>]*>");

    // testar paginas do site este teste lista cada trecho que o csp bloquearia para facilitar a correcao
    @Test
    void paginasNaoTemCodigoQueOCspBloquearia() throws IOException {
        List<String> problemas = new ArrayList<>();

        try (Stream<Path> arquivos = Files.walk(TEMPLATES)) {
            for (Path arquivo : arquivos.filter(p -> p.toString().endsWith(".html") && !p.startsWith(EMAILS)).toList()) {
                String html = Files.readString(arquivo);
                procurar(arquivo, html, SCRIPT_EMBUTIDO, "script embutido", problemas);
                procurar(arquivo, html, ESTILO_EMBUTIDO, "estilo embutido", problemas);
                procurar(arquivo, html, EVENTO_EMBUTIDO, "evento embutido", problemas);
                procurar(arquivo, html, CDN_SEM_SRI, "cdn sem integrity", problemas);
            }
        }

        assertTrue(problemas.isEmpty(), String.join("\n", problemas));
    }

    private void procurar(Path arquivo, String html, Pattern padrao, String tipo, List<String> problemas) {
        var achado = padrao.matcher(html);
        while (achado.find()) {
            problemas.add(tipo + " em " + TEMPLATES.relativize(arquivo) + ": " + achado.group());
        }
    }
}
