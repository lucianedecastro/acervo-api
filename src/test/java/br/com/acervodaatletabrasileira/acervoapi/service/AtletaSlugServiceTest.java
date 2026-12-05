package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.FotografaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.UsuarioAdminRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import reactor.core.publisher.Mono;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AtletaSlugServiceTest {

    AtletaRepository atletas = mock(AtletaRepository.class);
    AtletaService service;

    @BeforeEach
    void setUp() {
        when(atletas.findBySlug(any())).thenReturn(Mono.empty());
        when(atletas.findFirstBySlugsAnteriores(any())).thenReturn(Mono.empty());
        when(atletas.save(any(Atleta.class))).thenAnswer(i -> Mono.just(i.getArgument(0)));
        service = new AtletaService(atletas, mock(ItemAcervoRepository.class), new BCryptPasswordEncoder(), null,
                new ContaEmailService(mock(UsuarioAdminRepository.class), atletas, mock(FotografaRepository.class)));
    }

    private Atleta patricia() {
        Atleta a = new Atleta();
        a.setId("a1");
        a.setNome("Patrícia Medrado");
        a.setSlug("patricia-medado");
        when(atletas.findById("a1")).thenReturn(Mono.just(a));
        return a;
    }

    @Test
    void atualizarSlug_usaONomeEGuardaOAntigo() {
        patricia();
        Atleta a = service.atualizarSlug("a1").block();
        assertThat(a.getSlug()).isEqualTo("patricia-medrado");
        assertThat(a.getSlugsAnteriores()).containsExactly("patricia-medado");
    }

    @Test
    void atualizarSlug_semMudancaNaoMexe() {
        Atleta p = patricia();
        p.setSlug("patricia-medrado");
        Atleta a = service.atualizarSlug("a1").block();
        assertThat(a.getSlug()).isEqualTo("patricia-medrado");
        assertThat(a.getSlugsAnteriores()).isNull();
    }

    @Test
    void atualizarSlug_slugDeOutraAtletaGanhaSufixo() {
        patricia();
        Atleta outra = new Atleta();
        outra.setId("b2");
        when(atletas.findBySlug("patricia-medrado")).thenReturn(Mono.just(outra));
        Atleta a = service.atualizarSlug("a1").block();
        assertThat(a.getSlug()).startsWith("patricia-medrado-").hasSize("patricia-medrado-".length() + 4);
    }

    @Test
    void enderecoAntigoAindaEncontraAAtleta() {
        Atleta p = patricia();
        p.setSlug("patricia-medrado");
        p.setSlugsAnteriores(List.of("patricia-medado"));
        when(atletas.findFirstBySlugsAnteriores("patricia-medado")).thenReturn(Mono.just(p));
        assertThat(service.findBySlugOuAnterior("patricia-medado").block()).isSameAs(p);
    }
}
