// larguras dinamicas aplica a largura calculada no servidor, como o percentual das barras de progresso
// o valor vem em data-largura e entra pelo javascript porque a politica de seguranca de conteudo (csp) bloqueia style inline
// aceitar so numero com % ou px impede que um valor inesperado vire outra regra de estilo
document.querySelectorAll('[data-largura]').forEach(function (elemento) {
    var largura = elemento.dataset.largura;
    if (/^\d+(\.\d+)?(%|px)$/.test(largura)) elemento.style.width = largura;
});
