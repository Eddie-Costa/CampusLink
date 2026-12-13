// auditoria das requisicoes registra quem fez cada acao de onde e com qual resultado
package com.example.CampusLink.service;

import com.example.CampusLink.dto.Admin.AuditoriaLogDTO;
import com.example.CampusLink.dto.Admin.RequisicaoLogDTO;
import com.example.CampusLink.repository.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.support.RequestContextUtils;
import tools.jackson.databind.json.JsonMapper;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import java.util.Set;
import java.util.UUID;

// rastreio de acoes esta classe grava ip navegador rota metodo status e codigo do usuario no historico da sessao ou na tabela de acessos sem login
@Service
public class AuditoriaService {

    static final String SESSAO_USUARIO_ID = "usuarioLogId";
    static final String SESSAO_USUARIO_EMAIL = "usuarioLogEmail";
    static final String SESSAO_ULTIMA_ATIVIDADE = "atividadeLogGravada";
    // atributo do pedido onde o interceptador da web guarda o erro que o formulario mostrou na tela
    public static final String ERRO_NA_TELA = "auditoriaErroNaTela";
    // atributo do pedido que avisa que o controller ja gravou o evento de acesso com detalhes
    static final String EVENTO_DE_ACESSO = "auditoriaEventoDeAcesso";
    // nomes que os controllers usam para mostrar erro ao usuario na tela ou no aviso da proxima tela
    private static final List<String> CHAVES_DE_ERRO = List.of("mensagemErro", "mensagemDeErro", "erro", "erroEditar");
    private static final long INTERVALO_ATIVIDADE_MS = 60_000;
    private static final Logger logger = LoggerFactory.getLogger(AuditoriaService.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Set<String> METODOS_LEITURA = Set.of("GET", "HEAD", "OPTIONS");

    private final UsuarioRepository usuarios;
    private final AcessosSemLoginService semLogin;

    // receber repositorio este construtor guarda o historico das sessoes e o registro de quem nao esta logado
    public AuditoriaService(UsuarioRepository usuarios, AcessosSemLoginService semLogin) {
        this.usuarios = usuarios;
        this.semLogin = semLogin;
    }

    // marcar atividade este metodo grava o horario do ultimo pedido da sessao no maximo uma vez por minuto
    // assim a tela de sessoes ativas e o fechamento de sessoes perdidas enxergam tambem quem so navega pelas paginas
    public void marcarAtividade(HttpSession session, UUID sessaoLogId) {
        try {
            long agora = System.currentTimeMillis();
            // evitar gravacao repetida ignora pedidos dentro do mesmo minuto
            if (session.getAttribute(SESSAO_ULTIMA_ATIVIDADE) instanceof Long ultima && agora - ultima < INTERVALO_ATIVIDADE_MS) return;
            session.setAttribute(SESSAO_ULTIMA_ATIVIDADE, agora);
            usuarios.marcarAtividadeSessaoLog(sessaoLogId);
        } catch (IllegalStateException sessaoEncerrada) {
            // sessao encerrada durante o pedido nao tem mais atividade para marcar
        } catch (Exception e) {
            logger.error("Erro ao marcar atividade da sessao. sessaoLogId={}", sessaoLogId, e);
        }
    }

    // identificar usuario da sessao este metodo descobre o codigo do usuario uma vez e guarda na sessao para os proximos pedidos
    // o codigo guardado so vale enquanto o mesmo usuario continua logado: sem login vira visitante e outro email refaz o vinculo
    public Long usuarioDaSessao(HttpSession session, UUID sessaoLogId) {
        // ler codigo salvo evita consultar o banco em todo pedido e trata sessoes ja encerradas
        try {
            String email = (String) session.getAttribute("email2FA");
            // ignorar visitante descarta o codigo guardado quando a sessao nao tem mais um login concluido
            if (session.getAttribute("usuarioLogado") == null || email == null) {
                session.removeAttribute(SESSAO_USUARIO_ID);
                session.removeAttribute(SESSAO_USUARIO_EMAIL);
                return null;
            }
            // reaproveitar codigo usa o valor guardado num pedido anterior do mesmo usuario
            if (session.getAttribute(SESSAO_USUARIO_ID) instanceof Long id
                    && email.equalsIgnoreCase((String) session.getAttribute(SESSAO_USUARIO_EMAIL))) return id;
            Long id = usuarios.vincularUsuarioSessaoLog(sessaoLogId, email);
            // guardar codigo encontrado deixa o vinculo pronto para os proximos pedidos junto com o email que ele representa
            if (id != null) {
                session.setAttribute(SESSAO_USUARIO_ID, id);
                session.setAttribute(SESSAO_USUARIO_EMAIL, email);
            }
            return id;
        } catch (IllegalStateException sessaoEncerrada) {
            return null;
        } catch (Exception e) {
            logger.error("Erro ao vincular usuario a sessao. sessaoLogId={}", sessaoLogId, e);
            return null;
        }
    }

    // registrar requisicao este metodo grava o pedido sem erro vindo do filtro, usado quando nao ha excecao em andamento
    public void registrar(HttpServletRequest request, HttpServletResponse response, UUID sessaoLogId,
                          String perfil, Long usuarioId) {
        registrar(request, response, sessaoLogId, perfil, usuarioId, null);
    }

    // ip bloqueado informa se o endereco passou do limite de pedidos sem login neste minuto
    public boolean ipBloqueado(String ip) {
        return semLogin.bloqueado(ip);
    }

    // registrar requisicao este metodo separa quem esta logado de quem nao esta e descreve a acao em portugues
    // logado: escritas erros e tentativas sem login vao para o historico da sessao com o controller e a operacao que atenderam
    // sem login: todo pedido entra na contagem por ip e os eventos de seguranca vao para a tabela de acessos sem login
    public void registrar(HttpServletRequest request, HttpServletResponse response, UUID sessaoLogId,
                          String perfil, Long usuarioId, Throwable erro) {
        String metodo = request.getMethod();
        String rota = limpar(request.getRequestURI(), 200);
        String ip = request.getRemoteAddr();
        String navegador = limpar(request.getHeader("User-Agent"), 300);
        // excecao que escapou do controller vira erro 500, a resposta ainda nao foi marcada quando o filtro a recebe
        int status = erro != null ? 500 : response.getStatus();
        boolean semLoginNaRota = tentouAcessarSemLogin(rota, response.getHeader("Location"));
        boolean leituraComum = METODOS_LEITURA.contains(metodo) && status < 400 && !semLoginNaRota;
        boolean logado = usuarioId != null && sessaoLogId != null;

        // contar visitante soma todo pedido de quem nao esta logado para detectar excesso de requisicoes
        if (!logado) semLogin.contar(ip, navegador, rota, status);
        // ignorar leitura bem sucedida evita encher o historico com cada pagina aberta
        if (leituraComum) return;

        // gravar auditoria salva o registro em colunas proprias sem interromper a resposta quando o banco falha
        try {
            Map<String, String> parametros = parametrosDaRota(request);
            DescricaoAuditoria.Descricao descricao = DescricaoAuditoria.descrever(controllerQueAtendeu(request), parametros,
                    usuarioId, status, semLoginNaRota, erroMostradoAoUsuario(request), rota);
            String nivel = status >= 500 ? "ERROR" : descricao.falhou() ? "WARN" : "INFO";
            RequisicaoLogDTO requisicao = new RequisicaoLogDTO(ip, navegador, metodo, rota, status, perfil);
            // registrar visitante guarda o evento fora do historico das sessoes
            if (!logado) {
                semLogin.registrarEvento(nivel, descricao.mensagem(), requisicao);
                return;
            }
            // evitar duplicata pula a auditoria quando o evento de acesso com detalhes ja foi gravado, menos em erro do servidor
            if (status < 500 && request.getAttribute(EVENTO_DE_ACESSO) != null) return;
            usuarios.inserirAuditoria(sessaoLogId, new AuditoriaLogDTO(nivel, descricao.classe(), descricao.operacao(),
                    descricao.mensagem(), parametros.isEmpty() ? null : JSON.writeValueAsString(parametros),
                    status >= 500 ? rastroDoErro(request, erro) : null, requisicao));
        } catch (Exception e) {
            logger.error("Erro ao gravar auditoria da requisicao. rota={}", rota, e);
        }
    }

    // descobrir controller este metodo le o metodo do controller que o spring escolheu para atender o pedido
    private HandlerMethod controllerQueAtendeu(HttpServletRequest request) {
        return request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE) instanceof HandlerMethod controller
                ? controller : null;
    }

    // ler parametros da rota este metodo devolve os valores do caminho como o id em /admin/dominios/{id}/rejeitar
    @SuppressWarnings("unchecked")
    private Map<String, String> parametrosDaRota(HttpServletRequest request) {
        Object valores = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        Map<String, String> parametros = new LinkedHashMap<>();
        // limpar valores protege o historico contra quebras de linha escondidas no endereco
        if (valores instanceof Map<?, ?> mapa) {
            ((Map<String, String>) mapa).forEach((nome, valor) -> parametros.put(nome, limpar(valor, 100)));
        }
        return parametros;
    }

    // ler erro mostrado este metodo pega a mensagem de erro que o controller pos na tela ou deixou para a proxima tela
    // quase todo post responde 302, entao o status sozinho nao diz se a acao deu certo
    private String erroMostradoAoUsuario(HttpServletRequest request) {
        Object erro = request.getAttribute(ERRO_NA_TELA);
        if (erro == null) erro = primeiroErro(RequestContextUtils.getOutputFlashMap(request));
        return erro == null ? null : limpar(erro.toString(), 200);
    }

    // registrar evento de acesso este metodo grava login 2fa logout e troca de senha com o id do usuario no lugar do email
    // {usuario} na frase vira "usuário id N" ou "e-mail não cadastrado", assim o historico identifica a conta sem guardar o email
    public void registrarAcesso(Class<?> origem, String nivel, String operacao, String frase, String email, Map<String, Object> detalhes) {
        Logger log = LoggerFactory.getLogger(origem);
        String mensagem = frase;
        try {
            Long id = email == null ? null : usuarios.buscarIdPorEmail(email);
            mensagem = frase.replace("{usuario}", id != null ? "usuário id " + id : "e-mail não cadastrado");
            if ("WARN".equals(nivel)) log.warn(mensagem);
            else log.info(mensagem);
            usuarios.inserirEventoDeAcesso(nivel, origem.getName(), operacao, mensagem,
                    detalhes == null || detalhes.isEmpty() ? null : JSON.writeValueAsString(detalhes));
            // marcar pedido avisa a auditoria do filtro que este pedido ja tem seu registro
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes pedido) {
                pedido.getRequest().setAttribute(EVENTO_DE_ACESSO, true);
            }
        } catch (Exception e) {
            logger.error("Erro ao gravar evento de acesso. operacao={} mensagem={}", operacao, mensagem, e);
        }
    }

    // achar erro este metodo devolve a primeira mensagem de erro guardada com um dos nomes conhecidos
    public static Object primeiroErro(Map<String, ?> valores) {
        if (valores == null) return null;
        for (String chave : CHAVES_DE_ERRO) {
            if (valores.get(chave) != null) return valores.get(chave);
        }
        return null;
    }

    // montar rastro do erro este metodo transforma a excecao do pedido em texto para a coluna excecao
    private String rastroDoErro(HttpServletRequest request, Throwable erro) {
        Throwable causa = erro != null ? erro
                : request.getAttribute(DispatcherServlet.EXCEPTION_ATTRIBUTE) instanceof Throwable resolvida ? resolvida : null;
        if (causa == null) return null;
        StringWriter rastro = new StringWriter();
        causa.printStackTrace(new PrintWriter(rastro));
        return rastro.toString();
    }

    // detectar acesso sem login este metodo reconhece o redirecionamento para o login vindo de uma rota protegida
    private boolean tentouAcessarSemLogin(String rota, String destino) {
        return destino != null && !rota.startsWith("/login") && !rota.startsWith("/admin/login")
                && (destino.endsWith("/login") || destino.endsWith("/admin/login"));
    }

    // limpar texto este metodo remove quebras de linha e caracteres de controle e corta o tamanho para evitar log injection
    public static String limpar(String texto, int limite) {
        // aceitar ausencia devolve nulo quando o cabecalho nao veio
        if (texto == null) return null;
        // tirar quebras de linha primeiro impede que um texto do usuario forje linhas falsas no log (log injection)
        String semControle = texto.replace("\n", "").replace("\r", "").replaceAll("\\p{Cntrl}", "");
        return semControle.length() > limite ? semControle.substring(0, limite) : semControle;
    }
}
