package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.LocalAtleta;

import java.util.List;

/**
 * Atleta como aparece na página Mapa: só o necessário para o ponto e o cartão
 * (sem biografia, para a lista inteira carregar leve).
 */
public record AtletaMapaDTO(
        String id,
        String nome,
        String nomeSocial,
        String slug,
        List<String> modalidadesIds,
        String fotoUrl,
        boolean pioneira,
        LocalAtleta naturalidade
) {
    public static AtletaMapaDTO fromModel(Atleta atleta) {
        String foto = atleta.getFotoPerfil() != null && atleta.getFotoPerfil().getUrl() != null
                ? atleta.getFotoPerfil().getUrl()
                : atleta.getFotoDestaque() != null ? atleta.getFotoDestaque().getUrl() : atleta.getFotoDestaqueUrl();
        return new AtletaMapaDTO(
                atleta.getId(),
                atleta.getNome(),
                atleta.getNomeSocial(),
                atleta.getSlug(),
                atleta.getModalidadesIds() != null ? atleta.getModalidadesIds() : List.of(),
                foto,
                Boolean.TRUE.equals(atleta.getPioneira()),
                atleta.getNaturalidade()
        );
    }

    /** Tem cidade natal para pôr no mapa. */
    public static boolean temLugar(Atleta atleta) {
        return atleta.getNaturalidade() != null && atleta.getNaturalidade().preenchido();
    }
}
