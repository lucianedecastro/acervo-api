package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.dto.AprovacaoPedidoDTO;
import br.com.acervodaatletabrasileira.acervoapi.dto.PedidoLicenciamentoDTO;
import br.com.acervodaatletabrasileira.acervoapi.model.*;
import br.com.acervodaatletabrasileira.acervoapi.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Pedido pelo site → curadoria → pagamento → link de download do original. */
class PedidoLicenciamentoServiceTest {

    LicenciamentoRepository licenciamentos = mock(LicenciamentoRepository.class);
    ItemAcervoRepository itens = mock(ItemAcervoRepository.class);
    AtletaRepository atletas = mock(AtletaRepository.class);
    TransacaoRepository transacoes = mock(TransacaoRepository.class);
    LicenciamentoService licenciamentoService = mock(LicenciamentoService.class);
    EmailSender email = mock(EmailSender.class);
    CloudinaryService cloudinary = mock(CloudinaryService.class);
    GovernancaService governanca = mock(GovernancaService.class);
    PedidoLicenciamentoService service;

    @BeforeEach
    void setUp() {
        service = new PedidoLicenciamentoService(licenciamentos, itens, atletas, transacoes, licenciamentoService,
                email, cloudinary, governanca, "https://site.exemplo/", "curadoria@exemplo.com");
        when(licenciamentos.save(any())).thenAnswer(inv -> {
            Licenciamento l = inv.getArgument(0);
            if (l.getId() == null) l.setId("lic1");
            return Mono.just(l);
        });
        when(email.enviar(any(), any(), any(), any())).thenReturn(Mono.empty());
        when(governanca.registrarDecisao(any(), any(), any(), any(), any(), any(), any())).thenReturn(Mono.empty());
        when(itens.findById("i1")).thenReturn(Mono.just(item()));
        when(atletas.findById(anyString())).thenReturn(Mono.empty());
        when(transacoes.findById(anyString())).thenReturn(Mono.empty());
        when(licenciamentoService.registrarSeloInstitucional(any(), any())).thenReturn(Mono.empty());
    }

    private static Throwable erro(Mono<?> m) {
        return catchThrowable(m::block);
    }

    private static ItemAcervo item() {
        ItemAcervo i = new ItemAcervo();
        i.setId("i1");
        i.setTitulo("Vasco 2001");
        i.setTipo(TipoItemAcervo.FOTO);
        i.setStatus(StatusItemAcervo.DISPONIVEL_LICENCIAMENTO);
        i.setDisponivelParaLicenciamento(true);
        i.setAtletasIds(List.of("a1"));
        FotoAcervo f = new FotoAcervo();
        f.setPublicId("acervo/itens/abc");
        f.setNomeArquivo("vasco.jpg");
        i.setFotos(List.of(f));
        return i;
    }

    private static PedidoLicenciamentoDTO pedido(String tipoUso, String documento, String site) {
        return new PedidoLicenciamentoDTO("i1", "Editora Exemplo", documento, "Contato@Exemplo.com", null,
                tipoUso, "Capa de livro sobre o futebol feminino", true, site);
    }

    @Test
    void pedidoValido_gravaSolicitadoComTitularEAvisaAsDuasPontas() {
        assertThat(service.criarPedido(pedido("editorial", "123.456.789-01", null)).block()).containsKey("mensagem");

        ArgumentCaptor<Licenciamento> salvo = ArgumentCaptor.forClass(Licenciamento.class);
        verify(licenciamentos).save(salvo.capture());
        assertThat(salvo.getValue().getStatus()).isEqualTo(StatusLicenciamento.SOLICITADO);
        assertThat(salvo.getValue().getAtletaId()).isEqualTo("a1");
        assertThat(salvo.getValue().getTipoUso()).isEqualTo("EDITORIAL");
        assertThat(salvo.getValue().getDocumentoIdentificadorLicenciado()).isEqualTo("12345678901");
        assertThat(salvo.getValue().getEmailLicenciado()).isEqualTo("contato@exemplo.com");
        verify(email).enviar(eq("contato@exemplo.com"), any(), any(), any());
        verify(email).enviar(eq("curadoria@exemplo.com"), any(), any(), any());
    }

    @Test
    void honeypotPreenchido_respondeOkSemGravar() {
        assertThat(service.criarPedido(pedido("EDITORIAL", "12345678901", "http://spam")).block()).isNotNull();
        verify(licenciamentos, never()).save(any());
    }

    @Test
    void documentoInvalido_eRecusado() {
        assertThat(erro(service.criarPedido(pedido("EDITORIAL", "123", null)))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void usoComercialSemDeclaracaoDeQuemAparece_eBloqueado() {
        assertThat(erro(service.criarPedido(pedido("COMERCIAL", "12345678901", null))))
                .isInstanceOf(IllegalStateException.class).hasMessageStartingWith("Uso comercial bloqueado");
        verify(licenciamentos, never()).save(any());
    }

    @Test
    void itemNaoLicenciavel_eRecusado() {
        ItemAcervo i = item();
        i.setStatus(StatusItemAcervo.PUBLICADO);
        when(itens.findById("i1")).thenReturn(Mono.just(i));
        assertThat(erro(service.criarPedido(pedido("EDITORIAL", "12345678901", null)))).isInstanceOf(IllegalStateException.class);
    }

    private Licenciamento solicitado() {
        Licenciamento l = new Licenciamento();
        l.setId("lic1");
        l.setItemAcervoId("i1");
        l.setAtletaId("a1");
        l.setEmailLicenciado("contato@exemplo.com");
        l.setNomeLicenciado("Editora Exemplo");
        l.setTipoUso("EDITORIAL");
        l.setStatus(StatusLicenciamento.SOLICITADO);
        return l;
    }

    @Test
    void aprovar_geraCobrancaEEnviaLinkDePagamento() {
        when(licenciamentos.findById("lic1")).thenReturn(Mono.just(solicitado()));
        Transacao t = new Transacao();
        t.setId("t1");
        t.setGatewayId("pay_1");
        t.setStatusFinanceiro(StatusFinanceiro.PENDENTE_GATEWAY);
        t.setLinkPagamento("https://sandbox.asaas.com/i/1");
        when(licenciamentoService.gerarCobrancaDoPedido(any(), any())).thenReturn(Mono.just(t));

        var dto = service.aprovar("lic1", new AprovacaoPedidoDTO(new BigDecimal("150.00"), 12), "adm@x").block();
        assertThat(dto.status()).isEqualTo("AGUARDANDO_PAGAMENTO");
        assertThat(dto.transacaoId()).isEqualTo("t1");
        verify(email).enviar(eq("contato@exemplo.com"), contains("pagamento"), contains("sandbox.asaas.com"), any());
    }

    @Test
    void aprovar_comErroNoAsaas_naoMudaStatus() {
        Licenciamento l = solicitado();
        when(licenciamentos.findById("lic1")).thenReturn(Mono.just(l));
        Transacao t = new Transacao();
        t.setId("t1");
        t.setStatusFinanceiro(StatusFinanceiro.ERRO_GATEWAY);
        t.setErroGateway("walletId inválido");
        when(licenciamentoService.gerarCobrancaDoPedido(any(), any())).thenReturn(Mono.just(t));

        assertThat(erro(service.aprovar("lic1", new AprovacaoPedidoDTO(new BigDecimal("150.00"), null), "adm@x")))
                .hasMessageContaining("walletId inválido");
        assertThat(l.getStatus()).isEqualTo(StatusLicenciamento.SOLICITADO);
        verify(licenciamentos, never()).save(any());
    }

    @Test
    void naoAprovaDuasVezes() {
        Licenciamento l = solicitado();
        l.setStatus(StatusLicenciamento.AGUARDANDO_PAGAMENTO);
        when(licenciamentos.findById("lic1")).thenReturn(Mono.just(l));
        assertThat(erro(service.aprovar("lic1", new AprovacaoPedidoDTO(BigDecimal.TEN, null), "adm@x"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void pagamentoConfirmado_aprovaLicencaEEnviaDownload() {
        Licenciamento l = solicitado();
        l.setStatus(StatusLicenciamento.AGUARDANDO_PAGAMENTO);
        l.setTransacaoId("t1");
        l.setPrazoMeses(12);
        when(licenciamentos.findFirstByTransacaoId("t1")).thenReturn(Mono.just(l));
        Transacao t = new Transacao();
        t.setId("t1");

        service.aoConfirmarPagamento(t).block();

        assertThat(l.getStatus()).isEqualTo(StatusLicenciamento.APROVADO);
        assertThat(l.getPagamentoConfirmadoEm()).isNotNull();
        assertThat(l.getValidoAte()).isAfter(Instant.now().plus(Duration.ofDays(360)));
        assertThat(l.getTokenDownloadHash()).hasSize(64);
        assertThat(l.getDownloadExpiraEm()).isAfter(Instant.now().plus(Duration.ofDays(29)));
        verify(email).enviar(eq("contato@exemplo.com"), contains("baixe o original"), contains("https://site.exemplo/licenca/"), any());
        verify(email).enviar(eq("curadoria@exemplo.com"), contains("Licença paga"), any(), any());
        verify(licenciamentoService).registrarSeloInstitucional("lic1", "pagamento-confirmado");
    }

    @Test
    void pagamentoConfirmado_eIdempotente() {
        Licenciamento l = solicitado();
        l.setStatus(StatusLicenciamento.APROVADO);
        l.setTokenDownloadHash("x".repeat(64));
        when(licenciamentos.findFirstByTransacaoId("t1")).thenReturn(Mono.just(l));
        Transacao t = new Transacao();
        t.setId("t1");

        service.aoConfirmarPagamento(t).block();
        verify(licenciamentos, never()).save(any());
        verifyNoInteractions(email);
    }

    @Test
    void pagamentoSemPedido_naoFazNada() {
        when(licenciamentos.findFirstByTransacaoId("t9")).thenReturn(Mono.empty());
        Transacao t = new Transacao();
        t.setId("t9");
        service.aoConfirmarPagamento(t).block();
        verify(licenciamentos, never()).save(any());
    }

    private static String sha256(String s) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes()));
    }

    private Licenciamento aprovadoComToken(String token) throws Exception {
        Licenciamento l = solicitado();
        l.setStatus(StatusLicenciamento.APROVADO);
        l.setTokenDownloadHash(sha256(token));
        l.setDownloadExpiraEm(Instant.now().plus(Duration.ofDays(10)));
        l.setDownloadsRealizados(0);
        when(licenciamentos.findByTokenDownloadHash(sha256(token))).thenReturn(Mono.just(l));
        return l;
    }

    @Test
    void download_valido_geraLinksAssinadosEContaAcesso() throws Exception {
        Licenciamento l = aprovadoComToken("tok-123");
        when(cloudinary.gerarLinkDownloadOriginal(eq("acervo/itens/abc"), eq("vasco.jpg"), any()))
                .thenReturn("https://api.cloudinary.com/assinado");

        var dto = service.obterDownload("tok-123").block();
        assertThat(dto.itemTitulo()).isEqualTo("Vasco 2001");
        assertThat(dto.arquivos()).hasSize(1);
        assertThat(dto.arquivos().get(0).url()).isEqualTo("https://api.cloudinary.com/assinado");
        assertThat(l.getDownloadsRealizados()).isEqualTo(1);
    }

    @Test
    void download_expirado_eRecusado() throws Exception {
        Licenciamento l = aprovadoComToken("tok-velho");
        l.setDownloadExpiraEm(Instant.now().minusSeconds(60));
        assertThat(erro(service.obterDownload("tok-velho"))).hasMessageContaining("expirou");
        verifyNoInteractions(cloudinary);
    }

    @Test
    void download_alemDoLimiteDeAcessos_eRecusado() throws Exception {
        Licenciamento l = aprovadoComToken("tok-muito");
        l.setDownloadsRealizados(PedidoLicenciamentoService.LIMITE_ACESSOS_DOWNLOAD);
        assertThat(erro(service.obterDownload("tok-muito"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void download_tokenDesconhecido_eRecusado() {
        when(licenciamentos.findByTokenDownloadHash(anyString())).thenReturn(Mono.empty());
        assertThat(erro(service.obterDownload("nao-existe"))).isInstanceOf(IllegalArgumentException.class);
    }
}
