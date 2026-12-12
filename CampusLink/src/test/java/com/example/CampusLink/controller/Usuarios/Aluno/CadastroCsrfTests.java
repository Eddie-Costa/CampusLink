// protecao do cadastro confere que a conta so e criada por post com token csrf
package com.example.CampusLink.controller.Usuarios.Aluno;

import com.example.CampusLink.config.SecurityConfig;
import com.example.CampusLink.config.SessaoLogListener;
import com.example.CampusLink.repository.UsuarioRepository;
import com.example.CampusLink.service.AuditoriaService;
import com.example.CampusLink.service.ChamadoAcessoService;
import com.example.CampusLink.service.TermosService;
import com.example.CampusLink.service.TwoFactorService;
import com.example.CampusLink.service.emailService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// testes do cadastro esta classe simula outro site tentando concluir o cadastro de um aluno ja verificado
@WebMvcTest(cadastrarAlunoController.class)
@Import(SecurityConfig.class)
class CadastroCsrfTests {

    @Autowired MockMvc mvc;

    @MockitoBean AuditoriaService auditoria;
    @MockitoBean UsuarioRepository usuarios;
    @MockitoBean TwoFactorService doisFatores;
    @MockitoBean emailService emails;
    @MockitoBean SessaoLogListener sessoes;
    @MockitoBean ChamadoAcessoService acessoChamados;
    @MockitoBean TermosService termos;

    // testar get este teste confere que um link ou imagem de outro site nao conclui o cadastro
    @Test
    void getNaoCriaAConta() throws Exception {
        mvc.perform(get("/cadastrarAlunoVerificado").session(verificado())).andExpect(status().isMethodNotAllowed());

        verify(usuarios, never()).InsertCadastroUsuarioIntoBD(any(), any(), any(), any(), any(), any());
    }

    // testar post sem token este teste confere que um formulario de outro site e barrado pela protecao csrf
    @Test
    void postSemTokenCsrfEBarrado() throws Exception {
        mvc.perform(post("/cadastrarAlunoVerificado").session(verificado())).andExpect(status().isForbidden());

        verify(usuarios, never()).InsertCadastroUsuarioIntoBD(any(), any(), any(), any(), any(), any());
    }

    // testar post valido este teste confere que o post com token cria a conta com os dados guardados na sessao
    @Test
    void postComTokenCriaAConta() throws Exception {
        mvc.perform(post("/cadastrarAlunoVerificado").session(verificado()).with(csrf()))
                .andExpect(redirectedUrl("/login?cadastrado"));

        verify(usuarios).InsertCadastroUsuarioIntoBD(eq("Aluno"), eq("11111111111"), anyString(), eq("aluno@teste.com"), anyString(), anyString());
    }

    // montar sessao verificada este metodo simula o aluno que ja confirmou o codigo do email
    private MockHttpSession verificado() {
        MockHttpSession sessao = new MockHttpSession();
        sessao.setAttribute("verificado", "true");
        sessao.setAttribute("Rgm", "11111111111");
        sessao.setAttribute("Nome", "aluno teste");
        sessao.setAttribute("Email", "aluno@teste.com");
        sessao.setAttribute("DataNasc", "2000-01-01");
        sessao.setAttribute("Senha", "$2a$10$hash");
        return sessao;
    }
}
