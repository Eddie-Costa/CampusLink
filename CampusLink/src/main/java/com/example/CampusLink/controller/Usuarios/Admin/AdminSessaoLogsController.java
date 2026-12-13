// logs de sessoes do administrador recebe a consulta do historico e o detalhe de cada sessao encerrada
package com.example.CampusLink.controller.Usuarios.Admin;

import com.example.CampusLink.dto.Admin.RegistroLogDTO;
import com.example.CampusLink.dto.Admin.SessaoLogDTO;
import com.example.CampusLink.dto.Admin.SessaoLogJsonDTO;
import com.example.CampusLink.service.SessaoLogService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

// controle dos logs de sessoes esta classe usa a regra /admin/** do SecurityConfig e permite somente consulta
@Controller
public class AdminSessaoLogsController {
    private static final Logger logger = LoggerFactory.getLogger(AdminSessaoLogsController.class);
    private static final DateTimeFormatter FORMATO_TELA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private final SessaoLogService sessoes;

    // receber servico de sessoes este construtor guarda a consulta usada pelas duas rotas
    public AdminSessaoLogsController(SessaoLogService sessoes) {
        this.sessoes = sessoes;
    }

    // listar sessoes encerradas este metodo aplica pesquisa filtros e pagina e devolve a tela da listagem
    @GetMapping("/admin/logs-sessoes")
    public String listar(Model model,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "") String busca,
            @RequestParam(required = false) Long usuarioId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicial,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFinal,
            @RequestParam(required = false) Integer duracaoMin,
            @RequestParam(required = false) Integer duracaoMax) {
        busca = busca.trim();
        model.addAttribute("busca", busca);
        model.addAttribute("usuarioId", usuarioId);
        model.addAttribute("dataInicial", dataInicial);
        model.addAttribute("dataFinal", dataFinal);
        model.addAttribute("duracaoMin", duracaoMin);
        model.addAttribute("duracaoMax", duracaoMax);
        model.addAttribute("sessoes", Page.empty());
        model.addAttribute("ativas", List.of());
        // consultar sessoes ativas mostra quem esta conectado agora sem impedir a listagem do historico
        try {
            model.addAttribute("ativas", sessoes.listarAtivas());
        } catch (SQLException e) {
            logger.error("Não foi possível consultar as sessões ativas.", e);
        }
        // consultar sessoes mostra o erro de filtro ao administrador e esconde detalhes de falhas do banco
        try {
            model.addAttribute("sessoes", sessoes.listar(pagina, busca, usuarioId, dataInicial, dataFinal, duracaoMin, duracaoMax));
        } catch (IllegalArgumentException e) {
            model.addAttribute("mensagemErro", e.getMessage());
        } catch (SQLException e) {
            logger.error("Não foi possível consultar o histórico de sessões.", e);
            model.addAttribute("mensagemErro", "Não foi possível carregar as sessões. Tente novamente mais tarde.");
        }
        return "Usuarios/Admin/logsSessoesAdmin";
    }

    // visualizar sessao este metodo abre o texto consolidado de uma sessao encerrada pelo seu codigo
    @GetMapping("/admin/logs-sessoes/{id}")
    public String visualizar(@PathVariable UUID id, Model model) {
        // buscar sessao responde 404 quando nao existe e 500 quando o banco falha
        try {
            SessaoLogDTO sessao = sessoes.buscar(id);
            // recusar sessao inexistente evita abrir a tela sem dados
            if (sessao == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sessão não encontrada.");
            model.addAttribute("sessao", sessao);
            return "Usuarios/Admin/detalheSessaoLogAdmin";
        } catch (SQLException e) {
            logger.error("Não foi possível consultar os detalhes da sessão.", e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Não foi possível carregar os logs.");
        }
    }

    // listar sessoes ativas em json o javascript monta o bloco com esses textos sem usar html
    @GetMapping(value = "/admin/logs-sessoes/ativas/dados", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<SessaoLogJsonDTO.Ativas> listarAtivasJson() {
        try {
            List<SessaoLogJsonDTO.Ativa> itens = sessoes.listarAtivas().stream()
                    .map(s -> new SessaoLogJsonDTO.Ativa(s.getSessaoLogId().toString(), texto(s.getUsuarioId(), "Não disponível"),
                            texto(s.getNomeUsuario(), "Visitante"), data(s.getInicio()), data(s.getUltimaAtividade())))
                    .toList();
            String resumo = itens.size() + " sessão(ões) · atividade nos últimos 15 minutos · atualiza a cada 10 s";
            return json(new SessaoLogJsonDTO.Ativas(resumo, itens));
        } catch (SQLException e) {
            logger.error("Não foi possível consultar as sessões ativas em json.", e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Não foi possível carregar as sessões ativas.");
        }
    }

    // detalhar sessao em json o mesmo conteudo da tela de detalhe com textos prontos para exibir
    @GetMapping(value = "/admin/logs-sessoes/{id}/dados", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<SessaoLogJsonDTO.Detalhe> visualizarJson(@PathVariable UUID id) {
        try {
            SessaoLogDTO sessao = sessoes.buscar(id);
            if (sessao == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sessão não encontrada.");
            List<SessaoLogJsonDTO.Evento> eventos = sessao.getRegistros().stream().map(this::evento).toList();
            return json(new SessaoLogJsonDTO.Detalhe(sessao.isAtiva(), id.toString(),
                    texto(sessao.getNomeUsuario(), "Não disponível"), texto(sessao.getUsuarioId(), "Não disponível"),
                    data(sessao.getInicio()), sessao.isAtiva() ? "Em andamento" : data(sessao.getFim()),
                    sessao.getDuracao(), sessao.getMotivo(), eventos, sessao.getLogCompleto()));
        } catch (SQLException e) {
            logger.error("Não foi possível consultar os detalhes da sessão em json.", e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Não foi possível carregar os logs.");
        }
    }

    // converter registro em evento de json mantendo o campo oculto para a tela esconder a mensagem
    private SessaoLogJsonDTO.Evento evento(RegistroLogDTO r) {
        return new SessaoLogJsonDTO.Evento(r.getNivelClasse(), r.getNivelRotulo(), r.getHorario(), r.getOrigem(),
                r.getMensagem(), r.isOculto(), r.getDetalhes(), r.getExcecao());
    }

    // usar texto de reserva quando o valor nao existe evita campos vazios na tela
    private static String texto(Object valor, String reserva) {
        return valor == null ? reserva : valor.toString();
    }

    // formatar horario no padrao da tela para o json sair igual ao html
    private static String data(LocalDateTime valor) {
        return valor == null ? "Não disponível" : valor.format(FORMATO_TELA);
    }

    // montar resposta json sem cache para o painel nao mostrar dados antigos
    private static <T> ResponseEntity<T> json(T corpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_JSON).body(corpo);
    }
}
