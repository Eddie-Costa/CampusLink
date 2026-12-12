// configuracao web registra os interceptadores que rodam antes das paginas
package com.example.CampusLink.config;

import com.example.CampusLink.service.AuditoriaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// controle dos interceptadores esta classe ativa a verificacao do aceite dos termos de uso e a leitura do erro mostrado na tela
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final TermosInterceptor termosInterceptor;

    // preparar configuracao web este construtor recebe o interceptador dos termos
    public WebConfig(TermosInterceptor termosInterceptor) {
        this.termosInterceptor = termosInterceptor;
    }

    // registrar interceptadores este metodo faz o bloqueio por termos valer para todas as rotas
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(termosInterceptor);
        registry.addInterceptor(new HandlerInterceptor() {
            // guardar erro da tela deixa a auditoria saber que o formulario voltou com mensagem de erro
            @Override
            public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView tela) {
                if (tela == null) return;
                Object erro = AuditoriaService.primeiroErro(tela.getModel());
                if (erro != null) request.setAttribute(AuditoriaService.ERRO_NA_TELA, erro.toString());
            }
        });
    }
}
