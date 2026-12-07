package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.FotoPerfilAtleta;

/**
 * Foto pública (perfil, destaque, imagem de marco) com a legenda
 * e o crédito que acompanham a imagem no site.
 */
public record FotoPerfilPublicaDTO(
        String publicId,
        String url,
        String legenda,
        String credito
) {
    public static FotoPerfilPublicaDTO de(FotoPerfilAtleta foto) {
        if (foto == null) return null;
        return new FotoPerfilPublicaDTO(foto.getPublicId(), foto.getUrl(), foto.getLegenda(), foto.getCredito());
    }
}
