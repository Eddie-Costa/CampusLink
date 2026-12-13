INSERT INTO public."USUARIOS" (nome, email, datanasc, senha, perfil, status)
VALUES ('Aluno ZAP', 'zap.aluno@campuslink.test', '2000-01-01',
        '$2y$10$56.RqHA7zQtcygT2W7491uR4Tjg1Gfhq2XAXrkwivx6WICWczKtK.', 'ALUNOS', true);

INSERT INTO public."ALUNOS" (rgm, id_usuario)
SELECT '00000000', id FROM public."USUARIOS" WHERE email = 'zap.aluno@campuslink.test';

INSERT INTO public."TERMOS_VERSOES" (versao, conteudo, hash_sha256)
VALUES ('1.0', 'Termos de uso do ambiente de teste.',
        encode(sha256(convert_to('Termos de uso do ambiente de teste.', 'UTF8')), 'hex'));

INSERT INTO public."CONSENTIMENTOS" (id_usuario, tipo, id_termo, hash_sha256)
SELECT u.id, 'termos_uso', t.id, t.hash_sha256
FROM public."USUARIOS" u CROSS JOIN public."TERMOS_VERSOES" t
WHERE u.email = 'zap.aluno@campuslink.test';

-- professor e admin de teste usam a mesma senha do aluno
INSERT INTO public."USUARIOS" (nome, email, datanasc, senha, perfil, status)
SELECT n.nome, n.email, '1980-01-01', u.senha, n.perfil, true
FROM public."USUARIOS" u
CROSS JOIN (VALUES (1, 'Professor ZAP', 'zap.professor@campuslink.test', 'PROFESSORES'),
                   (2, 'Admin ZAP', 'zap.admin@campuslink.test', 'ADMINISTRADOR')) AS n(ordem, nome, email, perfil)
WHERE u.email = 'zap.aluno@campuslink.test'
ORDER BY n.ordem;

INSERT INTO public."PROFESSORES" (matricula, id_usuario)
SELECT '00000000', id FROM public."USUARIOS" WHERE email = 'zap.professor@campuslink.test';

INSERT INTO public."ADMINISTRADOR" (matricula, id_usuario, master)
SELECT 'ZAP0000000', id, true FROM public."USUARIOS" WHERE email = 'zap.admin@campuslink.test';

INSERT INTO public."CONSENTIMENTOS" (id_usuario, tipo, id_termo, hash_sha256)
SELECT u.id, 'termos_uso', t.id, t.hash_sha256
FROM public."USUARIOS" u CROSS JOIN public."TERMOS_VERSOES" t
WHERE u.email = 'zap.professor@campuslink.test';

-- turma, conteudo, evento, denuncia, dominio e chamado dao telas com dados para os tres perfis
INSERT INTO public."TURMAS" (nome_turma, descricao, id_proprietario, id_professores, id_alunos)
SELECT 'Turma ZAP', 'Turma de teste.', p.id, ARRAY[p.id], ARRAY[a.id]
FROM public."PROFESSORES" p CROSS JOIN public."ALUNOS" a;

INSERT INTO public."ALUNO_TURMA" (id_aluno, id_turma, situacao_aluno)
SELECT a.id, t.id, 'verde' FROM public."ALUNOS" a CROSS JOIN public."TURMAS" t;

INSERT INTO public."PROFESSOR_TURMA" (id_professor, id_turma)
SELECT p.id, t.id FROM public."PROFESSORES" p CROSS JOIN public."TURMAS" t;

INSERT INTO public."CONTEUDOS" (id_turma, id_professor, titulo, descricao, tipo, duracao_estimada, duracao_estimada_min, prioridade)
SELECT ARRAY[id], id_proprietario, 'Conteudo ZAP', 'Conteudo de teste.', 'texto', '1 hora', 60, 'media' FROM public."TURMAS";

INSERT INTO public."EVENTOS" (id_turma, id_professor, titulo, tipo, descricao, data_hora, status)
SELECT id, id_proprietario, 'Evento ZAP', 'PROVA', 'Evento de teste.', now() + interval '7 days', 'ATIVO' FROM public."TURMAS";

INSERT INTO public."EVENTO_CONTEUDO" (id_evento, id_conteudo)
SELECT e.id, c.id FROM public."EVENTOS" e CROSS JOIN public."CONTEUDOS" c;

INSERT INTO public."DENUNCIAS" (id_conteudo, id_aluno, id_professor, motivo)
SELECT c.id, a.id, c.id_professor, 'Denuncia de teste.' FROM public."CONTEUDOS" c CROSS JOIN public."ALUNOS" a;

INSERT INTO public."DOMINIOS" (dominio, id_professor, justificativa)
SELECT 'exemplo.test', id, 'Dominio de teste.' FROM public."PROFESSORES";

INSERT INTO public."CHAMADOS" (id_usuario, assunto, descricao)
SELECT id, 'Chamado ZAP', 'Chamado de teste.' FROM public."USUARIOS" WHERE email <> 'zap.admin@campuslink.test';
