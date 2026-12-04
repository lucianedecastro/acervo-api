package br.com.acervodaatletabrasileira.acervoapi.security;

import br.com.acervodaatletabrasileira.acervoapi.config.GlobalExceptionHandler;
import br.com.acervodaatletabrasileira.acervoapi.config.JwtAuthFilter;
import br.com.acervodaatletabrasileira.acervoapi.config.SecurityConfig;
import br.com.acervodaatletabrasileira.acervoapi.controller.AtletaController;
import br.com.acervodaatletabrasileira.acervoapi.controller.ConfiguracaoJuridicaController;
import br.com.acervodaatletabrasileira.acervoapi.controller.ContratoAtletaController;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.repository.ConfiguracaoJuridicaRepository;
import br.com.acervodaatletabrasileira.acervoapi.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.BodyInserters;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockUser;

@WebFluxTest(controllers = {ContratoAtletaController.class, AtletaController.class, ConfiguracaoJuridicaController.class})
@Import({SecurityConfig.class, JwtAuthFilter.class, GlobalExceptionHandler.class})
class ContratoSecurityTest {

    @Autowired WebTestClient client;

    @MockBean UserDetailsServiceImpl userDetailsServiceImpl;
    @MockBean JwtService jwtService;
    @MockBean ContratoAtletaService contratoService;
    @MockBean AtletaService atletaService;
    @MockBean DocumentoLegalService documentoLegalService;
    @MockBean ExibicaoPublicaService exibicao;
    @MockBean ConfiguracaoJuridicaRepository configuracaoJuridicaRepository;

    private static final ByteArrayResource PDF = new ByteArrayResource("%PDF-1.7".getBytes()) {
        @Override public String getFilename() { return "contrato.pdf"; }
    };

    @Test
    void arquivoDoContrato_naoEPublico() {
        client.get().uri("/atletas/1/contrato/arquivo").exchange().expectStatus().isUnauthorized();
        client.get().uri("/atletas/me/contrato").exchange().expectStatus().isUnauthorized();
        verifyNoInteractions(contratoService);
    }

    @Test
    void atleta_naoLeContratoDeOutra() {
        client.mutateWith(mockUser("a@a.com").roles("ATLETA")).get().uri("/atletas/1/contrato/arquivo")
                .exchange().expectStatus().isForbidden();
        client.mutateWith(mockUser("a@a.com").roles("ATLETA")).get().uri("/atletas/admin/contratos")
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void atleta_naoValidaContrato() {
        client.mutateWith(mockUser("a@a.com").roles("ATLETA")).patch().uri("/atletas/1/contrato/validacao")
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"decisao\":\"VALIDADO\",\"tipoAssinatura\":\"GOV_BR\"}")
                .exchange().expectStatus().isForbidden();
        verifyNoInteractions(contratoService);
    }

    @Test
    void atleta_enviaOProprioContrato() {
        Atleta a = new Atleta();
        a.setId("7");
        when(contratoService.atletaLogada("a@a.com")).thenReturn(Mono.just(a));
        when(contratoService.enviar(eq("7"), any(), eq("ATLETA"))).thenReturn(Mono.empty());

        client.mutateWith(mockUser("a@a.com").roles("ATLETA")).post().uri("/atletas/me/contrato")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(BodyInserters.fromMultipartData("file", PDF))
                .exchange().expectStatus().isOk();
        verify(contratoService).enviar(eq("7"), any(), eq("ATLETA"));
    }

    @Test
    void admin_leArquivoEValida() {
        when(contratoService.linkArquivo("1")).thenReturn(Mono.just("https://api.cloudinary.com/x"));
        client.mutateWith(mockUser("adm@a.com").roles("ADMIN")).get().uri("/atletas/1/contrato/arquivo")
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.url").isEqualTo("https://api.cloudinary.com/x");

        when(contratoService.listar()).thenReturn(Flux.empty());
        client.mutateWith(mockUser("adm@a.com").roles("ADMIN")).get().uri("/atletas/admin/contratos")
                .exchange().expectStatus().isOk();
    }

    @Test
    void validacao_semDecisaoRecebe400() {
        client.mutateWith(mockUser("adm@a.com").roles("ADMIN")).patch().uri("/atletas/1/contrato/validacao")
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{}")
                .exchange().expectStatus().isBadRequest();
        verifyNoInteractions(contratoService);
    }

    @Test
    void chaveDeExigencia_soAdmin() {
        client.mutateWith(mockUser("a@a.com").roles("ATLETA")).put().uri("/configuracoes/juridico")
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"exigirContratoParaExibicao\":true}")
                .exchange().expectStatus().isForbidden();
        client.get().uri("/configuracoes/juridico").exchange().expectStatus().isUnauthorized();
    }
}
