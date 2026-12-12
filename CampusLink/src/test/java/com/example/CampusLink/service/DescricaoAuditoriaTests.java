// verificacao das frases de auditoria confere operacao e mensagem para rotas anotadas, sem anotacao e sem controller
package com.example.CampusLink.service;

import com.example.CampusLink.config.Auditoria;
import org.junit.jupiter.api.Test;
import org.springframework.web.method.HandlerMethod;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// testes da descricao esta classe usa um controller simulado com uma rota anotada e outra sem anotacao
class DescricaoAuditoriaTests {

    // controller simulado com as duas formas de rota
    static class ControllerSimulado {
        @Auditoria(operacao = "RejeitarDominio", sucesso = "Domínio {id} rejeitado pelo usuário id {usuario}",
                falha = "Falha ao rejeitar o domínio {id}")
        public String rejeitar(Long id) {
            return "redirect:/admin/dominios";
        }

        public String exportarDados() {
            return "redirect:/profile";
        }
    }

    private static final Map<String, String> ROTA = Map.of("id", "701");

    // testar sucesso anotado este teste confere a frase de sucesso preenchida com o parametro da rota e o usuario
    @Test
    void rotaAnotadaComSucessoUsaFraseDoController() throws Exception {
        // executar
        var descricao = DescricaoAuditoria.descrever(rota("rejeitar", Long.class), ROTA, 1L, 302, false, null, "/admin/dominios/701/rejeitar");

        // verificar
        assertEquals(ControllerSimulado.class.getName(), descricao.classe());
        assertEquals("RejeitarDominio", descricao.operacao());
        assertEquals("Domínio 701 rejeitado pelo usuário id 1", descricao.mensagem());
        assertFalse(descricao.falhou());
    }

    // testar falha anotada este teste confere que o erro mostrado ao usuario transforma o 302 em falha com o motivo
    @Test
    void erroMostradoAoUsuarioViraFalhaComMotivo() throws Exception {
        // executar
        var descricao = DescricaoAuditoria.descrever(rota("rejeitar", Long.class), ROTA, 1L, 302, false,
                "Domínio já analisado.", "/admin/dominios/701/rejeitar");

        // verificar
        assertEquals("Falha ao rejeitar o domínio 701: Domínio já analisado.", descricao.mensagem());
        assertTrue(descricao.falhou());
    }

    // testar rota sem anotacao este teste confere o nome do metodo em PascalCase e a frase padrao
    @Test
    void rotaSemAnotacaoUsaNomeDoMetodo() throws Exception {
        // executar
        var sucesso = DescricaoAuditoria.descrever(rota("exportarDados"), Map.of(), 5L, 302, false, null, "/profile/exportar");
        var falha = DescricaoAuditoria.descrever(rota("exportarDados"), Map.of(), 5L, 500, false, null, "/profile/exportar");

        // verificar
        assertEquals("ExportarDados", sucesso.operacao());
        assertEquals("Ação ExportarDados concluída pelo usuário id 5", sucesso.mensagem());
        assertEquals("Falha em ExportarDados (status 500)", falha.mensagem());
    }

    // testar pedidos sem controller este teste confere os nomes fixos para login ausente acesso negado rota inexistente e erro
    @Test
    void pedidoSemControllerUsaNomesFixos() {
        // executar
        var semLogin = DescricaoAuditoria.descrever(null, Map.of(), null, 302, true, null, "/dashboard");
        var negado = DescricaoAuditoria.descrever(null, Map.of(), 12L, 403, false, null, "/admin/painel");
        var visitanteNegado = DescricaoAuditoria.descrever(null, Map.of(), null, 403, false, null, "/admin/painel");
        var inexistente = DescricaoAuditoria.descrever(null, Map.of(), 12L, 404, false, null, "/nada");
        var quebrou = DescricaoAuditoria.descrever(null, Map.of(), 12L, 500, false, null, "/turmas");

        // verificar
        assertEquals("AcessoSemLogin", semLogin.operacao());
        assertEquals("Tentativa de acessar /dashboard sem login", semLogin.mensagem());
        assertEquals("AcessoNegado", negado.operacao());
        assertEquals("Usuário id 12 tentou acessar /admin/painel sem permissão", negado.mensagem());
        assertEquals("Visitante tentou acessar /admin/painel sem permissão", visitanteNegado.mensagem());
        assertEquals("Rota /nada não encontrada", inexistente.mensagem());
        assertEquals("ErroServidor", quebrou.operacao());
        assertTrue(quebrou.falhou());
    }

    // testar preenchimento este teste confere que um parametro ausente fica como estava e o usuario desconhecido aparece escrito
    @Test
    void preencheParametrosConhecidosEMantemOsAusentes() {
        // executar
        String frase = DescricaoAuditoria.preencher("Turma {turmaId} do aluno {alunoId} por {usuario}", Map.of("turmaId", "3"), null);

        // verificar
        assertEquals("Turma 3 do aluno {alunoId} por desconhecido", frase);
    }

    // montar rota este metodo cria o metodo de controller que o spring entregaria a auditoria
    private HandlerMethod rota(String nome, Class<?>... parametros) throws NoSuchMethodException {
        return new HandlerMethod(new ControllerSimulado(), ControllerSimulado.class.getMethod(nome, parametros));
    }
}
