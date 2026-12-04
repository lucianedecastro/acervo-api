package br.com.acervodaatletabrasileira.acervoapi.dto;

import java.util.List;

/**
 * Perfil público da atleta: dados públicos + itens do acervo visíveis ao público.
 * Os itens saem sempre como DTO (nunca a entidade), sem rascunhos nem arquivados.
 */
public record AtletaPerfilDTO(
        AtletaPublicoDTO atleta,
        List<ItemAcervoResponseDTO> itens
) {}
