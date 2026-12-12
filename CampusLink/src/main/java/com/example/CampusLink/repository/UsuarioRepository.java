// banco de usuarios centraliza cadastro acesso dados pessoais e historico
package com.example.CampusLink.repository;

import com.example.CampusLink.dto.Admin.loginAdminDTO;
import com.example.CampusLink.config.ContextoRequisicao;
import com.example.CampusLink.dto.Admin.AuditoriaLogDTO;
import com.example.CampusLink.dto.Admin.RequisicaoLogDTO;
import com.example.CampusLink.dto.Admin.SessaoLogDTO;
import com.example.CampusLink.dto.Aluno.loginAlunoDTO;
import com.example.CampusLink.dto.Professor.loginProfessorDTO;
import com.example.CampusLink.dto.DadosUsuarioDTO;
import com.example.CampusLink.service.MascaraEmail;
import com.example.CampusLink.service.SupabaseStorageService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.slf4j.helpers.MessageFormatter;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

// persistencia de contas esta classe grava perfis senhas sessoes e exclusoes com seus vinculos
@Repository
public class UsuarioRepository {

    // o historico usa instantes; consultas e tela usam o mesmo horario de Brasilia
    public static final ZoneId FUSO_LOGS = ZoneId.of("America/Sao_Paulo");
    private static final String SQL_SESSOES_ENCERRADAS = """
            FROM public."LOGS_SESSOES" s
            LEFT JOIN public."USUARIOS" u ON u.id = s.usuario_id
            WHERE s.status IN ('ENCERRADA', 'EXPIRADA', 'INTERROMPIDA') AND s.fim IS NOT NULL
              AND s.historico_gerado_em IS NOT NULL
            """;
    // ultima atividade e o mais recente entre o ultimo pedido marcado e o ultimo evento gravado
    private static final String SQL_ULTIMA_ATIVIDADE = """
            GREATEST(s.ultima_atividade,
                (SELECT MAX(e.data_hora) FROM public."LOGS_EVENTOS" e WHERE e.sessao_log_id = s.sessao_log_id))
            """;
    // sessoes perdidas ficam sem atividade alem do maior tempo de expiracao (30 min de visitante) com folga
    static final int MINUTOS_SESSAO_ORFA = 35;
    // texto do historico junta os eventos da sessao em ordem e e usado tanto na consolidacao quanto na sessao ativa
    // os detalhes juntam as colunas da requisicao com os dados extras do json, no mesmo formato lido pela tela
    private static final String SQL_TEXTO_LOG = """
            COALESCE(( SELECT string_agg(concat_ws(' ', e.data_hora::text, '[' || e.nivel || ']', e.classe,
            'eventoId=' || e.id, 'operacao=' || e.operacao, 'operacaoId=' || e.operacao_id, e.mensagem,
            E'\nDetalhes: ' || NULLIF(jsonb_strip_nulls(jsonb_build_object('ip', e.ip, 'metodo', e.metodo, 'rota', e.rota,
                'status', e.status, 'perfil', e.perfil, 'navegador', e.navegador)) || COALESCE(e.detalhes, '{}'::jsonb), '{}'::jsonb)::text,
            E'\nExcecao: ' || e.excecao), E'\n' ORDER BY e.data_hora, e.id)
            FROM public."LOGS_EVENTOS" e WHERE e.sessao_log_id = s.sessao_log_id), '')
            """;
    // sessao ativa e a que ainda nao foi encerrada e teve atividade dentro do tempo de expiracao de 15 minutos
    private static final String SQL_SESSOES_ATIVAS = """
            FROM public."LOGS_SESSOES" s
            LEFT JOIN public."USUARIOS" u ON u.id = s.usuario_id
            WHERE s.status = 'ATIVA' AND s.fim IS NULL
              AND\s""" + SQL_ULTIMA_ATIVIDADE + " >= now() - interval '15 minutes'";

    // listar sessoes ativas este metodo devolve as 50 sessoes abertas com atividade mais recente para o acompanhamento em tempo real
    public List<SessaoLogDTO> listarSessoesAtivas() throws SQLException {
        String sql = "SELECT s.sessao_log_id, s.usuario_id, u.nome, s.inicio, s.fim, s.status, "
                + SQL_ULTIMA_ATIVIDADE + " AS ultima "
                + SQL_SESSOES_ATIVAS + " ORDER BY ultima DESC LIMIT 50";
        List<SessaoLogDTO> sessoes = new ArrayList<>();
        try (Connection conn = dataSource.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            // montar sessoes ativas le os dados basicos e o horario da ultima atividade
            while (rs.next()) {
                SessaoLogDTO sessao = lerSessaoLog(rs);
                sessao.setUltimaAtividade(rs.getTimestamp("ultima").toInstant().atZone(FUSO_LOGS).toLocalDateTime());
                sessoes.add(sessao);
            }
        }
        return sessoes;
    }

    // buscar sessao ativa este metodo monta o texto do historico na hora porque a sessao ainda nao foi consolidada
    public SessaoLogDTO buscarSessaoAtiva(UUID id) throws SQLException {
        String sql = "SELECT s.sessao_log_id, s.usuario_id, u.nome, s.inicio, s.fim, s.status, " + SQL_TEXTO_LOG + " AS log_completo "
                + SQL_SESSOES_ATIVAS + " AND s.sessao_log_id = ?";
        try (Connection conn = dataSource.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setObject(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                // recusar sessao inexistente devolve nulo quando a sessao nao esta mais ativa
                if (!rs.next()) return null;
                SessaoLogDTO sessao = lerSessaoLog(rs);
                sessao.setLogCompleto(rs.getString("log_completo"));
                return sessao;
            }
        }
    }

    // consultar apenas os resumos evita carregar o texto completo durante a paginacao
    public List<SessaoLogDTO> listarSessoesEncerradas(int pagina, String busca, Long usuarioId,
            LocalDate dataInicial, LocalDate dataFinal, Integer duracaoMin, Integer duracaoMax) throws SQLException {
        List<Object> parametros = new ArrayList<>();
        String sql = "SELECT s.sessao_log_id, s.usuario_id, u.nome, s.inicio, s.fim, s.status "
                + filtrosSessoes(busca, usuarioId, dataInicial, dataFinal, duracaoMin, duracaoMax, parametros)
                + " ORDER BY s.fim DESC, s.sessao_log_id DESC LIMIT 10 OFFSET ?";
        parametros.add((long) pagina * 10);
        List<SessaoLogDTO> sessoes = new ArrayList<>();
        try (Connection conn = dataSource.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            preencherParametrosSessoes(stmt, parametros);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) sessoes.add(lerSessaoLog(rs));
            }
        }
        return sessoes;
    }

    // contar sessoes encerradas este metodo usa os mesmos filtros da lista para calcular o total de paginas
    public long contarSessoesEncerradas(String busca, Long usuarioId, LocalDate dataInicial,
            LocalDate dataFinal, Integer duracaoMin, Integer duracaoMax) throws SQLException {
        List<Object> parametros = new ArrayList<>();
        String sql = "SELECT COUNT(*) "
                + filtrosSessoes(busca, usuarioId, dataInicial, dataFinal, duracaoMin, duracaoMax, parametros);
        try (Connection conn = dataSource.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            preencherParametrosSessoes(stmt, parametros);
            try (ResultSet rs = stmt.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    // o detalhe tambem exige encerramento e consolidacao mesmo quando acessado pela URL
    public SessaoLogDTO buscarSessaoEncerrada(UUID id) throws SQLException {
        String sql = "SELECT s.sessao_log_id, s.usuario_id, u.nome, s.inicio, s.fim, s.status, s.log_completo "
                + SQL_SESSOES_ENCERRADAS + " AND s.sessao_log_id = ?";
        try (Connection conn = dataSource.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setObject(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) return null;
                SessaoLogDTO sessao = lerSessaoLog(rs);
                sessao.setLogCompleto(rs.getString("log_completo"));
                return sessao;
            }
        }
    }

    // compartilhar os filtros mantem a contagem e a lista com os mesmos resultados
    private String filtrosSessoes(String busca, Long usuarioId, LocalDate dataInicial, LocalDate dataFinal,
            Integer duracaoMin, Integer duracaoMax, List<Object> parametros) {
        StringBuilder sql = new StringBuilder(SQL_SESSOES_ENCERRADAS);
        // pesquisar texto procura nome codigos e datas no horario de brasilia ou as sessoes por onde o ip passou
        if (busca != null && !busca.isBlank()) {
            sql.append("""
                    AND (POSITION(LOWER(?) IN LOWER(CONCAT_WS(' ', u.nome, s.usuario_id::text, s.sessao_log_id::text,
                        to_char(s.inicio AT TIME ZONE 'America/Sao_Paulo', 'DD/MM/YYYY HH24:MI:SS'),
                        to_char(s.fim AT TIME ZONE 'America/Sao_Paulo', 'DD/MM/YYYY HH24:MI:SS'),
                        to_char(s.inicio AT TIME ZONE 'America/Sao_Paulo', 'YYYY-MM-DD'),
                        to_char(s.fim AT TIME ZONE 'America/Sao_Paulo', 'YYYY-MM-DD')))) > 0
                    OR EXISTS (SELECT 1 FROM public."LOGS_EVENTOS" e WHERE e.sessao_log_id = s.sessao_log_id AND e.ip = ?))
                    """);
            parametros.add(busca.trim());
            parametros.add(busca.trim());
        }
        // filtrar usuario limita ao codigo informado
        if (usuarioId != null) {
            sql.append(" AND s.usuario_id = ?");
            parametros.add(usuarioId);
        }
        // filtrar inicio do periodo comeca no primeiro instante do dia em brasilia
        if (dataInicial != null) {
            sql.append(" AND COALESCE(s.inicio, s.fim) >= ?");
            parametros.add(Timestamp.from(dataInicial.atStartOfDay(FUSO_LOGS).toInstant()));
        }
        // filtrar fim do periodo inclui o dia final inteiro
        if (dataFinal != null) {
            sql.append(" AND COALESCE(s.inicio, s.fim) < ?");
            parametros.add(Timestamp.from(dataFinal.plusDays(1).atStartOfDay(FUSO_LOGS).toInstant()));
        }
        // filtrar duracao minima converte minutos em segundos
        if (duracaoMin != null) {
            sql.append(" AND EXTRACT(EPOCH FROM (s.fim - s.inicio)) >= ?");
            parametros.add(duracaoMin.longValue() * 60);
        }
        // filtrar duracao maxima converte minutos em segundos
        if (duracaoMax != null) {
            sql.append(" AND EXTRACT(EPOCH FROM (s.fim - s.inicio)) <= ?");
            parametros.add(duracaoMax.longValue() * 60);
        }
        return sql.toString();
    }

    // preencher parametros este metodo envia os valores dos filtros na mesma ordem em que foram montados
    private void preencherParametrosSessoes(PreparedStatement stmt, List<Object> parametros) throws SQLException {
        for (int i = 0; i < parametros.size(); i++) stmt.setObject(i + 1, parametros.get(i));
    }

    // ler sessao este metodo converte a linha do banco em dto com horarios de brasilia
    private SessaoLogDTO lerSessaoLog(ResultSet rs) throws SQLException {
        SessaoLogDTO sessao = new SessaoLogDTO();
        sessao.setSessaoLogId(rs.getObject("sessao_log_id", UUID.class));
        sessao.setUsuarioId(rs.getObject("usuario_id", Long.class));
        sessao.setNomeUsuario(rs.getString("nome"));
        sessao.setStatus(rs.getString("status"));
        Timestamp inicio = rs.getTimestamp("inicio");
        Timestamp fim = rs.getTimestamp("fim");
        if (inicio != null) sessao.setInicio(inicio.toInstant().atZone(FUSO_LOGS).toLocalDateTime());
        if (fim != null) sessao.setFim(fim.toInstant().atZone(FUSO_LOGS).toLocalDateTime());
        return sessao;
    }

    private static final Logger logger = LoggerFactory.getLogger(UsuarioRepository.class);
    // fila de logs: uma thread so grava os eventos no banco em ordem, fora da requisicao
    private Executor gravadorDeLogs = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("gravador-logs").daemon(true).factory());

    @Autowired
    private DataSource dataSource;

    @Autowired
    private SupabaseStorageService storage;

    // consultar dados pessoais ativos este metodo busca o cadastro e o identificador da conta pelo email
    public DadosUsuarioDTO consultarDadosPessoais(String email) throws SQLException {
        String sql = """
                SELECT u.id, u.nome, u.email, u.datanasc, u.perfil, u.created_at,
                       COALESCE(a.rgm, p.matricula, adm.matricula) AS identificador
                FROM public."USUARIOS" u
                LEFT JOIN public."ALUNOS" a ON a.id_usuario = u.id
                LEFT JOIN public."PROFESSORES" p ON p.id_usuario = u.id
                LEFT JOIN public."ADMINISTRADOR" adm ON adm.id_usuario = u.id
                WHERE LOWER(u.email) = ? AND u.status = true
                """;

        // buscar dados pessoais consulta o usuario pelo email normalizado
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, normalizarEmail(email));

            // ler dados pessoais abre o resultado da consulta do usuario
            try (ResultSet rs = stmt.executeQuery()) {
                // retornar dados pessoais monta os dados do usuario encontrado
                if (rs.next()) {
                    DadosUsuarioDTO dadosUsuario = new DadosUsuarioDTO();
                    dadosUsuario.setId(rs.getLong("id"));
                    dadosUsuario.setNome(rs.getString("nome"));
                    dadosUsuario.setEmail(rs.getString("email"));
                    dadosUsuario.setDataNascimento(rs.getDate("datanasc").toLocalDate());
                    dadosUsuario.setPerfil(rs.getString("perfil"));
                    dadosUsuario.setIdentificador(rs.getString("identificador"));
                    dadosUsuario.setDataCadastro(rs.getDate("created_at").toLocalDate());

                    return dadosUsuario;
                }

                return null;
            }
        }
    }

    // verificar impedimentos para delete conta este metodo abre a consulta dos vinculos do usuario
    public boolean possuiVinculosParaExclusao(long idUsuario) throws SQLException {
        // conferir vinculos da conta abre a conexao para consultar impedimentos de exclusao
        try (Connection conn = dataSource.getConnection()) {
            return possuiVinculosParaExclusao(conn, idUsuario);
        }
    }

    // consultar impedimentos de exclusao este metodo verifica turmas materiais e eventos sob responsabilidade do professor
    private boolean possuiVinculosParaExclusao(Connection conn, long idUsuario) throws SQLException {
        String sql = """
                SELECT EXISTS (
                    SELECT 1 FROM public."PROFESSORES" p WHERE p.id_usuario = ? AND (
                        EXISTS (SELECT 1 FROM public."TURMAS" t WHERE t.id_proprietario = p.id)
                        OR EXISTS (SELECT 1 FROM public."CONTEUDOS" c WHERE c.id_professor = p.id AND c.status <> 'removido')
                        OR EXISTS (SELECT 1 FROM public."EVENTOS" e WHERE e.id_professor = p.id)
                    )
                )
                """;

        // consultar vinculos da conta prepara a busca pelo codigo do usuario
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, idUsuario);

            // ler vinculos da conta retorna se existem registros que impedem a exclusao
            try (ResultSet rs = stmt.executeQuery()) {
                rs.next();
                return rs.getBoolean(1);
            }
        }
    }

    // anonimizar dados pessoais este metodo confere a conta e troca os dados que identificam o titular por valores anonimos
    public void anonimizarDadosPessoais(long idUsuario, String email) throws SQLException {
        // anonimizar conta abre uma transacao para que todas as trocas acontecam juntas
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);

            // delete dados pessoais confere os impedimentos e tenta excluir a conta com seus registros
            try {

                // proteger administradores bloqueia alteracoes simultaneas na tabela durante a exclusao
                try (PreparedStatement stmt = conn.prepareStatement(
                        "LOCK TABLE public.\"ADMINISTRADOR\" IN SHARE ROW EXCLUSIVE MODE")) {

                    stmt.execute();
                }

                // buscar conta para delete confere codigo e email e bloqueia o registro durante a operacao
                try (PreparedStatement stmt = conn.prepareStatement(
                        "SELECT id FROM public.\"USUARIOS\" WHERE id = ? AND LOWER(email) = ? FOR UPDATE")) {

                    stmt.setLong(1, idUsuario);
                    stmt.setString(2, normalizarEmail(email));

                    // ler conta para delete abre o resultado da consulta da conta
                    try (ResultSet rs = stmt.executeQuery()) {
                        // impedir delete de conta inexistente avisa quando codigo e email nao identificam uma conta
                        if (!rs.next()) {
                            throw new IllegalStateException("Conta não encontrada.");
                        }
                    }
                }

                // impedir anonimizar administrador exige que contas administrativas sejam encerradas por outro admin
                impedirExclusaoProprioAdministrador(conn, idUsuario);

                // limpar materiais removidos apaga os materiais que ja estavam removidos e seus arquivos
                excluirMateriaisRemovidos(conn, idUsuario);

                // manter historico anonimo turmas progresso chamados e aceites continuam ligados a conta sem identificacao
                executarExclusao(conn, "DELETE FROM public.\"TURMA_ATIVIDADE\" WHERE id_usuario = ?", idUsuario);
                // revogar aceites registra a data de encerramento nos aceites ativos dos termos
                executarExclusao(conn, """
                        UPDATE public."CONSENTIMENTOS" SET revogado_em = now()
                        WHERE id_usuario = ? AND revogado_em IS NULL
                        """, idUsuario);

                // anonimizar email nos logs troca o email do titular por [anonimizado] nos registros de seguranca
                anonimizarLogs(conn, normalizarEmail(email));

                // anonimizar rgm e matricula troca o identificador academico por ANON seguido do id interno
                executarExclusao(conn, "UPDATE public.\"ALUNOS\" SET rgm = 'ANON-' || id WHERE id_usuario = ?", idUsuario);
                executarExclusao(conn, "UPDATE public.\"PROFESSORES\" SET matricula = 'ANON-' || id WHERE id_usuario = ?", idUsuario);
                // anonimizar cadastro troca nome email nascimento e senha e marca a conta como inativa e anonimizada
                executarExclusao(conn, """
                        UPDATE public."USUARIOS"
                        SET nome = 'Usuário removido', email = NULL, datanasc = DATE '1900-01-01',
                            senha = '!anonimizado', status = false, anonimizado_em = now()
                        WHERE id = ?
                        """, idUsuario);

                conn.commit();

            } catch (SQLException | RuntimeException e) {
                // desfazer anonimizacao cancela todas as alteracoes quando algum passo falha
                try {
                    conn.rollback();

                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }

                throw e;
            }
        }
    }

    // impedir delete da propria conta administrativa este metodo exige que outro administrador realize a exclusao
    private void impedirExclusaoProprioAdministrador(Connection conn, long idUsuario) throws SQLException {
        String sql = "SELECT master FROM public.\"ADMINISTRADOR\" WHERE id_usuario = ?";

        // conferir delete de administrador consulta o perfil administrativo da conta
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, idUsuario);

            // ler perfil administrativo abre o resultado da consulta de administrador
            try (ResultSet rs = stmt.executeQuery()) {
                // impedir delete da propria conta administrativa exige outro administrador para realizar a exclusao
                if (rs.next()) {
                    // proteger administrador master exige outro administrador master para excluir a conta
                    if (rs.getBoolean("master")) {
                        throw new IllegalStateException("Sua conta de administrador master só pode ser excluída por outro administrador master.");
                    }

                    throw new IllegalStateException("Sua conta de administrador deve ser excluída por outro administrador na página de gerenciamento de usuários.");
                }
            }
        }
    }

    // executar limpeza de dados pessoais este metodo preenche os identificadores e executa a alteracao recebida
    private void executarExclusao(Connection conn, String sql, long... ids) throws SQLException {
        // executar delete no banco preenche os codigos e executa a consulta de exclusao
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            for (int i = 0; i < ids.length; i++) {
                stmt.setLong(i + 1, ids[i]);
            }

            stmt.executeUpdate();
        }
    }

    // anonimizar registros este metodo troca o email do titular por [anonimizado] nos logs de eventos e de sessoes
    private void anonimizarLogs(Connection conn, String email) throws SQLException {
        // tratar email como texto literal o prefixo ***= impede que o banco interprete ponto ou mais como expressao
        String padrao = "***=" + email;
        String contem = "%" + email + "%";

        // anonimizar logs de eventos troca o email nas mensagens excecoes e detalhes
        try (PreparedStatement stmt = conn.prepareStatement("""
                UPDATE public."LOGS_EVENTOS"
                SET mensagem = regexp_replace(mensagem, ?, '[anonimizado]', 'gi'),
                    excecao = regexp_replace(excecao, ?, '[anonimizado]', 'gi'),
                    detalhes = regexp_replace(detalhes::text, ?, '[anonimizado]', 'gi')::jsonb
                WHERE mensagem ILIKE ? OR excecao ILIKE ? OR detalhes::text ILIKE ?
                """)) {
            stmt.setString(1, padrao);
            stmt.setString(2, padrao);
            stmt.setString(3, padrao);
            stmt.setString(4, contem);
            stmt.setString(5, contem);
            stmt.setString(6, contem);
            stmt.executeUpdate();
        }

        // anonimizar logs de sessoes troca o email no historico completo das sessoes
        try (PreparedStatement stmt = conn.prepareStatement("""
                UPDATE public."LOGS_SESSOES"
                SET log_completo = regexp_replace(log_completo, ?, '[anonimizado]', 'gi')
                WHERE log_completo ILIKE ?
                """)) {
            stmt.setString(1, padrao);
            stmt.setString(2, contem);
            stmt.executeUpdate();
        }
    }

    // delete materiais removidos da conta este metodo apaga anexos armazenados e registros ligados aos materiais do professor
    private void excluirMateriaisRemovidos(Connection conn, long idUsuario) throws SQLException {
        String conteudos = """
                SELECT c.id FROM public."CONTEUDOS" c
                JOIN public."PROFESSORES" p ON p.id = c.id_professor
                WHERE p.id_usuario = ? AND c.status = 'removido' FOR UPDATE OF c
                """;

        // buscar materiais removidos consulta os conteudos do usuario que devem ser apagados
        try (PreparedStatement stmt = conn.prepareStatement(conteudos)) {
            stmt.setLong(1, idUsuario);

            // delete materiais removidos percorre os conteudos e apaga seus arquivos e vinculos
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    long idConteudo = rs.getLong("id");

                    // buscar arquivos do material consulta os caminhos dos arquivos do conteudo
                    try (PreparedStatement arquivos = conn.prepareStatement(
                            "SELECT bucket_id, storage_path FROM public.\"ARQUIVOS\" WHERE id_conteudo = ?")) {

                        arquivos.setLong(1, idConteudo);

                        // delete arquivos armazenados percorre os resultados e apaga os arquivos do armazenamento
                        try (ResultSet files = arquivos.executeQuery()) {
                            while (files.next()) {
                                storage.excluir(files.getString("bucket_id"), files.getString("storage_path"));
                            }
                        }
                    }

                    executarExclusao(conn, "DELETE FROM public.\"ARQUIVOS\" WHERE id_conteudo = ?", idConteudo);
                    executarExclusao(conn, "DELETE FROM public.\"EVENTO_CONTEUDO\" WHERE id_conteudo = ?", idConteudo);
                    executarExclusao(conn, "DELETE FROM public.\"DENUNCIAS\" WHERE id_conteudo = ?", idConteudo);
                    executarExclusao(conn, "DELETE FROM public.\"PROGRESSO_CONTEUDO\" WHERE id_conteudo = ?", idConteudo);
                    executarExclusao(conn, "DELETE FROM public.\"CONTEUDOS\" WHERE id = ?", idConteudo);
                }
            }
        }
    }

    // cadastrar usuario no banco este metodo grava a conta ativa e o perfil de aluno ou professor
    public void InsertCadastroUsuarioIntoBD(String Tipo, String IDENTIFICADOR, String NOME, String EMAIL, String DATANASC, String SENHA) throws SQLException {
        String emailNormalizado = normalizarEmail(EMAIL);
        String tabelaEspecifica;
        String colunaIdentificador;

        // cadastrar aluno escolhe a tabela de alunos e o identificador rgm
        if (Tipo.equalsIgnoreCase("Aluno")) {
            tabelaEspecifica = "ALUNOS";
            colunaIdentificador = "rgm";

        }
        // cadastrar professor escolhe a tabela de professores e o identificador matricula
        else if (Tipo.equalsIgnoreCase("Professor")) {
            tabelaEspecifica = "PROFESSORES";
            colunaIdentificador = "matricula";

        } else {
            throw new IllegalArgumentException("Tipo de usuário inválido: " + Tipo);
        }

        String sqlUsuario = "INSERT INTO public.\"USUARIOS\" (\"nome\", \"email\", \"datanasc\", \"senha\", \"perfil\", \"status\") "
                + "VALUES (?, ?, ?, ?, ?, ?)";

        String sqlEspecifico = "INSERT INTO public.\"" + tabelaEspecifica + "\" "
                + "(\"id_usuario\", \"" + colunaIdentificador + "\") VALUES (?, ?)";

        // registrar aceite dos termos grava a versao vigente e seu hash junto com o cadastro
        String sqlAceiteTermos = """
                INSERT INTO public."CONSENTIMENTOS" (id_usuario, tipo, id_termo, hash_sha256)
                SELECT ?, 'termos_uso', id, hash_sha256
                FROM public."TERMOS_VERSOES"
                ORDER BY publicado_em DESC, id DESC
                LIMIT 1
                """;

        // cadastrar usuario abre a transacao e confirma o cadastro do usuario e do perfil
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);

            // gravar cadastro do usuario preenche os dados pessoais e recupera o codigo criado
            try (PreparedStatement stmt = conn.prepareStatement(sqlUsuario, Statement.RETURN_GENERATED_KEYS)) {
                stmt.setString(1, NOME);
                stmt.setString(2, emailNormalizado);
                stmt.setDate(3, java.sql.Date.valueOf(java.time.LocalDate.parse(DATANASC)));
                stmt.setString(4, SENHA);
                stmt.setString(5, tabelaEspecifica);
                stmt.setBoolean(6, true);

                // conferir cadastro do usuario avisa quando nenhum usuario foi inserido
                if (stmt.executeUpdate() == 0) {
                    throw new SQLException("Nenhum usuário foi inserido.");
                }

                // ler codigo do novo usuario recupera o codigo para cadastrar o perfil
                try (ResultSet generatedKeys = stmt.getGeneratedKeys()) {
                    // conferir codigo do novo usuario avisa quando o banco nao retorna o codigo criado
                    if (!generatedKeys.next()) {
                        throw new SQLException("Não foi possível obter o id do usuário inserido.");
                    }

                    long idUsuario = generatedKeys.getLong(1);

                    // cadastrar perfil do usuario grava o identificador junto ao codigo do usuario
                    try (PreparedStatement stmt2 = conn.prepareStatement(sqlEspecifico)) {
                        stmt2.setLong(1, idUsuario);
                        stmt2.setString(2, IDENTIFICADOR);
                        stmt2.executeUpdate();
                    }

                    // registrar aceite no cadastro grava o aceite da versao vigente dos termos na mesma transacao do usuario
                    try (PreparedStatement stmt3 = conn.prepareStatement(sqlAceiteTermos)) {
                        stmt3.setLong(1, idUsuario);
                        // exigir termo publicado desfaz o cadastro quando nao ha versao dos termos para aceitar
                        if (stmt3.executeUpdate() == 0) {
                            throw new SQLException("Nenhuma versão dos termos publicada para registrar o aceite.");
                        }
                    }
                }
            }

            conn.commit();

        } catch (SQLException e) {
            throw e;
        }
    }

    // registrar evento no historico este metodo grava a ocorrencia e atualiza sessoes ja encerradas
    public void InserirLogsNoBD(UUID sessaoLogId, String nivel, String classe, String operacao,
                                UUID operacaoId, String mensagem, String detalhes, String excecao) throws SQLException {
        // evitar duplicata deixa so a linha da auditoria quando o sucesso acontece numa rota anotada com @Auditoria
        // avisos e erros continuam gravados porque trazem o motivo tecnico da falha
        if ("INFO".equals(nivel) && ContextoRequisicao.rotaComAuditoria()) return;
        // usar pedido atual preenche ip rota navegador perfil e o id de correlacao dos eventos gravados durante uma requisicao
        UUID idDoPedido = ContextoRequisicao.id();
        enfileirarEventoLog(sessaoLogId, nivel, classe, operacao, idDoPedido != null ? idDoPedido : operacaoId, mensagem,
                detalhes, excecao, ContextoRequisicao.atual());
    }

    // gravar evento de acesso este metodo salva login 2fa logout e troca de senha, que ficam no lugar da linha da auditoria
    public void inserirEventoDeAcesso(String nivel, String classe, String operacao, String mensagem, String detalhes) {
        enfileirarEventoLog(null, nivel, classe, operacao, ContextoRequisicao.id(), mensagem, detalhes, null, ContextoRequisicao.atual());
    }

    // gravar auditoria este metodo salva a acao de quem esta logado com os dados do pedido em colunas e o id de correlacao
    public void inserirAuditoria(UUID sessaoLogId, AuditoriaLogDTO registro) {
        enfileirarEventoLog(sessaoLogId, registro.nivel(), registro.classe(), registro.operacao(), ContextoRequisicao.id(),
                registro.mensagem(), registro.detalhes(), registro.excecao(), registro.requisicao());
    }

    // enfileirar evento este metodo le a sessao do pedido agora e deixa a gravacao no banco para a fila de logs
    // a tela nao espera o banco e nenhuma rota get chega a gravar dados durante a requisicao (csrf por tipo de requisicao)
    private void enfileirarEventoLog(UUID sessaoLogId, String nivel, String classe, String operacao, UUID operacaoId,
                                     String mensagem, String detalhes, String excecao, RequisicaoLogDTO requisicao) {
        UUID sessao = sessaoLogId != null ? sessaoLogId
                : MDC.get("sessaoLogId") != null ? UUID.fromString(MDC.get("sessaoLogId")) : null;
        try {
            gravadorDeLogs.execute(() -> {
                // gravar na fila registra a falha no console, porque ja nao existe requisicao para avisar
                try {
                    gravarEventoLog(sessao, nivel, classe, operacao, operacaoId, mensagem, detalhes, excecao, requisicao);
                } catch (Exception e) {
                    logger.error("Erro ao gravar evento de log no banco. operacao={}", operacao, e);
                }
            });
        } catch (RejectedExecutionException filaFechada) {
            // fila fechada no desligamento deixa o evento so no console, sem gravar dentro da requisicao
            logger.warn("Evento de log descartado no desligamento. operacao={} mensagem={}", operacao, mensagem);
        }
    }

    // esvaziar fila de logs este metodo espera os eventos pendentes serem gravados antes de a aplicacao parar
    @PreDestroy
    public void esvaziarFilaDeLogs() throws InterruptedException {
        if (gravadorDeLogs instanceof ExecutorService fila) {
            fila.shutdown();
            if (!fila.awaitTermination(10, TimeUnit.SECONDS)) logger.warn("Fila de logs nao terminou de gravar no desligamento.");
        }
    }

    // gravar evento este metodo guarda o evento e refaz o historico quando a sessao ja estava encerrada
    private void gravarEventoLog(UUID sessaoLogId, String nivel, String classe, String operacao, UUID operacaoId,
                                 String mensagem, String detalhes, String excecao, RequisicaoLogDTO requisicao) throws SQLException {

        // identificar sessao do registro usa a sessao atual quando nenhum codigo foi informado
        if (sessaoLogId == null && MDC.get("sessaoLogId") != null) {
            sessaoLogId = UUID.fromString(MDC.get("sessaoLogId"));
        }

        // gravar registro de atividade abre uma transacao para o evento e o historico da sessao
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);

            // salvar evento da sessao tenta gravar o evento e atualizar o historico antes de confirmar
            try {
                boolean encerrada = sessaoLogId != null && bloquearSessaoLog(conn, sessaoLogId);

                inserirEventoLog(conn, sessaoLogId, nivel, classe, operacao, operacaoId, mensagem, detalhes, excecao, requisicao);

                // atualizar sessao encerrada refaz o historico quando chega um registro depois do encerramento
                if (encerrada) {
                    atualizarHistoricoSessao(conn, sessaoLogId);
                }

                conn.commit();

            } catch (SQLException | RuntimeException e) {
                desfazerTransacaoLog(conn, e);
                throw e;
            }
        }
    }

    // finalizar registro da sessao este metodo grava o periodo de acesso e consolida o historico de uma sessao encerrada pelo sistema
    public void finalizarSessaoLog(UUID sessaoLogId, Instant inicio, Instant fim, String email) throws SQLException {
        finalizarSessaoLog(sessaoLogId, inicio, fim, email, false);
    }

    // finalizar registro da sessao este metodo diferencia a saida do usuario da expiracao por inatividade
    // sessao de visitante sem nenhum evento nao e gravada, para a lista mostrar so acessos que tiveram algo a registrar
    public void finalizarSessaoLog(UUID sessaoLogId, Instant inicio, Instant fim, String email, boolean expirou) throws SQLException {
        String status = expirou ? "EXPIRADA" : "ENCERRADA";
        String mensagem = expirou ? "Sessao expirada por inatividade. Historico consolidado."
                : "Sessao encerrada. Historico consolidado.";
        String sql = """
                UPDATE public."LOGS_SESSOES"
                SET usuario_id = COALESCE(usuario_id,
                        (SELECT id FROM public."USUARIOS" WHERE LOWER(email) = ?)),
                    inicio = ?, fim = ?, status = '%s'
                WHERE sessao_log_id = ?
                """.formatted(status);

        // finalizar historico da sessao abre uma transacao para registrar o encerramento
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);

            // gravar fim da sessao tenta registrar o encerramento e consolidar seu historico
            try {
                // ignorar visitante sem registro evita criar uma sessao vazia so com o encerramento
                if (email == null && !existeSessaoLog(conn, sessaoLogId)) {
                    conn.rollback();
                    return;
                }
                // registrar encerramento da sessao grava o evento de encerramento se a sessao ainda estava aberta
                if (!bloquearSessaoLog(conn, sessaoLogId)) {
                    inserirEventoLog(
                            conn,
                            sessaoLogId,
                            "INFO",
                            "SessaoLogListener",
                            "sessionDestroyed",
                            null,
                            mensagem,
                            null,
                            null,
                            null
                    );

                    // salvar periodo da sessao grava o email e os horarios de inicio e fim
                    try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                        stmt.setString(1, email == null ? null : normalizarEmail(email));
                        stmt.setTimestamp(2, Timestamp.from(inicio));
                        stmt.setTimestamp(3, Timestamp.from(fim));
                        stmt.setObject(4, sessaoLogId);
                        stmt.executeUpdate();
                    }
                }

                atualizarHistoricoSessao(conn, sessaoLogId);
                conn.commit();

            } catch (SQLException | RuntimeException e) {
                desfazerTransacaoLog(conn, e);
                throw e;
            }
        }
    }

    // apagar logs antigos este metodo remove eventos anteriores ao limite e depois as sessoes antigas que ficaram sem eventos
    public int[] apagarLogsAntigos(Instant limite) throws SQLException {
        String eventos = "DELETE FROM public.\"LOGS_EVENTOS\" WHERE data_hora < ?";
        String sessoes = """
                DELETE FROM public."LOGS_SESSOES" s
                WHERE COALESCE(s.fim, s.inicio) < ?
                  AND NOT EXISTS (SELECT 1 FROM public."LOGS_EVENTOS" e WHERE e.sessao_log_id = s.sessao_log_id)
                """;

        // apagar em uma transacao garante que eventos e sessoes saiam juntos ou nada seja apagado
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            // executar limpeza apaga primeiro os eventos por causa da chave estrangeira para a sessao
            try (PreparedStatement apagarEventos = conn.prepareStatement(eventos);
                 PreparedStatement apagarSessoes = conn.prepareStatement(sessoes)) {
                apagarEventos.setTimestamp(1, Timestamp.from(limite));
                int eventosApagados = apagarEventos.executeUpdate();
                apagarSessoes.setTimestamp(1, Timestamp.from(limite));
                int sessoesApagadas = apagarSessoes.executeUpdate();
                conn.commit();
                return new int[]{eventosApagados, sessoesApagadas};
            } catch (SQLException | RuntimeException e) {
                desfazerTransacaoLog(conn, e);
                throw e;
            }
        }
    }

    // buscar codigo do usuario este metodo devolve o id da conta pelo email ou null quando o email nao tem cadastro
    public Long buscarIdPorEmail(String email) throws SQLException {
        String sql = "SELECT id FROM public.\"USUARIOS\" WHERE LOWER(email) = ?";
        try (Connection conn = dataSource.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, normalizarEmail(email));
            // ler como numero comum aceita o id integer da tabela, o driver recusa Long direto em coluna integer
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? rs.getLong(1) : null;
            }
        }
    }

    // vincular usuario a sessao este metodo grava o dono da sessao ainda ativa e devolve o codigo do usuario
    public Long vincularUsuarioSessaoLog(UUID sessaoLogId, String email) throws SQLException {
        String sql = """
                INSERT INTO public."LOGS_SESSOES" (sessao_log_id, usuario_id)
                VALUES (?, (SELECT id FROM public."USUARIOS" WHERE LOWER(email) = ?))
                ON CONFLICT (sessao_log_id) DO UPDATE SET usuario_id = EXCLUDED.usuario_id
                RETURNING usuario_id
                """;
        try (Connection conn = dataSource.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setObject(1, sessaoLogId);
            stmt.setString(2, normalizarEmail(email));
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? rs.getObject(1, Long.class) : null;
            }
        }
    }

    // marcar atividade da sessao este metodo grava o horario do ultimo pedido de uma sessao ainda aberta
    public void marcarAtividadeSessaoLog(UUID sessaoLogId) throws SQLException {
        String sql = "UPDATE public.\"LOGS_SESSOES\" SET ultima_atividade = now() WHERE sessao_log_id = ? AND fim IS NULL";
        try (Connection conn = dataSource.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setObject(1, sessaoLogId);
            stmt.executeUpdate();
        }
    }

    // encerrar sessoes orfas este metodo fecha as sessoes que a aplicacao perdeu ao reiniciar ou cair sem avisar
    // o fim fica no horario da ultima atividade conhecida e o status INTERROMPIDA mostra que o encerramento nao foi normal
    public int encerrarSessoesOrfas() throws SQLException {
        String orfas = "SELECT s.sessao_log_id FROM public.\"LOGS_SESSOES\" s WHERE s.status = 'ATIVA' AND s.fim IS NULL "
                + "AND COALESCE(" + SQL_ULTIMA_ATIVIDADE + ", s.inicio) < now() - make_interval(mins => " + MINUTOS_SESSAO_ORFA + ")";
        String fechar = "UPDATE public.\"LOGS_SESSOES\" s SET fim = GREATEST(s.inicio, COALESCE(" + SQL_ULTIMA_ATIVIDADE
                + ", s.inicio)), status = 'INTERROMPIDA' WHERE s.sessao_log_id = ?";
        List<UUID> ids = new ArrayList<>();
        try (Connection conn = dataSource.getConnection(); PreparedStatement stmt = conn.prepareStatement(orfas);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) ids.add(rs.getObject(1, UUID.class));
        }
        int encerradas = 0;
        for (UUID id : ids) {
            // fechar cada sessao em sua propria transacao evita que uma falha desfaca as outras
            try (Connection conn = dataSource.getConnection()) {
                conn.setAutoCommit(false);
                try {
                    // pular sessao encerrada no meio do caminho respeita o encerramento normal que chegou antes
                    if (!bloquearSessaoLog(conn, id)) {
                        try (PreparedStatement stmt = conn.prepareStatement(fechar)) {
                            stmt.setObject(1, id);
                            stmt.executeUpdate();
                        }
                        inserirEventoLog(conn, id, "WARN", "SessaoLogListener", "sessaoInterrompida", null,
                                "Sessao interrompida sem encerramento (aplicacao reiniciada ou sessao perdida). Historico consolidado.",
                                null, null, null);
                        atualizarHistoricoSessao(conn, id);
                        encerradas++;
                    }
                    conn.commit();
                } catch (SQLException | RuntimeException e) {
                    desfazerTransacaoLog(conn, e);
                    throw e;
                }
            }
        }
        return encerradas;
    }

    // conferir registro da sessao este metodo informa se a sessao ja tem linha no historico
    private boolean existeSessaoLog(Connection conn, UUID sessaoLogId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("SELECT 1 FROM public.\"LOGS_SESSOES\" WHERE sessao_log_id = ?")) {
            stmt.setObject(1, sessaoLogId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        }
    }

    // reservar registro da sessao este metodo garante a existencia do registro e informa se ja foi encerrado
    private boolean bloquearSessaoLog(Connection conn, UUID sessaoLogId) throws SQLException {
        String sql = "INSERT INTO public.\"LOGS_SESSOES\" (sessao_log_id) VALUES (?) "
                + "ON CONFLICT (sessao_log_id) DO NOTHING";

        // garantir registro da sessao executa o cadastro usado antes de bloquear a sessao
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setObject(1, sessaoLogId);
            stmt.executeUpdate();
        }

        // bloquear sessao para registro consulta o encerramento e bloqueia o registro durante a operacao
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT fim FROM public.\"LOGS_SESSOES\" WHERE sessao_log_id = ? FOR UPDATE")) {

            stmt.setObject(1, sessaoLogId);

            // ler encerramento da sessao verifica se existe um horario de fim
            try (ResultSet rs = stmt.executeQuery()) {
                // conferir sessao do registro avisa quando a sessao nao foi encontrada
                if (!rs.next()) {
                    throw new SQLException("Sessao de log nao encontrada.");
                }

                return rs.getTimestamp("fim") != null;
            }
        }
    }

    // gravar ocorrencia da sessao este metodo salva nivel operacao mensagem detalhes e erro no banco
    private void inserirEventoLog(Connection conn, UUID sessaoLogId, String nivel, String classe, String operacao,
                                  UUID operacaoId, String mensagem, String detalhes, String excecao,
                                  RequisicaoLogDTO requisicao) throws SQLException {

        String sql = "INSERT INTO public.\"LOGS_EVENTOS\" (sessao_log_id, nivel, classe, operacao, operacao_id, mensagem, detalhes, excecao, "
                + "ip, metodo, rota, status, navegador, perfil) VALUES (?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?, ?, ?, ?, ?)";

        // cadastrar evento no historico grava os dados da atividade e da excecao informada
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setObject(1, sessaoLogId);
            stmt.setString(2, nivel);
            stmt.setString(3, classe);
            stmt.setString(4, operacao);
            stmt.setObject(5, operacaoId);
            stmt.setString(6, MascaraEmail.mascararNoTexto(mensagem));
            stmt.setString(7, MascaraEmail.mascararNoTexto(detalhes));
            stmt.setString(8, MascaraEmail.mascararNoTexto(excecao));
            // preencher requisicao grava as colunas de auditoria ou deixa vazias nos eventos do sistema
            stmt.setString(9, requisicao == null ? null : requisicao.ip());
            stmt.setString(10, requisicao == null ? null : requisicao.metodo());
            stmt.setString(11, requisicao == null ? null : MascaraEmail.mascararNoTexto(requisicao.rota()));
            stmt.setObject(12, requisicao == null ? null : requisicao.status(), java.sql.Types.INTEGER);
            stmt.setString(13, requisicao == null ? null : requisicao.navegador());
            stmt.setString(14, requisicao == null ? null : requisicao.perfil());

            // conferir evento do historico avisa quando nenhum registro foi inserido
            if (stmt.executeUpdate() == 0) {
                throw new SQLException("Nenhum log foi inserido.");
            }
        }
    }

    // montar historico completo da sessao este metodo junta as ocorrencias em ordem de data
    private void atualizarHistoricoSessao(Connection conn, UUID sessaoLogId) throws SQLException {
        String sql = "UPDATE public.\"LOGS_SESSOES\" s SET log_completo = " + SQL_TEXTO_LOG
                + ", historico_gerado_em = clock_timestamp() WHERE s.sessao_log_id = ?";

        // consolidar historico da sessao atualiza o historico pelo codigo da sessao
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setObject(1, sessaoLogId);
            stmt.executeUpdate();
        }
    }

    // desfazer gravacao do historico este metodo cancela a transacao e preserva uma eventual falha no cancelamento
    private void desfazerTransacaoLog(Connection conn, Exception causa) {
        // desfazer gravacao do historico tenta cancelar a transacao e preserva a falha original
        try {
            conn.rollback();

        } catch (SQLException erroRollback) {
            causa.addSuppressed(erroRollback);
        }
    }

    // validar dados repetidos no cadastro este metodo reune avisos de identificador e email existentes
    public List<String> validarDadosDuplicados(String tipoUsuario, String identificador, String email) {
        List<String> erros = new ArrayList<>();

        // validar identificador duplicado acrescenta um erro se o identificador ja esta cadastrado
        if (verificarExistente(tipoUsuario, "identificador", identificador)) {
            erros.add("Identificador já cadastrado");
        }

        // validar email duplicado acrescenta um erro se o email ja esta cadastrado
        if (verificarExistente(tipoUsuario, "email", email)) {
            erros.add("Email já cadastrado");
        }

        return erros;
    }

    // buscar dado cadastral existente este metodo consulta o campo informado na conta ou no perfil
    private boolean verificarExistente(String tipoUsuario, String tipoDado, String dado) {
        boolean existe = false;
        String sql = "";

        switch (tipoDado) {
            case "identificador":
                String tabela = tipoUsuario.equalsIgnoreCase("Aluno") ? "ALUNOS" : "PROFESSORES";
                String coluna = tipoUsuario.equalsIgnoreCase("Aluno") ? "rgm" : "matricula";

                sql = "SELECT 1 FROM public.\"USUARIOS\" u JOIN public.\"" + tabela + "\" p ON p.\"id_usuario\" = u.\"id\" "
                        + "WHERE p.\"" + coluna + "\" = ?";
                break;

            case "email":
                sql = "SELECT 1 FROM public.\"USUARIOS\" WHERE LOWER(\"email\") = ?";
                break;

            default:
                throw new IllegalArgumentException("Tipo de dado inválido: " + tipoDado);
        }

        // consultar dado duplicado procura o valor informado e normaliza o email quando necessario
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, tipoDado.equals("email") ? normalizarEmail(dado) : dado);

            ResultSet rs = stmt.executeQuery();

            // detectar dado duplicado marca o dado como existente quando encontra um resultado
            if (rs.next()) {
                existe = true;
            }

        } catch (SQLException e) {
            throw new RuntimeException(e);
        }

        return existe;
    }

    // consultar senha para login este metodo busca a senha protegida de uma conta ativa do perfil informado
    public String QueryLoginUsuario(String tipoUsuario, String EMAIL) throws SQLException {
        String emailNormalizado = normalizarEmail(EMAIL);
        String resultado = "";
        String sql = "";

        Connection conn = dataSource.getConnection();

        // validar login do aluno escolhe a consulta da senha de um aluno ativo
        if (tipoUsuario.equalsIgnoreCase("Aluno")) {
            sql = "SELECT u.\"senha\" FROM public.\"USUARIOS\" u "
                    + "JOIN public.\"ALUNOS\" a ON a.\"id_usuario\" = u.\"id\" "
                    + "WHERE LOWER(u.\"email\") = ? AND u.\"status\" = true";

        }
        // validar login do professor escolhe a consulta da senha de um professor ativo
        else if (tipoUsuario.equalsIgnoreCase("Professor")) {
            sql = "SELECT u.\"senha\" FROM public.\"USUARIOS\" u "
                    + "JOIN public.\"PROFESSORES\" p ON p.\"id_usuario\" = u.\"id\" "
                    + "WHERE LOWER(u.\"email\") = ? AND u.\"status\" = true";

        }
        // validar login do administrador escolhe a consulta da senha de um administrador ativo
        else if (tipoUsuario.equalsIgnoreCase("Administrador") || tipoUsuario.equalsIgnoreCase("Admin")) {
            sql = "SELECT u.\"senha\" FROM public.\"USUARIOS\" u "
                    + "JOIN public.\"ADMINISTRADOR\" a ON a.\"id_usuario\" = u.\"id\" "
                    + "WHERE LOWER(u.\"email\") = ? AND u.\"status\" = true";
        }

        PreparedStatement stmt = conn.prepareStatement(sql);
        stmt.setString(1, emailNormalizado);

        ResultSet rs = stmt.executeQuery();

        // obter senha do login guarda a senha encontrada para o usuario
        if (rs.next()) {
            resultado = rs.getString("SENHA");
        }

        rs.close();
        stmt.close();
        conn.close();

        return resultado;
    }

    // buscar aluno ativo por email este metodo retorna os dados usados para criar a sessao do aluno
    public loginAlunoDTO buscarPorEmailAluno(String email) throws SQLException {
        String sql = "SELECT u.\"email\", u.\"senha\" FROM public.\"USUARIOS\" u "
                + "JOIN public.\"ALUNOS\" a ON a.\"id_usuario\" = u.\"id\" "
                + "WHERE LOWER(u.\"email\") = ? AND u.\"status\" = true";

        Connection conn = dataSource.getConnection();
        PreparedStatement stmt = conn.prepareStatement(sql);

        stmt.setString(1, normalizarEmail(email));

        ResultSet rs = stmt.executeQuery();

        // buscar login do aluno retorna email e senha quando encontra o aluno
        if (rs.next()) {
            loginAlunoDTO usuario = new loginAlunoDTO();

            usuario.setEmail(rs.getString("EMAIL"));
            usuario.setSenha(rs.getString("SENHA"));

            rs.close();
            stmt.close();
            conn.close();

            return usuario;
        }

        rs.close();
        stmt.close();
        conn.close();

        return null;
    }

    // buscar professor ativo por email este metodo retorna os dados usados para criar a sessao do professor
    public loginProfessorDTO buscarPorEmailProfessor(String email) throws SQLException {
        String sql = "SELECT u.\"email\", u.\"senha\" FROM public.\"USUARIOS\" u "
                + "JOIN public.\"PROFESSORES\" p ON p.\"id_usuario\" = u.\"id\" "
                + "WHERE LOWER(u.\"email\") = ? AND u.\"status\" = true";

        Connection conn = dataSource.getConnection();
        PreparedStatement stmt = conn.prepareStatement(sql);

        stmt.setString(1, normalizarEmail(email));

        ResultSet rs = stmt.executeQuery();

        // buscar login do professor retorna email e senha quando encontra o professor
        if (rs.next()) {
            loginProfessorDTO usuario = new loginProfessorDTO();

            usuario.setEmail(rs.getString("EMAIL"));
            usuario.setSenha(rs.getString("SENHA"));

            rs.close();
            stmt.close();
            conn.close();

            return usuario;
        }

        rs.close();
        stmt.close();
        conn.close();

        return null;
    }

    // buscar administrador ativo por email este metodo retorna os dados usados para criar a sessao administrativa
    public loginAdminDTO buscarPorEmailAdmin(String email) throws SQLException {
        String sql = "SELECT u.\"email\", u.\"senha\" FROM public.\"USUARIOS\" u "
                + "JOIN public.\"ADMINISTRADOR\" a ON a.\"id_usuario\" = u.\"id\" "
                + "WHERE LOWER(u.\"email\") = ? AND u.\"status\" = true";

        Connection conn = dataSource.getConnection();
        PreparedStatement stmt = conn.prepareStatement(sql);

        stmt.setString(1, normalizarEmail(email));

        ResultSet rs = stmt.executeQuery();

        // buscar login do administrador retorna email e senha quando encontra o administrador
        if (rs.next()) {
            loginAdminDTO usuario = new loginAdminDTO();

            usuario.setEmail(rs.getString("EMAIL"));
            usuario.setSenha(rs.getString("SENHA"));

            rs.close();
            stmt.close();
            conn.close();

            return usuario;
        }

        rs.close();
        stmt.close();
        conn.close();

        return null;
    }

    // consultar perfil pelo email este metodo le o tipo de conta cadastrado no banco
    public String buscarPorTipoUsuario(String email) throws SQLException {
        String sql = "SELECT u.\"perfil\" FROM public.\"USUARIOS\" u WHERE LOWER(u.\"email\") = ?";

        Connection conn = dataSource.getConnection();
        PreparedStatement stmt = conn.prepareStatement(sql);

        stmt.setString(1, normalizarEmail(email));

        ResultSet rs = stmt.executeQuery();

        // buscar perfil do usuario retorna o perfil encontrado e fecha a consulta
        if (rs.next()) {
            String perfil = rs.getString("perfil");

            rs.close();
            stmt.close();
            conn.close();

            return perfil;
        }

        rs.close();
        stmt.close();
        conn.close();

        return null;
    }

    // normalizar email da conta este metodo remove espacos das pontas e converte para minusculas
    private String normalizarEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    // gravar nova senha este metodo atualiza a senha do email informado e registra o resultado
    public void UpdateSenhaUsuario(String SENHA, String EMAIL) throws SQLException {
        Connection conn = dataSource.getConnection();

        String sql = "UPDATE public.\"USUARIOS\" SET \"senha\" = ? WHERE \"email\" = ?";

        PreparedStatement stmt = conn.prepareStatement(sql);

        stmt.setString(1, SENHA);
        stmt.setString(2, EMAIL);

        logger.debug("Atualizando senha do usuário no banco.");

        // registro de detalhes confere se esta habilitado ao gravar nova senha
        if (logger.isDebugEnabled()) {
            // gravar historico ao gravar nova senha tenta salvar o registro no banco e informa falhas
            try {
                InserirLogsNoBD(
                        null,
                        "DEBUG",
                        UsuarioRepository.class.getName(),
                        "UpdateSenhaUsuario",
                        null,
                        "Atualizando senha do usuário no banco.",
                        null,
                        null
                );

            } catch (Exception erroLogBD) {
                logger.error("Erro ao gravar log no banco.", erroLogBD);
            }
        }

        int linhas = stmt.executeUpdate();

        logger.debug("Linhas afetadas: {}", linhas);

        // registro de detalhes confere se esta habilitado ao gravar nova senha
        if (logger.isDebugEnabled()) {
            // gravar historico ao gravar nova senha tenta salvar o registro no banco e informa falhas
            try {
                InserirLogsNoBD(
                        null,
                        "DEBUG",
                        UsuarioRepository.class.getName(),
                        "UpdateSenhaUsuario",
                        null,
                        MessageFormatter.arrayFormat(
                                "Linhas afetadas: {}",
                                new Object[]{linhas}
                        ).getMessage(),
                        null,
                        null
                );

            } catch (Exception erroLogBD) {
                logger.error("Erro ao gravar log no banco.", erroLogBD);
            }
        }

        stmt.close();
        conn.close();
    }
}
