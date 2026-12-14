// verificacao do aceite dos termos confere as autorizacoes opcionais na tela e no envio
package com.example.CampusLink.controller.Geral;

import com.example.CampusLink.config.SecurityConfig;
import com.example.CampusLink.config.SessaoLogListener;
import com.example.CampusLink.dto.Aluno.loginAlunoDTO;
import com.example.CampusLink.dto.DadosUsuarioDTO;
import com.example.CampusLink.dto.FinalidadeConsentimento;
import com.example.CampusLink.dto.TermoVersaoDTO;
import com.example.CampusLink.repository.UsuarioRepository;
import com.example.CampusLink.service.AuditoriaService;
import com.example.CampusLink.service.ChamadoAcessoService;
import com.example.CampusLink.service.TermosService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// testes das autorizacoes esta classe confere que nada vem marcado e que cada escolha chega ao servico
@WebMvcTest(TermosController.class)
@Import(SecurityConfig.class)
class TermosControllerTests {

    @Autowired MockMvc mvc;
    @MockitoBean AuditoriaService auditoria;
    @MockitoBean UsuarioRepository usuarios;
    @MockitoBean SessaoLogListener sessoes;
    @MockitoBean ChamadoAcessoService acesso;
    @MockitoBean TermosService termos;

    private MockHttpSession session;

    // preparar testes dos termos este metodo cria o aluno conectado e a versao vigente
    @BeforeEach
    void preparar() {
        session = new MockHttpSession();
        loginAlunoDTO login = new loginAlunoDTO();
        login.setEmail("aluno@example.com");
        session.setAttribute("usuarioLogado", login);
        session.setAttribute("email2FA", "aluno@example.com");
        session.setAttribute("tipoUsuario", "aluno");
        DadosUsuarioDTO aluno = new DadosUsuarioDTO();
        aluno.setId(7L);
        when(acesso.usuarioDaSessao(any())).thenReturn(aluno);
        when(termos.versaoAtual()).thenReturn(new TermoVersaoDTO(1L, "5.0", "texto", "abc", OffsetDateTime.now()));
    }

    // testar tela de aceite este teste confere que a autorizacao de email aparece desmarcada
    @Test
    void mostraFinalidadesDesmarcadas() throws Exception {
        mvc.perform(get("/termos/aceite").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"EMAIL_CHAMADOS\"")))
                .andExpect(content().string(not(containsString("checked"))));
    }

    // testar escolhas este teste confere o aceite sem autorizacao e a mudanca da autorizacao pelo perfil
    @Test
    void enviaEscolhasSeparadasDoAceite() throws Exception {
        mvc.perform(post("/termos/aceite").session(session).with(csrf())).andExpect(redirectedUrl("/home"));
        verify(termos).registrarAceite(7L);
        verify(termos).salvarFinalidades(7L, List.of());

        mvc.perform(post("/termos/finalidades").session(session).with(csrf()).param("finalidades", "EMAIL_CHAMADOS"))
                .andExpect(redirectedUrl("/profile"));
        verify(termos).salvarFinalidades(7L, List.of(FinalidadeConsentimento.EMAIL_CHAMADOS));
    }
}
