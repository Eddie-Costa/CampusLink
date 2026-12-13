// acompanhamento em tempo real busca os dados em json e monta os blocos marcados da tela de logs a cada 10 segundos
// a montagem usa somente tags literais, textContent e append, para nenhuma resposta do servidor virar html
// a atualizacao pausa apos 15 minutos sem o administrador mexer na pagina, para a sessao dele poder expirar normalmente
(() => {
    const INTERVALO_MS = 10000;
    const PAUSA_POR_INATIVIDADE_MS = 15 * 60 * 1000;
    let ultimaInteracao = Date.now();
    let aviso = null;

    // fontes liga cada bloco marcado ao endereco do json e a funcao que o monta
    const fontes = {
        blocoSessoesAtivas: { endereco: () => "/admin/logs-sessoes/ativas/dados", desenhar: desenharAtivas },
        blocoDetalheSessao: {
            endereco: () => window.location.pathname.replace(/\/$/, "") + "/dados",
            desenhar: desenharDetalhe
        }
    };

    // registrar interacao guarda o horario do ultimo uso da pagina e retoma a atualizacao pausada
    function registrarInteracao() {
        ultimaInteracao = Date.now();

        // remover aviso indica que a atualizacao voltou a funcionar
        if (aviso) {
            aviso.remove();
            aviso = null;
        }
    }

    // mostrar aviso explica ao administrador por que os dados pararam de atualizar
    function mostrarAvisoDePausa() {
        const primeiro = document.querySelector("[data-tempo-real]");

        // evitar aviso repetido ou sem lugar para aparecer
        if (aviso || !primeiro) {
            return;
        }

        aviso = definir(document.createElement("p"), "Atualização automática pausada por inatividade. Mexa na página para retomar.", "alert alert-secondary");
        aviso.setAttribute("role", "status");
        primeiro.before(aviso);
    }

    // definir preenche um elemento ja criado com texto puro e classes, sem interpretar html
    function definir(no, texto, classe) {
        if (texto !== undefined && texto !== null) {
            no.textContent = texto;
        }
        if (classe) {
            no.className = classe;
        }
        return no;
    }

    // trocar conteudo esvazia o bloco e coloca os novos nos no lugar dos antigos
    function trocarConteudo(bloco, ...nos) {
        bloco.textContent = "";
        bloco.append(...nos);
    }

    // campo monta o par de rotulo e valor da lista de dados do detalhe
    function campo(rotulo, valor, colunas, classeValor) {
        const item = definir(document.createElement("div"), null, colunas);
        item.append(definir(document.createElement("dt"), rotulo), definir(document.createElement("dd"), valor, classeValor));
        return item;
    }

    // desenhar ativas monta o cabecalho e a tabela das sessoes em andamento ou a mensagem de lista vazia
    function desenharAtivas(bloco, dados) {
        const titulo = definir(document.createElement("h2"), "Sessões ativas agora", "h5 mb-0");
        const cabecalho = definir(document.createElement("div"), null, "d-flex flex-wrap justify-content-between gap-2 mb-3");
        titulo.id = "tituloAtivas";
        cabecalho.append(titulo, definir(document.createElement("span"), dados.resumo));

        if (dados.sessoes.length === 0) {
            trocarConteudo(bloco, cabecalho, definir(document.createElement("p"), "Nenhuma sessão ativa no momento.", "text-secondary mb-0"));
            return;
        }

        const tabela = definir(document.createElement("table"), null, "table table-hover align-middle logs-tabela");
        const cabecalhoTabela = document.createElement("thead");
        const linhaCabecalho = document.createElement("tr");
        const corpo = document.createElement("tbody");

        ["ID da sessão", "ID do usuário", "Nome", "Início", "Última atividade", "Ação"].forEach((rotulo) => {
            const celula = definir(document.createElement("th"), rotulo);
            celula.setAttribute("scope", "col");
            linhaCabecalho.append(celula);
        });
        cabecalhoTabela.append(linhaCabecalho);
        tabela.append(definir(document.createElement("caption"), "Sessões ativas", "visually-hidden"), cabecalhoTabela, corpo);

        dados.sessoes.forEach((sessao) => {
            const link = definir(document.createElement("a"), "Visualizar logs", "btn btn-sm btn-outline-primary");
            const acao = document.createElement("td");
            const linha = document.createElement("tr");

            link.href = "/admin/logs-sessoes/" + encodeURIComponent(sessao.sessaoLogId);
            acao.append(link);
            linha.append(
                definir(document.createElement("td"), sessao.sessaoLogId, "logs-id"),
                definir(document.createElement("td"), sessao.usuarioId),
                definir(document.createElement("td"), sessao.nome),
                definir(document.createElement("td"), sessao.inicio),
                definir(document.createElement("td"), sessao.ultimaAtividade),
                acao
            );
            corpo.append(linha);
        });

        const envoltorio = definir(document.createElement("div"), null, "table-responsive");
        envoltorio.append(tabela);
        trocarConteudo(bloco, cabecalho, envoltorio);
    }

    // desenhar evento monta o cartao de uma ocorrencia do log com a ocultacao e os detalhes ja decididos pelo servidor
    function desenharEvento(evento) {
        const item = definir(document.createElement("li"), null, "logs-evento logs-evento-" + evento.nivelClasse + (evento.oculto ? " logs-evento-oculto" : ""));
        const topo = definir(document.createElement("div"), null, "logs-evento-topo");
        const detalhes = Object.entries(evento.detalhes || {});

        topo.append(definir(document.createElement("span"), evento.nivelRotulo, "badge text-bg-" + evento.nivelClasse));
        if (evento.horario) {
            topo.append(definir(document.createElement("time"), evento.horario));
        }
        if (evento.origem) {
            topo.append(definir(document.createElement("span"), evento.origem, "logs-evento-origem"));
        }
        item.append(topo, definir(document.createElement("p"), evento.mensagem, "logs-evento-mensagem"));

        if (detalhes.length > 0) {
            const lista = definir(document.createElement("dl"), null, "logs-evento-detalhes");
            detalhes.forEach(([rotulo, valor]) => {
                const par = definir(document.createElement("div"), null, rotulo === "Navegador" ? "logs-detalhe-largo" : null);
                par.append(definir(document.createElement("dt"), rotulo), definir(document.createElement("dd"), valor));
                lista.append(par);
            });
            item.append(lista);
        }

        if (evento.excecao) {
            const excecao = definir(document.createElement("details"), null, "logs-evento-excecao");
            excecao.append(definir(document.createElement("summary"), "Ver erro técnico"), definir(document.createElement("pre"), evento.excecao));
            item.append(excecao);
        }
        return item;
    }

    // desenhar detalhe monta os dados da sessao, os eventos e o texto original
    function desenharDetalhe(bloco, dados) {
        const titulo = definir(document.createElement("h2"), "Detalhes da sessão", "h5 mb-3");
        const dl = definir(document.createElement("dl"), null, "row logs-dados");
        const tituloEventos = definir(document.createElement("h2"), "Eventos da sessão ", "h5");
        const partes = [titulo, dl, tituloEventos];
        const texto = definir(document.createElement("details"), null, "mt-3");
        const pre = definir(document.createElement("pre"), dados.logCompleto, "logs-texto mt-2");

        titulo.id = "tituloDetalhes";
        dl.append(
            campo("ID da sessão", dados.sessaoLogId, "col-md-6", "logs-id"),
            campo("Usuário", dados.usuarioNome + " · ID: " + dados.usuarioId, "col-md-6"),
            campo("Início", dados.inicio, "col-md-4"),
            campo("Encerramento", dados.encerramento, "col-md-4"),
            campo("Duração", dados.duracao, "col-md-4"),
            campo("Motivo do encerramento", dados.motivo, "col-md-4")
        );
        tituloEventos.append(definir(document.createElement("span"), String(dados.eventos.length), "badge text-bg-secondary"));
        partes.push(definir(document.createElement("p"), "Do mais antigo para o mais recente, em horário de Brasília. Ocorrências com possíveis dados de autenticação são ocultadas por segurança.", "text-secondary"));

        if (dados.eventos.length === 0) {
            partes.push(definir(document.createElement("p"), "Nenhum log disponível nesta sessão.", "text-secondary"));
        } else {
            const lista = definir(document.createElement("ol"), null, "logs-eventos");
            dados.eventos.forEach((evento) => lista.append(desenharEvento(evento)));
            partes.push(lista);
        }

        pre.tabIndex = 0;
        pre.setAttribute("aria-label", "Logs consolidados da sessão");
        texto.append(definir(document.createElement("summary"), "Ver texto original"), pre);
        partes.push(texto);
        trocarConteudo(bloco, ...partes);
    }

    // atualizar blocos busca o json de cada bloco marcado e monta a versao nova no lugar da anterior
    async function atualizarBlocos() {
        const blocos = document.querySelectorAll("[data-tempo-real]");

        // ignorar atualizacao evita consultas quando nao ha bloco marcado ou a aba esta escondida
        if (blocos.length === 0 || document.visibilityState !== "visible") {
            return;
        }

        // pausar por inatividade deixa de manter a sessao viva quando ninguem esta olhando a tela
        if (Date.now() - ultimaInteracao >= PAUSA_POR_INATIVIDADE_MS) {
            mostrarAvisoDePausa();
            return;
        }

        for (const bloco of blocos) {
            const fonte = fontes[bloco.id];

            if (!fonte) {
                continue;
            }

            // consultar dados mantem o conteudo atual quando o servidor falha ou nega a consulta
            try {
                const resposta = await fetch(fonte.endereco(), {
                    headers: { Accept: "application/json" },
                    cache: "no-store"
                });

                if (!resposta.ok) {
                    continue;
                }

                fonte.desenhar(bloco, await resposta.json());
            } catch (erro) {
                console.warn("Não foi possível atualizar os logs em tempo real.");
            }
        }
    }

    ["click", "keydown", "mousemove", "scroll", "touchstart"].forEach((evento) => {
        document.addEventListener(evento, registrarInteracao, { passive: true });
    });
    setInterval(atualizarBlocos, INTERVALO_MS);
})();
