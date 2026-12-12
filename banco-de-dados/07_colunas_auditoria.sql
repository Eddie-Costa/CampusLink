-- colunas proprias para os dados de auditoria das requisicoes
--
-- antes ip, metodo, rota, status, navegador e perfil ficavam dentro do json da coluna detalhes.
-- como colunas elas podem ter indice (busca por ip para investigar um atacante), tipo certo (status numerico)
-- e podem ser cruzadas entre LOGS_EVENTOS (quem esta logado) e LOGS_SEM_LOGIN (quem nao esta).
-- a coluna detalhes continua existindo so para dados extras que mudam de um evento para outro.
-- o codigo do usuario nao vira coluna no evento porque a sessao ja guarda o dono (LOGS_SESSOES.usuario_id).
--
-- como usar: cole no SQL Editor do Supabase e execute depois do script 06.
-- pode rodar mais de uma vez: as colunas usam IF NOT EXISTS e a copia so pega registros que ainda tem esses dados no json.

ALTER TABLE public."LOGS_EVENTOS"
    ADD COLUMN IF NOT EXISTS ip character varying(64),
    ADD COLUMN IF NOT EXISTS metodo character varying(10),
    ADD COLUMN IF NOT EXISTS rota character varying(200),
    ADD COLUMN IF NOT EXISTS status integer,
    ADD COLUMN IF NOT EXISTS navegador character varying(300),
    ADD COLUMN IF NOT EXISTS perfil character varying(20);

ALTER TABLE public."LOGS_SEM_LOGIN"
    ADD COLUMN IF NOT EXISTS metodo character varying(10),
    ADD COLUMN IF NOT EXISTS rota character varying(200),
    ADD COLUMN IF NOT EXISTS status integer;

-- busca dos eventos de um ip, usada para achar as sessoes por onde o ip passou
CREATE INDEX IF NOT EXISTS idx_logs_eventos_ip ON public."LOGS_EVENTOS" (ip) WHERE ip IS NOT NULL;

-- copia dos eventos de auditoria ja gravados: move os dados do json para as colunas e tira do json
UPDATE public."LOGS_EVENTOS"
SET ip = left(detalhes ->> 'ip', 64),
    metodo = left(detalhes ->> 'metodo', 10),
    rota = left(detalhes ->> 'rota', 200),
    status = (detalhes ->> 'status')::integer,
    navegador = left(detalhes ->> 'navegador', 300),
    perfil = left(detalhes ->> 'perfil', 20),
    detalhes = NULLIF(detalhes - ARRAY['ip', 'metodo', 'rota', 'status', 'navegador', 'perfil', 'usuarioId'], '{}'::jsonb)
WHERE classe = 'com.example.CampusLink.service.AuditoriaService'
  AND detalhes ?| ARRAY['ip', 'metodo', 'rota', 'status', 'navegador', 'perfil', 'usuarioId'];

-- copia dos eventos sem login ja gravados
UPDATE public."LOGS_SEM_LOGIN"
SET metodo = left(detalhes ->> 'metodo', 10),
    rota = left(detalhes ->> 'rota', 200),
    status = (detalhes ->> 'status')::integer,
    detalhes = NULLIF(detalhes - ARRAY['metodo', 'rota', 'status'], '{}'::jsonb)
WHERE tipo = 'EVENTO'
  AND detalhes ?| ARRAY['metodo', 'rota', 'status'];
