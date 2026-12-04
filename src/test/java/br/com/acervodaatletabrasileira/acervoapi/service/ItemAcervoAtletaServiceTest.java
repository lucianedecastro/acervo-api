package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.ItemAcervoCreateDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.FotoAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.TipoItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ItemAcervoAtletaServiceTest {

    ItemAcervoRepository repository = mock(ItemAcervoRepository.class);
    ItemAcervoService service;

    @BeforeEach
    void setUp() {
        when(repository.save(any(ItemAcervo.class))).thenAnswer(i -> Mono.just(i.getArgument(0)));
        service = new ItemAcervoService(repository, null, null, null, null, null);
    }

    private static ItemAcervoCreateDTO dto(List<String> atletas, StatusItemAcervo status) {
        return new ItemAcervoCreateDTO("Final de 1998", "desc", "SP", "1998", null, null, null, null, null,
                TipoItemAcervo.values()[0], status, null, false, null, null, "mod-1", atletas, null, "curadora");
    }

    private ItemAcervo item(String titular, StatusItemAcervo status, boolean comFoto) {
        ItemAcervo item = new ItemAcervo();
        item.setId("item-1");
        item.setAtletasIds(new ArrayList<>(List.of(titular)));
        item.setStatus(status);
        item.setFotos(comFoto ? new ArrayList<>(List.of(new FotoAcervo())) : new ArrayList<>());
        when(repository.findById("item-1")).thenReturn(Mono.just(item));
        return item;
    }

    @Test
    void criar_ignoraStatusEAtletasEnviados_eFicaRascunhoDaPropriaAtleta() {
        ItemAcervo salvo = service.criarPelaAtleta(dto(List.of("outra"), StatusItemAcervo.PUBLICADO), "eu").block();

        assertThat(salvo.getStatus()).isEqualTo(StatusItemAcervo.RASCUNHO);
        assertThat(salvo.getAtletasIds()).containsExactly("eu");
        assertThat(salvo.getCuradorResponsavel()).isNull();
    }

    @Test
    void naoMexeEmItemDeOutraAtleta() {
        item("outra", StatusItemAcervo.RASCUNHO, true);

        assertThatThrownBy(() -> service.enviarParaCuradoria("item-1", "eu").block())
                .isInstanceOf(IllegalArgumentException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void enviar_semImagem_recusa() {
        item("eu", StatusItemAcervo.RASCUNHO, false);

        assertThatThrownBy(() -> service.enviarParaCuradoria("item-1", "eu").block())
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void enviar_passaParaAnalise() {
        item("eu", StatusItemAcervo.RASCUNHO, true);

        ItemAcervo salvo = service.enviarParaCuradoria("item-1", "eu").block();

        assertThat(salvo.getStatus()).isEqualTo(StatusItemAcervo.EM_ANALISE_JURIDICA);
    }

    @Test
    void depoisDeEnviado_naoEdita() {
        item("eu", StatusItemAcervo.EM_ANALISE_JURIDICA, true);

        assertThatThrownBy(() -> service.atualizarPelaAtleta("item-1", dto(List.of("eu"), null), "eu").block())
                .isInstanceOf(IllegalStateException.class);
    }
}
