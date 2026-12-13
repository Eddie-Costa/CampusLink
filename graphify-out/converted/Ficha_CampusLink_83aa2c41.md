<!-- converted from Ficha_CampusLink.docx -->





UNIVERSIDADE DE MOGI DAS CRUZES - UMC
BACHARELADO EM ENGENHARIA DE SOFTWARE
PROJETO FINAL DE CURSO (PFC)

FICHA DE CARACTERIZAÇÃO DO PROJETO – ANEXO I
Título do projeto
CAMPUSLINK - Sistema de Integração entre Professores e Alunos




Mogi das Cruzes - SP
2026

1 IDENTIFICAÇÃO ACADÊMICA
| Curso | ( X ) Bacharelado em Engenharia de Software ( ) Bacharelado em Sistemas de Informação |
| --- | --- |
| Turma / período | 8°B |
| Professor(a) / orientador(a) sugerido(a) | Leonardo Cavalcante Alvino |

Orientações de preenchimento: preencher todos os campos aplicáveis, utilizar linguagem acadêmica objetiva e manter os nomes das tecnologias e dos produtos conforme sua grafia oficial. Quando um campo não se aplicar ao projeto, registrar “Não se aplica” e justificar quando necessário.
2 INTEGRANTES DO PROJETO
| Integrante | Nome completo | RGM |
| --- | --- | --- |
| Aluno 1 | Eddie Alencar Costa | 11251405551 |
| Aluno 2 | Matheus Santhiago Fortonato de Souza | 11251403617 |
| Aluno 3 | Riquelmy Christofer Saltes Acacio | 11251404847 |

3 IDENTIFICAÇÃO DO PROJETO
| Título | CampusLink |
| --- | --- |
| Subtítulo (se houver) | Sistema de Integração entre Professores e Alunos |
| Nome curto / sigla (opcional) | CLink |
| Sub-área temática | Educação |
| Público-alvo / usuários | Alunos e Professores da UMC (Universidade Mogi das Cruzes) |
| Repositório GitHub | https://github.com/Eddie-Costa/CampusLink |
| Protótipo / sistema publicado (Figma) | https://www.figma.com/design/yQkDRBplhM00hs29KTyDhC/CampusLink?node-id=0-1&p=f&t=zUesVIVMHmgBLuXn-0 |

4 PROBLEMA E CONTEXTO
Problema ou oportunidade que o projeto pretende tratar: Descreva o contexto, a necessidade identificada e quem é afetado pelo problema.
Alunos têm dificuldade em organizar conteúdos, prazos e atividades acadêmicas, e em transformar os materiais disponibilizados pelo professor em um plano de estudo compatível com o tempo que efetivamente têm disponível.
Delimitação e escopo inicial: Informe claramente o que fará parte e o que ficará fora da primeira versão do PFC.
Entram no escopo (MVP) o cadastro de cursos/disciplinas/turmas, materiais, eventos, prioridade e duração de conteúdos, disponibilidade do aluno, geração e replanejamento automático do plano de estudos, cálculo de risco de inviabilidade e painel agregado do professor, com integrações ao YouTube Data API, Google Books API e Google OAuth 2.0. Ficam fora da primeira versão: Elasticsearch, Redis, notificações via WebSocket, integração com Google Calendar, SonarQube, Prometheus/Grafana e qualquer modelo de IA/machine learning para cálculo de risco.
5 OBJETIVOS
Objetivo geral: Use verbo no infinitivo e descreva, em uma frase principal, o resultado central a ser alcançado.
Desenvolver uma plataforma web que gere e acompanhe planos de estudo individuais dos alunos, a partir de conteúdos, prazos e prioridades definidos pelos professores e da disponibilidade informada pelo aluno.

Objetivos específicos: Liste de 3 a 6 objetivos verificáveis que desdobrem o objetivo geral.
Centralizar conteúdos acadêmicos relacionados às disciplinas.
Permitir a criação de eventos acadêmicos e sua associação a conteúdos, com prioridade e duração estimada.
Coletar a disponibilidade de estudo do aluno e gerar um plano de estudos compatível.
Monitorar o cumprimento do planejamento e replanejar automaticamente quando necessário.
Identificar e classificar riscos de não conclusão do conteúdo antes do evento.
Disponibilizar ao professor uma visão agregada da situação da turma.
6 JUSTIFICATIVA
Justificativa acadêmica, social, tecnológica e/ou mercadológica: Apresente a relevância do projeto, os benefícios esperados e o motivo pelo qual a solução merece ser desenvolvida.
o projeto aplica conceitos de engenharia de software (arquitetura em camadas, integrações externas, algoritmos determinísticos de planejamento) a um problema real do cotidiano acadêmico. Justificativa social: ajuda alunos a transformar prazos e conteúdos dispersos em um plano executável, sem depender de organização manual. O indicador de risco é desenhado deliberadamente como apoio ao acompanhamento (não como avaliação do aluno), o que também é uma contribuição no tratamento ético do dado.
7 FUNCIONALIDADES E ENTREGAS PREVISTAS
| Prioridade | Funcionalidade / entrega | Critério de aceitação resumido |
| --- | --- | --- |
| 1 | Cadastro de eventos acadêmicos e associação a conteúdos, com prioridade e duração | professor cria evento, vincula conteúdos e define prioridade/duração. |
| 2 | Cadastro de disponibilidade semanal do aluno | aluno registra períodos livres para estudo. |
| 3 | Geração do plano de estudos | sistema gera sessões de estudo compatíveis com prazo, prioridade e disponibilidade. |
| 4 | Cálculo de viabilidade e nível de risco (verde/amarelo/laranja/vermelho) | sistema classifica corretamente cenários de insuficiência de tempo. |
| 5 | Replanejamento automático | alteração de prazo, duração ou novo conteúdo recalcula o plano preservando prioridades. |
| 6 | Painel agregado do professor | professor visualiza distribuição de risco da turma por evento sem inspecionar aluno a aluno. |
| 7 | Cadastro e organização de conteúdos acadêmicos | Professor consegue cadastrar, editar, excluir e publicar materiais para suas turmas e disciplinas. |
| 8 | Acompanhamento do progresso dos estudos | Aluno consegue visualizar e registrar o andamento das sessões e conteúdos planejados. |
| 9 | Clasificação de conteúdos críticos e atrasados | Sistema destaca conteúdos com maior atraso ou menor cobertura no planejamento. |

8 TECNOLOGIAS E ARQUITETURA DA SOLUÇÃO
| Categoria | Tecnologia(s) / serviço(s) | Uso no projeto / justificativa técnica |
| --- | --- | --- |
| Front End | Thymeleaf + Bootstrap | renderização server-side das páginas com componentes responsivos, sem necessidade de SPA para o escopo do MVP. |
| Back End | Java + Spring Boot, Spring Security, Spring Data JPA | estrutura em camadas (controle, serviço, domínio, persistência), autenticação/autorização por perfil e regras de negócio do algoritmo de planejamento. |
| Banco(s) de Dados | Supabase (PostgreSQL) | modelo relacional, hospedagem gerenciada, busca textual nativa (full-text search) para os conteúdos. |
| API(s) a integrar/consumir | YouTube Data API, Google Books API, Google OAuth 2.0 | metadados de vídeo, referências bibliográficas, autenticação opcional |
| API própria / integração entre camadas | REST, documentada via Swagger/OpenAPI | comunicação entre front-end e back-end e documentação consultável pela equipe e pela banca. |
| Versionamento e colaboração | Git/GitHub | controle de versão do código, histórico de alterações e fluxo de branches/pull requests entre os três integrantes. |
| Deploy / hospedagem | Docker, com deploy em ambiente único | padronização do ambiente de execução e publicação em plano gratuito/básico (ex.: Render), compatível com o escopo do MVP. |
| Testes e qualidade | JUnit + Mockito | testes automatizados das regras de negócio críticas (cálculo de capacidade, priorização, cálculo de risco e replanejamento). |
| Segurança e LGPD | Spring Security | controle de acesso por papéis, coleta mínima de dados pessoais, indicadores de risco tratados como apoio, não avaliação |
| Outras tecnologias | armazenamento de arquivos via Supabase Storage | Utilizado para guardar imagens no banco de dados |
9 DADOS, INTEGRAÇÕES E REQUISITOS NÃO FUNCIONAIS
Dados principais tratados pelo sistema: Indique entidades, tipos de dados, origem, retenção e eventual presença de dados pessoais/sensíveis.
usuários (aluno/professor/administrador), cursos, disciplinas, turmas, conteúdos, arquivos, eventos, disponibilidade, planos de estudo, sessões de estudo, progresso e indicador de risco, além de dados institucionais da universidade, como campus, períodos letivos, calendário acadêmico, coordenações de curso e vínculo do usuário com a instituição (matrícula do aluno e registro funcional do professor). Envolve dados pessoais dos alunos (disponibilidade e progresso), com finalidade e acesso restritos conforme LGPD.

Requisitos não funcionais prioritários: Ex.: segurança, desempenho, disponibilidade, acessibilidade, responsividade, escalabilidade e usabilidade.
segurança (Spring Security, controle de acesso por perfil), privacidade (LGPD), desempenho adequado ao contexto acadêmico, disponibilidade (tolerância a falha de serviços externos), manutenibilidade (arquitetura em camadas) e testabilidade.

Dependências externas e riscos técnicos: Ex.: APIs de terceiros, limites de uso, custos, disponibilidade de serviços e requisitos de infraestrutura.
limites de uso das APIs do YouTube, Google Books e Google OAuth; indisponibilidade de serviços externos deve ser isolada e não comprometer funcionalidades internas.

10 METODOLOGIA DE DESENVOLVIMENTO E GESTÃO
| Método / abordagem | ( ) Scrum ( X ) Kanban ( ) Scrumban ( ) Outra: |
| --- | --- |
| Ferramenta de gestão | GitHub Projects |
| Estratégia de requisitos | requisitos funcionais e não funcionais levantados e documentados na especificação técnica do sistema, refinados em reuniões semanais da equipe com o orientador. |
| Estratégia de modelagem | UML (diagrama de classes para o modelo de dados, diagrama de casos de uso para os três perfis de usuário) e DER para o banco de dados. |
| Estratégia de validação | testes unitários (JUnit/Mockito) sobre as regras de cálculo de capacidade, priorização e risco, complementados por validação manual dos cenários críticos listados na especificação técnica (aluno sem disponibilidade, conteúdo sem duração, prazo alterado etc.). |

11 CRONOGRAMA MACRO DO PFC
| Etapa | Período previsto | Entregável / evidência |
| --- | --- | --- |
| Definição e validação do problema | 21/08 | Prazo para Entrega da ficha de cadastro do PFC |
| Levantamento de requisitos | 28/08 | Diagrama de Arquitetura + Monografia e Referências Bibliográficas |
| Modelagem e prototipação | 14/09 | Entrega do do GitHub e partes do Banco, Back e front implementadas |
| Implementação - ciclo 1 | 28/09 | Etapa de Desenvolvimento documentada e validada junto ao orientador |
| Implementação - ciclo 2 | 05/10 | Finalização da introdução da documentação contendo resquisitos funcionais e não funcionais, diagrama de classes e BPMN, Monografia |
| Testes e validação | 09/11 | Formulários/ campos de validação, 75% de todos os resquisitos funcionais implementados, Dashboard, regras de negócios e desenvolvimento textual |
| Deploy e documentação | 16/11 | Monografia e Resumo Expandido |
| Preparação da apresentação final | 23/11 | Finalização do Projeto para última revisão |


12 REFERÊNCIAS E SOLUÇÕES CORRELATAS
Projetos, sistemas, artigos, normas, documentos ou soluções utilizadas como referência: Quando houver referências bibliográficas, apresentar conforme o padrão acadêmico adotado pela UMC/ABNT.
  	Google Classroom: referência de organização de conteúdos e turmas por disciplina, mas sem geração automática de plano de estudos.
Notion: planejamento pessoal de tarefas, sem o componente acadêmico (eventos, prioridade docente, risco de inviabilidade).
Matriz de Eisenhower (priorização por urgência/importância): referência conceitual para a lógica de priorização de conteúdos em situações de insuficiência de tempo.
Literatura de escalonamento determinístico (scheduling): base conceitual para o algoritmo de cálculo de capacidade e viabilidade, evitando a necessidade de modelos preditivos na primeira versão.
13 DECLARAÇÕES DO GRUPO
• As informações acima representam o escopo inicial acordado pelo grupo para o PFC.
• O(s) orientando(s) se compromete(m) a manter o repositório informado atualizado e acessível aos docentes responsáveis pelo acompanhamento, conforme orientação da disciplina.
• O uso de bibliotecas, códigos de terceiros, APIs, ferramentas de IA e demais recursos externos será identificado e documentado quando aplicável.
• O tratamento de dados pessoais, quando existente, deverá observar os princípios e requisitos legais e institucionais aplicáveis.
Mogi das Cruzes, 21 de agosto de 2026.

| Eddie Alencar Costa Aluno 1 | ________________________________________ Professor(a) / Orientador(a) |
| --- | --- |
| Matheus Santhiago Fortonato de Souza Aluno 2 |  |
| Riquelmy Christofer Saltes Acacio Aluno 3 |  |
Nota de formatação: este modelo utiliza papel A4, margens de 3 cm (superior e esquerda) e 2 cm (inferior e direita), fonte Arial, corpo 12 como padrão textual e espaçamento 1,5, com ajustes de tamanho/espaçamento em tabelas para favorecer legibilidade e preenchimento.