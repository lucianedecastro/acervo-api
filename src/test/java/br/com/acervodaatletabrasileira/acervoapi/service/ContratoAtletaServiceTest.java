package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.ContratoAtletaDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.ValidacaoContratoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.ValidacaoContratoDTO.Decisao;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta.SignatarioContrato;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta.StatusContrato;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta.TipoAssinaturaContrato;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusBlockchain;
import br.com.acervodaatletabrasileira.acervoapi.repository.AtletaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.codec.multipart.FilePart;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class ContratoAtletaServiceTest {

    AtletaRepository atletas = mock(AtletaRepository.class);
    br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository itens =
            mock(br.com.acervodaatletabrasileira.acervoapi.repository.ItemAcervoRepository.class);
    ArmazenamentoContratoService armazenamento = mock(ArmazenamentoContratoService.class);
    BlockchainService blockchain = mock(BlockchainService.class);
    ContratoAtletaService service;
    Atleta atleta;

    @BeforeEach
    void setUp() {
        service = new ContratoAtletaService(atletas, itens, armazenamento, new ConferenciaAssinaturaService(), blockchain, null);
        atleta = new Atleta();
        atleta.setId("a1");
        atleta.setNome("Maria Lenk");
        when(atletas.findById("a1")).thenReturn(Mono.just(atleta));
        when(atletas.save(any(Atleta.class))).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(armazenamento.guardar(any(), anyString())).thenReturn(Mono.just("acervo/contratos/a1/x.pdf"));
        when(itens.findByAtletasIdsContaining(anyString())).thenReturn(Flux.empty());
    }

    private static FilePart arquivo(byte[] bytes) {
        FilePart part = mock(FilePart.class);
        when(part.content()).thenReturn(Flux.just(DefaultDataBufferFactory.sharedInstance.wrap(bytes)));
        return part;
    }

    private static ValidacaoContratoDTO validado(TipoAssinaturaContrato tipo, SignatarioContrato quem,
                                                String nome, String vinculo) {
        return new ValidacaoContratoDTO(Decisao.VALIDADO, tipo, quem, nome, vinculo, null);
    }

    @Test
    void envio_ficaAguardandoValidacaoENaoContaComoAssinado() throws Exception {
        ContratoAtletaDTO dto = service.enviar("a1",
                arquivo(ConferenciaAssinaturaServiceTest.pdfSimples()), "ATLETA").block();

        assertThat(dto.status()).isEqualTo(StatusContrato.AGUARDANDO_VALIDACAO);
        assertThat(dto.temArquivo()).isTrue();
        assertThat(dto.hashArquivo()).hasSize(64);
        assertThat(dto.conferencia().getObservacao()).contains("Nenhuma assinatura");
        assertThat(atleta.getContratoAssinado()).isFalse();
        assertThat(atleta.getContratoArquivoId()).isEqualTo("acervo/contratos/a1/x.pdf");
    }

    @Test
    void envio_recusaArquivoQueNaoEPdf() {
        assertThatThrownBy(() -> service.enviar("a1", arquivo("<html>".getBytes()), "ATLETA").block())
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("PDF");
        verifyNoInteractions(armazenamento);
    }

    @Test
    void atleta_naoTrocaContratoJaValidado() throws Exception {
        atleta.setStatusContrato(StatusContrato.VALIDADO);
        assertThatThrownBy(() -> service.enviar("a1",
                arquivo(ConferenciaAssinaturaServiceTest.pdfSimples()), "ATLETA").block())
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void novoEnvio_desfazValidacaoAnterior() throws Exception {
        atleta.setStatusContrato(StatusContrato.VALIDADO);
        atleta.setContratoAssinado(true);
        atleta.setContratoStatusBlockchain(StatusBlockchain.REGISTRADO);

        service.enviar("a1", arquivo(ConferenciaAssinaturaServiceTest.pdfSimples()), "adm@acervo.org").block();

        assertThat(atleta.getStatusContrato()).isEqualTo(StatusContrato.AGUARDANDO_VALIDACAO);
        assertThat(atleta.getContratoAssinado()).isFalse();
        assertThat(atleta.getContratoStatusBlockchain()).isNull();
        assertThat(atleta.getContratoEnviadoPor()).isEqualTo("adm@acervo.org");
    }

    @Test
    void validar_semContratoEnviado_eRecusado() {
        assertThatThrownBy(() -> service.validar("a1",
                validado(TipoAssinaturaContrato.GOV_BR, null, null, null), "adm").block())
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void validar_marcaAssinadoComTitularPorPadrao() {
        atleta.setStatusContrato(StatusContrato.AGUARDANDO_VALIDACAO);

        ContratoAtletaDTO dto = service.validar("a1",
                validado(TipoAssinaturaContrato.GOV_BR, null, null, null), "adm@acervo.org").block();

        assertThat(dto.status()).isEqualTo(StatusContrato.VALIDADO);
        assertThat(atleta.getContratoAssinado()).isTrue();
        assertThat(dto.signatario()).isEqualTo(SignatarioContrato.TITULAR);
        assertThat(dto.nomeSignatario()).isEqualTo("Maria Lenk");
        assertThat(dto.validadoPor()).isEqualTo("adm@acervo.org");
        assertThat(atleta.getDataAssinaturaContrato()).isNotNull();
    }

    @Test
    void validar_exigeTipoDeAssinatura() {
        atleta.setStatusContrato(StatusContrato.AGUARDANDO_VALIDACAO);
        assertThatThrownBy(() -> service.validar("a1", validado(null, null, null, null), "adm").block())
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("tipo de assinatura");
        assertThat(atleta.getContratoAssinado()).isFalse();
    }

    @Test
    void validar_peloEspolioExigeNomeEVinculo() {
        atleta.setStatusContrato(StatusContrato.AGUARDANDO_VALIDACAO);
        assertThatThrownBy(() -> service.validar("a1",
                validado(TipoAssinaturaContrato.E_CPF, SignatarioContrato.ESPOLIO, "Ana Lenk", null), "adm").block())
                .isInstanceOf(IllegalArgumentException.class);

        ContratoAtletaDTO dto = service.validar("a1",
                validado(TipoAssinaturaContrato.E_CPF, SignatarioContrato.ESPOLIO, " Ana Lenk ", "Inventariante"),
                "adm").block();
        assertThat(dto.nomeSignatario()).isEqualTo("Ana Lenk");
        assertThat(dto.vinculoSignatario()).isEqualTo("Inventariante");
    }

    @Test
    void recusar_exigeMotivoEDesmarcaAssinado() {
        atleta.setStatusContrato(StatusContrato.VALIDADO);
        atleta.setContratoAssinado(true);

        assertThatThrownBy(() -> service.validar("a1",
                new ValidacaoContratoDTO(Decisao.RECUSADO, null, null, null, null, " "), "adm").block())
                .isInstanceOf(IllegalArgumentException.class);

        ContratoAtletaDTO dto = service.validar("a1",
                new ValidacaoContratoDTO(Decisao.RECUSADO, null, null, null, null, "Assinatura não é ICP-Brasil"),
                "adm").block();
        assertThat(dto.status()).isEqualTo(StatusContrato.RECUSADO);
        assertThat(dto.motivoRecusa()).isEqualTo("Assinatura não é ICP-Brasil");
        assertThat(atleta.getContratoAssinado()).isFalse();
    }

    @Test
    void contratoDoFluxoAntigo_contaComoAguardandoValidacao() {
        atleta.setContratoAssinado(true);
        atleta.setLinkContratoDigital("https://res.cloudinary.com/antigo.pdf");

        assertThat(atleta.statusContratoEfetivo()).isEqualTo(StatusContrato.AGUARDANDO_VALIDACAO);
        assertThat(atleta.contratoValidado()).isFalse();
        assertThat(service.linkArquivo("a1").block()).isEqualTo("https://res.cloudinary.com/antigo.pdf");
    }

    @Test
    void selo_soParaContratoValidado() {
        atleta.setStatusContrato(StatusContrato.AGUARDANDO_VALIDACAO);
        assertThatThrownBy(() -> service.selar("a1", "adm").block()).isInstanceOf(IllegalStateException.class);
        verify(blockchain, never()).registrarProvaInstitucional(any(), any(), any());
    }

    @Test
    void selo_registraHashDoContrato() {
        atleta.setStatusContrato(StatusContrato.VALIDADO);
        atleta.setContratoGestaoHash("ab".repeat(32));
        when(blockchain.isConfigurado()).thenReturn(true);
        when(blockchain.registrarProvaInstitucional("CONTRATO_ATLETA", "a1", "ab".repeat(32)))
                .thenReturn(Mono.just(new BlockchainService.RegistroBlockchain(
                        "0xtx", "0xhash", true, "Polygon Amoy", "https://amoy.polygonscan.com/tx/0xtx", Instant.now())));

        ContratoAtletaDTO dto = service.selar("a1", "adm").block();

        assertThat(dto.statusBlockchain()).isEqualTo(StatusBlockchain.REGISTRADO);
        assertThat(dto.blockchainTxId()).isEqualTo("0xtx");
        assertThat(dto.blockchainExplorerUrl()).contains("0xtx");
    }

    @Test
    void listar_contaSoItensOferecidosParaLicenciamento() {
        Atleta historica = new Atleta();
        historica.setId("h1");
        historica.setNome("Aída");
        when(atletas.findAll()).thenReturn(Flux.just(atleta, historica));
        when(itens.findAll()).thenReturn(Flux.just(
                item(java.util.List.of("a1"), br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo.DISPONIVEL_LICENCIAMENTO, false),
                item(java.util.List.of("a1", "h1"), br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo.MEMORIAL, true),
                item(java.util.List.of("h1"), br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo.PUBLICADO, false)));

        java.util.Map<String, Integer> porAtleta = service.listar().collectMap(ContratoAtletaDTO::atletaId,
                ContratoAtletaDTO::itensParaLicenciamento).block();

        assertThat(porAtleta).containsEntry("a1", 1).containsEntry("h1", 0);
    }

    private static br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo item(
            java.util.List<String> ids, br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo status, boolean historico) {
        br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo i = new br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo();
        i.setAtletasIds(ids);
        i.setStatus(status);
        i.setItemHistorico(historico);
        return i;
    }
}
