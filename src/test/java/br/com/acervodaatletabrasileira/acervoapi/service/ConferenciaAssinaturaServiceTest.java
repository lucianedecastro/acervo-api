package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta.AssinaturaEncontrada;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta.ConferenciaAssinatura;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta.TipoAssinaturaContrato;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.bouncycastle.asn1.DEROctetString;
import org.bouncycastle.asn1.DERSequence;
import org.bouncycastle.asn1.DERTaggedObject;
import org.bouncycastle.asn1.ASN1EncodableVector;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ConferenciaAssinaturaServiceTest {

    private final ConferenciaAssinaturaService service = new ConferenciaAssinaturaService();

    @Test
    void naoPdf_eRecusado() {
        ConferenciaAssinatura c = service.conferir("olá".getBytes());
        assertThat(c.isPdfValido()).isFalse();
    }

    @Test
    void pdfSemAssinatura_avisa() throws Exception {
        ConferenciaAssinatura c = service.conferir(pdfSimples());
        assertThat(c.isPdfValido()).isTrue();
        assertThat(c.getAssinaturas()).isEmpty();
        assertThat(c.getObservacao()).contains("Nenhuma assinatura");
    }

    @Test
    void pdfAssinadoComECpf_identificaSignatarioETipo() throws Exception {
        byte[] pdf = assinar(pdfSimples(), "CN=MARIA DA SILVA:12345678900, O=ICP-Brasil", "CN=AC Teste ICP v5", true);

        ConferenciaAssinatura c = service.conferir(pdf);

        assertThat(c.getAssinaturas()).hasSize(1);
        AssinaturaEncontrada a = c.getAssinaturas().get(0);
        assertThat(a.getSignatario()).isEqualTo("MARIA DA SILVA");
        assertThat(a.getEmissor()).isEqualTo("AC Teste ICP v5");
        assertThat(a.getTipoProvavel()).isEqualTo(TipoAssinaturaContrato.E_CPF);
        assertThat(a.isIntegra()).isTrue();
        assertThat(a.isCobreDocumentoInteiro()).isTrue();
        assertThat(a.getAssinadaEm()).isNotNull();
        assertThat(c.getObservacao()).contains("íntegra");
    }

    @Test
    void pdfAssinadoNoGovBr_identificaTipo() throws Exception {
        byte[] pdf = assinar(pdfSimples(), "CN=JOANA SOUZA", "CN=AC Final do Governo Federal do Brasil v1", false);
        assertThat(service.conferir(pdf).getAssinaturas().get(0).getTipoProvavel())
                .isEqualTo(TipoAssinaturaContrato.GOV_BR);
    }

    @Test
    void conteudoAlteradoDepoisDeAssinar_naoConfere() throws Exception {
        byte[] pdf = assinar(pdfSimples(), "CN=MARIA", "CN=AC", false);
        // Troca um byte dentro da faixa assinada (cabeçalho do arquivo).
        byte[] adulterado = Arrays.copyOf(pdf, pdf.length);
        adulterado[10] = (byte) (adulterado[10] == 'x' ? 'y' : 'x');

        AssinaturaEncontrada a = service.conferir(adulterado).getAssinaturas().get(0);
        assertThat(a.isIntegra()).isFalse();
    }

    @Test
    void bytesAcrescentadosDepoisDaAssinatura_saoApontados() throws Exception {
        byte[] pdf = assinar(pdfSimples(), "CN=MARIA", "CN=AC", false);
        byte[] maior = Arrays.copyOf(pdf, pdf.length + 20);
        System.arraycopy("\n%% acrescimo final\n".getBytes(), 0, maior, pdf.length, 20);

        ConferenciaAssinatura c = service.conferir(maior);
        assertThat(c.getAssinaturas().get(0).isCobreDocumentoInteiro()).isFalse();
        assertThat(c.getObservacao()).contains("alterado depois");
    }

    /* ---------- apoio ---------- */

    static byte[] pdfSimples() throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage());
            doc.save(out);
            return out.toByteArray();
        }
    }

    static byte[] assinar(byte[] pdf, String sujeito, String emissor, boolean comCpfIcp) throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair chaves = gen.generateKeyPair();

        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                new X500Name(emissor), BigInteger.ONE,
                new Date(System.currentTimeMillis() - 86_400_000L), new Date(System.currentTimeMillis() + 86_400_000L),
                new X500Name(sujeito), chaves.getPublic());
        if (comCpfIcp) {
            ASN1EncodableVector other = new ASN1EncodableVector();
            other.add(new ASN1ObjectIdentifier("2.16.76.1.3.1"));
            other.add(new DERTaggedObject(true, 0, new DEROctetString("0101199012345678900".getBytes())));
            builder.addExtension(Extension.subjectAlternativeName, false,
                    new GeneralNames(new GeneralName(GeneralName.otherName, new DERSequence(other))));
        }
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA").build(chaves.getPrivate());
        X509CertificateHolder cert = builder.build(signer);

        try (PDDocument doc = org.apache.pdfbox.Loader.loadPDF(pdf);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDSignature assinatura = new PDSignature();
            assinatura.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
            assinatura.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
            assinatura.setSignDate(Calendar.getInstance());
            doc.addSignature(assinatura, conteudo -> {
                try {
                    CMSSignedDataGenerator g = new CMSSignedDataGenerator();
                    g.addSignerInfoGenerator(new JcaSignerInfoGeneratorBuilder(
                            new JcaDigestCalculatorProviderBuilder().build())
                            .build(new JcaContentSignerBuilder("SHA256withRSA").build(chaves.getPrivate()), cert));
                    g.addCertificates(new JcaCertStore(List.of(cert)));
                    return g.generate(new CMSProcessableByteArray(conteudo.readAllBytes()), false).getEncoded();
                } catch (Exception e) {
                    throw new java.io.IOException(e);
                }
            });
            doc.saveIncremental(out);
            return out.toByteArray();
        }
    }
}
