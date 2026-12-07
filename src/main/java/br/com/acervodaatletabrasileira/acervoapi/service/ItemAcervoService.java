package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.LegendaCreditoDTO;

import br.com.acervodaatletabrasileira.acervoapi.dto.FotoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.ItemAcervoCreateDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.ItemAcervoResponseDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.FotoAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusBlockchain;
import br.com.acervodaatletabrasileira.acervoapi.model.TipoDecisao;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.security.MessageDigest;
import java.util.*;

@Service
@Slf4j
public class ItemAcervoService {

    private final ItemAcervoRepository repository;
    private final AtletaRepository atletaRepository;
    private final CloudinaryService cloudinaryService;
    private final Cloudinary cloudinary;
    private final BlockchainService blockchainService;
    private final GovernancaService governancaService;

    private static final List<StatusItemAcervo> STATUS_PUBLICOS = List.of(
            StatusItemAcervo.PUBLICADO,
            StatusItemAcervo.DISPONIVEL_LICENCIAMENTO,
            StatusItemAcervo.MEMORIAL
    );

    public ItemAcervoService(
            ItemAcervoRepository repository,
            AtletaRepository atletaRepository,
            CloudinaryService cloudinaryService,
            Cloudinary cloudinary,
            BlockchainService blockchainService,
            GovernancaService governancaService
    ) {
        this.repository = repository;
        this.atletaRepository = atletaRepository;
        this.cloudinaryService = cloudinaryService;
        this.cloudinary = cloudinary;
        this.blockchainService = blockchainService;
        this.governancaService = governancaService;
    }

    /* =====================================================
       CONSULTAS PÚBLICAS
       ===================================================== */

    public Flux<ItemAcervoResponseDTO> listarPublicados() {
        return repository.findByStatusIn(STATUS_PUBLICOS)
                .map(ItemAcervoResponseDTO::fromModel);
    }

    public Mono<ItemAcervoResponseDTO> buscarPublicadoPorId(String id) {
        return repository.findById(id)
                .filter(item -> STATUS_PUBLICOS.contains(item.getStatus()))
                .map(ItemAcervoResponseDTO::fromModel);
    }

    public Flux<ItemAcervoResponseDTO> listarPublicadosPorAtleta(String atletaId) {
        return repository
                .findByAtletasIdsContainingAndStatusIn(atletaId, STATUS_PUBLICOS)
                .map(ItemAcervoResponseDTO::fromModel);
    }

    public Flux<ItemAcervoResponseDTO> listarPublicadosPorModalidade(String modalidadeId) {
        return repository
                .findByModalidadeIdAndStatusIn(modalidadeId, STATUS_PUBLICOS)
                .map(ItemAcervoResponseDTO::fromModel);
    }

    /* =====================================================
       CONSULTAS ADMIN (SEM FILTRO DE STATUS)
       ===================================================== */

    /**
     * Busca um item por ID para contexto administrativo.
     * Diferente de buscarPublicadoPorId, não filtra por status —
     * necessário para curadoria de itens em RASCUNHO/ARQUIVADO.
     */
    /** Todos os itens, em qualquer status — painel de curadoria. */
    public Flux<ItemAcervoResponseDTO> listarTodosAdmin() {
        return repository.findAll()
                .map(ItemAcervoResponseDTO::fromModel);
    }

    /** Itens de uma atleta em qualquer status — painel de curadoria. */
    public Flux<ItemAcervoResponseDTO> listarPorAtletaAdmin(String atletaId) {
        return repository.findByAtletasIdsContaining(atletaId)
                .map(ItemAcervoResponseDTO::fromModel);
    }

    public Mono<ItemAcervoResponseDTO> buscarPorIdAdmin(String id) {
        return repository.findById(id)
                .map(ItemAcervoResponseDTO::fromModel);
    }

    /* =====================================================
       CRIAÇÃO
       ===================================================== */

    public Mono<ItemAcervo> criar(ItemAcervoCreateDTO dto) {

        if (dto.tipo() == null)
            return Mono.error(new IllegalArgumentException("Tipo do item é obrigatório"));

        if (dto.modalidadeId() == null || dto.modalidadeId().isBlank())
            return Mono.error(new IllegalArgumentException("Modalidade é obrigatória"));

        if (dto.atletasIds() == null || dto.atletasIds().isEmpty())
            return Mono.error(new IllegalArgumentException("Item deve ter ao menos uma atleta vinculada"));

        ItemAcervo item = new ItemAcervo();
        preencherDadosComuns(item, dto);

        item.setStatusBlockchain(StatusBlockchain.NAO_REGISTRADO);
        item.setCriadoEm(Instant.now());
        item.setAtualizadoEm(Instant.now());

        return exigirContratoSeLicenciavel(item).flatMap(repository::save);
    }

    /* =====================================================
       ATUALIZAÇÃO
       ===================================================== */

    /**
     * Atualiza os dados editoriais de um item já existente.
     * Não altera fotos, hash/status de blockchain ou data de criação —
     * esses fluxos têm seus próprios endpoints dedicados.
     */
    public Mono<ItemAcervo> atualizar(String id, ItemAcervoCreateDTO dto) {

        if (dto.tipo() == null)
            return Mono.error(new IllegalArgumentException("Tipo do item é obrigatório"));

        if (dto.modalidadeId() == null || dto.modalidadeId().isBlank())
            return Mono.error(new IllegalArgumentException("Modalidade é obrigatória"));

        if (dto.atletasIds() == null || dto.atletasIds().isEmpty())
            return Mono.error(new IllegalArgumentException("Item deve manter ao menos uma atleta vinculada"));

        return repository.findById(id)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Item não encontrado")))
                .flatMap(item -> {
                    preencherDadosComuns(item, dto);
                    item.setAtualizadoEm(Instant.now());
                    return exigirContratoSeLicenciavel(item).flatMap(repository::save);
                });
    }

    /* =====================================================
       REMOÇÃO
       ===================================================== */

    public Mono<Void> deletar(String id) {
        return repository.findById(id)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Item não encontrado")))
                .flatMap(repository::delete);
    }

    /* =====================================================
       PUBLICAÇÃO
       ===================================================== */

    public Mono<ItemAcervo> publicar(String id) {
        return repository.findById(id)
                .flatMap(item -> {

                    item.setStatus(Boolean.TRUE.equals(item.getItemHistorico())
                            ? StatusItemAcervo.MEMORIAL
                            : StatusItemAcervo.PUBLICADO);

                    item.setAtualizadoEm(Instant.now());
                    return repository.save(item);
                });
    }

    /* =====================================================
       CARIMBO INSTITUCIONAL (BLOCKCHAIN)
       ===================================================== */

    /**
     * Registra na Blockchain o hash de integridade já calculado
     * no upload da foto principal (blockchainContentHash).
     *
     * Ato administrativo separado da publicação.
     *
     * - NAO_REGISTRADO / FALHA_REGISTRO: envia uma nova transação.
     * - PENDENTE: NÃO reenvia; só consulta se a transação já confirmou.
     * - REGISTRADO: recusa (o selo já existe).
     */
    public Mono<ItemAcervo> registrarSeloBlockchain(String id, String responsavel) {

        return repository.findById(id)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Item não encontrado")))
                .flatMap(item -> {

                    if (item.getStatusBlockchain() == StatusBlockchain.REGISTRADO) {
                        return Mono.error(new IllegalStateException(
                                "Item já possui selo institucional registrado"
                        ));
                    }

                    if (!blockchainService.isConfigurado()) {
                        return Mono.error(new IllegalStateException(
                                "Selo indisponível: a conexão com a blockchain não está configurada no servidor"
                        ));
                    }

                    if (item.getStatusBlockchain() == StatusBlockchain.PENDENTE
                            && item.getBlockchainTxId() != null && !item.getBlockchainTxId().isBlank()) {
                        return concluirSeloPendente(item, responsavel);
                    }

                    if (item.getBlockchainContentHash() == null || item.getBlockchainContentHash().isBlank()) {
                        return Mono.error(new IllegalStateException(
                                "Item não possui hash de integridade gerado (nenhuma foto enviada ainda)"
                        ));
                    }

                    return blockchainService.registrarProvaInstitucional(
                                    "ITEM_ACERVO", item.getId(), item.getBlockchainContentHash()
                            )
                            .flatMap(registro -> {
                                item.setBlockchainTxId(registro.txHash());
                                item.setBlockchainHashRegistrado(registro.hashRegistrado());
                                item.setBlockchainRede(registro.rede());
                                item.setBlockchainExplorerUrl(registro.explorerUrl());
                                item.setDataRegistroBlockchain(registro.registradoEm());
                                item.setStatusBlockchain(registro.confirmado()
                                        ? StatusBlockchain.REGISTRADO
                                        : StatusBlockchain.PENDENTE);
                                item.setAtualizadoEm(Instant.now());
                                return repository.save(item);
                            })
                            .flatMap(itemSalvo -> registrarDecisaoSelo(itemSalvo, responsavel))
                            .onErrorResume(erro -> {
                                log.error("Falha ao registrar selo institucional do item {}: {}", id, erro.getMessage());
                                item.setStatusBlockchain(StatusBlockchain.FALHA_REGISTRO);
                                item.setAtualizadoEm(Instant.now());
                                return repository.save(item).then(Mono.error(erro));
                            });
                });
    }

    /**
     * Conclui um selo que ficou PENDENTE consultando a transação já enviada.
     */
    private Mono<ItemAcervo> concluirSeloPendente(ItemAcervo item, String responsavel) {
        return blockchainService.consultarSituacao(item.getBlockchainTxId())
                .flatMap(situacao -> switch (situacao) {
                    case CONFIRMADA -> {
                        item.setStatusBlockchain(StatusBlockchain.REGISTRADO);
                        item.setAtualizadoEm(Instant.now());
                        yield repository.save(item)
                                .flatMap(salvo -> registrarDecisaoSelo(salvo, responsavel));
                    }
                    case FALHOU -> {
                        item.setStatusBlockchain(StatusBlockchain.FALHA_REGISTRO);
                        item.setAtualizadoEm(Instant.now());
                        yield repository.save(item);
                    }
                    case PENDENTE -> Mono.just(item);
                });
    }

    private Mono<ItemAcervo> registrarDecisaoSelo(ItemAcervo item, String responsavel) {
        if (item.getStatusBlockchain() != StatusBlockchain.REGISTRADO) {
            return Mono.just(item);
        }
        return governancaService.registrarDecisao(
                TipoDecisao.ADMINISTRATIVA,
                "ITEM_ACERVO",
                item.getId(),
                "SELO_INSTITUCIONAL_REGISTRADO",
                "Item do acervo registrado na blockchain. TxId: " + item.getBlockchainTxId(),
                responsavel,
                "ROLE_ADMIN"
        ).thenReturn(item);
    }

    /* =====================================================
       HASH DE FOTO JÁ EXISTENTE (ITENS ANTIGOS)
       ===================================================== */

    /**
     * Calcula a impressão digital (SHA-256) da foto principal que já está
     * guardada na Cloudinary, para itens cujas fotos foram enviadas antes
     * do cálculo de hash no upload. Baixa o arquivo original (sem
     * transformação nem marca d'água) e não altera a foto.
     *
     * Recusa se o item já tem selo registrado ou em andamento.
     */
    public Mono<ItemAcervo> gerarHashFotoAtual(String id) {

        return repository.findById(id)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Item não encontrado")))
                .flatMap(item -> {

                    if (item.getStatusBlockchain() == StatusBlockchain.REGISTRADO
                            || item.getStatusBlockchain() == StatusBlockchain.PENDENTE) {
                        return Mono.error(new IllegalStateException(
                                "Item já tem selo registrado ou em andamento; a foto selada não pode mudar"
                        ));
                    }

                    FotoAcervo foto = fotoPrincipal(item);
                    if (foto == null || foto.getPublicId() == null || foto.getPublicId().isBlank()) {
                        return Mono.error(new IllegalStateException("Item não possui foto enviada"));
                    }

                    return Mono.fromCallable(() -> hashDoArquivoOriginal(foto))
                            .subscribeOn(Schedulers.boundedElastic())
                            .flatMap(hash -> {
                                item.setBlockchainContentHash(hash);
                                item.setBlockchainFotoPublicId(foto.getPublicId());
                                item.setStatusBlockchain(StatusBlockchain.NAO_REGISTRADO);
                                item.setAtualizadoEm(Instant.now());
                                return repository.save(item);
                            });
                });
    }

    /**
     * Foto principal: a última marcada como destaque ou, sem destaque, a primeira
     * (mesma regra do upload).
     */
    static FotoAcervo fotoPrincipal(ItemAcervo item) {
        if (item.getFotos() == null || item.getFotos().isEmpty()) return null;
        FotoAcervo escolhida = null;
        for (FotoAcervo f : item.getFotos()) {
            if (f.isDestaque()) escolhida = f;
        }
        return escolhida != null ? escolhida : item.getFotos().get(0);
    }

    /**
     * SHA-256 do arquivo original guardado na Cloudinary.
     */
    protected String hashDoArquivoOriginal(FotoAcervo foto) throws Exception {
        String url = urlOriginal(foto);
        HttpRequest requisicao = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(60))
                .GET()
                .build();
        HttpResponse<InputStream> resposta = HTTP.send(requisicao, HttpResponse.BodyHandlers.ofInputStream());
        if (resposta.statusCode() != 200) {
            resposta.body().close();
            throw new IllegalStateException(
                    "Não foi possível baixar a foto original na Cloudinary (HTTP " + resposta.statusCode() + ")");
        }
        try (InputStream entrada = resposta.body()) {
            return calcularHashSHA256(entrada);
        }
    }

    /**
     * URL do arquivo original, sem transformação (portanto sem marca d'água).
     */
    protected String urlOriginal(FotoAcervo foto) {
        var url = cloudinary.url().secure(true);
        if (foto.getVersion() != null) {
            url = url.version(foto.getVersion());
        }
        return url.generate(foto.getPublicId());
    }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    /* =====================================================
       ACERVO DA ATLETA LOGADA ("Meu acervo")
       =====================================================
       A atleta cadastra os próprios itens como RASCUNHO, sobe as fotos e
       envia para a curadoria (EM_ANALISE_JURIDICA). Só a curadoria publica.
       Ela só enxerga e mexe nos itens em que é a titular (primeira atleta). */

    /** Itens da atleta logada, em qualquer status, mais recentes primeiro. */
    public Flux<ItemAcervoResponseDTO> listarDaAtleta(String atletaId) {
        return repository.findByAtletasIdsContaining(atletaId)
                .filter(item -> ehTitular(item, atletaId))
                .sort(Comparator.comparing(
                        (ItemAcervo i) -> i.getCriadoEm() == null ? Instant.EPOCH : i.getCriadoEm()).reversed())
                .map(ItemAcervoResponseDTO::fromModel);
    }

    public Mono<ItemAcervoResponseDTO> buscarDaAtleta(String itemId, String atletaId) {
        return itemDaAtleta(itemId, atletaId).map(ItemAcervoResponseDTO::fromModel);
    }

    public Mono<ItemAcervo> criarPelaAtleta(ItemAcervoCreateDTO dto, String atletaId) {
        if (dto.tipo() == null)
            return Mono.error(new IllegalArgumentException("Tipo do item é obrigatório"));
        if (dto.modalidadeId() == null || dto.modalidadeId().isBlank())
            return Mono.error(new IllegalArgumentException("Modalidade é obrigatória"));
        if (dto.titulo() == null || dto.titulo().isBlank())
            return Mono.error(new IllegalArgumentException("Título é obrigatório"));

        ItemAcervo item = new ItemAcervo();
        preencherDadosDaAtleta(item, dto, atletaId);
        item.setStatusBlockchain(StatusBlockchain.NAO_REGISTRADO);
        item.setCriadoEm(Instant.now());
        item.setAtualizadoEm(Instant.now());

        return exigirContratoSeLicenciavel(item).flatMap(repository::save);
    }

    public Mono<ItemAcervo> atualizarPelaAtleta(String itemId, ItemAcervoCreateDTO dto, String atletaId) {
        if (dto.tipo() == null)
            return Mono.error(new IllegalArgumentException("Tipo do item é obrigatório"));
        if (dto.modalidadeId() == null || dto.modalidadeId().isBlank())
            return Mono.error(new IllegalArgumentException("Modalidade é obrigatória"));

        return itemEmRascunhoDaAtleta(itemId, atletaId)
                .flatMap(item -> {
                    preencherDadosDaAtleta(item, dto, atletaId);
                    item.setAtualizadoEm(Instant.now());
                    return exigirContratoSeLicenciavel(item).flatMap(repository::save);
                });
    }

    public Mono<FotoDTO> adicionarFotoPelaAtleta(String itemId, FilePart file, FotoDTO metadata, String atletaId) {
        return itemEmRascunhoDaAtleta(itemId, atletaId)
                .flatMap(item -> adicionarFoto(item.getId(), file, metadata));
    }

    /** A atleta ajusta legenda e crédito das fotos enquanto o item é rascunho. */
    public Mono<FotoDTO> atualizarLegendaFotoPelaAtleta(String itemId, LegendaCreditoDTO dto, String atletaId) {
        return itemEmRascunhoDaAtleta(itemId, atletaId)
                .flatMap(item -> aplicarLegendaFoto(item, dto));
    }

    /** RASCUNHO → EM_ANALISE_JURIDICA. Precisa de ao menos uma foto. */
    public Mono<ItemAcervo> enviarParaCuradoria(String itemId, String atletaId) {
        return itemEmRascunhoDaAtleta(itemId, atletaId)
                .flatMap(item -> {
                    if (item.getFotos() == null || item.getFotos().isEmpty()) {
                        return Mono.error(new IllegalStateException(
                                "Adicione ao menos uma imagem antes de enviar o item para a curadoria."));
                    }
                    item.setStatus(StatusItemAcervo.EM_ANALISE_JURIDICA);
                    item.setAtualizadoEm(Instant.now());
                    return repository.save(item);
                });
    }

    public Mono<Void> removerRascunhoDaAtleta(String itemId, String atletaId) {
        return itemEmRascunhoDaAtleta(itemId, atletaId).flatMap(repository::delete);
    }

    private Mono<ItemAcervo> itemDaAtleta(String itemId, String atletaId) {
        return repository.findById(itemId)
                .filter(item -> ehTitular(item, atletaId))
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Item não encontrado")));
    }

    private Mono<ItemAcervo> itemEmRascunhoDaAtleta(String itemId, String atletaId) {
        return itemDaAtleta(itemId, atletaId)
                .flatMap(item -> item.getStatus() == StatusItemAcervo.RASCUNHO
                        ? Mono.just(item)
                        : Mono.error(new IllegalStateException(
                                "Este item já foi enviado para a curadoria e não pode mais ser alterado por aqui. "
                                        + "Fale com a curadoria se precisar de alguma mudança.")));
    }

    private static boolean ehTitular(ItemAcervo item, String atletaId) {
        return item.getAtletasIds() != null
                && !item.getAtletasIds().isEmpty()
                && atletaId.equals(item.getAtletasIds().get(0));
    }

    /** Só os campos que a atleta pode definir; status, curador e selo ficam com a curadoria. */
    private void preencherDadosDaAtleta(ItemAcervo item, ItemAcervoCreateDTO dto, String atletaId) {
        item.setTitulo(dto.titulo());
        item.setDescricao(dto.descricao());
        item.setLocal(dto.local());
        item.setDataOriginal(dto.dataOriginal());
        item.setProcedencia(dto.procedencia());
        item.setCreditoAutoral(dto.fotografoDoador());
        item.setTipo(dto.tipo());
        item.setModalidadeId(dto.modalidadeId());
        item.setAtletasIds(new ArrayList<>(List.of(atletaId)));
        item.setRestricoesUso(dto.restricoesUso());
        item.setItemHistorico(false);
        item.setDominioPublico(false);
        item.setStatus(StatusItemAcervo.RASCUNHO);
        // A atleta só indica o desejo de licenciar; preço e publicação ficam com a curadoria.
        item.setDisponivelParaLicenciamento(Boolean.TRUE.equals(dto.disponivelParaLicenciamento()));
    }

    /* =====================================================
       LEGENDA E CRÉDITO DAS FOTOS (CURADORIA)
       Não mexe no arquivo nem no hash: o selo continua válido.
       ===================================================== */

    public Mono<FotoDTO> atualizarLegendaFoto(String itemId, LegendaCreditoDTO dto) {
        return repository.findById(itemId)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Item não encontrado")))
                .flatMap(item -> aplicarLegendaFoto(item, dto));
    }

    private Mono<FotoDTO> aplicarLegendaFoto(ItemAcervo item, LegendaCreditoDTO dto) {
        if (dto.publicId() == null || dto.publicId().isBlank()) {
            return Mono.error(new IllegalArgumentException("Informe qual imagem do item (publicId)"));
        }
        FotoAcervo foto = item.getFotos() == null ? null : item.getFotos().stream()
                .filter(f -> dto.publicId().equals(f.getPublicId()))
                .findFirst()
                .orElse(null);
        if (foto == null) {
            return Mono.error(new IllegalArgumentException("Imagem não encontrada neste item"));
        }
        foto.setLegenda(dto.legendaLimpa());
        foto.setAutorNomePublico(dto.creditoLimpo());
        item.setAtualizadoEm(Instant.now());
        return repository.save(item).thenReturn(FotoDTO.fromAcervo(foto));
    }

    /* =====================================================
       UPLOAD COM HASH INSTITUCIONAL
       ===================================================== */

    public Mono<FotoDTO> adicionarFoto(String itemId, FilePart filePart, FotoDTO metadata) {

        return repository.findById(itemId)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Item não encontrado")))
                .flatMap(item ->

                        Mono.fromCallable(() -> Files.createTempFile("img_" + itemId, ".tmp"))

                                .flatMap(tempPath ->

                                        filePart.transferTo(tempPath)
                                                .then(Mono.fromCallable(() -> {

                                                    File file = tempPath.toFile();
                                                    String hash = calcularHashSHA256(file);

                                                    Map uploadResult = cloudinary.uploader().upload(file,
                                                            ObjectUtils.asMap(
                                                                    "folder", "acervo/itens",
                                                                    "public_id", UUID.randomUUID().toString()
                                                            )
                                                    );

                                                    return new UploadComHash(uploadResult, hash, tempPath);

                                                }).subscribeOn(Schedulers.boundedElastic()))

                                                .doFinally(signal -> {
                                                    try { Files.deleteIfExists(tempPath); }
                                                    catch (Exception ignored) {}
                                                })
                                )

                                .flatMap((UploadComHash uploadData) -> {

                                    Map result = uploadData.getResult();
                                    String hash = uploadData.getHash();

                                    FotoAcervo foto = new FotoAcervo();
                                    foto.setPublicId((String) result.get("public_id"));

                                    Object versionObj = result.get("version");
                                    foto.setVersion(versionObj instanceof Integer
                                            ? ((Integer) versionObj).longValue()
                                            : (Long) versionObj);

                                    foto.setLegenda(metadata.legenda());
                                    foto.setDestaque(Boolean.TRUE.equals(metadata.ehDestaque()));
                                    foto.setAutorNomePublico(metadata.autorNomePublico());
                                    foto.setLicenciamentoPermitido(Boolean.TRUE.equals(metadata.licenciamentoPermitido()));
                                    foto.setPossuiMarcaDagua(true);

                                    if (item.getFotos() == null)
                                        item.setFotos(new ArrayList<>());

                                    // Depois de selado (ou com selo em andamento), o hash
                                    // fica congelado: o selo prova a foto que foi registrada.
                                    boolean seloEmAndamentoOuFeito =
                                            item.getStatusBlockchain() == StatusBlockchain.REGISTRADO
                                                    || item.getStatusBlockchain() == StatusBlockchain.PENDENTE;

                                    if (!seloEmAndamentoOuFeito
                                            && (Boolean.TRUE.equals(metadata.ehDestaque()) || item.getFotos().isEmpty())) {
                                        item.setBlockchainContentHash(hash);
                                        item.setStatusBlockchain(StatusBlockchain.NAO_REGISTRADO);
                                        item.setBlockchainFotoPublicId(foto.getPublicId());
                                    }

                                    item.getFotos().add(foto);
                                    item.setAtualizadoEm(Instant.now());

                                    return repository.save(item)
                                            .thenReturn(FotoDTO.fromAcervo(foto));
                                })
                );
    }

    /* =====================================================
       HASH UTILITÁRIO
       ===================================================== */

    private String calcularHashSHA256(File file) throws Exception {
        try (FileInputStream fis = new FileInputStream(file)) {
            return calcularHashSHA256(fis);
        }
    }

    static String calcularHashSHA256(InputStream entrada) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[8192];
        int read;
        while ((read = entrada.read(buffer)) != -1) {
            digest.update(buffer, 0, read);
        }
        byte[] bytes = digest.digest();
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes)
            sb.append(String.format("%02x", b));
        return sb.toString();
    }

    /* =====================================================
       REGRA JURÍDICA: SÓ LICENCIA QUEM TEM CONTRATO
       ===================================================== */

    /**
     * O acervo é memorial e espaço de pesquisa: expor itens não depende de
     * contrato. Só OFERECER um item para licenciamento exige que todas as
     * atletas vinculadas tenham contrato de cessão VALIDADO.
     * Itens históricos nunca são licenciáveis; domínio público não depende de contrato.
     */
    Mono<ItemAcervo> exigirContratoSeLicenciavel(ItemAcervo item) {
        boolean licenciavel = item.getStatus() == StatusItemAcervo.DISPONIVEL_LICENCIAMENTO
                || Boolean.TRUE.equals(item.getDisponivelParaLicenciamento());
        if (!licenciavel || Boolean.TRUE.equals(item.getDominioPublico())
                || item.getAtletasIds() == null || item.getAtletasIds().isEmpty()) {
            return Mono.just(item);
        }
        return atletaRepository.findAllById(item.getAtletasIds())
                .filter(atleta -> !atleta.contratoValidado())
                .map(atleta -> atleta.getNome() == null ? atleta.getId() : atleta.getNome())
                .collectList()
                .flatMap(semContrato -> semContrato.isEmpty()
                        ? Mono.just(item)
                        : Mono.error(new IllegalStateException(
                                "Para oferecer este item para licenciamento, o contrato de cessão precisa estar "
                                        + "validado para: " + String.join(", ", semContrato)
                                        + ". Sem contrato, publique o item só para consulta.")));
    }

    /* =====================================================
       MAPEAMENTOS
       ===================================================== */

    private void preencherDadosComuns(ItemAcervo item, ItemAcervoCreateDTO dto) {

        item.setTitulo(dto.titulo());
        item.setDescricao(dto.descricao());
        item.setLocal(dto.local());
        item.setDataOriginal(dto.dataOriginal());
        item.setProcedencia(dto.procedencia());
        item.setCreditoAutoral(dto.fotografoDoador());
        item.setTipo(dto.tipo());
        item.setModalidadeId(dto.modalidadeId());
        item.setAtletasIds(new ArrayList<>(dto.atletasIds()));
        item.setCuradorResponsavel(dto.curadorResponsavel());
        item.setRestricoesUso(dto.restricoesUso());
        item.setItemHistorico(Boolean.TRUE.equals(dto.itemHistorico()));
        item.setFontePesquisa(dto.fontePesquisa());
        item.setLinkFontePesquisa(dto.linkFontePesquisa());
        item.setDominioPublico(Boolean.TRUE.equals(dto.dominioPublico()));

        if (Boolean.TRUE.equals(item.getItemHistorico())) {
            item.setStatus(StatusItemAcervo.MEMORIAL);
            item.setDisponivelParaLicenciamento(false);
            item.setPrecoBaseLicenciamento(BigDecimal.ZERO);
        } else {
            item.setStatus(dto.status() != null ? dto.status() : StatusItemAcervo.RASCUNHO);
            item.setDisponivelParaLicenciamento(dto.disponivelParaLicenciamento());
            item.setPrecoBaseLicenciamento(dto.precoBaseLicenciamento());
        }
    }

    /* =====================================================
       CLASSE INTERNA AUXILIAR
       ===================================================== */

    private static class UploadComHash {
        private final Map result;
        private final String hash;
        private final Path tempPath;

        public UploadComHash(Map result, String hash, Path tempPath) {
            this.result = result;
            this.hash = hash;
            this.tempPath = tempPath;
        }

        public Map getResult() { return result; }
        public String getHash() { return hash; }
        public Path getTempPath() { return tempPath; }
    }
}