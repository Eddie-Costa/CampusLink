// verificacao do historico administrativo exercita o ciclo de acesso em tabelas temporarias
package com.example.CampusLink.dao;

import com.example.CampusLink.config.SessaoLogFilter;
import com.example.CampusLink.config.SessaoLogListener;
import com.example.CampusLink.controller.Geral.LogoutController;
import com.example.CampusLink.controller.Geral.VerificarController;
import com.example.CampusLink.controller.Usuarios.Admin.AdminUsuariosController;
import com.example.CampusLink.controller.Usuarios.Admin.loginAdminController;
import com.example.CampusLink.dto.Admin.loginAdminDTO;
import com.example.CampusLink.dto.FinalidadeCodigoEmail;
import com.example.CampusLink.dto.Admin.usuarioAdminDTO;
import com.example.CampusLink.dto.Admin.RequisicaoLogDTO;
import com.example.CampusLink.dto.Admin.AuditoriaLogDTO;
import com.example.CampusLink.config.ContextoRequisicao;
import com.example.CampusLink.repository.AdminUsuarioRepository;
import com.example.CampusLink.repository.LogsSemLoginRepository;
import com.example.CampusLink.repository.UsuarioRepository;
import com.example.CampusLink.service.AcessosSemLoginService;
import com.example.CampusLink.service.AuditoriaService;
import com.example.CampusLink.service.LoginAttemptService;
import com.example.CampusLink.service.TwoFactorService;
import com.example.CampusLink.service.emailService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpSessionEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import javax.sql.DataSource;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// testes das sessoes administrativas esta classe confere login acoes erros saida e consolidacao
@SpringBootTest(classes = AdminSessaoLogTests.BancoTeste.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
class AdminSessaoLogTests {
    // conexao de teste do historico esta classe fornece o acesso ao banco usado nos cenarios isolados
    @Configuration(proxyBeanMethods = false)
    static class BancoTeste {
        // preparar conexao do teste de historico este metodo usa o endereco configurado para acessar o banco
        @Bean
        DataSource dataSource(@Value("${spring.datasource.url}") String url) {
            return new DriverManagerDataSource(url);
        }
    }

    private static final String EMAIL = "admin-auditoria@example.com";
    private static final String SENHA = "SenhaTeste1!";
    @Autowired DataSource dataSource;
    private Connection conn;
    private UsuarioRepository usuarios;
    private LogsSemLoginRepository semLogin;
    private SessaoLogListener listener;
    private MockHttpSession session;
    private final LoginAttemptService tentativas = new LoginAttemptService();

    // preparar historico isolado este metodo cria tabelas temporarias e direciona as gravacoes do teste para elas
    @BeforeEach
    void preparar() throws Exception {
        MDC.clear();
        tentativas.loginSucesso(EMAIL);
        conn = dataSource.getConnection();
        conn.setAutoCommit(true);

        for (String tabela : new String[]{"LOGS_SESSOES", "LOGS_EVENTOS"}) {
            sql("CREATE TEMP TABLE \"" + tabela + "\" (LIKE public.\"" + tabela
                    + "\" INCLUDING DEFAULTS INCLUDING CONSTRAINTS INCLUDING IDENTITY INCLUDING INDEXES)");

            // preparar sequencias de teste consulta as colunas que usam numeracao automatica
            try (var stmt = conn.prepareStatement("""
                    SELECT column_name FROM information_schema.columns
                    WHERE table_schema = 'public' AND table_name = ? AND column_default LIKE 'nextval(%'
                    """)) {
                stmt.setString(1, tabela);
                // criar sequencias temporarias monta contadores isolados para as tabelas do teste
                try (var rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        String coluna = rs.getString(1).replace("\"", "\"\"");
                        String sequencia = "teste_" + tabela + "_" + coluna;
                        sql("CREATE TEMP SEQUENCE \"" + sequencia + "\"");
                        sql("ALTER TABLE pg_temp.\"" + tabela + "\" ALTER COLUMN \"" + coluna
                                + "\" SET DEFAULT nextval('pg_temp.\"" + sequencia + "\"'::regclass)");
                    }
                }
            }
        }
        // coluna e tabela novas do script 06 criadas aqui para o teste nao depender da migracao no banco
        sql("ALTER TABLE pg_temp.\"LOGS_SESSOES\" ADD COLUMN IF NOT EXISTS ultima_atividade timestamp with time zone");
        // colunas do script 07
        sql("""
                ALTER TABLE pg_temp."LOGS_EVENTOS" ADD COLUMN IF NOT EXISTS ip varchar(64), ADD COLUMN IF NOT EXISTS metodo varchar(10),
                    ADD COLUMN IF NOT EXISTS rota varchar(200), ADD COLUMN IF NOT EXISTS status integer,
                    ADD COLUMN IF NOT EXISTS navegador varchar(300), ADD COLUMN IF NOT EXISTS perfil varchar(20)
                """);
        sql("""
                CREATE TEMP TABLE "LOGS_SEM_LOGIN" (id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
                    tipo varchar(8) NOT NULL, data_hora timestamptz DEFAULT CURRENT_TIMESTAMP NOT NULL, ip varchar(64) NOT NULL,
                    navegador varchar(300), quantidade integer DEFAULT 1 NOT NULL, erros integer DEFAULT 0 NOT NULL, rotas text,
                    suspeito boolean DEFAULT false NOT NULL, nivel varchar(5), mensagem text, detalhes jsonb,
                    metodo varchar(10), rota varchar(200), status integer)
                """);
        sql("CREATE TEMP TABLE \"USUARIOS\" (id integer PRIMARY KEY, email text NOT NULL, nome text)");
        sql("INSERT INTO pg_temp.\"USUARIOS\" VALUES (41, '" + EMAIL + "', 'Maria Administradora')");

        Connection isolada = (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                    // preservar conexao de teste impede que o repositorio feche a conexao compartilhada
                    if (method.getName().equals("close")) return null;
                    // isolar consultas de teste troca a tabela publica pela tabela temporaria na consulta
                    if (method.getName().equals("prepareStatement")) {
                        args[0] = ((String) args[0]).replace("public.", "pg_temp.");
                    }
                    // executar consulta do teste repassa a chamada e preserva a causa de uma falha
                    try {
                        return method.invoke(conn, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        DataSource temporario = mock(DataSource.class);
        when(temporario.getConnection()).thenReturn(isolada);
        usuarios = spy(new UsuarioRepository());
        ReflectionTestUtils.setField(usuarios, "dataSource", temporario);
        // gravar logs na hora deixa o teste ler o banco logo depois, sem esperar a fila
        ReflectionTestUtils.setField(usuarios, "gravadorDeLogs", (java.util.concurrent.Executor) Runnable::run);
        semLogin = new LogsSemLoginRepository(temporario);
        listener = new SessaoLogListener(usuarios);

        session = new MockHttpSession() // sessao simulada com aviso esta classe notifica o encerramento antes de invalidar o acesso de teste
        {
            // simular encerramento de sessao este metodo notifica o registro de historico antes de invalidar a sessao de teste
            @Override
            public void invalidate() {
                listener.sessionDestroyed(new HttpSessionEvent(this));
                super.invalidate();
            }
        };
        listener.sessionCreated(new HttpSessionEvent(session));
    }

    // limpar historico temporario este metodo desfaz gravacoes pendentes remove tabelas temporarias e fecha a conexao
    @AfterEach
    void limpar() throws Exception {
        MDC.clear();
        tentativas.loginSucesso(EMAIL);
        new TwoFactorService().limparCodigo(EMAIL);
        // limpar dados do teste inicia a limpeza quando existe uma conexao
        if (conn != null) {
            // encerrar teste de sessao descarta os dados temporarios e garante o fechamento da conexao
            try {
                // desfazer transacao do teste cancela uma transacao ainda aberta
                if (!conn.getAutoCommit()) conn.rollback();
                conn.setAutoCommit(true);
                sql("DISCARD TEMP");
            } finally {
                conn.close();
            }
        }
    }

    // testar historico completo do administrador este teste confere login acao erro logout e mensagem posterior
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void loginAcaoErroELogoutDoAdminGeramHistoricoCompleto(boolean doisFatores) throws Exception {
        autenticar(doisFatores);
        UUID sessaoId = (UUID) session.getAttribute("sessaoLogId");
        AdminUsuarioRepository adminRepository = mock(AdminUsuarioRepository.class);
        usuarioAdminDTO administrador = new usuarioAdminDTO();
        administrador.setIdUsuario(41L);
        administrador.setPerfil("Administrador");
        administrador.setStatus(true);
        when(adminRepository.buscarAdministradorPorEmail(EMAIL)).thenReturn(administrador);
        AdminUsuariosController controller = new AdminUsuariosController(adminRepository, usuarios);
        when(adminRepository.atualizarStatusUsuario(77L, false, EMAIL)).thenReturn(true);
        requisicao("/admin/usuarios/77/desativar", () -> {
            assertEquals(EMAIL, MDC.get("admin"));
            controller.desativarUsuario(77L, session, new RedirectAttributesModelMap());
        });
        when(adminRepository.atualizarStatusUsuario(77L, true, EMAIL)).thenThrow(new SQLException("falha simulada de ativação"));
        requisicao("/admin/usuarios/77/ativar", () -> controller.ativarUsuario(77L, session, new RedirectAttributesModelMap()));

        LogoutController logout = new LogoutController();
        ReflectionTestUtils.setField(logout, "auditoria", auditoriaReal());
        requisicao("/logout", () -> logout.logout(session));
        assertTrue(session.isInvalid());
        String historico = historicoEncerrado(sessaoId);
        assertTrue(historico.contains("concluído para o usuário id 41"));
        assertTrue(historico.contains("\"doisFatores\": " + doisFatores));
        assertTrue(historico.contains("Usuário desativado pelo administrador. usuarioId=77"));
        assertTrue(historico.contains("[ERROR]"));
        assertTrue(historico.contains("java.sql.SQLException: falha simulada de ativação"));
        assertTrue(historico.contains("Logout do usuário id 41"));
        assertFalse(historico.contains(EMAIL));
        assertTrue(historico.contains("Historico consolidado"));
        assertFalse(historico.contains(SENHA));
        verificarTodosEventosNoHistorico(sessaoId, historico);


        usuarios.InserirLogsNoBD(sessaoId, "INFO", "emailService", "enviarCodigo", null,
                "Envio assíncrono concluído após logout", null, null);
        assertTrue(historicoEncerrado(sessaoId).contains("Envio assíncrono concluído após logout"));
    }

    // testar expiracao administrativa este teste confere a consolidacao da sessao sem contexto de pedido ativo
    @Test
    void timeoutDoAdminConsolidaSessaoSemMdcAtivo() throws Exception {
        autenticar(false);
        UUID sessaoId = (UUID) session.getAttribute("sessaoLogId");
        assertNull(MDC.get("sessaoLogId"));
        session.invalidate();
        String historico = historicoEncerrado(sessaoId);
        assertTrue(historico.contains("Login de administrador concluído para o usuário id 41"));
        verificarTodosEventosNoHistorico(sessaoId, historico);
    }

    @Test
    void consultaSomenteSessoesEncerradasEConsolidadasComDetalhes() throws Exception {
        UUID ativa = UUID.randomUUID();
        usuarios.InserirLogsNoBD(ativa, "INFO", "Teste", "consulta", null, "Sessão ainda ativa", null, null);
        assertNull(usuarios.buscarSessaoEncerrada(ativa));
        assertEquals(0, usuarios.contarSessoesEncerradas("", null, null, null, null, null));

        UUID encerrada = criarSessaoEncerrada("2026-11-12T03:00:00Z", "2026-11-12T03:30:00Z");
        var lista = usuarios.listarSessoesEncerradas(0, "", null, null, null, null, null);
        assertEquals(1, lista.size());
        assertEquals(encerrada, lista.getFirst().getSessaoLogId());
        assertNull(lista.getFirst().getLogCompleto());
        var detalhe = usuarios.buscarSessaoEncerrada(encerrada);
        assertEquals("Maria Administradora", detalhe.getNomeUsuario());
        assertEquals(41L, detalhe.getUsuarioId());
        assertEquals(0, detalhe.getInicio().getHour());
        assertEquals("0h 30min 00s", detalhe.getDuracao());
        assertTrue(detalhe.getLogCompleto().contains("Historico consolidado"));

        sql("UPDATE pg_temp.\"LOGS_SESSOES\" SET historico_gerado_em = NULL WHERE sessao_log_id = '" + encerrada + "'");
        assertNull(usuarios.buscarSessaoEncerrada(encerrada));
    }

    // testar tempo real este teste confere que a sessao aberta aparece com dono e log montado na hora e a encerrada nao
    @Test
    void sessaoAtivaApareceEmTempoRealComDonoELogMontadoNaHora() throws Exception {
        UUID ativa = UUID.randomUUID();
        usuarios.InserirLogsNoBD(ativa, "INFO", "Teste", "consulta", null, "Acao durante a sessao", null, null);
        assertEquals(41L, usuarios.vincularUsuarioSessaoLog(ativa, EMAIL));
        UUID encerrada = criarSessaoEncerrada("2026-11-12T03:00:00Z", "2026-11-12T03:30:00Z");

        var ativas = usuarios.listarSessoesAtivas();
        var detalhe = usuarios.buscarSessaoAtiva(ativa);

        assertEquals(1, ativas.size());
        assertEquals(ativa, ativas.getFirst().getSessaoLogId());
        assertEquals("Maria Administradora", ativas.getFirst().getNomeUsuario());
        assertNotNull(ativas.getFirst().getUltimaAtividade());
        assertTrue(ativas.getFirst().isAtiva());
        assertTrue(detalhe.getLogCompleto().contains("Acao durante a sessao"));
        assertNull(usuarios.buscarSessaoAtiva(encerrada));
    }

    // testar sessao abandonada este teste confere que a sessao sem atividade por mais de 15 minutos sai da lista de ativas
    @Test
    void sessaoSemAtividadeNosUltimos15MinutosNaoApareceComoAtiva() throws Exception {
        UUID abandonada = UUID.randomUUID();
        usuarios.InserirLogsNoBD(abandonada, "INFO", "Teste", "consulta", null, "Ultima acao", null, null);
        sql("UPDATE pg_temp.\"LOGS_EVENTOS\" SET data_hora = now() - interval '16 minutes' WHERE sessao_log_id = '" + abandonada + "'");

        var ativas = usuarios.listarSessoesAtivas();

        assertTrue(ativas.isEmpty());
        assertNull(usuarios.buscarSessaoAtiva(abandonada));
    }

    // testar visitante sem eventos este teste confere que a sessao de quem so abriu a pagina nao vira registro vazio
    @Test
    void sessaoDeVisitanteSemEventosNaoEGravada() throws Exception {
        // preparar
        UUID visitante = UUID.randomUUID();

        // executar
        usuarios.finalizarSessaoLog(visitante, Instant.now().minusSeconds(1800), Instant.now(), null, true);

        // verificar
        assertEquals(0, contar("LOGS_SESSOES", visitante));
        assertEquals(0, contar("LOGS_EVENTOS", visitante));
    }

    // testar expiracao este teste confere que a sessao vencida por inatividade fica com status e motivo proprios
    @Test
    void sessaoExpiradaGravaStatusEMotivo() throws Exception {
        // preparar
        UUID id = UUID.randomUUID();
        usuarios.InserirLogsNoBD(id, "INFO", "Teste", "consulta", null, "Consulta de turma", null, null);

        // executar
        usuarios.finalizarSessaoLog(id, Instant.parse("2026-12-12T13:00:00Z"), Instant.parse("2026-12-12T13:20:00Z"), EMAIL, true);

        // verificar
        var detalhe = usuarios.buscarSessaoEncerrada(id);
        assertEquals("EXPIRADA", detalhe.getStatus());
        assertEquals("Expirou por inatividade", detalhe.getMotivo());
        assertTrue(detalhe.getLogCompleto().contains("Sessao expirada por inatividade"));
    }

    // testar sessao orfa este teste confere que a sessao perdida num reinicio e fechada no horario da ultima atividade
    @Test
    void sessaoPerdidaNoReinicioEInterrompidaNaUltimaAtividade() throws Exception {
        // preparar
        UUID perdida = UUID.randomUUID();
        UUID viva = UUID.randomUUID();
        usuarios.InserirLogsNoBD(perdida, "INFO", "Teste", "consulta", null, "Ultima acao antes do reinicio", null, null);
        usuarios.InserirLogsNoBD(viva, "INFO", "Teste", "consulta", null, "Acao recente", null, null);
        sql("UPDATE pg_temp.\"LOGS_EVENTOS\" SET data_hora = now() - interval '50 minutes' WHERE sessao_log_id = '" + perdida + "'");
        sql("UPDATE pg_temp.\"LOGS_SESSOES\" SET inicio = now() - interval '2 hours', ultima_atividade = now() - interval '40 minutes' WHERE sessao_log_id = '" + perdida + "'");

        // executar
        int encerradas = usuarios.encerrarSessoesOrfas();

        // verificar
        assertEquals(1, encerradas);
        var detalhe = usuarios.buscarSessaoEncerrada(perdida);
        assertEquals("INTERROMPIDA", detalhe.getStatus());
        assertTrue(detalhe.getLogCompleto().contains("Sessao interrompida sem encerramento"));
        try (var stmt = conn.createStatement(); var rs = stmt.executeQuery("SELECT fim = ultima_atividade FROM pg_temp.\"LOGS_SESSOES\" WHERE sessao_log_id = '" + perdida + "'")) {
            assertTrue(rs.next() && rs.getBoolean(1), "O fim deve ser o horario da ultima atividade");
        }
        assertNull(usuarios.buscarSessaoEncerrada(viva));
        assertEquals(0, usuarios.encerrarSessoesOrfas());
    }

    // testar navegacao sem eventos este teste confere que quem so abre paginas continua aparecendo como ativo
    @Test
    void sessaoQueSoNavegaContinuaAtivaPelaUltimaAtividade() throws Exception {
        // preparar
        UUID navegando = UUID.randomUUID();
        usuarios.InserirLogsNoBD(navegando, "INFO", "Teste", "login", null, "Login concluido", null, null);
        sql("UPDATE pg_temp.\"LOGS_EVENTOS\" SET data_hora = now() - interval '20 minutes' WHERE sessao_log_id = '" + navegando + "'");

        // executar
        usuarios.marcarAtividadeSessaoLog(navegando);

        // verificar
        assertEquals(1, usuarios.listarSessoesAtivas().size());
        assertEquals(0, usuarios.encerrarSessoesOrfas());
    }

    // testar acessos sem login este teste confere o resumo por ip com suspeitos primeiro e o prazo de guarda
    @Test
    void acessosSemLoginSomamPorIpComSuspeitosPrimeiroEVencemPelaRetencao() throws Exception {
        // preparar
        Instant minuto = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
        semLogin.gravarContagens(minuto, java.util.List.of(
                new LogsSemLoginRepository.Contagem("10.0.0.1", "Mozilla", 30, 2, "/login (30)", false),
                new LogsSemLoginRepository.Contagem("10.0.0.9", "robo", 500, 400, "/login (500)", true)));
        semLogin.gravarContagens(minuto.minusSeconds(60), java.util.List.of(
                new LogsSemLoginRepository.Contagem("10.0.0.1", "Mozilla", 10, 0, "/ (10)", false)));
        semLogin.gravarEvento("WARN", "POST /login respondeu 302 de maria@example.com",
                new RequisicaoLogDTO("10.0.0.1", "Mozilla", "POST", "/login", 302, null));
        sql("INSERT INTO pg_temp.\"LOGS_SEM_LOGIN\" (tipo, data_hora, ip, quantidade) VALUES ('CONTAGEM', now() - interval '7 months', '10.0.0.5', 3)");

        // executar
        var ips = semLogin.listarPorIp(0, "", null, null, false);
        var suspeitos = semLogin.listarPorIp(0, "", null, null, true);
        var registros = semLogin.listarRegistrosDoIp("10.0.0.1", null, null);
        int apagados = semLogin.apagarAntigos(Instant.now().minus(java.time.Duration.ofDays(183)));

        // verificar
        assertEquals("10.0.0.9", ips.getFirst().getIp());
        assertTrue(ips.getFirst().isSuspeito());
        var normal = ips.stream().filter(ip -> ip.getIp().equals("10.0.0.1")).findFirst().orElseThrow();
        assertEquals(40, normal.getRequisicoes());
        assertEquals(1, normal.getEventos());
        assertEquals(1, suspeitos.size());
        assertEquals(3, registros.size());
        assertTrue(registros.stream().anyMatch(r -> !r.isContagem() && r.getMensagem().contains("ma***@example.com")));
        assertEquals(1, apagados);
        assertEquals(2, semLogin.contarIps("", null, null, false));
    }

    // testar colunas de auditoria este teste confere a gravacao em colunas o texto da tela e a busca das sessoes pelo ip
    @Test
    void auditoriaGravaEmColunasMostraNosDetalhesEPermiteBuscarSessaoPeloIp() throws Exception {
        // preparar
        UUID id = UUID.randomUUID();
        UUID outra = criarSessaoEncerrada("2026-12-12T13:00:00Z", "2026-12-12T13:10:00Z");
        usuarios.inserirAuditoria(id, new AuditoriaLogDTO("INFO", "AdminTurmasController", "CriarTurma", "Turma criada pelo usuário id 41",
                null, null, new RequisicaoLogDTO("200.10.20.30", "Mozilla/5.0", "POST", "/turmas", 302, "admin")));

        // executar
        usuarios.finalizarSessaoLog(id, Instant.parse("2026-12-12T14:00:00Z"), Instant.parse("2026-12-12T14:30:00Z"), EMAIL);

        // verificar
        try (var stmt = conn.createStatement(); var rs = stmt.executeQuery(
                "SELECT ip, metodo, rota, status, navegador, perfil, detalhes FROM pg_temp.\"LOGS_EVENTOS\" WHERE operacao = 'CriarTurma'")) {
            assertTrue(rs.next());
            assertEquals("200.10.20.30", rs.getString("ip"));
            assertEquals("POST", rs.getString("metodo"));
            assertEquals("/turmas", rs.getString("rota"));
            assertEquals(302, rs.getInt("status"));
            assertEquals("Mozilla/5.0", rs.getString("navegador"));
            assertEquals("admin", rs.getString("perfil"));
            assertNull(rs.getString("detalhes"));
        }
        assertTrue(usuarios.buscarSessaoEncerrada(id).getLogCompleto().contains("\"ip\": \"200.10.20.30\""));
        var pelaBusca = usuarios.listarSessoesEncerradas(0, "200.10.20.30", null, null, null, null, null);
        assertEquals(1, pelaBusca.size());
        assertEquals(id, pelaBusca.getFirst().getSessaoLogId());
        assertNotEquals(outra, pelaBusca.getFirst().getSessaoLogId());
        assertEquals(1, usuarios.contarSessoesEncerradas("200.10.20.30", null, null, null, null, null));
    }

    // testar contexto nos eventos de negocio este teste confere que o evento gravado durante um pedido leva ip rota navegador e perfil
    @Test
    void eventoDeNegocioLevaODadosDoPedidoEEventoForaDePedidoNao() throws Exception {
        // preparar
        UUID id = UUID.randomUUID();
        session.setAttribute("tipoUsuario", "admin");
        MockHttpServletRequest pedido = new MockHttpServletRequest("POST", "/admin/conteudos-denunciados/7/liberar");
        pedido.setRemoteAddr("200.10.20.30");
        pedido.addHeader("User-Agent", "Mozilla/5.0 Teste");
        pedido.setSession(session);

        // executar
        new SessaoLogFilter(mock(AuditoriaService.class)).doFilter(pedido, new MockHttpServletResponse(), (req, res) -> {
            try {
                usuarios.InserirLogsNoBD(id, "INFO", "RevisaoConteudoService", "liberarConteudo", UUID.randomUUID(), "Conteudo liberado", null, null);
                usuarios.inserirAuditoria(id, new AuditoriaLogDTO("INFO", "AdminConteudosController", "LiberarConteudo",
                        "Conteúdo 7 liberado pelo usuário id 41", "{\"id\": \"7\"}", null, ContextoRequisicao.atual()));
            } catch (SQLException e) {
                throw new ServletException(e);
            }
        });
        usuarios.InserirLogsNoBD(id, "INFO", "RetencaoLogsService", "aplicarRetencao", null, "Rotina das 3h", null, null);

        // verificar
        try (var stmt = conn.createStatement(); var rs = stmt.executeQuery(
                "SELECT ip, metodo, rota, status, navegador, perfil, operacao_id FROM pg_temp.\"LOGS_EVENTOS\" WHERE sessao_log_id = '" + id + "' ORDER BY id")) {
            assertTrue(rs.next());
            Object idDoPedido = rs.getObject("operacao_id");
            assertNotNull(idDoPedido, "O evento do pedido deve receber o id de correlacao");
            assertEquals("200.10.20.30", rs.getString("ip"));
            assertEquals("POST", rs.getString("metodo"));
            assertEquals("/admin/conteudos-denunciados/7/liberar", rs.getString("rota"));
            assertNull(rs.getObject("status"), "O status so existe depois da resposta pronta");
            assertEquals("Mozilla/5.0 Teste", rs.getString("navegador"));
            assertEquals("admin", rs.getString("perfil"));
            assertTrue(rs.next());
            assertEquals(idDoPedido, rs.getObject("operacao_id"), "A auditoria do mesmo pedido deve ter o mesmo id de correlacao");
            assertTrue(rs.next());
            assertNull(rs.getString("ip"), "Evento fora de pedido nao tem dados de requisicao");
            assertNull(rs.getObject("operacao_id"));
        }
    }

    // testar duplicata este teste confere que numa rota com @Auditoria o sucesso fica so na linha da auditoria
    // o aviso do codigo e o evento de acesso continuam gravados
    @Test
    void rotaAuditadaGravaSoAvisosEEventoDeAcesso() throws Exception {
        // preparar
        UUID id = UUID.randomUUID();
        MDC.put("sessaoLogId", id.toString());
        MockHttpServletRequest pedido = new MockHttpServletRequest("POST", "/logout");
        pedido.setAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE, new HandlerMethod(new LogoutController(),
                LogoutController.class.getMethod("logout", jakarta.servlet.http.HttpSession.class)));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(pedido));

        // executar
        try {
            usuarios.InserirLogsNoBD(null, "INFO", "Servico", "acao", null, "Sucesso repetido", null, null);
            usuarios.InserirLogsNoBD(null, "WARN", "Servico", "acao", null, "Aviso com motivo tecnico", null, null);
            usuarios.inserirEventoDeAcesso("INFO", "LogoutController", "Logout", "Logout do usuário id 41", "{\"perfil\": \"admin\"}");
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }

        // verificar
        try (var stmt = conn.createStatement(); var rs = stmt.executeQuery(
                "SELECT mensagem FROM pg_temp.\"LOGS_EVENTOS\" WHERE sessao_log_id = '" + id + "' ORDER BY id")) {
            assertTrue(rs.next());
            assertEquals("Aviso com motivo tecnico", rs.getString(1));
            assertTrue(rs.next());
            assertEquals("Logout do usuário id 41", rs.getString(1));
            assertFalse(rs.next(), "O sucesso repetido nao deve ser gravado");
        }
    }

    // testar fila de logs este teste confere que a fila real grava o evento e que o desligamento espera os pendentes
    // depois de fechada a fila o evento nao e gravado dentro da requisicao, fica so no console
    @Test
    void filaDeLogsGravaForaDaRequisicaoEEsvaziaNoDesligamento() throws Exception {
        // preparar repositorio com a fila de verdade
        UsuarioRepository comFila = new UsuarioRepository();
        ReflectionTestUtils.setField(comFila, "dataSource", ReflectionTestUtils.getField(usuarios, "dataSource"));
        UUID id = UUID.randomUUID();

        // executar gravacao pela fila e desligamento
        comFila.InserirLogsNoBD(id, "WARN", "Teste", "fila", null, "Gravado pela fila", null, null);
        comFila.esvaziarFilaDeLogs();
        comFila.InserirLogsNoBD(id, "WARN", "Teste", "fila", null, "Depois do desligamento", null, null);

        // verificar
        assertEquals(1, contar("LOGS_EVENTOS", id));
    }

    // testar script 07 este teste roda o script nas tabelas temporarias e confere a copia dos dados antigos do json para as colunas
    @Test
    void script07CopiaDadosAntigosDoJsonParaColunasEPodeRodarDeNovo() throws Exception {
        // preparar
        UUID id = UUID.randomUUID();
        usuarios.InserirLogsNoBD(id, "WARN", "com.example.CampusLink.service.AuditoriaService", "requisicao", null,
                "GET /admin respondeu 403", """
                {"ip": "200.10.20.30", "rota": "/admin", "metodo": "GET", "perfil": "aluno", "status": 403,
                 "navegador": "Mozilla/5.0", "usuarioId": 41}""", null);
        usuarios.InserirLogsNoBD(id, "INFO", "OutraClasse", "publicar", null, "Termos publicados", "{\"status\": 1, \"versao\": \"5.0\"}", null);
        sql("INSERT INTO pg_temp.\"LOGS_SEM_LOGIN\" (tipo, ip, nivel, mensagem, detalhes) VALUES "
                + "('EVENTO', '10.0.0.1', 'WARN', 'GET /x respondeu 302', '{\"metodo\": \"GET\", \"rota\": \"/x\", \"status\": 302}')");
        String script = java.nio.file.Files.readString(java.nio.file.Path.of("../banco-de-dados/07_colunas_auditoria.sql"))
                .replace("public.", "pg_temp.");

        // executar
        sql(script);
        sql(script);

        // verificar
        try (var stmt = conn.createStatement(); var rs = stmt.executeQuery(
                "SELECT classe, ip, metodo, rota, status, navegador, perfil, detalhes::text AS detalhes FROM pg_temp.\"LOGS_EVENTOS\" ORDER BY id")) {
            assertTrue(rs.next());
            assertEquals("200.10.20.30", rs.getString("ip"));
            assertEquals("GET", rs.getString("metodo"));
            assertEquals("/admin", rs.getString("rota"));
            assertEquals(403, rs.getInt("status"));
            assertEquals("Mozilla/5.0", rs.getString("navegador"));
            assertEquals("aluno", rs.getString("perfil"));
            assertNull(rs.getString("detalhes"));
            assertTrue(rs.next());
            assertNull(rs.getString("ip"), "Eventos de outras classes nao devem ser alterados");
            assertTrue(rs.getString("detalhes").contains("versao"));
        }
        try (var stmt = conn.createStatement(); var rs = stmt.executeQuery(
                "SELECT metodo, rota, status, detalhes FROM pg_temp.\"LOGS_SEM_LOGIN\"")) {
            assertTrue(rs.next());
            assertEquals("GET", rs.getString("metodo"));
            assertEquals("/x", rs.getString("rota"));
            assertEquals(302, rs.getInt("status"));
            assertNull(rs.getString("detalhes"));
        }
    }

    // testar retencao este teste confere que so eventos e sessoes anteriores ao limite de 6 meses sao apagados
    @Test
    void retencaoApagaSomenteLogsAnterioresAoLimite() throws Exception {
        UUID antiga = UUID.randomUUID();
        UUID recente = UUID.randomUUID();
        usuarios.InserirLogsNoBD(antiga, "INFO", "Teste", "retencao", null, "Acao de 7 meses atras", null, null);
        usuarios.InserirLogsNoBD(recente, "INFO", "Teste", "retencao", null, "Acao de hoje", null, null);
        sql("UPDATE pg_temp.\"LOGS_EVENTOS\" SET data_hora = now() - interval '7 months' WHERE sessao_log_id = '" + antiga + "'");
        sql("UPDATE pg_temp.\"LOGS_SESSOES\" SET inicio = now() - interval '7 months' WHERE sessao_log_id = '" + antiga + "'");
        Instant limite = Instant.now().minus(java.time.Duration.ofDays(183));

        int[] apagados = usuarios.apagarLogsAntigos(limite);

        assertArrayEquals(new int[]{1, 1}, apagados);
        assertEquals(0, contar("LOGS_SESSOES", antiga));
        assertEquals(1, contar("LOGS_SESSOES", recente));
        assertEquals(1, contar("LOGS_EVENTOS", recente));
    }

    // contar registros este metodo conta as linhas temporarias de uma tabela de log para a sessao informada
    private int contar(String tabela, UUID sessaoId) throws SQLException {
        try (var stmt = conn.prepareStatement("SELECT COUNT(*) FROM pg_temp.\"" + tabela + "\" WHERE sessao_log_id = ?")) {
            stmt.setObject(1, sessaoId);
            try (var rs = stmt.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    @Test
    void pesquisaNomeIdsDatasHorariosECombinaFiltrosNoPostgres() throws Exception {
        UUID id = criarSessaoEncerrada("2026-11-12T03:00:00Z", "2026-11-12T03:30:00Z");
        criarSessaoEncerrada("2026-11-13T02:59:59Z", "2026-11-13T03:29:59Z");
        criarSessaoEncerrada("2026-11-13T03:00:00Z", "2026-11-13T03:30:00Z");
        for (String busca : new String[]{"mArIa", "41", id.toString(), "12/11/2026", "2026-11-12", "00:30"}) {
            assertTrue(usuarios.contarSessoesEncerradas(busca, null, null, null, null, null) > 0, busca);
        }
        LocalDate dia = LocalDate.of(2026, 11, 12);
        assertEquals(2, usuarios.contarSessoesEncerradas("Maria", 41L, dia, dia, 30, 30));
        assertEquals(2, usuarios.listarSessoesEncerradas(0, "Maria", 41L, dia, dia, 30, 30).size());
        assertEquals(0, usuarios.contarSessoesEncerradas("Maria", 99L, dia, dia, null, null));
        assertEquals(0, usuarios.contarSessoesEncerradas("", null, null, null, 31, null));
        assertEquals(0, usuarios.contarSessoesEncerradas("", null, null, null, null, 29));
        assertEquals(0, usuarios.contarSessoesEncerradas("' OR 1=1 --", null, null, null, null, null));
        assertEquals(0, usuarios.contarSessoesEncerradas("%", null, null, null, null, null));
    }

    @Test
    void paginaNoBancoOrdenaPorFimEPreservaSessoesSemUsuario() throws Exception {
        sql("""
                INSERT INTO pg_temp."LOGS_SESSOES"
                    (sessao_log_id, usuario_id, inicio, fim, status, log_completo, historico_gerado_em)
                SELECT gen_random_uuid(), NULL, '2026-11-12 12:00:00+00'::timestamptz,
                       '2026-11-12 12:00:00+00'::timestamptz + n * interval '1 minute',
                       'ENCERRADA', 'Ocorrência de teste', now()
                FROM generate_series(1, 12) n
                """);
        var primeira = usuarios.listarSessoesEncerradas(0, "", null, null, null, null, null);
        var segunda = usuarios.listarSessoesEncerradas(1, "", null, null, null, null, null);
        assertEquals(12, usuarios.contarSessoesEncerradas("", null, null, null, null, null));
        assertEquals(10, primeira.size());
        assertEquals(2, segunda.size());
        assertTrue(primeira.getLast().getFim().isAfter(segunda.getFirst().getFim()));
        assertEquals(12, primeira.getFirst().getFim().getMinute());
        assertNull(primeira.getFirst().getUsuarioId());
        assertNull(primeira.getFirst().getNomeUsuario());
        var ids = new HashSet<UUID>();
        primeira.forEach(sessao -> ids.add(sessao.getSessaoLogId()));
        segunda.forEach(sessao -> ids.add(sessao.getSessaoLogId()));
        assertEquals(12, ids.size());
    }

    private UUID criarSessaoEncerrada(String inicio, String fim) throws SQLException {
        UUID id = UUID.randomUUID();
        usuarios.InserirLogsNoBD(id, "INFO", "Teste", "consulta", null, "Consulta de turma", null, null);
        usuarios.finalizarSessaoLog(id, Instant.parse(inicio), Instant.parse(fim), EMAIL);
        return id;
    }

    // autenticar administrador no teste este metodo simula login com ou sem codigo por email
    private void autenticar(boolean doisFatores) throws Exception {
        loginAdminDTO admin = new loginAdminDTO();
        admin.setEmail(EMAIL);
        admin.setSenha(SENHA);
        doReturn(new BCryptPasswordEncoder(10).encode(SENHA)).when(usuarios).QueryLoginUsuario("admin", EMAIL);
        doReturn(admin).when(usuarios).buscarPorEmailAdmin(EMAIL);
        loginAdminController login = new loginAdminController();
        emailService emails = mock(emailService.class);
        ReflectionTestUtils.setField(login, "UsuarioRepository", usuarios);
        ReflectionTestUtils.setField(login, "loginAttemptService", tentativas);
        ReflectionTestUtils.setField(login, "twoFactorService", new TwoFactorService());
        ReflectionTestUtils.setField(login, "emailService", emails);
        ReflectionTestUtils.setField(login, "twoFactorEnabled", doisFatores);
        ReflectionTestUtils.setField(login, "auditoria", auditoriaReal());
        // requisicao com a mesma sessao permite ao login trocar o id da sessao como acontece no servidor
        MockHttpServletRequest pedidoLogin = new MockHttpServletRequest();
        pedidoLogin.setSession(session);
        requisicao("/gestao/login-admin", () -> assertEquals(
                doisFatores ? "redirect:/verificarAdmin" : "redirect:/admin/painel",
                login.fazerLogin(admin, new BeanPropertyBindingResult(admin, "admin"), new ExtendedModelMap(), session, pedidoLogin)));
        // testar segundo fator confirma o codigo enviado antes de validar o acesso administrativo
        if (doisFatores) {
            ArgumentCaptor<String> codigo = ArgumentCaptor.forClass(String.class);
            verify(emails).enviarCodigo(eq(EMAIL), codigo.capture(), eq(FinalidadeCodigoEmail.ACESSO));
            VerificarController verificar = new VerificarController();
            ReflectionTestUtils.setField(verificar, "UsuarioRepository", usuarios);
            ReflectionTestUtils.setField(verificar, "twoFactorService", new TwoFactorService());
            ReflectionTestUtils.setField(verificar, "auditoria", auditoriaReal());
            requisicao("/verificar", () -> assertEquals("redirect:/admin/painel",
                    verificar.verificarCodigo(codigo.getValue(), session, new ExtendedModelMap())));
        }
        assertSame(admin, session.getAttribute("usuarioLogado"));
    }

    // montar auditoria real este metodo grava os eventos de acesso no banco temporario usado pelo teste
    private AuditoriaService auditoriaReal() {
        return new AuditoriaService(usuarios, mock(AcessosSemLoginService.class));
    }

    // simular pedido com historico este metodo executa a acao pelo filtro e confere a limpeza do contexto
    private void requisicao(String caminho, Acao acao) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setServletPath(caminho);
        request.setSession(session);
        new SessaoLogFilter(mock(AuditoriaService.class)).doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            // executar requisicao do teste transforma falhas da acao em erro da requisicao
            try {
                acao.executar();
            } catch (Exception e) {
                throw new ServletException(e);
            }
        });
        assertNull(MDC.get("admin"));
        assertNull(MDC.get("sessaoLogId"));
    }

    // conferir historico encerrado este metodo valida titular datas situacao e ausencia de sessao duplicada
    private String historicoEncerrado(UUID sessaoId) throws SQLException {
        // consultar sessao encerrada busca o historico temporario pelo codigo da sessao
        try (var stmt = conn.prepareStatement("SELECT * FROM pg_temp.\"LOGS_SESSOES\" WHERE sessao_log_id = ?")) {
            stmt.setObject(1, sessaoId);
            // conferir historico encerrado valida os dados da sessao e a ausencia de duplicacao
            try (var rs = stmt.executeQuery()) {
                assertTrue(rs.next(), "A sessão deve existir em LOGS_SESSOES");
                assertEquals(41, rs.getLong("usuario_id"), "A sessão deve pertencer ao administrador");
                assertEquals("ENCERRADA", rs.getString("status"));
                assertNotNull(rs.getTimestamp("inicio"));
                assertNotNull(rs.getTimestamp("fim"));
                assertNotNull(rs.getTimestamp("historico_gerado_em"));
                String historico = rs.getString("log_completo");
                assertNotNull(historico);
                assertFalse(historico.isBlank());
                assertFalse(rs.next(), "A consolidação não deve duplicar a sessão");
                return historico;
            }
        }
    }

    // conferir ordem das ocorrencias este metodo verifica se todas as mensagens aparecem em ordem no historico
    private void verificarTodosEventosNoHistorico(UUID sessaoId, String historico) throws SQLException {
        // consultar eventos do historico busca os eventos temporarios na ordem de registro
        try (var stmt = conn.prepareStatement("SELECT id, mensagem FROM pg_temp.\"LOGS_EVENTOS\" WHERE sessao_log_id = ? ORDER BY data_hora, id")) {
            stmt.setObject(1, sessaoId);
            // conferir ordem do historico valida a presenca e a ordem de cada evento
            try (var rs = stmt.executeQuery()) {
                int posicaoAnterior = -1;
                while (rs.next()) {
                    int posicao = historico.indexOf("eventoId=" + rs.getString("id") + " ");
                    assertTrue(posicao > posicaoAnterior, "Eventos devem aparecer em ordem no histórico");
                    assertTrue(historico.contains(rs.getString("mensagem")));
                    posicaoAnterior = posicao;
                }
            }
        }
    }

    // executar comando temporario este metodo roda o texto recebido na conexao isolada do teste
    private void sql(String texto) throws SQLException {
        // executar comando de teste abre e fecha a consulta usada na preparacao dos dados
        try (var stmt = conn.createStatement()) {
            stmt.execute(texto);
        }
    }

    // acao simulada esta interface representa uma tarefa de teste que pode apresentar falha
    @FunctionalInterface
    private interface Acao {
        // executar acao do cenario este metodo representa a tarefa que sera realizada no pedido simulado
        void executar() throws Exception;
    }
}
