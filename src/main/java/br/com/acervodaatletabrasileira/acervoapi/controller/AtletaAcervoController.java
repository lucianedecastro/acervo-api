package br.com.acervodaatletabrasileira.acervoapi.controller;

import br.com.acervodaatletabrasileira.acervoapi.dto.FotoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.LegendaCreditoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.ItemAcervoCreateDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.ItemAcervoResponseDTO;
import br.com.acervodaatletabrasileira.acervoapi.service.ContratoAtletaService;
import br.com.acervodaatletabrasileira.acervoapi.service.ItemAcervoService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.security.Principal;

/**
 * "Meu acervo": a atleta logada cadastra os próprios itens, sobe as imagens
 * e envia para a curadoria. Publicar, precificar e selar continuam com o admin.
 */
@RestController
@RequestMapping("/atletas/me/acervo")
@PreAuthorize("hasRole('ATLETA')")
@Tag(name = "Meu acervo (atleta)", description = "Itens enviados pela própria atleta para a curadoria")
public class AtletaAcervoController {

    private final ItemAcervoService service;
    private final ContratoAtletaService contratoService;
    private final ObjectMapper objectMapper;

    public AtletaAcervoController(ItemAcervoService service, ContratoAtletaService contratoService, ObjectMapper objectMapper) {
        this.service = service;
        this.contratoService = contratoService;
        this.objectMapper = objectMapper;
    }

    private Mono<String> atletaId(Principal principal) {
        return contratoService.atletaLogada(principal.getName().trim()).map(a -> a.getId());
    }

    @Operation(summary = "Meus itens, em qualquer status", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping
    public Flux<ItemAcervoResponseDTO> listar(Principal principal) {
        return atletaId(principal).flatMapMany(service::listarDaAtleta);
    }

    @Operation(summary = "Um item meu", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/{id}")
    public Mono<ItemAcervoResponseDTO> buscar(@PathVariable String id, Principal principal) {
        return atletaId(principal).flatMap(a -> service.buscarDaAtleta(id, a));
    }

    @Operation(summary = "Cadastro um item (fica como rascunho)", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<ItemAcervoResponseDTO> criar(@RequestBody ItemAcervoCreateDTO dto, Principal principal) {
        return atletaId(principal)
                .flatMap(a -> service.criarPelaAtleta(dto, a))
                .map(ItemAcervoResponseDTO::fromModel);
    }

    @Operation(summary = "Edito um rascunho meu", security = @SecurityRequirement(name = "bearerAuth"))
    @PutMapping("/{id}")
    public Mono<ItemAcervoResponseDTO> atualizar(@PathVariable String id, @RequestBody ItemAcervoCreateDTO dto,
                                                 Principal principal) {
        return atletaId(principal)
                .flatMap(a -> service.atualizarPelaAtleta(id, dto, a))
                .map(ItemAcervoResponseDTO::fromModel);
    }

    @Operation(summary = "Adiciono uma imagem a um rascunho meu", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping(value = "/{id}/fotos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Mono<FotoDTO> uploadFoto(@PathVariable String id,
                                    @RequestPart("file") FilePart file,
                                    @RequestPart("metadata") Mono<String> metadataStr,
                                    Principal principal) {
        return metadataStr
                .map(json -> {
                    try {
                        return objectMapper.readValue(json, FotoDTO.class);
                    } catch (Exception e) {
                        throw new IllegalArgumentException("Dados da imagem inválidos");
                    }
                })
                .zipWith(atletaId(principal))
                .flatMap(t -> service.adicionarFotoPelaAtleta(id, file, t.getT1(), t.getT2()));
    }

    @Operation(summary = "Ajusto legenda e crédito de uma imagem de um rascunho meu",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PatchMapping("/{id}/fotos/legenda")
    public Mono<FotoDTO> atualizarLegendaFoto(@PathVariable String id,
                                              @Valid @RequestBody LegendaCreditoDTO dto,
                                              Principal principal) {
        return atletaId(principal)
                .flatMap(a -> service.atualizarLegendaFotoPelaAtleta(id, dto, a));
    }

    @Operation(summary = "Envio o item para a curadoria", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/{id}/enviar")
    public Mono<ItemAcervoResponseDTO> enviar(@PathVariable String id, Principal principal) {
        return atletaId(principal)
                .flatMap(a -> service.enviarParaCuradoria(id, a))
                .map(ItemAcervoResponseDTO::fromModel);
    }

    @Operation(summary = "Apago um rascunho meu", security = @SecurityRequirement(name = "bearerAuth"))
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> remover(@PathVariable String id, Principal principal) {
        return atletaId(principal)
                .flatMap(a -> service.removerRascunhoDaAtleta(id, a))
                .thenReturn(ResponseEntity.noContent().<Void>build());
    }
}
