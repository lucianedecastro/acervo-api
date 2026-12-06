package br.com.acervodaatletabrasileira.acervoapi.model;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Cidade natal da atleta (aparece no perfil e na página Mapa).
 *
 * Estado e cidade vêm das caixas em cascata do site (lista oficial de municípios do IBGE),
 * que também mandam o código IBGE e as coordenadas da sede do município para o mapa.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LocalAtleta {

    /** Sigla do estado, ex.: "SC". */
    @Pattern(regexp = "^[A-Za-z]{2}$", message = "Estado deve ser a sigla de 2 letras")
    private String uf;

    /** Nome do município, ex.: "Joinville". */
    @Size(max = 120)
    private String cidade;

    /** Código IBGE do município (7 dígitos). */
    private Integer codigoIbge;

    @DecimalMin("-90.0") @DecimalMax("90.0")
    private Double latitude;

    @DecimalMin("-180.0") @DecimalMax("180.0")
    private Double longitude;

    /** Um local só vale com estado e cidade. */
    public boolean preenchido() {
        return uf != null && !uf.isBlank() && cidade != null && !cidade.isBlank();
    }

    /** Copia limpa: sigla em maiúsculas, textos aparados. */
    public LocalAtleta normalizado() {
        return new LocalAtleta(uf.trim().toUpperCase(java.util.Locale.ROOT), cidade.trim(),
                codigoIbge, latitude, longitude);
    }

    /** null = não mexer; local sem estado ou cidade = apagar. */
    public static LocalAtleta paraGravar(LocalAtleta valor) {
        return valor != null && valor.preenchido() ? valor.normalizado() : null;
    }
}
