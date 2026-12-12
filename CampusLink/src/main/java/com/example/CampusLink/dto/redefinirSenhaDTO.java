// formulario de nova senha define os campos usados na recuperacao de acesso
package com.example.CampusLink.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

// dados da troca de senha esta classe guarda email senha e confirmacao com regras de formato
@Getter
@Setter

public class redefinirSenhaDTO {

    @Size(max = 100, message = "O e-mail deve ter no maximo 100 caracteres")
    @NotBlank(message = "O e-mail é obrigatório")
    @Email(message = "E-mail inválido")
    private String email;

    @NotBlank(message = "Informe a nova senha.")
    @Size(min = 8, message = "A senha deve ter no mínimo 8 caracteres")
    @Pattern(
            regexp = "^(?=.*[A-Z])(?=.*[a-z])(?=.*\\d)(?=.*[@#$%^&+=!]).*$",
            message = "Senha deve conter maiúscula, minúscula, número e caractere especial"
    )
    private String senha;

    @Size(min = 8, message = "A senha deve ter no mínimo 8 caracteres")
    @Pattern(
            regexp = "^(?=.*[A-Z])(?=.*[a-z])(?=.*\\d)(?=.*[@#$%^&+=!]).*$",
            message = "Senha deve conter maiúscula, minúscula, número e caractere especial"
    )
    private String confirmarSenha;

    // conferir confirmacao esta regra exige que a confirmacao seja igual a senha nova
    // a conferencia fica na validacao do formulario para o controller decidir so pelo resultado da validacao
    @AssertTrue(message = "As senhas não coincidem")
    public boolean isSenhaConfirmada() {
        return senha == null || senha.equals(confirmarSenha);
    }
}
