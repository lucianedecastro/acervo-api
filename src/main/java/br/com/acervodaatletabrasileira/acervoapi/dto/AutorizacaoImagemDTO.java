package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.PessoaNaImagem;
import br.com.acervodaatletabrasileira.acervoapi.model.PresencaImagem;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusAutorizacaoImagem;
import br.com.acervodaatletabrasileira.acervoapi.service.AutorizacaoImagemService;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Um item para licenciamento e as autorizações das outras pessoas que aparecem nele. */
public record AutorizacaoImagemDTO(
        String itemId,
        String titulo,
        String fotoUrl,
        List<String> atletasIds,
        PresencaImagem presencaImagem,
        List<Pessoa> pessoas,
        /** Pode ser licenciado para uso comercial (publicidade, produto). */
        boolean usoComercialLiberado,
        /** Por que o uso comercial está bloqueado (null quando liberado). */
        String motivoBloqueio,
        int aguardandoValidacao
) {

    public record Pessoa(
            String id,
            String nome,
            String atletaId,
            /** A pessoa tem cadastro na plataforma. */
            boolean atletaCadastrada,
            boolean identificada,
            StatusAutorizacaoImagem status,
            boolean temTermo,
            Atleta.ConferenciaAssinatura conferencia,
            Instant termoEnviadoEm,
            String termoEnviadoPor,
            Atleta.TipoAssinaturaContrato tipoAssinatura,
            String assinadoPor,
            String decididoPor,
            Instant decididoEm,
            String motivo
    ) {
        static Pessoa fromModel(PessoaNaImagem p, Set<String> atletasExistentes) {
            return new Pessoa(p.getId(), p.getNome(), p.getAtletaId(),
                    p.getAtletaId() != null && atletasExistentes.contains(p.getAtletaId()),
                    p.estaIdentificada(), p.statusEfetivo(), p.getTermoArquivoId() != null,
                    p.getConferencia(), p.getTermoEnviadoEm(), p.getTermoEnviadoPor(),
                    p.getTipoAssinatura(), p.getAssinadoPor(), p.getDecididoPor(), p.getDecididoEm(), p.getMotivo());
        }
    }

    public static AutorizacaoImagemDTO fromModel(ItemAcervo item, Set<String> atletasExistentes) {
        List<PessoaNaImagem> pessoas = item.getPessoasNaImagem() == null ? List.of() : item.getPessoasNaImagem();
        String foto = item.getFotos() == null ? null : item.getFotos().stream()
                .sorted((a, b) -> Boolean.compare(b.isDestaque(), a.isDestaque()))
                .map(f -> f.getUrlVisualizacao())
                .filter(u -> u != null && !u.isBlank())
                .findFirst().orElse(null);
        return new AutorizacaoImagemDTO(
                item.getId(), item.getTitulo(), foto,
                item.getAtletasIds() == null ? List.of() : item.getAtletasIds(),
                item.getPresencaImagem(),
                pessoas.stream().map(p -> Pessoa.fromModel(p, atletasExistentes)).toList(),
                AutorizacaoImagemService.usoComercialLiberado(item),
                AutorizacaoImagemService.motivoBloqueioComercial(item),
                (int) pessoas.stream().filter(p -> p.statusEfetivo() == StatusAutorizacaoImagem.AGUARDANDO_VALIDACAO).count()
        );
    }
}
