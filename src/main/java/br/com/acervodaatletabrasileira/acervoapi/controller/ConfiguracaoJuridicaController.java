package br.com.acervodaatletabrasileira.acervoapi.controller;

import br.com.acervodaatletabrasileira.acervoapi.dto.ConfiguracaoJuridicaDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.ConfiguracaoJuridica;
import br.com.acervodaatletabrasileira.acervoapi.repository.ConfiguracaoJuridicaRepository;
import br.com.acervodaatletabrasileira.acervoapi.service.ExibicaoPublicaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.security.Principal;
import java.time.Instant;

@RestController
@RequestMapping("/configuracoes/juridico")
@Tag(name = "Configurações Jurídicas", description = "Exigência de contrato validado (Exclusivo Admin)")
public class ConfiguracaoJuridicaController {

    private final ConfiguracaoJuridicaRepository repository;
    private final ExibicaoPublicaService exibicao;

    public ConfiguracaoJuridicaController(ConfiguracaoJuridicaRepository repository,
                                          ExibicaoPublicaService exibicao) {
        this.repository = repository;
        this.exibicao = exibicao;
    }

    @Operation(summary = "Consulta as regras jurídicas", security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public Mono<ConfiguracaoJuridica> getAtual() {
        return exibicao.configuracao();
    }

    @Operation(summary = "Liga ou desliga a exigência de contrato validado para exibição pública",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping
    public Mono<ConfiguracaoJuridica> atualizar(@Valid @RequestBody ConfiguracaoJuridicaDTO dto, Principal principal) {
        return exibicao.configuracao().flatMap(config -> {
            config.setId(ConfiguracaoJuridica.ID_GLOBAL);
            config.setExigirContratoParaExibicao(dto.exigirContratoParaExibicao());
            config.setAtualizadoEm(Instant.now());
            config.setAtualizadoPor(principal != null ? principal.getName() : "ADMIN");
            return repository.save(config);
        });
    }
}
