-- remocao dos eventos duplicados gravados antes da regra de um registro por acao
--
-- antes da correcao, uma acao numa rota com @Auditoria gerava duas linhas no mesmo pedido:
-- o evento do codigo (ex.: "Conteudo liberado pelo administrador. conteudoId=1080", sem detalhes e sem status)
-- e a linha da auditoria (ex.: "Conteudo denunciado 1080 liberado pelo administrador id 1", com detalhes e status).
-- este script apaga so o evento do codigo, mantendo a linha da auditoria, que e a que tem a coluna detalhes.
--
-- criterio: evento INFO sem status que divide o mesmo operacao_id (mesmo pedido) com uma linha da auditoria.
-- avisos e erros nao sao apagados, porque trazem o motivo tecnico da falha.
-- o texto consolidado das sessoes ja encerradas e refeito para nao mostrar as linhas apagadas.
--
-- como usar: cole no SQL Editor do Supabase e execute depois do script 07.
-- pode rodar mais de uma vez: na segunda vez nao encontra mais duplicatas e nao muda nada.

BEGIN;

-- duplicatas encontradas, guardadas para saber quais sessoes precisam ter o historico refeito
CREATE TEMP TABLE duplicados ON COMMIT DROP AS
SELECT e.id, e.sessao_log_id
FROM public."LOGS_EVENTOS" e
WHERE e.nivel = 'INFO'
  AND e.status IS NULL
  AND e.operacao_id IS NOT NULL
  AND EXISTS (SELECT 1 FROM public."LOGS_EVENTOS" a
              WHERE a.operacao_id = e.operacao_id AND a.id <> e.id AND a.status IS NOT NULL);

DELETE FROM public."LOGS_EVENTOS" WHERE id IN (SELECT id FROM duplicados);

-- refazer historico das sessoes encerradas usa o mesmo formato de texto da aplicacao
UPDATE public."LOGS_SESSOES" s
SET log_completo = COALESCE((
        SELECT string_agg(concat_ws(' ', e.data_hora::text, '[' || e.nivel || ']', e.classe,
            'eventoId=' || e.id, 'operacao=' || e.operacao, 'operacaoId=' || e.operacao_id, e.mensagem,
            E'\nDetalhes: ' || NULLIF(jsonb_strip_nulls(jsonb_build_object('ip', e.ip, 'metodo', e.metodo, 'rota', e.rota,
                'status', e.status, 'perfil', e.perfil, 'navegador', e.navegador)) || COALESCE(e.detalhes, '{}'::jsonb), '{}'::jsonb)::text,
            E'\nExcecao: ' || e.excecao), E'\n' ORDER BY e.data_hora, e.id)
        FROM public."LOGS_EVENTOS" e WHERE e.sessao_log_id = s.sessao_log_id), ''),
    historico_gerado_em = clock_timestamp()
WHERE s.fim IS NOT NULL
  AND s.sessao_log_id IN (SELECT sessao_log_id FROM duplicados);

COMMIT;
