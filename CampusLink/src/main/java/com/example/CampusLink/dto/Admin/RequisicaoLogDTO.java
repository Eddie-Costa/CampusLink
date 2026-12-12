package com.example.CampusLink.dto.Admin;

// dados de uma requisicao gravados em colunas proprias do log de auditoria
public record RequisicaoLogDTO(String ip, String navegador, String metodo, String rota, Integer status, String perfil) {
}
