// finalidades opcionais de uso dos dados separadas do aceite dos termos
package com.example.CampusLink.dto;

// autorizacao por finalidade esta enumeracao associa cada uso opcional ao tipo gravado em CONSENTIMENTOS
public enum FinalidadeConsentimento {
    EMAIL_CHAMADOS("email_chamados", "Receber e-mails sobre meus chamados",
            "Usamos seu e-mail para avisar quando um chamado é aberto e concluído. Sem a autorização, você acompanha tudo em Meus chamados.");

    private final String tipo;
    private final String titulo;
    private final String descricao;

    // preparar finalidade este construtor guarda o tipo do banco e os textos da tela
    FinalidadeConsentimento(String tipo, String titulo, String descricao) {
        this.tipo = tipo;
        this.titulo = titulo;
        this.descricao = descricao;
    }

    // consultar tipo este metodo retorna o valor gravado na coluna tipo
    public String getTipo() { return tipo; }
    // consultar titulo este metodo retorna o nome da autorizacao exibido ao usuario
    public String getTitulo() { return titulo; }
    // consultar descricao este metodo retorna como o dado e usado e o efeito de negar
    public String getDescricao() { return descricao; }
}
