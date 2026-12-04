package br.com.acervodaatletabrasileira.acervoapi.config;

import br.com.acervodaatletabrasileira.acervoapi.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.userdetails.ReactiveUserDetailsService;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * A cadeia de filtros deve rodar exatamente uma vez por requisição.
 * Antes, switchIfEmpty(chain.filter(...)) reprocessava toda requisição
 * autenticada (chain.filter devolve Mono vazio), gerando
 * "response already committed" nos logs.
 */
class JwtAuthFilterTest {

    JwtService jwt = mock(JwtService.class);
    ReactiveUserDetailsService usuarios = mock(ReactiveUserDetailsService.class);
    JwtAuthFilter filtro = new JwtAuthFilter(jwt, usuarios);

    AtomicInteger execucoes = new AtomicInteger();
    AtomicReference<Authentication> autenticacaoVista = new AtomicReference<>();

    WebFilterChain cadeia = exchange -> {
        execucoes.incrementAndGet();
        return ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .doOnNext(autenticacaoVista::set)
                .then();
    };

    private MockServerWebExchange requisicaoComToken() {
        return MockServerWebExchange.from(
                MockServerHttpRequest.get("/acervo/admin").header("Authorization", "Bearer token"));
    }

    @Test
    void tokenValido_autenticaERodaACadeiaUmaVez() {
        UserDetails admin = User.withUsername("admin@x").password("x").roles("ADMIN").build();
        when(jwt.extractUsername("token")).thenReturn("admin@x");
        when(usuarios.findByUsername("admin@x")).thenReturn(Mono.just(admin));
        when(jwt.validateToken(eq("token"), any())).thenReturn(true);

        filtro.filter(requisicaoComToken(), cadeia).block();

        assertThat(execucoes.get()).isEqualTo(1);
        assertThat(autenticacaoVista.get()).isNotNull();
        assertThat(autenticacaoVista.get().getName()).isEqualTo("admin@x");
    }

    @Test
    void tokenInvalido_rodaACadeiaUmaVezSemAutenticar() {
        UserDetails admin = User.withUsername("admin@x").password("x").roles("ADMIN").build();
        when(jwt.extractUsername("token")).thenReturn("admin@x");
        when(usuarios.findByUsername("admin@x")).thenReturn(Mono.just(admin));
        when(jwt.validateToken(eq("token"), any())).thenReturn(false);

        filtro.filter(requisicaoComToken(), cadeia).block();

        assertThat(execucoes.get()).isEqualTo(1);
        assertThat(autenticacaoVista.get()).isNull();
    }

    @Test
    void usuarioQueNaoExisteMais_rodaACadeiaUmaVez() {
        when(jwt.extractUsername("token")).thenReturn("sumiu@x");
        when(usuarios.findByUsername("sumiu@x")).thenReturn(Mono.empty());

        filtro.filter(requisicaoComToken(), cadeia).block();

        assertThat(execucoes.get()).isEqualTo(1);
        assertThat(autenticacaoVista.get()).isNull();
    }
}
