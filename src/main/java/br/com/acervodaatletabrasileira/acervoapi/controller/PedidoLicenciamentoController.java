package br.com.acervodaatletabrasileira.acervoapi.controller;

import br.com.acervodaatletabrasileira.acervoapi.dto.AprovacaoPedidoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.DownloadLicencaDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.NegativaPedidoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.PedidoLicenciamentoAdminDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.PedidoLicenciamentoDTO;
import br.com.acervodaatletabrasileira.acervoapi.service.PedidoLicenciamentoService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * Pedido de licenciamento feito pelo site:
 * visitante pede → curadoria aprova (gera cobrança Asaas) ou nega →
 * pagamento confirmado → link de download do original por e-mail.
 */
@Hidden
@RestController
@RequestMapping("/licenciamento")
public class PedidoLicenciamentoController {

    private final PedidoLicenciamentoService service;

    public PedidoLicenciamentoController(PedidoLicenciamentoService service) {
        this.service = service;
    }

    /* Público */

    @PostMapping("/pedidos")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<Map<String, String>> criarPedido(@Valid @RequestBody PedidoLicenciamentoDTO dto) {
        return service.criarPedido(dto);
    }

    @GetMapping("/download/{token}")
    public Mono<DownloadLicencaDTO> download(@PathVariable String token) {
        return service.obterDownload(token);
    }

    /* Curadoria */

    @GetMapping("/admin/pedidos")
    @PreAuthorize("hasRole('ADMIN')")
    public Flux<PedidoLicenciamentoAdminDTO> listar() {
        return service.listarAdmin();
    }

    @PostMapping("/admin/pedidos/{id}/aprovar")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<PedidoLicenciamentoAdminDTO> aprovar(@PathVariable String id,
                                                     @Valid @RequestBody AprovacaoPedidoDTO dto,
                                                     Authentication auth) {
        return service.aprovar(id, dto, auth.getName());
    }

    @PostMapping("/admin/pedidos/{id}/negar")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<PedidoLicenciamentoAdminDTO> negar(@PathVariable String id,
                                                   @Valid @RequestBody(required = false) NegativaPedidoDTO dto,
                                                   Authentication auth) {
        return service.negar(id, dto == null ? null : dto.motivo(), auth.getName());
    }

    @PostMapping("/admin/pedidos/{id}/reenviar-download")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<PedidoLicenciamentoAdminDTO> reenviarDownload(@PathVariable String id) {
        return service.reenviarDownload(id);
    }
}
