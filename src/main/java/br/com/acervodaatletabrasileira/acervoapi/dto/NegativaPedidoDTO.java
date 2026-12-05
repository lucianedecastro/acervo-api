package br.com.acervodaatletabrasileira.acervoapi.dto;

import jakarta.validation.constraints.Size;

/** Motivo opcional, enviado com cuidado a quem pediu. */
public record NegativaPedidoDTO(@Size(max = 1000) String motivo) {}
