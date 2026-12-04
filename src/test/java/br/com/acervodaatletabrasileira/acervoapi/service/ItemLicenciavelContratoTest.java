package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Contrato só é exigido para oferecer item para licenciamento, nunca para memorial/consulta. */
class ItemLicenciavelContratoTest {

    AtletaRepository atletas = mock(AtletaRepository.class);
    ItemAcervoService service = new ItemAcervoService(mock(ItemAcervoRepository.class), atletas, null, null, null, null);

    private static Atleta atleta(String id, Atleta.StatusContrato status) {
        Atleta a = new Atleta();
        a.setId(id);
        a.setNome("Atleta " + id);
        a.setStatusContrato(status);
        return a;
    }

    private static ItemAcervo item(StatusItemAcervo status, Boolean disponivel, Boolean dominioPublico) {
        ItemAcervo i = new ItemAcervo();
        i.setStatus(status);
        i.setDisponivelParaLicenciamento(disponivel);
        i.setDominioPublico(dominioPublico);
        i.setAtletasIds(List.of("a1", "a2"));
        return i;
    }

    @Test
    void itemSoParaConsultaOuMemorial_naoDependeDeContrato() {
        for (StatusItemAcervo s : List.of(StatusItemAcervo.PUBLICADO, StatusItemAcervo.MEMORIAL, StatusItemAcervo.RASCUNHO)) {
            ItemAcervo i = item(s, false, false);
            assertThat(service.exigirContratoSeLicenciavel(i).block()).isSameAs(i);
        }
        verifyNoInteractions(atletas);
    }

    @Test
    void itemParaLicenciamento_semContratoValidado_eRecusadoNomeandoAAtleta() {
        when(atletas.findAllById(any(Iterable.class))).thenReturn(Flux.just(
                atleta("a1", Atleta.StatusContrato.VALIDADO),
                atleta("a2", Atleta.StatusContrato.AGUARDANDO_VALIDACAO)));

        assertThatThrownBy(() -> service.exigirContratoSeLicenciavel(
                item(StatusItemAcervo.DISPONIVEL_LICENCIAMENTO, true, false)).block())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Atleta a2")
                .hasMessageNotContaining("Atleta a1");
    }

    @Test
    void itemParaLicenciamento_comTodasValidadas_passa() {
        when(atletas.findAllById(any(Iterable.class))).thenReturn(Flux.just(
                atleta("a1", Atleta.StatusContrato.VALIDADO), atleta("a2", Atleta.StatusContrato.VALIDADO)));
        ItemAcervo i = item(StatusItemAcervo.PUBLICADO, true, false);
        assertThat(service.exigirContratoSeLicenciavel(i).block()).isSameAs(i);
    }

    @Test
    void dominioPublico_naoDependeDeContrato() {
        ItemAcervo i = item(StatusItemAcervo.DISPONIVEL_LICENCIAMENTO, true, true);
        assertThat(service.exigirContratoSeLicenciavel(i).block()).isSameAs(i);
        verifyNoInteractions(atletas);
    }
}
