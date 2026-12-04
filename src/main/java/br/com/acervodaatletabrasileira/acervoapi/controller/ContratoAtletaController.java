package br.com.acervodaatletabrasileira.acervoapi.controller;

import br.com.acervodaatletabrasileira.acervoapi.dto.ContratoAtletaDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.ValidacaoContratoDTO;
import br.com.acervodaatletabrasileira.acervoapi.service.ContratoAtletaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.security.Principal;
import java.util.Map;

/**
 * Contrato de cessão (autoriza o acervo a expor, abrigar e mediar o licenciamento).
 * A atleta envia o PDF assinado; a curadoria confere no ITI e valida ou recusa.
 */
@RestController
@Tag(name = "Contrato da atleta", description = "Envio, validação e selo do contrato de cessão")
public class ContratoAtletaController {

    private final ContratoAtletaService service;

    public ContratoAtletaController(ContratoAtletaService service) {
        this.service = service;
    }

    /* ==========================
       ATLETA LOGADA
       ========================== */

    @Operation(summary = "Situação do meu contrato", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ATLETA')")
    @GetMapping("/atletas/me/contrato")
    public Mono<ContratoAtletaDTO> meuContrato(Principal principal) {
        return service.atletaLogada(principal.getName().trim())
                .flatMap(atleta -> service.situacao(atleta.getId()));
    }

    @Operation(summary = "Envio o contrato assinado (PDF)", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ATLETA')")
    @PostMapping(value = "/atletas/me/contrato", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Mono<ContratoAtletaDTO> enviarMeuContrato(Principal principal, @RequestPart("file") FilePart file) {
        return service.atletaLogada(principal.getName().trim())
                .flatMap(atleta -> service.enviar(atleta.getId(), file, "ATLETA"));
    }

    @Operation(summary = "Link temporário do meu contrato", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ATLETA')")
    @GetMapping("/atletas/me/contrato/arquivo")
    public Mono<Map<String, String>> meuArquivo(Principal principal) {
        return service.atletaLogada(principal.getName().trim())
                .flatMap(atleta -> service.linkArquivo(atleta.getId()))
                .map(url -> Map.of("url", url));
    }

    /* ==========================
       CURADORIA
       ========================== */

    @Operation(summary = "Contratos de todas as atletas", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/atletas/admin/contratos")
    public Flux<ContratoAtletaDTO> listar() {
        return service.listar();
    }

    @Operation(summary = "Envia o contrato assinado em nome da atleta", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(value = "/atletas/{id}/contrato", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Mono<ContratoAtletaDTO> enviar(@PathVariable String id, @RequestPart("file") FilePart file,
                                          Principal principal) {
        return service.enviar(id, file, principal.getName());
    }

    @Operation(summary = "Link temporário do contrato da atleta", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/atletas/{id}/contrato/arquivo")
    public Mono<Map<String, String>> arquivo(@PathVariable String id) {
        return service.linkArquivo(id).map(url -> Map.of("url", url));
    }

    @Operation(summary = "Valida ou recusa o contrato", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/atletas/{id}/contrato/validacao")
    public Mono<ContratoAtletaDTO> validar(@PathVariable String id, @Valid @RequestBody ValidacaoContratoDTO dto,
                                           Principal principal) {
        return service.validar(id, dto, principal.getName());
    }

    @Operation(summary = "Sela o contrato validado na blockchain", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/atletas/{id}/contrato/selo")
    public Mono<ContratoAtletaDTO> selar(@PathVariable String id, Principal principal) {
        return service.selar(id, principal.getName());
    }
}
