package br.com.acervodaatletabrasileira.acervoapi.dto;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.UsoAutorizadoImagem;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Decisão da curadoria sobre o termo de anuência de uma pessoa da imagem. */
public record DecisaoAutorizacaoDTO(
        @NotNull(message = "Informe a decisão") Decisao decisao,
        Atleta.TipoAssinaturaContrato tipoAssinatura,
        @Size(max = 200) String assinadoPor,
        @Size(max = 1000) String motivo,
        /** Ao autorizar: até onde a pessoa autorizou (o nível mais alto marcado no termo). */
        UsoAutorizadoImagem nivel,
        /** Ao autorizar: a pessoa quer entrar no rateio das licenças pagas. */
        Boolean aceitaRateio
) {
    /** Compatível com chamadas antigas (sem nível nem rateio). */
    public DecisaoAutorizacaoDTO(Decisao decisao, Atleta.TipoAssinaturaContrato tipoAssinatura,
                                 String assinadoPor, String motivo) {
        this(decisao, tipoAssinatura, assinadoPor, motivo, null, null);
    }

    public enum Decisao { AUTORIZADA, RECUSADA, REVOGADA }
}
