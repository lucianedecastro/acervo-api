package br.com.acervodaatletabrasileira.acervoapi.repository;

import br.com.acervodaatletabrasileira.acervoapi.model.ConfiguracaoJuridica;
import org.springframework.data.mongodb.repository.ReactiveMongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ConfiguracaoJuridicaRepository extends ReactiveMongoRepository<ConfiguracaoJuridica, String> {
}
