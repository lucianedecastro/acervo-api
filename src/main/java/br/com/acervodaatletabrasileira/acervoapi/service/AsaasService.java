package br.com.acervodaatletabrasileira.acervoapi.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

/**
 * Serviço de integração com a API do ASAAS.
 *
 * RESPONSABILIDADE:
 * - Criar subconta (wallet) para atleta
 * - Criar cobrança com split automático
 * - Consultar status de cobrança
 *
 * IMPORTANTE:
 * - Não contém regra de negócio
 * - Não calcula valores
 * - Não valida jurídico
 * - Apenas integra com o gateway
 *
 * Ambiente: o padrão é o SANDBOX (gratuito, sem dinheiro real). Produção só
 * com ASAAS_BASE_URL=https://api.asaas.com/v3 e uma chave $aact_prod_.
 */
@Service
@Slf4j
public class AsaasService {

    /** Contas Asaas criadas a partir de 13/06/2024 exigem User-Agent. */
    static final String USER_AGENT = "AcervoCarmenBrandao/1.0";

    private final WebClient webClient;
    private final String baseUrl;
    private final boolean configurado;

    public AsaasService(
            @Value("${asaas.base-url}") String baseUrl,
            @Value("${asaas.api-key:}") String apiKey
    ) {
        this.baseUrl = baseUrl;
        this.configurado = apiKey != null && !apiKey.isBlank();
        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader(HttpHeaders.USER_AGENT, USER_AGENT)
                .defaultHeader("access_token", apiKey == null ? "" : apiKey)
                .build();
    }

    /* =====================================================
       SITUAÇÃO DA INTEGRAÇÃO
       ===================================================== */

    /** Há chave de API configurada no servidor. */
    public boolean isConfigurado() {
        return configurado;
    }

    public boolean isSandbox() {
        return baseUrl != null && baseUrl.contains("sandbox");
    }

    public String getAmbiente() {
        return isSandbox() ? "SANDBOX" : "PRODUCAO";
    }

    private <T> Mono<T> exigirConfigurado() {
        return Mono.error(new IllegalStateException(
                "Pagamentos desativados: a chave do Asaas (ASAAS_API_KEY) não está configurada no servidor"));
    }

    /* =====================================================
       CRIAÇÃO DE SUBCONTA (WALLET DA ATLETA)
       ===================================================== */

    public Mono<Map> criarSubcontaAtleta(Map<String, Object> payload) {
        if (!configurado) return exigirConfigurado();
        log.info("Criando subconta no ASAAS");
        return webClient.post()
                .uri("/accounts")
                .bodyValue(payload)
                .retrieve()
                .bodyToMono(Map.class)
                .onErrorMap(WebClientResponseException.class, AsaasService::erroLegivel)
                .doOnNext(response -> log.info("Subconta criada com sucesso: {}", response.get("id")));
    }

    /* =====================================================
       CRIAÇÃO DE CLIENTE (COMPRADOR DA LICENÇA)
       ===================================================== */

    /**
     * Cria o "customer" do comprador no Asaas.
     *
     * Necessário porque toda cobrança no Asaas exige um customer
     * vinculado, e a plataforma não possui login para compradores
     * (cada licenciamento cria um customer avulso).
     */
    public Mono<Map> criarCliente(Map<String, Object> payload) {
        if (!configurado) return exigirConfigurado();
        log.info("Criando cliente (comprador) no ASAAS");
        return webClient.post()
                .uri("/customers")
                .bodyValue(payload)
                .retrieve()
                .bodyToMono(Map.class)
                .onErrorMap(WebClientResponseException.class, AsaasService::erroLegivel)
                .doOnNext(response -> log.info("Cliente criado com sucesso: {}", response.get("id")));
    }

    /* =====================================================
       CRIAÇÃO DE COBRANÇA COM SPLIT
       ===================================================== */

    public Mono<Map> criarCobrancaComSplit(Map<String, Object> payload) {
        if (!configurado) return exigirConfigurado();
        log.info("Criando cobrança com split no ASAAS");
        return webClient.post()
                .uri("/payments")
                .bodyValue(payload)
                .retrieve()
                .bodyToMono(Map.class)
                .onErrorMap(WebClientResponseException.class, AsaasService::erroLegivel)
                .doOnNext(response -> log.info("Cobrança criada: {}", response.get("id")));
    }

    /* =====================================================
       CONSULTA DE COBRANÇA
       ===================================================== */

    public Mono<Map> consultarCobranca(String paymentId) {
        if (!configurado) return exigirConfigurado();
        return webClient.get()
                .uri("/payments/{id}", paymentId)
                .retrieve()
                .bodyToMono(Map.class)
                .onErrorMap(WebClientResponseException.class, AsaasService::erroLegivel);
    }

    /* =====================================================
       SÓ SANDBOX: SIMULAR O PAGAMENTO
       ===================================================== */

    /** Confirma a cobrança no sandbox, como se o comprador tivesse pago. Não existe em produção. */
    public Mono<Map> confirmarPagamentoSandbox(String paymentId) {
        if (!configurado) return exigirConfigurado();
        if (!isSandbox()) {
            return Mono.error(new IllegalStateException("Simular pagamento só existe no ambiente sandbox"));
        }
        return webClient.post()
                .uri("/sandbox/payment/{id}/confirm", paymentId)
                .retrieve()
                .bodyToMono(Map.class)
                .defaultIfEmpty(Map.of())
                .onErrorMap(WebClientResponseException.class, AsaasService::erroLegivel);
    }

    /* =====================================================
       ERROS
       ===================================================== */

    /**
     * O Asaas responde {"errors":[{"code":..., "description":...}]}.
     * Vira IllegalStateException (409) com a descrição, para a tela mostrar o motivo.
     */
    @SuppressWarnings("unchecked")
    static Throwable erroLegivel(WebClientResponseException e) {
        String descricao = null;
        try {
            Map<String, Object> corpo = e.getResponseBodyAs(Map.class);
            Object erros = corpo == null ? null : corpo.get("errors");
            if (erros instanceof List<?> lista && !lista.isEmpty() && lista.get(0) instanceof Map<?, ?> primeiro) {
                Object d = primeiro.get("description");
                if (d != null) descricao = d.toString();
            }
        } catch (Exception ignorado) {
            // corpo não é JSON
        }
        if (e.getStatusCode().value() == 401) {
            descricao = "chave do Asaas inválida ou de outro ambiente (sandbox x produção)";
        }
        log.warn("Asaas respondeu {}: {}", e.getStatusCode().value(), descricao != null ? descricao : e.getMessage());
        return new IllegalStateException("Asaas: " + (descricao != null ? descricao : "erro " + e.getStatusCode().value()));
    }
}
