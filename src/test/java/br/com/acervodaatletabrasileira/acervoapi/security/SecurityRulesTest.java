package br.com.acervodaatletabrasileira.acervoapi.security;

import br.com.acervodaatletabrasileira.acervoapi.config.JwtAuthFilter;
import br.com.acervodaatletabrasileira.acervoapi.config.SecurityConfig;
import br.com.acervodaatletabrasileira.acervoapi.controller.AsaasWebhookController;
import br.com.acervodaatletabrasileira.acervoapi.controller.AuthController;
import br.com.acervodaatletabrasileira.acervoapi.controller.LicenciamentoController;
import br.com.acervodaatletabrasileira.acervoapi.controller.ModalidadeController;
import br.com.acervodaatletabrasileira.acervoapi.controller.PedidoLicenciamentoController;
import br.com.acervodaatletabrasileira.acervoapi.service.PedidoLicenciamentoService;
import br.com.acervodaatletabrasileira.acervoapi.service.AsaasWebhookService;
import br.com.acervodaatletabrasileira.acervoapi.service.AuthService;
import br.com.acervodaatletabrasileira.acervoapi.service.JwtService;
import br.com.acervodaatletabrasileira.acervoapi.service.LicenciamentoService;
import br.com.acervodaatletabrasileira.acervoapi.service.ModalidadeService;
import br.com.acervodaatletabrasileira.acervoapi.service.UserDetailsServiceImpl;
import br.com.acervodaatletabrasileira.acervoapi.service.UsuarioAdminService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockUser;

@WebFluxTest(controllers = {AuthController.class, ModalidadeController.class, AsaasWebhookController.class, LicenciamentoController.class, PedidoLicenciamentoController.class})
@Import({SecurityConfig.class, JwtAuthFilter.class})
@TestPropertySource(properties = {
        "app.admin.register-enabled=false",
        "asaas.webhook-token=segredo-de-teste",
        "cors.allowed-origins=https://app.exemplo.com, https://www.exemplo.com"
})
class SecurityRulesTest {

    @Autowired WebTestClient client;

    @MockBean UserDetailsServiceImpl userDetailsServiceImpl;
    @MockBean JwtService jwtService;
    @MockBean AuthService authService;
    @MockBean UsuarioAdminService usuarioAdminService;
    @MockBean ModalidadeService modalidadeService;
    @MockBean AsaasWebhookService webhookService;
    @MockBean LicenciamentoService licenciamentoService;
    @MockBean PedidoLicenciamentoService pedidoService;

    private static final String PEDIDO_BODY = "{\"itemAcervoId\":\"i1\",\"nome\":\"Editora\",\"documento\":\"12345678901\","
            + "\"email\":\"a@b.com\",\"tipoUso\":\"EDITORIAL\",\"descricaoUso\":\"Livro\",\"aceiteTermos\":true}";

    @Test
    void pedidoLicenciamento_anonimoPodeEnviar() {
        when(pedidoService.criarPedido(any())).thenReturn(Mono.just(java.util.Map.of("mensagem", "ok")));
        client.post().uri("/licenciamento/pedidos").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(PEDIDO_BODY).exchange().expectStatus().isCreated();
    }

    @Test
    void pedidoLicenciamento_semAceiteDosTermos_400() {
        client.post().uri("/licenciamento/pedidos").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(PEDIDO_BODY.replace("true", "false")).exchange().expectStatus().isBadRequest();
    }

    @Test
    void downloadLicenca_anonimoComToken() {
        when(pedidoService.obterDownload("tok")).thenReturn(Mono.empty());
        client.get().uri("/licenciamento/download/tok").exchange().expectStatus().isOk();
    }

    @Test
    void pedidosAdmin_anonimo401_atleta403() {
        client.get().uri("/licenciamento/admin/pedidos").exchange().expectStatus().isUnauthorized();
        client.mutateWith(mockUser("a@a.com").roles("ATLETA")).get().uri("/licenciamento/admin/pedidos")
                .exchange().expectStatus().isForbidden();
        client.mutateWith(mockUser("a@a.com").roles("ATLETA")).post().uri("/licenciamento/admin/pedidos/x/aprovar")
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"valor\":100}")
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void pedidosAdmin_adminLista() {
        when(pedidoService.listarAdmin()).thenReturn(Flux.empty());
        client.mutateWith(mockUser("adm@a.com").roles("ADMIN")).get().uri("/licenciamento/admin/pedidos")
                .exchange().expectStatus().isOk();
    }

    private static final String ADMIN_BODY = "{\"email\":\"x@x.com\",\"senha\":\"123456\"}";

    @Test
    void cors_preflightDeOrigemPermitidaRecebeCabecalho() {
        client.options().uri("http://localhost/modalidades")
                .header("Origin", "https://www.exemplo.com")
                .header("Access-Control-Request-Method", "GET")
                .exchange().expectStatus().isOk()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", "https://www.exemplo.com");
    }

    @Test
    void cors_preflightDeOrigemNaoListadaERejeitado() {
        client.options().uri("http://localhost/modalidades")
                .header("Origin", "https://site-malicioso.com")
                .header("Access-Control-Request-Method", "GET")
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void cors_localhostNaoEPermitidoPorPadrao() {
        client.options().uri("http://localhost/modalidades")
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "GET")
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void relatorios_anonimo401_atleta403() {
        client.get().uri("/admin/relatorios/panorama.pdf").exchange().expectStatus().isUnauthorized();
        client.mutateWith(mockUser("a@a.com").roles("ATLETA")).get().uri("/admin/relatorios/linha-do-tempo.xlsx")
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void pioneirasAdmin_anonimoRecebe401() {
        client.get().uri("/pioneiras/admin").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void pioneirasAdmin_atletaLogadaRecebe403() {
        client.mutateWith(mockUser("a@a.com").roles("ATLETA")).get().uri("/pioneiras/admin")
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void atualizarMeuPerfil_anonimoRecebe401() {
        client.put().uri("/atletas/me").contentType(MediaType.APPLICATION_JSON).bodyValue("{}")
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void acervoAdmin_anonimoRecebe401() {
        client.get().uri("/acervo/admin/atleta/a1").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void registerAdmin_atletaLogadaRecebe403() {
        client.mutateWith(mockUser("a@a.com").roles("ATLETA")).post().uri("/auth/register-admin")
                .contentType(MediaType.APPLICATION_JSON).bodyValue(ADMIN_BODY)
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void registerAdmin_anonimoRecebe401() {
        client.post().uri("/auth/register-admin")
                .contentType(MediaType.APPLICATION_JSON).bodyValue(ADMIN_BODY)
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void swagger_desligadoPorPadraoExigeLogin() {
        client.get().uri("/v3/api-docs").exchange().expectStatus().isUnauthorized();
        client.get().uri("/swagger-ui.html").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void actuator_somenteHealthEPublico() {
        // Sem o actuator no slice o health não existe (404), mas não é barrado pela segurança (401).
        client.get().uri("/actuator/health/liveness").exchange().expectStatus().isNotFound();
        client.get().uri("/actuator/env").exchange().expectStatus().isUnauthorized();
        client.get().uri("/actuator/heapdump").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void modalidadesAdmin_anonimoRecebe401() {
        client.get().uri("/modalidades/admin").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void modalidadesAdmin_adminRecebe200() {
        when(modalidadeService.findAll()).thenReturn(Flux.empty());
        client.mutateWith(mockUser("adm@a.com").roles("ADMIN")).get().uri("/modalidades/admin")
                .exchange().expectStatus().isOk();
    }

    private static final String PROPOSTA_BODY = "{\"itemAcervoId\":\"i1\",\"atletaId\":\"a1\"}";

    @Test
    void efetivarLicenciamento_atletaLogadaRecebe403() {
        client.mutateWith(mockUser("a@a.com").roles("ATLETA")).post().uri("/licenciamento/efetivar")
                .contentType(MediaType.APPLICATION_JSON).bodyValue(PROPOSTA_BODY)
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void efetivarLicenciamento_adminPassa() {
        when(licenciamentoService.efetivarLicenciamento(any())).thenReturn(Mono.empty());
        client.mutateWith(mockUser("adm@a.com").roles("ADMIN")).post().uri("/licenciamento/efetivar")
                .contentType(MediaType.APPLICATION_JSON).bodyValue(PROPOSTA_BODY)
                .exchange().expectStatus().isCreated();
    }

    @Test
    void extratoConsolidado_atletaLogadaPassaPelaSeguranca() {
        when(licenciamentoService.garantirAcessoAoExtrato(any(), any())).thenReturn(Mono.empty());
        when(licenciamentoService.gerarExtratoConsolidado(any())).thenReturn(Mono.empty());
        client.mutateWith(mockUser("a@a.com").roles("ATLETA")).get().uri("/licenciamento/extrato/consolidado/a1")
                .exchange().expectStatus().isOk();
    }

    @Test
    void webhook_semTokenRecebe401() {
        client.post().uri("/webhooks/asaas").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"event\":\"PAYMENT_RECEIVED\"}")
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void webhook_tokenErradoRecebe401() {
        client.post().uri("/webhooks/asaas").header("asaas-access-token", "errado")
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"event\":\"PAYMENT_RECEIVED\"}")
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void webhook_tokenCorretoRecebe200() {
        when(webhookService.processarEvento(any())).thenReturn(Mono.empty());
        client.post().uri("/webhooks/asaas").header("asaas-access-token", "segredo-de-teste")
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"event\":\"PAYMENT_RECEIVED\"}")
                .exchange().expectStatus().isOk();
    }
}

@WebFluxTest(controllers = AsaasWebhookController.class)
@Import({SecurityConfig.class, JwtAuthFilter.class})
@TestPropertySource(properties = "app.swagger.enabled=true")
class SwaggerLigadoTest {

    @Autowired WebTestClient client;

    @MockBean UserDetailsServiceImpl userDetailsServiceImpl;
    @MockBean JwtService jwtService;
    @MockBean AsaasWebhookService webhookService;

    @Test
    void liberaSwaggerQuandoHabilitado() {
        // Sem springdoc no slice o recurso não existe (404), mas não é barrado pela segurança (401).
        client.get().uri("/v3/api-docs").exchange().expectStatus().isNotFound();
    }
}

@WebFluxTest(controllers = AsaasWebhookController.class)
@Import({SecurityConfig.class, JwtAuthFilter.class})
@TestPropertySource(properties = "asaas.webhook-token=")
class WebhookSemTokenConfiguradoTest {

    @Autowired WebTestClient client;

    @MockBean UserDetailsServiceImpl userDetailsServiceImpl;
    @MockBean JwtService jwtService;
    @MockBean AsaasWebhookService webhookService;

    @Test
    void falhaFechado() {
        client.post().uri("/webhooks/asaas").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"event\":\"PAYMENT_RECEIVED\"}")
                .exchange().expectStatus().isEqualTo(503);
    }
}
