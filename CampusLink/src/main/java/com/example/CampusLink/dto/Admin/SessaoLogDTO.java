package com.example.CampusLink.dto.Admin;

import lombok.Getter;
import lombok.Setter;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

// dados de consulta do historico sem alterar a sessao armazenada
@Getter
@Setter
public class SessaoLogDTO {
    private UUID sessaoLogId;
    private Long usuarioId;
    private String nomeUsuario;
    private LocalDateTime inicio;
    private LocalDateTime fim;
    private String logCompleto;
    private LocalDateTime ultimaAtividade;
    private List<RegistroLogDTO> registros = List.of();

    private String status;

    // identificar sessao ativa este metodo considera ativa a sessao que ainda nao tem horario de encerramento
    public boolean isAtiva() {
        return fim == null;
    }

    // explicar encerramento este metodo traduz o status gravado para o motivo mostrado ao administrador
    public String getMotivo() {
        if (fim == null) return "Em andamento";
        if (status == null) return "Encerrada";
        return switch (status) {
            case "EXPIRADA" -> "Expirou por inatividade";
            case "INTERROMPIDA" -> "Interrompida (aplicação reiniciada)";
            default -> "Encerrada (saída ou desconexão)";
        };
    }

    // calcular duracao este metodo mostra o tempo da sessao em horas minutos e segundos
    public String getDuracao() {
        // avisar duracao desconhecida quando falta inicio ou fim ou o fim veio antes do inicio
        if (inicio == null || fim == null || fim.isBefore(inicio)) return "Não disponível";
        long segundos = Duration.between(inicio, fim).getSeconds();
        return String.format("%dh %02dmin %02ds", segundos / 3600, (segundos % 3600) / 60, segundos % 60);
    }
}
