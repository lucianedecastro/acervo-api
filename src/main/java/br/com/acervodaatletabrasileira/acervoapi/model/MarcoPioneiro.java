package br.com.acervodaatletabrasileira.acervoapi.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Um marco pioneiro: "a primeira vez" de uma atleta do acervo.
 *
 * O protagonista é o marco, não a fama de quem o fez: a seção Pioneiras
 * é uma linha do tempo em ordem cronológica, nunca um ranking.
 * Toda pioneira é uma atleta do acervo (atletaId obrigatório);
 * a mesma atleta pode ter vários marcos.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "marcos_pioneiros")
public class MarcoPioneiro {

    @Id
    private String id;

    /** Ex.: "Primeira brasileira a disputar uma Olimpíada" */
    private String titulo;

    /** Contexto histórico do marco (HTML do editor de texto) */
    private String descricao;

    /** Ano do marco — ordena a linha do tempo */
    private Integer ano;

    /** Data livre, no padrão do acervo (ex.: "Julho de 1932") */
    private String dataTexto;

    private String atletaId;
    private String modalidadeId;

    /** Itens do acervo que documentam o marco */
    private List<String> itensAcervoIds = new ArrayList<>();

    private String fontePesquisa;
    private String linkFontePesquisa;

    /** Imagem própria do marco; sem ela, usa-se a foto da atleta */
    private FotoPerfilAtleta imagem;

    /** Legenda e crédito da imagem própria do marco (ficam mesmo se a imagem for trocada) */
    private String legendaImagem;
    private String creditoImagem;

    private Status status = Status.RASCUNHO;

    private Instant criadoEm;
    private Instant atualizadoEm;

    public enum Status {
        RASCUNHO,
        PUBLICADO
    }
}
