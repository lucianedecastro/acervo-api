package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.LocalAtleta;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import java.util.List;

public record AtletaPublicoDTO(
        String id,
        String nome,
        String nomeSocial,
        String slug,
        List<String> modalidadesIds,
        String biografia,
        Atleta.CategoriaAtleta categoria,
        Atleta.StatusVerificacao statusVerificacao,

        /**
         * FOTO DE DESTAQUE (HERO)
         * - Novo fluxo tem prioridade
         * - Campo legado é fallback
         */
        String fotoDestaqueUrl,

        /**
         * FOTO DE PERFIL (AVATAR)
         * - Nunca é hero
         * - Usada apenas como fallback visual
         */
        FotoPerfilPublicaDTO fotoPerfil,

        /**
         * FOTO DE DESTAQUE completa (url + legenda + crédito).
         * Nula quando só existe a URL legada.
         */
        FotoPerfilPublicaDTO fotoDestaque,

        String statusAtleta,

        /** Marcada como pioneira pela curadoria */
        boolean pioneira,

        /** Cidade natal (mapa) */
        LocalAtleta naturalidade
) {

    public static AtletaPublicoDTO fromModel(Atleta atleta) {

        /* =========================
           FOTO DE PERFIL (AVATAR)
           ========================= */
        FotoPerfilPublicaDTO fotoPerfil = FotoPerfilPublicaDTO.de(atleta.getFotoPerfil());
        FotoPerfilPublicaDTO fotoDestaque = atleta.getFotoDestaque() != null
                && atleta.getFotoDestaque().getUrl() != null
                ? FotoPerfilPublicaDTO.de(atleta.getFotoDestaque())
                : null;

        /* =========================
           FOTO DE DESTAQUE (HERO)
           REGRA DEFINITIVA:
           1. Novo fluxo
           2. Legado
           ========================= */
        String fotoDestaqueUrl = atleta.getFotoDestaque() != null
                ? atleta.getFotoDestaque().getUrl()
                : atleta.getFotoDestaqueUrl();

        return new AtletaPublicoDTO(
                atleta.getId(),
                atleta.getNome(),
                atleta.getNomeSocial(),
                atleta.getSlug(),
                atleta.getModalidadesIds(),
                atleta.getBiografia(),
                atleta.getCategoria(),
                atleta.getStatusVerificacao(),
                fotoDestaqueUrl,
                fotoPerfil,
                fotoDestaque,
                atleta.getStatusAtleta(),
                Boolean.TRUE.equals(atleta.getPioneira()),
                atleta.getNaturalidade()
        );
    }
}
