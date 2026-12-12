package com.example.CampusLink.dto.Admin;

// linha de auditoria pronta para gravar: nivel classe operacao frase dados extras erro e dados do pedido
public record AuditoriaLogDTO(String nivel, String classe, String operacao, String mensagem, String detalhes,
                              String excecao, RequisicaoLogDTO requisicao) {
}
