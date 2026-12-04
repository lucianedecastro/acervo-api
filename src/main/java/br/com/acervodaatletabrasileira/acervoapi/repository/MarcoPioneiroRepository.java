package br.com.acervodaatletabrasileira.acervoapi.repository;

import br.com.acervodaatletabrasileira.acervoapi.model.MarcoPioneiro;
import org.springframework.data.mongodb.repository.ReactiveMongoRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;

@Repository
public interface MarcoPioneiroRepository extends ReactiveMongoRepository<MarcoPioneiro, String> {

    Flux<MarcoPioneiro> findByStatusOrderByAnoAsc(MarcoPioneiro.Status status);

    Flux<MarcoPioneiro> findByAtletaIdAndStatusOrderByAnoAsc(String atletaId, MarcoPioneiro.Status status);

    Flux<MarcoPioneiro> findAllByOrderByAnoAsc();
}
