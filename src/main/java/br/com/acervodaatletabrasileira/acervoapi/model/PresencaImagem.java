package br.com.acervodaatletabrasileira.acervoapi.model;

/** Quem aparece no item, declarado pela titular ou pela curadoria. */
public enum PresencaImagem {
    /** Só a titular: uso comercial liberado sem outras autorizações. */
    SO_TITULAR,
    /** Outras atletas/pessoas que dá para identificar. */
    OUTRAS_IDENTIFICADAS,
    /** Há pessoas que ninguém conseguiu identificar. */
    NAO_IDENTIFICADAS,
    /** Equipe ou grupo. */
    COLETIVA
}
