package br.com.acervodaatletabrasileira.acervoapi.controller;

import br.com.acervodaatletabrasileira.acervoapi.dto.AutorizacaoImagemDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.DecisaoAutorizacaoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.DeclaracaoPresencaDTO;
import br.com.acervodaatletabrasileira.acervoapi.service.AutorizacaoImagemService;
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
 * Autorizações das outras pessoas que aparecem nos itens oferecidos para licenciamento.
 * A titular declara quem aparece e envia os termos de anuência; a curadoria confere.
 */
@RestController
@Tag(name = "Autorizações de imagem", description = "Pessoas na imagem e termos de anuência")
public class AutorizacaoImagemController {

    private static final String ME = "/atletas/me/autorizacoes-imagem";
    private static final String ADMIN = "/acervo/admin/autorizacoes-imagem";

    private final AutorizacaoImagemService service;
    private final ContratoAtletaService contratoService;

    public AutorizacaoImagemController(AutorizacaoImagemService service, ContratoAtletaService contratoService) {
        this.service = service;
        this.contratoService = contratoService;
    }

    private Mono<String> atletaId(Principal principal) {
        return contratoService.atletaLogada(principal.getName().trim()).map(a -> a.getId());
    }

    /* ==========================
       ATLETA TITULAR
       ========================== */

    @Operation(summary = "Meus itens e as autorizações das pessoas na imagem", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ATLETA')")
    @GetMapping(ME)
    public Flux<AutorizacaoImagemDTO> meusItens(Principal principal) {
        return atletaId(principal).flatMapMany(service::listarDaAtleta);
    }

    @Operation(summary = "Quem aparece num item meu", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ATLETA')")
    @GetMapping(ME + "/itens/{itemId}")
    public Mono<AutorizacaoImagemDTO> meuItem(@PathVariable String itemId, Principal principal) {
        return atletaId(principal).flatMap(id -> service.situacao(itemId, id));
    }

    @Operation(summary = "Informo quem aparece no meu item", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ATLETA')")
    @PutMapping(ME + "/itens/{itemId}")
    public Mono<AutorizacaoImagemDTO> declararMeu(@PathVariable String itemId,
                                                  @Valid @RequestBody DeclaracaoPresencaDTO dto,
                                                  Principal principal) {
        return atletaId(principal).flatMap(id -> service.declarar(itemId, dto, id, "ATLETA"));
    }

    @Operation(summary = "Envio o termo de anuência assinado (PDF)", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ATLETA')")
    @PostMapping(value = ME + "/itens/{itemId}/pessoas/{pessoaId}/termo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Mono<AutorizacaoImagemDTO> enviarMeuTermo(@PathVariable String itemId, @PathVariable String pessoaId,
                                                     @RequestPart("file") FilePart file, Principal principal) {
        return atletaId(principal).flatMap(id -> service.enviarTermo(itemId, pessoaId, file, id, "ATLETA"));
    }

    @Operation(summary = "Link temporário de um termo meu", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ATLETA')")
    @GetMapping(ME + "/itens/{itemId}/pessoas/{pessoaId}/termo")
    public Mono<Map<String, String>> meuTermo(@PathVariable String itemId, @PathVariable String pessoaId,
                                              Principal principal) {
        return atletaId(principal).flatMap(id -> service.linkTermo(itemId, pessoaId, id)).map(url -> Map.of("url", url));
    }

    /* ==========================
       CURADORIA
       ========================== */

    @Operation(summary = "Itens do acervo e autorizações de imagem", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping(ADMIN)
    public Flux<AutorizacaoImagemDTO> listar() {
        return service.listarAdmin();
    }

    @Operation(summary = "Quem aparece num item", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping(ADMIN + "/itens/{itemId}")
    public Mono<AutorizacaoImagemDTO> item(@PathVariable String itemId) {
        return service.situacao(itemId, null);
    }

    @Operation(summary = "Informa quem aparece no item", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping(ADMIN + "/itens/{itemId}")
    public Mono<AutorizacaoImagemDTO> declarar(@PathVariable String itemId, @Valid @RequestBody DeclaracaoPresencaDTO dto,
                                               Principal principal) {
        return service.declarar(itemId, dto, null, principal.getName());
    }

    @Operation(summary = "Envia o termo de anuência em nome da titular", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(value = ADMIN + "/itens/{itemId}/pessoas/{pessoaId}/termo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Mono<AutorizacaoImagemDTO> enviarTermo(@PathVariable String itemId, @PathVariable String pessoaId,
                                                  @RequestPart("file") FilePart file, Principal principal) {
        return service.enviarTermo(itemId, pessoaId, file, null, principal.getName());
    }

    @Operation(summary = "Link temporário do termo", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping(ADMIN + "/itens/{itemId}/pessoas/{pessoaId}/termo")
    public Mono<Map<String, String>> termo(@PathVariable String itemId, @PathVariable String pessoaId) {
        return service.linkTermo(itemId, pessoaId, null).map(url -> Map.of("url", url));
    }

    @Operation(summary = "Autoriza, recusa ou revoga a anuência de uma pessoa", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(ADMIN + "/itens/{itemId}/pessoas/{pessoaId}/decisao")
    public Mono<AutorizacaoImagemDTO> decidir(@PathVariable String itemId, @PathVariable String pessoaId,
                                              @Valid @RequestBody DecisaoAutorizacaoDTO dto, Principal principal) {
        return service.decidir(itemId, pessoaId, dto, principal.getName());
    }
}
