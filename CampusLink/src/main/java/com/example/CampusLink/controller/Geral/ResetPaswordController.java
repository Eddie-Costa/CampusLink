// recuperacao de acesso organiza a troca de senha por email
package com.example.CampusLink.controller.Geral;

import com.example.CampusLink.config.Auditoria;
import com.example.CampusLink.repository.UsuarioRepository;
import com.example.CampusLink.service.AuditoriaService;
import com.example.CampusLink.dto.redefinirSenhaDTO;
import com.example.CampusLink.service.LoginAttemptService;
import com.example.CampusLink.service.TwoFactorService;
import com.example.CampusLink.service.emailService;
import com.example.CampusLink.dto.FinalidadeCodigoEmail;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.sql.SQLException;
import java.util.Map;

// controle de nova senha esta classe solicita verificacao e grava a senha confirmada
@Controller
public class ResetPaswordController {

    public static final String SESSAO_RESET_LIBERADO = "resetSenhaLiberadoPara";

    private static final Logger logger = LoggerFactory.getLogger(ResetPaswordController.class);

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

    // abrir recuperacao de senha este metodo mostra o formulario para informar o email
    @GetMapping("/ResetPassword_Verification")
    public String ResetPasword_Verification() {
        return "Geral/ResetPassword_Verification";
    }

    // enviar codigo de recuperacao este metodo gera o codigo e envia ao email informado
    @Auditoria(operacao = "SolicitarRedefinicaoSenha", sucesso = "Código de redefinição de senha solicitado", falha = "Falha ao solicitar código de redefinição de senha")
    @PostMapping("/ResetVerification")
    public String ResetVerification(@Valid @ModelAttribute("usuario") redefinirSenhaDTO usuarioDTO, BindingResult result, Model model, HttpSession session) throws SQLException {

        // impedir troca de identidade recusa o esqueci a senha para quem ja esta conectado
        if (session.getAttribute("usuarioLogado") != null) {
            return "redirect:/profile";
        }
        // validar email informado reapresenta o formulario quando o email e invalido
        if (result.hasFieldErrors("email")) {
            model.addAttribute("mensagemDeErro", result.getFieldError("email").getDefaultMessage());
            return "Geral/ResetPassword_Verification";
        }

        String email = usuarioDTO.getEmail().trim().toLowerCase();

        session.removeAttribute(SESSAO_RESET_LIBERADO);
        session.setAttribute("email2FA", email);
        session.setAttribute("redirect", "ResetPassword");

        // esconder contas inexistentes mostra a mesma tela do codigo sem enviar email para quem nao tem cadastro
        if (UsuarioRepository.buscarPorTipoUsuario(email) == null) {
            logger.info("Pedido de reset de senha para email sem cadastro");
            // iniciar a espera sem enviar email deixa a tela igual a de conta cadastrada
            TwoFactorService.gerarCodigoSeLiberado(email);
            return "redirect:/verificar";
        }

        String codigo = TwoFactorService.gerarCodigoSeLiberado(email);

        // respeitar espera de reenvio mantem o codigo ja enviado quando o pedido se repete antes do prazo
        if (codigo == null) {
            return "redirect:/verificar";
        }

        // enviar codigo de recuperacao invalida o codigo e avisa o usuario quando o servidor de email falha
        try {
            emailService.enviarCodigo(email, codigo, FinalidadeCodigoEmail.REDEFINICAO_SENHA);
        } catch (MailException e) {
            logger.error("Falha ao enviar o código de recuperação de senha.", e);
            twoFactorService.invalidarCodigo(email);
            session.removeAttribute("email2FA");
            session.removeAttribute("redirect");
            model.addAttribute("mensagemDeErro", "Não foi possível enviar o e-mail. Aguarde alguns minutos e tente novamente.");
            return "Geral/ResetPassword_Verification";
        }

        registrar("INFO", "SolicitarRedefinicaoSenha", "Código de redefinição de senha enviado para o {usuario}", email, Map.of());

        return "redirect:/verificar";
    }

    // abrir nova senha este metodo mostra a troca de senha quando existe email na sessao
    @GetMapping("/ResetPassword")
    public String ResetPasword(HttpSession session){

        // exigir verificacao da recuperacao retorna a etapa de email quando o codigo nao foi validado para este email
        if (resetLiberado(session) == null) {
            return "redirect:/ResetPassword_Verification";
        }

        return "Geral/ResetPassword";
    }

    // redefinir senha este metodo compara a confirmacao e grava a senha protegida no banco
    @Auditoria(operacao = "RedefinirSenha", sucesso = "Senha redefinida", falha = "Falha ao redefinir senha")
    @PostMapping("/reset")
    public String Reset(@Valid @ModelAttribute("usuario") redefinirSenhaDTO usuarioDTO, BindingResult result, Model model, HttpSession session) throws SQLException {


        String email = resetLiberado(session);
        // exigir codigo validado recusa a troca de senha sem a verificacao do email do titular
        if (email == null) {
            return "redirect:/ResetPassword_Verification";
        }
        // exigir senha valida reapresenta o formulario quando a validacao do dto recusou a senha ou a confirmacao
        // a decisao usa so o resultado da validacao, as regras ficam todas no redefinirSenhaDTO
        FieldError erroSenha = result.hasFieldErrors("senha") ? result.getFieldError("senha") : result.getFieldError("senhaConfirmada");
        if (erroSenha != null) {
            model.addAttribute("mensagemDeErro", erroSenha.getDefaultMessage());
            return "Geral/ResetPassword";
        }
        String senha = usuarioDTO.getSenha();


        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(10);

        UsuarioRepository.UpdateSenhaUsuario(encoder.encode(senha), email);
        // liberar bloqueio por tentativas permite entrar com a senha nova na hora
        loginAttemptService.loginSucesso(email);
        // escolher tela de login leva o administrador ao acesso administrativo, o login comum so aceita aluno e professor
        boolean administrador = "ADMINISTRADOR".equalsIgnoreCase(String.valueOf(UsuarioRepository.buscarPorTipoUsuario(email)).trim());
        session.removeAttribute(SESSAO_RESET_LIBERADO);
        session.removeAttribute("email2FA");
        session.removeAttribute("tipoUsuario");

        registrar("INFO", "RedefinirSenha", "Senha redefinida para o {usuario}", email, Map.of());

        return administrador ? "redirect:/admin/login?senhaAlterada" : "redirect:/login?senhaAlterada";
    }

    // conferir liberacao da redefinicao este metodo retorna o email somente quando o codigo foi validado para ele
    private String resetLiberado(HttpSession session) {
        Object liberadoPara = session.getAttribute(SESSAO_RESET_LIBERADO);
        Object email = session.getAttribute("email2FA");
        // comparar email liberado exige que o email verificado seja o mesmo da sessao
        if (liberadoPara instanceof String emailLiberado && emailLiberado.equals(email)) {
            return emailLiberado;
        }
        return null;
    }

    // registrar evento de acesso este metodo grava o evento com o id da conta no lugar do email sem interromper o fluxo
    private void registrar(String nivel, String operacao, String frase, String email, Map<String, Object> detalhes) {
        auditoria.registrarAcesso(ResetPaswordController.class, nivel, operacao, frase, email, detalhes);
    }
}
