// descricao da auditoria transforma o pedido atendido em uma operacao com nome e frase em portugues
package com.example.CampusLink.service;

import com.example.CampusLink.config.Auditoria;
import org.springframework.web.method.HandlerMethod;

import java.util.Map;

// montagem da frase esta classe usa a anotacao @Auditoria do controller ou nomes fixos quando nenhum controller atendeu o pedido
public final class DescricaoAuditoria {

    // resultado da descricao com a classe que atendeu o nome da operacao a frase e se a acao falhou
    public record Descricao(String classe, String operacao, String mensagem, boolean falhou) {}

    private DescricaoAuditoria() {
    }

    // descrever pedido este metodo escolhe operacao e frase pelo controller, pelo status e pelo erro mostrado ao usuario
    public static Descricao descrever(HandlerMethod controller, Map<String, String> parametros, Long usuarioId,
                                      int status, boolean semLogin, String erroMostrado, String rota) {
        String quem = usuarioId != null ? "usuário id " + usuarioId : "visitante";
        String sistema = AuditoriaService.class.getName();
        // tentativa sem login vem do redirecionamento para a tela de login, antes de qualquer controller
        if (semLogin) {
            return new Descricao(sistema, "AcessoSemLogin", "Tentativa de acessar " + rota + " sem login", true);
        }
        // pedido sem controller foi barrado pela seguranca, nao achou a rota ou quebrou antes de chegar ao controller
        if (controller == null) {
            if (status == 401 || status == 403) {
                return new Descricao(sistema, "AcessoNegado", maiuscula(quem) + " tentou acessar " + rota + " sem permissão", true);
            }
            if (status == 404) return new Descricao(sistema, "RotaInexistente", "Rota " + rota + " não encontrada", true);
            if (status >= 500) return new Descricao(sistema, "ErroServidor", "Erro no servidor ao atender " + rota, true);
            return new Descricao(sistema, "Requisicao", "Pedido para " + rota + " respondeu " + status, status >= 400);
        }

        boolean falhou = status >= 400 || erroMostrado != null;
        String classe = controller.getBeanType().getName();
        Auditoria auditoria = controller.getMethodAnnotation(Auditoria.class);
        String operacao = auditoria != null ? auditoria.operacao() : maiuscula(controller.getMethod().getName());
        String mensagem;
        // usar anotacao preenche a frase escrita no controller com os parametros da rota e o usuario
        if (auditoria != null) {
            mensagem = preencher(falhou ? auditoria.falha() : auditoria.sucesso(), parametros, usuarioId);
        } else {
            mensagem = falhou ? "Falha em " + operacao : "Ação " + operacao + " concluída pelo " + quem;
        }
        // explicar falha acrescenta o motivo mostrado ao usuario ou o status de erro
        if (falhou && erroMostrado != null) mensagem += ": " + erroMostrado;
        else if (falhou) mensagem += " (status " + status + ")";
        return new Descricao(classe, operacao, mensagem, falhou);
    }

    // preencher frase este metodo troca {usuario} e os nomes dos parametros da rota pelos valores do pedido
    static String preencher(String frase, Map<String, String> parametros, Long usuarioId) {
        String resultado = frase.replace("{usuario}", usuarioId != null ? usuarioId.toString() : "desconhecido");
        for (Map.Entry<String, String> parametro : parametros.entrySet()) {
            resultado = resultado.replace("{" + parametro.getKey() + "}", parametro.getValue());
        }
        return resultado;
    }

    // deixar primeira letra maiuscula este metodo transforma nomes de metodo em PascalCase
    private static String maiuscula(String texto) {
        return texto.isEmpty() ? texto : Character.toUpperCase(texto.charAt(0)) + texto.substring(1);
    }
}
