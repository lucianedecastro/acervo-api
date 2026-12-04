package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.AdminDashboardStatsDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.AtletaDashboardStatsDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusFinanceiro;
import br.com.acervodaatletabrasileira.acervoapi.model.Transacao;
import br.com.acervodaatletabrasileira.acervoapi.model.ConfiguracaoFiscal;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ConfiguracaoFiscalRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.ModalidadeRepository;
import br.com.acervodaatletabrasileira.acervoapi.repository.TransacaoRepository;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.time.Instant;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private final AtletaRepository atletaRepository;
    private final ItemAcervoRepository itemRepository;
    private final ModalidadeRepository modalidadeRepository;
    private final TransacaoRepository transacaoRepository;
    private final ConfiguracaoFiscalRepository configRepository;

    private static final String CONFIG_ID = "GLOBAL_SETTINGS";

    public DashboardService(AtletaRepository atletaRepository,
                            ItemAcervoRepository itemRepository,
                            ModalidadeRepository modalidadeRepository,
                            TransacaoRepository transacaoRepository,
                            ConfiguracaoFiscalRepository configRepository) {
        this.atletaRepository = atletaRepository;
        this.itemRepository = itemRepository;
        this.modalidadeRepository = modalidadeRepository;
        this.transacaoRepository = transacaoRepository;
        this.configRepository = configRepository;
    }

    /**
     * Visão Consolidada para Curadoria e Gestão (ADMIN)
     * Agora integra as taxas dinâmicas para o cálculo de comissões.
     */
    public Mono<AdminDashboardStatsDTO> getAdminStats() {
        return configRepository.findById(CONFIG_ID)
                .defaultIfEmpty(ConfiguracaoFiscal.padrao())
                .flatMap(config -> Mono.zip(
                        atletaRepository.count(),
                        itemRepository.count(),
                        modalidadeRepository.count(),
                        itemRepository.countByStatus(StatusItemAcervo.RASCUNHO),
                        itemRepository.findAll().collectList(),
                        transacaoRepository.findAll().collectList()
                ).map(tuple -> {
                    var itensPorTipo = tuple.getT5().stream()
                            .filter(item -> item.getTipo() != null)
                            .collect(Collectors.groupingBy(
                                    item -> item.getTipo().name(),
                                    Collectors.counting()
                            ));

                    // Só entra no faturamento o que o gateway confirmou como pago.
                    // Pendentes, canceladas e com erro não são receita.
                    var liquidadas = tuple.getT6().stream()
                            .filter(StatusFinanceiro::liquidada)
                            .toList();

                    BigDecimal faturamentoTotal = liquidadas.stream()
                            .map(Transacao::getValorBrutoTotal)
                            .filter(Objects::nonNull)
                            .reduce(BigDecimal.ZERO, BigDecimal::add)
                            .setScale(2, RoundingMode.HALF_UP);

                    // Usa a comissão gravada em cada venda (snapshot do momento),
                    // não a % de hoje: mudar a tabela fiscal não reescreve o passado.
                    BigDecimal totalComissoes = liquidadas.stream()
                            .map(t -> {
                                if (t.getValorComissaoPlataforma() != null) return t.getValorComissaoPlataforma();
                                if (t.getValorBrutoTotal() == null) return BigDecimal.ZERO;
                                return t.getValorBrutoTotal().multiply(config.getPercentualComissaoPlataforma());
                            })
                            .reduce(BigDecimal.ZERO, BigDecimal::add)
                            .setScale(2, RoundingMode.HALF_UP);

                    BigDecimal totalTaxas = liquidadas.stream()
                            .map(Transacao::getTaxaGateway)
                            .filter(Objects::nonNull)
                            .reduce(BigDecimal.ZERO, BigDecimal::add)
                            .setScale(2, RoundingMode.HALF_UP);

                    return new AdminDashboardStatsDTO(
                            tuple.getT1(), // totalAtletas
                            tuple.getT2(), // totalItens
                            tuple.getT3(), // totalModalidades
                            tuple.getT4(), // itensAguardandoPublicacao
                            itensPorTipo,
                            faturamentoTotal,
                            totalComissoes,
                            totalTaxas,
                            totalComissoes.subtract(totalTaxas)
                    );
                }));
    }

    /**
     * Visão Personalizada para a Atleta (Finanças e Acervo)
     */
    public Mono<AtletaDashboardStatsDTO> getAtletaStats(String identificador) {
        return atletaRepository.findById(identificador)
                .switchIfEmpty(atletaRepository.findByEmail(identificador))
                .switchIfEmpty(Mono.error(new RuntimeException("Atleta não encontrada: " + identificador)))
                .flatMap(atleta -> {
                    String atletaId = atleta.getId();
                    return Mono.zip(
                            itemRepository.countByAtletasIdsContaining(atletaId),
                            itemRepository.countByAtletasIdsContainingAndStatus(atletaId, StatusItemAcervo.PUBLICADO),
                            itemRepository.countByAtletasIdsContainingAndStatus(atletaId, StatusItemAcervo.RASCUNHO),
                            itemRepository.countByAtletasIdsContainingAndStatus(atletaId, StatusItemAcervo.MEMORIAL),
                            transacaoRepository.findByAtletaId(atletaId).collectList()
                    ).map(tuple -> {
                        // Saldo = só repasses de vendas efetivamente pagas (LIQUIDADA).
                        var liquidadas = tuple.getT5().stream()
                                .filter(StatusFinanceiro::liquidada)
                                .toList();

                        BigDecimal saldoTotalAtleta = liquidadas.stream()
                                .map(Transacao::getValorLiquidoRepasse)
                                .filter(Objects::nonNull)
                                .reduce(BigDecimal.ZERO, BigDecimal::add)
                                .setScale(2, RoundingMode.HALF_UP);

                        return new AtletaDashboardStatsDTO(
                                tuple.getT1(),
                                tuple.getT2(),
                                tuple.getT3(),
                                tuple.getT4(),
                                (long) liquidadas.size(),
                                saldoTotalAtleta
                        );
                    });
                });
    }
}