// pagina de erro liga o botao de voltar a pagina anterior
// fica em arquivo proprio para a politica de seguranca de conteudo (csp) nao precisar liberar scripts e eventos inline
document.getElementById('voltarPagina')?.addEventListener('click', () => history.back());
