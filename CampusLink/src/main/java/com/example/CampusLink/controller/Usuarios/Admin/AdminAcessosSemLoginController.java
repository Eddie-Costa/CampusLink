// acessos sem login do administrador mostra o resumo por ip e os registros de cada ip para investigar ataques
package com.example.CampusLink.controller.Usuarios.Admin;

import com.example.CampusLink.service.AcessosSemLoginService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

// controle dos acessos sem login esta classe usa a regra /admin/** do SecurityConfig e permite somente consulta
@Controller
public class AdminAcessosSemLoginController {
    private static final Logger logger = LoggerFactory.getLogger(AdminAcessosSemLoginController.class);
    private final AcessosSemLoginService acessos;

    // receber servico este construtor guarda a consulta usada pelas duas rotas
    public AdminAcessosSemLoginController(AcessosSemLoginService acessos) {
        this.acessos = acessos;
    }

    // listar ips este metodo aplica os filtros e devolve o resumo dos acessos sem login por ip
    @GetMapping("/admin/logs-sem-login")
    public String listar(Model model,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "") String ip,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicial,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFinal,
            @RequestParam(defaultValue = "false") boolean suspeitos) {
        ip = ip.trim();
        model.addAttribute("ip", ip);
        model.addAttribute("dataInicial", dataInicial);
        model.addAttribute("dataFinal", dataFinal);
        model.addAttribute("suspeitos", suspeitos);
        model.addAttribute("acessos", Page.empty());
        // consultar ips mostra o erro de filtro ao administrador e esconde detalhes de falhas do banco
        try {
            model.addAttribute("acessos", acessos.listar(pagina, ip, dataInicial, dataFinal, suspeitos));
        } catch (IllegalArgumentException e) {
            model.addAttribute("mensagemErro", e.getMessage());
        } catch (SQLException e) {
            logger.error("Não foi possível consultar os acessos sem login.", e);
            model.addAttribute("mensagemErro", "Não foi possível carregar os acessos. Tente novamente mais tarde.");
        }
        return "Usuarios/Admin/logsSemLoginAdmin";
    }

    // detalhar ip este metodo mostra as contagens por minuto e os eventos de seguranca de um ip
    @GetMapping("/admin/logs-sem-login/ip")
    public String detalhar(Model model,
            @RequestParam String ip,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicial,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFinal) {
        model.addAttribute("ip", ip.trim());
        model.addAttribute("dataInicial", dataInicial);
        model.addAttribute("dataFinal", dataFinal);
        model.addAttribute("registros", List.of());
        // consultar registros esconde detalhes de falhas do banco
        try {
            model.addAttribute("registros", acessos.registrosDoIp(ip.trim(), dataInicial, dataFinal));
        } catch (SQLException e) {
            logger.error("Não foi possível consultar os registros do ip.", e);
            model.addAttribute("mensagemErro", "Não foi possível carregar os registros. Tente novamente mais tarde.");
        }
        return "Usuarios/Admin/detalheSemLoginAdmin";
    }
}
