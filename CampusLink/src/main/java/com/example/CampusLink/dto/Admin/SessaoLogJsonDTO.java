package com.example.CampusLink.dto.Admin;

import java.util.List;
import java.util.Map;

// respostas em json das telas de logs de sessoes com os textos ja formatados para o navegador montar sem html
public final class SessaoLogJsonDTO {
    private SessaoLogJsonDTO() {
    }

    // sessao ativa da listagem com horarios ja em texto
    public record Ativa(String sessaoLogId, String usuarioId, String nome, String inicio, String ultimaAtividade) {
    }

    // lista de sessoes ativas com o resumo que aparece no topo do bloco
    public record Ativas(String resumo, List<Ativa> sessoes) {
    }

    // evento de log da sessao com a mesma informacao que a tela de detalhe mostra
    public record Evento(String nivelClasse, String nivelRotulo, String horario, String origem, String mensagem,
                         boolean oculto, Map<String, String> detalhes, String excecao) {
    }

    // detalhe completo da sessao com dados de cabecalho, eventos e texto original
    public record Detalhe(boolean ativa, String sessaoLogId, String usuarioNome, String usuarioId, String inicio,
                          String encerramento, String duracao, String motivo,
                          List<Evento> eventos, String logCompleto) {
    }
}
