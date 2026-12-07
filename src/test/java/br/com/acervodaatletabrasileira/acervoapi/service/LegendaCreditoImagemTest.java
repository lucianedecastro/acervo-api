package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.FotoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.LegendaCreditoDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.FotoAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusBlockchain;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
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
import static org.mockito.Mockito.when;

/** Legenda e crédito por imagem dos itens do acervo. */
class LegendaCreditoImagemTest {

    ItemAcervoRepository repository = mock(ItemAcervoRepository.class);
    ItemAcervoService service;
    ItemAcervo item;

    @BeforeEach
    void setUp() {
        when(repository.save(any(ItemAcervo.class))).thenAnswer(i -> Mono.just(i.getArgument(0)));
        service = new ItemAcervoService(repository, null, null, null, null, null);

        FotoAcervo a = new FotoAcervo();
        a.setPublicId("acervo/itens/a");
        a.setAutorNomePublico("Acervo Carmen Lydia");
        FotoAcervo b = new FotoAcervo();
        b.setPublicId("acervo/itens/b");

        item = new ItemAcervo();
        item.setId("item-1");
        item.setAtletasIds(new ArrayList<>(List.of("eu")));
        item.setStatus(StatusItemAcervo.PUBLICADO);
        item.setStatusBlockchain(StatusBlockchain.REGISTRADO);
        item.setBlockchainContentHash("hash-selado");
        item.setFotos(new ArrayList<>(List.of(a, b)));
        when(repository.findById("item-1")).thenReturn(Mono.just(item));
    }

    @Test
    void curadoria_atualizaSoAFotoIndicada_eNaoMexeNoSelo() {
        FotoDTO dto = service.atualizarLegendaFoto("item-1",
                new LegendaCreditoDTO("acervo/itens/b", "  Final de 1998 ", " Foto: Fulana / Acervo pessoal ")).block();

        assertThat(dto.legenda()).isEqualTo("Final de 1998");
        assertThat(dto.autorNomePublico()).isEqualTo("Foto: Fulana / Acervo pessoal");
        assertThat(item.getFotos().get(0).getAutorNomePublico()).isEqualTo("Acervo Carmen Lydia");
        assertThat(item.getBlockchainContentHash()).isEqualTo("hash-selado");
        assertThat(item.getStatusBlockchain()).isEqualTo(StatusBlockchain.REGISTRADO);
    }

    @Test
    void camposVazios_apagamOValor() {
        service.atualizarLegendaFoto("item-1", new LegendaCreditoDTO("acervo/itens/a", "", " ")).block();

        assertThat(item.getFotos().get(0).getLegenda()).isNull();
        assertThat(item.getFotos().get(0).getAutorNomePublico()).isNull();
    }

    @Test
    void fotoInexistente_recusa() {
        assertThatThrownBy(() -> service.atualizarLegendaFoto("item-1",
                new LegendaCreditoDTO("outra", "x", "y")).block())
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void atleta_soEditaEnquantoRascunho() {
        assertThatThrownBy(() -> service.atualizarLegendaFotoPelaAtleta("item-1",
                new LegendaCreditoDTO("acervo/itens/a", "x", "y"), "eu").block())
                .isInstanceOf(IllegalStateException.class);

        item.setStatus(StatusItemAcervo.RASCUNHO);
        service.atualizarLegendaFotoPelaAtleta("item-1",
                new LegendaCreditoDTO("acervo/itens/a", "Na piscina", "Foto: minha mãe"), "eu").block();
        assertThat(item.getFotos().get(0).getLegenda()).isEqualTo("Na piscina");
    }
}
