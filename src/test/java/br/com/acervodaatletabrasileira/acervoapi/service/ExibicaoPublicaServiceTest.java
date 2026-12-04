package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.ItemAcervoResponseDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.ConfiguracaoJuridica;
import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ConfiguracaoJuridicaRepository;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ExibicaoPublicaServiceTest {

    ConfiguracaoJuridicaRepository config = mock(ConfiguracaoJuridicaRepository.class);
    AtletaRepository atletas = mock(AtletaRepository.class);
    ExibicaoPublicaService service = new ExibicaoPublicaService(config, atletas);

    private void exigir(boolean exige) {
        ConfiguracaoJuridica c = ConfiguracaoJuridica.padrao();
        c.setExigirContratoParaExibicao(exige);
        when(config.findById(any(String.class))).thenReturn(Mono.just(c));
    }

    private static Atleta atleta(String id, Atleta.StatusContrato status) {
        Atleta a = new Atleta();
        a.setId(id);
        a.setStatusContrato(status);
        return a;
    }

    private static ItemAcervoResponseDTO item(Boolean dominioPublico, List<String> atletasIds) {
        ItemAcervo i = new ItemAcervo();
        i.setDominioPublico(dominioPublico);
        i.setAtletasIds(atletasIds);
        return ItemAcervoResponseDTO.fromModel(i);
    }

    @Test
    void semConfiguracaoSalva_naoExige() {
        when(config.findById(any(String.class))).thenReturn(Mono.empty());
        assertThat(service.exigeContrato().block()).isFalse();
        assertThat(service.filtroAtleta().block().test(atleta("1", null))).isTrue();
        assertThat(service.filtroItem().block().test(item(false, List.of("1")))).isTrue();
        verifyNoInteractions(atletas);
    }

    @Test
    void exigenciaLigada_filtraAtletasPeloContratoValidado() {
        exigir(true);
        Predicate<Atleta> filtro = service.filtroAtleta().block();
        assertThat(filtro.test(atleta("1", Atleta.StatusContrato.VALIDADO))).isTrue();
        assertThat(filtro.test(atleta("2", Atleta.StatusContrato.AGUARDANDO_VALIDACAO))).isFalse();
        assertThat(filtro.test(atleta("3", null))).isFalse();

        Atleta rejeitada = atleta("4", Atleta.StatusContrato.VALIDADO);
        rejeitada.setStatusVerificacao(Atleta.StatusVerificacao.REJEITADO);
        assertThat(filtro.test(rejeitada)).isFalse();
    }

    @Test
    void exigenciaLigada_itemPrecisaDeTodasAsAtletasValidadas() {
        exigir(true);
        when(atletas.findAll()).thenReturn(Flux.just(
                atleta("ok", Atleta.StatusContrato.VALIDADO),
                atleta("pendente", Atleta.StatusContrato.AGUARDANDO_VALIDACAO)));

        Predicate<ItemAcervoResponseDTO> filtro = service.filtroItem().block();
        assertThat(filtro.test(item(false, List.of("ok")))).isTrue();
        assertThat(filtro.test(item(false, List.of("ok", "pendente")))).isFalse();
        assertThat(filtro.test(item(false, List.of("pendente")))).isFalse();
        assertThat(filtro.test(item(true, List.of("pendente")))).as("domínio público").isTrue();
        assertThat(filtro.test(item(false, null))).as("sem atleta").isTrue();
    }
}
