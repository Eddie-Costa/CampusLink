# Roteiro de testes manuais — CampusLink

Objetivo: encontrar todos os bugs possíveis antes da segunda execução da esteira DevSecOps.
Cada caso tem um código (ex.: `ALU-07`). Quando um caso falhar, anote o bug usando o modelo do final do documento.

Legenda do resultado: ✅ passou · ❌ falhou (abrir bug) · ⚠️ passou com algo estranho (anotar)

---

## 0. Preparação

### 0.1 Contas necessárias

| Conta | Para que serve |
|---|---|
| **Admin master** | publicar termos, excluir administradores |
| **Admin comum** | demais telas administrativas |
| **Professor A** | dono da turma de teste |
| **Professor B** | professor vinculado à mesma turma, mas não dono |
| **Professor C** | professor sem vínculo com a turma (testar acesso indevido) |
| **Alunos 1 a 4** | denúncias, conclusão, score, acompanhamento |
| **Aluno 5** | aluno **fora** da turma (testar acesso indevido) |

> A massa `banco-de-dados/04_massa_equipe.sql` já cria essas contas e a **Turma de Testes**, com um conteúdo
> para cada situação do roteiro. O cabeçalho do script diz qual conta faz cada papel.

> A regra de suspensão por denúncia é: **15% dos alunos da turma, com mínimo de 2 denúncias**.
> Com até 13 alunos na turma, bastam 2 denúncias para suspender.

### 0.2 Dados de teste

- 1 turma "Turma Teste" do Professor A, com Professor B e Alunos 1 a 4.
- Arquivos para upload: 1 PDF pequeno, 1 PNG, 1 JPG, 1 DOCX, 1 PPTX, 1 arquivo **acima de 50 MB**, 1 `.exe` ou `.zip`, 1 arquivo `.txt` renomeado para `.pdf`.
- Textos maliciosos para colar em campos de texto (nome de turma, título, descrição, mensagem de chamado, motivo de denúncia):
  - `<script>alert(1)</script>`
  - `<img src=x onerror=alert(1)>`
  - `"><b>teste</b>`
  - Um texto com quebra de linha e acentos: `Ação\nçãõ — teste`

  **Esperado em todos:** o texto aparece literalmente na tela, sem executar alerta e sem virar negrito.

### 0.3 Regras gerais para todos os testes

- Testar em **dois navegadores** (ex.: Chrome e Firefox) e pelo menos uma vez no **celular**.
- Testar com **tema claro e escuro**.
- Deixar o **console do navegador (F12)** aberto: qualquer erro vermelho é bug, inclusive "Refused to load / Content Security Policy".
- Após cada ação de sucesso ou erro, conferir se aparece o **aviso (toast)** no canto da tela.
- Clicar **duas vezes rápido** nos botões de salvar: não deve criar registro duplicado.
- Usar o botão **Voltar** do navegador depois de enviar formulários: não deve reenviar nada nem mostrar erro.

---

## 1. Visitante (sem login)

| Código | Passos | Esperado |
|---|---|---|
| PUB-01 | Abrir a página inicial, "Funcionalidades" e "Sobre Nós" | Páginas carregam com a fonte e o layout corretos, sem erro no console |
| PUB-02 | Alternar tema claro/escuro e o botão de animação (ícone de onda) | Tema muda e continua o mesmo ao navegar para outra página |
| PUB-03 | Abrir "Termos de Uso" pelo rodapé | Janela abre com título, seções, listas e tabela formatados |
| PUB-04 | Digitar na barra de endereço `/turmas`, `/score`, `/meus-conteudos`, `/profile` | Redireciona para o login |
| PUB-05 | Digitar `/admin/painel` e `/admin/usuarios` | Redireciona para o login de administrador |
| PUB-06 | Digitar uma rota inexistente (ex.: `/abc123`) | Não mostra erro técnico (stack trace) |
| PUB-07 | Testar o menu no celular (abrir/fechar) | Menu funciona e não sobrepõe o conteúdo de forma errada |

---

## 2. Cadastro, login, 2FA e senha

### 2.1 Cadastro (aluno e professor)

| Código | Passos | Esperado |
|---|---|---|
| AUT-01 | Cadastrar aluno com todos os dados válidos | Recebe código por e-mail; após o código, a conta é criada |
| AUT-02 | Cadastrar professor com todos os dados válidos | Mesmo fluxo do AUT-01 |
| AUT-03 | Cadastrar sem aceitar os Termos de Uso | Mensagem "É necessário aceitar os Termos de Uso" |
| AUT-04 | Nome com números ou símbolos (ex.: `Jo4o!`) | Recusa: apenas letras, acentos, espaço, apóstrofo e hífen |
| AUT-05 | Nome com 1 caractere e com 51 caracteres | Recusa: entre 2 e 50 caracteres |
| AUT-06 | Nome com acento, apóstrofo e hífen (ex.: `D'Ávila-Souza`) | Aceita |
| AUT-07 | RGM/matrícula com 10, 12 dígitos e com letras | Recusa: exatamente 11 números |
| AUT-08 | E-mail inválido (`abc`, `abc@`, `@x.com`) | Recusa com "E-mail inválido" |
| AUT-09 | E-mail já cadastrado | Recusa sem criar conta duplicada |
| AUT-10 | Senha com 7 caracteres | Recusa: mínimo 8 |
| AUT-11 | Senha sem maiúscula / sem minúscula / sem número / sem caractere especial (um de cada vez) | Recusa em todos os casos |
| AUT-12 | Senha e confirmação diferentes | "As senhas não coincidem" |
| AUT-13 | Data de nascimento vazia, futura e de pessoa muito nova | Recusa com mensagem clara |
| AUT-14 | Digitar código de verificação errado | "Código inválido ou expirado" |
| AUT-15 | Esperar mais de 5 minutos e usar o código | Código recusado (expira em 5 min) |
| AUT-16 | Clicar em "Reenviar código" antes do contador zerar | "Aguarde o contador de reenvio chegar a 00:00…" |
| AUT-17 | Reenviar após o contador e usar o código **antigo** | Antigo recusado; o novo funciona |
| AUT-18 | Errar o código 5 vezes | Bloqueia e pede um novo código |
| AUT-19 | Na tela de código, voltar e cadastrar de novo com o mesmo e-mail | Não cria duas contas |

### 2.2 Login

| Código | Passos | Esperado |
|---|---|---|
| AUT-20 | Login de aluno correto + código 2FA | Entra no painel do aluno |
| AUT-21 | Login de professor correto + código 2FA | Entra no painel do professor |
| AUT-22 | Senha errada | Mensagem de erro, sem dizer se o e-mail existe |
| AUT-23 | E-mail não cadastrado | Mesma mensagem genérica do AUT-22 |
| AUT-24 | Errar a senha 5 vezes seguidas | Conta bloqueada por 10 minutos |
| AUT-25 | Durante o bloqueio, tentar com a senha **certa** | Continua bloqueado |
| AUT-26 | Depois de 10 minutos, entrar com a senha certa | Entra normalmente |
| AUT-27 | Tentar logar com conta de **admin** no login comum | "Esta é uma conta de administrador. Entre pelo acesso administrativo." |
| AUT-28 | Login de admin pela tela administrativa | Entra no painel admin após 2FA |
| AUT-29 | Login com conta **desativada** pelo admin | Acesso recusado |
| AUT-30 | Fazer logout e clicar em Voltar no navegador | Não mostra páginas logadas; pede login de novo |
| AUT-31 | Logar em duas abas e fazer logout em uma | A outra aba também perde a sessão ao navegar |
| AUT-32 | Fechar o navegador sem logout e abrir de novo | Verificar se a sessão continua ou expira (anotar o comportamento) |

### 2.3 Esqueci minha senha

| Código | Passos | Esperado |
|---|---|---|
| AUT-33 | Solicitar redefinição com e-mail cadastrado | Recebe código por e-mail |
| AUT-34 | Solicitar com e-mail não cadastrado | Mesma resposta do AUT-33 (não revela se existe) |
| AUT-35 | Nova senha vazia | "Informe a nova senha." |
| AUT-36 | Nova senha e confirmação diferentes | "As senhas não coincidem" |
| AUT-37 | Nova senha fraca (sem especial, curta) | Recusa |
| AUT-38 | Redefinir com sucesso e logar com a senha **antiga** | Antiga recusada; nova funciona |
| AUT-39 | Abrir `/ResetPassword` direto, sem passar pelo código | Não permite trocar a senha |

---

## 3. Aluno

### 3.1 Termos de uso

| Código | Passos | Esperado |
|---|---|---|
| ALU-01 | Após o admin publicar nova versão dos termos, logar como aluno | É obrigado a aceitar a nova versão antes de usar o sistema |
| ALU-02 | Na tela de aceite, tentar acessar outra URL direto | Volta para a tela de aceite |
| ALU-03 | Revogar o aceite dos termos no perfil | Sistema volta a exigir o aceite |

### 3.2 Turmas e conteúdos

| Código | Passos | Esperado |
|---|---|---|
| ALU-04 | Abrir "Turmas" | Lista só as turmas em que o aluno participa |
| ALU-05 | Buscar turma pelo nome (parcial, com acento, maiúsc./minúsc.) | Filtra corretamente |
| ALU-06 | Abrir a turma e ver os conteúdos | Mostra vídeos, livros, links, textos e arquivos da turma |
| ALU-07 | Marcar um conteúdo como **concluído** | Fica marcado; progresso/score atualiza |
| ALU-08 | Desmarcar a conclusão | Volta a ficar pendente |
| ALU-09 | Tentar concluir conteúdo com **prazo encerrado** (evento ligado ao conteúdo já passou) | Recusa: "O prazo deste conteúdo terminou em dd/MM"; aparece "Não concluído · prazo encerrado em dd/MM" |
| ALU-10 | Depois que o professor **re-disponibilizar** esse conteúdo (PRO-27), concluir de novo | Agora permite concluir |
| ALU-11 | Conteúdo ligado a um evento passado **e** a outro evento futuro | Deve permitir concluir (ainda tem prazo) |
| ALU-12 | Baixar arquivo de um conteúdo | Download funciona com o nome e tipo corretos |
| ALU-13 | Abrir vídeo do YouTube e livro do Google Books | Miniatura/capa aparecem; link abre o item certo |
| ALU-14 | Aluno 5 (fora da turma) abrir a URL da turma `/turmas/{id}` | "Você não participa desta turma." |
| ALU-15 | Aluno 5 abrir o link de download de arquivo da turma | "Você não tem acesso a este arquivo." |

### 3.3 Denúncia de conteúdo

| Código | Passos | Esperado |
|---|---|---|
| ALU-16 | Denunciar conteúdo **sem motivo** | "O motivo da denúncia é obrigatório" |
| ALU-17 | Motivo com mais de 500 caracteres | Recusa: máximo 500 |
| ALU-18 | Denunciar com motivo válido | Sucesso; conteúdo continua visível (só 1 denúncia) |
| ALU-19 | O **mesmo aluno** denunciar o mesmo conteúdo de novo | Não deve contar duas vezes |
| ALU-20 | Um **segundo aluno** denunciar o mesmo conteúdo | Conteúdo fica **suspenso** (limite de 2 atingido) e some/fica indisponível para os alunos |
| ALU-21 | Tentar concluir um conteúdo suspenso | Não permite |

### 3.4 Eventos, calendário e disponibilidade

| Código | Passos | Esperado |
|---|---|---|
| ALU-22 | Abrir o calendário de eventos | Mostra eventos das turmas do aluno e eventos gerais do admin |
| ALU-23 | Navegar entre meses e abrir o plano do dia | Datas corretas, sem erro |
| ALU-24 | Cadastrar disponibilidade de estudo (horas no dia) para hoje/futuro | "Disponibilidade cadastrada com sucesso!" |
| ALU-25 | Disponibilidade em dia que **já passou** | "Não é possível cadastrar disponibilidade em dias que já passaram" |
| ALU-26 | Horas negativas, 25 horas, texto | "Informe uma quantidade entre 0 e 24 horas" |
| ALU-27 | Cadastrar 0 horas | Aceito (dia sem estudo) |

### 3.5 Score e plano de estudos

| Código | Passos | Esperado |
|---|---|---|
| ALU-28 | Abrir "Score" | Lista as turmas (12 por página) com progresso |
| ALU-29 | Abrir o score de uma turma | Mostra situação de cada evento: possível, replanejar ou impossível |
| ALU-30 | Concluir conteúdos e voltar ao score | Valores mudam de acordo |
| ALU-31 | Sem disponibilidade cadastrada | Situação/plano coerentes (sem erro) |
| ALU-32 | Aluno 5 abrir `/score/turma/{id}` da turma alheia | "Você não participa desta turma." |
| ALU-33 | Abrir dashboard do aluno e trocar os filtros (período, turma, prioridade) | Gráficos atualizam sem erro |

### 3.6 Perfil

| Código | Passos | Esperado |
|---|---|---|
| ALU-34 | Abrir perfil e conferir os dados | Dados corretos |
| ALU-35 | Exportar meus dados | "Seus dados cadastrais foram enviados para o e-mail da sua conta." e o e-mail chega |
| ALU-36 | Solicitar exclusão de conta | Recebe código por e-mail (vale 5 min) |
| ALU-37 | Pedir outro código de exclusão em menos de 2 minutos | "Aguarde dois minutos entre os envios…" |
| ALU-38 | Confirmar exclusão com código errado | "Código inválido ou expirado…" |
| ALU-39 | Errar o código até o limite | "Limite de tentativas atingido. Solicite outro código." |
| ALU-40 | Cancelar a exclusão | Conta continua ativa |
| ALU-41 | Confirmar exclusão com código certo (usar conta descartável!) | Conta excluída; login não funciona mais |

### 3.7 Chamados (ajuda)

| Código | Passos | Esperado |
|---|---|---|
| ALU-42 | Abrir chamado sem assunto / sem descrição | Mensagens de obrigatório |
| ALU-43 | Assunto com mais de 150 e descrição com mais de 5000 caracteres | Recusa com limite |
| ALU-44 | Abrir chamado válido | Aparece em "Meus chamados" |
| ALU-45 | Enviar mensagem na conversa do chamado | Mensagem aparece para o admin |
| ALU-46 | Mensagem vazia | "Escreva uma mensagem" |
| ALU-47 | Responder chamado **já concluído** | "Este chamado já foi concluído. Abra outro chamado…" |
| ALU-48 | Abrir `/meus-chamados/{id}` de chamado de outro usuário | Acesso negado |

---

## 4. Professor

### 4.1 Turmas

| Código | Passos | Esperado |
|---|---|---|
| PRO-01 | Criar turma com nome e descrição válidos | "Turma cadastrada com sucesso." |
| PRO-02 | Turma sem nome / nome com mais de 100 / descrição com mais de 1000 | Recusa com mensagem |
| PRO-03 | Editar turma (Professor A, dono) | "Turma atualizada com sucesso." |
| PRO-04 | Professor B (não dono) tentar editar | "Apenas o professor responsável pode editar esta turma." |
| PRO-05 | Adicionar aluno pela busca de sugestões | "Pessoa adicionada com sucesso." |
| PRO-06 | Adicionar pessoa que já está na turma / e-mail inexistente | "Não foi possível adicionar a pessoa informada." |
| PRO-07 | Remover participante | "Participante removido com sucesso." |
| PRO-08 | Remover sem selecionar ninguém | "Selecione um participante válido." |
| PRO-09 | Professor C (sem vínculo) tentar adicionar/remover pessoas pela URL | Recusa |
| PRO-10 | Excluir turma | "Turma excluída com sucesso."; alunos não veem mais a turma |

### 4.2 Conteúdos na turma

| Código | Passos | Esperado |
|---|---|---|
| PRO-11 | Criar conteúdo **texto** | Aparece para os alunos |
| PRO-12 | Criar conteúdo **vídeo** buscando no YouTube | Busca lista vídeos com miniatura; ao clicar, preenche link, título e duração |
| PRO-13 | Clicar em "Carregar mais vídeos" | Traz a próxima página sem duplicar |
| PRO-14 | Criar conteúdo **livro** buscando no Google Books | Mesmo comportamento do PRO-12, com capa (ou espaço vazio sem capa) |
| PRO-15 | Buscar termo sem resultados | "Nenhum vídeo/livro encontrado." |
| PRO-16 | Criar conteúdo **link** de site **liberado** | Aceita |
| PRO-17 | Link de site **não liberado** | "O site x ainda não está liberado. … use o botão Solicitar site…" |
| PRO-18 | Link inválido (`abc`, `javascript:alert(1)`, `http://localhost`) | Recusa |
| PRO-19 | Criar conteúdo **arquivo**: PDF, PNG, JPG, DOCX, PPTX | Todos aceitos |
| PRO-20 | Arquivo acima de 50 MB | Recusa com mensagem clara (sem página de erro técnica) |
| PRO-21 | Arquivo `.exe`/`.zip` e `.txt` renomeado para `.pdf` | Recusa |
| PRO-22 | Conteúdo sem nome / nome com mais de 150 / descrição com mais de 5000 | Recusa com mensagem |
| PRO-23 | Editar conteúdo (título, descrição, link, duração) | Alterações aparecem para os alunos |
| PRO-24 | Excluir conteúdo da turma | Some da turma; arquivo não pode mais ser baixado |
| PRO-25 | Professor B (não autor) editar/excluir conteúdo do Professor A | Verificar se é permitido ou recusado (anotar) |

### 4.3 Re-disponibilizar conteúdo

| Código | Passos | Esperado |
|---|---|---|
| PRO-26 | Re-disponibilizar conteúdo **normal** (ativo, sem prazo encerrado) | "Conteúdo disponível novamente para os alunos concluírem." (não deve quebrar nada) |
| PRO-27 | Re-disponibilizar conteúdo com **prazo encerrado** | Sucesso; alunos voltam a poder concluir (ALU-10) |
| PRO-28 | Re-disponibilizar conteúdo **suspenso por denúncia** | Recusa: "Não foi possível re-disponibilizar este conteúdo." |
| PRO-29 | Re-disponibilizar conteúdo **removido** | Recusa |
| PRO-30 | Re-disponibilizar pela tela "Meus conteúdos" e pela tela da turma | Mesmo resultado nas duas telas |
| PRO-31 | Professor dono da turma (não autor) re-disponibilizar conteúdo do Professor B | Permitido (dono da turma pode) |
| PRO-32 | Professor C (sem vínculo) re-disponibilizar pela URL | Recusa |
| PRO-33 | Re-disponibilizar, depois **criar novo evento já passado** ligado ao conteúdo | Verificar se o prazo volta a valer (anotar) |

### 4.4 Meus conteúdos

| Código | Passos | Esperado |
|---|---|---|
| PRO-34 | Filtrar por situação: todos, ativos, suspensos por denúncia, removidos | Lista correta em cada filtro; contadores batem |
| PRO-35 | Buscar por nome | Filtra sem recarregar a página inteira |
| PRO-36 | Paginação / "carregar mais" | Não duplica nem pula conteúdos |
| PRO-37 | Escolher as turmas de um conteúdo (usar em várias turmas) | Aparece nas turmas marcadas |
| PRO-38 | Desmarcar todas as turmas | "Marque pelo menos uma turma. Para tirar o conteúdo de todas, use Remover." |
| PRO-39 | Remover conteúdo | "Conteúdo removido com sucesso."; aparece no filtro "removidos" |
| PRO-40 | Solicitar revisão de conteúdo **suspenso** | "Solicitação de análise enviada ao administrador." |
| PRO-41 | Solicitar revisão de conteúdo **ativo** | Recusa: "Não foi possível solicitar a análise deste conteúdo." |
| PRO-42 | Solicitar revisão duas vezes | Não duplica na fila do admin |

### 4.5 Solicitar site (domínio)

| Código | Passos | Esperado |
|---|---|---|
| PRO-43 | Solicitar site novo (ex.: `exemplo.com.br`) | Pedido vai para o admin |
| PRO-44 | Solicitar site já liberado ou já pedido | "O site x já está liberado ou já tem um pedido em análise." |
| PRO-45 | Link com usuário/senha (`https://a:b@site.com`) | "Informe apenas o link do site, sem usuário ou senha." |
| PRO-46 | Link com mais de 2048 caracteres | "Link muito longo…" |
| PRO-47 | Comentário com mais de 500 caracteres | "O comentário deve ter no máximo 500 caracteres." |
| PRO-48 | Colar link completo com caminho (`https://site.com/a/b?x=1`) | Pede/libera só o domínio |

### 4.6 Eventos da turma

| Código | Passos | Esperado |
|---|---|---|
| PRO-49 | Criar evento (prova, trabalho, apresentação, outro) com conteúdos ligados | "Evento cadastrado com sucesso!" |
| PRO-50 | Evento sem campos obrigatórios | "Preencha os campos obrigatórios do evento" |
| PRO-51 | Data final anterior ao início | "A data final nao pode ser anterior ao inicio" |
| PRO-52 | Ligar conteúdo de **outra** turma (alterando a página) | "Um dos conteudos nao pertence a turma" |
| PRO-53 | Criar evento em turma que não é dele | "Voce nao possui acesso a turma selecionada" |
| PRO-54 | Excluir evento próprio | "Evento excluido com sucesso!" |
| PRO-55 | Excluir evento de outro professor | "Voce nao possui permissao para excluir este evento" |
| PRO-56 | Clicar duas vezes em Salvar evento | Cria só um evento; botão mostra "Salvando…" e volta ao normal |
| PRO-57 | Aviso de conteúdos vencidos ao criar evento | Aparece quando há conteúdos com prazo encerrado |

### 4.7 Acompanhamento

| Código | Passos | Esperado |
|---|---|---|
| PRO-58 | Abrir "Acompanhamento" e uma turma | Lista alunos com situação de risco (25 por lote) |
| PRO-59 | Abrir o acompanhamento de um evento | Situação de cada aluno para o evento; barras de progresso com largura correta |
| PRO-60 | Professor C abrir acompanhamento da turma alheia | "Você não tem acesso a esta turma." |
| PRO-61 | Evento de outra turma na URL | "Evento não encontrado nesta turma." |
| PRO-62 | Dashboard do professor com filtros | Gráficos atualizam sem erro |

---

## 5. Administrador

### 5.1 Painel e usuários

| Código | Passos | Esperado |
|---|---|---|
| ADM-01 | Abrir painel admin | Números/contadores coerentes com o banco |
| ADM-02 | Listar, buscar e paginar usuários | Funciona; tabela ordena ao clicar nos cabeçalhos |
| ADM-03 | Cadastrar aluno, professor e administrador | "Usuário cadastrado com sucesso." |
| ADM-04 | Cadastrar com senhas diferentes | "As senhas não são iguais." |
| ADM-05 | Cadastrar com e-mail/RGM já existentes e dados inválidos (mesmas regras do AUT-04 a AUT-13) | Recusa com mensagem |
| ADM-06 | Editar aluno e professor | "Usuário atualizado com sucesso." |
| ADM-07 | Tentar editar um **administrador** pela tela de edição | "Esta página permite editar apenas alunos e professores." |
| ADM-08 | Desativar usuário e tentar logar com ele | Desativado; login recusado (AUT-29) |
| ADM-09 | Ativar de novo | Login volta a funcionar |
| ADM-10 | Admin master excluir outro administrador | "Administrador excluído com sucesso." |
| ADM-11 | Admin **comum** tentar excluir administrador | Recusa |
| ADM-12 | Admin tentar desativar/excluir **a si mesmo** | Verificar se é bloqueado (anotar) |

### 5.2 Turmas (admin)

| Código | Passos | Esperado |
|---|---|---|
| ADM-13 | Cadastrar turma escolhendo professor responsável | "Turma cadastrada com sucesso!" |
| ADM-14 | Cadastrar sem professor | "Selecione o professor responsável" |
| ADM-15 | Editar turma | "Turma atualizada com sucesso!" |
| ADM-16 | Adicionar e remover aluno | Mensagens de sucesso; aluno passa a ver/deixa de ver a turma |
| ADM-17 | Adicionar e remover professor | Mensagens de sucesso |
| ADM-18 | Adicionar aluno que já está na turma | "Não foi possível adicionar o aluno à turma." |
| ADM-19 | Remover o professor **responsável** | Verificar o que acontece com a turma (anotar) |

### 5.3 Eventos gerais

| Código | Passos | Esperado |
|---|---|---|
| ADM-20 | Cadastrar evento geral com tipo, prioridade, turma, professor e conteúdos | "Evento cadastrado com sucesso!" |
| ADM-21 | Tipo ou prioridade inválidos (alterando a página) | "Selecione um tipo válido." / "Selecione uma prioridade válida." |
| ADM-22 | Professor inativo ou de outra turma | "O professor selecionado não está ativo ou não pertence à turma." |
| ADM-23 | Conteúdo de outra turma | "Um dos conteúdos selecionados não pertence à turma." |
| ADM-24 | Editar evento | "Evento atualizado com sucesso!" |
| ADM-25 | Excluir evento | "Evento excluído com sucesso!" |
| ADM-26 | Listagem de eventos com paginação (25 por página) | Paginação correta |

### 5.4 Conteúdos e denúncias

| Código | Passos | Esperado |
|---|---|---|
| ADM-27 | "Gerenciar conteúdos": filtrar por situação e buscar | Lista correta |
| ADM-28 | "Conteúdos denunciados": ver conteúdo suspenso com a lista de denúncias e motivos | Motivos aparecem como texto (sem executar HTML) |
| ADM-29 | **Liberar** conteúdo suspenso | "Conteúdo liberado novamente."; alunos voltam a ver |
| ADM-30 | **Reprovar** sem motivo | "Informe o motivo da reprovação." |
| ADM-31 | Reprovar com motivo | "Conteúdo reprovado e removido."; professor vê como removido |
| ADM-32 | Liberar/reprovar conteúdo que não está em análise (outra aba já tratou) | "Este conteúdo não está aguardando análise." |
| ADM-33 | Conteúdo liberado recebe **novas** denúncias | Volta a ser suspenso ao atingir o limite de novo |

### 5.5 Sites (domínios)

| Código | Passos | Esperado |
|---|---|---|
| ADM-34 | Aprovar pedido de site | "Site liberado."; professor já consegue usar links desse site |
| ADM-35 | Rejeitar sem motivo | "Informe o motivo da rejeição." |
| ADM-36 | Rejeitar com motivo | "Pedido recusado."; professor vê o motivo |
| ADM-37 | Aprovar pedido já analisado (duas abas) | "Essa solicitação não existe ou já foi analisada." |

### 5.6 Chamados

| Código | Passos | Esperado |
|---|---|---|
| ADM-38 | Responder chamado | "Resposta enviada. O usuário já pode consultá-la em Meus chamados." |
| ADM-39 | Concluir chamado **sem ter respondido** | "Responda ao usuário antes de concluir o chamado." |
| ADM-40 | Concluir chamado respondido | "Chamado concluído com sucesso."; usuário recebe e-mail com PDF |
| ADM-41 | Responder chamado já concluído | "Este chamado já foi concluído." |
| ADM-42 | Conversa em tempo real entre admin e usuário | Mensagens aparecem dos dois lados |

### 5.7 Termos de uso

| Código | Passos | Esperado |
|---|---|---|
| ADM-43 | Publicar nova versão (ex.: `5.1`) com texto | Publicada; usuários precisam aceitar de novo (ALU-01) |
| ADM-44 | Versão em formato inválido (`v5`, `abc`) | "Informe a versão no formato numérico, por exemplo 1.1 ou 2.0." |
| ADM-45 | Versão repetida ou texto idêntico ao atual | "Já existe uma versão com esse número ou com exatamente esse texto." |
| ADM-46 | Texto vazio | "O texto dos termos não pode ficar vazio." |
| ADM-47 | Admin comum tentar publicar | Recusa (só master) |

### 5.8 Logs e auditoria

| Código | Passos | Esperado |
|---|---|---|
| ADM-48 | Abrir "Logs de sessões" e filtrar por data, usuário e duração | Filtros funcionam; data inicial maior que final mostra erro |
| ADM-49 | ID de usuário 0 ou negativo no filtro | "Informe um ID de usuário maior que zero." |
| ADM-50 | Abrir o detalhe de uma sessão | Mostra as ações em ordem, com IP, navegador, rota e resultado; e-mail aparece mascarado |
| ADM-51 | Deixar a tela de logs aberta e fazer ações em outra conta | Atualiza sozinha (a cada ~10 s) |
| ADM-52 | Fazer uma ação com erro (ex.: ALU-16) e conferir o log | Registro com o resultado de falha e mensagem descritiva, **sem duplicar** |
| ADM-53 | "Acessos sem login": filtrar por período e abrir um IP | Lista acessos; IPs com muitos acessos marcados como suspeitos |
| ADM-54 | Conferir que nenhum log mostra senha, código 2FA ou e-mail completo | Nada sensível aparece |

---

## 6. Fluxos completos entre perfis

Estes testes juntam vários perfis e são os que mais encontram bugs. Fazer em grupo.

| Código | Fluxo | Esperado em cada etapa |
|---|---|---|
| FLX-01 | **Denúncia completa:** Professor A cria conteúdo → Aluno 1 e Aluno 2 denunciam → conteúdo suspenso → Professor A solicita revisão → Admin **libera** | Suspende na 2ª denúncia; aparece na fila do admin; volta a ficar visível para os alunos |
| FLX-02 | Mesmo fluxo, mas Admin **reprova** | Conteúdo removido; professor vê como removido; não pode re-disponibilizar |
| FLX-03 | **Prazo:** Professor cria conteúdo + evento com data/hora daqui a 5 min → aguardar passar → aluno tenta concluir → professor re-disponibiliza → aluno conclui | Recusa após o prazo; aceita depois de re-disponibilizar |
| FLX-04 | **Site:** Professor tenta link de site novo → solicita site → admin aprova → professor cria o link | Recusa antes; aceita depois |
| FLX-05 | **Site recusado:** mesmo fluxo com admin rejeitando | Professor vê o motivo; link continua recusado |
| FLX-06 | **Chamado:** aluno abre → admin responde → aluno responde → admin conclui | Conversa nos dois lados; e-mail com PDF ao concluir; chamado fechado para novas mensagens |
| FLX-07 | **Termos:** admin master publica versão nova → aluno, professor e admin comum logam | Todos precisam aceitar antes de continuar |
| FLX-08 | **Desativação:** admin desativa um aluno **enquanto ele está logado** | Na próxima ação o aluno perde o acesso |
| FLX-09 | **Remoção da turma:** professor remove aluno enquanto o aluno está com a turma aberta | Ao recarregar, aluno não acessa mais a turma |
| FLX-10 | **Score:** aluno cadastra disponibilidade baixa e há evento grande próximo | Score mostra "impossível" ou "replanejar"; professor vê o aluno em risco no acompanhamento |
| FLX-11 | **Exclusão de conta:** aluno com conclusões e denúncias exclui a conta | Turma, acompanhamento e denúncias continuam funcionando sem erro |
| FLX-12 | **Conteúdo em várias turmas:** usar o mesmo conteúdo em 2 turmas e suspender em uma | Verificar se a suspensão vale para as duas (anotar) |

---

## 7. Segurança básica (qualquer perfil)

| Código | Passos | Esperado |
|---|---|---|
| SEG-01 | Logado como aluno, abrir URLs de professor (`/meus-conteudos`, `/acompanhamento`) e de admin (`/admin/...`) | Acesso negado ou redireciona |
| SEG-02 | Logado como professor, abrir URLs de admin | Acesso negado |
| SEG-03 | Trocar o número da turma/conteúdo/evento/chamado na URL por um de outro usuário | Acesso negado em todos os casos |
| SEG-04 | Colar os textos maliciosos da seção 0.2 em **todos** os campos de texto | Texto aparece literal, nada executa |
| SEG-05 | Inspecionar (F12) e alterar o valor de um campo escondido ou de um select antes de enviar | Servidor recusa valores inválidos |
| SEG-06 | Deixar a sessão parada por bastante tempo e depois clicar em algo | Pede login de novo, sem erro técnico |
| SEG-07 | Console do navegador em todas as telas | Nenhum erro, principalmente de "Content Security Policy" |

---

## 8. Visual e usabilidade

| Código | Passos | Esperado |
|---|---|---|
| GER-01 | Percorrer todas as telas no **tema escuro** | Nenhum texto ilegível (preto no escuro) |
| GER-02 | Percorrer as telas principais no **celular** | Nada cortado nem sobreposto; tabelas legíveis |
| GER-03 | Mensagens de sucesso/erro | Aparecem como aviso no canto; sucesso some sozinho, erro fica até fechar |
| GER-04 | Textos e acentos | Sem erros de português nem caracteres quebrados (`Ã§`, `�`) |
| GER-05 | Botões e links | Todos levam a algum lugar; nenhum botão "morto" |
| GER-06 | Datas e horários | Sempre no horário de Brasília e formato dd/MM/aaaa |
| GER-07 | Telas vazias (turma sem conteúdo, sem eventos, sem chamados) | Mostram mensagem amigável, não tela em branco |

---

## 9. Modelo para registrar bug

Copie um bloco por bug:

```
Código do caso: ALU-09   (ou "fora do roteiro")
Perfil: aluno / professor / admin
Tela/URL: /turmas/12
Navegador e aparelho: Chrome no notebook / Safari no iPhone
Tema: claro / escuro
Passos:
  1. ...
  2. ...
Esperado: ...
Aconteceu: ...
Erro no console (F12): sim/não — colar a mensagem
Print: anexar
Gravidade: alta (impede usar) / média (atrapalha) / baixa (visual)
Quem encontrou: ...
```
