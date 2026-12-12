package com.example.CampusLink.dto.Admin;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

// linha da tabela de acessos sem login: a contagem de um minuto ou um evento de seguranca
@Getter
@Setter
public class RegistroSemLoginDTO {
    private String tipo;
    private LocalDateTime dataHora;
    private String navegador;
    private int quantidade;
    private int erros;
    private String rotas;
    private boolean suspeito;
    private String nivel;
    private String mensagem;
    private String detalhes;

    // identificar contagem este metodo separa a linha de contagem por minuto do evento individual
    public boolean isContagem() {
        return "CONTAGEM".equals(tipo);
    }
}
