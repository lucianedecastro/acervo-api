package br.com.acervodaatletabrasileira.acervoapi.config;

import br.com.acervodaatletabrasileira.acervoapi.service.JwtService;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.userdetails.ReactiveUserDetailsService;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.Optional;

@Component
public class JwtAuthFilter implements WebFilter {

    private final JwtService jwtService;
    private final ReactiveUserDetailsService userDetailsService;

    public JwtAuthFilter(JwtService jwtService, ReactiveUserDetailsService userDetailsService) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);

        // 1. Verifica se o header está presente e no formato correto
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return chain.filter(exchange);
        }

        String jwt = authHeader.substring(7);
        String userIdentifier; // Pode ser Email (Admin) ou ID (Atleta)

        try {
            userIdentifier = jwtService.extractUsername(jwt);
        } catch (Exception e) {
            // Se o token estiver corrompido ou malformado, ignora
            return chain.filter(exchange);
        }

        if (userIdentifier != null) {
            // 2. Busca o usuário no banco (híbrido via UserDetailsServiceImpl)
            //    e 3. valida o token. A cadeia de filtros roda UMA única vez no
            //    final: chain.filter() devolve um Mono vazio, então encadear
            //    switchIfEmpty(chain.filter(...)) fazia a requisição ser
            //    processada de novo (sem autenticação) depois da resposta.
            return userDetailsService.findByUsername(userIdentifier)
                    .filter(userDetails -> jwtService.validateToken(jwt, userDetails))
                    .map(userDetails -> Optional.of(new UsernamePasswordAuthenticationToken(
                            userDetails,
                            null,
                            userDetails.getAuthorities()
                    )))
                    .onErrorResume(e -> Mono.just(Optional.empty()))
                    .defaultIfEmpty(Optional.empty())
                    .flatMap(autenticacao -> autenticacao
                            // 4. Injeta no Contexto Reativo SEM consumir o body
                            .map(auth -> chain.filter(exchange)
                                    .contextWrite(ReactiveSecurityContextHolder.withAuthentication(auth)))
                            // Token inválido/expirado ou usuário que não existe mais
                            .orElseGet(() -> chain.filter(exchange)));
        }

        return chain.filter(exchange);
    }
}
