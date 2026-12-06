package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaAutoAtualizacaoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaFormDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaPerfilDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.LocalAtleta;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.FotografaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.UsuarioAdminRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AtletaCuradoriaServiceTest {

    AtletaRepository atletas = mock(AtletaRepository.class);
    ItemAcervoRepository itens = mock(ItemAcervoRepository.class);
    FotografaRepository fotografas = mock(FotografaRepository.class);
    UsuarioAdminRepository admins = mock(UsuarioAdminRepository.class);
    AtletaService service;

    @BeforeEach
    void setUp() {
        when(admins.findByEmail(any())).thenReturn(Mono.empty());
        when(atletas.findByEmail(any())).thenReturn(Mono.empty());
        when(fotografas.findByEmail(any())).thenReturn(Mono.empty());
        when(atletas.findBySlug(any())).thenReturn(Mono.empty());
        when(atletas.findByCpf(any())).thenReturn(Mono.empty());
        when(atletas.save(any(Atleta.class))).thenAnswer(i -> Mono.just(i.getArgument(0)));
        service = new AtletaService(atletas, itens, new BCryptPasswordEncoder(), null,
                new ContaEmailService(admins, atletas, fotografas));
    }

    private static Atleta atleta(String id, String nome, String slug) {
        Atleta a = new Atleta();
        a.setId(id);
        a.setNome(nome);
        a.setSlug(slug);
        return a;
    }

    private static AtletaFormDTO form(String nome) {
        return new AtletaFormDTO(nome, null, null, null, null, List.of(), "bio", null,
                null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null);
    }

    @Test
    void perfilPublico_soConsultaItensComStatusPublico() {
        Atleta a = atleta("a1", "Maria Lenk", "maria-lenk");
        when(atletas.findBySlug("maria-lenk")).thenReturn(Mono.just(a));
        ItemAcervo publicado = new ItemAcervo();
        publicado.setId("i1");
        publicado.setStatus(StatusItemAcervo.PUBLICADO);
        when(itens.findByAtletasIdsContainingAndStatusIn(eq("a1"), eq(StatusItemAcervo.statusPublicos())))
                .thenReturn(Flux.just(publicado));

        AtletaPerfilDTO perfil = service.getPerfilCompletoBySlug("maria-lenk").block();

        assertThat(perfil.itens()).hasSize(1);
        assertThat(perfil.itens().get(0).id()).isEqualTo("i1");
        verify(itens, never()).findByAtletasIdsContaining(any());
    }

    @Test
    void atletaRejeitadaNaoEPublicavel() {
        Atleta a = atleta("a1", "Maria", "maria");
        a.setStatusAtleta("ATIVO");
        a.setStatusVerificacao(Atleta.StatusVerificacao.REJEITADO);
        assertThat(AtletaService.isPublicavel(a)).isFalse();
    }

    @Test
    void criarPeloAdmin_slugRepetidoGanhaSufixoECamposVaziosViramNull() {
        when(atletas.findBySlug("maria-lenk")).thenReturn(Mono.just(new Atleta()));

        Atleta criada = service.create(form("Maria Lenk")).block();

        assertThat(criada.getSlug()).startsWith("maria-lenk-");
        assertThat(criada.getCpf()).isNull();
        assertThat(criada.getEmail()).isNull();
    }

    @Test
    void editarNome_naoMudaOSlug() {
        Atleta existente = atleta("a1", "Maria Lenk", "maria-lenk");
        when(atletas.findById("a1")).thenReturn(Mono.just(existente));

        Atleta salva = service.update("a1", form("Maria Emma Hulda Lenk")).block();

        assertThat(salva.getNome()).isEqualTo("Maria Emma Hulda Lenk");
        assertThat(salva.getSlug()).isEqualTo("maria-lenk");
    }

    @Test
    void definirPioneira_marcaEDesmarca() {
        Atleta a = atleta("a1", "Maria", "maria");
        when(atletas.findById("a1")).thenReturn(Mono.just(a));

        assertThat(service.definirPioneira("a1", true).block().getPioneira()).isTrue();
        assertThat(service.definirPioneira("a1", false).block().getPioneira()).isFalse();
    }

    @Test
    void editarSemInformarPioneira_mantemOValor() {
        Atleta existente = atleta("a1", "Maria", "maria");
        existente.setPioneira(true);
        when(atletas.findById("a1")).thenReturn(Mono.just(existente));

        assertThat(service.update("a1", form("Maria")).block().getPioneira()).isTrue();
    }

    @Test
    void editarPeloAdmin_naoApagaDadosFinanceirosNemContrato() {
        Atleta existente = atleta("a1", "Maria", "maria");
        existente.setChavePix("chave");
        existente.setBanco("001");
        existente.setContratoAssinado(true);
        when(atletas.findById("a1")).thenReturn(Mono.just(existente));

        Atleta salva = service.update("a1", form("Maria")).block();

        assertThat(salva.getChavePix()).isEqualTo("chave");
        assertThat(salva.getBanco()).isEqualTo("001");
        assertThat(salva.getContratoAssinado()).isTrue();
    }

    @Test
    void excluirAtletaComItensRecebe409() {
        when(atletas.findById("a1")).thenReturn(Mono.just(atleta("a1", "Maria", "maria")));
        when(itens.countByAtletasIdsContaining("a1")).thenReturn(Mono.just(2L));

        assertThatThrownBy(() -> service.deleteById("a1").block())
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409");
        verify(atletas, never()).deleteById(any(String.class));
    }

    @Test
    void autoatualizacao_naoMexeEmIdentidadeNemStatus() {
        Atleta existente = atleta("a1", "Maria", "maria");
        existente.setCpf("12345678901");
        existente.setEmail("m@x.com");
        existente.setStatusAtleta("ATIVO");
        existente.setCategoria(Atleta.CategoriaAtleta.HISTORICA);
        when(atletas.findById("a1")).thenReturn(Mono.just(existente));

        AtletaAutoAtualizacaoDTO dto = new AtletaAutoAtualizacaoDTO("Mari", "Nova bio", List.of("m1"),
                null, null, null, "  ", null, null, null, null, null, null, null);
        Atleta salva = service.atualizarMeuPerfil("a1", dto).block();

        assertThat(salva.getBiografia()).isEqualTo("Nova bio");
        assertThat(salva.getNomeSocial()).isEqualTo("Mari");
        assertThat(salva.getDadosContato()).isNull();
        assertThat(salva.getCpf()).isEqualTo("12345678901");
        assertThat(salva.getEmail()).isEqualTo("m@x.com");
        assertThat(salva.getStatusAtleta()).isEqualTo("ATIVO");
        assertThat(salva.getCategoria()).isEqualTo(Atleta.CategoriaAtleta.HISTORICA);
    }

    @Test
    void autoAtualizacao_gravaCidadeNatalNormalizada() {
        Atleta existente = atleta("a1", "Maria", "maria");
        when(atletas.findById("a1")).thenReturn(Mono.just(existente));

        LocalAtleta natal = new LocalAtleta(" sc ", " Joinville ", 4209102, -26.3045, -48.8487);
        AtletaAutoAtualizacaoDTO dto = new AtletaAutoAtualizacaoDTO(null, "bio", null,
                null, null, null, null, null, null, null, null, null, null, natal);
        Atleta salva = service.atualizarMeuPerfil("a1", dto).block();

        assertThat(salva.getNaturalidade().getUf()).isEqualTo("SC");
        assertThat(salva.getNaturalidade().getCidade()).isEqualTo("Joinville");
        assertThat(salva.getNaturalidade().getCodigoIbge()).isEqualTo(4209102);
    }

    @Test
    void edicaoDaCuradoria_cidadeNatalNulaMantemEVaziaApaga() {
        Atleta existente = atleta("a1", "Maria", "maria");
        existente.setNaturalidade(new LocalAtleta("SC", "Lages", null, null, null));
        when(atletas.findById("a1")).thenReturn(Mono.just(existente));

        Atleta mantida = service.update("a1", form("Maria")).block();
        assertThat(mantida.getNaturalidade().getCidade()).isEqualTo("Lages");

        AtletaFormDTO apagar = new AtletaFormDTO("Maria", null, null, null, null, List.of(), "bio", null,
                null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, new LocalAtleta(null, null, null, null, null));
        Atleta apagada = service.update("a1", apagar).block();
        assertThat(apagada.getNaturalidade()).isNull();
    }
}
