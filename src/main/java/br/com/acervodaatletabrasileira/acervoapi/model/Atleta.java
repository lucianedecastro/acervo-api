package br.com.acervodaatletabrasileira.acervoapi.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Representa uma atleta vinculada ao Acervo da Mulher Brasileira no Esporte.
 *
 * IMPORTANTE:
 * - A plataforma NÃO utiliza wallets ou identidade cripto individual.
 * - A Blockchain é utilizada apenas como camada institucional de governança.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "atletas")
public class Atleta {

    @Id
    private String id;

    private String nome;
    private String nomeSocial;

    @Indexed(unique = true)
    private String slug;

    /**
     * Endereços antigos do perfil. Quando a curadoria atualiza o slug (por exemplo,
     * depois de corrigir o nome), o endereço anterior continua abrindo o perfil e o
     * site redireciona para o novo.
     */
    @Indexed
    private List<String> slugsAnteriores;

    @Indexed(unique = true)
    private String cpf;

    @Indexed(unique = true)
    private String email;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String senha;

    /**
     * Papel de segurança no sistema.
     * Atletas devem possuir ROLE_ATLETA.
     */
    private String role = "ROLE_ATLETA";

    private List<String> modalidadesIds;
    private String biografia;

    private CategoriaAtleta categoria = CategoriaAtleta.ATIVA;

    /**
     * Marcada pela curadoria como protagonista: aparece na seção Protagonistas
     * (Home e página /protagonistas). Nome do campo mantido por compatibilidade.
     */
    private Boolean pioneira = false;

    /* =====================================================
       CIDADE NATAL (MAPA)
       ===================================================== */

    /** Cidade natal. */
    private LocalAtleta naturalidade;

    /* =====================================================
       GESTÃO JURÍDICA E CONTRATUAL
       ===================================================== */

    /**
     * true só quando a curadoria VALIDOU o contrato (statusContrato = VALIDADO).
     * Mantido para compatibilidade com telas e regras antigas.
     */
    private Boolean contratoAssinado = false;
    private String linkContratoDigital;
    private String contratoGestaoHash;
    private Instant dataAssinaturaContrato;

    /** Ciclo do contrato de cessão: enviado → validado/recusado pela curadoria. */
    private StatusContrato statusContrato;
    /** public_id do PDF no storage privado (Cloudinary, type=private). */
    private String contratoArquivoId;
    private Instant contratoEnviadoEm;
    /** "ATLETA" ou e-mail do admin que enviou. */
    private String contratoEnviadoPor;
    private TipoAssinaturaContrato tipoAssinaturaContrato;
    private String contratoValidadoPor;
    private Instant contratoValidadoEm;
    private String motivoRecusaContrato;
    /** Resultado da conferência automática do PDF (apoio; não substitui o ITI). */
    private ConferenciaAssinatura conferenciaContrato;
    /** Quem assinou: a própria atleta ou o espólio / representante legal. */
    private SignatarioContrato contratoSignatario;
    private String contratoNomeSignatario;
    private String contratoVinculoSignatario;

    /** Selo do contrato validado na blockchain (hash do PDF). */
    private StatusBlockchain contratoStatusBlockchain;
    private String contratoBlockchainTxId;
    private String contratoBlockchainHashRegistrado;
    private String contratoBlockchainRede;
    private String contratoBlockchainExplorerUrl;
    private Instant contratoBlockchainRegistradoEm;
    private Boolean permissaoUploadTerceiros = false;

    /* =====================================================
       VALIDAÇÃO DE IDENTIDADE (KYC / HISTÓRICO)
       ===================================================== */

    private StatusVerificacao statusVerificacao = StatusVerificacao.PENDENTE;
    private String observacoesAdmin;
    private Instant dataVerificacao;

    /**
     * Documento de identidade ou comprovação histórica.
     */
    private String documentoIdentidadeUrl;

    /**
     * Resultado de validação automática (quando houver integração).
     */
    private Boolean identidadeValidadaApi;

    /**
     * Score ou observação retornada por API de verificação.
     */
    private String scoreValidacaoDocumento;

    /* =====================================================
       PESQUISA HISTÓRICA
       ===================================================== */

    private String fontePesquisa;
    private String linkFontePesquisa;

    /* =====================================================
       REPRESENTAÇÃO LEGAL
       ===================================================== */

    private String nomeRepresentante;
    private String cpfRepresentante;
    private String vinculoRepresentante;

    /* =====================================================
       SUCESSÃO / ESPÓLIO
       ===================================================== */

    private DadosEspolio indicacaoEspolio;

    /* =====================================================
       DADOS FINANCEIROS
       ===================================================== */

    private String dadosContato;

    private TipoChavePix tipoChavePix;
    private String chavePix;

    private String banco;
    private String agencia;
    private String conta;
    private String tipoConta;

    /**
     * walletId da subconta no Gateway (Asaas).
     * É esse valor (não o accountId) que entra no array "split"
     * das cobranças, para o repasse automático à atleta.
     */
    private String gatewayAccountId;

    private BigDecimal percentualRepasse;
    private BigDecimal comissaoPlataformaDiferenciada;

    /* =====================================================
       IMAGENS DE PERFIL
       ===================================================== */

    private FotoPerfilAtleta fotoPerfil;
    private FotoPerfilAtleta fotoDestaque;

    /**
     * Campo legado para compatibilidade.
     */
    private String fotoDestaqueUrl;

    private String statusAtleta;

    /* =====================================================
       AUDITORIA
       ===================================================== */

    private Instant criadoEm;
    private Instant atualizadoEm;

    /* =====================================================
       CLASSES INTERNAS
       ===================================================== */

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DadosEspolio {
        private String nomeHerdeiro;
        private String cpfHerdeiro;
        private String emailContato;
        private String chavePixHerdeiro;
        private String grauParentesco;
    }

    /** Uma assinatura digital encontrada no PDF do contrato. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AssinaturaEncontrada {
        private String signatario;
        private String emissor;
        private Instant assinadaEm;
        /** GOV_BR, E_CPF ou E_CNPJ quando dá para deduzir pelo certificado. */
        private TipoAssinaturaContrato tipoProvavel;
        /** A assinatura confere com o conteúdo que ela cobre. */
        private boolean integra;
        /** A assinatura cobre o arquivo inteiro (nada foi acrescentado depois). */
        private boolean cobreDocumentoInteiro;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConferenciaAssinatura {
        private boolean pdfValido;
        private List<AssinaturaEncontrada> assinaturas;
        private String observacao;
        private Instant conferidoEm;
    }

    /* =====================================================
       ENUMS
       ===================================================== */

    public enum StatusContrato {
        NAO_ENVIADO,
        AGUARDANDO_VALIDACAO,
        VALIDADO,
        RECUSADO
    }

    public enum SignatarioContrato {
        TITULAR,
        REPRESENTANTE_LEGAL,
        ESPOLIO
    }

    public enum TipoAssinaturaContrato {
        GOV_BR,
        E_CPF,
        E_CNPJ
    }

    public enum CategoriaAtleta {
        HISTORICA, ATIVA, ESPOLIO
    }

    public enum StatusVerificacao {
        PENDENTE,
        VERIFICADO,
        REJEITADO,
        MEMORIAL_PUBLICO
    }

    public enum TipoChavePix {
        CPF,
        EMAIL,
        TELEFONE,
        ALEATORIA,
        NENHUM
    }

    /* =====================================================
       REGRAS DE NEGÓCIO
       ===================================================== */

    /**
     * Status do contrato considerando registros antigos: quem tinha arquivo
     * enviado pelo fluxo anterior (sem validação) fica aguardando validação.
     */
    public StatusContrato statusContratoEfetivo() {
        if (this.statusContrato != null) return this.statusContrato;
        return (this.linkContratoDigital != null && !this.linkContratoDigital.isBlank())
                || (this.contratoArquivoId != null && !this.contratoArquivoId.isBlank())
                ? StatusContrato.AGUARDANDO_VALIDACAO
                : StatusContrato.NAO_ENVIADO;
    }

    public boolean contratoValidado() {
        return statusContratoEfetivo() == StatusContrato.VALIDADO;
    }

    /**
     * Indica se a atleta pode gerar receita.
     *
     * Requisitos:
     * - Categoria ATIVA ou ESPÓLIO
     * - Identidade verificada
     */
    public boolean podeGerarReceita() {
        return (this.categoria == CategoriaAtleta.ATIVA
                || this.categoria == CategoriaAtleta.ESPOLIO)
                && this.statusVerificacao == StatusVerificacao.VERIFICADO;
    }
}