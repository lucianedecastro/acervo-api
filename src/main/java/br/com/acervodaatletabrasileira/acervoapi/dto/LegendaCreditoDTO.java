package br.com.acervodaatletabrasileira.acervoapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Size;

/**
 * Legenda e crédito de uma imagem do acervo.
 *
 * - legenda: o que a imagem mostra (quem, onde, quando).
 * - credito: autoria e/ou acervo de origem (ex.: "Foto: Fulana / Acervo pessoal").
 * - publicId: só para imagens de itens do acervo, que têm várias fotos;
 *   identifica qual foto do item recebe a legenda.
 *
 * Campos vazios apagam o valor salvo.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LegendaCreditoDTO(
        String publicId,
        @Size(max = 600, message = "A legenda pode ter até 600 caracteres") String legenda,
        @Size(max = 300, message = "O crédito pode ter até 300 caracteres") String credito
) {
    public String legendaLimpa() {
        return limpar(legenda);
    }

    public String creditoLimpo() {
        return limpar(credito);
    }

    private static String limpar(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
