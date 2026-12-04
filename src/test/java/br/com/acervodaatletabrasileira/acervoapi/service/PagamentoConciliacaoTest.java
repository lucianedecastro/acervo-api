package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.PropostaLicenciamentoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.TransacaoResponseDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusFinanceiro;
import br.com.acervodaatletabrasileira.acervoapi.model.Transacao;
import br.com.acervodaatletabrasileira.acervoapi.repository.*;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Conciliação da venda com o Asaas: status, tarifa e o que sobra para cada lado. */
class PagamentoConciliacaoTest {

    private static Transacao venda() {
        Transacao t = new Transacao();
        t.setId("t1");
        t.setItemId("i1");
        t.setValorBrutoTotal(new BigDecimal("100.00"));
        t.setValorLiquidoRepasse(new BigDecimal("85.00"));
        t.setValorComissaoPlataforma(new BigDecimal("15.00"));
        t.setStatusFinanceiro(StatusFinanceiro.PENDENTE_GATEWAY);
        t.setGatewayId("pay_1");
        return t;
    }

    @Test
    void pagamentoRecebido_liquidaERegistraTarifa() {
        Transacao t = venda();
        AsaasWebhookService.aplicarPagamento(t, Map.of(
                "status", "RECEIVED", "value", 100.0, "netValue", 98.01,
                "invoiceUrl", "https://sandbox.asaas.com/i/1"), false);

        assertThat(t.getStatusFinanceiro()).isEqualTo(StatusFinanceiro.LIQUIDADA);
        assertThat(t.getStatusGateway()).isEqualTo("RECEIVED");
        assertThat(t.getValorLiquidoGateway()).isEqualByComparingTo("98.01");
        assertThat(t.getTaxaGateway()).isEqualByComparingTo("1.99");
        // Repasse da atleta é fixo: a tarifa sai da parte da plataforma.
        assertThat(t.getValorLiquidoRepasse()).isEqualByComparingTo("85.00");
        assertThat(t.getValorLiquidoPlataforma()).isEqualByComparingTo("13.01");
        assertThat(t.getLinkPagamento()).isEqualTo("https://sandbox.asaas.com/i/1");
    }

    @Test
    void statusDoAsaas_viramStatusLocais() {
        assertThat(StatusFinanceiro.doStatusAsaas("CONFIRMED")).isEqualTo(StatusFinanceiro.LIQUIDADA);
        assertThat(StatusFinanceiro.doStatusAsaas("RECEIVED_IN_CASH")).isEqualTo(StatusFinanceiro.LIQUIDADA);
        assertThat(StatusFinanceiro.doStatusAsaas("OVERDUE")).isEqualTo(StatusFinanceiro.VENCIDA_GATEWAY);
        assertThat(StatusFinanceiro.doStatusAsaas("REFUNDED")).isEqualTo(StatusFinanceiro.CANCELADA_GATEWAY);
        assertThat(StatusFinanceiro.doStatusAsaas("PENDING")).isEqualTo(StatusFinanceiro.PENDENTE_GATEWAY);
        assertThat(StatusFinanceiro.doStatusAsaas("QUALQUER")).isNull();
        assertThat(StatusFinanceiro.liquidada(StatusFinanceiro.VENCIDA_GATEWAY)).isFalse();
    }

    @Test
    void cobrancaRemovida_cancela() {
        Transacao t = venda();
        AsaasWebhookService.aplicarPagamento(t, Map.of("status", "PENDING"), true);
        assertThat(t.getStatusFinanceiro()).isEqualTo(StatusFinanceiro.CANCELADA_GATEWAY);
    }

    @Test
    void webhookSemStatus_usaOEvento() {
        TransacaoRepository repo = mock(TransacaoRepository.class);
        Transacao t = venda();
        when(repo.findById("t1")).thenReturn(Mono.just(t));
        when(repo.save(any(Transacao.class))).thenAnswer(i -> Mono.just(i.getArgument(0)));

        Map<String, Object> payment = new HashMap<>();
        payment.put("externalReference", "t1");
        payment.put("netValue", 98.01);
        new AsaasWebhookService(repo).processarEvento(Map.of("event", "PAYMENT_CONFIRMED", "payment", payment)).block();

        assertThat(t.getStatusFinanceiro()).isEqualTo(StatusFinanceiro.LIQUIDADA);
        assertThat(t.getTaxaGateway()).isEqualByComparingTo("1.99");
    }

    /* ---------- efetivação e sincronização ---------- */

    TransacaoRepository transacoes = mock(TransacaoRepository.class);
    ItemAcervoRepository itens = mock(ItemAcervoRepository.class);
    AsaasService asaas = mock(AsaasService.class);

    private LicenciamentoService servico() {
        return new LicenciamentoService(itens, mock(AtletaRepository.class), transacoes,
                mock(ConfiguracaoFiscalRepository.class), mock(JuridicoService.class),
                mock(LicenciamentoRepository.class), asaas, null, null);
    }

    private static PropostaLicenciamentoDTO proposta(String nome, String doc) {
        return new PropostaLicenciamentoDTO("i1", "a1", null, "EDITORIAL", null, nome, doc);
    }

    @Test
    void efetivar_semChaveDoAsaas_explicaQuePagamentoEstaDesligado() {
        when(asaas.isConfigurado()).thenReturn(false);
        assertThatThrownBy(() -> servico().efetivarLicenciamento(proposta("Editora X", "12345678000199")).block())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ASAAS_API_KEY");
    }

    @Test
    void efetivar_exigeNomeEDocumentoDoComprador() {
        when(asaas.isConfigurado()).thenReturn(true);
        assertThatThrownBy(() -> servico().efetivarLicenciamento(proposta(" ", "12345678000199")).block())
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("nome");
        assertThatThrownBy(() -> servico().efetivarLicenciamento(proposta("Editora X", "123")).block())
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("CPF");
    }

    @Test
    void sincronizar_buscaNoAsaasEGravaTarifa() {
        Transacao t = venda();
        when(transacoes.findById("t1")).thenReturn(Mono.just(t));
        when(transacoes.save(any(Transacao.class))).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(itens.findAllById(any(Iterable.class))).thenReturn(Flux.empty());
        when(asaas.consultarCobranca("pay_1")).thenReturn(Mono.just(Map.of("status", "CONFIRMED", "netValue", 97.5)));

        TransacaoResponseDTO dto = servico().sincronizarComGateway("t1").block();

        assertThat(dto.status()).isEqualTo(StatusFinanceiro.LIQUIDADA);
        assertThat(dto.taxaGateway()).isEqualByComparingTo("2.50");
        assertThat(dto.valorLiquidoPlataforma()).isEqualByComparingTo("12.50");
    }

    @Test
    void sincronizar_vendaSemCobranca_mostraOErroOriginal() {
        Transacao t = venda();
        t.setGatewayId(null);
        t.setErroGateway("Asaas: walletId inválido");
        when(transacoes.findById("t1")).thenReturn(Mono.just(t));

        assertThatThrownBy(() -> servico().sincronizarComGateway("t1").block())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("walletId inválido");
    }
}
