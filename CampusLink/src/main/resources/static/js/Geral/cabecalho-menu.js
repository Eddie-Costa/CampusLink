// menu do cabecalho destaca a pagina atual e controla o menu da conta
// fica em arquivo proprio para a politica de seguranca de conteudo (csp) nao precisar liberar scripts inline
// destacar pagina atual marca no menu o link que corresponde ao endereco aberto
document.addEventListener('DOMContentLoaded', function () {
    var caminho = window.location.pathname;
    var melhor = null;
    document.querySelectorAll('.site-header-nav ul.nav .nav-link').forEach(function (link) {
        var destino = new URL(link.href, window.location.origin).pathname;
        // escolher link mais especifico prefere o endereco mais longo que comeca o caminho atual
        if (destino !== '/' && (caminho === destino || caminho.startsWith(destino + '/'))
                && (!melhor || destino.length > melhor.destino.length)) {
            melhor = { link: link, destino: destino };
        }
    });
    // marcar link encontrado aplica o destaque e informa a pagina atual para leitores de tela
    if (melhor) {
        melhor.link.classList.add('active');
        melhor.link.setAttribute('aria-current', 'page');
    }
});

// preparar menu da conta configura abertura posicionamento e fechamento por clique ou teclado
(() => {
    const menu = document.querySelector('.account-menu');
    const botao = document.getElementById('menuConta');
    const opcoes = document.querySelector('.account-dropdown');
    // configurar menu do perfil exige o menu o botao e a lista de opcoes
    if (!menu || !botao || !opcoes) return;

    // fechar menu da conta oculta as opcoes e limpa a posicao calculada
    const fecharMenu = () => {
        botao.setAttribute('aria-expanded', 'false');
        opcoes.classList.remove('show');
        opcoes.style.removeProperty('top');
        opcoes.style.removeProperty('left');
    };

    // posicionar menu da conta mantem as opcoes proximas ao avatar e dentro da janela
    const posicionarMenu = () => {
        // posicionar menu aberto ignora o ajuste quando a lista esta fechada
        if (!opcoes.classList.contains('show')) return;

        const margem = 12;
        const avatar = botao.getBoundingClientRect();
        const largura = Math.min(opcoes.offsetWidth, window.innerWidth - margem * 2);
        const esquerda = Math.max(margem, Math.min(avatar.right - largura, window.innerWidth - largura - margem));
        const altura = opcoes.offsetHeight;
        let topo = avatar.bottom + 8;

        // ajustar menu a tela posiciona o menu acima do avatar quando falta espaco abaixo
        if (topo + altura > window.innerHeight - margem) {
            topo = Math.max(margem, avatar.top - altura - 8);
        }

        opcoes.style.left = `${esquerda}px`;
        opcoes.style.top = `${topo}px`;
    };

    // alternar menu da conta abre ou fecha as opcoes e ajusta sua posicao
    botao.addEventListener('click', () => {
        const abrir = botao.getAttribute('aria-expanded') !== 'true';
        botao.setAttribute('aria-expanded', String(abrir));
        opcoes.classList.toggle('show', abrir);
        // posicionar menu ao abrir agenda o ajuste de posicao quando o menu e exibido
        if (abrir) requestAnimationFrame(posicionarMenu);
    });

    window.addEventListener('resize', posicionarMenu);
    window.addEventListener('scroll', posicionarMenu, true);

    // fechar conta por clique oculta o menu ao escolher uma opcao ou clicar fora
    document.addEventListener('click', event => {
        // fechar menu do perfil fecha ao clicar fora ou escolher uma opcao
        if (!menu.contains(event.target) || event.target.closest('.dropdown-item')) {
            fecharMenu();
        }
    });

    // fechar conta com escape oculta as opcoes e devolve o foco ao botao
    document.addEventListener('keydown', event => {
        // fechar menu com escape oculta a lista e devolve o foco ao botao
        if (event.key === 'Escape' && botao.getAttribute('aria-expanded') === 'true') {
            fecharMenu();
            botao.focus();
        }
    });
})();
