// acompanhamento em tempo real recarrega os blocos marcados da tela de logs a cada 10 segundos
// a atualizacao pausa apos 15 minutos sem o administrador mexer na pagina, para a sessao dele poder expirar normalmente
(() => {
    const INTERVALO_MS = 10000;
    const PAUSA_POR_INATIVIDADE_MS = 15 * 60 * 1000;
    let ultimaInteracao = Date.now();
    let aviso = null;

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

        aviso = document.createElement("p");
        aviso.className = "alert alert-secondary";
        aviso.setAttribute("role", "status");
        aviso.textContent = "Atualização automática pausada por inatividade. Mexa na página para retomar.";
        primeiro.before(aviso);
    }

    // atualizar blocos busca a mesma pagina e troca cada bloco marcado pela versao nova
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

        // consultar pagina atual tenta trazer os dados novos sem interromper o administrador quando falha
        try {
            const resposta = await fetch(window.location.href, {
                headers: { "X-Requested-With": "XMLHttpRequest" }
            });

            // descartar resposta invalida mantem os dados atuais quando o servidor nao confirma a consulta
            if (!resposta.ok) {
                return;
            }

            const pagina = new DOMParser().parseFromString(await resposta.text(), "text/html");

            blocos.forEach((bloco) => {
                const novo = pagina.getElementById(bloco.id);

                // trocar bloco substitui apenas quando a resposta trouxe o mesmo bloco
                if (novo) {
                    bloco.replaceWith(novo);
                }
            });
        } catch (erro) {
            console.warn("Não foi possível atualizar os logs em tempo real.", erro);
        }
    }

    ["click", "keydown", "mousemove", "scroll", "touchstart"].forEach((evento) => {
        document.addEventListener(evento, registrarInteracao, { passive: true });
    });
    setInterval(atualizarBlocos, INTERVALO_MS);
})();
