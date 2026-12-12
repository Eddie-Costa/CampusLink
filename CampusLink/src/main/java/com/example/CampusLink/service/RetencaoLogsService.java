// retencao dos logs mantem os registros de acesso por 6 meses e apaga o que passou desse prazo
package com.example.CampusLink.service;

import com.example.CampusLink.repository.LogsSemLoginRepository;
import com.example.CampusLink.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZonedDateTime;

// limpeza diaria esta classe cumpre o prazo de 6 meses do marco civil da internet (art. 15) sem guardar dados alem do necessario (lgpd)
@Service
public class RetencaoLogsService {

    static final int MESES_DE_RETENCAO = 6;
    private static final Logger logger = LoggerFactory.getLogger(RetencaoLogsService.class);
    private final UsuarioRepository usuarios;
    private final LogsSemLoginRepository semLogin;

    // receber repositorios este construtor guarda o historico das sessoes e os acessos sem login
    public RetencaoLogsService(UsuarioRepository usuarios, LogsSemLoginRepository semLogin) {
        this.usuarios = usuarios;
        this.semLogin = semLogin;
    }

    // aplicar retencao este metodo roda todo dia as 3h de brasilia e registra quantos logs foram apagados
    @Scheduled(cron = "0 0 3 * * *", zone = "America/Sao_Paulo")
    public void aplicarRetencao() {
        Instant limite = ZonedDateTime.now(UsuarioRepository.FUSO_LOGS).minusMonths(MESES_DE_RETENCAO).toInstant();
        // apagar logs vencidos registra o resultado e avisa a falha sem derrubar a aplicacao
        try {
            int[] apagados = usuarios.apagarLogsAntigos(limite);
            int semLoginApagados = semLogin.apagarAntigos(limite);
            String mensagem = "Retencao de logs aplicada. limite=" + limite + " eventos=" + apagados[0] + " sessoes=" + apagados[1]
                    + " semLogin=" + semLoginApagados;
            logger.info(mensagem);
            usuarios.InserirLogsNoBD(null, "INFO", RetencaoLogsService.class.getName(), "aplicarRetencao", null, mensagem, null, null);
        } catch (Exception e) {
            logger.error("Erro ao aplicar a retencao de logs. limite={}", limite, e);
        }
    }
}
