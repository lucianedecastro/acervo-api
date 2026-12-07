package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.ModalidadeDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.ModalidadePublicaDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.Modalidade;
import br.com.acervodaatletabrasileira.acervoapi.repository.ModalidadeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Legenda e crédito da foto de destaque da modalidade. */
class LegendaCreditoModalidadeTest {

    ModalidadeRepository repo = mock(ModalidadeRepository.class);
    ModalidadeService service;
    Modalidade modalidade;

    @BeforeEach
    void setUp() {
        when(repo.save(any(Modalidade.class))).thenAnswer(i -> Mono.just(i.getArgument(0)));
        service = new ModalidadeService(repo, mock(CloudinaryService.class));
        modalidade = new Modalidade();
        modalidade.setId("m1");
        modalidade.setNome("Natação");
        modalidade.setLegendaFotoDestaque("antiga");
        modalidade.setCreditoFotoDestaque("antigo");
        when(repo.findById("m1")).thenReturn(Mono.just(modalidade));
    }

    private ModalidadeDTO dto(String legenda, String credito) {
        return new ModalidadeDTO(null, null, null, null, null, null, legenda, credito);
    }

    @Test
    void salvaLegendaECredito_eSaemNaApiPublica() {
        service.update("m1", dto(" Equipe em 1963 ", " Foto: Fulana / Acervo X ")).block();

        assertThat(modalidade.getLegendaFotoDestaque()).isEqualTo("Equipe em 1963");
        assertThat(modalidade.getCreditoFotoDestaque()).isEqualTo("Foto: Fulana / Acervo X");

        ModalidadePublicaDTO pub = ModalidadePublicaDTO.fromModel(modalidade);
        assertThat(pub.legendaFotoDestaque()).isEqualTo("Equipe em 1963");
        assertThat(pub.creditoFotoDestaque()).isEqualTo("Foto: Fulana / Acervo X");
    }

    @Test
    void campoVazioApaga_campoAusenteMantem() {
        service.update("m1", dto("", null)).block();
        assertThat(modalidade.getLegendaFotoDestaque()).isNull();
        assertThat(modalidade.getCreditoFotoDestaque()).isEqualTo("antigo");
    }

    @Test
    void criacaoSalvaLegendaECredito() {
        Modalidade nova = service.create(new ModalidadeDTO("Surfe", null, null, true, null, null, "Legenda", "Crédito")).block();
        assertThat(nova.getLegendaFotoDestaque()).isEqualTo("Legenda");
        assertThat(nova.getCreditoFotoDestaque()).isEqualTo("Crédito");
    }
}
