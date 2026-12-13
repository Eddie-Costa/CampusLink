<!-- converted from Especificacao_Tecnica_CampusLink_v3.docx -->

CampusLink
Especificação Técnica do Sistema
Plataforma de Integração e Planejamento Acadêmico
Revisão 3  |  24 de setembro de 2026
Estado atual do projeto e requisitos de evolução
Documento técnico para apoio ao desenvolvimento do TCC
Engenharia de Software
Equipe: Matheus Santhiago, Eddie Alencar e Riquelmy Christofer
Esta revisão descreve a aplicação existente, mantém o planejamento de estudos como objetivo de desenvolvimento e atualiza a política de acesso. O login permanece por e-mail e senha. A autorização prévia de e-mails pelo administrador passa a integrar os requisitos futuros de cadastro.

Sumário
1 Visão geral	3
2 Escopo funcional	3
3 Requisitos funcionais	4
4 Requisitos não funcionais	7
5 Regras de negócio	8
6 Modelo de planejamento acadêmico	8
7 Painel do professor	9
8 Arquitetura técnica	10
9 Integrações externas	11
10 Modelo de dados	11
11 Segurança e controle de cadastro	12
12 Testes e validação	13
13 Observabilidade e qualidade	13
14 Infraestrutura e execução	14
15 Riscos técnicos e pendências	14
16 Critérios de sucesso	15
17 Limitações e decisões de escopo	16
18 Evolução futura e rastreabilidade	16


# 1 Visão geral
## 1 1 Objetivo
O CampusLink é uma aplicação web educacional que reúne turmas, participantes, conteúdos, arquivos, eventos acadêmicos e disponibilidade de estudo. A implementação atual oferece a base de organização acadêmica e mecanismos de moderação. A geração automática de planos, o registro de progresso, o replanejamento e os indicadores de risco permanecem como requisitos a desenvolver.
## 1 2 Problema e direção do produto
A plataforma busca reduzir a dispersão de materiais e prazos e apoiar a organização do estudo. A evolução prevista transforma os conteúdos e os eventos em um plano compatível com a disponibilidade do aluno, com regras determinísticas e explicáveis. O indicador de risco representará a viabilidade desse plano, sem inferir aprendizagem, dedicação ou aprovação.
## 1 3 Mudanças desta revisão
- • Retirada de Google OAuth do escopo de autenticação. O cadastro futuro será restrito a e-mails previamente autorizados pelo administrador.
- • Inclusão dos fluxos existentes de denúncias, suspensão de conteúdos, solicitação de revisão e decisão administrativa.
- • Correção da disponibilidade: o modelo atual registra uma quantidade inteira de horas por data, e não faixas horárias semanais.
- • Descrição da persistência mista com JDBC e JPA, do envio de e-mails via Brevo e dos logs por sessão.
- • Separação entre funcionalidades presentes no código, implementações parciais e requisitos futuros. A presença de código não equivale à homologação de um fluxo.
# 2 Escopo funcional
## 2 1 Perfis e responsabilidades
| Perfil | Responsabilidades e situação |
| --- | --- |
| Aluno | Acesso a turmas e conteúdos, download de arquivos, registro de disponibilidade e denúncias. Plano e progresso ainda previstos. |
| Professor | Criação e gestão de turmas e conteúdos, eventos com materiais associados e solicitação de revisão. O proprietário possui operações específicas sobre participantes e turma. |
| Administrador atual | Moderação de conteúdos por uma conta de professor identificada pela configuração CAMPUSLINK_ADMIN_EMAIL. |
| Administrador futuro | Autorização prévia de e-mails para cadastro e, posteriormente, gestão ampliada de usuários e permissões. Ainda não existe cadastro administrativo completo de papéis. |

## 2 2 Estado da entrega
Presente indica fluxo ou componente localizado no código; parcial indica base existente com lacunas; previsto indica requisito ainda sem implementação correspondente. As integrações e os testes dependentes de serviços externos precisam de validação no ambiente de execução.
| Área | Situação |
| --- | --- |
| Acesso local e recuperação de senha | Parcial: controllers, BCrypt, sessão, código por e-mail e bloqueio de tentativas presentes; revisar cadastro com 2FA desligado e uniformizar autorização. |
| Turmas e conteúdos | Presente: criação, participantes, materiais de texto/link/arquivo, duração, prioridade e remoção lógica de conteúdos. |
| Arquivos | Presente: Supabase Storage e metadados no PostgreSQL, validação de MIME e limite de 6 MiB por arquivo. |
| Eventos e disponibilidade | Presente no calendário de eventos; rotas antigas de disponibilidade referenciam templates ausentes. |
| Moderação | Presente: denúncia, suspensão por limiar, revisão docente e análise administrativa. |
| Planejamento e painel de risco | Previsto: cálculo de capacidade, plano, progresso, replanejamento e painel agregado. |
| Busca e notificações acadêmicas | Previsto: não há implementação de full-text search nem de polling de notificações. |
| Autorização de e-mails | Requisito futuro prioritário. O cadastro atual ainda não consulta uma lista de autorização. |

# 3 Requisitos funcionais
Os identificadores RF01 a RF20 da revisão anterior são mantidos para rastreabilidade. Os novos requisitos formalizam funcionalidades incorporadas ao projeto e a decisão sobre o cadastro controlado.
## RF01 Autenticação
Parcial. Autenticar aluno e professor por e-mail e senha BCrypt, manter sessão de 15 minutos e oferecer verificação por e-mail conforme configuração. Google OAuth foi retirado do escopo.
## RF02 Gerenciamento de usuários
Previsto. Disponibilizar gestão administrativa de usuários e perfis. O código atual possui autocadastro separado de aluno e professor e um administrador definido por e-mail de configuração.
## RF03 Gerenciamento acadêmico
Parcial. Criar e gerenciar turmas, proprietário e participantes. Cadastros independentes de cursos e disciplinas permanecem previstos.
## RF04 Materiais
Presente. Criar, consultar, editar e remover logicamente conteúdos de turmas. A edição atual atualiza título, URL, duração e tipo; a edição completa dos demais campos permanece pendente.
## RF05 Arquivos
Presente. Enviar, recuperar e excluir arquivos no Supabase Storage, mantendo metadados e associação ao conteúdo no PostgreSQL.
## RF06 Vídeos
Previsto. Consultar metadados pela YouTube Data API. Hoje é possível cadastrar um link; não existe cliente dessa API no projeto.
## RF07 Livros
Previsto. Consultar referências bibliográficas na Google Books API. Ainda não há integração implementada.
## RF08 Eventos
Presente. Professores cadastram eventos com título, turma, tipo, descrição, início, fim e prioridade. O fim não pode anteceder o início. Há listagem e exclusão; edição não está implementada.
## RF09 Associação
Presente. Associar um ou mais conteúdos da turma ao evento; rejeitar conteúdos de outra turma. O cadastro atual também permite evento sem conteúdo associado.
## RF10 Prioridade
Parcial. Armazenar prioridade de conteúdo e evento. Eventos normalizam ALTA, MEDIA e BAIXA e usam MEDIA como padrão. Ainda falta aplicação da prioridade por um algoritmo de planejamento.
## RF11 Duração
Parcial. Conteúdos têm duração estimada armazenada como texto. Definir unidade numérica e validação consistente antes de calcular carga de estudo.
## RF12 Disponibilidade
Presente no calendário. Registrar ou atualizar horas inteiras de 0 a 24 para um aluno em uma data. Recorrência semanal e horários de início/fim não fazem parte do modelo atual.
## RF13 Planejamento
Previsto. Gerar plano considerando prazo, conteúdos, duração, prioridade e capacidade diária do aluno.
## RF14 Acompanhamento
Previsto. Registrar progresso informado pelo aluno sobre sessões ou conteúdos do plano.
## RF15 Replanejamento
Previsto. Recalcular a distribuição quando mudarem prazos, conteúdos, progresso ou disponibilidade.
## RF16 Análise de risco
Previsto. Classificar a viabilidade do plano com critérios objetivos, reproduzíveis e explicáveis.
## RF17 Painel docente
Previsto. Consolidar indicadores por turma e evento. A tela Meus Conteúdos é gestão de materiais, não um painel de risco.
## RF18 Conteúdos críticos
Previsto. Indicar conteúdo com atraso ou baixa cobertura com base nos registros do plano e do progresso.
## RF19 Notificações
Parcial. Há envio de códigos de verificação por e-mail. O serviço também contém envio de dados pessoais, sem fluxo completo de exportação identificado. Notificações acadêmicas, avisos de moderação por e-mail e polling ainda são previstos.
## RF20 Busca
Previsto. Permitir pesquisa e filtros de conteúdo; full-text search nativo do PostgreSQL permanece como opção inicial de implementação.
## RF21 Autorização prévia de e-mails
Previsto e prioritário. Permitir ao administrador autorizar ou revogar a elegibilidade de um e-mail para novo cadastro. O servidor deve impedir a criação de conta quando o e-mail não estiver autorizado.
## RF22 Denúncias
Presente. Alunos podem denunciar conteúdo ativo com motivo obrigatório. Denúncia duplicada do mesmo aluno para o conteúdo é rejeitada.
## RF23 Suspensão automática
Presente. Suspender conteúdo quando denúncias pendentes atingirem max(2, teto(0,15 × total de alunos da turma)).
## RF24 Revisão de conteúdo
Presente. O professor pode solicitar revisão de conteúdo suspenso. O administrador pode liberá-lo ou reprová-lo; reprovação exige comentário.
## RF25 Histórico técnico
Presente. Registrar eventos técnicos correlacionados à sessão e consolidar o histórico quando ela termina, incluindo operações assíncronas relacionadas.
# 4 Requisitos não funcionais
## RNF01 Segurança
Spring Security e CSRF estão presentes. A cadeia atual permite todas as requisições e os controllers fazem verificações de sessão e perfil. É requisito consolidar a autorização no servidor e garantir cobertura uniforme de todos os endpoints.
## RNF02 Privacidade
Restringir dados pessoais e dados de estudo ao necessário para a finalidade do sistema. Definir retenção, acesso aos logs, atendimento a solicitações e registro de aceite. A existência de termos não demonstra, isoladamente, conformidade jurídica.
## RNF03 Desempenho
Definir metas mensuráveis de latência e capacidade após testes no ambiente alvo. Não há medição ou meta numérica homologada no projeto atual.
## RNF04 Disponibilidade
Tratar falhas de banco, SMTP e Storage com mensagens adequadas e recuperação consistente. Envios de e-mail são assíncronos; erro posterior no envio não deve ser confundido com entrega bem-sucedida.
## RNF05 Manutenibilidade
Manter responsabilidades em controllers, services, DTOs, modelos, DAOs e repositories. A persistência mista exige atenção explícita às fronteiras de transação.
## RNF06 Testabilidade
JUnit e suporte a mocks estão disponíveis pelas dependências de teste. O único teste localizado é contextLoads; falta cobertura funcional das regras e integrações.
## RNF07 Observabilidade
Há logs em arquivo e tabelas de eventos e sessões. Preservar correlação e evitar senhas, códigos e segredos; revisar exposição de dados pessoais, volume e retenção.
## RNF08 Portabilidade
Dockerfile de duas etapas usa Java 25, Maven para compilação e imagem JRE para execução. Banco, SMTP e Storage são serviços externos configurados por ambiente.
## RNF09 Documentação
Manter esta especificação, instruções de execução e contrato das rotas. Swagger/OpenAPI é previsto; não há dependência ou configuração correspondente no código atual.
# 5 Regras de negócio
## 5 1 Regras atuais
- • RN01 Professores e operações de gestão devem respeitar vínculo com turma, autoria e propriedade. As verificações existentes precisam de testes de acesso cruzado para garantir aplicação uniforme.
- • RN02 Conteúdos aceitam texto, link ou arquivo; sua duração estimada deve ser validada e padronizada antes de participar do planejamento.
- • RN03 A prioridade informada pelo professor será usada no planejamento futuro. A persistência atual de prioridade não produz reordenação automática de estudos.
- • RN04 Um evento pode ter vários conteúdos associados. RN05 Um conteúdo pode participar de mais de um evento; o futuro algoritmo deverá evitar contar progresso compartilhado de forma incoerente.
- • RN13 O login bloqueia o e-mail após cinco tentativas malsucedidas por dez minutos. Os dados de bloqueio são mantidos em memória e não são compartilhados entre instâncias.
- • RN14 Códigos de verificação têm seis dígitos e validade de cinco minutos; o serviço prevê intervalo de dois minutos para reenvio. Os códigos também ficam em memória.
- • RN15 A suspensão por denúncia utiliza o limiar do RF23. Os estados principais do conteúdo são ativo, suspenso_denuncia e removido. A revisão pode reativar ou manter removido, com atualização do estado das denúncias.
- • RN16 O aceite dos termos aparece nos formulários atuais. A verificação e a persistência desse aceite no servidor precisam ser formalizadas antes da homologação.
## 5 2 Regras do planejamento ainda previsto
- • RN06 Respeitar a capacidade diária cadastrada pelo aluno. Usar faixas horárias reais somente depois de ampliar o modelo de disponibilidade.
- • RN07 Ausência de progresso registrado não comprova ausência de estudo fora da plataforma. RN08 Risco significa viabilidade do plano, sem previsão de reprovação.
- • RN09 Sinalizar insuficiência de capacidade para a carga restante. RN10 Priorizar conteúdos mais importantes quando o tempo for insuficiente.
- • RN11 Apresentar ao professor indicadores agregados e justificativas. RN12 Não aplicar punições automáticas a alunos com base no risco.
## 5 3 Regra futura de cadastro autorizado
RN17 Somente e-mails previamente autorizados e ainda elegíveis poderão originar novas contas. O cadastro local e a verificação da posse do e-mail continuam necessários; a autorização administrativa não substitui autenticação ou confirmação de endereço. Os detalhes operacionais propostos estão na seção 11.
# 6 Modelo de planejamento acadêmico
Esta seção especifica o comportamento a implementar. Ainda não há serviço de geração de plano, entidades de plano/progresso ou cálculo de risco no código atual.
## 6 1 Entradas e capacidade
As entradas serão evento e prazo, conteúdos associados, duração restante, prioridade, disponibilidade por data e progresso. Inicialmente, a capacidade corresponde à soma das horas disponíveis nas datas elegíveis até o prazo. Antes de implementar, padronizar duração em minutos e definir como tratar o dia atual, o dia do evento, fuso horário e eventos concorrentes.
## 6 2 Viabilidade e distribuição
Comparar carga restante com capacidade disponível, excluir períodos passados e evitar usar a mesma capacidade em planos concorrentes. Conteúdos prioritários devem ser preservados em caso de insuficiência. Como o modelo atual registra somente horas por dia, o primeiro plano poderá distribuir carga diária; uma agenda com horários exatos exigirá ampliar a disponibilidade.
## 6 3 Níveis de risco
| Nível previsto | Interpretação proposta |
| --- | --- |
| Verde | Carga restante cabe na capacidade disponível, com margem definida pela regra de negócio. |
| Amarelo | Capacidade ainda suficiente, mas com margem reduzida ou atraso recuperável. |
| Laranja | Margem crítica e necessidade de reorganização para preservar conteúdos prioritários. |
| Vermelho | Carga restante superior à capacidade ou impossibilidade de concluir conteúdos prioritários no prazo. |

Os limites entre verde, amarelo e laranja ainda precisam ser definidos e testados. Nenhuma cor representa uma probabilidade estatística de aprovação ou reprovação.
## 6 4 Replanejamento
Alterações de prazo, duração, conteúdo, disponibilidade e progresso deverão disparar recálculo consistente. O sistema deverá preservar o progresso já registrado, explicar a mudança e informar quando nenhum plano viável existir nas condições atuais.
# 7 Painel do professor
Previsto. O painel deverá apresentar quantidade de alunos por nível de risco e evento, cobertura de conteúdos prioritários, carga pendente e conteúdos com maior atraso. O detalhamento individual dependerá de necessidade acadêmica e autorização, com justificativas baseadas nos registros existentes.
A tela atual /meus-conteudos organiza materiais e solicitações de revisão. A tela /admin/conteudos-denunciados trata de moderação. Essas funcionalidades não implementam os indicadores de planejamento. Links como /acompanhamento e /score ainda não possuem controllers correspondentes.
# 8 Arquitetura técnica
## 8 1 Stack e estado atual
| Componente | Implementação atual |
| --- | --- |
| Linguagem e build | Java 25; Spring Boot 4.1.0; Maven Wrapper 3.9.16; Lombok. |
| Apresentação | Spring MVC, Thymeleaf, Bootstrap 5.3.8, CSS e JavaScript. |
| Segurança | Spring Security, CSRF, BCrypt e autenticação local em controllers com HttpSession. |
| Persistência | PostgreSQL; DAOs com JDBC/DataSource e PreparedStatement; JPA/repositories para eventos e disponibilidade. |
| Armazenamento | Supabase Storage acessado no back-end via RestClient. |
| E-mail | Spring Mail, SMTP Brevo, STARTTLS e execução assíncrona. |
| Observabilidade | SLF4J, arquivo logs/app.log, MDC, LOGS_EVENTOS e LOGS_SESSOES. |
| Testes | Dependências Spring Boot Test/JUnit e suporte a mocks; somente contextLoads localizado. |
| Execução | Aplicação monolítica com Dockerfile em duas etapas; serviços externos por configuração. |

## 8 2 Organização lógica
Navegador → controllers Spring MVC → services e DAOs/repositories → PostgreSQL e serviços externos. Templates Thymeleaf geram as páginas no servidor. Nem toda regra já passa por service: autenticação e parte da gestão de turmas acessam DAOs diretamente nos controllers.
A autenticação usa usuarioLogado, tipoUsuario e email2FA em HttpSession. A aplicação não utiliza JWT nem OAuth para o acesso local. A autorização deve ser revisada considerando esse mecanismo efetivo, e não apenas a presença do Spring Security.
## 8 3 Rotas de referência
| Grupo | Rotas principais |
| --- | --- |
| Acesso | /login; /loginAluno; /loginProfessor; /verificar; /logout; /ResetPassword_Verification; /reset. |
| Cadastro | /cadastrarAluno; /cadastrarProfessor; /cadastrarAlunoVerificado; /cadastrarProfessorVerificado. |
| Turmas | /turmas; /turmas/{id}; /criarTurma; /adicionarPessoas; /removerPessoas; /excluirTurma. |
| Materiais e arquivos | /turmas/{id}/conteudos; /meus-conteudos; /arquivos/upload; /arquivos/{id}/download. |
| Eventos | /eventos; /eventos/cadastrar; /eventos/conteudos; /eventos/excluir; /eventos/cadastrar-disponibilidade. |
| Moderação | /turmas/{idTurma}/conteudos/{idConteudo}/denunciar; /admin/conteudos-denunciados e ações de liberar/reprovar. |

# 9 Integrações externas
## 9 1 Supabase e Brevo
A integração implementada de Storage realiza upload, download autenticado e exclusão de objetos. O banco registra bucket, caminho, nome original, MIME e tamanho. O limite de arquivo é 6 × 1024 × 1024 bytes; os MIME permitidos correspondem a PDF, PNG, JPEG, DOC, DOCX, PPT e PPTX. A configuração multipart também limita a requisição a 6 MB.
Brevo envia códigos de verificação por SMTP na porta 2525 com STARTTLS. O executor de e-mail tem duas threads principais, máximo de quatro e fila de 100 tarefas, preservando o contexto de logs. Verificar entrega e tratamento de falhas no ambiente alvo.
## 9 2 Integrações previstas e decisão de autenticação
YouTube Data API e Google Books API permanecem integrações previstas, sem implementação. Google Calendar é evolução opcional. Google OAuth foi removido do escopo por decisão do projeto: será mantido o login local e o futuro controle administrativo dos e-mails elegíveis para cadastro. Essa decisão não cancela as APIs de conteúdos anteriormente previstas.
# 10 Modelo de dados
## 10 1 Estruturas utilizadas pelo código
| Estruturas | Responsabilidade |
| --- | --- |
| USUARIOS, ALUNOS, PROFESSORES | Identificação, e-mail, telefone, nascimento, senha, perfil/status; RGM ou matrícula e relação com usuário. |
| TURMAS, ALUNO_TURMA, PROFESSOR_TURMA | Turma, proprietário e participantes. Consultas também utilizam arrays id_alunos/id_professores em TURMAS; sua consistência com as associações exige validação. |
| CONTEUDOS, ARQUIVOS | Material da turma/professor, tipo, URL, duração, prioridade, status e revisão; metadados do objeto no Storage. |
| EVENTOS, EVENTO_CONTEUDO | Título, turma, professor, início/fim, tipo, descrição, prioridade/status e associação a conteúdos. |
| DISPONIBILIDADES | Aluno, data e quantidade inteira de horas disponíveis; atualização pelo par aluno/data no serviço. |
| DENUNCIAS | Conteúdo, aluno, professor, motivo e estado de análise. |
| LOGS_EVENTOS, LOGS_SESSOES | Eventos técnicos, correlação por sessão/operação, início/fim e histórico consolidado. |

## 10 2 Estruturas futuras
Curso, Disciplina, PlanoEstudo, SessaoEstudo, Progresso e IndicadorRisco são elementos conceituais ainda sem implementação correspondente. O cadastro autorizado exigirá uma estrutura própria para e-mail normalizado, estado de autorização, responsável e datas de criação/revogação. O nome físico, relacionamentos e migração devem ser definidos na implementação.
O projeto não contém um conjunto completo de migrações versionadas para todas as tabelas JDBC. A opção hibernate.ddl-auto=update cobre entidades mapeadas e não substitui o controle do esquema completo.
# 11 Segurança e controle de cadastro
## 11 1 Autenticação local e autorização
A senha é verificada com BCrypt de custo 10. O login cria sessão de 900 segundos e pode solicitar um código por e-mail. A configuração versionada contém campuslink.twofa.enabled=false. Os cadastros atuais somente preparam a etapa de persistência dentro do ramo que habilita essa verificação; com ela desligada, retornam ao formulário sem concluir a criação. Esse comportamento precisa ser corrigido antes da homologação.
CSRF permanece habilitado, mas SecurityConfig usa anyRequest().permitAll(). As restrições ficam distribuídas nos controllers. A listagem atual de eventos chama listarEventos sem filtro por turma no carregamento da página; revisar visibilidade e acessos cruzados antes de afirmar isolamento completo entre turmas.
## 11 2 Autorização prévia de e-mails
Requisito futuro confirmado: o administrador deverá autorizar quais e-mails podem ser cadastrados. O sistema ainda não implementa essa regra. A proposta mínima é uma lista de e-mails elegíveis, consultada pelo back-end tanto no início quanto imediatamente antes de persistir o cadastro.
- • O administrador autenticado poderá incluir, consultar e revogar autorizações. Cada alteração deve registrar responsável, data e ação.
- • Normalizar e-mail com remoção de espaços nas extremidades e conversão consistente para minúsculas. Impedir duplicidades sem transformar aliases específicos de provedores.
- • E-mail ausente ou com autorização revogada não poderá criar conta, inclusive por chamada direta aos endpoints. O formulário deverá informar a necessidade de liberação administrativa.
- • Manter confirmação de posse do e-mail e senha local. Revalidar a autorização após a confirmação para impedir cadastro com permissão revogada durante o fluxo.
- • A gravação final deverá tratar concorrência e unicidade no banco para impedir duas contas para o mesmo e-mail.
- • Decisões a formalizar: vinculação da autorização a aluno/professor, validade temporal e efeito sobre contas já existentes. Revogar elegibilidade de novo cadastro não implica automaticamente bloquear uma conta existente.
## 11 3 Dados pessoais e termos
Dados cadastrais, disponibilidade, denúncias e logs exigem acesso restrito e finalidade definida. A versão dos termos apresentada, o momento do aceite e a evidência de confirmação deverão ser registrados no servidor. Políticas de retenção, exclusão e acesso aos históricos ainda precisam ser estabelecidas. Indicadores de estudo devem ser apresentados como apoio ao planejamento.
# 12 Testes e validação
## 12 1 Cobertura atual
O repositório contém CampusLinkApplicationTests com contextLoads. Não há suíte específica de regras de negócio, acesso por perfil ou integrações. A compilação e a presença das dependências de teste não substituem validação funcional. O Dockerfile empacota a aplicação com testes desabilitados.
## 12 2 Cenários prioritários
- • Acesso: senha inválida, bloqueio após cinco falhas, liberação após o prazo, expiração e reutilização de código, recuperação de senha, logout e sessão expirada.
- • Cadastro: aluno/professor, duplicidade, aceite de termos, 2FA habilitado/desabilitado e integridade entre USUARIOS e tabela específica.
- • Cadastro autorizado futuro: e-mail permitido, não permitido e revogado; variação de maiúsculas; tentativa direta de POST; revogação entre confirmação e gravação; concorrência; acesso administrativo indevido.
- • Turmas e conteúdos: acesso entre turmas, autoria/propriedade, inclusão/remoção de participantes, conteúdo suspenso/removido e associação indevida a evento.
- • Arquivos: tamanho/tipo inválido, download sem permissão, falha de Storage e falha do banco após upload; verificar compensação e consistência.
- • Moderação: denúncia repetida, turma pequena, limiar de 15% com mínimo de duas, revisão pelo autor, liberação e reprovação com comentário.
- • Eventos e disponibilidade: fim anterior ao início, conteúdo de outra turma, evento sem conteúdo e disponibilidade 0, 24, negativa, acima de 24 e repetida na mesma data.
- • Planejamento futuro: falta de disponibilidade/duração, capacidade exatamente igual ou inferior à carga, eventos concorrentes, progresso parcial e recálculo após alterações.
## 12 3 Estratégia
Priorizar testes unitários de regras e testes de integração de autorização e persistência em ambiente isolado. Usar mocks para SMTP/Storage quando a finalidade for validar comportamento interno e testes controlados para as integrações reais. Cucumber permanece opcional após cobertura dos fluxos essenciais.
# 13 Observabilidade e qualidade
SessaoLogFilter estabelece correlação via MDC; SessaoLogListener consolida o histórico ao invalidar ou expirar a sessão. LOGS_EVENTOS guarda nível, classe, operação, mensagem, detalhes e exceção; LOGS_SESSOES agrega início/fim, vínculo com usuário e histórico. Tarefas assíncronas preservam o contexto e podem atualizar uma sessão já encerrada.
A configuração mantém logs Spring/Hibernate em ERROR, com.example em INFO e arquivo logs/app.log. spring.jpa.show-sql=true permanece ativo. Revisar verbosidade e retenção antes de produção. SonarQube, Prometheus e Grafana não estão implementados e continuam opcionais.
# 14 Infraestrutura e execução
## 14 1 Configuração
| Variável ou propriedade | Uso |
| --- | --- |
| DB_URL | URL JDBC de conexão ao PostgreSQL. |
| BREVO_USERNAME e BREVO_PASSWORD | Credenciais SMTP, somente no ambiente de execução. |
| SUPABASE_URL, SUPABASE_SECRET_KEY e SUPABASE_STORAGE_BUCKET | Endpoint, chave de back-end e bucket de arquivos. |
| CAMPUSLINK_ADMIN_EMAIL | E-mail da conta de professor autorizada a moderar conteúdos. |
| PORT | Porta HTTP, com padrão 8080. |
| campuslink.twofa.enabled | Controle da etapa de código no login/cadastro; valor versionado atual: false. |

application.properties importa opcionalmente .env na raiz de execução ou em CampusLink/.env. Valores reais de segredos não devem ser incluídos neste documento nem versionados. Banco e bucket precisam existir e ser compatíveis com o código.
## 14 2 Build e implantação
Execução local: .\mvnw.cmd spring-boot:run no Windows, com Java 25 e variáveis configuradas. Empacotamento: .\mvnw.cmd package. O Dockerfile usa maven:3.9-eclipse-temurin-25 no build e eclipse-temurin:25-jre-alpine na execução, expondo a porta 8080.
A hospedagem pode utilizar Render ou outro ambiente compatível com Docker; não há configuração de deploy suficiente para confirmar uma implantação ativa. Definir HTTPS na borda, variáveis protegidas, política de backups e persistência de logs. O estado de sessões, códigos e bloqueios em memória limita a operação com múltiplas instâncias.
# 15 Riscos técnicos e pendências
## Fluxo de cadastro
Corrigir a conclusão de cadastro quando a verificação por e-mail estiver desligada e testar ambos os modos antes de adicionar a lista administrativa.
## Autorização distribuída
A liberação geral no filtro exige controles consistentes nos controllers. Verificar listagens, downloads e manipulação de IDs de outras turmas.
## Consistência dos dados
Conferir arrays de participantes e tabelas associativas. Validar transações que misturam JDBC/JPA e operações com Storage; ausência de migrações completas dificulta reproduzir o banco.
## Rotas e interface
Regularizar templates ausentes em /disponibilidade e links sem implementação, como /score e /acompanhamento. Evitar apresentar o calendário como plano gerado automaticamente.
## Algoritmo ainda pendente
Padronizar duração, capacidade diária e progresso antes de calcular risco. Definir regras para compartilhar capacidade entre eventos concorrentes.
## Serviços externos
Falhas de SMTP, Storage ou banco afetam fluxos essenciais. Entrega de e-mail assíncrona e compensação de upload devem ter comportamento verificável.
## Cobertura e dados pessoais
A suíte atual não valida os fluxos principais. Logs e denúncias contêm dados pessoais e precisam de acesso, minimização e retenção definidos.
# 16 Critérios de sucesso
## 16 1 Homologação da base atual
- • Aluno e professor conseguem cadastrar-se, autenticar-se, recuperar senha e encerrar sessão nas configurações suportadas.
- • Turmas, participantes, conteúdos, arquivos e eventos respeitam acesso por vínculo, autoria e propriedade.
- • O aluno registra disponibilidade no calendário; denúncia, suspensão e decisão administrativa seguem as regras definidas.
- • Falhas de banco, SMTP e Storage não produzem confirmação indevida de sucesso nem dados órfãos sem tratamento.
- • Os fluxos críticos possuem testes automatizados e a aplicação pode ser reproduzida com Docker e esquema documentado.
## 16 2 Aceitação das próximas entregas
O cadastro autorizado será aceito quando somente e-mails liberados puderem concluir a criação de conta, inclusive sob revogação e concorrência, com ações administrativas auditáveis. O planejamento será aceito quando produzir uma distribuição coerente, respeitar capacidade e prazo, explicar inviabilidade e recalcular sem perder progresso. O painel deverá refletir os mesmos dados e regras do plano.
# 17 Limitações e decisões de escopo
A prioridade é concluir e validar os fluxos existentes, implementar a autorização prévia de e-mails e desenvolver o núcleo de planejamento acadêmico. Login social com Google não faz parte do escopo. A autenticação permanece local, com autorização de cadastro sob controle do administrador na evolução prevista.
O MVP alvo inclui planejamento determinístico, progresso, replanejamento e painel docente, mas esses itens não devem ser apresentados como entregues. Busca full-text, polling acadêmico e documentação OpenAPI também são pendências, não tecnologias já operacionais.
Elasticsearch, Redis, WebSocket, AWS CodeArtifact, SonarQube, Prometheus/Grafana, Google Calendar e Cucumber ficam condicionados a necessidade concreta e disponibilidade após a base funcional. Não introduzir infraestrutura adicional apenas para completar uma lista de tecnologias.
# 18 Evolução futura e rastreabilidade
## 18 1 Ordem de evolução proposta
- • Concluir correções de cadastro, autorização, rotas e consistência; criar testes dos fluxos críticos.
- • Implementar gestão administrativa de e-mails elegíveis e revalidação da autorização na gravação do cadastro.
- • Padronizar duração/progresso e implementar plano diário, cálculo de capacidade e replanejamento.
- • Entregar indicadores explicáveis e painel docente; evoluir busca, notificações e integrações de conteúdo conforme o escopo aprovado.
- • Avaliar recorrência semanal, horários detalhados, aplicativo móvel e recomendações somente após o núcleo validado. IA e modelos preditivos exigem dados e justificativa específica.
## 18 2 Referências do projeto
Base da revisão: código local do CampusLink em 24 de setembro de 2026, referência Git 48d5b11, e Especificacao_Tecnica_CampusLink_v2.docx. A relação abaixo permite rastrear os componentes descritos sem incluir credenciais ou dados de produção.
| Tema | Arquivos de referência |
| --- | --- |
| Stack e execução | pom.xml; Dockerfile; .mvn/wrapper/maven-wrapper.properties; src/main/resources/application.properties. |
| Acesso e cadastro | config/SecurityConfig.java; service/LoginAttemptService.java; service/TwoFactorService.java; controllers de login/cadastro; controller/Geral/VerificarController.java. |
| Turmas e conteúdo | controller/Geral/turmasController.java; service/ConteudoService.java; dao/turmaDAO.java; dao/conteudoDAO.java. |
| Eventos e disponibilidade | controller/Geral/EventosController.java; service/EventoService.java; service/DisponibilidadeService.java; model/Evento.java; model/Disponibilidade.java. |
| Moderação | service/DenunciaService.java; service/RevisaoConteudoService.java; controller/Usuarios/Admin/AdminConteudosController.java; dao/RevisaoConteudoDAO.java. |
| Storage e logs | service/ArquivoService.java; service/SupabaseStorageService.java; config/EmailAsyncConfig.java; config/SessaoLogFilter.java; config/SessaoLogListener.java; dao/usuarioDAO.java. |
| Testes | src/test/java/com/example/CampusLink/CampusLinkApplicationTests.java. |

Os caminhos de classes Java acima são relativos a src/main/java/com/example/CampusLink, salvo indicação de caminho completo. A autorização administrativa de e-mails decorre da decisão de escopo desta revisão e ainda não possui classe ou tabela implementada.