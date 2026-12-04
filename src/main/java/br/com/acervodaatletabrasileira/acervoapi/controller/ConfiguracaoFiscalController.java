package br.com.acervodaatletabrasileira.acervoapi.controller;

import br.com.acervodaatletabrasileira.acervoapi.dto.ConfiguracaoFiscalDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.ConfiguracaoFiscal;
import br.com.acervodaatletabrasileira.acervoapi.repository.ConfiguracaoFiscalRepository;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.Instant;

/**
 * Escondido do Swagger: só importa enquanto a frente de
 * licenciamento/pagamento estiver pausada.
 */
@Hidden
@RestController
@RequestMapping("/configuracoes/fiscal")
@Tag(name = "Configurações Fiscais", description = "Gestão de taxas e percentuais (Exclusivo Admin)")
public class ConfiguracaoFiscalController {

    private final ConfiguracaoFiscalRepository repository;
    private static final String CONFIG_ID = ConfiguracaoFiscal.ID_GLOBAL;

    public ConfiguracaoFiscalController(ConfiguracaoFiscalRepository repository) {
        this.repository = repository;
    }

    @Operation(summary = "Consulta as taxas atuais", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<ConfiguracaoFiscal> getAtual() {
        // Sem configuração salva ainda, devolve o padrão (85/15) em vez de
        // corpo vazio: a tela do admin quebrava no primeiro acesso.
        return repository.findById(CONFIG_ID)
                .defaultIfEmpty(ConfiguracaoFiscal.padrao());
    }

    @Operation(summary = "Atualiza as taxas financeiras", security = @SecurityRequirement(name = "bearerAuth"))
    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<ConfiguracaoFiscal> atualizar(@Valid @RequestBody ConfiguracaoFiscalDTO dto, Principal principal) {
        if (dto.percentualRepasseAtleta() == null || dto.percentualComissaoPlataforma() == null
                || dto.percentualRepasseAtleta().add(dto.percentualComissaoPlataforma()).compareTo(BigDecimal.ONE) != 0) {
            return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Repasse da atleta + comissão da plataforma devem somar exatamente 100%"));
        }
        return repository.findById(CONFIG_ID)
                .defaultIfEmpty(new ConfiguracaoFiscal())
                .flatMap(config -> {
                    config.setId(CONFIG_ID);
                    config.setPercentualRepasseAtleta(dto.percentualRepasseAtleta());
                    config.setPercentualComissaoPlataforma(dto.percentualComissaoPlataforma());
                    config.setTaxaPreservacaoHistorica(dto.taxaPreservacaoHistorica());
                    config.setCustoFixoBlockchain(dto.custoFixoBlockchain());
                    config.setObservacaoLegal(dto.observacaoLegal());

                    // Auditoria preenchida pelo Sistema, não pelo DTO
                    config.setAtualizadoEm(Instant.now());
                    config.setAtualizadoPor(principal.getName());

                    return repository.save(config);
                });
    }
}