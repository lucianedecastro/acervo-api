package br.com.acervodaatletabrasileira.acervoapi.service;

import org.junit.jupiter.api.Test;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.methods.response.EthBlock;
import org.web3j.protocol.core.methods.response.EthEstimateGas;
import org.web3j.protocol.core.methods.response.EthGetTransactionCount;
import org.web3j.protocol.core.methods.response.EthGetTransactionReceipt;
import org.web3j.protocol.core.methods.response.EthMaxPriorityFeePerGas;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import org.web3j.protocol.core.methods.response.TransactionReceipt;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BlockchainServiceTest {

    // Chave de teste pública e sem valor (conta #0 do Hardhat).
    static final String CHAVE_TESTE = "0xac0974bec39a17e36ba4a6b4d238ff944bacb478cbed5efcae784d7bf4f2ff80";
    /** Última transação assinada enviada à rede simulada. */
    String ultimaTransacaoAssinada;

    @Test
    void semConfiguracao_sobeMasRecusaRegistroComMensagemClara() {
        BlockchainService service = new BlockchainService("", "", 80002, "Amoy", "https://amoy.polygonscan.com/tx/", 60);

        assertThat(service.isConfigurado()).isFalse();
        assertThatThrownBy(() -> service.registrarProvaInstitucional("ITEM_ACERVO", "1", "aa").block())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("não está configurada");
    }

    @Test
    void chaveInvalida_naoDerrubaOBoot() {
        BlockchainService service = new BlockchainService("https://rpc.invalido", "nao-e-chave", 80002, "Amoy", "x/", 60);
        assertThat(service.isConfigurado()).isFalse();
    }

    @Test
    void enderecoColadoNoLugarDaChave_naoConfigura() {
        String endereco = Credentials.create(CHAVE_TESTE).getAddress(); // 0x + 40
        BlockchainService service = new BlockchainService("https://rpc", endereco, 80002, "Amoy", "x/", 60);

        assertThat(service.isConfigurado()).isFalse();
        assertThat(BlockchainService.pareceChavePrivada(CHAVE_TESTE)).isTrue();
        assertThat(BlockchainService.pareceChavePrivada(CHAVE_TESTE.substring(2))).isTrue();
        assertThat(BlockchainService.pareceChavePrivada(endereco)).isFalse();
    }

    @Test
    void hashDoRegistro_eDeterministicoEConferivel() {
        String a = BlockchainService.calcularHashRegistro("ITEM_ACERVO", "123", "ABCDEF");
        String b = BlockchainService.calcularHashRegistro("ITEM_ACERVO", "123", "abcdef");
        String c = BlockchainService.calcularHashRegistro("ITEM_ACERVO", "124", "abcdef");

        assertThat(a).hasSize(64).matches("[0-9a-f]+").isEqualTo(b);
        assertThat(c).isNotEqualTo(a);
    }

    private Web3j redeSimulada(Optional<TransactionReceipt> recibo) throws Exception {
        Web3j web3j = mock(Web3j.class, RETURNS_DEEP_STUBS);

        EthGetTransactionCount nonce = new EthGetTransactionCount();
        nonce.setResult("0x1");
        when(web3j.ethGetTransactionCount(anyString(), any()).send()).thenReturn(nonce);

        EthEstimateGas gas = new EthEstimateGas();
        gas.setResult("0x5408"); // 21.512
        when(web3j.ethEstimateGas(any()).send()).thenReturn(gas);

        EthMaxPriorityFeePerGas prioridade = new EthMaxPriorityFeePerGas();
        prioridade.setResult("0x1"); // abaixo do piso, deve subir para 30 gwei
        when(web3j.ethMaxPriorityFeePerGas().send()).thenReturn(prioridade);

        EthBlock.Block bloco = new EthBlock.Block();
        bloco.setBaseFeePerGas("0x3b9aca00");
        EthBlock respostaBloco = new EthBlock();
        respostaBloco.setResult(bloco);
        when(web3j.ethGetBlockByNumber(any(), anyBoolean()).send()).thenReturn(respostaBloco);

        when(web3j.ethSendRawTransaction(anyString())).thenAnswer(inv -> {
            ultimaTransacaoAssinada = inv.getArgument(0);
            org.web3j.protocol.core.Request<?, EthSendTransaction> req = mock(org.web3j.protocol.core.Request.class);
            EthSendTransaction envio = new EthSendTransaction();
            envio.setResult(org.web3j.crypto.Hash.sha3(ultimaTransacaoAssinada));
            when(req.send()).thenReturn(envio);
            return req;
        });

        EthGetTransactionReceipt respostaRecibo = mock(EthGetTransactionReceipt.class);
        when(respostaRecibo.getTransactionReceipt()).thenReturn(recibo);
        when(web3j.ethGetTransactionReceipt(anyString()).send()).thenReturn(respostaRecibo);

        return web3j;
    }

    @Test
    void registro_esperaConfirmacaoEDevolveHashELink() throws Exception {
        TransactionReceipt recibo = new TransactionReceipt();
        recibo.setStatus("0x1");

        BlockchainService service = new BlockchainService(
                redeSimulada(Optional.of(recibo)), Credentials.create(CHAVE_TESTE),
                80002, "Polygon Amoy", "https://amoy.polygonscan.com/tx/", 2);

        BlockchainService.RegistroBlockchain r =
                service.registrarProvaInstitucional("ITEM_ACERVO", "123", "abcdef").block();
        {
                    String esperado = BlockchainService.calcularHashRegistro("ITEM_ACERVO", "123", "abcdef");
                    var tx = org.web3j.crypto.TransactionDecoder.decode(ultimaTransacaoAssinada);

                    assertThat(r.txHash()).isEqualTo(org.web3j.crypto.Hash.sha3(ultimaTransacaoAssinada));
                    assertThat(r.confirmado()).isTrue();
                    assertThat(r.hashRegistrado()).isEqualTo(esperado);
                    // os 32 bytes gravados na transação são exatamente o hash conferível
                    assertThat(tx.getData()).isEqualToIgnoringCase(esperado);
                    assertThat(tx.getTo()).isEqualToIgnoringCase(Credentials.create(CHAVE_TESTE).getAddress());
                    assertThat(tx.getGasLimit()).isEqualTo(java.math.BigInteger.valueOf(25814));
                    assertThat(r.explorerUrl()).isEqualTo("https://amoy.polygonscan.com/tx/" + r.txHash());
                    assertThat(r.rede()).isEqualTo("Polygon Amoy");
        }
    }

    @Test
    void registro_semConfirmacaoNoPrazo_voltaPendenteComTxHash() throws Exception {
        BlockchainService service = new BlockchainService(
                redeSimulada(Optional.empty()), Credentials.create(CHAVE_TESTE),
                80002, "Polygon Amoy", "https://amoy.polygonscan.com/tx/", 1);

        BlockchainService.RegistroBlockchain r =
                service.registrarProvaInstitucional("ITEM_ACERVO", "123", "abcdef").block();
        {
                    assertThat(r.txHash()).startsWith("0x");
                    assertThat(r.confirmado()).isFalse();
        }
    }

    @Test
    void registro_semSaldo_traduzErro() throws Exception {
        Web3j web3j = redeSimulada(Optional.empty());
        EthSendTransaction erro = new EthSendTransaction();
        erro.setError(new org.web3j.protocol.core.Response.Error(-32000, "insufficient funds for gas * price + value"));
        org.web3j.protocol.core.Request<?, EthSendTransaction> req = mock(org.web3j.protocol.core.Request.class);
        when(req.send()).thenReturn(erro);
        when(web3j.ethSendRawTransaction(anyString())).thenAnswer(inv -> req);

        BlockchainService service = new BlockchainService(
                web3j, Credentials.create(CHAVE_TESTE), 80002, "Polygon Amoy", "x/", 1);

        assertThatThrownBy(() -> service.registrarProvaInstitucional("ITEM_ACERVO", "123", "abcdef").block())
                .hasMessageContaining("sem saldo");
    }
}
