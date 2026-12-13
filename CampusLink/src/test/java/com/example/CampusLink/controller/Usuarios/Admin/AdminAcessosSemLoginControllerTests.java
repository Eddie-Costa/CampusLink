// verificacao da tela de acessos sem login confere permissao lista por ip detalhe e mensagens de erro
package com.example.CampusLink.controller.Usuarios.Admin;

import com.example.CampusLink.config.SecurityConfig;
import com.example.CampusLink.config.SessaoLogListener;
import com.example.CampusLink.dto.Admin.AcessoSemLoginDTO;
import com.example.CampusLink.dto.Admin.RegistroSemLoginDTO;
import com.example.CampusLink.dto.Admin.loginAdminDTO;
import com.example.CampusLink.dto.Aluno.loginAlunoDTO;
import com.example.CampusLink.repository.LogsSemLoginRepository;
import com.example.CampusLink.repository.UsuarioRepository;
import com.example.CampusLink.service.AcessosSemLoginService;
import com.example.CampusLink.service.AuditoriaService;
import com.example.CampusLink.service.ChamadoAcessoService;
import com.example.CampusLink.service.TermosService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// testes da tela de acessos sem login esta classe usa o servico real com o repositorio simulado
@WebMvcTest(AdminAcessosSemLoginController.class)
@Import({SecurityConfig.class, AcessosSemLoginService.class})
class AdminAcessosSemLoginControllerTests {
    @Autowired MockMvc mvc;
    @Autowired AcessosSemLoginService acessos;
    @MockitoBean AuditoriaService auditoria;
    @MockitoBean LogsSemLoginRepository logs;
    @MockitoBean UsuarioRepository usuarios;
    @MockitoBean TermosService termos;
    @MockitoBean ChamadoAcessoService acessoChamados;
    @MockitoBean SessaoLogListener listener;

    // testar permissao este teste confere que so o administrador logado abre as telas
    @Test
    void visitanteEAlunoNaoConsultamAcessosSemLogin() throws Exception {
        // preparar
        loginAlunoDTO aluno = new loginAlunoDTO();
        aluno.setEmail("aluno@teste.com");

        // executar e verificar
        for (String caminho : List.of("/admin/logs-sem-login", "/admin/logs-sem-login/ip?ip=10.0.0.1")) {
            mvc.perform(get(caminho)).andExpect(redirectedUrl("/admin/login"));
            mvc.perform(get(caminho).session(sessao(aluno, "aluno"))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(logs);
    }

    // testar lista este teste confere o ip suspeito destacado e os filtros repassados ao banco
    @Test
    void listaIpsComSuspeitoDestacado() throws Exception {
        // preparar
        AcessoSemLoginDTO suspeito = new AcessoSemLoginDTO();
        suspeito.setIp("10.0.0.9");
        suspeito.setRequisicoes(500);
        suspeito.setMinutosSuspeitos(3);
        suspeito.setPrimeiro(LocalDateTime.of(2026, 12, 12, 10, 0));
        suspeito.setUltimo(LocalDateTime.of(2026, 12, 12, 10, 3));
        when(logs.contarIps("10.0", null, null, true)).thenReturn(1L);
        when(logs.listarPorIp(0, "10.0", null, null, true)).thenReturn(List.of(suspeito));

        // executar e verificar
        mvc.perform(get("/admin/logs-sem-login").session(admin()).param("ip", " 10.0 ").param("suspeitos", "true"))
                .andExpect(status().isOk()).andExpect(view().name("Usuarios/Admin/logsSemLoginAdmin"))
                .andExpect(content().string(containsString("10.0.0.9")))
                .andExpect(content().string(containsString("Suspeito · 3 min")))
                .andExpect(content().string(containsString("Ver registros")))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }

    // testar detalhe este teste confere que contagem e evento aparecem com o texto escapado
    @Test
    void detalheMostraContagemEEventoEscapandoHtml() throws Exception {
        // preparar
        RegistroSemLoginDTO contagem = new RegistroSemLoginDTO();
        contagem.setTipo("CONTAGEM");
        contagem.setDataHora(LocalDateTime.of(2026, 12, 12, 10, 1));
        contagem.setQuantidade(500);
        contagem.setErros(400);
        contagem.setRotas("/login (500)");
        contagem.setSuspeito(true);
        RegistroSemLoginDTO evento = new RegistroSemLoginDTO();
        evento.setTipo("EVENTO");
        evento.setDataHora(LocalDateTime.of(2026, 12, 12, 10, 0, 5));
        evento.setNivel("WARN");
        evento.setMensagem("GET /<script>alert(1)</script> respondeu 302 (acesso sem login)");
        when(logs.listarRegistrosDoIp("10.0.0.9", null, null)).thenReturn(List.of(contagem, evento));

        // executar e verificar
        mvc.perform(get("/admin/logs-sem-login/ip").session(admin()).param("ip", "10.0.0.9"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("500 requisição(ões) no minuto · 400 com erro")))
                .andExpect(content().string(containsString("/login (500)")))
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")));
    }

    // testar erros este teste confere a mensagem de filtro invalido e esconde detalhes de falha do banco
    @Test
    void filtroInvalidoEErroDoBancoExibemMensagem() throws Exception {
        // preparar
        when(logs.contarIps("", null, null, false)).thenThrow(new SQLException("falha simulada"));

        // executar e verificar
        mvc.perform(get("/admin/logs-sem-login").session(admin()).param("dataInicial", "2026-12-12").param("dataFinal", "2026-12-01"))
                .andExpect(status().isOk()).andExpect(model().attribute("mensagemErro", containsString("data inicial")));
        mvc.perform(get("/admin/logs-sem-login").session(admin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Não foi possível carregar os acessos")))
                .andExpect(content().string(not(containsString("falha simulada"))));
    }

    // testar bloqueio manual este teste confere que o post bloqueia e desbloqueia o ip e a lista mostra o botao certo
    @Test
    void bloqueioManualPorPostBloqueiaEDesbloqueiaOIp() throws Exception {
        // executar e verificar o bloqueio
        mvc.perform(post("/admin/logs-sem-login/ip/bloquear").with(csrf()).session(admin()).param("ip", "10.0.0.9"))
                .andExpect(redirectedUrl("/admin/logs-sem-login"))
                .andExpect(flash().attribute("mensagemSucesso", "IP bloqueado: 10.0.0.9"));
        assertTrue(acessos.bloqueado("10.0.0.9"));
        AcessoSemLoginDTO linha = new AcessoSemLoginDTO();
        linha.setIp("10.0.0.9");
        linha.setPrimeiro(LocalDateTime.of(2026, 12, 12, 10, 0));
        linha.setUltimo(LocalDateTime.of(2026, 12, 12, 10, 0));
        when(logs.contarIps("10.0.0.9", null, null, false)).thenReturn(1L);
        when(logs.listarPorIp(0, "10.0.0.9", null, null, false)).thenReturn(List.of(linha));
        mvc.perform(get("/admin/logs-sem-login").session(admin()).param("ip", "10.0.0.9"))
                .andExpect(content().string(containsString("Desbloquear IP")))
                .andExpect(content().string(containsString("Bloqueado")));

        // executar e verificar o desbloqueio
        mvc.perform(post("/admin/logs-sem-login/ip/desbloquear").with(csrf()).session(admin()).param("ip", "10.0.0.9"))
                .andExpect(redirectedUrl("/admin/logs-sem-login"));
        assertFalse(acessos.bloqueado("10.0.0.9"));
    }

    // testar validacao este teste confere que endereco invalido ou do proprio computador nao e bloqueado
    @Test
    void bloqueioRecusaEnderecoInvalidoOuLocal() throws Exception {
        mvc.perform(post("/admin/logs-sem-login/ip/bloquear").with(csrf()).session(admin()).param("ip", "<script>"))
                .andExpect(flash().attribute("mensagemErro", "Endereço IP inválido."));
        mvc.perform(post("/admin/logs-sem-login/ip/bloquear").with(csrf()).session(admin()).param("ip", "127.0.0.1"))
                .andExpect(flash().attribute("mensagemErro", "Não é possível bloquear o próprio computador."));
        assertFalse(acessos.ipsBloqueadosManualmente().contains("<script>"));
    }

    // testar permissao do bloqueio este teste confere que aluno nao consegue bloquear nem sem token csrf
    @Test
    void alunoNaoBloqueiaIp() throws Exception {
        loginAlunoDTO aluno = new loginAlunoDTO();
        aluno.setEmail("aluno@teste.com");
        mvc.perform(post("/admin/logs-sem-login/ip/bloquear").with(csrf()).session(sessao(aluno, "aluno")).param("ip", "10.0.0.7"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/logs-sem-login/ip/bloquear").session(admin()).param("ip", "10.0.0.7"))
                .andExpect(status().isForbidden());
        assertFalse(acessos.bloqueado("10.0.0.7"));
    }

    // montar administrador este metodo cria a sessao de um administrador logado
    private MockHttpSession admin() {
        loginAdminDTO admin = new loginAdminDTO();
        admin.setEmail("admin@teste.com");
        return sessao(admin, "admin");
    }

    // montar sessao este metodo cria uma sessao com o usuario e o perfil informados
    private MockHttpSession sessao(Object usuario, String tipo) {
        MockHttpSession sessao = new MockHttpSession();
        sessao.setAttribute("usuarioLogado", usuario);
        sessao.setAttribute("tipoUsuario", tipo);
        return sessao;
    }
}
