// entrada administrativa organiza o login de contas de gestao

package com.example.CampusLink.controller.Usuarios.Admin;

import com.example.CampusLink.config.Auditoria;
import com.example.CampusLink.repository.UsuarioRepository;
import com.example.CampusLink.service.AuditoriaService;
import com.example.CampusLink.dto.Admin.loginAdminDTO;
import com.example.CampusLink.service.LoginAttemptService;
import com.example.CampusLink.service.TwoFactorService;
import com.example.CampusLink.service.emailService;
import com.example.CampusLink.dto.FinalidadeCodigoEmail;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import java.sql.SQLException;
import java.util.Map;

// autenticacao administrativa esta classe confere senha bloqueios e verificacao por email
@Controller
public class loginAdminController {


    private static final String URL_LOGIN_ADMIN = "/admin/login";

    @Value("${campuslink.twofa.enabled:true}")
    private boolean twoFactorEnabled;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Autowired
    private TwoFactorService twoFactorService;

    @Autowired
    private emailService emailService;

    @Autowired
    private UsuarioRepository UsuarioRepository;

    @Autowired
    private AuditoriaService auditoria;

    // abrir login administrativo este metodo prepara o formulario de entrada do administrador
    @GetMapping(URL_LOGIN_ADMIN)
    public String loginPage(Model model) {

        model.addAttribute("admin", new loginAdminDTO());

        return "Usuarios/Admin/loginAdmin";
    }

    // validar login administrativo este metodo confere senha tentativas e a necessidade de codigo por email
    @Auditoria(operacao = "LoginAdmin", sucesso = "Senha conferida no login de administrador", falha = "Falha no login de administrador")
    @PostMapping(URL_LOGIN_ADMIN)
    public String fazerLogin(
            @Valid @ModelAttribute("admin") loginAdminDTO loginAdminDTO,
            BindingResult result,
            Model model,
            HttpSession session,
            HttpServletRequest request
    ) throws SQLException {

        String email = loginAdminDTO.getEmail();


        // bloquear login administrativo impede novas tentativas enquanto a conta esta bloqueada
        if (LoginAttemptService.estaBloqueado(email)) {

            registrar("WARN", "LoginAdmin", "Login de administrador recusado por bloqueio de tentativas para o {usuario}", email, Map.of());

            model.addAttribute(
                    "mensagemDeErro",
                    "Conta bloqueada por muitas tentativas. Tente mais tarde."
            );

            return "Usuarios/Admin/loginAdmin";
        }

        // validar campos do login administrativo reapresenta o formulario quando os dados possuem erros
        if (result.hasErrors()) {

            registrar("WARN", "LoginAdmin", "Dados inválidos no login de administrador para o {usuario}", email, Map.of());

            model.addAttribute(
                    "mensagemDeErro",
                    "Erro ao fazer login, tente novamente."
            );

            return "Usuarios/Admin/loginAdmin";
        }

        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(10);

        String senhaHash = UsuarioRepository.QueryLoginUsuario(
                "admin",
                loginAdminDTO.getEmail()
        );

        // conferir senha administrativa continua o acesso apenas quando a senha corresponde ao valor salvo
        if (senhaHash != null &&
                !senhaHash.isBlank() &&
                encoder.matches(loginAdminDTO.getSenha(), senhaHash)) {

            loginAttemptService.loginSucesso(email);
            // trocar id da sessao impede que um id plantado antes do login seja usado para entrar na conta
            request.changeSessionId();

            // exigir codigo administrativo envia o codigo e abre a verificacao quando essa etapa esta habilitada
            if (twoFactorEnabled) {

                String codigo = TwoFactorService.gerarCodigoSeLiberado(email);

                // enviar codigo novo so quando a espera terminou senao o codigo ja enviado continua valendo
                if (codigo != null) {
                    emailService.enviarCodigo(email, codigo, FinalidadeCodigoEmail.ACESSO);
                }

                session.setAttribute("email2FA", email);
                session.setAttribute("redirect", "Login");
                session.setAttribute("tipoUsuario", "admin");
                registrar("INFO", "LoginAdmin", "Senha conferida e código 2FA aguardando para o {usuario}", email,
                        Map.of("perfil", "admin", "codigoNovoEnviado", codigo != null));

                return "redirect:/verificarAdmin";
            }

            session.setAttribute("email2FA", email);
            session.setAttribute("redirect", "Login");
            session.setAttribute("tipoUsuario", "admin");
            session.setAttribute(
                    "usuarioLogado",
                    UsuarioRepository.buscarPorEmailAdmin(email)
            );

            session.setMaxInactiveInterval(900);

            registrar("INFO", "LoginAdmin", "Login de administrador concluído para o {usuario}", email, Map.of("perfil", "admin", "doisFatores", false));

            return "redirect:/admin/painel";
        }

        loginAttemptService.loginFalhou(email);

        registrar("WARN", "LoginAdmin", "Credenciais inválidas no login de administrador para o {usuario}", email,
                Map.of("tentativas", loginAttemptService.getTentativas(email)));

        // informar bloqueio administrativo avisa o prazo apos cinco tentativas ou informa credenciais invalidas
        if (loginAttemptService.getTentativas(email) >= 5) {
            registrar("WARN", "LoginAdmin", "Conta de administrador bloqueada por excesso de tentativas para o {usuario}", email,
                    Map.of("tentativas", loginAttemptService.getTentativas(email)));

            model.addAttribute(
                    "mensagemDeErro",
                    "Conta bloqueada por 10 minutos."
            );

        } else {

            model.addAttribute(
                    "mensagemDeErro",
                    "Email ou senha inválidos."
            );
        }

        return "Usuarios/Admin/loginAdmin";
    }

    // registrar evento de acesso este metodo grava o evento com o id da conta no lugar do email sem interromper o fluxo
    private void registrar(String nivel, String operacao, String frase, String email, Map<String, Object> detalhes) {
        auditoria.registrarAcesso(loginAdminController.class, nivel, operacao, frase, email, detalhes);
    }
}
