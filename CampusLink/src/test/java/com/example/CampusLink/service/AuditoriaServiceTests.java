// verificacao da auditoria confere o que fica registrado de cada requisicao e o que e ignorado
package com.example.CampusLink.service;

import com.example.CampusLink.config.Auditoria;
import com.example.CampusLink.dto.Admin.AuditoriaLogDTO;
import com.example.CampusLink.dto.Admin.RequisicaoLogDTO;
import com.example.CampusLink.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.HandlerMapping;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// testes da auditoria esta classe confere escritas erros acessos sem login leituras ignoradas e protecao contra log injection
class AuditoriaServiceTests {

    private static final UUID SESSAO = UUID.randomUUID();
    private UsuarioRepository usuarios;
    private AcessosSemLoginService semLogin;
    private AuditoriaService auditoria;
    private MockHttpServletResponse resposta;

    // preparar auditoria este metodo cria o servico com um repositorio simulado antes de cada cenario
    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepository.class);
        semLogin = mock(AcessosSemLoginService.class);
        auditoria = new AuditoriaService(usuarios, semLogin);
        resposta = new MockHttpServletResponse();
    }

    // testar escrita este teste confere que um post grava ip navegador rota metodo status e perfil em colunas sem a query string
    @Test
    void postGravaRastroCompletoSemQueryString() throws Exception {
        // preparar
        MockHttpServletRequest pedido = pedido("POST", "/termos/aceite");
        pedido.setQueryString("token=segredo");
        resposta.setStatus(302);

        // executar
        auditoria.registrar(pedido, resposta, SESSAO, "aluno", 12L);

        // verificar
        AuditoriaLogDTO registro = registroGravado();
        assertEquals("INFO", registro.nivel());
        assertEquals("Pedido para /termos/aceite respondeu 302", registro.mensagem());
        assertEquals(new RequisicaoLogDTO("200.10.20.30", "Mozilla/5.0 Teste", "POST", "/termos/aceite", 302, "aluno"),
                registro.requisicao());
    }

    // testar leitura comum este teste confere que abrir uma pagina com sucesso nao enche o historico
    @Test
    void getBemSucedidoNaoGravaNada() throws Exception {
        // preparar
        resposta.setStatus(200);

        // executar
        auditoria.registrar(pedido("GET", "/turmas"), resposta, SESSAO, "aluno", 12L);

        // verificar
        verify(usuarios, never()).inserirAuditoria(any(), any());
    }

    // testar acesso sem login este teste confere que abrir rota protegida sem login vai para a tabela de acessos sem login como alerta
    @Test
    void rotaProtegidaRedirecionadaAoLoginGravaAlertaForaDoHistoricoDaSessao() throws Exception {
        // preparar
        resposta.setStatus(302);
        resposta.setHeader("Location", "http://localhost/login");

        // executar
        auditoria.registrar(pedido("GET", "/dashboard"), resposta, null, null, null);

        // verificar
        verify(semLogin).contar("200.10.20.30", "Mozilla/5.0 Teste", "/dashboard", 302);
        verify(semLogin).registrarEvento("WARN", "Tentativa de acessar /dashboard sem login",
                new RequisicaoLogDTO("200.10.20.30", "Mozilla/5.0 Teste", "GET", "/dashboard", 302, null));
        verify(usuarios, never()).inserirAuditoria(any(), any());
    }

    // testar visitante comum este teste confere que a pagina aberta sem login so entra na contagem por ip
    @Test
    void visitanteAbrindoPaginaSoEntraNaContagem() throws Exception {
        // preparar
        resposta.setStatus(200);

        // executar
        auditoria.registrar(pedido("GET", "/login"), resposta, SESSAO, null, null);

        // verificar
        verify(semLogin).contar("200.10.20.30", "Mozilla/5.0 Teste", "/login", 200);
        verifyNoMoreInteractions(semLogin);
        verifyNoInteractions(usuarios);
    }

    // testar usuario logado este teste confere que quem esta logado nao entra na contagem de visitantes
    @Test
    void usuarioLogadoNaoEntraNaContagemDeVisitantes() throws Exception {
        // preparar
        resposta.setStatus(200);

        // executar
        auditoria.registrar(pedido("GET", "/turmas"), resposta, SESSAO, "aluno", 12L);

        // verificar
        verifyNoInteractions(semLogin);
    }

    // testar ultima atividade este teste confere que a atividade da sessao e gravada no maximo uma vez por minuto
    @Test
    void atividadeDaSessaoEGravadaUmaVezPorMinuto() throws Exception {
        // preparar
        MockHttpSession sessao = new MockHttpSession();

        // executar
        auditoria.marcarAtividade(sessao, SESSAO);
        auditoria.marcarAtividade(sessao, SESSAO);
        sessao.setAttribute(AuditoriaService.SESSAO_ULTIMA_ATIVIDADE, System.currentTimeMillis() - 61_000);
        auditoria.marcarAtividade(sessao, SESSAO);

        // verificar
        verify(usuarios, times(2)).marcarAtividadeSessaoLog(SESSAO);
    }

    // testar erros este teste confere que acesso negado vira alerta e falha do servidor vira erro
    @Test
    void acessoNegadoEFalhaDoServidorGravamComNiveisDiferentes() throws Exception {
        // preparar
        MockHttpServletResponse negado = new MockHttpServletResponse();
        negado.setStatus(403);
        resposta.setStatus(500);

        // executar
        auditoria.registrar(pedido("GET", "/admin/painel"), negado, SESSAO, "aluno", 12L);
        auditoria.registrar(pedido("GET", "/turmas"), resposta, SESSAO, "aluno", 12L);

        // verificar
        ArgumentCaptor<AuditoriaLogDTO> registros = ArgumentCaptor.forClass(AuditoriaLogDTO.class);
        verify(usuarios, times(2)).inserirAuditoria(eq(SESSAO), registros.capture());
        assertEquals("WARN", registros.getAllValues().get(0).nivel());
        assertEquals("AcessoNegado", registros.getAllValues().get(0).operacao());
        assertEquals("Usuário id 12 tentou acessar /admin/painel sem permissão", registros.getAllValues().get(0).mensagem());
        assertEquals("ERROR", registros.getAllValues().get(1).nivel());
        assertEquals("ErroServidor", registros.getAllValues().get(1).operacao());
    }

    // testar log injection este teste confere que quebras de linha no navegador nao criam linhas falsas no historico
    @Test
    void quebrasDeLinhaNoNavegadorSaoRemovidas() throws Exception {
        // preparar
        MockHttpServletRequest pedido = pedido("POST", "/excluir");
        pedido.addHeader("User-Agent", "Mozilla\r\n2026-12-12 10:00:00 [INFO] Login concluído. perfil=admin");
        resposta.setStatus(302);

        // executar
        auditoria.registrar(pedido, resposta, SESSAO, "aluno", 12L);

        // verificar
        String navegador = registroGravado().requisicao().navegador();
        assertFalse(navegador.contains("\r") || navegador.contains("\n"));
        assertTrue(navegador.startsWith("Mozilla2026-12-12"));
    }

    // testar vinculo do usuario este teste confere que o codigo do usuario e consultado uma vez e reaproveitado pela sessao
    @Test
    void codigoDoUsuarioEConsultadoUmaVezPorSessao() throws Exception {
        // preparar
        MockHttpSession sessao = new MockHttpSession();
        sessao.setAttribute("usuarioLogado", new Object());
        sessao.setAttribute("email2FA", "maria@example.com");
        when(usuarios.vincularUsuarioSessaoLog(SESSAO, "maria@example.com")).thenReturn(12L);

        // executar
        Long primeiro = auditoria.usuarioDaSessao(sessao, SESSAO);
        Long segundo = auditoria.usuarioDaSessao(sessao, SESSAO);

        // verificar
        assertEquals(12L, primeiro);
        assertEquals(12L, segundo);
        verify(usuarios, times(1)).vincularUsuarioSessaoLog(SESSAO, "maria@example.com");
    }

    // testar sessao restaurada sem login este teste confere que o codigo guardado nao vale quando o usuario logado sumiu da sessao
    @Test
    void sessaoSemUsuarioLogadoDescartaCodigoGuardado() throws Exception {
        // preparar
        MockHttpSession sessao = new MockHttpSession();
        sessao.setAttribute("email2FA", "maria@example.com");
        sessao.setAttribute(AuditoriaService.SESSAO_USUARIO_ID, 12L);
        sessao.setAttribute(AuditoriaService.SESSAO_USUARIO_EMAIL, "maria@example.com");

        // executar
        Long usuario = auditoria.usuarioDaSessao(sessao, SESSAO);

        // verificar
        assertNull(usuario);
        assertNull(sessao.getAttribute(AuditoriaService.SESSAO_USUARIO_ID));
        verifyNoInteractions(usuarios);
    }

    // testar troca de usuario este teste confere que outro login na mesma sessao refaz o vinculo em vez de usar o codigo antigo
    @Test
    void outroUsuarioNaMesmaSessaoRefazOVinculo() throws Exception {
        // preparar
        MockHttpSession sessao = new MockHttpSession();
        sessao.setAttribute("usuarioLogado", new Object());
        sessao.setAttribute("email2FA", "maria@example.com");
        when(usuarios.vincularUsuarioSessaoLog(SESSAO, "maria@example.com")).thenReturn(12L);
        when(usuarios.vincularUsuarioSessaoLog(SESSAO, "joao@example.com")).thenReturn(20L);
        auditoria.usuarioDaSessao(sessao, SESSAO);

        // executar
        sessao.setAttribute("email2FA", "joao@example.com");
        Long usuario = auditoria.usuarioDaSessao(sessao, SESSAO);

        // verificar
        assertEquals(20L, usuario);
        assertEquals("joao@example.com", sessao.getAttribute(AuditoriaService.SESSAO_USUARIO_EMAIL));
    }

    // controller simulado com uma rota anotada como as do sistema
    static class DominiosSimulado {
        @Auditoria(operacao = "RejeitarDominio", sucesso = "Domínio {id} rejeitado pelo usuário id {usuario}",
                falha = "Falha ao rejeitar o domínio {id}")
        public String rejeitar(Long id) {
            return "redirect:/admin/dominios";
        }
    }

    // testar rota anotada este teste confere operacao frase classe e parametros da rota e o erro mostrado ao usuario
    @Test
    void rotaAnotadaGravaOperacaoFraseEParametrosEDetectaFalhaPeloAvisoDeErro() throws Exception {
        // preparar
        MockHttpServletRequest pedido = pedidoDoController("/admin/dominios/701/rejeitar");
        FlashMap avisos = new FlashMap();
        avisos.put("mensagemErro", "Domínio já analisado.");
        pedido.setAttribute(DispatcherServlet.OUTPUT_FLASH_MAP_ATTRIBUTE, avisos);
        resposta.setStatus(302);

        // executar
        auditoria.registrar(pedido, resposta, SESSAO, "admin", 1L);

        // verificar
        AuditoriaLogDTO registro = registroGravado();
        assertEquals("WARN", registro.nivel());
        assertEquals(DominiosSimulado.class.getName(), registro.classe());
        assertEquals("RejeitarDominio", registro.operacao());
        assertEquals("Falha ao rejeitar o domínio 701: Domínio já analisado.", registro.mensagem());
        assertEquals("{\"id\":\"701\"}", registro.detalhes());
        assertNull(registro.excecao());
    }

    // testar erro na tela este teste confere que o formulario que voltou com mensagem de erro e status 200 conta como falha
    @Test
    void erroMostradoNaPropriaTelaContaComoFalha() throws Exception {
        // preparar
        MockHttpServletRequest pedido = pedidoDoController("/admin/dominios/701/rejeitar");
        pedido.setAttribute(AuditoriaService.ERRO_NA_TELA, "Comentário obrigatório.");

        // executar
        auditoria.registrar(pedido, resposta, SESSAO, "admin", 1L);

        // verificar
        AuditoriaLogDTO registro = registroGravado();
        assertEquals("WARN", registro.nivel());
        assertEquals("Falha ao rejeitar o domínio 701: Comentário obrigatório.", registro.mensagem());
    }

    // testar evento de acesso este teste confere que o login grava o id da conta e os detalhes sem o email
    @Test
    void eventoDeAcessoTrocaEmailPeloIdDoUsuario() throws Exception {
        // preparar
        when(usuarios.buscarIdPorEmail("joao@example.com")).thenReturn(12L);

        // executar
        auditoria.registrarAcesso(AuditoriaServiceTests.class, "INFO", "Login", "Login concluído para o {usuario}",
                "joao@example.com", Map.of("doisFatores", true));

        // verificar
        verify(usuarios).inserirEventoDeAcesso(eq("INFO"), eq(AuditoriaServiceTests.class.getName()), eq("Login"),
                eq("Login concluído para o usuário id 12"), eq("{\"doisFatores\":true}"));
    }

    // testar marcacao este teste confere que o evento de acesso marca o pedido atual para a auditoria nao duplicar
    @Test
    void eventoDeAcessoMarcaOPedidoAtual() throws Exception {
        // preparar
        MockHttpServletRequest pedido = pedido("POST", "/logout");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(pedido));

        // executar
        try {
            auditoria.registrarAcesso(AuditoriaServiceTests.class, "INFO", "Logout", "Logout do {usuario}", null, Map.of());
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }

        // verificar
        assertEquals(true, pedido.getAttribute(AuditoriaService.EVENTO_DE_ACESSO));
    }

    // testar duplicata este teste confere que o pedido com evento de acesso gravado nao ganha outra linha de auditoria
    @Test
    void pedidoComEventoDeAcessoNaoGravaAuditoriaDuplicada() throws Exception {
        // preparar
        MockHttpServletRequest pedido = pedidoDoController("/admin/dominios/701/rejeitar");
        pedido.setAttribute(AuditoriaService.EVENTO_DE_ACESSO, true);

        // executar
        auditoria.registrar(pedido, resposta, SESSAO, "admin", 1L);

        // verificar
        verify(usuarios, never()).inserirAuditoria(any(), any());
    }

    // testar erro com evento este teste confere que o erro do servidor continua gravado com o rastro mesmo com evento de acesso
    @Test
    void erroDoServidorGravaAuditoriaMesmoComEventoDeAcesso() throws Exception {
        // preparar
        MockHttpServletRequest pedido = pedidoDoController("/admin/dominios/701/rejeitar");
        pedido.setAttribute(AuditoriaService.EVENTO_DE_ACESSO, true);

        // executar
        auditoria.registrar(pedido, resposta, SESSAO, "admin", 1L, new IllegalStateException("banco fora do ar"));

        // verificar
        assertEquals("ERROR", registroGravado().nivel());
    }

    // testar log injection este teste confere que um texto com quebra de linha nao consegue forjar uma linha falsa no log
    @Test
    void limparTiraQuebrasDeLinhaQueForjariamOutraLinhaDoLog() {
        // preparar texto que tenta simular um segundo registro de log
        String malicioso = "turma\r\n2026-12-12 10:00:00 [INFO] Login concluído para o usuário id 1";

        // executar
        String limpo = AuditoriaService.limpar(malicioso, 500);

        // verificar
        assertFalse(limpo.contains("\n") || limpo.contains("\r"));
        assertTrue(limpo.startsWith("turma2026-12-12"));
    }

    // testar email sem cadastro este teste confere que a tentativa com email desconhecido nao grava o email digitado
    @Test
    void eventoDeAcessoComEmailSemCadastroNaoGravaOEmail() throws Exception {
        // preparar
        when(usuarios.buscarIdPorEmail("ninguem@example.com")).thenReturn(null);

        // executar
        auditoria.registrarAcesso(AuditoriaServiceTests.class, "WARN", "Login", "Credenciais inválidas no login para o {usuario}",
                "ninguem@example.com", Map.of());

        // verificar
        verify(usuarios).inserirEventoDeAcesso(eq("WARN"), anyString(), eq("Login"),
                eq("Credenciais inválidas no login para o e-mail não cadastrado"), isNull());
    }

    // testar erro do servidor este teste confere que a excecao que escapou do controller vira erro 500 com o rastro gravado
    @Test
    void excecaoDoControllerGravaErroComRastro() throws Exception {
        // preparar
        MockHttpServletRequest pedido = pedidoDoController("/admin/dominios/701/rejeitar");

        // executar
        auditoria.registrar(pedido, resposta, SESSAO, "admin", 1L, new IllegalStateException("banco fora do ar"));

        // verificar
        AuditoriaLogDTO registro = registroGravado();
        assertEquals("ERROR", registro.nivel());
        assertEquals(500, registro.requisicao().status());
        assertEquals("Falha ao rejeitar o domínio 701 (status 500)", registro.mensagem());
        assertTrue(registro.excecao().contains("IllegalStateException: banco fora do ar"));
    }

    // montar pedido do controller este metodo simula o que o spring deixa no pedido depois de escolher a rota
    private MockHttpServletRequest pedidoDoController(String rota) throws Exception {
        MockHttpServletRequest pedido = pedido("POST", rota);
        pedido.addHeader("User-Agent", "Mozilla/5.0 Teste");
        pedido.setAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE,
                new HandlerMethod(new DominiosSimulado(), DominiosSimulado.class.getMethod("rejeitar", Long.class)));
        pedido.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("id", "701"));
        return pedido;
    }

    // montar pedido este metodo cria uma requisicao simulada com ip e navegador fixos
    private MockHttpServletRequest pedido(String metodo, String rota) {
        MockHttpServletRequest pedido = new MockHttpServletRequest(metodo, rota);
        pedido.setRemoteAddr("200.10.20.30");
        if (!"POST".equals(metodo) || rota.equals("/termos/aceite")) pedido.addHeader("User-Agent", "Mozilla/5.0 Teste");
        return pedido;
    }

    // ler registro gravado este metodo devolve a linha de auditoria enviada ao repositorio
    private AuditoriaLogDTO registroGravado() throws Exception {
        ArgumentCaptor<AuditoriaLogDTO> registro = ArgumentCaptor.forClass(AuditoriaLogDTO.class);
        verify(usuarios).inserirAuditoria(eq(SESSAO), registro.capture());
        return registro.getValue();
    }
}
