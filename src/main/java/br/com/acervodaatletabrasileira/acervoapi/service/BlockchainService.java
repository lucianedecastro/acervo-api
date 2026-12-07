package br.com.acervodaatletabrasileira.acervoapi.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthBlock;
import org.web3j.protocol.core.methods.response.EthEstimateGas;
import org.web3j.protocol.core.methods.response.EthMaxPriorityFeePerGas;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.protocol.exceptions.TransactionException;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.response.PollingTransactionReceiptProcessor;
import org.web3j.utils.Numeric;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

/**
 * =====================================================
 * BLOCKCHAIN SERVICE — CAMADA INSTITUCIONAL DE GOVERNANÇA
 * =====================================================
 *
 * FINALIDADE:
 * - Registrar provas institucionais de integridade ("selo").
 * - Não executa regra de negócio, não move dinheiro,
 *   não envia dados pessoais para a rede.
 *
 * COMO FUNCIONA:
 * - Calcula um hash DETERMINÍSTICO (sem horário) a partir de
 *   entidade + id + hash do arquivo, e grava os 32 bytes desse
 *   hash no campo "data" de uma transação de valor zero enviada
 *   pela carteira institucional para ela mesma.
 * - Por ser determinístico, qualquer pessoa consegue recalcular o
 *   hash a partir do arquivo original e conferir que ele bate com
 *   o que está gravado na transação (ver {@link #calcularHashRegistro}).
 *
 * REDE:
 * - Configurável. O padrão é a Polygon Amoy (rede de teste, gratuita).
 *
 * BOOT:
 * - Sobe normalmente sem configuração; as chamadas de registro
 *   retornam erro claro até que as variáveis sejam definidas.
 */
@Service
@Slf4j
public class BlockchainService {

    /** Prefixo versionado da fórmula do hash: mudar a fórmula exige nova versão. */
    /*
     * Mantém o nome antigo do Acervo (Carmen Lydia) de propósito: os selos já
     * registrados na Amoy foram calculados com este prefixo. Trocar quebra a
     * verificação deles.
     */
    public static final String PREFIXO_HASH = "acervo-carmen-lydia:selo:v1";

    /** Piso de gorjeta de prioridade aceito pela Polygon (PoS e Amoy): 25 gwei. */
    private static final BigInteger PISO_PRIORIDADE_PADRAO = BigInteger.valueOf(30_000_000_000L);

    /** Transação simples com 32 bytes de dados: 21.000 + 32×16 = 21.512 de gas. */
    private static final BigInteger GAS_LIMITE_FALLBACK = BigInteger.valueOf(30_000);

    private static final long INTERVALO_CONSULTA_MS = 2_000;

    private final Web3j web3j;
    private final Credentials credentials;
    private final RawTransactionManager transactionManager;

    private final long chainId;
    private final String nomeRede;
    private final String explorerTxUrl;
    private final int tentativasConfirmacao;

    @Autowired
    public BlockchainService(
            @Value("${blockchain.alchemy-url:}") String rpcUrl,
            @Value("${blockchain.private-key:}") String privateKey,
            @Value("${blockchain.chain-id:80002}") long chainId,
            @Value("${blockchain.nome-rede:Polygon Amoy (rede de teste)}") String nomeRede,
            @Value("${blockchain.explorer-tx-url:https://amoy.polygonscan.com/tx/}") String explorerTxUrl,
            @Value("${blockchain.timeout-confirmacao-segundos:60}") int timeoutConfirmacaoSegundos
    ) {
        this.chainId = chainId;
        this.nomeRede = nomeRede;
        this.explorerTxUrl = explorerTxUrl;
        this.tentativasConfirmacao = Math.max(1, (int) (timeoutConfirmacaoSegundos * 1000L / INTERVALO_CONSULTA_MS));

        Web3j web3jTemp = null;
        Credentials credentialsTemp = null;
        RawTransactionManager transactionManagerTemp = null;

        if (rpcUrl == null || rpcUrl.isBlank() || privateKey == null || privateKey.isBlank()) {
            log.warn("BlockchainService inicializado sem 'blockchain.alchemy-url'/'blockchain.private-key'. " +
                    "O selo institucional fica indisponível até a configuração ser definida.");
        } else if (!pareceChavePrivada(privateKey)) {
            // Erro comum: colar o ENDEREÇO da carteira (0x + 40 caracteres) no
            // lugar da chave privada. O web3j aceitaria e usaria outra carteira.
            log.warn("BlockchainService: 'blockchain.private-key' não parece uma chave privada " +
                    "(esperado 64 caracteres hexadecimais, recebido {}). Confira se não foi colado o " +
                    "endereço da carteira. O selo institucional fica indisponível.",
                    privateKey.trim().replaceFirst("^0x", "").length());
        } else {
            try {
                web3jTemp = Web3j.build(new HttpService(rpcUrl));
                credentialsTemp = Credentials.create(privateKey.trim());
                transactionManagerTemp = new RawTransactionManager(web3jTemp, credentialsTemp, chainId);
                log.info("BlockchainService configurado. Rede: {} (chainId {}), carteira: {}",
                        nomeRede, chainId, credentialsTemp.getAddress());
            } catch (Exception e) {
                // Configuração presente mas inválida (chave malformada, URL ruim...)
                // não pode derrubar o boot da aplicação.
                log.warn("BlockchainService: falha ao inicializar com a configuração fornecida ({}). " +
                        "O selo institucional fica indisponível.", e.getMessage());
                web3jTemp = null;
                credentialsTemp = null;
                transactionManagerTemp = null;
            }
        }

        this.web3j = web3jTemp;
        this.credentials = credentialsTemp;
        this.transactionManager = transactionManagerTemp;
    }

    /** Construtor para testes: injeta o cliente da rede diretamente. */
    BlockchainService(Web3j web3j, Credentials credentials, long chainId,
                      String nomeRede, String explorerTxUrl, int tentativasConfirmacao) {
        this.web3j = web3j;
        this.credentials = credentials;
        this.transactionManager = new RawTransactionManager(web3j, credentials, chainId);
        this.chainId = chainId;
        this.nomeRede = nomeRede;
        this.explorerTxUrl = explorerTxUrl;
        this.tentativasConfirmacao = tentativasConfirmacao;
    }

    /** Chave privada: 64 caracteres hexadecimais, com ou sem o prefixo 0x. */
    static boolean pareceChavePrivada(String chave) {
        return chave != null && chave.trim().replaceFirst("^0x", "").matches("[0-9a-fA-F]{64}");
    }

    /* =====================================================
       RESULTADO
       ===================================================== */

    /**
     * Resultado de um registro.
     *
     * @param txHash         hash da transação na rede
     * @param hashRegistrado hash (hex) gravado nos dados da transação
     * @param confirmado     true se a transação já foi confirmada em bloco;
     *                       false se foi aceita pela rede mas ainda não confirmou
     *                       dentro do tempo de espera (deve ficar PENDENTE)
     * @param rede           nome legível da rede
     * @param explorerUrl    link público para conferir a transação
     * @param registradoEm   momento do registro
     */
    public record RegistroBlockchain(
            String txHash,
            String hashRegistrado,
            boolean confirmado,
            String rede,
            String explorerUrl,
            Instant registradoEm
    ) {}

    /** Situação de uma transação já enviada. */
    public enum SituacaoTransacao { CONFIRMADA, PENDENTE, FALHOU }

    /* =====================================================
       CONSULTAS
       ===================================================== */

    public boolean isConfigurado() {
        return transactionManager != null;
    }

    public String getNomeRede() {
        return nomeRede;
    }

    public String explorerUrl(String txHash) {
        return explorerTxUrl + txHash;
    }

    /* =====================================================
       REGISTRO INSTITUCIONAL
       ===================================================== */

    /**
     * Registra a prova institucional na rede e espera a confirmação.
     *
     * Se a rede aceitar a transação mas ela não confirmar dentro do tempo
     * de espera, o resultado volta com confirmado=false (e o txHash), para
     * que o chamador guarde como PENDENTE e NÃO envie uma segunda transação.
     *
     * @param entidade    Ex: DOCUMENTO_DIREITOS, ITEM_ACERVO, LICENCIAMENTO
     * @param entidadeId  ID interno da entidade
     * @param hashArquivo SHA-256 (hex) do arquivo ou do conteúdo
     */
    public Mono<RegistroBlockchain> registrarProvaInstitucional(
            String entidade,
            String entidadeId,
            String hashArquivo
    ) {
        if (!isConfigurado()) {
            return Mono.error(new IllegalStateException(
                    "Selo indisponível: a conexão com a blockchain não está configurada no servidor"
            ));
        }

        return Mono.fromCallable(() -> {

            String hashRegistrado = calcularHashRegistro(entidade, entidadeId, hashArquivo);
            String dados = "0x" + hashRegistrado;
            String endereco = credentials.getAddress();

            BigInteger gasLimite = estimarGas(endereco, dados);
            BigInteger prioridade = obterPrioridade();
            BigInteger taxaBase = obterTaxaBase();
            BigInteger taxaMaxima = taxaBase.multiply(BigInteger.TWO).add(prioridade);

            log.info("Registrando prova institucional. Entidade: {} | ID: {} | rede: {}",
                    entidade, entidadeId, nomeRede);

            EthSendTransaction envio = transactionManager.sendEIP1559Transaction(
                    chainId, prioridade, taxaMaxima, gasLimite,
                    endereco, dados, BigInteger.ZERO
            );

            if (envio.hasError()) {
                throw new IllegalStateException(traduzirErro(envio.getError().getMessage()));
            }

            String txHash = envio.getTransactionHash();
            Instant agora = Instant.now();

            try {
                TransactionReceipt recibo = new PollingTransactionReceiptProcessor(
                        web3j, INTERVALO_CONSULTA_MS, tentativasConfirmacao
                ).waitForTransactionReceipt(txHash);

                if (!recibo.isStatusOK()) {
                    throw new IllegalStateException("A transação do selo foi recusada pela rede (tx " + txHash + ")");
                }

                log.info("Prova institucional confirmada. TxHash: {}", txHash);
                return new RegistroBlockchain(txHash, hashRegistrado, true, nomeRede, explorerUrl(txHash), agora);

            } catch (TransactionException timeout) {
                log.warn("Transação {} enviada mas ainda não confirmada; fica PENDENTE.", txHash);
                return new RegistroBlockchain(txHash, hashRegistrado, false, nomeRede, explorerUrl(txHash), agora);
            }

        }).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * Consulta a situação de uma transação já enviada, sem reenviar nada.
     * Usado para concluir registros que ficaram PENDENTES.
     */
    public Mono<SituacaoTransacao> consultarSituacao(String txHash) {
        if (!isConfigurado()) {
            return Mono.error(new IllegalStateException(
                    "Selo indisponível: a conexão com a blockchain não está configurada no servidor"
            ));
        }
        return Mono.fromCallable(() -> {
            Optional<TransactionReceipt> recibo = web3j.ethGetTransactionReceipt(txHash)
                    .send()
                    .getTransactionReceipt();
            if (recibo.isEmpty()) return SituacaoTransacao.PENDENTE;
            return recibo.get().isStatusOK() ? SituacaoTransacao.CONFIRMADA : SituacaoTransacao.FALHOU;
        }).subscribeOn(Schedulers.boundedElastic());
    }

    /* =====================================================
       HASH VERIFICÁVEL
       ===================================================== */

    /**
     * Fórmula pública e determinística do hash gravado na rede:
     *
     *   SHA-256( "acervo-carmen-lydia:selo:v1|" + entidade + "|" + id + "|" + hashArquivo )
     *
     * Não inclui horário nem dados pessoais. Quem tiver o arquivo original
     * calcula o SHA-256 dele, aplica esta fórmula e compara com os dados
     * da transação no explorador da rede.
     */
    public static String calcularHashRegistro(String entidade, String entidadeId, String hashArquivo) {
        try {
            String conteudo = PREFIXO_HASH + "|" + entidade + "|" + entidadeId + "|" + hashArquivo.toLowerCase();
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(conteudo.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao calcular hash do selo", e);
        }
    }

    /* =====================================================
       TAXAS (EIP-1559)
       ===================================================== */

    private BigInteger estimarGas(String endereco, String dados) {
        try {
            EthEstimateGas estimativa = web3j.ethEstimateGas(
                    Transaction.createFunctionCallTransaction(endereco, null, null, null, endereco, BigInteger.ZERO, dados)
            ).send();
            if (estimativa.hasError() || estimativa.getAmountUsed() == null) {
                return GAS_LIMITE_FALLBACK;
            }
            // margem de 20%
            return estimativa.getAmountUsed().multiply(BigInteger.valueOf(12)).divide(BigInteger.TEN);
        } catch (Exception e) {
            return GAS_LIMITE_FALLBACK;
        }
    }

    private BigInteger obterPrioridade() {
        try {
            EthMaxPriorityFeePerGas resposta = web3j.ethMaxPriorityFeePerGas().send();
            if (!resposta.hasError() && resposta.getMaxPriorityFeePerGas() != null) {
                return resposta.getMaxPriorityFeePerGas().max(PISO_PRIORIDADE_PADRAO);
            }
        } catch (Exception ignored) {
            // cai no piso
        }
        return PISO_PRIORIDADE_PADRAO;
    }

    private BigInteger obterTaxaBase() throws java.io.IOException {
        EthBlock.Block bloco = web3j.ethGetBlockByNumber(DefaultBlockParameterName.LATEST, false)
                .send()
                .getBlock();
        if (bloco == null || bloco.getBaseFeePerGasRaw() == null) {
            return PISO_PRIORIDADE_PADRAO;
        }
        return Numeric.decodeQuantity(bloco.getBaseFeePerGasRaw());
    }

    private static String traduzirErro(String mensagem) {
        String m = mensagem == null ? "" : mensagem.toLowerCase();
        if (m.contains("insufficient funds")) {
            return "A carteira institucional está sem saldo para pagar a taxa da rede. " +
                    "Na rede de teste, recarregue pelo faucet.";
        }
        if (m.contains("underpriced") || m.contains("fee cap")) {
            return "A rede recusou a taxa oferecida. Tente novamente em alguns instantes.";
        }
        return "A rede recusou o registro do selo: " + mensagem;
    }
}
