package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.ContratoAtletaDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.ValidacaoContratoDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta.StatusContrato;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusBlockchain;
import br.com.acervodaatletabrasileira.acervoapi.model.TipoDecisao;
import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.security.MessageDigest;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Objects;

/**
 * O contrato só é exigido para LICENCIAR: atletas históricas e itens de
 * memorial/pesquisa aparecem no acervo sem contrato.
 *
 * Ciclo do contrato de cessão da atleta:
 * NAO_ENVIADO → AGUARDANDO_VALIDACAO → VALIDADO | RECUSADO.
 *
 * O contrato só conta como assinado (contratoAssinado = true) depois que a
 * curadoria confere a assinatura (gov.br, e-CPF ou e-CNPJ) no validador do ITI
 * e marca VALIDADO. Enviar o arquivo não basta.
 */
@Service
@Slf4j
public class ContratoAtletaService {

    /** 10 MB: contrato assinado em PDF fica bem abaixo disso. */
    static final int TAMANHO_MAXIMO = 10 * 1024 * 1024;

    static final String ENVIADO_PELA_ATLETA = "ATLETA";

    private final AtletaRepository atletaRepository;
    private final ItemAcervoRepository itemRepository;
    private final ArmazenamentoContratoService armazenamento;
    private final ConferenciaAssinaturaService conferencia;
    private final BlockchainService blockchainService;
    private final GovernancaService governancaService;

    public ContratoAtletaService(AtletaRepository atletaRepository,
                                 ItemAcervoRepository itemRepository,
                                 ArmazenamentoContratoService armazenamento,
                                 ConferenciaAssinaturaService conferencia,
                                 BlockchainService blockchainService,
                                 GovernancaService governancaService) {
        this.atletaRepository = atletaRepository;
        this.itemRepository = itemRepository;
        this.armazenamento = armazenamento;
        this.conferencia = conferencia;
        this.blockchainService = blockchainService;
        this.governancaService = governancaService;
    }

    /* =====================================================
       CONSULTAS
       ===================================================== */

    public Flux<ContratoAtletaDTO> listar() {
        return itemRepository.findAll()
                .filter(ContratoAtletaService::licenciavel)
                .flatMapIterable(item -> item.getAtletasIds() == null ? java.util.List.<String>of() : item.getAtletasIds())
                .collect(java.util.stream.Collectors.groupingBy(id -> id, java.util.stream.Collectors.counting()))
                .flatMapMany(porAtleta -> atletaRepository.findAll()
                        .map(a -> ContratoAtletaDTO.fromModel(a, porAtleta.getOrDefault(a.getId(), 0L).intValue())))
                .sort(Comparator.comparing((ContratoAtletaDTO c) -> ordem(c.status()))
                        .thenComparing(c -> Objects.toString(c.nome(), ""), String.CASE_INSENSITIVE_ORDER));
    }

    /** Aguardando validação primeiro: é o que pede ação da curadoria. */
    private static int ordem(StatusContrato status) {
        return switch (status) {
            case AGUARDANDO_VALIDACAO -> 0;
            case RECUSADO -> 1;
            case NAO_ENVIADO -> 2;
            case VALIDADO -> 3;
        };
    }

    public Mono<ContratoAtletaDTO> situacao(String atletaId) {
        return buscar(atletaId).flatMap(this::comItens);
    }

    private Mono<ContratoAtletaDTO> comItens(Atleta atleta) {
        return itemRepository.findByAtletasIdsContaining(atleta.getId())
                .filter(ContratoAtletaService::licenciavel)
                .count()
                .map(qtd -> ContratoAtletaDTO.fromModel(atleta, qtd.intValue()));
    }

    /** Item oferecido para licenciamento (histórico/memorial nunca é). */
    static boolean licenciavel(ItemAcervo item) {
        return !Boolean.TRUE.equals(item.getItemHistorico())
                && (item.getStatus() == StatusItemAcervo.DISPONIVEL_LICENCIAMENTO
                || Boolean.TRUE.equals(item.getDisponivelParaLicenciamento()));
    }

    /** A atleta logada pode vir no token pelo ID ou pelo e-mail. */
    public Mono<Atleta> atletaLogada(String identificador) {
        return atletaRepository.findById(identificador)
                .switchIfEmpty(atletaRepository.findByEmail(identificador))
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada")));
    }

    public Mono<String> linkArquivo(String atletaId) {
        return buscar(atletaId).map(atleta -> {
            if (notBlank(atleta.getContratoArquivoId())) {
                return armazenamento.linkTemporario(atleta.getContratoArquivoId());
            }
            // Contratos do fluxo antigo ficaram com link público.
            if (notBlank(atleta.getLinkContratoDigital())) {
                return atleta.getLinkContratoDigital();
            }
            throw new IllegalArgumentException("Nenhum contrato enviado para esta atleta");
        });
    }

    /* =====================================================
       ENVIO DO PDF ASSINADO
       ===================================================== */

    /**
     * Recebe o PDF assinado (pela atleta ou pela curadoria em nome dela).
     * O contrato fica AGUARDANDO_VALIDACAO; qualquer validação anterior é desfeita.
     */
    public Mono<ContratoAtletaDTO> enviar(String atletaId, FilePart arquivo, String enviadoPor) {
        boolean pelaAtleta = ENVIADO_PELA_ATLETA.equals(enviadoPor);
        return buscar(atletaId)
                .flatMap(atleta -> {
                    if (pelaAtleta && atleta.statusContratoEfetivo() == StatusContrato.VALIDADO) {
                        return Mono.error(new IllegalStateException(
                                "Seu contrato já foi validado. Para trocar o arquivo, fale com a curadoria."));
                    }
                    return lerPdf(arquivo).flatMap(pdf -> registrarEnvio(atleta, pdf, enviadoPor));
                })
                .flatMap(this::comItens);
    }

    Mono<Atleta> registrarEnvio(Atleta atleta, byte[] pdf, String enviadoPor) {
        if (!ehPdf(pdf)) {
            return Mono.error(new IllegalArgumentException("Envie o contrato assinado em PDF."));
        }
        Atleta.ConferenciaAssinatura resultado = conferencia.conferir(pdf);
        String hash = sha256(pdf);

        return armazenamento.guardar(pdf, atleta.getId())
                .flatMap(publicId -> {
                    Instant agora = Instant.now();
                    atleta.setContratoArquivoId(publicId);
                    atleta.setLinkContratoDigital(null);
                    atleta.setContratoGestaoHash(hash);
                    atleta.setConferenciaContrato(resultado);
                    atleta.setContratoEnviadoEm(agora);
                    atleta.setContratoEnviadoPor(enviadoPor);
                    atleta.setStatusContrato(StatusContrato.AGUARDANDO_VALIDACAO);
                    limparValidacao(atleta);
                    atleta.setAtualizadoEm(agora);
                    return atletaRepository.save(atleta);
                })
                .flatMap(salva -> registrarDecisao(salva, "CONTRATO_ENVIADO",
                        "PDF recebido (SHA-256 " + hash + "). " + resultado.getObservacao(),
                        enviadoPor, ENVIADO_PELA_ATLETA.equals(enviadoPor) ? "ROLE_ATLETA" : "ROLE_ADMIN"));
    }

    private static void limparValidacao(Atleta atleta) {
        atleta.setContratoAssinado(false);
        atleta.setDataAssinaturaContrato(null);
        atleta.setTipoAssinaturaContrato(null);
        atleta.setContratoSignatario(null);
        atleta.setContratoNomeSignatario(null);
        atleta.setContratoVinculoSignatario(null);
        atleta.setContratoValidadoPor(null);
        atleta.setContratoValidadoEm(null);
        atleta.setMotivoRecusaContrato(null);
        atleta.setContratoStatusBlockchain(null);
        atleta.setContratoBlockchainTxId(null);
        atleta.setContratoBlockchainHashRegistrado(null);
        atleta.setContratoBlockchainRede(null);
        atleta.setContratoBlockchainExplorerUrl(null);
        atleta.setContratoBlockchainRegistradoEm(null);
    }

    private static Mono<byte[]> lerPdf(FilePart arquivo) {
        return DataBufferUtils.join(arquivo.content(), TAMANHO_MAXIMO)
                .map(buffer -> {
                    byte[] bytes = new byte[buffer.readableByteCount()];
                    buffer.read(bytes);
                    DataBufferUtils.release(buffer);
                    return bytes;
                })
                .onErrorMap(DataBufferLimitException.class,
                        e -> new IllegalArgumentException("O PDF passa de 10 MB."))
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Arquivo vazio.")));
    }

    /* =====================================================
       DECISÃO DA CURADORIA
       ===================================================== */

    public Mono<ContratoAtletaDTO> validar(String atletaId, ValidacaoContratoDTO dto, String responsavel) {
        return buscar(atletaId)
                .flatMap(atleta -> aplicarDecisao(atleta, dto, responsavel))
                .flatMap(this::comItens);
    }

    Mono<Atleta> aplicarDecisao(Atleta atleta, ValidacaoContratoDTO dto, String responsavel) {
        StatusContrato atual = atleta.statusContratoEfetivo();
        if (atual == StatusContrato.NAO_ENVIADO) {
            return Mono.error(new IllegalStateException("Nenhum contrato enviado para esta atleta."));
        }

        Instant agora = Instant.now();
        String justificativa;

        if (dto.decisao() == ValidacaoContratoDTO.Decisao.VALIDADO) {
            if (dto.tipoAssinatura() == null) {
                return Mono.error(new IllegalArgumentException(
                        "Informe o tipo de assinatura conferido (gov.br, e-CPF ou e-CNPJ)."));
            }
            Atleta.SignatarioContrato signatario =
                    dto.signatario() == null ? Atleta.SignatarioContrato.TITULAR : dto.signatario();
            String nome = signatario == Atleta.SignatarioContrato.TITULAR && !notBlank(dto.nomeSignatario())
                    ? atleta.getNome()
                    : trim(dto.nomeSignatario());
            if (signatario != Atleta.SignatarioContrato.TITULAR
                    && (!notBlank(nome) || !notBlank(dto.vinculoSignatario()))) {
                return Mono.error(new IllegalArgumentException(
                        "Informe o nome de quem assinou pelo espólio/representação e o vínculo com a atleta."));
            }

            atleta.setStatusContrato(StatusContrato.VALIDADO);
            atleta.setContratoAssinado(true);
            atleta.setTipoAssinaturaContrato(dto.tipoAssinatura());
            atleta.setContratoSignatario(signatario);
            atleta.setContratoNomeSignatario(nome);
            atleta.setContratoVinculoSignatario(trim(dto.vinculoSignatario()));
            atleta.setDataAssinaturaContrato(dataDaAssinatura(atleta).orElse(agora));
            atleta.setMotivoRecusaContrato(null);
            justificativa = "Assinatura " + dto.tipoAssinatura() + " conferida no validador do ITI. Assinado por "
                    + nome + " (" + signatario + ").";
        } else {
            if (!notBlank(dto.motivo())) {
                return Mono.error(new IllegalArgumentException("Informe o motivo da recusa para a atleta."));
            }
            atleta.setStatusContrato(StatusContrato.RECUSADO);
            atleta.setContratoAssinado(false);
            atleta.setDataAssinaturaContrato(null);
            atleta.setTipoAssinaturaContrato(null);
            atleta.setContratoSignatario(null);
            atleta.setContratoNomeSignatario(null);
            atleta.setContratoVinculoSignatario(null);
            atleta.setMotivoRecusaContrato(dto.motivo().trim());
            justificativa = dto.motivo().trim();
        }

        atleta.setContratoValidadoPor(responsavel);
        atleta.setContratoValidadoEm(agora);
        atleta.setAtualizadoEm(agora);

        return atletaRepository.save(atleta)
                .flatMap(salva -> registrarDecisao(salva, "CONTRATO_" + dto.decisao(),
                        justificativa, responsavel, "ROLE_ADMIN"));
    }

    private static java.util.Optional<Instant> dataDaAssinatura(Atleta atleta) {
        Atleta.ConferenciaAssinatura c = atleta.getConferenciaContrato();
        if (c == null || c.getAssinaturas() == null) return java.util.Optional.empty();
        return c.getAssinaturas().stream()
                .map(Atleta.AssinaturaEncontrada::getAssinadaEm)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder());
    }

    /* =====================================================
       SELO NA BLOCKCHAIN
       ===================================================== */

    /**
     * Registra o hash do contrato validado na blockchain (prova de que aquele
     * arquivo existia e foi aceito naquela data). Mesmo fluxo do selo dos itens.
     */
    public Mono<ContratoAtletaDTO> selar(String atletaId, String responsavel) {
        return buscar(atletaId)
                .flatMap(atleta -> {
                    if (atleta.statusContratoEfetivo() != StatusContrato.VALIDADO) {
                        return Mono.error(new IllegalStateException("Só contrato validado pode ser selado."));
                    }
                    if (atleta.getContratoStatusBlockchain() == StatusBlockchain.REGISTRADO) {
                        return Mono.error(new IllegalStateException("Este contrato já está selado na blockchain."));
                    }
                    if (!blockchainService.isConfigurado()) {
                        return Mono.error(new IllegalStateException(
                                "Selo indisponível: a conexão com a blockchain não está configurada no servidor"));
                    }
                    if (!notBlank(atleta.getContratoGestaoHash())) {
                        return Mono.error(new IllegalStateException("Contrato sem hash de integridade."));
                    }
                    if (atleta.getContratoStatusBlockchain() == StatusBlockchain.PENDENTE
                            && notBlank(atleta.getContratoBlockchainTxId())) {
                        return concluirSeloPendente(atleta, responsavel);
                    }
                    return blockchainService
                            .registrarProvaInstitucional("CONTRATO_ATLETA", atleta.getId(), atleta.getContratoGestaoHash())
                            .flatMap(registro -> {
                                atleta.setContratoBlockchainTxId(registro.txHash());
                                atleta.setContratoBlockchainHashRegistrado(registro.hashRegistrado());
                                atleta.setContratoBlockchainRede(registro.rede());
                                atleta.setContratoBlockchainExplorerUrl(registro.explorerUrl());
                                atleta.setContratoBlockchainRegistradoEm(registro.registradoEm());
                                atleta.setContratoStatusBlockchain(registro.confirmado()
                                        ? StatusBlockchain.REGISTRADO : StatusBlockchain.PENDENTE);
                                atleta.setAtualizadoEm(Instant.now());
                                return atletaRepository.save(atleta);
                            })
                            .flatMap(salva -> salva.getContratoStatusBlockchain() == StatusBlockchain.REGISTRADO
                                    ? registrarSelo(salva, responsavel) : Mono.just(salva))
                            .onErrorResume(erro -> {
                                log.error("Falha ao selar contrato da atleta {}: {}", atletaId, erro.getMessage());
                                atleta.setContratoStatusBlockchain(StatusBlockchain.FALHA_REGISTRO);
                                return atletaRepository.save(atleta).then(Mono.error(erro));
                            });
                })
                .flatMap(this::comItens);
    }

    private Mono<Atleta> concluirSeloPendente(Atleta atleta, String responsavel) {
        return blockchainService.consultarSituacao(atleta.getContratoBlockchainTxId())
                .flatMap(situacao -> switch (situacao) {
                    case CONFIRMADA -> {
                        atleta.setContratoStatusBlockchain(StatusBlockchain.REGISTRADO);
                        yield atletaRepository.save(atleta).flatMap(s -> registrarSelo(s, responsavel));
                    }
                    case FALHOU -> {
                        atleta.setContratoStatusBlockchain(StatusBlockchain.FALHA_REGISTRO);
                        yield atletaRepository.save(atleta);
                    }
                    case PENDENTE -> Mono.just(atleta);
                });
    }

    private Mono<Atleta> registrarSelo(Atleta atleta, String responsavel) {
        return registrarDecisao(atleta, "CONTRATO_SELADO_BLOCKCHAIN",
                "Hash do contrato registrado na blockchain. TxId: " + atleta.getContratoBlockchainTxId(),
                responsavel, "ROLE_ADMIN");
    }

    /* =====================================================
       UTIL
       ===================================================== */

    private Mono<Atleta> buscar(String atletaId) {
        return atletaRepository.findById(atletaId)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada")));
    }

    private Mono<Atleta> registrarDecisao(Atleta atleta, String decisao, String justificativa,
                                          String responsavel, String role) {
        if (governancaService == null) return Mono.just(atleta);
        return governancaService.registrarDecisao(TipoDecisao.JURIDICA, "CONTRATO_ATLETA", atleta.getId(),
                        decisao, justificativa, responsavel, role)
                .thenReturn(atleta)
                .onErrorResume(e -> {
                    log.warn("Não foi possível registrar a decisão {} no log de governança: {}", decisao, e.getMessage());
                    return Mono.just(atleta);
                });
    }

    static boolean ehPdf(byte[] bytes) {
        return bytes != null && bytes.length >= 5
                && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F' && bytes[4] == '-';
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String trim(String s) {
        return s == null ? null : s.trim();
    }
}
