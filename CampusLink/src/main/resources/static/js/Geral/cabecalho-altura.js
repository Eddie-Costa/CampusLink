// altura do cabecalho mantem a variavel --campus-header-altura igual ao fim real da navegacao
// fica em arquivo proprio para a politica de seguranca de conteudo (csp) nao precisar liberar scripts inline
// acompanhar altura do cabecalho atualiza o limite em carregamento rolagem redimensionamento e abertura de janelas
(function () {
    // atualizar altura do cabecalho grava o limite inferior da navegacao para posicionar os demais elementos
    function atualizarAlturaHeader() {
        var header = document.querySelector('.site-header-nav');
        var limite = header ? Math.max(0, Math.round(header.getBoundingClientRect().bottom)) : 0;
        document.documentElement.style.setProperty('--campus-header-altura', limite + 'px');
    }

    // acompanhar o tamanho real atualiza o espaco no mesmo quadro em que o cabecalho muda e evita que a pagina pule
    var cabecalho = document.currentScript && document.currentScript.closest('.site-header-nav');
    if (cabecalho && 'ResizeObserver' in window) {
        new ResizeObserver(atualizarAlturaHeader).observe(cabecalho);
    }

    document.addEventListener('DOMContentLoaded', atualizarAlturaHeader);
    window.addEventListener('load', atualizarAlturaHeader);
    document.addEventListener('show.bs.modal', atualizarAlturaHeader);
    window.addEventListener('resize', atualizarAlturaHeader);
    window.addEventListener('scroll', atualizarAlturaHeader, { passive: true });
})();
