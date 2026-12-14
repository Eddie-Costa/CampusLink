-- consentimento por finalidade
--
-- antes a tabela CONSENTIMENTOS so aceitava o tipo 'termos_uso'.
-- agora cada uso opcional dos dados tem o seu proprio registro, com data, versao dos termos e revogacao.
--
-- como usar: cole no SQL Editor do Supabase e execute ANTES de publicar a versao do sistema que usa as finalidades.
-- pode rodar mais de uma vez e nao altera os registros que ja existem.

BEGIN;
ALTER TABLE public."CONSENTIMENTOS" DROP CONSTRAINT IF EXISTS "CONSENTIMENTOS_tipo_check";
ALTER TABLE public."CONSENTIMENTOS" ADD CONSTRAINT "CONSENTIMENTOS_tipo_check"
    CHECK (tipo IN ('termos_uso', 'email_chamados'));
COMMIT;
