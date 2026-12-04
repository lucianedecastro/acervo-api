package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.DecisaoAutorizacaoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.DeclaracaoPresencaDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.DeclaracaoPresencaDTO.PessoaDeclarada;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.PessoaNaImagem;
import br.com.acervodaatletabrasileira.acervoapi.model.PresencaImagem;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusAutorizacaoImagem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class AutorizacaoImagemTest {

    private static ItemAcervo item(PresencaImagem presenca, PessoaDeclarada... pessoas) {
        ItemAcervo item = new ItemAcervo();
        AutorizacaoImagemService.aplicarDeclaracao(item,
                new DeclaracaoPresencaDTO(presenca, List.of(pessoas)), Map.of("a2", "Aída dos Santos"));
        return item;
    }

    private static PessoaDeclarada pessoa(String nome) {
        return new PessoaDeclarada(null, nome, null, true);
    }

    @Test
    void usoComercial_reconheceVariacoesDoTexto() {
        assertThat(AutorizacaoImagemService.usoComercial("USO_COMERCIAL")).isTrue();
        assertThat(AutorizacaoImagemService.usoComercial("Comercial")).isTrue();
        assertThat(AutorizacaoImagemService.usoComercial("Publicidade")).isTrue();
        assertThat(AutorizacaoImagemService.usoComercial("USO_EDITORIAL")).isFalse();
        assertThat(AutorizacaoImagemService.usoComercial("Educação")).isFalse();
        assertThat(AutorizacaoImagemService.usoComercial(null)).isFalse();
    }

    @Test
    void semInformarQuemAparece_comercialBloqueado_editorialLiberado() {
        ItemAcervo item = new ItemAcervo();
        assertThat(AutorizacaoImagemService.motivoBloqueioComercial(item)).contains("quem aparece");
        assertThatThrownBy(() -> AutorizacaoImagemService.exigirAutorizacoesSeComercial(item, "USO_COMERCIAL"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("editorial");
        assertThatCode(() -> AutorizacaoImagemService.exigirAutorizacoesSeComercial(item, "USO_EDITORIAL"))
                .doesNotThrowAnyException();
    }

    @Test
    void soATitular_liberaComercial_eDescartaLista() {
        ItemAcervo item = item(PresencaImagem.SO_TITULAR, pessoa("Fulana"));
        assertThat(item.getPessoasNaImagem()).isEmpty();
        assertThat(AutorizacaoImagemService.usoComercialLiberado(item)).isTrue();
    }

    @Test
    void outrasIdentificadas_exigeListaENomes() {
        assertThatThrownBy(() -> item(PresencaImagem.OUTRAS_IDENTIFICADAS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> item(PresencaImagem.OUTRAS_IDENTIFICADAS, pessoa(" ")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void atletaCadastrada_semNome_usaNomeDoCadastro() {
        ItemAcervo item = item(PresencaImagem.OUTRAS_IDENTIFICADAS, new PessoaDeclarada(null, null, "a2", true));
        assertThat(item.getPessoasNaImagem().get(0).getNome()).isEqualTo("Aída dos Santos");
        assertThat(item.getPessoasNaImagem().get(0).getAtletaId()).isEqualTo("a2");
    }

    @Test
    void comercialSoComTodasAutorizadas() {
        ItemAcervo item = item(PresencaImagem.OUTRAS_IDENTIFICADAS, pessoa("Ana"), pessoa("Bia"));
        assertThat(AutorizacaoImagemService.motivoBloqueioComercial(item)).contains("2 pessoas");

        item.getPessoasNaImagem().get(0).setStatus(StatusAutorizacaoImagem.AUTORIZADA);
        assertThat(AutorizacaoImagemService.motivoBloqueioComercial(item)).contains("1 pessoa");

        item.getPessoasNaImagem().get(1).setStatus(StatusAutorizacaoImagem.AUTORIZADA);
        assertThat(AutorizacaoImagemService.usoComercialLiberado(item)).isTrue();

        item.getPessoasNaImagem().get(1).setStatus(StatusAutorizacaoImagem.REVOGADA);
        assertThat(AutorizacaoImagemService.usoComercialLiberado(item)).isFalse();
    }

    @Test
    void pessoaNaoIdentificada_mantemItemSoEditorial() {
        ItemAcervo item = item(PresencaImagem.NAO_IDENTIFICADAS, new PessoaDeclarada(null, "qualquer", null, false));
        PessoaNaImagem p = item.getPessoasNaImagem().get(0);
        assertThat(p.getNome()).isEqualTo(AutorizacaoImagemService.NAO_IDENTIFICADA);
        p.setStatus(StatusAutorizacaoImagem.AUTORIZADA);
        assertThat(AutorizacaoImagemService.motivoBloqueioComercial(item)).contains("não identificadas");
        assertThat(item(PresencaImagem.NAO_IDENTIFICADAS).getPessoasNaImagem()).isEmpty();
        assertThat(AutorizacaoImagemService.usoComercialLiberado(item(PresencaImagem.NAO_IDENTIFICADAS))).isFalse();
    }

    @Test
    void redeclarar_mantemAutorizacaoDaMesmaPessoa_eNovaPessoaComecaPendente() {
        ItemAcervo item = item(PresencaImagem.OUTRAS_IDENTIFICADAS, pessoa("Ana"));
        PessoaNaImagem ana = item.getPessoasNaImagem().get(0);
        ana.setStatus(StatusAutorizacaoImagem.AUTORIZADA);
        ana.setTermoArquivoId("arq");

        AutorizacaoImagemService.aplicarDeclaracao(item, new DeclaracaoPresencaDTO(PresencaImagem.COLETIVA,
                List.of(new PessoaDeclarada(ana.getId(), "ana", null, true), pessoa("Bia"))), Map.of());

        assertThat(item.getPessoasNaImagem()).hasSize(2);
        assertThat(item.getPessoasNaImagem().get(0).getStatus()).isEqualTo(StatusAutorizacaoImagem.AUTORIZADA);
        assertThat(item.getPessoasNaImagem().get(1).getStatus()).isEqualTo(StatusAutorizacaoImagem.PENDENTE);

        // Trocou o nome: é outra pessoa, a autorização não passa adiante.
        AutorizacaoImagemService.aplicarDeclaracao(item, new DeclaracaoPresencaDTO(PresencaImagem.COLETIVA,
                List.of(new PessoaDeclarada(ana.getId(), "Carla", null, true))), Map.of());
        assertThat(item.getPessoasNaImagem().get(0).getStatus()).isEqualTo(StatusAutorizacaoImagem.PENDENTE);
    }

    @Test
    void decisao_autorizarExigeTermoETipo_recusarExigeMotivo_revogarSoAutorizada() {
        PessoaNaImagem p = new PessoaNaImagem();
        p.setNome("Ana");
        DecisaoAutorizacaoDTO autorizar = new DecisaoAutorizacaoDTO(
                DecisaoAutorizacaoDTO.Decisao.AUTORIZADA, Atleta.TipoAssinaturaContrato.GOV_BR, null, null);

        assertThatThrownBy(() -> AutorizacaoImagemService.aplicarDecisao(p, autorizar, "adm"))
                .isInstanceOf(IllegalStateException.class);
        p.setTermoArquivoId("arq");
        assertThatThrownBy(() -> AutorizacaoImagemService.aplicarDecisao(p,
                new DecisaoAutorizacaoDTO(DecisaoAutorizacaoDTO.Decisao.AUTORIZADA, null, null, null), "adm"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AutorizacaoImagemService.aplicarDecisao(p,
                new DecisaoAutorizacaoDTO(DecisaoAutorizacaoDTO.Decisao.REVOGADA, null, null, null), "adm"))
                .isInstanceOf(IllegalStateException.class);

        AutorizacaoImagemService.aplicarDecisao(p, autorizar, "adm");
        assertThat(p.getStatus()).isEqualTo(StatusAutorizacaoImagem.AUTORIZADA);
        assertThat(p.getAssinadoPor()).isEqualTo("Ana");

        assertThatThrownBy(() -> AutorizacaoImagemService.aplicarDecisao(p,
                new DecisaoAutorizacaoDTO(DecisaoAutorizacaoDTO.Decisao.RECUSADA, null, null, " "), "adm"))
                .isInstanceOf(IllegalArgumentException.class);

        AutorizacaoImagemService.aplicarDecisao(p,
                new DecisaoAutorizacaoDTO(DecisaoAutorizacaoDTO.Decisao.REVOGADA, null, null, null), "adm");
        assertThat(p.getStatus()).isEqualTo(StatusAutorizacaoImagem.REVOGADA);
        assertThat(p.getMotivo()).isNotBlank();
    }
}
