-- trava dos logs contra alteracao e exclusao
--
-- antes qualquer pessoa com acesso ao banco podia editar ou apagar um log sem deixar rastro.
-- agora o proprio banco recusa, no mesmo modelo que ja protege TERMOS_VERSOES. so passam:
--   1. a limpeza dos registros com mais de 6 meses (RetencaoLogsService)
--   2. a troca do e-mail por [anonimizado] quando a conta e excluida (lgpd)
--   3. o encerramento da sessao que ainda esta aberta e a remontagem do texto log_completo,
--      que e so uma copia dos eventos: o registro original e o de LOGS_EVENTOS
--
-- limite: o dono do banco ainda consegue desligar o gatilho, mas precisa fazer isso de proposito (ver script 01).
-- como usar: cole no SQL Editor do Supabase e execute depois do script 07. pode rodar mais de uma vez.

BEGIN;

CREATE OR REPLACE FUNCTION public.proteger_logs() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO ''
    AS $$
DECLARE
    antes jsonb;
    depois jsonb;
    campo text;
    -- um dia de folga evita recusar a limpeza por diferenca de relogio ou de fuso
    limite timestamptz := now() - interval '6 months' + interval '1 day';
BEGIN
    IF TG_OP = 'TRUNCATE' THEN
        RAISE EXCEPTION 'Os logs não podem ser apagados.';
    END IF;

    antes := to_jsonb(OLD);

    IF TG_OP = 'DELETE' THEN
        IF COALESCE(antes ->> 'data_hora', antes ->> 'fim', antes ->> 'inicio')::timestamptz < limite THEN
            RETURN OLD;
        END IF;
        RAISE EXCEPTION 'Logs com menos de 6 meses não podem ser apagados.';
    END IF;

    depois := to_jsonb(NEW);

    IF TG_TABLE_NAME = 'LOGS_SESSOES' THEN
        IF antes ->> 'fim' IS NULL AND antes ->> 'sessao_log_id' = depois ->> 'sessao_log_id' THEN
            RETURN NEW;
        END IF;
        IF antes - ARRAY['log_completo', 'historico_gerado_em'] = depois - ARRAY['log_completo', 'historico_gerado_em'] THEN
            RETURN NEW;
        END IF;
    ELSIF TG_TABLE_NAME = 'LOGS_EVENTOS'
        AND antes - ARRAY['mensagem', 'excecao', 'detalhes'] = depois - ARRAY['mensagem', 'excecao', 'detalhes'] THEN
        -- o texto novo precisa ser o antigo com os e-mails trocados por [anonimizado], sem nenhuma outra mudanca
        FOREACH campo IN ARRAY ARRAY['mensagem', 'excecao', 'detalhes'] LOOP
            IF antes ->> campo IS DISTINCT FROM depois ->> campo
                AND (replace(antes ->> campo, '[anonimizado]', '@') LIKE replace(replace(replace(replace(depois ->> campo,
                    '\', '\\'), '%', '\%'), '_', '\_'), '[anonimizado]', '%@%')) IS NOT TRUE THEN
                RAISE EXCEPTION 'Os logs não podem ser alterados.';
            END IF;
        END LOOP;
        RETURN NEW;
    END IF;

    RAISE EXCEPTION 'Os logs não podem ser alterados.';
END;
$$;

DO $$
DECLARE
    tabela text;
BEGIN
    FOREACH tabela IN ARRAY ARRAY['LOGS_EVENTOS', 'LOGS_SEM_LOGIN', 'LOGS_SESSOES'] LOOP
        EXECUTE format('DROP TRIGGER IF EXISTS logs_protegidos ON public.%I', tabela);
        EXECUTE format('CREATE TRIGGER logs_protegidos BEFORE DELETE OR UPDATE ON public.%I FOR EACH ROW EXECUTE FUNCTION public.proteger_logs()', tabela);
        EXECUTE format('DROP TRIGGER IF EXISTS logs_sem_truncate ON public.%I', tabela);
        EXECUTE format('CREATE TRIGGER logs_sem_truncate BEFORE TRUNCATE ON public.%I FOR EACH STATEMENT EXECUTE FUNCTION public.proteger_logs()', tabela);
    END LOOP;
END $$;

COMMIT;
