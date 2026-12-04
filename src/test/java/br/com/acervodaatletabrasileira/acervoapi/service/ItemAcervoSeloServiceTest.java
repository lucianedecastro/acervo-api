package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.LogDecisao;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusBlockchain;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ItemAcervoSeloServiceTest {

    ItemAcervoRepository repository = mock(ItemAcervoRepository.class);
    BlockchainService blockchain = mock(BlockchainService.class);
    GovernancaService governanca = mock(GovernancaService.class);
    ItemAcervoService service;

    @BeforeEach
    void setUp() {
        when(repository.save(any(ItemAcervo.class))).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(governanca.registrarDecisao(any(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(Mono.just(new LogDecisao()));
        when(blockchain.isConfigurado()).thenReturn(true);
        service = new ItemAcervoService(repository, null, null, null, blockchain, governanca);
    }

    private ItemAcervo item(StatusBlockchain status) {
        ItemAcervo item = new ItemAcervo();
        item.setId("item-1");
        item.setBlockchainContentHash("abcdef");
        item.setStatusBlockchain(status);
        when(repository.findById("item-1")).thenReturn(Mono.just(item));
        return item;
    }

    private static BlockchainService.RegistroBlockchain registro(boolean confirmado) {
        return new BlockchainService.RegistroBlockchain(
                "0xtx", "hashregistrado", confirmado, "Polygon Amoy",
                "https://amoy.polygonscan.com/tx/0xtx", Instant.now());
    }

    @Test
    void registra_eGuardaHashRedeELink() {
        item(StatusBlockchain.NAO_REGISTRADO);
        when(blockchain.registrarProvaInstitucional("ITEM_ACERVO", "item-1", "abcdef"))
                .thenReturn(Mono.just(registro(true)));

        ItemAcervo salvo = service.registrarSeloBlockchain("item-1", "admin").block();

        assertThat(salvo.getStatusBlockchain()).isEqualTo(StatusBlockchain.REGISTRADO);
        assertThat(salvo.getBlockchainTxId()).isEqualTo("0xtx");
        assertThat(salvo.getBlockchainHashRegistrado()).isEqualTo("hashregistrado");
        assertThat(salvo.getBlockchainExplorerUrl()).endsWith("0xtx");
        assertThat(salvo.getBlockchainRede()).isEqualTo("Polygon Amoy");
    }

    @Test
    void semConfirmacaoNoPrazo_ficaPendente() {
        item(StatusBlockchain.NAO_REGISTRADO);
        when(blockchain.registrarProvaInstitucional(anyString(), anyString(), anyString()))
                .thenReturn(Mono.just(registro(false)));

        ItemAcervo salvo = service.registrarSeloBlockchain("item-1", "admin").block();

        assertThat(salvo.getStatusBlockchain()).isEqualTo(StatusBlockchain.PENDENTE);
        assertThat(salvo.getBlockchainTxId()).isEqualTo("0xtx");
    }

    @Test
    void pendente_naoReenviaSoConsulta() {
        ItemAcervo item = item(StatusBlockchain.PENDENTE);
        item.setBlockchainTxId("0xtx");
        when(blockchain.consultarSituacao("0xtx"))
                .thenReturn(Mono.just(BlockchainService.SituacaoTransacao.CONFIRMADA));

        ItemAcervo salvo = service.registrarSeloBlockchain("item-1", "admin").block();

        assertThat(salvo.getStatusBlockchain()).isEqualTo(StatusBlockchain.REGISTRADO);
        verify(blockchain, never()).registrarProvaInstitucional(anyString(), anyString(), anyString());
    }

    @Test
    void jaRegistrado_recusa() {
        item(StatusBlockchain.REGISTRADO);

        assertThatThrownBy(() -> service.registrarSeloBlockchain("item-1", "admin").block())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("já possui selo");
    }

    @Test
    void semBlockchainConfigurada_recusaSemMarcarFalha() {
        ItemAcervo item = item(StatusBlockchain.NAO_REGISTRADO);
        when(blockchain.isConfigurado()).thenReturn(false);

        assertThatThrownBy(() -> service.registrarSeloBlockchain("item-1", "admin").block())
                .hasMessageContaining("não está configurada");
        assertThat(item.getStatusBlockchain()).isEqualTo(StatusBlockchain.NAO_REGISTRADO);
        verify(repository, never()).save(any(ItemAcervo.class));
    }

    @Test
    void redeRecusa_marcaFalhaParaPoderTentarDeNovo() {
        ItemAcervo item = item(StatusBlockchain.NAO_REGISTRADO);
        when(blockchain.registrarProvaInstitucional(anyString(), anyString(), anyString()))
                .thenReturn(Mono.error(new IllegalStateException("sem saldo")));

        assertThatThrownBy(() -> service.registrarSeloBlockchain("item-1", "admin").block())
                .hasMessageContaining("sem saldo");
        assertThat(item.getStatusBlockchain()).isEqualTo(StatusBlockchain.FALHA_REGISTRO);
    }
}
