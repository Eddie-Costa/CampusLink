// historico por pedido relaciona o acesso atual aos registros da sessao
package com.example.CampusLink.config;

import com.example.CampusLink.service.AuditoriaService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

// contexto de acesso esta classe identifica a sessao durante o pedido e limpa os dados ao terminar
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SessaoLogFilter extends OncePerRequestFilter {

    private final AuditoriaService auditoria;

    // receber auditoria este construtor guarda o servico que registra as acoes de cada pedido
    public SessaoLogFilter(AuditoriaService auditoria) {
        this.auditoria = auditoria;
    }

    // registrar contexto da sessao este metodo associa os registros ao usuario durante cada pedido
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        MDC.remove("sessaoLogId");
        MDC.remove("aluno");
        MDC.remove("professor");
        MDC.remove("admin");
        MDC.remove("sessionId");
        ContextoRequisicao.limpar();

        String caminho = request.getServletPath();
        boolean recursoEstatico = caminho.startsWith("/css/") || caminho.startsWith("/js/")
                || caminho.startsWith("/images/") || caminho.equals("/favicon.ico");
        UUID sessaoLogId = null;
        String perfil = null;
        Long usuarioId = null;
        Throwable erro = null;

        // acompanhar solicitacao registra a sessao e remove seus dados do contexto ao terminar
        try {
            // ler sem criar evita abrir uma sessao para cada visitante ou robo, convencao do owasp contra esgotamento de memoria
            HttpSession session = request.getSession(false);

            // identificar sessao existente associa o codigo e os dados do usuario ao registro da solicitacao
            if (session != null) {
                synchronized (session) {
                    sessaoLogId = (UUID) session.getAttribute("sessaoLogId");
                    // criar codigo da sessao gera uma identificacao quando a sessao ainda nao possui uma
                    if (sessaoLogId == null) {
                        sessaoLogId = UUID.randomUUID();
                        session.setAttribute("sessaoLogId", sessaoLogId);
                    }
                }
                MDC.put("sessaoLogId", sessaoLogId.toString());


                perfil = (String) session.getAttribute("tipoUsuario");
                usuarioId = auditoria.usuarioDaSessao(session, sessaoLogId);
                // marcar atividade guarda o ultimo pedido de quem esta logado, inclusive simples leituras de pagina
                if (usuarioId != null && !recursoEstatico) auditoria.marcarAtividade(session, sessaoLogId);
                String email = (String) session.getAttribute("email2FA");
                // registrar perfil autenticado inclui o email apenas para um usuario conectado com perfil conhecido
                if (session.getAttribute("usuarioLogado") != null && email != null
                        && ("aluno".equals(perfil) || "professor".equals(perfil) || "admin".equals(perfil))) {
                    MDC.put(perfil, email);
                }
            }

            // recusar ip suspeito devolve 429 a quem nao esta logado e passou do limite de pedidos no minuto
            if (usuarioId == null && auditoria.ipBloqueado(request.getRemoteAddr())) {
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setContentType("text/plain;charset=UTF-8");
                response.getWriter().write("Muitas requisições deste endereço. Tente novamente em instantes.");
                return;
            }

            // guardar contexto deixa ip rota e perfil disponiveis para os eventos de negocio gravados durante o pedido
            if (!recursoEstatico) ContextoRequisicao.guardar(request, perfil);

            filterChain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException e) {
            // guardar excecao deixa a auditoria registrar o erro 500 com o rastro antes de repassar a falha
            erro = e;
            throw e;
        } finally {
            // auditar pedido registra a acao depois da resposta pronta para conhecer o status final
            if (!recursoEstatico) {
                HttpSession depois = request.getSession(false);
                // identificar quem acabou de entrar vincula o usuario no proprio pedido de login
                if (usuarioId == null && sessaoLogId != null && depois != null) usuarioId = auditoria.usuarioDaSessao(depois, sessaoLogId);
                auditoria.registrar(request, response, sessaoLogId, perfil, usuarioId, erro);
            }

            MDC.remove("sessaoLogId");
            MDC.remove("aluno");
            MDC.remove("professor");
            MDC.remove("admin");
            MDC.remove("sessionId");
            ContextoRequisicao.limpar();
        }
    }
}
