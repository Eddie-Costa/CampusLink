// saida da plataforma recebe o pedido de encerrar o acesso
package com.example.CampusLink.controller.Geral;

import com.example.CampusLink.config.Auditoria;
import com.example.CampusLink.dto.Aluno.loginAlunoDTO;
import com.example.CampusLink.dto.Admin.loginAdminDTO;
import com.example.CampusLink.dto.Professor.loginProfessorDTO;
import com.example.CampusLink.service.AuditoriaService;

import jakarta.servlet.http.HttpSession;


import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

// controle de logout esta classe registra a saida e invalida a sessao atual
@Controller
public class LogoutController {

    @Autowired
    private AuditoriaService auditoria;


    // encerrar login este metodo registra a saida e invalida a sessao do usuario
    @Auditoria(operacao = "Logout", sucesso = "Logout do usuário id {usuario}", falha = "Falha no logout")
    @PostMapping("/logout")
    public String logout(HttpSession session) {

        Object usuarioLogado = session.getAttribute("usuarioLogado");

        // encerrar acesso inexistente retorna ao login quando nao ha usuario para desconectar
        if (usuarioLogado == null) {

            return "redirect:/login";
        }

        Object tipoSalvo = session.getAttribute("tipoUsuario");

        String tipoUsuario = tipoSalvo instanceof String ? (String) tipoSalvo : null;


        // recuperar perfil ausente identifica o tipo pelos dados guardados do usuario
        if (tipoUsuario == null) {

            // reconhecer aluno na saida define o perfil quando os dados pertencem a um aluno
            if (usuarioLogado instanceof loginAlunoDTO) {

                tipoUsuario = "aluno";

            }
            // reconhecer professor na saida define o perfil quando os dados pertencem a um professor
            else if (usuarioLogado instanceof loginProfessorDTO) {

                tipoUsuario = "professor";
            }
            // reconhecer administrador na saida define o perfil quando os dados pertencem a um administrador
            else if (usuarioLogado instanceof loginAdminDTO) {
                tipoUsuario = "admin";
            }
        }

        // registrar saida usa o email da sessao, porque o contexto do log de outro pedido ja nao existe aqui
        auditoria.registrarAcesso(LogoutController.class, "INFO", "Logout", "Logout do {usuario}",
                (String) session.getAttribute("email2FA"), tipoUsuario != null ? Map.of("perfil", tipoUsuario) : Map.of());

        session.invalidate();
        return "redirect:/home";
    }
}
