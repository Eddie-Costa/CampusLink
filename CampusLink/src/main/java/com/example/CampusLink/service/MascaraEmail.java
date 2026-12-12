package com.example.CampusLink.service;

import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

// mascara de email esta classe esconde o endereco de outros usuarios nas telas do administrador (anonimizacao lgpd)
@Component("mascaraEmail")
public class MascaraEmail {

    private static final Pattern EMAIL_NO_TEXTO =
            Pattern.compile("([A-Za-z0-9._%+-]{1,2})[A-Za-z0-9._%+-]*(@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})");

    // mascarar emails no texto este metodo troca cada email encontrado pela versao mascarada antes de gravar logs (minimizacao lgpd)
    public static String mascararNoTexto(String texto) {
        // aceitar texto ausente devolve nulo sem tentar procurar emails
        if (texto == null) {
            return null;
        }
        return EMAIL_NO_TEXTO.matcher(texto).replaceAll("$1***$2");
    }

    // mascarar email este metodo mantem as duas primeiras letras e o dominio, ex.: an***@gmail.com
    public String mascarar(String email) {
        // tratar email ausente mostra o aviso padrao das telas
        if (email == null || email.isBlank()) {
            return "Não informado";
        }

        int arroba = email.indexOf('@');
        // esconder texto sem arroba nao revela nada quando o valor nao e um email
        if (arroba < 1) {
            return "***";
        }

        String inicio = email.substring(0, Math.min(2, arroba));
        return inicio + "***" + email.substring(arroba);
    }
}
