// banco de turmas centraliza participantes responsabilidades e atividade recente
package com.example.CampusLink.repository;

import com.example.CampusLink.dto.TurmaDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.slf4j.helpers.MessageFormatter;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// persistencia de turmas esta classe consulta vinculos e altera dados participacoes e historico de uso
@Repository
public class TurmaRepository {

    @Autowired
    private UsuarioRepository UsuarioRepository;

    private static final Logger logger = LoggerFactory.getLogger(TurmaRepository.class);

    @Autowired
    private DataSource dataSource;

    // buscar uma turma do professor este metodo retorna um identificador entre suas participacoes e responsabilidades
    public String buscarPorIDTurma(String idProfessor) throws SQLException {

        String id = "";
        String sql = "SELECT t.id FROM public.\"TURMAS\" t WHERE (? = ANY(COALESCE(t.id_professores, ARRAY[]::bigint[])) OR t.id_proprietario = ?) LIMIT 1";

        Connection conn = dataSource.getConnection();
        PreparedStatement stmt = conn.prepareStatement(sql);
        stmt.setLong(1, Long.parseLong(idProfessor));
        stmt.setLong(2, Long.parseLong(idProfessor));
        ResultSet rs = stmt.executeQuery();

        // buscar codigo da turma guarda o codigo quando encontra um resultado
        if (rs.next()) {
            id = rs.getString("id");
        }

        rs.close();
        stmt.close();
        conn.close();
        return id;
    }

    // buscar ultima turma do professor este metodo retorna o maior identificador entre os vinculos do professor
    public String buscarUltimaTurmaPorProfessor(String idProfessor) throws SQLException {
        String sql = "SELECT t.id FROM public.\"TURMAS\" t WHERE (? = ANY(COALESCE(t.id_professores, ARRAY[]::bigint[])) OR t.id_proprietario = ?) ORDER BY t.id DESC LIMIT 1";

        // buscar ultima turma do professor consulta a turma mais recente ligada ao professor
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setLong(1, Long.parseLong(idProfessor));
            stmt.setLong(2, Long.parseLong(idProfessor));

            // ler ultima turma do professor abre o resultado da consulta
            try (ResultSet rs = stmt.executeQuery()) {
                // retornar ultima turma entrega o codigo da turma encontrada
                if (rs.next()) {
                    return rs.getString("id");
                }
            }
        }

        return null;
    }

    // listar turmas por perfil no banco este metodo consulta as participacoes do aluno ou do professor
    public List<TurmaDTO> buscarTurmasDoUsuario(String tipo, String id) throws SQLException {

        String sql;

        // buscar turmas do aluno escolhe a consulta das turmas em que o aluno participa
        if (tipo.equalsIgnoreCase("aluno")) {
            sql = "SELECT t.id, t.nome_turma, t.descricao FROM public.\"TURMAS\" t WHERE ? = ANY(t.id_alunos)";
            List<TurmaDTO> turmas = new ArrayList<>();

            // consultar turmas do aluno prepara a busca com o codigo do aluno
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement stmt = conn.prepareStatement(sql)) {

                stmt.setLong(1, Long.parseLong(id));

                // listar turmas do aluno monta os dados das turmas encontradas
                try (ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        TurmaDTO turma = new TurmaDTO();
                        turma.setId(rs.getLong("id"));
                        turma.setNomeTurma(rs.getString("nome_turma"));
                        turma.setDescricao(rs.getString("descricao"));
                        turmas.add(turma);
                    }
                }
            }

            return turmas;
        }
        // buscar turmas do professor inclui participacao e turmas de sua propriedade
        else if (tipo.equalsIgnoreCase("professor")) {
            sql = "SELECT t.id, t.nome_turma, t.descricao FROM public.\"TURMAS\" t WHERE (? = ANY(COALESCE(t.id_professores, ARRAY[]::bigint[])) OR t.id_proprietario = ?)";

            List<TurmaDTO> turmas = new ArrayList<>();

            // consultar turmas do professor informa seu codigo para os dois tipos de vinculo
            try (Connection conn = dataSource.getConnection();
                 PreparedStatement stmt = conn.prepareStatement(sql)) {

                stmt.setLong(1, Long.parseLong(id));
                stmt.setLong(2, Long.parseLong(id));

                // listar turmas do professor monta os dados das turmas encontradas
                try (ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        TurmaDTO turma = new TurmaDTO();
                        turma.setId(rs.getLong("id"));
                        turma.setNomeTurma(rs.getString("nome_turma"));
                        turma.setDescricao(rs.getString("descricao"));
                        turmas.add(turma);
                    }
                }
            }

            return turmas;
        } else {
            return List.of();
        }
    }

    // registrar atividade na turma este metodo grava a data da ultima alteracao feita pelo usuario
    public void registrarAlteracao(String email, Long idTurma) {
        String sql = "INSERT INTO public.\"TURMA_ATIVIDADE\" (id_usuario, id_turma) " +
                "SELECT u.id, t.id FROM public.\"USUARIOS\" u, public.\"TURMAS\" t " +
                "WHERE LOWER(u.email) = LOWER(?) AND t.id = ? " +
                "ON CONFLICT (id_usuario, id_turma) DO UPDATE SET alterado_em = now()";

        executarRegistroDeAlteracao(sql, email, idTurma, "registrarAlteracao");
    }

    // registrar atividade pelo material este metodo atualiza a atividade em todas as turmas do conteudo
    public void registrarAlteracaoPorConteudo(String email, Long idConteudo) {
        String sql = "INSERT INTO public.\"TURMA_ATIVIDADE\" (id_usuario, id_turma) " +
                "SELECT u.id, turma.id_turma FROM public.\"USUARIOS\" u, public.\"CONTEUDOS\" c " +
                "CROSS JOIN LATERAL unnest(c.id_turma) AS turma(id_turma) " +
                "WHERE LOWER(u.email) = LOWER(?) AND c.id = ? " +
                "AND EXISTS (SELECT 1 FROM public.\"TURMAS\" t WHERE t.id = turma.id_turma) " +
                "ON CONFLICT (id_usuario, id_turma) DO UPDATE SET alterado_em = now()";

        executarRegistroDeAlteracao(sql, email, idConteudo, "registrarAlteracaoPorConteudo");
    }

    // gravar atividade sem interromper a acao este metodo executa o registro e relata eventuais falhas
    private void executarRegistroDeAlteracao(String sql, String email, Long id, String operacao) {
        // registrar acesso a turma ignora o registro sem email ou codigo da turma
        if (email == null || id == null) {
            return;
        }

        // registrar acesso a turma tenta gravar o acesso e registra a falha da consulta
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, email);
            stmt.setLong(2, id);
            stmt.executeUpdate();

        } catch (SQLException e) {
            logger.warn("Não foi possível registrar a alteração da turma. operacao={} id={}", operacao, id, e);
            // registro de avisos confere se esta habilitado ao gravar atividade sem interromper a acao
            if (logger.isWarnEnabled()) {
                // gravar historico ao gravar atividade sem interromper a acao tenta salvar o registro no banco e informa falhas
                try {
                    UsuarioRepository.InserirLogsNoBD(null, "WARN", TurmaRepository.class.getName(), operacao, null,
                            MessageFormatter.arrayFormat("Não foi possível registrar a alteração da turma. id={}", new Object[]{id}).getMessage(), null, null);
                } catch (Exception erroLogBD) {
                    logger.error("Erro ao gravar log no banco.", erroLogBD);
                }
            }
        }
    }

    // listar turmas recentes no banco este metodo consulta as ultimas turmas alteradas pelo usuario ate o limite
    public List<Long> listarTurmasRecentes(String email, int limite) throws SQLException {
        String sql = "SELECT a.id_turma FROM public.\"TURMA_ATIVIDADE\" a " +
                "JOIN public.\"USUARIOS\" u ON u.id = a.id_usuario " +
                "WHERE LOWER(u.email) = LOWER(?) ORDER BY a.alterado_em DESC LIMIT ?";

        List<Long> ids = new ArrayList<>();

        // buscar turmas recentes consulta os acessos do email com o limite informado
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, email);
            stmt.setInt(2, limite);

            // listar turmas recentes guarda os codigos retornados pela consulta
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getLong("id_turma"));
                }
            }
        }

        return ids;
    }

    // escolher turmas recentes acessiveis este metodo cruza a atividade recente com as turmas atuais do usuario
    public List<TurmaDTO> recentesDentre(String email, List<TurmaDTO> turmasDoUsuario, int limite) throws SQLException {
        Map<Long, TurmaDTO> turmaPorId = new HashMap<>();
        turmasDoUsuario.forEach(turma -> turmaPorId.put(turma.getId(), turma));

        return listarTurmasRecentes(email, limite * 4).stream()
                .map(turmaPorId::get)
                .filter(java.util.Objects::nonNull)
                .limit(limite)
                .toList();
    }

    // ordenar nomes das turmas este metodo organiza os nomes pela ordem alfabetica em portugues
    public static List<TurmaDTO> ordenarPorNome(List<TurmaDTO> turmas) {
        java.text.Collator collator = java.text.Collator.getInstance(new java.util.Locale("pt", "BR"));
        collator.setStrength(java.text.Collator.PRIMARY);

        return turmas.stream()
                .sorted(java.util.Comparator.comparing(TurmaDTO::getNomeTurma, java.util.Comparator.nullsLast(collator)))
                .toList();
    }

    // listar turmas de varios alunos este metodo consulta e agrupa os vinculos por aluno
    public Map<Long, List<Long>> buscarTurmasDosAlunos(List<Long> idsAlunos) throws SQLException {
        String sql = "SELECT t.id AS id_turma, aluno.id_aluno FROM public.\"TURMAS\" t " +
                "CROSS JOIN LATERAL unnest(t.id_alunos) AS aluno(id_aluno) " +
                "WHERE aluno.id_aluno = ANY(?)";

        Map<Long, List<Long>> turmasPorAluno = new HashMap<>();

        // buscar turmas dos alunos consulta os vinculos dos alunos informados
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setArray(1, conn.createArrayOf("bigint", idsAlunos.toArray()));

            // agrupar turmas por aluno guarda as turmas de cada aluno encontrado
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    turmasPorAluno.computeIfAbsent(rs.getLong("id_aluno"), idAluno -> new ArrayList<>())
                            .add(rs.getLong("id_turma"));
                }
            }
        }

        return turmasPorAluno;
    }

    // buscar dados da turma este metodo consulta nome descricao e responsavel pelo identificador
    public TurmaDTO buscarTurmaPorId(String id) throws SQLException {
        String sql = "SELECT t.id, t.nome_turma, t.descricao, t.id_proprietario FROM public.\"TURMAS\" t WHERE t.id = ?";

        // buscar turma por codigo prepara a consulta com o codigo informado
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setLong(1, Long.parseLong(id));

            // ler turma por codigo abre o resultado da consulta
            try (ResultSet rs = stmt.executeQuery()) {
                // retornar turma encontrada monta os dados da turma quando a consulta encontra um registro
                if (rs.next()) {
                    TurmaDTO turma = new TurmaDTO();
                    turma.setId(rs.getLong("id"));
                    turma.setNomeTurma(rs.getString("nome_turma"));
                    turma.setDescricao(rs.getString("descricao"));
                    turma.setIdProprietario(rs.getLong("id_proprietario"));
                    return turma;
                }
            }
        }

        return null;
    }

    // editar turma no banco pelo responsavel este metodo atualiza nome e descricao apenas quando o professor e proprietario
    public boolean atualizarTurmaDoProprietario(String idTurma, String idProfessor,
                                                 String nomeTurma, String descricao) throws SQLException {
        String sql = "UPDATE public.\"TURMAS\" SET nome_turma = ?, descricao = ? " +
                "WHERE id = ? AND id_proprietario = ?";

        // editar turma do proprietario tenta atualizar os dados e informa se houve alteracao
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, nomeTurma);
            stmt.setString(2, descricao);
            stmt.setLong(3, Long.parseLong(idTurma));
            stmt.setLong(4, Long.parseLong(idProfessor));
            return stmt.executeUpdate() > 0;
        }
    }

    // listar participantes da turma este metodo consulta alunos professores e responsavel em ordem de perfil e nome
    public List<TurmaDTO> buscarParticipantesDaTurma(String idTurma) throws SQLException {
        String sql = "SELECT participantes.id_usuario, participantes.nome, participantes.email, participantes.tipo_usuario FROM (" +
                "SELECT u.id AS id_usuario, u.nome AS nome, u.email AS email, 'Aluno' AS tipo_usuario FROM public.\"ALUNO_TURMA\" at " +
                "JOIN public.\"ALUNOS\" a ON a.id = at.id_aluno " +
                "JOIN public.\"USUARIOS\" u ON u.id = a.id_usuario " +
                "WHERE at.id_turma = ? " +
                "UNION ALL " +
                "SELECT u.id AS id_usuario, u.nome AS nome, u.email AS email, CASE WHEN t.id_proprietario = pt.id_professor THEN 'Professor Admin' ELSE 'Professor' END AS tipo_usuario FROM public.\"PROFESSOR_TURMA\" pt " +
                "JOIN public.\"PROFESSORES\" p ON p.id = pt.id_professor " +
                "JOIN public.\"USUARIOS\" u ON u.id = p.id_usuario " +
                "JOIN public.\"TURMAS\" t ON t.id = pt.id_turma " +
                "WHERE pt.id_turma = ?) participantes " +
                "ORDER BY CASE participantes.tipo_usuario " +
                "WHEN 'Professor Admin' THEN 0 WHEN 'Professor' THEN 1 ELSE 2 END, " +
                "LOWER(participantes.nome), LOWER(participantes.email)";

        List<TurmaDTO> participantes = new ArrayList<>();

        // buscar participantes da turma consulta alunos e professores da turma
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setLong(1, Long.parseLong(idTurma));
            stmt.setLong(2, Long.parseLong(idTurma));

            // listar participantes da turma monta os dados das pessoas encontradas
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    TurmaDTO participante = new TurmaDTO();
                    participante.setIdPessoa(rs.getLong("id_usuario"));
                    participante.setEmailPessoa(rs.getString("email"));
                    participante.setNomePessoa(rs.getString("nome"));
                    participante.setTipoUsuario(rs.getString("tipo_usuario"));
                    participantes.add(participante);
                }
            }
        }

        return participantes;
    }

    // buscar sugestoes de participantes este metodo procura dez contas ativas por nome ou email ainda fora da turma
    public List<TurmaDTO> buscarSugestoesPessoasDaTurma(String termo, String idTurma) throws SQLException {
        String sql = "SELECT u.id, u.nome, u.email, "
                + "CASE WHEN a.id IS NOT NULL THEN 'Aluno' ELSE 'Professor' END AS tipo_usuario "
                + "FROM public.\"USUARIOS\" u "
                + "LEFT JOIN public.\"ALUNOS\" a ON a.id_usuario = u.id "
                + "LEFT JOIN public.\"PROFESSORES\" p ON p.id_usuario = u.id "
                + "WHERE u.status = true AND (a.id IS NOT NULL OR p.id IS NOT NULL) "
                + "AND (u.nome ILIKE ? OR u.email ILIKE ?) "
                + "AND NOT EXISTS (SELECT 1 FROM public.\"ALUNO_TURMA\" at "
                + "JOIN public.\"ALUNOS\" aluno ON aluno.id = at.id_aluno "
                + "WHERE at.id_turma = ? AND aluno.id_usuario = u.id) "
                + "AND NOT EXISTS (SELECT 1 FROM public.\"PROFESSOR_TURMA\" pt "
                + "JOIN public.\"PROFESSORES\" professor ON professor.id = pt.id_professor "
                + "WHERE pt.id_turma = ? AND professor.id_usuario = u.id) "
                + "ORDER BY LOWER(u.nome), LOWER(u.email) LIMIT 10";

        List<TurmaDTO> sugestoes = new ArrayList<>();
        String padrao = "%" + termo.trim() + "%";

        // buscar sugestoes da turma consulta pessoas pelo texto e pela turma informados
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, padrao);
            stmt.setString(2, padrao);
            stmt.setLong(3, Long.parseLong(idTurma));
            stmt.setLong(4, Long.parseLong(idTurma));

            // listar sugestoes da turma monta os nomes emails e perfis encontrados
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    TurmaDTO sugestao = new TurmaDTO();
                    sugestao.setIdPessoa(rs.getLong("id"));
                    sugestao.setNomePessoa(rs.getString("nome"));
                    sugestao.setEmailPessoa(rs.getString("email"));
                    sugestao.setTipoUsuario(rs.getString("tipo_usuario"));
                    sugestoes.add(sugestao);
                }
            }
        }

        return sugestoes;
    }

    // delete turma no banco este metodo confere o proprietario e apaga eventos, vinculos e a turma numa unica transacao
    public void excluirTurma(String idTurma, String idProfessor) throws SQLException {
        String sqlVerificarProprietario = "SELECT 1 FROM public.\"TURMAS\" WHERE id = ? AND id_proprietario = ?";
        String sqlDeleteAlunoTurma = "DELETE FROM public.\"ALUNO_TURMA\" WHERE id_turma = ?";
        String sqlDeleteProfessorTurma = "DELETE FROM public.\"PROFESSOR_TURMA\" WHERE id_turma = ?";
        // apagar materiais dos eventos antes dos eventos porque o banco nao remove esses vinculos sozinho
        String sqlDeleteEventoConteudo = "DELETE FROM public.\"EVENTO_CONTEUDO\" WHERE id_evento IN (SELECT id FROM public.\"EVENTOS\" WHERE id_turma = ?)";
        String sqlDeleteEventos = "DELETE FROM public.\"EVENTOS\" WHERE id_turma = ?";
        String sqlDeleteTurma = "DELETE FROM public.\"TURMAS\" WHERE id = ?";

        // delete turma tenta conferir o proprietario e apagar eventos, vinculos e a turma; falha em qualquer passo desfaz tudo
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try {

                // conferir proprietario da turma consulta a turma pelo codigo do professor
                try (PreparedStatement stmtVerificar = conn.prepareStatement(sqlVerificarProprietario)) {
                    stmtVerificar.setLong(1, Long.parseLong(idTurma));
                    stmtVerificar.setLong(2, Long.parseLong(idProfessor));

                    // ler permissao para delete turma abre o resultado da consulta do proprietario
                    try (ResultSet rs = stmtVerificar.executeQuery()) {
                        // bloquear delete turma avisa quando a turma nao pertence ao professor
                        if (!rs.next()) {
                            throw new SQLException("Você não é o proprietário desta turma.");
                        }
                    }
                }

                // delete alunos da turma apaga os vinculos dos alunos com a turma
                try (PreparedStatement stmtAlunoTurma = conn.prepareStatement(sqlDeleteAlunoTurma)) {
                    stmtAlunoTurma.setLong(1, Long.parseLong(idTurma));
                    stmtAlunoTurma.executeUpdate();
                }

                // delete professores da turma apaga os vinculos dos professores com a turma
                try (PreparedStatement stmtProfessorTurma = conn.prepareStatement(sqlDeleteProfessorTurma)) {
                    stmtProfessorTurma.setLong(1, Long.parseLong(idTurma));
                    stmtProfessorTurma.executeUpdate();
                }

                // delete eventos da turma apaga os materiais e depois os eventos cadastrados para ela
                try (PreparedStatement stmtEventoConteudo = conn.prepareStatement(sqlDeleteEventoConteudo)) {
                    stmtEventoConteudo.setLong(1, Long.parseLong(idTurma));
                    stmtEventoConteudo.executeUpdate();
                }
                try (PreparedStatement stmtEventos = conn.prepareStatement(sqlDeleteEventos)) {
                    stmtEventos.setLong(1, Long.parseLong(idTurma));
                    stmtEventos.executeUpdate();
                }

                // delete cadastro da turma executa a exclusao pelo codigo informado
                try (PreparedStatement stmtTurma = conn.prepareStatement(sqlDeleteTurma)) {
                    stmtTurma.setLong(1, Long.parseLong(idTurma));

                    // conferir delete turma avisa quando nenhuma turma foi apagada
                    if (stmtTurma.executeUpdate() == 0) {
                        throw new SQLException("Nenhuma turma foi removida.");
                    }
                }

                conn.commit();
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    // adicionar pessoa no banco da turma este metodo identifica o perfil pelo email e grava sua participacao
    public boolean inserirPessoaTurma(String email, String idTurma) throws SQLException {
        String sqlUsuario = "SELECT u.id, u.perfil FROM public.\"USUARIOS\" u WHERE u.email = ?";
        String sqlAluno = "SELECT a.id FROM public.\"ALUNOS\" a WHERE a.id_usuario = ?";
        String sqlProfessor = "SELECT p.id FROM public.\"PROFESSORES\" p WHERE p.id_usuario = ?";
        String sqlUpdateAluno = "UPDATE public.\"TURMAS\" SET \"id_alunos\" = array_append(COALESCE(\"id_alunos\", ARRAY[]::bigint[]), ?) WHERE id = ?";
        String sqlUpdateProfessor = "UPDATE public.\"TURMAS\" SET \"id_professores\" = array_append(COALESCE(\"id_professores\", ARRAY[]::bigint[]), ?) WHERE id = ?";
        String sqlInsertAlunoTurma = "INSERT INTO public.\"ALUNO_TURMA\" (\"id_aluno\", \"id_turma\", \"situacao_aluno\") VALUES (?, ?, ?)";
        String sqlInsertProfessorTurma = "INSERT INTO public.\"PROFESSOR_TURMA\" (\"id_professor\", \"id_turma\") VALUES (?, ?)";
        String sqlBuscarCorrespondencia = "SELECT 1 FROM public.\"TURMAS\" t WHERE t.id = ? AND (? = ANY(COALESCE(t.id_alunos, ARRAY[]::bigint[])) OR ? = ANY(COALESCE(t.id_professores, ARRAY[]::bigint[])))";

        // adicionar pessoa na turma tenta localizar a pessoa e cadastrar seu vinculo
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmtUsuario = conn.prepareStatement(sqlUsuario)) {

            stmtUsuario.setString(1, email);

            // ler pessoa para adicionar na turma confere o perfil e realiza as consultas do vinculo
            try (ResultSet rsUsuario = stmtUsuario.executeQuery()) {
                // impedir cadastro sem usuario informa que o email nao foi encontrado
                if (!rsUsuario.next()) {
                    logger.warn("[TurmaRepository.inserirPessoaTurma] Usuário não encontrado para o email informado.");
                    // registro de avisos confere se esta habilitado ao adicionar pessoa no banco da turma
                    if (logger.isWarnEnabled()) {
                        // gravar historico ao adicionar pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                        try {
                            UsuarioRepository.InserirLogsNoBD(null, "WARN", TurmaRepository.class.getName(), "inserirPessoaTurma", null,
                                    "[TurmaRepository.inserirPessoaTurma] Usuário não encontrado para o email informado.", null, null);
                        } catch (Exception erroLogBD) {
                            logger.error("Erro ao gravar log no banco.", erroLogBD);
                        }
                    }
                    return false;
                }

                long usuarioId = rsUsuario.getLong("id");
                String perfil = rsUsuario.getString("perfil");

                String sqlBuscaEntidade = "";
                String sqlUpdate = "";
                String sqlInsertRelacao = "";

                // adicionar aluno na turma escolhe as consultas de cadastro do aluno
                if (perfil.equalsIgnoreCase("alunos")) {
                    sqlBuscaEntidade = sqlAluno;
                    sqlUpdate = sqlUpdateAluno;
                    sqlInsertRelacao = sqlInsertAlunoTurma;
                }
                // adicionar professor na turma escolhe as consultas de cadastro do professor
                else if (perfil.equalsIgnoreCase("professores")) {
                    sqlBuscaEntidade = sqlProfessor;
                    sqlUpdate = sqlUpdateProfessor;
                    sqlInsertRelacao = sqlInsertProfessorTurma;
                } else {
                    logger.warn("[TurmaRepository.inserirPessoaTurma] Perfil não suportado: {}", perfil);
                    // registro de avisos confere se esta habilitado ao adicionar pessoa no banco da turma
                    if (logger.isWarnEnabled()) {
                        // gravar historico ao adicionar pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                        try {
                            UsuarioRepository.InserirLogsNoBD(null, "WARN", TurmaRepository.class.getName(), "inserirPessoaTurma", null,
                                    MessageFormatter.arrayFormat("[TurmaRepository.inserirPessoaTurma] Perfil não suportado: {}", new Object[]{perfil}).getMessage(), null, null);
                        } catch (Exception erroLogBD) {
                            logger.error("Erro ao gravar log no banco.", erroLogBD);
                        }
                    }
                    return false;
                }

                long entidadeId = -1;

                // buscar pessoa pelo perfil consulta o codigo do aluno ou professor
                try (PreparedStatement stmtEntidade = conn.prepareStatement(sqlBuscaEntidade)) {
                    stmtEntidade.setLong(1, usuarioId);

                    // ler pessoa pelo perfil abre o resultado da busca pelo usuario
                    try (ResultSet rsEntidade = stmtEntidade.executeQuery()) {
                        // identificar pessoa pelo perfil guarda o codigo encontrado e avisa quando nao encontra
                        if (rsEntidade.next()) {
                            entidadeId = rsEntidade.getLong("id");
                        } else {
                            logger.warn("[TurmaRepository.inserirPessoaTurma] Nenhuma entidade encontrada na tabela específica para o idUsuario={}", usuarioId);
                            // registro de avisos confere se esta habilitado ao adicionar pessoa no banco da turma
                            if (logger.isWarnEnabled()) {
                                // gravar historico ao adicionar pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                                try {
                                    UsuarioRepository.InserirLogsNoBD(null, "WARN", TurmaRepository.class.getName(), "inserirPessoaTurma", null,
                                            MessageFormatter.arrayFormat("[TurmaRepository.inserirPessoaTurma] Nenhuma entidade encontrada na tabela específica para o idUsuario={}", new Object[]{usuarioId}).getMessage(), null, null);
                                } catch (Exception erroLogBD) {
                                    logger.error("Erro ao gravar log no banco.", erroLogBD);
                                }
                            }
                            return false;
                        }
                    }
                }

                // conferir vinculo com turma consulta se a pessoa ja participa da turma
                try (PreparedStatement stmtCorrespondente = conn.prepareStatement(sqlBuscarCorrespondencia)) {
                    stmtCorrespondente.setLong(1, Long.parseLong(idTurma));
                    stmtCorrespondente.setLong(2, entidadeId);
                    stmtCorrespondente.setLong(3, entidadeId);

                    // ler vinculo com turma abre o resultado da consulta de participacao
                    try (ResultSet rsCorrespondente = stmtCorrespondente.executeQuery()) {
                        // impedir vinculo repetido informa que a pessoa ja participa da turma
                        if (rsCorrespondente.next()) {
                            logger.warn("[TurmaRepository.inserirPessoaTurma] Usuário já cadastrado na turma. usuarioId={} turmaId={}", usuarioId, idTurma);
                            // registro de avisos confere se esta habilitado ao adicionar pessoa no banco da turma
                            if (logger.isWarnEnabled()) {
                                // gravar historico ao adicionar pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                                try {
                                    UsuarioRepository.InserirLogsNoBD(null, "WARN", TurmaRepository.class.getName(), "inserirPessoaTurma", null,
                                            MessageFormatter.arrayFormat("[TurmaRepository.inserirPessoaTurma] Usuário já cadastrado na turma. usuarioId={} turmaId={}", new Object[]{usuarioId, idTurma}).getMessage(), null, null);
                                } catch (Exception erroLogBD) {
                                    logger.error("Erro ao gravar log no banco.", erroLogBD);
                                }
                            }
                            return false;
                        }
                    }
                }

                // atualizar participantes da turma tenta acrescentar o codigo da pessoa na turma
                try (PreparedStatement stmtUpdate = conn.prepareStatement(sqlUpdate)) {
                    stmtUpdate.setLong(1, entidadeId);
                    stmtUpdate.setLong(2, Long.parseLong(idTurma));

                    int linhasAfetadas = stmtUpdate.executeUpdate();

                    // conferir cadastro na turma avisa quando a lista de participantes nao foi atualizada
                    if (linhasAfetadas <= 0) {
                        logger.warn("[TurmaRepository.inserirPessoaTurma] nenhuma linha foi afetada na turma {}.", idTurma);
                        // registro de avisos confere se esta habilitado ao adicionar pessoa no banco da turma
                        if (logger.isWarnEnabled()) {
                            // gravar historico ao adicionar pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                            try {
                                UsuarioRepository.InserirLogsNoBD(null, "WARN", TurmaRepository.class.getName(), "inserirPessoaTurma", null,
                                        MessageFormatter.arrayFormat("[TurmaRepository.inserirPessoaTurma] nenhuma linha foi afetada na turma {}.", new Object[]{idTurma}).getMessage(), null, null);
                            } catch (Exception erroLogBD) {
                                logger.error("Erro ao gravar log no banco.", erroLogBD);
                            }
                        }
                        return false;
                    }
                }

                // cadastrar vinculo com turma grava a relacao da pessoa com a turma
                try (PreparedStatement stmtInsertRelacao = conn.prepareStatement(sqlInsertRelacao)) {
                    stmtInsertRelacao.setLong(1, entidadeId);
                    stmtInsertRelacao.setLong(2, Long.parseLong(idTurma));

                    // definir cor do aluno usa verde ao cadastrar o vinculo do aluno com a turma
                    if (sqlInsertRelacao.equals(sqlInsertAlunoTurma)) {
                        stmtInsertRelacao.setString(3, "verde");
                    }

                    stmtInsertRelacao.executeUpdate();
                }

                logger.info("Participante adicionado à turma. turmaId={} usuarioId={} perfil={}", idTurma, usuarioId, perfil);
                // registro de informacoes confere se esta habilitado ao adicionar pessoa no banco da turma
                if (logger.isInfoEnabled()) {
                    // gravar historico ao adicionar pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                    try {
                        UsuarioRepository.InserirLogsNoBD(null, "INFO", TurmaRepository.class.getName(), "inserirPessoaTurma", null,
                                MessageFormatter.arrayFormat("Participante adicionado à turma. turmaId={} usuarioId={} perfil={}", new Object[]{idTurma, usuarioId, perfil}).getMessage(), null, null);
                    } catch (Exception erroLogBD) {
                        logger.error("Erro ao gravar log no banco.", erroLogBD);
                    }
                }
                return true;
            }
        }
    }

    // delete pessoa no banco da turma este metodo remove os vinculos do participante e protege o professor responsavel
    public boolean revomerPessoaTurma(String email, String idTurma) throws SQLException {
        String sqlUsuario = "SELECT u.id, u.perfil FROM public.\"USUARIOS\" u WHERE u.email = ?";
        String sqlAluno = "SELECT a.id FROM public.\"ALUNOS\" a WHERE a.id_usuario = ?";
        String sqlProfessor = "SELECT p.id FROM public.\"PROFESSORES\" p WHERE p.id_usuario = ?";
        String sqlUpdateAluno = "UPDATE public.\"TURMAS\" SET \"id_alunos\" = array_remove(COALESCE(\"id_alunos\", ARRAY[]::bigint[]), ?) WHERE id = ?";
        String sqlUpdateProfessor = "UPDATE public.\"TURMAS\" SET \"id_professores\" = array_remove(COALESCE(\"id_professores\", ARRAY[]::bigint[]), ?) WHERE id = ?";
        String sqlDeleteAlunoTurma = "DELETE FROM public.\"ALUNO_TURMA\" WHERE \"id_aluno\" = ? AND \"id_turma\" = ?";
        String sqlDeleteProfessorTurma = "DELETE FROM public.\"PROFESSOR_TURMA\" WHERE \"id_professor\" = ? AND \"id_turma\" = ?";
        String sqlBuscarCorrespondencia = "SELECT 1 FROM public.\"TURMAS\" t WHERE t.id = ? AND (? = ANY(COALESCE(t.id_alunos, ARRAY[]::bigint[])) OR ? = ANY(COALESCE(t.id_professores, ARRAY[]::bigint[])))";

        // delete pessoa da turma tenta localizar a pessoa e apagar sua participacao
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmtUsuario = conn.prepareStatement(sqlUsuario)) {

            stmtUsuario.setString(1, email);

            // ler pessoa para delete da turma confere o perfil e executa as consultas de exclusao
            try (ResultSet rsUsuario = stmtUsuario.executeQuery()) {
                // impedir delete sem usuario informa que o email nao foi encontrado
                if (!rsUsuario.next()) {
                    logger.warn("[TurmaRepository.revomerPessoaTurma] Usuário não encontrado para o email informado.");
                    // registro de avisos confere se esta habilitado ao delete pessoa no banco da turma
                    if (logger.isWarnEnabled()) {
                        // gravar historico ao delete pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                        try {
                            UsuarioRepository.InserirLogsNoBD(null, "WARN", TurmaRepository.class.getName(), "revomerPessoaTurma", null,
                                    "[TurmaRepository.revomerPessoaTurma] Usuário não encontrado para o email informado.", null, null);
                        } catch (Exception erroLogBD) {
                            logger.error("Erro ao gravar log no banco.", erroLogBD);
                        }
                    }
                    return false;
                }

                long usuarioId = rsUsuario.getLong("id");
                String perfil = rsUsuario.getString("perfil");

                String sqlBuscaEntidade = "";
                String sqlUpdate = "";
                String sqlDeleteRelacao = "";

                // delete aluno da turma escolhe as consultas de exclusao do aluno
                if (perfil.equalsIgnoreCase("alunos")) {
                    sqlBuscaEntidade = sqlAluno;
                    sqlUpdate = sqlUpdateAluno;
                    sqlDeleteRelacao = sqlDeleteAlunoTurma;
                }
                // delete professor da turma escolhe as consultas de exclusao do professor
                else if (perfil.equalsIgnoreCase("professores")) {
                    sqlBuscaEntidade = sqlProfessor;
                    sqlUpdate = sqlUpdateProfessor;
                    sqlDeleteRelacao = sqlDeleteProfessorTurma;
                } else {
                    logger.warn("[TurmaRepository.revomerPessoaTurma] Perfil não suportado: {}", perfil);
                    // registro de avisos confere se esta habilitado ao delete pessoa no banco da turma
                    if (logger.isWarnEnabled()) {
                        // gravar historico ao delete pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                        try {
                            UsuarioRepository.InserirLogsNoBD(null, "WARN", TurmaRepository.class.getName(), "revomerPessoaTurma", null,
                                    MessageFormatter.arrayFormat("[TurmaRepository.revomerPessoaTurma] Perfil não suportado: {}", new Object[]{perfil}).getMessage(), null, null);
                        } catch (Exception erroLogBD) {
                            logger.error("Erro ao gravar log no banco.", erroLogBD);
                        }
                    }
                    return false;
                }

                long entidadeId = -1;

                // buscar pessoa para delete consulta o codigo do aluno ou professor pelo usuario
                try (PreparedStatement stmtEntidade = conn.prepareStatement(sqlBuscaEntidade)) {
                    stmtEntidade.setLong(1, usuarioId);

                    // ler pessoa para delete abre o resultado da busca pelo perfil
                    try (ResultSet rsEntidade = stmtEntidade.executeQuery()) {
                        // identificar pessoa para delete guarda o codigo encontrado na tabela do perfil
                        if (rsEntidade.next()) {
                            entidadeId = rsEntidade.getLong("id");
                        } else {
                            logger.warn("[TurmaRepository.revomerPessoaTurma] Nenhuma entidade encontrada na tabela específica para o idUsuario={}", usuarioId);
                            // registro de avisos confere se esta habilitado ao delete pessoa no banco da turma
                            if (logger.isWarnEnabled()) {
                                // gravar historico ao delete pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                                try {
                                    UsuarioRepository.InserirLogsNoBD(null, "WARN", TurmaRepository.class.getName(), "revomerPessoaTurma", null,
                                            MessageFormatter.arrayFormat("[TurmaRepository.revomerPessoaTurma] Nenhuma entidade encontrada na tabela específica para o idUsuario={}", new Object[]{usuarioId}).getMessage(), null, null);
                                } catch (Exception erroLogBD) {
                                    logger.error("Erro ao gravar log no banco.", erroLogBD);
                                }
                            }
                        }
                    }
                }

                // cancelar delete da turma encerra quando nao encontra o aluno ou professor
                if (entidadeId == -1) {
                    logger.warn("[TurmaRepository.revomerPessoaTurma] Encerrando porque entidadeId não foi encontrado.");
                    // registro de avisos confere se esta habilitado ao delete pessoa no banco da turma
                    if (logger.isWarnEnabled()) {
                        // gravar historico ao delete pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                        try {
                            UsuarioRepository.InserirLogsNoBD(null, "WARN", TurmaRepository.class.getName(), "revomerPessoaTurma", null,
                                    "[TurmaRepository.revomerPessoaTurma] Encerrando porque entidadeId não foi encontrado.", null, null);
                        } catch (Exception erroLogBD) {
                            logger.error("Erro ao gravar log no banco.", erroLogBD);
                        }
                    }
                    return false;
                }

                // conferir participacao para delete consulta o vinculo da pessoa com a turma
                try (PreparedStatement stmtCorrespondente = conn.prepareStatement(sqlBuscarCorrespondencia)) {
                    stmtCorrespondente.setLong(1, Long.parseLong(idTurma));
                    stmtCorrespondente.setLong(2, entidadeId);
                    stmtCorrespondente.setLong(3, entidadeId);

                    // ler participacao para delete abre o resultado da consulta do vinculo
                    try (ResultSet rsCorrespondente = stmtCorrespondente.executeQuery()) {
                        // cancelar delete sem vinculo informa que a pessoa nao participa da turma
                        if (!rsCorrespondente.next()) {
                            logger.warn("[TurmaRepository.revomerPessoaTurma] Usuário {} não está cadastrado na turma {}.", entidadeId, idTurma);
                            // registro de avisos confere se esta habilitado ao delete pessoa no banco da turma
                            if (logger.isWarnEnabled()) {
                                // gravar historico ao delete pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                                try {
                                    UsuarioRepository.InserirLogsNoBD(null, "WARN", TurmaRepository.class.getName(), "revomerPessoaTurma", null,
                                            MessageFormatter.arrayFormat("[TurmaRepository.revomerPessoaTurma] Usuário {} não está cadastrado na turma {}.", new Object[]{entidadeId, idTurma}).getMessage(), null, null);
                                } catch (Exception erroLogBD) {
                                    logger.error("Erro ao gravar log no banco.", erroLogBD);
                                }
                            }
                            return false;
                        }
                    }
                }

                // proteger professor proprietario confere a propriedade antes de excluir o professor da turma
                if (perfil.equalsIgnoreCase("professores")) {
                    String sqlBuscarProprietario = "SELECT t.id_proprietario FROM public.\"TURMAS\" t WHERE t.id = ?";

                    // buscar proprietario da turma consulta o codigo do professor responsavel
                    try (PreparedStatement stmtProprietario = conn.prepareStatement(sqlBuscarProprietario)) {
                        stmtProprietario.setLong(1, Long.parseLong(idTurma));

                        // ler proprietario da turma abre o resultado da consulta de propriedade
                        try (ResultSet rsProprietario = stmtProprietario.executeQuery()) {
                            // conferir professor proprietario compara o proprietario encontrado com o professor informado
                            if (rsProprietario.next()) {
                                long idProprietario = rsProprietario.getLong("id_proprietario");

                                // bloquear delete do proprietario impede a exclusao do professor responsavel pela turma
                                if (entidadeId == idProprietario) {
                                    logger.warn("[TurmaRepository.revomerPessoaTurma] Bloqueada a remoção do professor administrador da turma {}.", idTurma);
                                    // registro de avisos confere se esta habilitado ao delete pessoa no banco da turma
                                    if (logger.isWarnEnabled()) {
                                        // gravar historico ao delete pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                                        try {
                                            UsuarioRepository.InserirLogsNoBD(null, "WARN", TurmaRepository.class.getName(), "revomerPessoaTurma", null,
                                                    MessageFormatter.arrayFormat("[TurmaRepository.revomerPessoaTurma] Bloqueada a remoção do professor administrador da turma {}.", new Object[]{idTurma}).getMessage(), null, null);
                                        } catch (Exception erroLogBD) {
                                            logger.error("Erro ao gravar log no banco.", erroLogBD);
                                        }
                                    }
                                    return false;
                                }
                            }
                        }
                    }
                }

                // delete participante da turma atualiza a lista de participantes
                try (PreparedStatement stmtUpdate = conn.prepareStatement(sqlUpdate)) {
                    stmtUpdate.setLong(1, entidadeId);
                    stmtUpdate.setLong(2, Long.parseLong(idTurma));

                    int linhasAfetadas = stmtUpdate.executeUpdate();

                    // conferir delete participante informa quando a lista da turma nao foi alterada
                    if (linhasAfetadas <= 0) {
                        logger.warn("[TurmaRepository.revomerPessoaTurma] nenhuma linha foi afetada na turma {}.", idTurma);
                        // registro de avisos confere se esta habilitado ao delete pessoa no banco da turma
                        if (logger.isWarnEnabled()) {
                            // gravar historico ao delete pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                            try {
                                UsuarioRepository.InserirLogsNoBD(null, "WARN", TurmaRepository.class.getName(), "revomerPessoaTurma", null,
                                        MessageFormatter.arrayFormat("[TurmaRepository.revomerPessoaTurma] nenhuma linha foi afetada na turma {}.", new Object[]{idTurma}).getMessage(), null, null);
                            } catch (Exception erroLogBD) {
                                logger.error("Erro ao gravar log no banco.", erroLogBD);
                            }
                        }
                        return false;
                    }
                }

                // delete relacao com turma apaga o vinculo da pessoa com a turma
                try (PreparedStatement stmtDeleteRelacao = conn.prepareStatement(sqlDeleteRelacao)) {
                    stmtDeleteRelacao.setLong(1, entidadeId);
                    stmtDeleteRelacao.setLong(2, Long.parseLong(idTurma));

                    int linhasRelacaoAfetadas = stmtDeleteRelacao.executeUpdate();

                    // conferir delete relacao informa quando nenhum vinculo foi apagado
                    if (linhasRelacaoAfetadas <= 0) {
                        logger.warn("[TurmaRepository.revomerPessoaTurma] Nenhuma relação foi removida para entidade {} na turma {}.", entidadeId, idTurma);
                        // registro de avisos confere se esta habilitado ao delete pessoa no banco da turma
                        if (logger.isWarnEnabled()) {
                            // gravar historico ao delete pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                            try {
                                UsuarioRepository.InserirLogsNoBD(null, "WARN", TurmaRepository.class.getName(), "revomerPessoaTurma", null,
                                        MessageFormatter.arrayFormat("[TurmaRepository.revomerPessoaTurma] Nenhuma relação foi removida para entidade {} na turma {}.", new Object[]{entidadeId, idTurma}).getMessage(), null, null);
                            } catch (Exception erroLogBD) {
                                logger.error("Erro ao gravar log no banco.", erroLogBD);
                            }
                        }
                        return false;
                    }
                }

                logger.info("Participante removido da turma. turmaId={} usuarioId={} perfil={}", idTurma, usuarioId, perfil);
                // registro de informacoes confere se esta habilitado ao delete pessoa no banco da turma
                if (logger.isInfoEnabled()) {
                    // gravar historico ao delete pessoa no banco da turma tenta salvar o registro no banco e informa falhas
                    try {
                        UsuarioRepository.InserirLogsNoBD(null, "INFO", TurmaRepository.class.getName(), "revomerPessoaTurma", null,
                                MessageFormatter.arrayFormat("Participante removido da turma. turmaId={} usuarioId={} perfil={}", new Object[]{idTurma, usuarioId, perfil}).getMessage(), null, null);
                    } catch (Exception erroLogBD) {
                        logger.error("Erro ao gravar log no banco.", erroLogBD);
                    }
                }
                return true;
            }
        }
    }
}
