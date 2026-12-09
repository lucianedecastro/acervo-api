package br.com.acervodaatletabrasileira.acervoapi.controller;

import br.com.acervodaatletabrasileira.acervoapi.dto.MarcoPioneiroDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.MarcoPioneiroFormDTO;
import br.com.acervodaatletabrasileira.acervoapi.service.MarcoPioneiroService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/pioneiras")
@Tag(name = "Marcos", description = "Marcos históricos das atletas do acervo, em linha do tempo (rota /pioneiras mantida por compatibilidade)")
public class MarcoPioneiroController {

    private final MarcoPioneiroService service;

    public MarcoPioneiroController(MarcoPioneiroService service) {
        this.service = service;
    }

    /* ==========================
       PÚBLICO
       ========================== */

    @Operation(summary = "Linha do tempo: marcos publicados em ordem cronológica")
    @GetMapping
    public Flux<MarcoPioneiroDTO> listar(
            @RequestParam(required = false) String modalidadeId,
            @RequestParam(required = false) String atletaId
    ) {
        return service.listarPublicados(modalidadeId, atletaId);
    }

    @Operation(summary = "Detalhe de um marco publicado, com os itens do acervo que o documentam")
    @GetMapping("/{id}")
    public Mono<ResponseEntity<MarcoPioneiroDTO>> buscar(@PathVariable String id) {
        return service.buscarPublicado(id)
                .map(ResponseEntity::ok)
                .defaultIfEmpty(ResponseEntity.notFound().build());
    }

    /* ==========================
       ADMIN
       ========================== */

    @Operation(summary = "Lista todos os marcos (rascunho e publicado)", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public Flux<MarcoPioneiroDTO> listarAdmin() {
        return service.listarTodos();
    }

    @Operation(summary = "Busca um marco em qualquer status", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/admin/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<ResponseEntity<MarcoPioneiroDTO>> buscarAdmin(@PathVariable String id) {
        return service.buscarAdmin(id)
                .map(ResponseEntity::ok)
                .defaultIfEmpty(ResponseEntity.notFound().build());
    }

    @Operation(summary = "Cria um marco", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<MarcoPioneiroDTO> criar(@Valid @RequestBody MarcoPioneiroFormDTO dto) {
        return service.criar(dto);
    }

    @Operation(summary = "Atualiza um marco", security = @SecurityRequirement(name = "bearerAuth"))
    @PutMapping("/admin/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<MarcoPioneiroDTO> atualizar(@PathVariable String id, @Valid @RequestBody MarcoPioneiroFormDTO dto) {
        return service.atualizar(id, dto);
    }

    @Operation(summary = "Remove um marco", security = @SecurityRequirement(name = "bearerAuth"))
    @DeleteMapping("/admin/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> remover(@PathVariable String id) {
        return service.deletar(id);
    }

    @Operation(summary = "Envia a imagem do marco", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping(value = "/admin/{id}/imagem", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<MarcoPioneiroDTO> enviarImagem(@PathVariable String id, @RequestPart("file") FilePart file) {
        return service.enviarImagem(id, file);
    }
}
