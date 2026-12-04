package br.com.acervodaatletabrasileira.acervoapi.model;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Outra pessoa que aparece num item oferecido para licenciamento (além da titular).
 *
 * Só importa para LICENCIAR: no uso de memória e pesquisa o item segue aberto.
 * Uso comercial exige que todas as pessoas da imagem tenham autorizado
 * (termo de anuência assinado e conferido pela curadoria).
 */
@Data
@NoArgsConstructor
public class PessoaNaImagem {

    private String id;
    /** Nome como a titular conhece (ou "Pessoa não identificada"). */
    private String nome;
    /** Preenchido quando a pessoa também é atleta cadastrada na plataforma. */
    private String atletaId;
    /** false = ninguém sabe quem é; nunca pode autorizar, então o item fica só editorial. */
    private Boolean identificada;

    private StatusAutorizacaoImagem status;

    /* Termo de anuência (PDF assinado) */
    private String termoArquivoId;
    private String termoHash;
    private Atleta.ConferenciaAssinatura conferencia;
    private Instant termoEnviadoEm;
    private String termoEnviadoPor;

    /* Decisão da curadoria */
    private Atleta.TipoAssinaturaContrato tipoAssinatura;
    private String assinadoPor;
    private String decididoPor;
    private Instant decididoEm;
    /** Motivo da recusa ou da revogação. */
    private String motivo;

    public boolean estaIdentificada() {
        return !Boolean.FALSE.equals(identificada);
    }

    public StatusAutorizacaoImagem statusEfetivo() {
        return status == null ? StatusAutorizacaoImagem.PENDENTE : status;
    }
}
