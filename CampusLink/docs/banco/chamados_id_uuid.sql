-- troca os ids sequenciais de CHAMADOS e CHAMADO_RESPOSTAS.id_chamado por uuid
-- rodar no supabase (sql editor) uma vez, antes de subir a versao do codigo com uuid
-- o script preserva as ligacoes entre chamados e respostas que ja existirem no banco
-- ordem: rodar tudo de uma vez; se algo falhar, a transacao inteira e desfeita

begin;

-- 1. solta a fk das respostas para o chamado (ainda aponta para o id bigint)
alter table public."CHAMADO_RESPOSTAS" drop constraint "CHAMADO_RESPOSTAS_id_chamado_fkey";

-- 2. cria o uuid novo nos chamados e na coluna de ligacao das respostas
alter table public."CHAMADOS" add column uuid_id uuid not null default gen_random_uuid();
alter table public."CHAMADO_RESPOSTAS" add column uuid_chamado uuid;

-- 3. preenche o uuid das respostas a partir do chamado correspondente
update public."CHAMADO_RESPOSTAS" r
   set uuid_chamado = c.uuid_id
  from public."CHAMADOS" c
 where c.id = r.id_chamado;
alter table public."CHAMADO_RESPOSTAS" alter column uuid_chamado set not null;

-- 4. troca as colunas: remove o bigint e promove o uuid com o mesmo nome
alter table public."CHAMADO_RESPOSTAS" drop column id_chamado;
alter table public."CHAMADOS" drop constraint "CHAMADOS_pkey";
alter table public."CHAMADOS" drop column id;
alter table public."CHAMADOS" rename column uuid_id to id;
alter table public."CHAMADOS" add constraint "CHAMADOS_pkey" primary key (id);
alter table public."CHAMADO_RESPOSTAS" rename column uuid_chamado to id_chamado;

-- 5. recria a fk com cascade, como estava antes
alter table public."CHAMADO_RESPOSTAS"
  add constraint "CHAMADO_RESPOSTAS_id_chamado_fkey"
  foreign key (id_chamado) references public."CHAMADOS"(id) on delete cascade;

-- 6. recria os indices que dependiam das colunas trocadas (o drop da coluna os removeu)
create index idx_chamados_usuario on public."CHAMADOS" (id_usuario, created_at desc, id desc);
create index idx_chamados_status on public."CHAMADOS" (status, created_at desc, id desc);
create index idx_chamado_respostas_chamado on public."CHAMADO_RESPOSTAS" (id_chamado, created_at, id);

commit;
