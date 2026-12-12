// contexto da requisicao guarda ip metodo rota navegador e perfil do pedido atual para todo log gravado durante ele
package com.example.CampusLink.config;

import com.example.CampusLink.dto.Admin.RequisicaoLogDTO;
import com.example.CampusLink.service.AuditoriaService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

import java.util.UUID;

// dados do pedido esta classe usa o mdc, que acompanha a thread do pedido, para os eventos de negocio levarem a origem da acao
public final class ContextoRequisicao {

    private static final String ID = "requisicaoId";
    private static final String IP = "requisicaoIp";
    private static final String METODO = "requisicaoMetodo";
    private static final String ROTA = "requisicaoRota";
    private static final String NAVEGADOR = "requisicaoNavegador";
    private static final String PERFIL = "requisicaoPerfil";

    private ContextoRequisicao() {
    }

    // guardar pedido este metodo registra os dados do pedido no inicio do filtro, ja limpos contra log injection
    // cada pedido ganha um codigo novo, o id de correlacao que liga todos os eventos gravados durante ele
    public static void guardar(HttpServletRequest request, String perfil) {
        colocar(ID, UUID.randomUUID().toString());
        colocar(IP, request.getRemoteAddr());
        colocar(METODO, request.getMethod());
        colocar(ROTA, AuditoriaService.limpar(request.getRequestURI(), 200));
        colocar(NAVEGADOR, AuditoriaService.limpar(request.getHeader("User-Agent"), 300));
        colocar(PERFIL, perfil);
    }

    // conferir rota auditada este metodo diz se o controller que esta atendendo o pedido tem @Auditoria
    // nessas rotas a linha da auditoria, com os parametros em detalhes, ja e o registro oficial da acao
    public static boolean rotaComAuditoria() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes pedido
                && pedido.getRequest().getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE) instanceof HandlerMethod controller
                && controller.hasMethodAnnotation(Auditoria.class);
    }

    // ler pedido atual este metodo devolve os dados do pedido em andamento ou nulo fora de uma requisicao
    // o status fica vazio porque a resposta ainda nao esta pronta quando o evento de negocio e gravado
    public static RequisicaoLogDTO atual() {
        String ip = MDC.get(IP);
        if (ip == null) return null;
        return new RequisicaoLogDTO(ip, MDC.get(NAVEGADOR), MDC.get(METODO), MDC.get(ROTA), null, MDC.get(PERFIL));
    }

    // ler codigo do pedido este metodo devolve o id de correlacao do pedido em andamento ou nulo fora de uma requisicao
    public static UUID id() {
        String id = MDC.get(ID);
        return id == null ? null : UUID.fromString(id);
    }

    // limpar pedido este metodo apaga os dados ao fim do pedido para a thread nao levar dados para o proximo
    public static void limpar() {
        MDC.remove(ID);
        MDC.remove(IP);
        MDC.remove(METODO);
        MDC.remove(ROTA);
        MDC.remove(NAVEGADOR);
        MDC.remove(PERFIL);
    }

    // colocar valor este metodo ignora valores ausentes porque o mdc nao aceita nulo em todas as implementacoes
    private static void colocar(String chave, String valor) {
        if (valor == null) MDC.remove(chave);
        else MDC.put(chave, valor);
    }
}
