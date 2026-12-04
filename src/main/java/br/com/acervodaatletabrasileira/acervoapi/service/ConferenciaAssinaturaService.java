package br.com.acervodaatletabrasileira.acervoapi.service;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta.AssinaturaEncontrada;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta.ConferenciaAssinatura;
import br.com.acervodaatletabrasileira.acervoapi.model.Atleta.TipoAssinaturaContrato;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.x500.RDN;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.asn1.x500.style.IETFUtils;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.ASN1Sequence;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.util.Selector;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Conferência automática (e gratuita) das assinaturas digitais de um contrato em PDF.
 *
 * Diz se há assinatura, quem assinou, quem emitiu o certificado, se a assinatura
 * confere com o conteúdo e se o arquivo foi alterado depois de assinado.
 *
 * NÃO verifica a cadeia de confiança (ICP-Brasil / gov.br) nem revogação: isso é
 * feito pela curadoria no validador oficial do ITI (validar.iti.gov.br) antes de
 * marcar o contrato como validado.
 */
@Service
@Slf4j
public class ConferenciaAssinaturaService {

    /* OIDs ICP-Brasil gravados no certificado (otherName do SubjectAltName). */
    private static final String OID_DADOS_PESSOA_FISICA = "2.16.76.1.3.1";
    private static final String OID_CNPJ = "2.16.76.1.3.3";

    public ConferenciaAssinatura conferir(byte[] pdf) {
        ConferenciaAssinatura resultado = new ConferenciaAssinatura();
        resultado.setConferidoEm(Instant.now());
        resultado.setAssinaturas(new ArrayList<>());

        if (pdf == null || pdf.length < 5 || !new String(pdf, 0, 5).startsWith("%PDF")) {
            resultado.setPdfValido(false);
            resultado.setObservacao("O arquivo não é um PDF.");
            return resultado;
        }

        try (PDDocument doc = Loader.loadPDF(pdf)) {
            resultado.setPdfValido(true);

            for (PDSignature assinatura : doc.getSignatureDictionaries()) {
                // Carimbos de tempo (RFC 3161) não são assinaturas de pessoas.
                if ("ETSI.RFC3161".equals(assinatura.getSubFilter())) continue;
                resultado.getAssinaturas().add(lerAssinatura(assinatura, pdf));
            }
        } catch (Exception e) {
            log.warn("Não foi possível ler o PDF do contrato: {}", e.getMessage());
            resultado.setPdfValido(false);
            resultado.setObservacao("Não foi possível abrir o PDF.");
            return resultado;
        }

        resultado.setObservacao(resumo(resultado.getAssinaturas()));
        return resultado;
    }

    private AssinaturaEncontrada lerAssinatura(PDSignature assinatura, byte[] pdf) {
        AssinaturaEncontrada a = new AssinaturaEncontrada();
        a.setSignatario(assinatura.getName());
        if (assinatura.getSignDate() != null) {
            a.setAssinadaEm(assinatura.getSignDate().toInstant());
        }

        int[] faixa = assinatura.getByteRange();
        a.setCobreDocumentoInteiro(faixa != null && faixa.length == 4
                && (long) faixa[2] + faixa[3] == pdf.length);

        try {
            byte[] cms = assinatura.getContents(pdf);
            byte[] conteudoAssinado = assinatura.getSignedContent(pdf);
            CMSSignedData dados = new CMSSignedData(new CMSProcessableByteArray(conteudoAssinado), cms);

            SignerInformation signer = dados.getSignerInfos().getSigners().iterator().next();
            @SuppressWarnings("unchecked")
            Collection<X509CertificateHolder> certs =
                    dados.getCertificates().getMatches((Selector<X509CertificateHolder>) signer.getSID());
            if (certs.isEmpty()) {
                a.setIntegra(false);
                return a;
            }
            X509CertificateHolder cert = certs.iterator().next();

            String nome = nomeComum(cert.getSubject());
            if (nome != null) a.setSignatario(nome);
            a.setEmissor(nomeComum(cert.getIssuer()));
            a.setTipoProvavel(tipoProvavel(cert));
            a.setIntegra(signer.verify(new JcaSimpleSignerInfoVerifierBuilder().build(cert)));
        } catch (Exception e) {
            log.warn("Assinatura do contrato não pôde ser conferida: {}", e.getMessage());
            a.setIntegra(false);
        }
        return a;
    }

    /** CN do certificado. No e-CPF ele vem como "NOME:CPF"; só o nome interessa. */
    private static String nomeComum(X500Name nome) {
        RDN[] rdns = nome.getRDNs(BCStyle.CN);
        if (rdns.length == 0) return null;
        String cn = IETFUtils.valueToString(rdns[0].getFirst().getValue());
        int doisPontos = cn.indexOf(':');
        return doisPontos > 0 ? cn.substring(0, doisPontos) : cn;
    }

    static TipoAssinaturaContrato tipoProvavel(X509CertificateHolder cert) {
        String emissor = cert.getIssuer().toString().toLowerCase(Locale.ROOT);
        if (emissor.contains("governo federal") || emissor.contains("gov.br")) {
            return TipoAssinaturaContrato.GOV_BR;
        }

        Extension san = cert.getExtension(Extension.subjectAlternativeName);
        if (san == null) return null;

        boolean temCnpj = false;
        boolean temPessoaFisica = false;
        for (GeneralName nome : GeneralNames.getInstance(san.getParsedValue()).getNames()) {
            if (nome.getTagNo() != GeneralName.otherName) continue;
            ASN1Sequence seq = ASN1Sequence.getInstance(nome.getName());
            String oid = ASN1ObjectIdentifier.getInstance(seq.getObjectAt(0)).getId();
            if (OID_CNPJ.equals(oid)) temCnpj = true;
            if (OID_DADOS_PESSOA_FISICA.equals(oid)) temPessoaFisica = true;
        }
        if (temCnpj) return TipoAssinaturaContrato.E_CNPJ;
        if (temPessoaFisica) return TipoAssinaturaContrato.E_CPF;
        return null;
    }

    private static String resumo(List<AssinaturaEncontrada> assinaturas) {
        if (assinaturas.isEmpty()) {
            return "Nenhuma assinatura digital encontrada no PDF.";
        }
        if (assinaturas.stream().anyMatch(a -> !a.isIntegra())) {
            return "Há assinatura que não confere com o conteúdo do arquivo.";
        }
        if (assinaturas.stream().noneMatch(AssinaturaEncontrada::isCobreDocumentoInteiro)) {
            return "O arquivo foi alterado depois da última assinatura.";
        }
        return assinaturas.size() == 1
                ? "1 assinatura digital encontrada e íntegra."
                : assinaturas.size() + " assinaturas digitais encontradas e íntegras.";
    }
}
