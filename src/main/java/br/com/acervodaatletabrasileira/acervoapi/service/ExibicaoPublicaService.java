package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.ConfiguracaoJuridica;
import br.com.acervodaatletabrasileira.acervoapi.dto.ItemAcervoResponseDTO;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ConfiguracaoJuridicaRepository;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Decide o que o público pode ver, conforme a exigência de contrato validado.
 *
 * O contrato de cessão autoriza o acervo a expor, abrigar e mediar o
 * licenciamento. Com a chave ligada, atleta sem contrato validado (e os itens
 * dela) saem do site público; a curadoria continua vendo tudo.
 */
@Service
public class ExibicaoPublicaService {

    private final ConfiguracaoJuridicaRepository configuracaoRepository;
    private final AtletaRepository atletaRepository;

    public ExibicaoPublicaService(ConfiguracaoJuridicaRepository configuracaoRepository,
                                  AtletaRepository atletaRepository) {
        this.configuracaoRepository = configuracaoRepository;
        this.atletaRepository = atletaRepository;
    }

    public Mono<ConfiguracaoJuridica> configuracao() {
        return configuracaoRepository.findById(ConfiguracaoJuridica.ID_GLOBAL)
                .defaultIfEmpty(ConfiguracaoJuridica.padrao());
    }

    public Mono<Boolean> exigeContrato() {
        return configuracao().map(ConfiguracaoJuridica::isExigirContratoParaExibicao);
    }

    /** Atleta visível ao público: aprovada pela curadoria e, se exigido, com contrato validado. */
    public Mono<Predicate<Atleta>> filtroAtleta() {
        return exigeContrato().map(exige -> atleta ->
                AtletaService.isPublicavel(atleta) && (!exige || atleta.contratoValidado()));
    }

    /**
     * Item visível ao público (o status do item é checado à parte).
     * Domínio público e itens sem atleta não dependem de contrato.
     */
    public Mono<Predicate<ItemAcervoResponseDTO>> filtroItem() {
        return exigeContrato().flatMap(exige -> {
            if (!exige) return Mono.just((Predicate<ItemAcervoResponseDTO>) item -> true);
            return atletaRepository.findAll()
                    .filter(Atleta::contratoValidado)
                    .map(Atleta::getId)
                    .collect(Collectors.toSet())
                    .map(ExibicaoPublicaService::itemLiberado);
        });
    }

    static Predicate<ItemAcervoResponseDTO> itemLiberado(Set<String> atletasComContrato) {
        return item -> Boolean.TRUE.equals(item.dominioPublico())
                || item.atletasIds() == null
                || atletasComContrato.containsAll(item.atletasIds());
    }
}
