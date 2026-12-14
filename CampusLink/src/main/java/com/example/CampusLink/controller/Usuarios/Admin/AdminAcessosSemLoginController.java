// acessos sem login do administrador mostra o resumo por ip e os registros de cada ip para investigar ataques
package com.example.CampusLink.controller.Usuarios.Admin;

import com.example.CampusLink.config.Auditoria;
import com.example.CampusLink.service.AcessosSemLoginService;
import com.example.CampusLink.service.AuditoriaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Pattern;

// controle dos acessos sem login esta classe usa a regra /admin/** do SecurityConfig e permite somente consulta
@Controller
public class AdminAcessosSemLoginController {
    private static final Logger logger = LoggerFactory.getLogger(AdminAcessosSemLoginController.class);
    // aceita so caracteres de enderecos IPv4 e IPv6 para o valor do formulario nao virar texto livre
    private static final Pattern IP_VALIDO = Pattern.compile("[0-9A-Fa-f:.]{3,45}");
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
        model.addAttribute("bloqueados", acessos.ipsBloqueadosManualmente());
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

    // bloquear ip recusa os pedidos sem login deste endereco ate o administrador desbloquear
    @Auditoria(operacao = "BloquearIp", sucesso = "IP {ip} bloqueado pelo administrador id {usuario}", falha = "Falha ao bloquear o IP {ip}")
    @PostMapping("/admin/logs-sem-login/ip/bloquear")
    public String bloquear(@RequestParam String ip, RedirectAttributes redirect) {
        return alterarBloqueio(ip, true, redirect);
    }

    // desbloquear ip libera os pedidos sem login deste endereco e remove o bloqueio manual
    @Auditoria(operacao = "DesbloquearIp", sucesso = "IP {ip} desbloqueado pelo administrador id {usuario}", falha = "Falha ao desbloquear o IP {ip}")
    @PostMapping("/admin/logs-sem-login/ip/desbloquear")
    public String desbloquear(@RequestParam String ip, RedirectAttributes redirect) {
        return alterarBloqueio(ip, false, redirect);
    }

    // alterar bloqueio valida o endereco e volta a lista com a mensagem do resultado
    private String alterarBloqueio(String ip, boolean bloquear, RedirectAttributes redirect) {
        String endereco = ip.trim();
        try {
            if (!IP_VALIDO.matcher(endereco).matches()) throw new IllegalArgumentException("Endereço IP inválido.");
            if (bloquear) acessos.bloquearManualmente(endereco);
            else acessos.desbloquearManualmente(endereco);
            logger.info("IP {} {} manualmente pelo administrador.", AuditoriaService.limpar(endereco, 45), bloquear ? "bloqueado" : "desbloqueado");
            redirect.addFlashAttribute("mensagemSucesso", (bloquear ? "IP bloqueado: " : "IP desbloqueado: ") + endereco);
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("mensagemErro", e.getMessage());
        } catch (SQLException e) {
            logger.error("Não foi possível salvar o bloqueio de IP.", e);
            redirect.addFlashAttribute("mensagemErro", "Não foi possível salvar o bloqueio. Tente novamente.");
        }
        return "redirect:/admin/logs-sem-login";
    }
}
