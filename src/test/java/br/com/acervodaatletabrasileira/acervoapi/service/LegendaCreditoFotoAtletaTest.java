package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaPublicoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.LegendaCreditoDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.FotoPerfilAtleta;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.FotografaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.UsuarioAdminRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import reactor.core.publisher.Mono;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Legenda e crédito das fotos de perfil e de destaque da atleta. */
class LegendaCreditoFotoAtletaTest {

    AtletaRepository atletas = mock(AtletaRepository.class);
    AtletaService service;
    Atleta atleta;

    @BeforeEach
    void setUp() {
        when(atletas.save(any(Atleta.class))).thenAnswer(i -> Mono.just(i.getArgument(0)));
        service = new AtletaService(atletas, mock(ItemAcervoRepository.class), new BCryptPasswordEncoder(), null,
                new ContaEmailService(mock(UsuarioAdminRepository.class), atletas, mock(FotografaRepository.class)));
        atleta = new Atleta();
        atleta.setId("a1");
        atleta.setFotoPerfil(new FotoPerfilAtleta("p", "https://x/p.jpg", "p.jpg", Instant.now(), null, null, true));
        when(atletas.findById("a1")).thenReturn(Mono.just(atleta));
    }

    @Test
    void salvaLegendaECreditoSeparados_eSaemNaApiPublica() {
        service.atualizarLegendaFoto("a1", false,
                new LegendaCreditoDTO(" Aida em Tóquio, 1964 ", " Foto: Fulana / Acervo pessoal ")).block();

        assertThat(atleta.getFotoPerfil().getLegenda()).isEqualTo("Aida em Tóquio, 1964");
        assertThat(atleta.getFotoPerfil().getCredito()).isEqualTo("Foto: Fulana / Acervo pessoal");

        AtletaPublicoDTO pub = AtletaPublicoDTO.fromModel(atleta);
        assertThat(pub.fotoPerfil().legenda()).isEqualTo("Aida em Tóquio, 1964");
        assertThat(pub.fotoPerfil().credito()).isEqualTo("Foto: Fulana / Acervo pessoal");
    }

    @Test
    void camposVazios_apagam() {
        atleta.getFotoPerfil().setLegenda("antiga");
        service.atualizarLegendaFoto("a1", false, new LegendaCreditoDTO("", " ")).block();
        assertThat(atleta.getFotoPerfil().getLegenda()).isNull();
        assertThat(atleta.getFotoPerfil().getCredito()).isNull();
    }

    @Test
    void semFotoDeDestaque_recusa() {
        assertThatThrownBy(() -> service.atualizarLegendaFoto("a1", true,
                new LegendaCreditoDTO("x", "y")).block())
                .isInstanceOf(IllegalArgumentException.class);
    }
}
