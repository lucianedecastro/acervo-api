package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.AdminDashboardStatsDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaDashboardStatsDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusFinanceiro;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.Transacao;
import br.com.acervodaatletabrasileira.acervoapi.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Saldo e faturamento só contam vendas pagas (LIQUIDADA).
 */
class DashboardFinanceiroTest {

    AtletaRepository atletas = mock(AtletaRepository.class);
    ItemAcervoRepository itens = mock(ItemAcervoRepository.class);
    ModalidadeRepository modalidades = mock(ModalidadeRepository.class);
    TransacaoRepository transacoes = mock(TransacaoRepository.class);
    ConfiguracaoFiscalRepository config = mock(ConfiguracaoFiscalRepository.class);
    DashboardService service;

    @BeforeEach
    void setUp() {
        service = new DashboardService(atletas, itens, modalidades, transacoes, config);
        when(config.findById(any(String.class))).thenReturn(Mono.empty());
        when(itens.countByAtletasIdsContaining(any())).thenReturn(Mono.just(0L));
        when(itens.countByAtletasIdsContainingAndStatus(any(), any(StatusItemAcervo.class))).thenReturn(Mono.just(0L));
        when(itens.count()).thenReturn(Mono.just(0L));
        when(itens.countByStatus(any())).thenReturn(Mono.just(0L));
        when(itens.findAll()).thenReturn(Flux.empty());
        when(atletas.count()).thenReturn(Mono.just(0L));
        when(modalidades.count()).thenReturn(Mono.just(0L));

        Flux<Transacao> lista = Flux.just(
                transacao(StatusFinanceiro.LIQUIDADA, "100.00", "85.00", "15.00"),
                // Status legado de dados antigos: também é venda paga.
                transacao("CONCLUIDA", "250.00", "212.50", "37.50"),
                transacao(StatusFinanceiro.PENDENTE_GATEWAY, "200.00", "170.00", "30.00"),
                transacao(StatusFinanceiro.CANCELADA_GATEWAY, "300.00", "255.00", "45.00"),
                transacao(StatusFinanceiro.ERRO_GATEWAY, "400.00", "340.00", "60.00")
        );
        when(transacoes.findByAtletaId("a1")).thenReturn(lista);
        when(transacoes.findAll()).thenReturn(lista);
    }

    private static Transacao transacao(String status, String bruto, String repasse, String comissao) {
        Transacao t = new Transacao();
        t.setStatusFinanceiro(status);
        t.setValorBrutoTotal(new BigDecimal(bruto));
        t.setValorLiquidoRepasse(new BigDecimal(repasse));
        t.setValorComissaoPlataforma(new BigDecimal(comissao));
        return t;
    }

    @Test
    void saldoDaAtletaSoContaVendasPagas() {
        Atleta a = new Atleta();
        a.setId("a1");
        when(atletas.findById("a1")).thenReturn(Mono.just(a));
        when(atletas.findByEmail(any(String.class))).thenReturn(Mono.empty());

        AtletaDashboardStatsDTO stats = service.getAtletaStats("a1").block();

        assertThat(stats.saldoTotalAtleta()).isEqualByComparingTo("297.50");
        assertThat(stats.totalLicenciamentosVendidos()).isEqualTo(2L);
    }

    @Test
    void faturamentoEComissaoDoAdminUsamSoVendasPagasEValorGravado() {
        AdminDashboardStatsDTO stats = service.getAdminStats().block();

        assertThat(stats.faturamentoTotalBruto()).isEqualByComparingTo("350.00");
        assertThat(stats.totalComissoesPlataforma()).isEqualByComparingTo("52.50");
    }

    @Test
    void tarifaDoAsaasSaiDaParteDaPlataforma() {
        Transacao paga = transacao(StatusFinanceiro.LIQUIDADA, "100.00", "85.00", "15.00");
        paga.setTaxaGateway(new BigDecimal("1.99"));
        Transacao pendente = transacao(StatusFinanceiro.PENDENTE_GATEWAY, "100.00", "85.00", "15.00");
        pendente.setTaxaGateway(new BigDecimal("1.99"));
        when(transacoes.findAll()).thenReturn(Flux.just(paga, pendente));

        AdminDashboardStatsDTO stats = service.getAdminStats().block();

        assertThat(stats.totalComissoesPlataforma()).isEqualByComparingTo("15.00");
        assertThat(stats.totalTaxasGateway()).isEqualByComparingTo("1.99");
        assertThat(stats.totalLiquidoPlataforma()).isEqualByComparingTo("13.01");
    }
}
