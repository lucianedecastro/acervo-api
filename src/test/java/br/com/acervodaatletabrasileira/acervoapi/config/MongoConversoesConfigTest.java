package br.com.acervodaatletabrasileira.acervoapi.config;

import br.com.acervodaatletabrasileira.acervoapi.model.Licenciamento;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusLicenciamento;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

import static org.assertj.core.api.Assertions.assertThat;

/** Licenças antigas com status de versões anteriores não podem quebrar a leitura. */
class MongoConversoesConfigTest {

    private Licenciamento ler(String status) {
        MongoCustomConversions conversoes = new MongoConversoesConfig().mongoCustomConversions();
        MongoMappingContext contexto = new MongoMappingContext();
        contexto.setSimpleTypeHolder(conversoes.getSimpleTypeHolder());
        contexto.afterPropertiesSet();
        MappingMongoConverter conversor = new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, contexto);
        conversor.setCustomConversions(conversoes);
        conversor.afterPropertiesSet();
        return conversor.read(Licenciamento.class, new Document("_id", "l1").append("status", status));
    }

    @Test
    void statusAtualContinuaIgual() {
        assertThat(ler("AGUARDANDO_PAGAMENTO").getStatus()).isEqualTo(StatusLicenciamento.AGUARDANDO_PAGAMENTO);
    }

    @Test
    void statusAntigoPendenteELido() {
        assertThat(ler("PENDENTE").getStatus()).isEqualTo(StatusLicenciamento.PENDENTE);
    }

    @Test
    void statusDesconhecidoNaoQuebraALeitura() {
        assertThat(ler("QUALQUER_COISA_ANTIGA").getStatus()).isEqualTo(StatusLicenciamento.PENDENTE);
    }
}
