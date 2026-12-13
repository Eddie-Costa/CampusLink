// limite de upload esta classe guarda o tamanho de envios acima do limite para a pagina 413 mostrar
package com.example.CampusLink.config;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

// o filtro roda antes da seguranca porque o Tomcat recusa o envio sem avisar o Spring
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LimiteUploadFilter extends OncePerRequestFilter {

    private final long limiteBytes;

    // ler o limite este construtor usa o mesmo valor do max-request-size do application.properties
    public LimiteUploadFilter(@Value("${spring.servlet.multipart.max-request-size}") DataSize limite) {
        this.limiteBytes = limite.toBytes();
    }

    // marcar envio grande este metodo guarda o tamanho; o Tomcat recusa o envio com 413 depois
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String tipo = request.getContentType();
        long tamanho = request.getContentLengthLong();
        if (request.getDispatcherType() == DispatcherType.REQUEST && tipo != null
                && tipo.startsWith("multipart/") && tamanho > limiteBytes) {
            request.setAttribute("tamanhoEnvio", tamanho);
        }
        chain.doFilter(request, response);
    }
}
