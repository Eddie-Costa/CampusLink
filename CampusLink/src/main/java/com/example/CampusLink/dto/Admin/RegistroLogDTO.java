package com.example.CampusLink.dto.Admin;

import lombok.Getter;
import lombok.Setter;

import java.util.LinkedHashMap;
import java.util.Map;

// evento separado do historico para mostrar cada ocorrencia da sessao em um cartao proprio
@Getter
@Setter
public class RegistroLogDTO {
    private String horario;
    private String nivel;
    private String origem;
    private String mensagem;
    private String excecao;
    private boolean oculto;
    private Map<String, String> detalhes = new LinkedHashMap<>();

    // rotulo do nivel este metodo traduz o nivel tecnico para o texto mostrado ao administrador
    public String getNivelRotulo() {
        if (nivel == null) return "Registro";
        return switch (nivel) {
            case "ERROR" -> "Erro";
            case "WARN" -> "Alerta";
            case "INFO" -> "Info";
            default -> "Depuração";
        };
    }

    // classe do nivel este metodo escolhe a cor do selo e da borda do cartao
    public String getNivelClasse() {
        if (nivel == null) return "secondary";
        return switch (nivel) {
            case "ERROR" -> "danger";
            case "WARN" -> "warning";
            case "INFO" -> "info";
            default -> "secondary";
        };
    }
}
