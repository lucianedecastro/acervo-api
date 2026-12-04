package br.com.acervodaatletabrasileira.acervoapi.controller;

import br.com.acervodaatletabrasileira.acervoapi.dto.AtualizarRepasseAtletaDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.RepasseAtletaDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ConfiguracaoFiscalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConfiguracaoFiscalExcecoesTest {

    AtletaRepository atletas = mock(AtletaRepository.class);
    ConfiguracaoFiscalController controller;

    @BeforeEach
    void setUp() {
        controller = new ConfiguracaoFiscalController(mock(ConfiguracaoFiscalRepository.class), atletas);
        when(atletas.save(any(Atleta.class))).thenAnswer(i -> Mono.just(i.getArgument(0)));
    }

    private static Atleta atleta(String id, String nome, String percentual) {
        Atleta a = new Atleta();
        a.setId(id);
        a.setNome(nome);
        a.setPercentualRepasse(percentual == null ? null : new BigDecimal(percentual));
        return a;
    }

    @Test
    void definirGuardaEmPontosPercentuaisEDevolveFracao() {
        Atleta marta = atleta("a1", "Marta", null);
        when(atletas.findById("a1")).thenReturn(Mono.just(marta));

        RepasseAtletaDTO dto = controller.definirExcecao("a1", new AtualizarRepasseAtletaDTO(new BigDecimal("0.9"))).block();

        // LicenciamentoService divide por 100: 90 = 90%.
        assertThat(marta.getPercentualRepasse()).isEqualByComparingTo("90");
        assertThat(dto.percentualRepasseAtleta()).isEqualByComparingTo("0.9");
    }

    @Test
    void removerVoltaParaARegraGlobal() {
        Atleta marta = atleta("a1", "Marta", "90");
        when(atletas.findById("a1")).thenReturn(Mono.just(marta));

        controller.removerExcecao("a1").block();

        assertThat(marta.getPercentualRepasse()).isNull();
    }

    @Test
    void listarTrazSoQuemTemDivisaoPropriaEmOrdemAlfabetica() {
        when(atletas.findAll()).thenReturn(Flux.just(
                atleta("a1", "Marta", "90"),
                atleta("a2", "Aída", null),
                atleta("a3", "Formiga", "88")
        ));

        List<RepasseAtletaDTO> lista = controller.listarExcecoes().collectList().block();

        assertThat(lista).extracting(RepasseAtletaDTO::nome).containsExactly("Formiga", "Marta");
    }
}
