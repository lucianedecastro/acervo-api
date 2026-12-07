package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.MarcoPioneiroDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.MarcoPioneiroFormDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.MarcoPioneiro;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.MarcoPioneiroRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MarcoPioneiroServiceTest {

    MarcoPioneiroRepository marcos = mock(MarcoPioneiroRepository.class);
    AtletaRepository atletas = mock(AtletaRepository.class);
    ItemAcervoRepository itens = mock(ItemAcervoRepository.class);
    MarcoPioneiroService service;

    @BeforeEach
    void setUp() {
        when(atletas.findById(any(String.class))).thenReturn(Mono.empty());
        when(marcos.save(any(MarcoPioneiro.class))).thenAnswer(i -> Mono.just(i.getArgument(0)));
        service = new MarcoPioneiroService(marcos, atletas, itens, null);
    }

    private static Atleta atleta(String id, String statusAtleta) {
        Atleta a = new Atleta();
        a.setId(id);
        a.setNome("Atleta " + id);
        a.setSlug("atleta-" + id);
        a.setStatusAtleta(statusAtleta);
        return a;
    }

    private static MarcoPioneiro marco(String id, int ano, String atletaId) {
        MarcoPioneiro m = new MarcoPioneiro();
        m.setId(id);
        m.setTitulo("Marco " + id);
        m.setAno(ano);
        m.setAtletaId(atletaId);
        m.setStatus(MarcoPioneiro.Status.PUBLICADO);
        return m;
    }

    @Test
    void linhaDoTempo_ocultaMarcosDeAtletaNaoPublicavelEMantemOrdem() {
        when(marcos.findByStatusOrderByAnoAsc(MarcoPioneiro.Status.PUBLICADO))
                .thenReturn(Flux.just(marco("m1", 1932, "a1"), marco("m2", 1950, "a2"), marco("m3", 1996, "a3")));
        when(atletas.findById("a1")).thenReturn(Mono.just(atleta("a1", "ATIVO")));
        when(atletas.findById("a2")).thenReturn(Mono.just(atleta("a2", AtletaService.STATUS_PENDENTE_APROVACAO)));
        when(atletas.findById("a3")).thenReturn(Mono.just(atleta("a3", "ATIVO")));

        List<MarcoPioneiroDTO> lista = service.listarPublicados(null, null).collectList().block();

        assertThat(lista).extracting(MarcoPioneiroDTO::id).containsExactly("m1", "m3");
        assertThat(lista.get(0).atleta().slug()).isEqualTo("atleta-a1");
    }

    @Test
    void detalhe_soTrazItensPublicos() {
        MarcoPioneiro m = marco("m1", 1932, "a1");
        m.setItensAcervoIds(List.of("i1", "i2"));
        when(marcos.findById("m1")).thenReturn(Mono.just(m));
        when(atletas.findById("a1")).thenReturn(Mono.just(atleta("a1", "ATIVO")));
        ItemAcervo pub = new ItemAcervo();
        pub.setId("i1");
        pub.setStatus(StatusItemAcervo.MEMORIAL);
        ItemAcervo rascunho = new ItemAcervo();
        rascunho.setId("i2");
        rascunho.setStatus(StatusItemAcervo.RASCUNHO);
        when(itens.findAllById(List.of("i1", "i2"))).thenReturn(Flux.just(pub, rascunho));

        MarcoPioneiroDTO dto = service.buscarPublicado("m1").block();

        assertThat(dto.itens()).extracting(i -> i.id()).containsExactly("i1");
    }

    @Test
    void detalhe_deRascunhoNaoAparece() {
        MarcoPioneiro m = marco("m1", 1932, "a1");
        m.setStatus(MarcoPioneiro.Status.RASCUNHO);
        when(marcos.findById("m1")).thenReturn(Mono.just(m));

        assertThat(service.buscarPublicado("m1").blockOptional()).isEmpty();
    }

    @Test
    void criar_exigeAtletaExistenteENasceRascunho() {
        MarcoPioneiroFormDTO semAtleta = new MarcoPioneiroFormDTO("T", null, 1932, null, "x",
                null, null, null, null, null, null, null);
        assertThatThrownBy(() -> service.criar(semAtleta).block())
                .isInstanceOf(IllegalArgumentException.class);

        when(atletas.findById("a1")).thenReturn(Mono.just(atleta("a1", "ATIVO")));
        MarcoPioneiroFormDTO ok = new MarcoPioneiroFormDTO(" Primeira brasileira nos Jogos ", "<p>x</p>", 1932,
                "Julho de 1932", "a1", null, null, null, null, null, null, null);
        MarcoPioneiroDTO criado = service.criar(ok).block();

        assertThat(criado.titulo()).isEqualTo("Primeira brasileira nos Jogos");
        assertThat(criado.status()).isEqualTo(MarcoPioneiro.Status.RASCUNHO);
        assertThat(criado.atleta().id()).isEqualTo("a1");
    }
}
