// historico de sessoes valida os filtros da consulta e protege o texto dos logs antes de mostrar ao administrador
package com.example.CampusLink.service;

import com.example.CampusLink.dto.Admin.RegistroLogDTO;
import com.example.CampusLink.dto.Admin.SessaoLogDTO;
import com.example.CampusLink.repository.UsuarioRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoField;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// consulta de sessoes esta classe consulta o historico existente e protege o texto antes de envia-lo para a pagina
@Service
public class SessaoLogService {
    private final UsuarioRepository usuarios;
    private static final Pattern DADO_SENSIVEL = Pattern.compile(
            "senha|password|passwd|pwd|token|secret|segredo|c[oó]digo|code|otp|pin\\b|"
                    + "authorization|autentica[cç][aã]o|cookie|bearer|basic\\s|api[_ -]?key|"
                    + "chave|credencial|credential|private.key|"
                    + "eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+|://[^\\s/]+:[^\\s/]+@",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    // mesmo inicio de registro usado pelo string_agg do repositorio
    private static final String INICIO_REGISTRO = "(?m)(?=^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}[^\\r\\n]*? \\[(?:TRACE|DEBUG|INFO|WARN|ERROR)\\])";
    // primeira linha de cada registro horario nivel classe eventoId operacao operacaoId e mensagem
    private static final Pattern CABECALHO = Pattern.compile(
            "^(\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\S*) \\[(\\w+)\\](?: (?!eventoId=|operacao=)(\\S+))?"
                    + "(?: eventoId=\\d+)?(?: operacao=(\\S+))?(?: operacaoId=\\S+)? ?(.*)$");
    private static final DateTimeFormatter FORMATO_BANCO = new DateTimeFormatterBuilder()
            .appendPattern("yyyy-MM-dd HH:mm:ss").optionalStart().appendFraction(ChronoField.NANO_OF_SECOND, 0, 9, true)
            .optionalEnd().appendPattern("X").toFormatter();
    private static final DateTimeFormatter FORMATO_TELA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    // ordem e rotulos dos campos gravados pela auditoria
    private static final List<String> ORDEM_DETALHES = List.of("metodo", "rota", "status", "perfil", "usuarioId", "ip", "navegador");
    private static final Map<String, String> ROTULOS = Map.of("metodo", "Método", "rota", "Rota", "status", "Status",
            "perfil", "Perfil", "usuarioId", "ID do usuário", "ip", "IP", "navegador", "Navegador");
    private static final Set<String> CAMPOS_DA_MENSAGEM = Set.of("Método", "Rota", "Status");

    // receber repositorio este construtor guarda o acesso ao historico salvo no banco
    public SessaoLogService(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    // listar sessoes este metodo confere os filtros conta os resultados e devolve a pagina pedida com 10 sessoes
    public Page<SessaoLogDTO> listar(int pagina, String busca, Long usuarioId, LocalDate dataInicial,
            LocalDate dataFinal, Integer duracaoMin, Integer duracaoMax) throws SQLException {
        // validar usuario recusa codigo zero ou negativo
        if (usuarioId != null && usuarioId <= 0) throw new IllegalArgumentException("Informe um ID de usuário maior que zero.");
        // validar periodo exige data inicial antes ou igual a final
        if (dataInicial != null && dataFinal != null && dataInicial.isAfter(dataFinal)) {
            throw new IllegalArgumentException("A data inicial deve ser anterior ou igual à data final.");
        }
        // validar duracao exige valores positivos com a minima menor ou igual a maxima
        if ((duracaoMin != null && duracaoMin < 0) || (duracaoMax != null && duracaoMax < 0)
                || (duracaoMin != null && duracaoMax != null && duracaoMin > duracaoMax)) {
            throw new IllegalArgumentException("Informe durações positivas, com a mínima menor ou igual à máxima.");
        }
        long total = usuarios.contarSessoesEncerradas(busca, usuarioId, dataInicial, dataFinal, duracaoMin, duracaoMax);
        int ultimaPagina = (int) Math.min(Integer.MAX_VALUE, Math.max(0, (total - 1) / 10));
        pagina = Math.min(Math.max(0, pagina), ultimaPagina);
        return new PageImpl<>(usuarios.listarSessoesEncerradas(pagina, busca, usuarioId, dataInicial, dataFinal,
                duracaoMin, duracaoMax), PageRequest.of(pagina, 10), total);
    }

    // listar sessoes ativas este metodo devolve as sessoes abertas para o acompanhamento em tempo real
    public List<SessaoLogDTO> listarAtivas() throws SQLException {
        return usuarios.listarSessoesAtivas();
    }

    // buscar sessao este metodo carrega uma sessao encerrada ou ativa e oculta os registros com dados de autenticacao
    public SessaoLogDTO buscar(UUID id) throws SQLException {
        SessaoLogDTO sessao = usuarios.buscarSessaoEncerrada(id);
        // procurar entre as ativas abre a sessao em andamento quando ela ainda nao foi encerrada
        if (sessao == null) sessao = usuarios.buscarSessaoAtiva(id);
        // proteger texto so quando a sessao existe
        if (sessao != null) {
            sessao.setRegistros(separarRegistros(sessao.getLogCompleto()));
            sessao.setLogCompleto(ocultarDadosSensiveis(sessao.getLogCompleto()));
        }
        return sessao;
    }

    // separar registros este metodo quebra o texto consolidado em eventos com horario de brasilia nivel mensagem e detalhes
    // eventos com possivel dado de autenticacao mantem so horario e nivel
    List<RegistroLogDTO> separarRegistros(String texto) {
        List<RegistroLogDTO> registros = new ArrayList<>();
        // sessao vazia nao tem eventos para mostrar
        if (texto == null || texto.isBlank()) return registros;
        for (String bloco : texto.split(INICIO_REGISTRO)) {
            // ignorar sobras vazias entre um registro e outro
            if (bloco.isBlank()) continue;
            String[] linhas = bloco.strip().split("\\R");
            Matcher cabecalho = CABECALHO.matcher(linhas[0]);
            RegistroLogDTO registro = new RegistroLogDTO();
            boolean temCabecalho = cabecalho.matches();
            // ler cabecalho separa horario nivel e origem do texto da mensagem
            if (temCabecalho) {
                registro.setHorario(horarioBrasilia(cabecalho.group(1)));
                registro.setNivel(cabecalho.group(2));
            }
            // ocultar evento sensivel guarda so horario e nivel para manter a linha do tempo sem expor o dado
            if (DADO_SENSIVEL.matcher(bloco).find()) {
                registro.setOculto(true);
                registro.setMensagem("Registro ocultado por conter possível dado de autenticação.");
                registros.add(registro);
                continue;
            }
            StringBuilder mensagem = new StringBuilder(temCabecalho ? cabecalho.group(5) : linhas[0]);
            if (temCabecalho) registro.setOrigem(origem(cabecalho.group(3), cabecalho.group(4)));
            StringBuilder excecao = null;
            for (int i = 1; i < linhas.length; i++) {
                String linha = linhas[i];
                // ler detalhes transforma o json salvo em campos com rotulo
                if (excecao == null && linha.startsWith("Detalhes: ")) {
                    lerDetalhes(linha.substring(10), registro);
                }
                // ler excecao junta a primeira linha e todas as seguintes do erro
                else if (excecao == null && linha.startsWith("Excecao: ")) {
                    excecao = new StringBuilder(linha.substring(9));
                }
                else if (excecao != null) excecao.append('\n').append(linha);
                else mensagem.append('\n').append(linha);
            }
            registro.setMensagem(mensagem.toString().strip());
            if (excecao != null) registro.setExcecao(excecao.toString());
            // esconder campos repetidos tira metodo rota e status quando a mensagem ja mostra esses valores
            registro.getDetalhes().entrySet().removeIf(campo -> CAMPOS_DA_MENSAGEM.contains(campo.getKey())
                    && registro.getMensagem().contains(campo.getValue()));
            registros.add(registro);
        }
        return registros;
    }

    // converter horario este metodo passa o horario salvo em utc para o fuso de brasilia
    private String horarioBrasilia(String horario) {
        try {
            return OffsetDateTime.parse(horario, FORMATO_BANCO).atZoneSameInstant(UsuarioRepository.FUSO_LOGS)
                    .format(FORMATO_TELA);
        } catch (DateTimeParseException e) {
            return horario;
        }
    }

    // montar origem este metodo mostra so o nome curto da classe seguido da operacao
    private String origem(String classe, String operacao) {
        String curta = classe == null ? null : classe.substring(classe.lastIndexOf('.') + 1);
        if (curta == null) return operacao;
        return operacao == null ? curta : curta + " · " + operacao;
    }

    // ler detalhes este metodo troca as chaves do json por rotulos e ignora campos vazios
    private void lerDetalhes(String json, RegistroLogDTO registro) {
        try {
            for (Map.Entry<String, JsonNode> campo : JSON.readTree(json).properties()) {
                JsonNode valor = campo.getValue();
                // pular campo vazio evita mostrar null na tela
                if (valor.isNull()) continue;
                registro.getDetalhes().put(campo.getKey(), valor.isValueNode() ? valor.asString() : valor.toString());
            }
            // ordenar campos coloca os dados de identificacao primeiro e o navegador por ultimo
            Map<String, String> ordenados = new LinkedHashMap<>();
            for (String chave : ORDEM_DETALHES) {
                String valor = registro.getDetalhes().remove(chave);
                if (valor != null) ordenados.put(ROTULOS.get(chave), valor);
            }
            ordenados.putAll(registro.getDetalhes());
            registro.setDetalhes(ordenados);
        } catch (RuntimeException e) {
            // json invalido mostra o texto como veio
            registro.getDetalhes().put("Detalhes", json);
        }
    }

    // ocultar dados sensiveis este metodo omite a ocorrencia inteira e protege tambem valores em json ou excecoes com varias linhas
    // a copia exibida e alterada; o texto original do banco permanece intacto
    String ocultarDadosSensiveis(String texto) {
        // avisar sessao vazia mostra uma frase no lugar de um bloco em branco
        if (texto == null || texto.isBlank()) return "Nenhum log disponível nesta sessão.";
        StringBuilder seguro = new StringBuilder();
        for (String registro : texto.split(INICIO_REGISTRO)) {
            // trocar registro suspeito substitui a ocorrencia inteira por um aviso
            if (DADO_SENSIVEL.matcher(registro).find()) {
                seguro.append("[Registro ocultado por conter possível dado de autenticação.]\n");
            } else {
                seguro.append(registro);
            }
        }
        return seguro.toString();
    }
}
