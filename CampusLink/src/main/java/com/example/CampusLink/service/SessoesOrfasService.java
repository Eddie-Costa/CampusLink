// sessoes orfas fecha os registros de sessao que ficaram abertos quando a aplicacao parou sem avisar
package com.example.CampusLink.service;

import com.example.CampusLink.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

// fechamento automatico esta classe roda logo apos a aplicacao subir e depois a cada 10 minutos
// quando o servidor reinicia (deploy ou hibernacao do render) as sessoes em memoria somem sem chamar o encerramento
@Service
public class SessoesOrfasService {

    private static final Logger logger = LoggerFactory.getLogger(SessoesOrfasService.class);
    private final UsuarioRepository usuarios;

    // receber repositorio este construtor guarda o acesso ao historico das sessoes
    public SessoesOrfasService(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    // fechar sessoes perdidas este metodo encerra as sessoes sem atividade alem do tempo maximo de expiracao
    @Scheduled(initialDelay = 60_000, fixedDelay = 600_000)
    public void encerrarOrfas() {
        // fechar sessoes avisa a quantidade e registra a falha sem derrubar a aplicacao
        try {
            int encerradas = usuarios.encerrarSessoesOrfas();
            if (encerradas > 0) logger.info("Sessoes interrompidas encerradas. quantidade={}", encerradas);
        } catch (Exception e) {
            logger.error("Erro ao encerrar sessoes interrompidas.", e);
        }
    }
}
