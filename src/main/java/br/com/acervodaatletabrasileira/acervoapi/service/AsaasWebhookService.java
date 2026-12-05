package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.model.StatusFinanceiro;
import br.com.acervodaatletabrasileira.acervoapi.model.Transacao;
import br.com.acervodaatletabrasileira.acervoapi.repository.TransacaoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

/**
 * Processa os eventos recebidos via webhook do Asaas e concilia a
 * Transacao local com a cobrança no gateway.
 *
 * RESPONSABILIDADE:
 * - Localizar a Transacao correspondente (via externalReference)
 * - Atualizar o status financeiro local e os valores efetivos
 *   (valor líquido do gateway, tarifa e sobra da plataforma)
 *
 * IMPORTANTE:
 * - NÃO toma decisão jurídica.
 * - NÃO registra na Blockchain (isso é um ato institucional separado,
 *   acionado manualmente via Governança/Admin).
 * - É idempotente: receber o mesmo evento duas vezes não duplica efeito,
 *   só reescreve o mesmo status.
 */
@Service
@Slf4j
public class AsaasWebhookService {

    private final TransacaoRepository transacaoRepository;

    /** Eventos sem payment.status útil que ainda assim encerram a cobrança. */
    private static final Set<String> EVENTOS_REMOCAO = Set.of("PAYMENT_DELETED");

    private static final Map<String, String> STATUS_POR_EVENTO = Map.of(
            "PAYMENT_CONFIRMED", "CONFIRMED",
            "PAYMENT_RECEIVED", "RECEIVED",
            "PAYMENT_OVERDUE", "OVERDUE",
            "PAYMENT_REFUNDED", "REFUNDED"
    );

    /** Entrega do original quando o pagamento é confirmado (opcional nos testes). */
    private PedidoLicenciamentoService posPagamento;

    public AsaasWebhookService(TransacaoRepository transacaoRepository) {
        this.transacaoRepository = transacaoRepository;
    }

    @Autowired(required = false)
    public void setPosPagamento(@Lazy PedidoLicenciamentoService posPagamento) {
        this.posPagamento = posPagamento;
    }

    @SuppressWarnings("unchecked")
    public Mono<Void> processarEvento(Map<String, Object> payload) {

        String evento = (String) payload.get("event");
        Object paymentObj = payload.get("payment");

        if (evento == null || !(paymentObj instanceof Map)) {
            log.warn("Webhook Asaas recebido em formato inesperado: {}", payload);
            return Mono.empty();
        }

        Map<String, Object> payment = (Map<String, Object>) paymentObj;
        Object externalReference = payment.get("externalReference");

        if (externalReference == null || externalReference.toString().isBlank()) {
            log.warn("Webhook Asaas sem externalReference, evento: {}", evento);
            return Mono.empty();
        }

        String transacaoId = externalReference.toString();

        // Normalmente o payment traz o status; se não trouxer, deduz pelo evento.
        if (payment.get("status") == null && STATUS_POR_EVENTO.containsKey(evento)) {
            payment = new java.util.HashMap<>(payment);
            payment.put("status", STATUS_POR_EVENTO.get(evento));
        }
        Map<String, Object> pagamento = payment;

        return transacaoRepository.findById(transacaoId)
                .switchIfEmpty(Mono.fromRunnable(() ->
                        log.warn("Webhook Asaas: transação {} não encontrada localmente", transacaoId)))
                .flatMap(transacao -> aplicarPagamento(transacao, pagamento, EVENTOS_REMOCAO.contains(evento))
                        ? transacaoRepository.save(transacao)
                                .doOnNext(t -> log.info("Transação {} conciliada pelo evento {}: {}",
                                        t.getId(), evento, t.getStatusFinanceiro()))
                        : Mono.empty())
                // Pagamento confirmado: aprova a licença e envia o original.
                // Uma falha aqui não pode fazer o Asaas reenviar o webhook sem fim.
                .flatMap(t -> posPagamento == null || !StatusFinanceiro.liquidada(t)
                        ? Mono.empty()
                        : posPagamento.aoConfirmarPagamento(t)
                                .onErrorResume(e -> {
                                    log.error("Falha na entrega pós-pagamento da transação {}", t.getId(), e);
                                    return Mono.empty();
                                }))
                .then();
    }

    /**
     * Copia para a Transacao o que o Asaas diz sobre a cobrança.
     * Usado pelo webhook e pela sincronização manual (mesmas regras).
     *
     * @return true se algo mudou
     */
    public static boolean aplicarPagamento(Transacao transacao, Map<String, Object> payment, boolean removida) {
        String statusAsaas = payment.get("status") == null ? null : payment.get("status").toString();
        String novoStatus = removida ? StatusFinanceiro.CANCELADA_GATEWAY : StatusFinanceiro.doStatusAsaas(statusAsaas);

        if (statusAsaas != null) transacao.setStatusGateway(statusAsaas);
        if (novoStatus != null) transacao.setStatusFinanceiro(novoStatus);

        Object invoiceUrl = payment.get("invoiceUrl");
        if (invoiceUrl != null) transacao.setLinkPagamento(invoiceUrl.toString());

        Object comprovante = payment.get("transactionReceiptUrl");
        if (comprovante != null) transacao.setComprovanteUrl(comprovante.toString());

        BigDecimal liquido = decimal(payment.get("netValue"));
        BigDecimal bruto = transacao.getValorBrutoTotal();
        if (liquido != null && bruto != null) {
            transacao.setValorLiquidoGateway(liquido);
            transacao.setTaxaGateway(bruto.subtract(liquido).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
            BigDecimal repasse = transacao.getValorLiquidoRepasse() == null ? BigDecimal.ZERO : transacao.getValorLiquidoRepasse();
            transacao.setValorLiquidoPlataforma(liquido.subtract(repasse).setScale(2, RoundingMode.HALF_UP));
        }

        transacao.setAtualizadoEm(Instant.now());
        return true;
    }

    private static BigDecimal decimal(Object valor) {
        if (valor == null) return null;
        try {
            return new BigDecimal(valor.toString()).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
