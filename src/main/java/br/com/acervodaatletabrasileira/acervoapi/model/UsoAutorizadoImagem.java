package br.com.acervodaatletabrasileira.acervoapi.model;

/**
 * Até onde uma pessoa da imagem autorizou o uso (níveis cumulativos, Luciane 2026-12-06).
 * Memória e pesquisa no próprio Acervo seguem abertas em qualquer caso: isto registra o direito
 * da pessoa e decide o que pode ser licenciado.
 */
public enum UsoAutorizadoImagem {
    /** Pesquisa, memória e educação. */
    PESQUISA,
    /** Também editorial, exposição e institucional. */
    EDITORIAL,
    /** Também comercial (publicidade, produto). */
    COMERCIAL
}
