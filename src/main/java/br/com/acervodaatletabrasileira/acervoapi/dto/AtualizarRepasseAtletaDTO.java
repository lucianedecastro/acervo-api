package br.com.acervodaatletabrasileira.acervoapi.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Fração de 0 a 1 que a atleta recebe em cada licenciamento. */
public record AtualizarRepasseAtletaDTO(
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") BigDecimal percentualRepasseAtleta
) {}
