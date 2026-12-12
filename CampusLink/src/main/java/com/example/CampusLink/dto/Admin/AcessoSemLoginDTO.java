package com.example.CampusLink.dto.Admin;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

// resumo dos acessos sem login de um ip no periodo consultado
@Getter
@Setter
public class AcessoSemLoginDTO {
    private String ip;
    private String navegador;
    private long requisicoes;
    private long erros;
    private long eventos;
    private long minutosSuspeitos;
    private LocalDateTime primeiro;
    private LocalDateTime ultimo;

    // identificar ip suspeito este metodo considera suspeito o ip que passou do limite em pelo menos um minuto
    public boolean isSuspeito() {
        return minutosSuspeitos > 0;
    }
}
