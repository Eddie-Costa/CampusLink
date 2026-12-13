// verificacao dos acessos sem login confere a contagem por ip a marcacao de suspeitos e os limites contra excesso de gravacao
package com.example.CampusLink.service;

import com.example.CampusLink.dto.Admin.RequisicaoLogDTO;
import com.example.CampusLink.repository.LogsSemLoginRepository;
import com.example.CampusLink.repository.LogsSemLoginRepository.Contagem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// testes da contagem de visitantes esta classe usa um repositorio simulado para conferir o que seria gravado
class AcessosSemLoginServiceTests {

    private LogsSemLoginRepository logs;
    private AcessosSemLoginService acessos;

    // preparar contador este metodo cria o servico com um repositorio simulado antes de cada cenario
    @BeforeEach
    void preparar() {
        logs = mock(LogsSemLoginRepository.class);
        acessos = new AcessosSemLoginService(logs);
    }

    // testar contagem este teste confere que os pedidos do minuto viram uma linha por ip com erros e rotas
    @Test
    void agrupaPedidosDoMinutoEmUmaLinhaPorIp() throws Exception {
        // preparar
        acessos.contar("10.0.0.1", "Mozilla", "/login", 200);
        acessos.contar("10.0.0.1", "Mozilla", "/login", 200);
        acessos.contar("10.0.0.1", "Mozilla", "/inexistente", 404);
        acessos.contar("10.0.0.2", "curl", "/", 200);

        // executar
        acessos.descarregar();

        // verificar
        Map<String, Contagem> porIp = contagensGravadas();
        assertEquals(2, porIp.size());
        Contagem primeiro = porIp.get("10.0.0.1");
        assertEquals(3, primeiro.quantidade());
        assertEquals(1, primeiro.erros());
        assertEquals("/login (2), /inexistente (1)", primeiro.rotas());
        assertFalse(primeiro.suspeito());
        assertEquals(1, porIp.get("10.0.0.2").quantidade());
    }

    // testar suspeito este teste confere que o ip que chega ao limite de requisicoes no minuto fica marcado
    @Test
    void ipNoLimiteDeRequisicoesFicaSuspeito() throws Exception {
        // preparar
        for (int i = 0; i < AcessosSemLoginService.LIMITE_SUSPEITO; i++) acessos.contar("10.0.0.9", "robo", "/login", 200);
        acessos.contar("10.0.0.1", "Mozilla", "/login", 200);

        // executar
        acessos.descarregar();

        // verificar
        Map<String, Contagem> porIp = contagensGravadas();
        assertTrue(porIp.get("10.0.0.9").suspeito());
        assertFalse(porIp.get("10.0.0.1").suspeito());
    }

    // testar bloqueio este teste confere que o ip do limite fica bloqueado, menos o localhost
    @Test
    void ipNoLimiteFicaBloqueadoExcetoLocalhost() {
        // preparar
        for (int i = 0; i < AcessosSemLoginService.LIMITE_SUSPEITO; i++) {
            acessos.contar("10.0.0.9", "robo", "/login", 200);
            acessos.contar("127.0.0.1", "dev", "/login", 200);
        }

        // verificar
        assertTrue(acessos.bloqueado("10.0.0.9"));
        assertFalse(acessos.bloqueado("127.0.0.1"));
        assertFalse(acessos.bloqueado("::1"));
        assertFalse(acessos.bloqueado("10.0.0.1"));
    }

    // testar bloqueio manual este teste confere que o bloqueio vale sem limite de pedidos e some ao desbloquear
    @Test
    void bloqueioManualValeAteDesbloquearExcetoLocalhost() throws Exception {
        // executar
        acessos.bloquearManualmente("10.0.0.5");

        // verificar
        assertTrue(acessos.bloqueado("10.0.0.5"));
        assertTrue(acessos.ipsBloqueadosManualmente().contains("10.0.0.5"));
        verify(logs).bloquearIp("10.0.0.5");
        assertThrows(IllegalArgumentException.class, () -> acessos.bloquearManualmente("127.0.0.1"));

        // executar
        acessos.desbloquearManualmente("10.0.0.5");

        // verificar
        assertFalse(acessos.bloqueado("10.0.0.5"));
        assertTrue(acessos.ipsBloqueadosManualmente().isEmpty());
        verify(logs).desbloquearIp("10.0.0.5");
    }

    // testar carregamento este teste confere que os bloqueios salvos no banco voltam ao iniciar a aplicacao
    @Test
    void bloqueiosSalvosNoBancoVoltamAoIniciar() throws Exception {
        when(logs.listarIpsBloqueados()).thenReturn(List.of("10.0.0.8"));

        acessos.carregarBloqueios();

        assertTrue(acessos.bloqueado("10.0.0.8"));
    }

    // testar falha do banco este teste confere que sem gravar no banco o ip nao fica bloqueado so na memoria
    @Test
    void falhaAoGravarBloqueioNaoAlteraAMemoria() throws Exception {
        doThrow(new SQLException("falha simulada")).when(logs).bloquearIp("10.0.0.6");

        assertThrows(SQLException.class, () -> acessos.bloquearManualmente("10.0.0.6"));
        assertFalse(acessos.bloqueado("10.0.0.6"));
    }

    // testar novo minuto este teste confere que depois de gravar a contagem recomeca do zero
    @Test
    void contagemRecomecaAposGravarOMinuto() throws Exception {
        // preparar
        acessos.contar("10.0.0.1", "Mozilla", "/login", 200);
        acessos.descarregar();
        reset(logs);

        // executar
        acessos.descarregar();

        // verificar
        assertTrue(contagensGravadas().isEmpty());
    }

    // testar limite de eventos este teste confere que um ataque nao vira uma gravacao no banco por requisicao
    @Test
    void gravaNoMaximoVinteEventosPorIpNoMinuto() throws Exception {
        // preparar
        int tentativas = AcessosSemLoginService.MAXIMO_EVENTOS_POR_IP + 5;
        RequisicaoLogDTO login = new RequisicaoLogDTO("10.0.0.9", "robo", "POST", "/login", 302, null);

        // executar
        for (int i = 0; i < tentativas; i++) acessos.registrarEvento("WARN", "POST /login respondeu 302", login);

        // verificar
        verify(logs, times(AcessosSemLoginService.MAXIMO_EVENTOS_POR_IP)).gravarEvento("WARN", "POST /login respondeu 302", login);
    }

    // testar limite de memoria este teste confere que ips alem do limite sao somados no grupo outros e marcados como suspeitos
    @Test
    void ipsAlemDoLimiteDeMemoriaViramOutrosSuspeito() throws Exception {
        // preparar
        for (int i = 0; i < AcessosSemLoginService.MAXIMO_IPS; i++) acessos.contar("ip-" + i, null, "/", 200);
        acessos.contar("ip-extra-1", null, "/", 200);
        acessos.contar("ip-extra-2", null, "/", 200);

        // executar
        acessos.descarregar();

        // verificar
        Map<String, Contagem> porIp = contagensGravadas();
        assertEquals(AcessosSemLoginService.MAXIMO_IPS + 1, porIp.size());
        Contagem outros = porIp.get(AcessosSemLoginService.OUTROS_IPS);
        assertEquals(2, outros.quantidade());
        assertTrue(outros.suspeito());
    }

    // testar falha do banco este teste confere que uma falha ao gravar nao derruba a rotina
    @Test
    void falhaAoGravarNaoInterrompeARotina() throws Exception {
        // preparar
        acessos.contar("10.0.0.1", "Mozilla", "/login", 200);
        doThrow(new SQLException("banco fora")).when(logs).gravarContagens(any(), anyList());
        doThrow(new SQLException("banco fora")).when(logs).gravarEvento(any(), any(), any());

        // executar e verificar
        assertDoesNotThrow(() -> acessos.descarregar());
        assertDoesNotThrow(() -> acessos.registrarEvento("WARN", "x", new RequisicaoLogDTO("10.0.0.1", "Mozilla", "GET", "/", 500, null)));
    }

    // testar filtro de periodo este teste confere que a data inicial depois da final e recusada
    @Test
    void recusaPeriodoInvertido() {
        // executar e verificar
        assertThrows(IllegalArgumentException.class,
                () -> acessos.listar(0, "", LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 1), false));
        verifyNoInteractions(logs);
    }

    // ler contagens gravadas este metodo devolve a ultima lista enviada ao banco organizada por ip
    @SuppressWarnings("unchecked")
    private Map<String, Contagem> contagensGravadas() throws Exception {
        ArgumentCaptor<List<Contagem>> lista = ArgumentCaptor.forClass(List.class);
        verify(logs).gravarContagens(any(), lista.capture());
        return lista.getValue().stream().collect(Collectors.toMap(Contagem::ip, Function.identity()));
    }
}
