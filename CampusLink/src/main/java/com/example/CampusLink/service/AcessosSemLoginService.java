// acessos sem login conta as requisicoes por ip em memoria e grava o resumo uma vez por minuto para detectar possiveis ataques de negacao de servico
package com.example.CampusLink.service;

import com.example.CampusLink.dto.Admin.AcessoSemLoginDTO;
import com.example.CampusLink.dto.Admin.RegistroSemLoginDTO;
import com.example.CampusLink.dto.Admin.RequisicaoLogDTO;
import com.example.CampusLink.repository.LogsSemLoginRepository;
import com.example.CampusLink.repository.LogsSemLoginRepository.Contagem;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

// contagem de visitantes esta classe evita uma gravacao no banco por requisicao, que seria ela mesma um alvo de ataque
@Service
public class AcessosSemLoginService {

    // acima deste numero de requisicoes em um minuto o ip fica marcado como suspeito
    static final int LIMITE_SUSPEITO = 120;
    // limites de memoria: quantos ips por minuto, eventos gravados por ip e rotas guardadas por ip
    static final int MAXIMO_IPS = 10_000;
    static final int MAXIMO_EVENTOS_POR_IP = 20;
    static final int MAXIMO_ROTAS = 20;
    static final String OUTROS_IPS = "outros";
    // enderecos do proprio computador nunca sao bloqueados, para o desenvolvedor nao se trancar fora
    private static final Set<String> LOCAIS = Set.of("127.0.0.1", "0:0:0:0:0:0:0:1", "::1");
    private static final String OUTRAS_ROTAS = "outras rotas";
    private static final Logger logger = LoggerFactory.getLogger(AcessosSemLoginService.class);

    private final LogsSemLoginRepository logs;
    private final AtomicReference<Janela> janela = new AtomicReference<>(new Janela());
    // ips bloqueados pelo administrador ficam ate a aplicacao reiniciar, sem depender do limite do minuto
    private final Set<String> bloqueadosManualmente = ConcurrentHashMap.newKeySet();

    // contadores de um minuto
    private static final class Janela {
        private final Instant inicio = Instant.now().truncatedTo(ChronoUnit.MINUTES);
        private final Map<String, Contador> ips = new ConcurrentHashMap<>();
    }

    // contadores de um ip dentro do minuto
    private static final class Contador {
        private final AtomicInteger requisicoes = new AtomicInteger();
        private final AtomicInteger erros = new AtomicInteger();
        private final AtomicInteger eventos = new AtomicInteger();
        private final Map<String, AtomicInteger> rotas = new ConcurrentHashMap<>();
        private volatile String navegador;
    }

    // receber repositorio este construtor guarda o acesso a tabela de acessos sem login
    public AcessosSemLoginService(LogsSemLoginRepository logs) {
        this.logs = logs;
    }

    // contar requisicao este metodo soma o pedido de quem nao esta logado sem tocar no banco
    public void contar(String ip, String navegador, String rota, int status) {
        Contador contador = contador(ip);
        contador.requisicoes.incrementAndGet();
        // contar erro soma respostas 4xx e 5xx, comuns em varreduras e ataques
        if (status >= 400) contador.erros.incrementAndGet();
        contador.navegador = navegador;
        // limitar rotas junta as rotas alem do limite para um robo nao encher a memoria com enderecos aleatorios
        String chave = contador.rotas.containsKey(rota) || contador.rotas.size() < MAXIMO_ROTAS ? rota : OUTRAS_ROTAS;
        contador.rotas.computeIfAbsent(chave, r -> new AtomicInteger()).incrementAndGet();
    }

    // bloquear ip recusa o pedido de quem passou do limite no minuto atual, menos o proprio computador
    public boolean bloqueado(String ip) {
        if (LOCAIS.contains(ip) || OUTROS_IPS.equals(ip)) return false;
        if (bloqueadosManualmente.contains(ip)) return true;
        Contador contador = janela.get().ips.get(ip);
        return contador != null && contador.requisicoes.get() >= LIMITE_SUSPEITO;
    }

    // carregar bloqueios le os ips salvos no banco ao iniciar; sem o banco o app sobe sem bloqueios manuais
    @PostConstruct
    public void carregarBloqueios() {
        try {
            bloqueadosManualmente.addAll(logs.listarIpsBloqueados());
        } catch (SQLException e) {
            logger.error("Não foi possível carregar os IPs bloqueados.", e);
        }
    }

    // bloquear manualmente grava no banco antes de recusar os pedidos, para a memoria nao ficar diferente do banco
    public void bloquearManualmente(String ip) throws SQLException {
        if (LOCAIS.contains(ip)) throw new IllegalArgumentException("Não é possível bloquear o próprio computador.");
        logs.bloquearIp(ip);
        bloqueadosManualmente.add(ip);
    }

    // desbloquear manualmente remove do banco e da memoria sem mexer na contagem do minuto
    public void desbloquearManualmente(String ip) throws SQLException {
        logs.desbloquearIp(ip);
        bloqueadosManualmente.remove(ip);
    }

    // listar bloqueios manuais devolve uma copia para a tela marcar os ips bloqueados
    public Set<String> ipsBloqueadosManualmente() {
        return Set.copyOf(bloqueadosManualmente);
    }

    // registrar evento este metodo grava um evento de seguranca respeitando o limite por ip a cada minuto
    public void registrarEvento(String nivel, String mensagem, RequisicaoLogDTO requisicao) {
        // descartar excesso evita que um ataque vire uma gravacao no banco por requisicao, a contagem continua valendo
        if (contador(requisicao.ip()).eventos.incrementAndGet() > MAXIMO_EVENTOS_POR_IP) return;
        // gravar evento salva o registro sem interromper a resposta quando o banco falha
        try {
            logs.gravarEvento(nivel, mensagem, requisicao);
        } catch (Exception e) {
            logger.error("Erro ao gravar evento sem login. ip={}", requisicao.ip(), e);
        }
    }

    // descarregar contagens este metodo troca o minuto atual por um novo e grava o resumo de cada ip
    @Scheduled(fixedRate = 60_000, initialDelay = 60_000)
    public void descarregar() {
        Janela anterior = janela.getAndSet(new Janela());
        List<Contagem> contagens = new ArrayList<>();
        anterior.ips.forEach((ip, contador) -> {
            int requisicoes = contador.requisicoes.get();
            // pular ip so com eventos evita linha de contagem vazia
            if (requisicoes == 0) return;
            boolean suspeito = requisicoes >= LIMITE_SUSPEITO || OUTROS_IPS.equals(ip);
            // avisar suspeito deixa o alerta tambem no console do servidor
            if (suspeito) {
                logger.warn("Possivel ataque de negacao de servico. ip={} requisicoes={} minuto={}", ip, requisicoes, anterior.inicio);
            }
            contagens.add(new Contagem(ip, contador.navegador, requisicoes, contador.erros.get(),
                    rotasMaisAcessadas(contador.rotas), suspeito));
        });
        // gravar minuto salva todas as contagens de uma vez e avisa a falha sem derrubar a aplicacao
        try {
            logs.gravarContagens(anterior.inicio, contagens);
        } catch (Exception e) {
            logger.error("Erro ao gravar contagem de acessos sem login. minuto={}", anterior.inicio, e);
        }
    }

    // gravar ao desligar este metodo salva o minuto em andamento quando a aplicacao para normalmente
    @PreDestroy
    public void aoDesligar() {
        descarregar();
    }

    // listar ips este metodo valida os filtros e devolve a pagina pedida do resumo por ip
    public Page<AcessoSemLoginDTO> listar(int pagina, String ip, LocalDate dataInicial, LocalDate dataFinal,
                                          boolean apenasSuspeitos) throws SQLException {
        // validar periodo exige data inicial antes ou igual a final
        if (dataInicial != null && dataFinal != null && dataInicial.isAfter(dataFinal)) {
            throw new IllegalArgumentException("A data inicial deve ser anterior ou igual à data final.");
        }
        int porPagina = LogsSemLoginRepository.POR_PAGINA;
        long total = logs.contarIps(ip, dataInicial, dataFinal, apenasSuspeitos);
        int ultimaPagina = (int) Math.min(Integer.MAX_VALUE, Math.max(0, (total - 1) / porPagina));
        pagina = Math.min(Math.max(0, pagina), ultimaPagina);
        return new PageImpl<>(logs.listarPorIp(pagina, ip, dataInicial, dataFinal, apenasSuspeitos),
                PageRequest.of(pagina, porPagina), total);
    }

    // listar registros do ip este metodo devolve contagens e eventos de um ip no periodo
    public List<RegistroSemLoginDTO> registrosDoIp(String ip, LocalDate dataInicial, LocalDate dataFinal) throws SQLException {
        return logs.listarRegistrosDoIp(ip, dataInicial, dataFinal);
    }

    // escolher contador este metodo usa o contador do ip ou o grupo outros quando o minuto ja tem ips demais
    private Contador contador(String ip) {
        Janela atual = janela.get();
        Contador existente = atual.ips.get(ip);
        if (existente != null) return existente;
        // limitar memoria junta os ips alem do limite, sinal de ataque distribuido
        String chave = atual.ips.size() < MAXIMO_IPS ? ip : OUTROS_IPS;
        return atual.ips.computeIfAbsent(chave, k -> new Contador());
    }

    // resumir rotas este metodo mostra as 5 rotas mais acessadas com a quantidade de cada uma
    private String rotasMaisAcessadas(Map<String, AtomicInteger> rotas) {
        return rotas.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getValue().get(), a.getValue().get()))
                .limit(5)
                .map(rota -> rota.getKey() + " (" + rota.getValue().get() + ")")
                .collect(Collectors.joining(", "));
    }
}
