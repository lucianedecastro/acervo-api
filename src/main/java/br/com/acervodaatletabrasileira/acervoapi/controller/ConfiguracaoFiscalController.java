package br.com.acervodaatletabrasileira.acervoapi.controller;

import br.com.acervodaatletabrasileira.acervoapi.dto.AtualizarRepasseAtletaDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.ConfiguracaoFiscalDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.RepasseAtletaDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.ConfiguracaoFiscal;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ConfiguracaoFiscalRepository;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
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
    private final AtletaRepository atletaRepository;
    private static final String CONFIG_ID = ConfiguracaoFiscal.ID_GLOBAL;
    private static final BigDecimal CEM = new BigDecimal("100");

    public ConfiguracaoFiscalController(ConfiguracaoFiscalRepository repository,
                                        AtletaRepository atletaRepository) {
        this.repository = repository;
        this.atletaRepository = atletaRepository;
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

    /* =====================================================
       DIVISÃO PRÓPRIA POR ATLETA (EXCEÇÕES À REGRA GLOBAL)
       =====================================================
       Atleta.percentualRepasse guarda o valor em pontos percentuais
       (ex.: 90 = 90%), que é como o LicenciamentoService já lê.
       A API expõe como fração (0.90), igual à configuração global.
       ===================================================== */

    @Operation(summary = "Lista as atletas com divisão própria", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/excecoes")
    @PreAuthorize("hasRole('ADMIN')")
    public Flux<RepasseAtletaDTO> listarExcecoes() {
        return atletaRepository.findAll()
                .filter(a -> a.getPercentualRepasse() != null)
                .sort(Comparator.comparing(a -> a.getNome() == null ? "" : a.getNome(), String.CASE_INSENSITIVE_ORDER))
                .map(ConfiguracaoFiscalController::paraDTO);
    }

    @Operation(summary = "Define a divisão própria de uma atleta", security = @SecurityRequirement(name = "bearerAuth"))
    @PutMapping("/excecoes/{atletaId}")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<RepasseAtletaDTO> definirExcecao(@PathVariable String atletaId,
                                                 @Valid @RequestBody AtualizarRepasseAtletaDTO dto) {
        return atletaRepository.findById(atletaId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Atleta não encontrada")))
                .flatMap(atleta -> {
                    atleta.setPercentualRepasse(dto.percentualRepasseAtleta().multiply(CEM).setScale(2, RoundingMode.HALF_UP));
                    atleta.setAtualizadoEm(Instant.now());
                    return atletaRepository.save(atleta);
                })
                .map(ConfiguracaoFiscalController::paraDTO);
    }

    @Operation(summary = "Remove a divisão própria (volta para a regra global)", security = @SecurityRequirement(name = "bearerAuth"))
    @DeleteMapping("/excecoes/{atletaId}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> removerExcecao(@PathVariable String atletaId) {
        return atletaRepository.findById(atletaId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Atleta não encontrada")))
                .flatMap(atleta -> {
                    atleta.setPercentualRepasse(null);
                    atleta.setAtualizadoEm(Instant.now());
                    return atletaRepository.save(atleta);
                })
                .then();
    }

    private static RepasseAtletaDTO paraDTO(Atleta a) {
        BigDecimal fracao = a.getPercentualRepasse() == null ? null
                : a.getPercentualRepasse().divide(CEM, 4, RoundingMode.HALF_UP);
        return new RepasseAtletaDTO(a.getId(), a.getNome(), fracao);
    }
}
