package br.com.acervodaatletabrasileira.acervoapi.model;

/**
 * Ciclo de vida jurídico de um licenciamento.
 *
 * IMPORTANTE:
 * Este enum controla apenas o estado jurídico do licenciamento.
 * O registro em Blockchain é tratado separadamente
 * via campos específicos (blockchainTxId e dataRegistroBlockchain).
 */
public enum StatusLicenciamento {

    SOLICITADO,          // Proposta criada (ou pedido feito pelo site)
    AGUARDANDO_PAGAMENTO,// Curadoria aprovou o pedido; cobrança enviada
    EM_ANALISE_JURIDICA, // Jurídico avaliando
    APROVADO,            // Autorizado para uso
    NEGADO,              // Bloqueado juridicamente
    CANCELADO,           // Cancelado administrativamente
    FINALIZADO,          // Licenciamento expirado
    /** Registros da primeira versão do sistema (e qualquer status antigo desconhecido). */
    PENDENTE;

    /** Lê o status do banco sem quebrar com valores de versões anteriores. */
    public static StatusLicenciamento doBanco(String valor) {
        if (valor == null || valor.isBlank()) return null;
        try {
            return valueOf(valor.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return PENDENTE;
        }
    }
}
