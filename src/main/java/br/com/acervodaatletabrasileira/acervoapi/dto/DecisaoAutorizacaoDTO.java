package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Decisão da curadoria sobre o termo de anuência de uma pessoa da imagem. */
public record DecisaoAutorizacaoDTO(
        @NotNull(message = "Informe a decisão") Decisao decisao,
        Atleta.TipoAssinaturaContrato tipoAssinatura,
        @Size(max = 200) String assinadoPor,
        @Size(max = 1000) String motivo
) {
    public enum Decisao { AUTORIZADA, RECUSADA, REVOGADA }
}
