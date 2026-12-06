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

    /** Usos que a pessoa autorizou, conferidos no termo. Vazio em autorizações antigas = todos. */
    private java.util.List<UsoAutorizadoImagem> usosAutorizados;
    /** A pessoa quer entrar no rateio das licenças pagas deste item (pagamento dividido: fase futura). */
    private Boolean aceitaRateio;

    /** Autorizou este uso (níveis cumulativos: COMERCIAL inclui EDITORIAL e PESQUISA). */
    public boolean autoriza(UsoAutorizadoImagem uso) {
        if (statusEfetivo() != StatusAutorizacaoImagem.AUTORIZADA) return false;
        if (usosAutorizados == null || usosAutorizados.isEmpty()) return true;
        return usosAutorizados.stream().anyMatch(u -> u.ordinal() >= uso.ordinal());
    }

    /** Nível mais alto autorizado, ou null se não autorizou. */
    public UsoAutorizadoImagem nivelAutorizado() {
        if (statusEfetivo() != StatusAutorizacaoImagem.AUTORIZADA) return null;
        if (usosAutorizados == null || usosAutorizados.isEmpty()) return UsoAutorizadoImagem.COMERCIAL;
        return usosAutorizados.stream().max(java.util.Comparator.naturalOrder()).orElse(null);
    }

    public boolean estaIdentificada() {
        return !Boolean.FALSE.equals(identificada);
    }

    public StatusAutorizacaoImagem statusEfetivo() {
        return status == null ? StatusAutorizacaoImagem.PENDENTE : status;
    }
}
