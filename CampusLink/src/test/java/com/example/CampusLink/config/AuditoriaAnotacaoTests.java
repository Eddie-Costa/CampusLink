// cobertura da anotacao de auditoria confere que toda acao que altera dados tem nome e frase no historico
package com.example.CampusLink.config;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// testes da anotacao esta classe percorre os controllers e procura rotas post sem @Auditoria
class AuditoriaAnotacaoTests {

    // testar cobertura este teste falha listando cada rota post nova que esqueceu a anotacao
    @Test
    void todaRotaPostTemAnotacaoDeAuditoria() throws Exception {
        // preparar
        ClassPathScanningCandidateComponentProvider busca = new ClassPathScanningCandidateComponentProvider(false);
        busca.addIncludeFilter(new AnnotationTypeFilter(Controller.class));
        List<String> semAnotacao = new ArrayList<>();
        int rotasPost = 0;

        // executar
        for (var candidato : busca.findCandidateComponents("com.example.CampusLink.controller")) {
            for (Method metodo : Class.forName(candidato.getBeanClassName()).getDeclaredMethods()) {
                if (!metodo.isAnnotationPresent(PostMapping.class)) continue;
                rotasPost++;
                Auditoria auditoria = metodo.getAnnotation(Auditoria.class);
                if (auditoria == null || auditoria.operacao().isBlank() || auditoria.sucesso().isBlank() || auditoria.falha().isBlank()) {
                    semAnotacao.add(metodo.getDeclaringClass().getSimpleName() + "." + metodo.getName());
                }
            }
        }

        // verificar
        assertTrue(rotasPost > 0, "nenhuma rota post encontrada");
        assertEquals(List.of(), semAnotacao);
    }
}
