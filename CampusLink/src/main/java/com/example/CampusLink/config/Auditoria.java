// anotacao de auditoria descreve em portugues o que uma rota faz para o log da trilha de auditoria
package com.example.CampusLink.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// descricao da acao esta anotacao fica no metodo do controller e e lida pela auditoria depois da resposta pronta
// nas frases {usuario} vira o codigo de quem fez a acao e {nome} vira o valor do parametro da rota com esse nome
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Auditoria {

    // nome da operacao em PascalCase, por exemplo RejeitarDominio
    String operacao();

    // frase gravada quando a acao deu certo, por exemplo Dominio {id} rejeitado pelo usuario id {usuario}
    String sucesso();

    // frase gravada quando a acao falhou; o motivo mostrado ao usuario e acrescentado no fim
    String falha();
}
