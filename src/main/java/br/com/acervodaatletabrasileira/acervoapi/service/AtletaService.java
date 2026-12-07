package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.LegendaCreditoDTO;

import br.com.acervodaatletabrasileira.acervoapi.model.LocalAtleta;
import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaAutoAtualizacaoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaFormDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.ItemAcervoResponseDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaPerfilDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaRegistroDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaPublicoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.SubcontaPagamentoDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.FotoPerfilAtleta;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.text.Normalizer;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import br.com.acervodaatletabrasileira.acervoapi.service.DocumentoLegalService;

@Service
public class AtletaService {

    private final AtletaRepository atletaRepository;
    private final ItemAcervoRepository acervoRepository;
    private final PasswordEncoder passwordEncoder;
    private final AsaasService asaasService;
    private final ContaEmailService contaEmailService;

    /** Perfis criados por autocadastro ficam fora das listagens públicas até a curadoria verificar. */
    public static final String STATUS_PENDENTE_APROVACAO = "PENDENTE_APROVACAO";

    private static final Pattern NONLATIN = Pattern.compile("[^\\w-]");
    private static final Pattern WHITESPACE = Pattern.compile("[\\s]");

    public AtletaService(
            AtletaRepository atletaRepository,
            ItemAcervoRepository acervoRepository,
            PasswordEncoder passwordEncoder,
            AsaasService asaasService,
            ContaEmailService contaEmailService
    ) {
        this.atletaRepository = atletaRepository;
        this.acervoRepository = acervoRepository;
        this.passwordEncoder = passwordEncoder;
        this.asaasService = asaasService;
        this.contaEmailService = contaEmailService;
    }

    /**
     * Perfil aparece ao público quando não está aguardando aprovação
     * nem foi rejeitado pela curadoria.
     */
    public static boolean isPublicavel(Atleta atleta) {
        return !STATUS_PENDENTE_APROVACAO.equals(atleta.getStatusAtleta())
                && atleta.getStatusVerificacao() != Atleta.StatusVerificacao.REJEITADO;
    }

    /* ==========================
       BUSCA POR IDENTIDADE (DASHBOARD)
       ========================== */

    public Mono<Atleta> findByEmail(String email) {
        return atletaRepository.findByEmail(email);
    }

    /* ==========================
       BUSCA AGREGADA (PERFIL COMPLETO)
       ========================== */

    public Mono<AtletaPerfilDTO> getPerfilCompletoBySlug(String slug) {
        return findBySlugOuAnterior(slug)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada com o slug: " + slug)))
                .flatMap(this::getPerfilCompleto);
    }

    public Mono<AtletaPerfilDTO> getPerfilCompleto(Atleta atleta) {
        // Só itens visíveis ao público, já como DTO (sem campos internos)
        return acervoRepository.findByAtletasIdsContainingAndStatusIn(
                        atleta.getId(), StatusItemAcervo.statusPublicos())
                .map(ItemAcervoResponseDTO::fromModel)
                .collectList()
                .map(itens -> new AtletaPerfilDTO(
                        AtletaPublicoDTO.fromModel(atleta),
                        itens
                ));
    }

    /* ==========================
       LEITURA (PÚBLICA)
       ========================== */

    public Flux<Atleta> findAll() {
        return atletaRepository.findAll();
    }

    public Mono<Atleta> findById(String id) {
        return atletaRepository.findById(id);
    }

    public Mono<Atleta> findBySlug(String slug) {
        return atletaRepository.findBySlug(slug);
    }

    /** Slug atual ou, se não houver, um endereço antigo da atleta. */
    public Mono<Atleta> findBySlugOuAnterior(String slug) {
        return atletaRepository.findBySlug(slug)
                .switchIfEmpty(Mono.defer(() -> atletaRepository.findFirstBySlugsAnteriores(slug)));
    }

    /* ==========================
       CRIAÇÃO (ADMIN / CADASTRO)
       ========================== */

    public Mono<Atleta> create(AtletaFormDTO dto) {

        if (dto.nome() == null || dto.nome().isBlank()) {
            return Mono.error(new IllegalArgumentException("Nome é obrigatório"));
        }

        // Atletas históricas podem não ter CPF/e-mail: guardamos null (não ""),
        // e só checamos duplicidade quando o dado foi informado.
        String email = vazioParaNull(dto.email());
        if (email != null) email = email.toLowerCase(Locale.ROOT);
        String cpf = vazioParaNull(dto.cpf() == null ? null : dto.cpf().replaceAll("\\D", ""));

        Mono<Void> emailLivre = email != null ? contaEmailService.garantirEmailLivre(email) : Mono.empty();
        Mono<Void> cpfLivre = cpf != null ? garantirCpfLivre(cpf) : Mono.empty();
        final String emailFinal = email;

        return emailLivre
                .then(cpfLivre)
                .then(slugUnico(dto.nome().trim()))
                .flatMap(slug -> salvarNova(dto, slug, emailFinal, cpf));
    }

    private Mono<Atleta> salvarNova(AtletaFormDTO dto, String slug, String email, String cpf) {

        Atleta atleta = new Atleta();

        atleta.setNome(dto.nome().trim());
        atleta.setNomeSocial(dto.nomeSocial());
        atleta.setSlug(slug);
        atleta.setCpf(cpf);
        atleta.setEmail(email);

        if (dto.senha() != null && !dto.senha().isBlank()) {
            atleta.setSenha(passwordEncoder.encode(dto.senha()));
        }

        atleta.setModalidadesIds(dto.modalidades());
        atleta.setBiografia(dto.biografia());
        atleta.setCategoria(dto.categoria() != null ? dto.categoria() : Atleta.CategoriaAtleta.ATIVA);

        atleta.setNomeRepresentante(dto.nomeRepresentante());
        atleta.setCpfRepresentante(dto.cpfRepresentante());
        atleta.setVinculoRepresentante(dto.vinculoRepresentante());

        // Contrato não vem do formulário: só o fluxo de envio + validação
        // (ContratoAtletaService) marca o contrato como assinado.

        atleta.setDadosContato(dto.dadosContato());
        atleta.setTipoChavePix(dto.tipoChavePix());
        atleta.setChavePix(dto.chavePix());
        atleta.setBanco(dto.banco());
        atleta.setAgencia(dto.agencia());
        atleta.setConta(dto.conta());
        atleta.setTipoConta(dto.tipoConta());

        atleta.setComissaoPlataformaDiferenciada(dto.comissaoPlataformaDiferenciada());

        atleta.setFotoDestaqueUrl(dto.fotoDestaqueId());
        atleta.setPioneira(Boolean.TRUE.equals(dto.pioneira()));
        atleta.setNaturalidade(LocalAtleta.paraGravar(dto.naturalidade()));

        atleta.setCriadoEm(Instant.now());
        atleta.setAtualizadoEm(Instant.now());

        return atletaRepository.save(atleta);
    }

    /* ==========================
       AUTOCADASTRO (PÚBLICO)
       ========================== */

    public Mono<Atleta> registrar(AtletaRegistroDTO dto) {
        String email = dto.email().trim().toLowerCase(Locale.ROOT);
        String cpf = dto.cpf().replaceAll("\\D", "");

        if (cpf.length() != 11) {
            return Mono.error(new IllegalArgumentException("CPF inválido"));
        }

        return contaEmailService.garantirEmailLivre(email)
                .then(garantirCpfLivre(cpf))
                .then(slugUnico(dto.nome().trim()))
                .flatMap(slug -> {
                    Atleta atleta = new Atleta();
                    atleta.setNome(dto.nome().trim());
                    atleta.setSlug(slug);
                    atleta.setEmail(email);
                    atleta.setCpf(cpf);
                    atleta.setSenha(passwordEncoder.encode(dto.senha()));
                    atleta.setCategoria(dto.categoria() != null ? dto.categoria() : Atleta.CategoriaAtleta.ATIVA);
                    atleta.setStatusVerificacao(Atleta.StatusVerificacao.PENDENTE);
                    atleta.setStatusAtleta(STATUS_PENDENTE_APROVACAO);
                    atleta.setContratoAssinado(false);
                    atleta.setCriadoEm(Instant.now());
                    atleta.setAtualizadoEm(Instant.now());
                    return atletaRepository.save(atleta);
                });
    }

    // Os índices únicos do MongoDB não são criados automaticamente neste projeto,
    // então a duplicidade de CPF é verificada aqui.
    private Mono<Void> garantirCpfLivre(String cpf) {
        return atletaRepository.findByCpf(cpf)
                .hasElement()
                .<Void>flatMap(existe -> existe
                        ? Mono.error(new org.springframework.web.server.ResponseStatusException(
                                org.springframework.http.HttpStatus.CONFLICT, "CPF já cadastrado"))
                        : Mono.empty());
    }

    private Mono<String> slugUnico(String nome) {
        return slugUnico(nome, null);
    }

    /**
     * Slug livre a partir do nome. Um slug em uso (atual ou antigo) por outra atleta
     * ganha um sufixo; o da própria atleta ({@code idAtual}) não conta como ocupado.
     */
    private Mono<String> slugUnico(String nome, String idAtual) {
        String base = generateSlug(nome);
        return findBySlugOuAnterior(base)
                .filter(outra -> idAtual == null || !idAtual.equals(outra.getId()))
                .hasElement()
                .map(ocupado -> ocupado
                        ? base + "-" + java.util.UUID.randomUUID().toString().substring(0, 4)
                        : base);
    }

    /**
     * Refaz o endereço público (slug) a partir do nome atual. O endereço anterior
     * fica guardado em slugsAnteriores e continua levando ao perfil.
     */
    public Mono<Atleta> atualizarSlug(String id) {
        return atletaRepository.findById(id)
                .switchIfEmpty(Mono.error(new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Atleta não encontrada")))
                .flatMap(atleta -> slugUnico(atleta.getNome(), atleta.getId())
                        .flatMap(novo -> {
                            String atual = atleta.getSlug();
                            if (novo.equals(atual)) return Mono.just(atleta);

                            List<String> anteriores = new java.util.ArrayList<>(
                                    atleta.getSlugsAnteriores() == null ? List.of() : atleta.getSlugsAnteriores());
                            anteriores.remove(novo);
                            if (atual != null && !atual.isBlank() && !anteriores.contains(atual)) {
                                anteriores.add(atual);
                            }
                            atleta.setSlugsAnteriores(anteriores);
                            atleta.setSlug(novo);
                            atleta.setAtualizadoEm(Instant.now());
                            return atletaRepository.save(atleta);
                        }));
    }

    /* ==========================
       ATUALIZAÇÃO (ADMIN)
       ========================== */

    public Mono<Atleta> update(String id, AtletaFormDTO dto) {

        return atletaRepository.findById(id)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada")))
                .flatMap(existente -> {

                    // O slug é o endereço público do perfil: não muda quando o nome é
                    // editado, para não quebrar links já compartilhados. Para refazê-lo
                    // a partir do nome, a curadoria usa PATCH /atletas/{id}/slug.
                    if (dto.nome() != null && !dto.nome().isBlank()) {
                        existente.setNome(dto.nome().trim());
                    }
                    existente.setNomeSocial(dto.nomeSocial());

                    if (dto.senha() != null && !dto.senha().isBlank()) {
                        existente.setSenha(passwordEncoder.encode(dto.senha()));
                    }

                    existente.setModalidadesIds(dto.modalidades());
                    existente.setBiografia(dto.biografia());
                    if (dto.categoria() != null) {
                        existente.setCategoria(dto.categoria());
                    }

                    // O formulário do admin não envia representação, contrato e dados
                    // financeiros: campo nulo mantém o valor atual, para a edição
                    // de perfil não apagar o que a atleta ou a curadoria já preencheram.
                    if (dto.nomeRepresentante() != null) existente.setNomeRepresentante(dto.nomeRepresentante());
                    if (dto.cpfRepresentante() != null) existente.setCpfRepresentante(dto.cpfRepresentante());
                    if (dto.vinculoRepresentante() != null) existente.setVinculoRepresentante(dto.vinculoRepresentante());


                    if (dto.dadosContato() != null) existente.setDadosContato(dto.dadosContato());
                    if (dto.tipoChavePix() != null) existente.setTipoChavePix(dto.tipoChavePix());
                    if (dto.chavePix() != null) existente.setChavePix(dto.chavePix());
                    if (dto.banco() != null) existente.setBanco(dto.banco());
                    if (dto.agencia() != null) existente.setAgencia(dto.agencia());
                    if (dto.conta() != null) existente.setConta(dto.conta());
                    if (dto.tipoConta() != null) existente.setTipoConta(dto.tipoConta());

                    if (dto.comissaoPlataformaDiferenciada() != null) {
                        existente.setComissaoPlataformaDiferenciada(dto.comissaoPlataformaDiferenciada());
                    }

                    if (dto.fotoDestaqueId() != null) existente.setFotoDestaqueUrl(dto.fotoDestaqueId());
                    if (dto.pioneira() != null) {
                        existente.setPioneira(dto.pioneira());
                    }
                    if (dto.statusAtleta() != null && !dto.statusAtleta().isBlank()) {
                        existente.setStatusAtleta(dto.statusAtleta());
                    }
                    if (dto.naturalidade() != null) {
                        existente.setNaturalidade(LocalAtleta.paraGravar(dto.naturalidade()));
                    }

                    existente.setAtualizadoEm(Instant.now());

                    Mono<Atleta> comSlug = existente.getSlug() == null || existente.getSlug().isBlank()
                            ? slugUnico(existente.getNome()).map(slug -> { existente.setSlug(slug); return existente; })
                            : Mono.just(existente);

                    return comSlug.flatMap(atletaRepository::save);
                });
    }

    /** Marca ou desmarca a atleta como pioneira (atalho da curadoria). */
    public Mono<Atleta> definirPioneira(String id, boolean pioneira) {
        return atletaRepository.findById(id)
                .switchIfEmpty(Mono.error(new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Atleta não encontrada")))
                .flatMap(atleta -> {
                    atleta.setPioneira(pioneira);
                    atleta.setAtualizadoEm(Instant.now());
                    return atletaRepository.save(atleta);
                });
    }

    /* ==========================
       AUTOATUALIZAÇÃO (ATLETA LOGADA)
       ========================== */

    /**
     * A atleta logada atualiza apenas os campos de AtletaAutoAtualizacaoDTO.
     * Identidade, categoria, status, contrato e comissão continuam com a curadoria.
     */
    public Mono<Atleta> atualizarMeuPerfil(String identificador, AtletaAutoAtualizacaoDTO dto) {
        return atletaRepository.findById(identificador)
                .switchIfEmpty(atletaRepository.findByEmail(identificador))
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada")))
                .flatMap(atleta -> {
                    atleta.setNomeSocial(vazioParaNull(dto.nomeSocial()));
                    atleta.setBiografia(dto.biografia());
                    if (dto.modalidades() != null) {
                        atleta.setModalidadesIds(dto.modalidades());
                    }
                    atleta.setNomeRepresentante(vazioParaNull(dto.nomeRepresentante()));
                    atleta.setCpfRepresentante(vazioParaNull(dto.cpfRepresentante()));
                    atleta.setVinculoRepresentante(vazioParaNull(dto.vinculoRepresentante()));
                    atleta.setDadosContato(vazioParaNull(dto.dadosContato()));
                    atleta.setTipoChavePix(dto.tipoChavePix());
                    atleta.setChavePix(vazioParaNull(dto.chavePix()));
                    atleta.setBanco(vazioParaNull(dto.banco()));
                    atleta.setAgencia(vazioParaNull(dto.agencia()));
                    atleta.setConta(vazioParaNull(dto.conta()));
                    atleta.setTipoConta(vazioParaNull(dto.tipoConta()));
                    if (dto.naturalidade() != null) {
                        atleta.setNaturalidade(LocalAtleta.paraGravar(dto.naturalidade()));
                    }
                    atleta.setAtualizadoEm(Instant.now());
                    return atletaRepository.save(atleta);
                });
    }

    private static String vazioParaNull(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    /* ==========================
       FOTO DE PERFIL (AVATAR)
       ========================== */

    public Mono<Atleta> atualizarFotoPerfil(String atletaId, FotoPerfilAtleta fotoPerfil) {
        return atletaRepository.findById(atletaId)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada")))
                .flatMap(atleta -> {
                    atleta.setFotoPerfil(fotoPerfil);
                    atleta.setAtualizadoEm(Instant.now());
                    return atletaRepository.save(atleta);
                });
    }

    /* ==========================
       FOTO DE DESTAQUE (HERO)
       ========================== */

    public Mono<Atleta> atualizarFotoDestaque(String atletaId, FotoPerfilAtleta fotoDestaque) {
        return atletaRepository.findById(atletaId)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada")))
                .flatMap(atleta -> {
                    atleta.setFotoDestaque(fotoDestaque);
                    atleta.setAtualizadoEm(Instant.now());
                    return atletaRepository.save(atleta);
                });
    }

    /* ==========================
       LEGENDA E CRÉDITO DAS FOTOS
       ========================== */

    /** Atualiza legenda e crédito da foto de perfil (destaque=false) ou de destaque (destaque=true). */
    public Mono<FotoPerfilAtleta> atualizarLegendaFoto(String atletaId, boolean destaque, LegendaCreditoDTO dto) {
        return atletaRepository.findById(atletaId)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada")))
                .flatMap(atleta -> {
                    FotoPerfilAtleta foto = destaque ? atleta.getFotoDestaque() : atleta.getFotoPerfil();
                    if (foto == null) {
                        return Mono.error(new IllegalArgumentException(destaque
                                ? "A atleta ainda não tem foto de destaque"
                                : "A atleta ainda não tem foto de perfil"));
                    }
                    foto.setLegenda(dto.legendaLimpa());
                    foto.setCredito(dto.creditoLimpo());
                    atleta.setAtualizadoEm(Instant.now());
                    return atletaRepository.save(atleta).thenReturn(foto);
                });
    }

    /* ==========================
       VERIFICAÇÃO DE IDENTIDADE
       ========================== */

    public Mono<Atleta> verificarAtleta(String id, Atleta.StatusVerificacao novoStatus, String observacoes) {

        return atletaRepository.findById(id)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada")))
                .flatMap(atleta -> {

                    atleta.setStatusVerificacao(novoStatus);
                    atleta.setObservacoesAdmin(observacoes);
                    atleta.setDataVerificacao(Instant.now());
                    atleta.setAtualizadoEm(Instant.now());

                    if (novoStatus == Atleta.StatusVerificacao.VERIFICADO) {
                        atleta.setStatusAtleta("ATIVO");
                    }

                    return atletaRepository.save(atleta);
                });
    }

    /* ==========================
       PROVISIONAMENTO DA CONTA DE PAGAMENTO (ASAAS)
       ========================== */

    /**
     * Cria a subconta da atleta no gateway de pagamento e salva
     * o walletId retornado para uso no split das cobranças.
     *
     * Exige identidade já verificada (KYC interno da plataforma)
     * antes de avançar para o KYC do gateway.
     */
    public Mono<Atleta> provisionarContaPagamento(String id, SubcontaPagamentoDTO dto) {

        return atletaRepository.findById(id)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada")))
                .flatMap(atleta -> {

                    if (atleta.getStatusVerificacao() != Atleta.StatusVerificacao.VERIFICADO) {
                        return Mono.error(new IllegalStateException(
                                "Atleta precisa estar com identidade verificada antes de configurar a conta de recebimento"
                        ));
                    }

                    if (atleta.getGatewayAccountId() != null && !atleta.getGatewayAccountId().isBlank()) {
                        return Mono.error(new IllegalStateException(
                                "Atleta já possui conta de recebimento configurada"
                        ));
                    }

                    Map<String, Object> payload = new HashMap<>();
                    payload.put("name", atleta.getNome());
                    payload.put("email", atleta.getEmail());
                    payload.put("cpfCnpj", atleta.getCpf());
                    payload.put("mobilePhone", dto.celular());
                    payload.put("address", dto.endereco());
                    payload.put("addressNumber", dto.numeroEndereco());
                    payload.put("province", dto.bairro());
                    payload.put("postalCode", dto.cep());
                    payload.put("incomeValue", dto.rendaMensal());

                    if (dto.dataNascimento() != null) {
                        payload.put("birthDate", dto.dataNascimento().toString());
                    }

                    return asaasService.criarSubcontaAtleta(payload)
                            .flatMap(resposta -> {

                                Object walletId = resposta.get("walletId");
                                if (walletId == null) {
                                    return Mono.error(new IllegalStateException(
                                            "Asaas não retornou walletId para a subconta criada"
                                    ));
                                }

                                atleta.setGatewayAccountId(walletId.toString());
                                atleta.setAtualizadoEm(Instant.now());

                                return atletaRepository.save(atleta);
                            });
                });
    }

    /** Situação de recebimento de todas as atletas, com quantos itens cada uma oferece para licenciar. */
    public Flux<br.com.acervodaatletabrasileira.acervoapi.dto.ContaRecebimentoDTO> listarContasRecebimento() {
        return acervoRepository.findAll()
                .filter(item -> !Boolean.TRUE.equals(item.getItemHistorico())
                        && (item.getStatus() == StatusItemAcervo.DISPONIVEL_LICENCIAMENTO
                        || Boolean.TRUE.equals(item.getDisponivelParaLicenciamento())))
                .flatMapIterable(item -> item.getAtletasIds() == null ? java.util.List.<String>of() : item.getAtletasIds())
                .collect(java.util.stream.Collectors.groupingBy(id -> id, java.util.stream.Collectors.counting()))
                .flatMapMany(porAtleta -> atletaRepository.findAll()
                        .map(a -> br.com.acervodaatletabrasileira.acervoapi.dto.ContaRecebimentoDTO.fromModel(
                                a, porAtleta.getOrDefault(a.getId(), 0L).intValue())))
                .sort(java.util.Comparator.comparing(c -> c.nome() == null ? "" : c.nome(), String.CASE_INSENSITIVE_ORDER));
    }

    private static final Pattern WALLET_ID =
            Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    /** Vincula (ou, com valor vazio, desvincula) o walletId Asaas usado no split. */
    public Mono<Atleta> definirWalletRecebimento(String id, String walletId) {
        String valor = walletId == null ? "" : walletId.trim();
        if (!valor.isEmpty() && !WALLET_ID.matcher(valor).matches()) {
            return Mono.error(new IllegalArgumentException(
                    "walletId inválido: no Asaas ele tem o formato 00000000-0000-0000-0000-000000000000"));
        }
        return atletaRepository.findById(id)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada")))
                .flatMap(atleta -> {
                    atleta.setGatewayAccountId(valor.isEmpty() ? null : valor);
                    atleta.setAtualizadoEm(Instant.now());
                    return atletaRepository.save(atleta);
                });
    }

    /* ==========================
       VINCULAÇÃO DE DOCUMENTOS LEGAIS
       ========================== */

    public Mono<Atleta> vincularDocumentoLegal(
            String id,
            DocumentoLegalService.MetadataDocumentoLegal metadata,
            DocumentoLegalService.TipoDocumento tipo
    ) {

        return atletaRepository.findById(id)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Atleta não encontrada")))
                .flatMap(atleta -> {

                    if (tipo == DocumentoLegalService.TipoDocumento.CONTRATO) {
                        return Mono.error(new IllegalArgumentException(
                                "Contratos são enviados por POST /atletas/{id}/contrato e validados pela curadoria"));
                    } else {
                        atleta.setDocumentoIdentidadeUrl(metadata.getUrl());
                        atleta.setScoreValidacaoDocumento("AGUARDANDO_ANALISE");
                    }

                    atleta.setAtualizadoEm(Instant.now());

                    return atletaRepository.save(atleta);
                });
    }

    /* ==========================
       UTIL (GERADOR DE SLUG)
       ========================== */

    /**
     * Remove a atleta. Se ainda houver itens do acervo vinculados, recusa com 409:
     * apagar deixaria itens apontando para uma atleta que não existe mais.
     */
    public Mono<Void> deleteById(String id) {
        return atletaRepository.findById(id)
                .switchIfEmpty(Mono.error(new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Atleta não encontrada")))
                .flatMap(atleta -> acervoRepository.countByAtletasIdsContaining(id))
                .flatMap(qtd -> qtd > 0
                        ? Mono.<Void>error(new org.springframework.web.server.ResponseStatusException(
                                org.springframework.http.HttpStatus.CONFLICT,
                                "Esta atleta tem " + qtd + " item(ns) no acervo. Remova ou desvincule os itens antes de excluir."))
                        : atletaRepository.deleteById(id));
    }

    private String generateSlug(String input) {

        if (input == null) return null;

        String nowhitespace = WHITESPACE.matcher(input).replaceAll("-");
        String normalized = Normalizer.normalize(nowhitespace, Normalizer.Form.NFD);
        String slug = NONLATIN.matcher(normalized).replaceAll("");

        return slug.toLowerCase(Locale.ENGLISH)
                .replaceAll("-{2,}", "-")
                .replaceAll("(^-|-$)", "");
    }
}