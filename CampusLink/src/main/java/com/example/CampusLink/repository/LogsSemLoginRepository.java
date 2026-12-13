// acessos sem login grava e consulta a contagem por ip e os eventos de seguranca de quem ainda nao entrou
package com.example.CampusLink.repository;

import com.example.CampusLink.dto.Admin.AcessoSemLoginDTO;
import com.example.CampusLink.dto.Admin.RegistroSemLoginDTO;
import com.example.CampusLink.dto.Admin.RequisicaoLogDTO;
import com.example.CampusLink.service.MascaraEmail;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static com.example.CampusLink.repository.UsuarioRepository.FUSO_LOGS;

// persistencia dos acessos sem login esta classe usa a tabela LOGS_SEM_LOGIN separada do historico das sessoes
@Repository
public class LogsSemLoginRepository {

    public static final int POR_PAGINA = 20;
    private static final int LIMITE_REGISTROS_DO_IP = 500;

    // contagem de um ip em um minuto pronta para gravar
    public record Contagem(String ip, String navegador, int quantidade, int erros, String rotas, boolean suspeito) {}

    private final DataSource dataSource;

    // receber conexao este construtor guarda o acesso ao banco
    public LogsSemLoginRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    // listar ips bloqueados devolve os enderecos que o administrador bloqueou, lidos na inicializacao
    public List<String> listarIpsBloqueados() throws SQLException {
        List<String> ips = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement("SELECT ip FROM public.\"IP_BLOQUEADOS\"");
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) ips.add(rs.getString("ip"));
        }
        return ips;
    }

    // bloquear ip grava o endereco e ignora o que ja estava bloqueado
    public void bloquearIp(String ip) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "INSERT INTO public.\"IP_BLOQUEADOS\" (ip) VALUES (?) ON CONFLICT (ip) DO NOTHING")) {
            stmt.setString(1, ip);
            stmt.executeUpdate();
        }
    }

    // desbloquear ip remove o endereco da tabela
    public void desbloquearIp(String ip) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement("DELETE FROM public.\"IP_BLOQUEADOS\" WHERE ip = ?")) {
            stmt.setString(1, ip);
            stmt.executeUpdate();
        }
    }

    // gravar contagens este metodo salva de uma vez a contagem de todos os ips do minuto
    public void gravarContagens(Instant minuto, List<Contagem> contagens) throws SQLException {
        // ignorar minuto vazio evita abrir conexao sem nada para gravar
        if (contagens.isEmpty()) return;
        String sql = """
                INSERT INTO public."LOGS_SEM_LOGIN" (tipo, data_hora, ip, navegador, quantidade, erros, rotas, suspeito)
                VALUES ('CONTAGEM', ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = dataSource.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            for (Contagem contagem : contagens) {
                stmt.setTimestamp(1, Timestamp.from(minuto));
                stmt.setString(2, contagem.ip());
                stmt.setString(3, contagem.navegador());
                stmt.setInt(4, contagem.quantidade());
                stmt.setInt(5, contagem.erros());
                stmt.setString(6, MascaraEmail.mascararNoTexto(contagem.rotas()));
                stmt.setBoolean(7, contagem.suspeito());
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
    }

    // gravar evento este metodo salva uma tentativa de login acesso negado ou erro de quem nao esta logado
    public void gravarEvento(String nivel, String mensagem, RequisicaoLogDTO requisicao) throws SQLException {
        String sql = """
                INSERT INTO public."LOGS_SEM_LOGIN" (tipo, ip, navegador, nivel, mensagem, metodo, rota, status)
                VALUES ('EVENTO', ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = dataSource.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, requisicao.ip());
            stmt.setString(2, requisicao.navegador());
            stmt.setString(3, nivel);
            stmt.setString(4, MascaraEmail.mascararNoTexto(mensagem));
            stmt.setString(5, requisicao.metodo());
            stmt.setString(6, MascaraEmail.mascararNoTexto(requisicao.rota()));
            stmt.setObject(7, requisicao.status(), Types.INTEGER);
            stmt.executeUpdate();
        }
    }

    // listar por ip este metodo resume o periodo por ip com os suspeitos e os que mais acessaram primeiro
    public List<AcessoSemLoginDTO> listarPorIp(int pagina, String ip, LocalDate dataInicial, LocalDate dataFinal,
                                               boolean apenasSuspeitos) throws SQLException {
        List<Object> parametros = new ArrayList<>();
        String sql = """
                SELECT l.ip,
                       (array_agg(l.navegador ORDER BY l.data_hora DESC) FILTER (WHERE l.navegador IS NOT NULL))[1] AS navegador,
                       COALESCE(SUM(l.quantidade) FILTER (WHERE l.tipo = 'CONTAGEM'), 0) AS requisicoes,
                       COALESCE(SUM(l.erros) FILTER (WHERE l.tipo = 'CONTAGEM'), 0) AS erros,
                       COUNT(*) FILTER (WHERE l.tipo = 'EVENTO') AS eventos,
                       COUNT(*) FILTER (WHERE l.suspeito) AS minutos_suspeitos,
                       MIN(l.data_hora) AS primeiro, MAX(l.data_hora) AS ultimo
                """ + agrupamento(ip, dataInicial, dataFinal, apenasSuspeitos, parametros)
                + " ORDER BY minutos_suspeitos DESC, requisicoes DESC, ultimo DESC, l.ip LIMIT " + POR_PAGINA + " OFFSET ?";
        parametros.add((long) pagina * POR_PAGINA);
        List<AcessoSemLoginDTO> acessos = new ArrayList<>();
        try (Connection conn = dataSource.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            preencher(stmt, parametros);
            try (ResultSet rs = stmt.executeQuery()) {
                // montar resumo le os totais de cada ip
                while (rs.next()) {
                    AcessoSemLoginDTO acesso = new AcessoSemLoginDTO();
                    acesso.setIp(rs.getString("ip"));
                    acesso.setNavegador(rs.getString("navegador"));
                    acesso.setRequisicoes(rs.getLong("requisicoes"));
                    acesso.setErros(rs.getLong("erros"));
                    acesso.setEventos(rs.getLong("eventos"));
                    acesso.setMinutosSuspeitos(rs.getLong("minutos_suspeitos"));
                    acesso.setPrimeiro(horario(rs.getTimestamp("primeiro")));
                    acesso.setUltimo(horario(rs.getTimestamp("ultimo")));
                    acessos.add(acesso);
                }
            }
        }
        return acessos;
    }

    // contar ips este metodo usa os mesmos filtros da lista para calcular as paginas
    public long contarIps(String ip, LocalDate dataInicial, LocalDate dataFinal, boolean apenasSuspeitos) throws SQLException {
        List<Object> parametros = new ArrayList<>();
        String sql = "SELECT COUNT(*) FROM (SELECT l.ip " + agrupamento(ip, dataInicial, dataFinal, apenasSuspeitos, parametros) + ") t";
        try (Connection conn = dataSource.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            preencher(stmt, parametros);
            try (ResultSet rs = stmt.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    // listar registros do ip este metodo devolve as contagens e os eventos de um ip do mais recente para o mais antigo
    public List<RegistroSemLoginDTO> listarRegistrosDoIp(String ip, LocalDate dataInicial, LocalDate dataFinal) throws SQLException {
        List<Object> parametros = new ArrayList<>();
        parametros.add(ip);
        String sql = "SELECT l.tipo, l.data_hora, l.navegador, l.quantidade, l.erros, l.rotas, l.suspeito, l.nivel, "
                + "l.mensagem, l.detalhes::text AS detalhes FROM public.\"LOGS_SEM_LOGIN\" l WHERE l.ip = ?"
                + periodo(dataInicial, dataFinal, parametros)
                + " ORDER BY l.data_hora DESC, l.id DESC LIMIT " + LIMITE_REGISTROS_DO_IP;
        List<RegistroSemLoginDTO> registros = new ArrayList<>();
        try (Connection conn = dataSource.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            preencher(stmt, parametros);
            try (ResultSet rs = stmt.executeQuery()) {
                // montar linhas le cada contagem ou evento do ip
                while (rs.next()) {
                    RegistroSemLoginDTO registro = new RegistroSemLoginDTO();
                    registro.setTipo(rs.getString("tipo"));
                    registro.setDataHora(horario(rs.getTimestamp("data_hora")));
                    registro.setNavegador(rs.getString("navegador"));
                    registro.setQuantidade(rs.getInt("quantidade"));
                    registro.setErros(rs.getInt("erros"));
                    registro.setRotas(rs.getString("rotas"));
                    registro.setSuspeito(rs.getBoolean("suspeito"));
                    registro.setNivel(rs.getString("nivel"));
                    registro.setMensagem(rs.getString("mensagem"));
                    registro.setDetalhes(rs.getString("detalhes"));
                    registros.add(registro);
                }
            }
        }
        return registros;
    }

    // apagar antigos este metodo aplica o mesmo prazo de guarda dos outros logs
    public int apagarAntigos(Instant limite) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement("DELETE FROM public.\"LOGS_SEM_LOGIN\" WHERE data_hora < ?")) {
            stmt.setTimestamp(1, Timestamp.from(limite));
            return stmt.executeUpdate();
        }
    }

    // montar agrupamento este metodo junta tabela filtros e agrupamento por ip usados na lista e na contagem
    private String agrupamento(String ip, LocalDate dataInicial, LocalDate dataFinal, boolean apenasSuspeitos,
                               List<Object> parametros) {
        StringBuilder sql = new StringBuilder(" FROM public.\"LOGS_SEM_LOGIN\" l WHERE TRUE");
        // filtrar ip procura o trecho digitado em qualquer parte do endereco
        if (ip != null && !ip.isBlank()) {
            sql.append(" AND POSITION(LOWER(?) IN LOWER(l.ip)) > 0");
            parametros.add(ip.trim());
        }
        sql.append(periodo(dataInicial, dataFinal, parametros)).append(" GROUP BY l.ip");
        // mostrar so suspeitos mantem os ips que passaram do limite em algum minuto
        if (apenasSuspeitos) sql.append(" HAVING COUNT(*) FILTER (WHERE l.suspeito) > 0");
        return sql.toString();
    }

    // filtrar periodo este metodo considera os dias inteiros no horario de brasilia
    private String periodo(LocalDate dataInicial, LocalDate dataFinal, List<Object> parametros) {
        StringBuilder sql = new StringBuilder();
        if (dataInicial != null) {
            sql.append(" AND l.data_hora >= ?");
            parametros.add(Timestamp.from(dataInicial.atStartOfDay(FUSO_LOGS).toInstant()));
        }
        if (dataFinal != null) {
            sql.append(" AND l.data_hora < ?");
            parametros.add(Timestamp.from(dataFinal.plusDays(1).atStartOfDay(FUSO_LOGS).toInstant()));
        }
        return sql.toString();
    }

    // preencher parametros este metodo coloca os valores dos filtros na consulta na mesma ordem em que foram montados
    private void preencher(PreparedStatement stmt, List<Object> parametros) throws SQLException {
        for (int i = 0; i < parametros.size(); i++) stmt.setObject(i + 1, parametros.get(i));
    }

    // converter horario este metodo passa o instante salvo para o horario de brasilia
    private LocalDateTime horario(Timestamp valor) {
        return valor == null ? null : valor.toInstant().atZone(FUSO_LOGS).toLocalDateTime();
    }
}
