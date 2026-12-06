package br.com.acervodaatletabrasileira.acervoapi.config;

import br.com.acervodaatletabrasileira.acervoapi.model.StatusLicenciamento;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;

import java.util.List;

/**
 * Conversões de leitura tolerantes a dados antigos do banco.
 * Sem isto, um único documento com status de uma versão anterior
 * derruba a listagem inteira ("No enum constant ...").
 */
@Configuration
public class MongoConversoesConfig {

    @Bean
    public MongoCustomConversions mongoCustomConversions() {
        return new MongoCustomConversions(List.of(new StatusLicenciamentoLeitura()));
    }

    @ReadingConverter
    static class StatusLicenciamentoLeitura implements Converter<String, StatusLicenciamento> {
        @Override
        public StatusLicenciamento convert(String valor) {
            return StatusLicenciamento.doBanco(valor);
        }
    }
}
