package br.com.acervodaatletabrasileira.acervoapi.model;

/** PENDENTE → AGUARDANDO_VALIDACAO → AUTORIZADA | RECUSADA; AUTORIZADA → REVOGADA. */
public enum StatusAutorizacaoImagem {
    PENDENTE,
    AGUARDANDO_VALIDACAO,
    AUTORIZADA,
    RECUSADA,
    REVOGADA
}
