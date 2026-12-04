package br.com.acervodaatletabrasileira.acervoapi.dto;

import jakarta.validation.constraints.NotNull;

public record ConfiguracaoJuridicaDTO(
        @NotNull Boolean exigirContratoParaExibicao
) {}
