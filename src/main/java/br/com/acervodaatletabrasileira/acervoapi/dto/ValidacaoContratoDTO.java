package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Decisão da curadoria sobre o contrato enviado.
 * VALIDADO exige o tipo de assinatura e quem assinou; RECUSADO exige o motivo.
 */
public record ValidacaoContratoDTO(
        @NotNull(message = "Informe se o contrato foi validado ou recusado")
        Decisao decisao,
        Atleta.TipoAssinaturaContrato tipoAssinatura,
        Atleta.SignatarioContrato signatario,
        @Size(max = 200) String nomeSignatario,
        @Size(max = 200) String vinculoSignatario,
        @Size(max = 1000) String motivo
) {
    public enum Decisao { VALIDADO, RECUSADO }
}
