package br.com.acervodaatletabrasileira.acervoapi.controller;

import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaFormDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.ContaRecebimentoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaAutoAtualizacaoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaPerfilDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaPublicoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaMapaDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaRegistroDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.SubcontaPagamentoDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.service.AtletaService;
import br.com.acervodaatletabrasileira.acervoapi.service.DocumentoLegalService;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.multipart.FilePart;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.security.Principal;
import java.util.Map;

@RestController
@RequestMapping("/atletas")
@Tag(name = "Atletas", description = "Endpoints públicos e administrativos do acervo de atletas")
public class AtletaController {

    private final AtletaService atletaService;
    private final DocumentoLegalService documentoLegalService;

    public AtletaController(AtletaService atletaService,
                            DocumentoLegalService documentoLegalService) {
        this.atletaService = atletaService;
        this.documentoLegalService = documentoLegalService;
    }

    /* =====================================================
       DASHBOARD DA ATLETA (LOGADA)
       ===================================================== */

    @Operation(
            summary = "Retorna o perfil da atleta logada (Dashboard)",
            description = "Extrai a identidade da atleta a partir do Token JWT (suporta ID ou E-mail no subject).",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @GetMapping("/me")
    public Mono<ResponseEntity<Atleta>> obterMeuPerfil(Principal principal) {

        if (principal == null || principal.getName() == null || principal.getName().isBlank()) {
            return Mono.just(ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
        }

        String identificador = principal.getName().trim();

        return atletaService.findById(identificador)
                .switchIfEmpty(atletaService.findByEmail(identificador))
                .map(ResponseEntity::ok)
                .defaultIfEmpty(ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    @Operation(
            summary = "A atleta logada atualiza o próprio perfil",
            description = "Só biografia, nome social, modalidades, contato, representação e dados de recebimento. " +
                    "Identidade, categoria, status e contrato continuam com a curadoria.",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PreAuthorize("hasRole('ATLETA')")
    @PutMapping("/me")
    public Mono<Atleta> atualizarMeuPerfil(Principal principal,
                                           @Valid @RequestBody AtletaAutoAtualizacaoDTO dto) {
        return atletaService.atualizarMeuPerfil(principal.getName().trim(), dto);
    }

    /* =====================================================
       LEITURA PÚBLICA (COM DTO DE PROTEÇÃO)
       ===================================================== */

    /** Admin enxerga também perfis pendentes de aprovação; o público não. */
    private Mono<Boolean> chamadaDeAdmin() {
        return ReactiveSecurityContextHolder.getContext()
                .map(ctx -> ctx.getAuthentication() != null && ctx.getAuthentication().getAuthorities().stream()
                        .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority())))
                .defaultIfEmpty(false);
    }

    @Operation(summary = "Lista atletas do acervo (visão pública protegida)")
    @GetMapping
    public Flux<AtletaPublicoDTO> listar(
            @Parameter(description = "Filtrar por: HISTORICA, ATIVA ou ESPOLIO")
            @RequestParam(required = false) Atleta.CategoriaAtleta categoria,
            @Parameter(description = "true: só atletas marcadas como protagonistas")
            @RequestParam(required = false) Boolean pioneira
    ) {
        return chamadaDeAdmin().flatMapMany(admin -> {
            Flux<Atleta> atletas = atletaService.findAll()
                    .filter(atleta -> admin || AtletaService.isPublicavel(atleta));

            if (categoria != null) {
                atletas = atletas.filter(atleta -> atleta.getCategoria() == categoria);
            }

            if (pioneira != null) {
                atletas = atletas.filter(atleta -> pioneira.equals(Boolean.TRUE.equals(atleta.getPioneira())));
            }

            return atletas.map(AtletaPublicoDTO::fromModel);
        });
    }

    @Operation(summary = "Atletas com cidade natal informada, para a página Mapa")
    @GetMapping("/mapa")
    public Flux<AtletaMapaDTO> mapa(
            @Parameter(description = "Sigla do estado de nascimento, ex.: SC")
            @RequestParam(required = false) String uf
    ) {
        String sigla = uf == null || uf.isBlank() ? null : uf.trim().toUpperCase(java.util.Locale.ROOT);
        return atletaService.findAll()
                .filter(AtletaService::isPublicavel)
                .filter(AtletaMapaDTO::temLugar)
                .map(AtletaMapaDTO::fromModel)
                .filter(dto -> sigla == null || sigla.equals(dto.naturalidade().getUf()));
    }

    @Operation(summary = "Busca os dados públicos de uma atleta pelo ID")
    @GetMapping("/{id}")
    public Mono<ResponseEntity<AtletaPublicoDTO>> buscarPorId(@PathVariable String id) {
        return chamadaDeAdmin().flatMap(admin -> atletaService.findById(id)
                        .filter(atleta -> admin || AtletaService.isPublicavel(atleta)))
                .map(atleta -> ResponseEntity.ok(AtletaPublicoDTO.fromModel(atleta)))
                .defaultIfEmpty(ResponseEntity.notFound().build());
    }

    @Operation(summary = "Busca o perfil completo da atleta pelo Slug (Dados + Acervo)")
    @GetMapping("/perfil/{slug}")
    public Mono<ResponseEntity<AtletaPerfilDTO>> buscarPorSlug(@PathVariable String slug) {
        // Um endereço antigo também abre o perfil; a resposta traz o slug atual,
        // e o site redireciona para ele.
        return chamadaDeAdmin().flatMap(admin -> atletaService.findBySlugOuAnterior(slug)
                        .filter(atleta -> admin || AtletaService.isPublicavel(atleta)))
                .flatMap(atletaService::getPerfilCompleto)
                .map(ResponseEntity::ok)
                .defaultIfEmpty(ResponseEntity.notFound().build());
    }

    /* =====================================================
       ADMIN – ESCRITA E VERIFICAÇÃO (BLINDAGEM INSTITUCIONAL)
       ===================================================== */

    @Operation(summary = "Autocadastro de atleta (Criar conta) — fica pendente de verificação")
    @PostMapping("/registro")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<Map<String, String>> registrar(@Valid @RequestBody AtletaRegistroDTO dto) {
        return atletaService.registrar(dto)
                .map(atleta -> Map.of(
                        "id", atleta.getId(),
                        "mensagem", "Cadastro recebido. Seu perfil será analisado pela curadoria."
                ));
    }

    @Operation(
            summary = "Cadastra uma nova atleta",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<Atleta> criar(@Valid @RequestBody AtletaFormDTO dto) {
        return atletaService.create(dto);
    }

    @Operation(
            summary = "Atualiza uma atleta existente",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public Mono<ResponseEntity<Atleta>> atualizar(
            @PathVariable String id,
            @Valid @RequestBody AtletaFormDTO dto
    ) {
        return atletaService.update(id, dto)
                .map(ResponseEntity::ok)
                .defaultIfEmpty(ResponseEntity.notFound().build());
    }

    @Operation(
            summary = "Aprova ou rejeita a verificação de identidade/legalidade",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/{id}/verificacao")
    public Mono<ResponseEntity<Atleta>> verificarAtleta(
            @PathVariable String id,
            @RequestParam Atleta.StatusVerificacao status,
            @RequestParam(required = false) String observacoes
    ) {
        return atletaService.verificarAtleta(id, status, observacoes)
                .map(ResponseEntity::ok)
                .defaultIfEmpty(ResponseEntity.notFound().build());
    }

    @Operation(
            summary = "Marca ou desmarca a atleta como protagonista",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/{id}/pioneira")
    public Mono<AtletaPublicoDTO> definirPioneira(@PathVariable String id, @RequestParam boolean valor) {
        return atletaService.definirPioneira(id, valor).map(AtletaPublicoDTO::fromModel);
    }

    @Operation(
            summary = "Atualiza o endereço público (slug) a partir do nome atual",
            description = "O endereço anterior continua abrindo o perfil e redireciona para o novo.",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/{id}/slug")
    public Mono<AtletaPublicoDTO> atualizarSlug(@PathVariable String id) {
        return atletaService.atualizarSlug(id).map(AtletaPublicoDTO::fromModel);
    }

    @Operation(
            summary = "Vincula uma conta Asaas que a atleta já tem (walletId)",
            description = "Alternativa à subconta, que exige conta-mãe com CNPJ no Asaas. " +
                    "O walletId fica em Minha Conta > Integrações na conta Asaas da atleta. Vazio desvincula.",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}/gateway/wallet")
    public Mono<ContaRecebimentoDTO> definirWallet(@PathVariable String id, @RequestBody Map<String, String> corpo) {
        return atletaService.definirWalletRecebimento(id, corpo == null ? null : corpo.get("walletId"))
                .map(a -> ContaRecebimentoDTO.fromModel(a, 0));
    }

    @Operation(summary = "Situação de recebimento das atletas (identidade, contrato, conta Asaas)",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/admin/recebimentos")
    public Flux<ContaRecebimentoDTO> listarContasRecebimento() {
        return atletaService.listarContasRecebimento();
    }

    @Hidden
    @Operation(
            summary = "Provisiona a conta de recebimento (Asaas) da atleta",
            description = "Cria a subconta no gateway de pagamento e salva o walletId para uso no split. " +
                    "Exige identidade já verificada.",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/gateway/subconta")
    public Mono<ResponseEntity<ContaRecebimentoDTO>> provisionarContaPagamento(
            @PathVariable String id,
            @RequestBody SubcontaPagamentoDTO dto
    ) {
        return atletaService.provisionarContaPagamento(id, dto)
                .map(a -> ResponseEntity.ok(ContaRecebimentoDTO.fromModel(a, 0)))
                .defaultIfEmpty(ResponseEntity.notFound().build());
    }

    @Operation(
            summary = "Remove uma atleta do acervo",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> remover(@PathVariable String id) {
        return atletaService.deleteById(id)
                .then(Mono.just(new ResponseEntity<Void>(HttpStatus.NO_CONTENT)));
    }

    /* =====================================================
       INFRAESTRUTURA JURÍDICA
       ===================================================== */

    @Operation(
            summary = "Upload de Documentos Jurídicos (Identidade / Contrato)",
            description = "Processa o arquivo, gera hash de integridade e salva em storage seguro.",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(value = "/{id}/documentos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Mono<ResponseEntity<Atleta>> uploadDocumentoLegal(
            @PathVariable String id,
            @RequestPart("file") FilePart file,
            @RequestParam("tipo") DocumentoLegalService.TipoDocumento tipo
    ) {

        if (tipo == DocumentoLegalService.TipoDocumento.CONTRATO) {
            // O contrato tem fluxo próprio (arquivo privado + validação da curadoria).
            return Mono.error(new IllegalArgumentException(
                    "Contratos são enviados por POST /atletas/{id}/contrato e validados pela curadoria"));
        }
        return documentoLegalService.processarDocumentoLegal(file, id, tipo)
                .flatMap(metadata -> atletaService.vincularDocumentoLegal(id, metadata, tipo))
                .map(ResponseEntity::ok)
                .defaultIfEmpty(ResponseEntity.notFound().build());
    }
}