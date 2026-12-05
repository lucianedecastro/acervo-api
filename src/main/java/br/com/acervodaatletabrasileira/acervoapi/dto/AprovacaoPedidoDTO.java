package br.com.acervodaatletabrasileira.acervoapi.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/** Curadoria aprova o pedido definindo o valor e, se houver, o prazo de uso. */
public record AprovacaoPedidoDTO(
        @NotNull @DecimalMin(value = "5.00", message = "O valor mínimo de uma cobrança no Asaas é R$ 5,00") BigDecimal valor,
        @Positive Integer prazoMeses
) {}
