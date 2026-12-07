package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.ExtratoAtletaDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.PropostaLicenciamentoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.SimulacaoFaturamentoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.TransacaoResponseDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusFinanceiro;
import br.com.acervodaatletabrasileira.acervoapi.model.*;
import br.com.acervodaatletabrasileira.acervoapi.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.stream.Collectors;
import java.util.Objects;
import java.util.Set;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Serviço de Licenciamento.
 *
 * RESPONSABILIDADES:
 * - Validar possibilidade jurídica
 * - Calcular split financeiro (simulação)
 * - Criar registro de Transação (estado inicial)
 * - Criar registro formal de Licenciamento
 * - Acionar a cobrança real no gateway (Asaas), com split automático
 *
 * IMPORTANTE:
 * - NÃO registra automaticamente na Blockchain.
 * - A confirmação de liquidação financeira chega via webhook do Asaas
 *   (ver AsaasWebhookService), não é confirmada de forma síncrona aqui.
 * - Registro institucional ocorre via Governança/Admin.
 */
@Service
@Slf4j
public class LicenciamentoService {

    private final ItemAcervoRepository itemRepository;
    private final AtletaRepository atletaRepository;
    private final TransacaoRepository transacaoRepository;
    private final ConfiguracaoFiscalRepository configRepository;
    private final JuridicoService juridicoService;
    private final LicenciamentoRepository licenciamentoRepository;
    private final AsaasService asaasService;
    private final BlockchainService blockchainService;
    private final GovernancaService governancaService;

    private static final String CONFIG_ID = "GLOBAL_SETTINGS";

    /** Entrega do original quando o pagamento é confirmado (opcional nos testes). */
    private PedidoLicenciamentoService posPagamento;

    @Autowired(required = false)
    public void setPosPagamento(@Lazy PedidoLicenciamentoService posPagamento) {
        this.posPagamento = posPagamento;
    }

    public LicenciamentoService(
            ItemAcervoRepository itemRepository,
            AtletaRepository atletaRepository,
            TransacaoRepository transacaoRepository,
            ConfiguracaoFiscalRepository configRepository,
            JuridicoService juridicoService,
            LicenciamentoRepository licenciamentoRepository,
            AsaasService asaasService,
            BlockchainService blockchainService,
            GovernancaService governancaService
    ) {
        this.itemRepository = itemRepository;
        this.atletaRepository = atletaRepository;
        this.transacaoRepository = transacaoRepository;
        this.configRepository = configRepository;
        this.juridicoService = juridicoService;
        this.licenciamentoRepository = licenciamentoRepository;
        this.asaasService = asaasService;
        this.blockchainService = blockchainService;
        this.governancaService = governancaService;
    }

    /* =====================================================
       REGRAS FISCAIS
       ===================================================== */

    private Mono<ConfiguracaoFiscal> obterRegrasFiscais() {
        return configRepository.findById(CONFIG_ID)
                .defaultIfEmpty(ConfiguracaoFiscal.padrao());
    }

    /* =====================================================
       SIMULAÇÃO
       ===================================================== */

    public Mono<SimulacaoFaturamentoDTO> gerarSimulacaoFaturamento(PropostaLicenciamentoDTO proposta) {

        return juridicoService.podeLicenciarItem(proposta.itemAcervoId())
                .flatMap(podeLicenciar -> {

                    if (!podeLicenciar) {
                        return Mono.error(new IllegalStateException("Licenciamento bloqueado por pendência jurídica"));
                    }

                    return obterRegrasFiscais().flatMap(config ->
                            itemRepository.findById(proposta.itemAcervoId())
                                    .switchIfEmpty(Mono.error(new IllegalArgumentException("Item não encontrado")))
                                    .zipWith(atletaRepository.findById(proposta.atletaId())
                                            .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada"))))
                                    .map(tuple -> {

                                        ItemAcervo item = tuple.getT1();
                                        Atleta atleta = tuple.getT2();

                                        if (!item.podeSerLicenciado()) {
                                            throw new IllegalStateException("Item não disponível para licenciamento");
                                        }
                                        AutorizacaoImagemService.exigirAutorizacoesSeComercial(item, proposta.tipoUso());

                                        BigDecimal valorTotal = item.getPrecoBaseLicenciamento() != null
                                                ? item.getPrecoBaseLicenciamento()
                                                : BigDecimal.ZERO;

                                        BigDecimal percRepasse = (atleta.getPercentualRepasse() != null)
                                                ? atleta.getPercentualRepasse()
                                                .divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP)
                                                : config.getPercentualRepasseAtleta();

                                        BigDecimal repasseAtleta = valorTotal
                                                .multiply(percRepasse)
                                                .setScale(2, RoundingMode.HALF_UP);

                                        BigDecimal comissaoPlataforma = valorTotal.subtract(repasseAtleta);

                                        String chaveDestino = (atleta.getIndicacaoEspolio() != null &&
                                                atleta.getIndicacaoEspolio().getChavePixHerdeiro() != null)
                                                ? atleta.getIndicacaoEspolio().getChavePixHerdeiro()
                                                : atleta.getChavePix();

                                        return new SimulacaoFaturamentoDTO(
                                                item.getTitulo(),
                                                valorTotal,
                                                repasseAtleta,
                                                comissaoPlataforma,
                                                chaveDestino
                                        );
                                    })
                    );
                });
    }

    /* =====================================================
       EFETIVAÇÃO (ATO FORMAL – SEM LIQUIDAÇÃO FINANCEIRA)
       ===================================================== */

    public Mono<TransacaoResponseDTO> efetivarLicenciamento(PropostaLicenciamentoDTO proposta) {

        if (!asaasService.isConfigurado()) {
            return Mono.error(new IllegalStateException(
                    "Pagamentos desativados: a chave do Asaas (ASAAS_API_KEY) não está configurada no servidor"));
        }
        if (proposta.nomeLicenciado() == null || proposta.nomeLicenciado().isBlank()) {
            return Mono.error(new IllegalArgumentException("Informe o nome de quem está licenciando (comprador)"));
        }
        String documento = somenteDigitos(proposta.documentoIdentificadorLicenciado());
        if (documento.length() != 11 && documento.length() != 14) {
            return Mono.error(new IllegalArgumentException("Informe o CPF (11 dígitos) ou CNPJ (14 dígitos) do comprador"));
        }

        return juridicoService.podeLicenciarItem(proposta.itemAcervoId())
                .flatMap(podeLicenciar -> {

                    if (!podeLicenciar) {
                        return Mono.error(new IllegalStateException("Licenciamento bloqueado por pendência jurídica"));
                    }

                    return obterRegrasFiscais().flatMap(config ->
                            itemRepository.findById(proposta.itemAcervoId())
                                    .switchIfEmpty(Mono.error(new IllegalArgumentException("Item não encontrado")))
                                    .zipWith(atletaRepository.findById(proposta.atletaId())
                                            .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada"))))
                                    .flatMap(tuple -> {

                                        ItemAcervo item = tuple.getT1();
                                        Atleta atleta = tuple.getT2();

                                        if (!item.podeSerLicenciado()) {
                                            return Mono.error(new IllegalStateException("Item não disponível para licenciamento"));
                                        }
                                        // Lançada dentro do flatMap: o Reactor converte em erro (409).
                                        AutorizacaoImagemService.exigirAutorizacoesSeComercial(item, proposta.tipoUso());

                                        if (atleta.getGatewayAccountId() == null || atleta.getGatewayAccountId().isBlank()) {
                                            return Mono.error(new IllegalStateException(
                                                    "Atleta ainda não possui conta de recebimento configurada no gateway de pagamentos"
                                            ));
                                        }

                                        BigDecimal valorTotal = item.getPrecoBaseLicenciamento() != null
                                                ? item.getPrecoBaseLicenciamento()
                                                : BigDecimal.ZERO;

                                        Transacao transacao = criarObjetoTransacao(
                                                item,
                                                atleta,
                                                config,
                                                valorTotal,
                                                proposta.tipoUso()
                                        );

                                        Licenciamento licenca = new Licenciamento();
                                        licenca.setItemAcervoId(item.getId());
                                        licenca.setAtletaId(atleta.getId());
                                        licenca.setTipoUso(proposta.tipoUso());
                                        licenca.setValorLicenciamento(valorTotal);
                                        licenca.setStatus(StatusLicenciamento.SOLICITADO);
                                        licenca.setCriadoEm(Instant.now());
                                        licenca.setAtualizadoEm(Instant.now());

                                        // Salva o estado inicial (PENDENTE_GATEWAY) antes de
                                        // chamar o Asaas: a Transacao precisa de um ID próprio
                                        // para servir de externalReference na cobrança.
                                        return transacaoRepository.save(transacao)
                                                .flatMap(tSalva -> {
                                                    licenca.setTransacaoId(tSalva.getId());
                                                    return licenciamentoRepository.save(licenca)
                                                            .then(processarPagamentoGateway(tSalva, atleta,
                                                                    proposta.nomeLicenciado(),
                                                                    proposta.documentoIdentificadorLicenciado(),
                                                                    null))
                                                            .flatMap(transacaoRepository::save);
                                                })
                                                .map(this::mapToResponseDTO);
                                    })
                    );
                });
    }

    /* =====================================================
       INTEGRAÇÃO COM O GATEWAY (ASAAS)
       ===================================================== */

    /**
     * Cria o cliente (comprador) e a cobrança com split no Asaas.
     *
     * Em caso de falha no gateway, a Transacao NÃO é perdida:
     * fica marcada como "ERRO_GATEWAY" para retentativa manual/futura
     * (ainda não há job de retry automático).
     */
    private Mono<Transacao> processarPagamentoGateway(
            Transacao transacaoSalva,
            Atleta atleta,
            String nomeLicenciado,
            String documentoLicenciado,
            String emailLicenciado
    ) {
        Map<String, Object> dadosCliente = new HashMap<>();
        dadosCliente.put("name", nomeLicenciado != null && !nomeLicenciado.isBlank()
                ? nomeLicenciado
                : "Licenciado não identificado");
        dadosCliente.put("cpfCnpj", somenteDigitos(documentoLicenciado));
        if (emailLicenciado != null && !emailLicenciado.isBlank()) {
            dadosCliente.put("email", emailLicenciado);
        }

        return asaasService.criarCliente(dadosCliente)
                .flatMap(cliente -> {

                    String customerId = (String) cliente.get("id");

                    Map<String, Object> payload = new HashMap<>();
                    payload.put("customer", customerId);
                    payload.put("billingType", "UNDEFINED"); // comprador escolhe Pix/boleto/cartão no checkout
                    payload.put("value", transacaoSalva.getValorBrutoTotal());
                    payload.put("dueDate", LocalDate.now().plusDays(3).toString());
                    payload.put("description", "Licenciamento de uso - Acervo Carmen Brandão");
                    payload.put("externalReference", transacaoSalva.getId());
                    payload.put("split", List.of(Map.of(
                            "walletId", atleta.getGatewayAccountId(),
                            "fixedValue", transacaoSalva.getValorLiquidoRepasse()
                    )));

                    return asaasService.criarCobrancaComSplit(payload)
                            .map(cobranca -> {
                                transacaoSalva.setGatewayCustomerId(customerId);
                                transacaoSalva.setGatewayId((String) cobranca.get("id"));
                                transacaoSalva.setLinkPagamento((String) cobranca.get("invoiceUrl"));
                                transacaoSalva.setStatusGateway((String) cobranca.get("status"));
                                transacaoSalva.setErroGateway(null);
                                transacaoSalva.setAtualizadoEm(Instant.now());
                                return transacaoSalva;
                            });
                })
                .onErrorResume(erro -> {
                    log.error("Falha ao criar cobrança no Asaas para a transação {}", transacaoSalva.getId(), erro);
                    transacaoSalva.setStatusFinanceiro(StatusFinanceiro.ERRO_GATEWAY);
                    transacaoSalva.setErroGateway(erro.getMessage());
                    transacaoSalva.setAtualizadoEm(Instant.now());
                    return Mono.just(transacaoSalva);
                });
    }

    /* =====================================================
       COBRANÇA DE UM PEDIDO APROVADO PELA CURADORIA
       ===================================================== */

    /**
     * Cria a Transacao e a cobrança (com split) para um pedido feito pelo site
     * que a curadoria aprovou. Mesmas regras da efetivação: item licenciável,
     * autorizações para uso comercial e conta de recebimento da atleta.
     *
     * Devolve a Transacao já com o link de pagamento, ou com ERRO_GATEWAY
     * (o chamador decide o que fazer com o pedido).
     */
    public Mono<Transacao> gerarCobrancaDoPedido(Licenciamento pedido, BigDecimal valor) {
        if (!asaasService.isConfigurado()) {
            return Mono.error(new IllegalStateException(
                    "Pagamentos desativados: a chave do Asaas (ASAAS_API_KEY) não está configurada no servidor"));
        }
        return obterRegrasFiscais().flatMap(config ->
                itemRepository.findById(pedido.getItemAcervoId())
                        .switchIfEmpty(Mono.error(new IllegalArgumentException("Item não encontrado")))
                        .zipWith(atletaRepository.findById(pedido.getAtletaId())
                                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada"))))
                        .flatMap(tuple -> {
                            ItemAcervo item = tuple.getT1();
                            Atleta atleta = tuple.getT2();

                            if (!item.podeSerLicenciado()) {
                                return Mono.error(new IllegalStateException("Item não está mais disponível para licenciamento"));
                            }
                            AutorizacaoImagemService.exigirAutorizacoesSeComercial(item, pedido.getTipoUso());

                            if (atleta.getGatewayAccountId() == null || atleta.getGatewayAccountId().isBlank()) {
                                return Mono.error(new IllegalStateException(
                                        "A atleta ainda não tem conta de recebimento no Asaas (Admin > Recebimentos)"));
                            }

                            Transacao transacao = criarObjetoTransacao(item, atleta, config, valor, pedido.getTipoUso());
                            return transacaoRepository.save(transacao)
                                    .flatMap(tSalva -> processarPagamentoGateway(tSalva, atleta,
                                            pedido.getNomeLicenciado(),
                                            pedido.getDocumentoIdentificadorLicenciado(),
                                            pedido.getEmailLicenciado()))
                                    .flatMap(transacaoRepository::save);
                        })
        );
    }

    /* =====================================================
       CARIMBO INSTITUCIONAL (BLOCKCHAIN) – PÓS-LIQUIDAÇÃO
       ===================================================== */

    /**
     * Registra a prova institucional na Blockchain para um Licenciamento
     * já liquidado financeiramente.
     *
     * Ato administrativo separado, deliberadamente manual:
     * - Exige que a Transacao vinculada esteja "LIQUIDADA".
     * - É o momento em que o Licenciamento passa de SOLICITADO para APROVADO.
     * - O mesmo TxId é gravado em Licenciamento e Transacao, pois ambos
     *   representam o mesmo evento jurídico-financeiro.
     */
    public Mono<Licenciamento> registrarSeloInstitucional(String licenciamentoId, String responsavel) {

        return licenciamentoRepository.findById(licenciamentoId)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Licenciamento não encontrado")))
                .flatMap(licenciamento -> {

                    if (licenciamento.getBlockchainTxId() != null && !licenciamento.getBlockchainTxId().isBlank()) {
                        return Mono.error(new IllegalStateException(
                                "Licenciamento já possui selo institucional registrado"
                        ));
                    }

                    if (licenciamento.getTransacaoId() == null || licenciamento.getTransacaoId().isBlank()) {
                        return Mono.error(new IllegalStateException(
                                "Licenciamento sem transação financeira vinculada"
                        ));
                    }

                    return transacaoRepository.findById(licenciamento.getTransacaoId())
                            .switchIfEmpty(Mono.error(new IllegalArgumentException("Transação vinculada não encontrada")))
                            .flatMap(transacao -> {

                                if (!StatusFinanceiro.liquidada(transacao)) {
                                    return Mono.error(new IllegalStateException(
                                            "Carimbo institucional só pode ser emitido após a liquidação financeira (status atual: "
                                                    + transacao.getStatusFinanceiro() + ")"
                                    ));
                                }

                                String hashRegistro = gerarHashRegistro(licenciamento, transacao);

                                return blockchainService.registrarProvaInstitucional(
                                                "LICENCIAMENTO", licenciamento.getId(), hashRegistro
                                        )
                                        .flatMap(registro -> {

                                            String txHash = registro.txHash();
                                            Instant agora = Instant.now();

                                            licenciamento.setBlockchainTxId(txHash);
                                            licenciamento.setDataRegistroBlockchain(agora);
                                            licenciamento.setStatus(StatusLicenciamento.APROVADO);
                                            licenciamento.setAprovadoPor(responsavel);
                                            licenciamento.setAtualizadoEm(agora);

                                            transacao.setBlockchainTxId(txHash);
                                            transacao.setDataRegistroBlockchain(agora);
                                            transacao.setStatusRegistroInstitucional(registro.confirmado()
                                                    ? StatusRegistroInstitucional.REGISTRADO_COM_SUCESSO
                                                    : StatusRegistroInstitucional.PENDENTE_REGISTRO);
                                            transacao.setAtualizadoEm(agora);

                                            return transacaoRepository.save(transacao)
                                                    .then(licenciamentoRepository.save(licenciamento));
                                        })
                                        .flatMap(licSalvo ->
                                                governancaService.registrarDecisao(
                                                        TipoDecisao.LICENCIAMENTO,
                                                        "LICENCIAMENTO",
                                                        licSalvo.getId(),
                                                        "SELO_INSTITUCIONAL_REGISTRADO",
                                                        "Licenciamento aprovado e registrado na blockchain. TxId: " + licSalvo.getBlockchainTxId(),
                                                        responsavel,
                                                        "ROLE_ADMIN"
                                                ).thenReturn(licSalvo)
                                        )
                                        .onErrorResume(erro -> {
                                            log.error("Falha ao registrar selo institucional do licenciamento {}", licenciamentoId, erro);
                                            transacao.setStatusRegistroInstitucional(StatusRegistroInstitucional.FALHA_NO_REGISTRO);
                                            transacao.setAtualizadoEm(Instant.now());
                                            return transacaoRepository.save(transacao).then(Mono.error(erro));
                                        });
                            });
                });
    }

    /**
     * Hash canônico do registro (não é hash de arquivo, é hash dos fatos
     * jurídico-financeiros imutáveis do licenciamento + transação).
     * O BlockchainService usa esse valor como "hashArquivo" ao montar
     * o hash consolidado final (entidade + id + hash + timestamp).
     */
    private String gerarHashRegistro(Licenciamento licenciamento, Transacao transacao) {

        String estrutura =
                "itemAcervoId=" + licenciamento.getItemAcervoId() +
                        "|atletaId=" + licenciamento.getAtletaId() +
                        "|tipoUso=" + licenciamento.getTipoUso() +
                        "|valorLicenciamento=" + licenciamento.getValorLicenciamento() +
                        "|transacaoId=" + transacao.getId() +
                        "|valorBrutoTotal=" + transacao.getValorBrutoTotal() +
                        "|valorLiquidoRepasse=" + transacao.getValorLiquidoRepasse() +
                        "|gatewayId=" + transacao.getGatewayId();

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(estrutura.getBytes(StandardCharsets.UTF_8));

            StringBuilder sb = new StringBuilder();
            for (byte b : hashBytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("Erro ao gerar hash do registro de licenciamento", e);
        }
    }

    /* =====================================================
       CONCILIAÇÃO COM O GATEWAY
       ===================================================== */

    /**
     * Busca a cobrança no Asaas e atualiza a transação (status, tarifa e
     * valores líquidos). Mesmas regras do webhook; serve quando o webhook
     * não chegou ou para conferir.
     */
    public Mono<TransacaoResponseDTO> sincronizarComGateway(String transacaoId) {
        return transacaoComCobranca(transacaoId)
                .flatMap(t -> asaasService.consultarCobranca(t.getGatewayId())
                        .flatMap(pagamento -> {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> p = (Map<String, Object>) pagamento;
                            AsaasWebhookService.aplicarPagamento(t, p, Boolean.TRUE.equals(p.get("deleted")));
                            return transacaoRepository.save(t);
                        }))
                .flatMap(t -> posPagamento == null || !StatusFinanceiro.liquidada(t)
                        ? Mono.just(t)
                        : posPagamento.aoConfirmarPagamento(t)
                                .onErrorResume(e -> {
                                    log.error("Falha na entrega pós-pagamento da transação {}", t.getId(), e);
                                    return Mono.empty();
                                })
                                .thenReturn(t))
                .flatMap(this::comTitulo);
    }

    /** Só no sandbox: marca a cobrança como paga no Asaas e já concilia. */
    public Mono<TransacaoResponseDTO> simularPagamentoSandbox(String transacaoId) {
        return transacaoComCobranca(transacaoId)
                .flatMap(t -> asaasService.confirmarPagamentoSandbox(t.getGatewayId()))
                .then(sincronizarComGateway(transacaoId));
    }

    private Mono<Transacao> transacaoComCobranca(String transacaoId) {
        return transacaoRepository.findById(transacaoId)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Transação não encontrada")))
                .flatMap(t -> t.getGatewayId() == null || t.getGatewayId().isBlank()
                        ? Mono.error(new IllegalStateException(
                                "Esta venda não tem cobrança no Asaas" +
                                        (t.getErroGateway() != null ? " (" + t.getErroGateway() + ")" : "")))
                        : Mono.just(t));
    }

    private Mono<TransacaoResponseDTO> comTitulo(Transacao t) {
        return comTitulos(Flux.just(t)).next();
    }

    /** O que está pronto para cobrar de verdade (tela do admin). */
    public Mono<Map<String, Object>> prontidaoPagamentos(boolean webhookConfigurado) {
        return atletaRepository.findAll()
                .filter(a -> a.getGatewayAccountId() != null && !a.getGatewayAccountId().isBlank())
                .count()
                .map(comConta -> {
                    Map<String, Object> r = new HashMap<>();
                    r.put("gatewayConfigurado", asaasService.isConfigurado());
                    r.put("ambiente", asaasService.getAmbiente());
                    r.put("webhookConfigurado", webhookConfigurado);
                    r.put("atletasComContaRecebimento", comConta);
                    return r;
                });
    }

    private static String somenteDigitos(String valor) {
        return valor == null ? "" : valor.replaceAll("\\D", "");
    }

    /* =====================================================
       CRIAÇÃO DA TRANSAÇÃO (ESTADO INICIAL)
       ===================================================== */

    private Transacao criarObjetoTransacao(
            ItemAcervo item,
            Atleta atleta,
            ConfiguracaoFiscal config,
            BigDecimal valorTotal,
            String tipoUso
    ) {

        BigDecimal percRepasse = (atleta.getPercentualRepasse() != null)
                ? atleta.getPercentualRepasse()
                .divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP)
                : config.getPercentualRepasseAtleta();

        BigDecimal repasseAtleta = valorTotal
                .multiply(percRepasse)
                .setScale(2, RoundingMode.HALF_UP);

        Transacao t = new Transacao();
        t.setItemId(item.getId());
        t.setAtletaId(atleta.getId());
        t.setValorBrutoTotal(valorTotal);
        t.setValorLiquidoRepasse(repasseAtleta);
        t.setValorComissaoPlataforma(valorTotal.subtract(repasseAtleta));
        // Snapshot coerente com a divisão realmente usada (global ou própria da atleta).
        t.setPercentualComissao(BigDecimal.ONE.subtract(percRepasse));
        t.setTipoLicenca(tipoUso);
        t.setMoeda("BRL");

        // Estado inicial financeiro
        t.setStatusFinanceiro(StatusFinanceiro.PENDENTE_GATEWAY);

        // Prova institucional ainda não registrada
        t.setStatusRegistroInstitucional(StatusRegistroInstitucional.NAO_REGISTRADO);

        t.setDataTransacao(Instant.now());
        t.setAtualizadoEm(Instant.now());

        return t;
    }

    /* =====================================================
       CONSULTAS
       ===================================================== */

    public Flux<Licenciamento> listarTodosLicenciamentos() {
        return licenciamentoRepository.findAll();
    }

    public Flux<Licenciamento> listarLicenciamentosPorItem(String itemAcervoId) {
        return licenciamentoRepository.findByItemAcervoId(itemAcervoId);
    }

    /**
     * Garante que o extrato só seja lido pelo ADMIN ou pela própria atleta.
     * O nome do principal da atleta é o e-mail (ver UserDetailsServiceImpl).
     */
    public Mono<Void> garantirAcessoAoExtrato(String atletaId, Authentication authentication) {
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (admin) {
            return Mono.empty();
        }
        return atletaRepository.findById(atletaId)
                .filter(a -> a.getEmail() != null && a.getEmail().equalsIgnoreCase(authentication.getName()))
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso negado ao extrato")))
                .then();
    }

    public Flux<TransacaoResponseDTO> listarTransacoesPorAtleta(String atletaId) {
        return comTitulos(transacaoRepository.findByAtletaId(atletaId));
    }

    /**
     * Lista todas as transações, sem filtro por atleta.
     * Uso exclusivo da visão administrativa geral (AdminVendas).
     */
    public Flux<TransacaoResponseDTO> listarTodasTransacoes() {
        return comTitulos(transacaoRepository.findAll());
    }

    public Mono<ExtratoAtletaDTO> gerarExtratoConsolidado(String atletaId) {

        return atletaRepository.findById(atletaId)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada")))
                .flatMap(atleta ->
                        transacaoRepository.findByAtletaId(atletaId)
                                .filter(StatusFinanceiro::liquidada)
                                .collectList()
                                .flatMap(lista -> titulosDosItens(lista).map(titulos -> {

                                    BigDecimal saldo = lista.stream()
                                            .map(Transacao::getValorLiquidoRepasse)
                                            .filter(Objects::nonNull)
                                            .reduce(BigDecimal.ZERO, BigDecimal::add)
                                            .setScale(2, RoundingMode.HALF_UP);

                                    List<TransacaoResponseDTO> historico =
                                            lista.stream()
                                                    .map(t -> mapToResponseDTO(t, titulos.get(t.getItemId())))
                                                    .toList();

                                    return new ExtratoAtletaDTO(
                                            atleta.getNome(),
                                            saldo,
                                            historico
                                    );
                                }))
                );
    }

    /**
     * Converte as transações em DTO já com o título de cada item,
     * para as telas não mostrarem o ID cru (uma consulta só ao acervo).
     */
    private Flux<TransacaoResponseDTO> comTitulos(Flux<Transacao> transacoes) {
        return transacoes.collectList()
                .flatMapMany(lista -> titulosDosItens(lista)
                        .flatMapMany(titulos -> Flux.fromIterable(lista)
                                .map(t -> mapToResponseDTO(t, titulos.get(t.getItemId())))));
    }

    private Mono<Map<String, String>> titulosDosItens(List<Transacao> lista) {
        Set<String> ids = lista.stream()
                .map(Transacao::getItemId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Mono.just(Map.of());
        }
        return itemRepository.findAllById(ids)
                .filter(item -> item.getTitulo() != null)
                .collectMap(ItemAcervo::getId, ItemAcervo::getTitulo);
    }

    private TransacaoResponseDTO mapToResponseDTO(Transacao t) {
        return mapToResponseDTO(t, null);
    }

    private TransacaoResponseDTO mapToResponseDTO(Transacao t, String itemTitulo) {
        return new TransacaoResponseDTO(
                t.getId(),
                t.getItemId(),
                itemTitulo,
                t.getAtletaId(),
                t.getValorBrutoTotal(),
                t.getValorLiquidoRepasse(),
                t.getDataTransacao(),
                t.getStatusFinanceiro(),
                t.getTipoLicenca(),
                t.getLinkPagamento(),
                t.getValorComissaoPlataforma(),
                t.getTaxaGateway(),
                t.getValorLiquidoPlataforma(),
                t.getStatusGateway(),
                t.getErroGateway()
        );
    }
}