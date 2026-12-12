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
