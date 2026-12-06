package br.com.acervodaatletabrasileira.acervoapi.service.relatorio;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Estados brasileiros (nome e região, segundo o IBGE), na ordem das regiões. */
public final class UnidadesFederativas {

    public record Uf(String sigla, String nome, String regiao) {}

    public static final List<String> REGIOES = List.of("Norte", "Nordeste", "Centro-Oeste", "Sudeste", "Sul");

    private static final Map<String, Uf> POR_SIGLA = new LinkedHashMap<>();

    static {
        add("AC", "Acre", "Norte");
        add("AP", "Amapá", "Norte");
        add("AM", "Amazonas", "Norte");
        add("PA", "Pará", "Norte");
        add("RO", "Rondônia", "Norte");
        add("RR", "Roraima", "Norte");
        add("TO", "Tocantins", "Norte");
        add("AL", "Alagoas", "Nordeste");
        add("BA", "Bahia", "Nordeste");
        add("CE", "Ceará", "Nordeste");
        add("MA", "Maranhão", "Nordeste");
        add("PB", "Paraíba", "Nordeste");
        add("PE", "Pernambuco", "Nordeste");
        add("PI", "Piauí", "Nordeste");
        add("RN", "Rio Grande do Norte", "Nordeste");
        add("SE", "Sergipe", "Nordeste");
        add("DF", "Distrito Federal", "Centro-Oeste");
        add("GO", "Goiás", "Centro-Oeste");
        add("MT", "Mato Grosso", "Centro-Oeste");
        add("MS", "Mato Grosso do Sul", "Centro-Oeste");
        add("ES", "Espírito Santo", "Sudeste");
        add("MG", "Minas Gerais", "Sudeste");
        add("RJ", "Rio de Janeiro", "Sudeste");
        add("SP", "São Paulo", "Sudeste");
        add("PR", "Paraná", "Sul");
        add("RS", "Rio Grande do Sul", "Sul");
        add("SC", "Santa Catarina", "Sul");
    }

    private static void add(String sigla, String nome, String regiao) {
        POR_SIGLA.put(sigla, new Uf(sigla, nome, regiao));
    }

    private UnidadesFederativas() {}

    /** null quando a sigla não é de um estado brasileiro. */
    public static Uf porSigla(String sigla) {
        return sigla == null ? null : POR_SIGLA.get(sigla.trim().toUpperCase(java.util.Locale.ROOT));
    }

    public static List<Uf> todas() {
        return List.copyOf(POR_SIGLA.values());
    }
}
