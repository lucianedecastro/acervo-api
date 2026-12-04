package br.com.acervodaatletabrasileira.acervoapi.model;

/**
 * Valores possíveis de {@link Transacao#getStatusFinanceiro()}.
 *
 * Mantidos como String no banco (compatibilidade com os documentos
 * já gravados); esta classe só centraliza os nomes para não
 * espalhar literais pelo código.
 */
public final class StatusFinanceiro {

    /** Transação criada, cobrança ainda não confirmada pelo gateway. */
    public static final String PENDENTE_GATEWAY = "PENDENTE_GATEWAY";

    /** Pagamento confirmado pelo webhook do Asaas: único status que conta como dinheiro recebido. */
    public static final String LIQUIDADA = "LIQUIDADA";

    /** Cobrança cancelada, vencida ou estornada no gateway. */
    public static final String CANCELADA_GATEWAY = "CANCELADA_GATEWAY";

    /** Falha ao criar a cobrança no gateway. */
    public static final String ERRO_GATEWAY = "ERRO_GATEWAY";

    /**
     * Nomes gravados por versões antigas (dados de teste de jan/2026)
     * que significam venda paga. Contam como LIQUIDADA.
     */
    private static final java.util.Set<String> ALIASES_LIQUIDADA = java.util.Set.of("CONCLUIDA", "APROVADO");

    private StatusFinanceiro() {
    }

    public static boolean liquidada(String status) {
        return LIQUIDADA.equals(status) || ALIASES_LIQUIDADA.contains(status);
    }

    public static boolean liquidada(Transacao t) {
        return t != null && liquidada(t.getStatusFinanceiro());
    }
}
