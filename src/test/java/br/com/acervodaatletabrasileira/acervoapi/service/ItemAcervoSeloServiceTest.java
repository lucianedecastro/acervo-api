package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.model.FotoAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.LogDecisao;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusBlockchain;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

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
    /* ===== impressão digital de foto já existente ===== */

    private ItemAcervoService serviceComDownloadSimulado() {
        return new ItemAcervoService(repository, null, null, null, blockchain, governanca) {
            @Override
            protected String hashDoArquivoOriginal(FotoAcervo foto) {
                return "hash-de-" + foto.getPublicId();
            }
        };
    }

    private static FotoAcervo foto(String publicId, boolean destaque) {
        FotoAcervo f = new FotoAcervo();
        f.setPublicId(publicId);
        f.setDestaque(destaque);
        return f;
    }

    @Test
    void gerarHash_usaAFotoDeDestaqueEGuardaQualFoi() {
        ItemAcervo item = item(StatusBlockchain.NAO_REGISTRADO);
        item.setBlockchainContentHash(null);
        item.setFotos(new ArrayList<>(List.of(foto("a", false), foto("b", true))));

        ItemAcervo salvo = serviceComDownloadSimulado().gerarHashFotoAtual("item-1").block();

        assertThat(salvo.getBlockchainContentHash()).isEqualTo("hash-de-b");
        assertThat(salvo.getBlockchainFotoPublicId()).isEqualTo("b");
        assertThat(salvo.getStatusBlockchain()).isEqualTo(StatusBlockchain.NAO_REGISTRADO);
    }

    @Test
    void gerarHash_semDestaqueUsaAPrimeira() {
        ItemAcervo item = item(null);
        item.setFotos(new ArrayList<>(List.of(foto("a", false), foto("b", false))));

        ItemAcervo salvo = serviceComDownloadSimulado().gerarHashFotoAtual("item-1").block();

        assertThat(salvo.getBlockchainFotoPublicId()).isEqualTo("a");
    }

    @Test
    void gerarHash_recusaItemJaSelado() {
        ItemAcervo item = item(StatusBlockchain.REGISTRADO);
        item.setFotos(new ArrayList<>(List.of(foto("a", true))));

        assertThatThrownBy(() -> serviceComDownloadSimulado().gerarHashFotoAtual("item-1").block())
                .isInstanceOf(IllegalStateException.class);
        assertThat(item.getBlockchainContentHash()).isEqualTo("abcdef");
    }

    @Test
    void gerarHash_recusaItemSemFoto() {
        item(StatusBlockchain.NAO_REGISTRADO);

        assertThatThrownBy(() -> serviceComDownloadSimulado().gerarHashFotoAtual("item-1").block())
                .hasMessageContaining("não possui foto");
    }

    @Test
    void sha256DoArquivo_bateComOValorConhecido() throws Exception {
        String hash = ItemAcervoService.calcularHashSHA256(
                new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8)));
        assertThat(hash).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
