package br.com.acervodaatletabrasileira.acervoapi.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Regras jurídicas globais do acervo (documento único).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "configuracoes_juridicas")
public class ConfiguracaoJuridica {

    public static final String ID_GLOBAL = "GLOBAL_SETTINGS";

    @Id
    private String id;

    /**
     * Quando ligado, só aparecem ao público as atletas com contrato VALIDADO
     * e os itens em que todas as atletas vinculadas têm contrato validado
     * (itens de domínio público e sem atleta continuam visíveis).
     * O licenciamento exige contrato validado sempre, com ou sem esta chave.
     */
    private boolean exigirContratoParaExibicao;

    private Instant atualizadoEm;
    private String atualizadoPor;

    public static ConfiguracaoJuridica padrao() {
        return new ConfiguracaoJuridica(ID_GLOBAL, false, null, "SYSTEM");
    }
}
