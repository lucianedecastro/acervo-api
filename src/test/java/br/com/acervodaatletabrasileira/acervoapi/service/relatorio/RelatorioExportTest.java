package br.com.acervodaatletabrasileira.acervoapi.service.relatorio;

import br.com.acervodaatletabrasileira.acervoapi.model.Atleta;
import br.com.acervodaatletabrasileira.acervoapi.model.FotoPerfilAtleta;
import br.com.acervodaatletabrasileira.acervoapi.model.ItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.LocalAtleta;
import br.com.acervodaatletabrasileira.acervoapi.model.MarcoPioneiro;
import br.com.acervodaatletabrasileira.acervoapi.model.Modalidade;
import br.com.acervodaatletabrasileira.acervoapi.model.StatusItemAcervo;
import br.com.acervodaatletabrasileira.acervoapi.model.TipoItemAcervo;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class RelatorioExportTest {

    private static final ZonedDateTime AGORA = ZonedDateTime.of(2026, 12, 6, 16, 30, 0, 0, RelatorioDadosService.FUSO);

    private static Modalidade modalidade(String id, String nome) {
        Modalidade m = new Modalidade();
        m.setId(id);
        m.setNome(nome);
        m.setAtiva(true);
        return m;
    }

    private static Atleta atleta(String id, String nome, String uf, String cidade, Atleta.CategoriaAtleta cat,
                                 boolean pioneira, String... modalidades) {
        Atleta a = new Atleta();
        a.setId(id);
        a.setNome(nome);
        a.setCategoria(cat);
        a.setPioneira(pioneira);
        a.setModalidadesIds(List.of(modalidades));
        if (uf != null) a.setNaturalidade(new LocalAtleta(uf, cidade, null, null, null));
        a.setFotoPerfil(new FotoPerfilAtleta(null, "https://res.cloudinary.com/x/image/upload/v1/" + id + ".jpg",
                null, null, null, null, true));
        return a;
    }

    private static List<Modalidade> modalidades() {
        return List.of(modalidade("nat", "Natação"), modalidade("atl", "Atletismo"), modalidade("vol", "Voleibol"),
                modalidade("jud", "Judô"), modalidade("bas", "Basquete"), modalidade("ten", "Tênis"),
                modalidade("fut", "Futebol"));
    }

    private static List<Atleta> atletas() {
        var H = Atleta.CategoriaAtleta.HISTORICA;
        var A = Atleta.CategoriaAtleta.ATIVA;
        return new ArrayList<>(List.of(
                atleta("1", "Maria Lenk", "SP", "São Paulo", H, true, "nat"),
                atleta("2", "Aida dos Santos", "RJ", "Niterói", H, true, "atl"),
                atleta("3", "Melânia Luz", "SP", "São Paulo", H, true, "atl"),
                atleta("4", "Isabel Salgado", "RJ", "Rio de Janeiro", H, false, "vol"),
                atleta("5", "Soraia André", "SP", "Mogi das Cruzes", H, true, "jud"),
                atleta("6", "Hortência Marcari", "SP", "Potirendaba", A, false, "bas"),
                atleta("7", "Florence Teixeira", null, null, H, true, "ten"),
                atleta("8", "Atleta de Joinville", "SC", "Joinville", A, false, "vol", "fut"),
                atleta("9", "Atleta de Recife", "PE", "Recife", A, false, "atl"),
                atleta("10", "Atleta de Manaus", "AM", "Manaus", A, false),
                atleta("11", "Atleta de Porto Alegre", "RS", "Porto Alegre", Atleta.CategoriaAtleta.ESPOLIO, false, "nat")
        ));
    }

    private static List<MarcoPioneiro> marcos() {
        List<MarcoPioneiro> l = new ArrayList<>();
        l.add(marco("m1", 1932, "Julho de 1932", "Primeira mulher sul-americana a disputar os Jogos Olímpicos", "1", "nat",
                "<p>Aos 17 anos, Maria Lenk integrou a delegação brasileira em Los Angeles.</p><p>Texto de exemplo para a prévia do relatório, com dois parágrafos e <strong>formatação</strong> do editor &amp; entidades.</p>",
                "Comitê Olímpico do Brasil", "https://www.cob.org.br/"));
        l.add(marco("m2", 1948, "Agosto de 1948", "Marco de exemplo de Melânia Luz em Londres", "3", "atl",
                "<p>Descrição de exemplo.</p>", "Fonte de exemplo", null));
        l.add(marco("m3", 1964, "Outubro de 1964", "Marco de exemplo de Aida dos Santos em Tóquio", "2", "atl",
                "<p>Descrição de exemplo mais longa para testar a quebra de linhas na coluna de texto do documento, "
                        + "que precisa continuar legível e elegante mesmo quando o texto ocupa várias linhas seguidas "
                        + "e passa da altura da foto ao lado.</p>", "Hemeroteca Digital Brasileira", "https://memoria.bn.br/"));
        l.add(marco("m4", 1988, null, "Marco de exemplo de Soraia André", "5", "jud", null, null, null));
        MarcoPioneiro r = marco("m5", 1925, "Década de 1920", "Marco em rascunho de Florence Teixeira", "7", "ten",
                "<p>Pesquisa em andamento.</p>", "Recortes da Hemeroteca", null);
        r.setStatus(MarcoPioneiro.Status.RASCUNHO);
        l.add(r);
        return l;
    }

    private static MarcoPioneiro marco(String id, int ano, String data, String titulo, String atletaId, String mod,
                                       String desc, String fonte, String link) {
        MarcoPioneiro m = new MarcoPioneiro();
        m.setId(id);
        m.setAno(ano);
        m.setDataTexto(data);
        m.setTitulo(titulo);
        m.setAtletaId(atletaId);
        m.setModalidadeId(mod);
        m.setDescricao(desc);
        m.setFontePesquisa(fonte);
        m.setLinkFontePesquisa(link);
        m.setStatus(MarcoPioneiro.Status.PUBLICADO);
        return m;
    }

    private static List<ItemAcervo> itens() {
        List<ItemAcervo> l = new ArrayList<>();
        TipoItemAcervo[] tipos = {TipoItemAcervo.FOTO, TipoItemAcervo.FOTO, TipoItemAcervo.FOTO,
                TipoItemAcervo.RECORTE_IMPRENSA, TipoItemAcervo.RECORTE_IMPRENSA, TipoItemAcervo.DOCUMENTO_OFICIAL};
        for (TipoItemAcervo t : tipos) {
            ItemAcervo i = new ItemAcervo();
            i.setTipo(t);
            i.setStatus(StatusItemAcervo.PUBLICADO);
            l.add(i);
        }
        return l;
    }

    @Test
    void panoramaContaPorEstadoRegiaoEModalidade() {
        PanoramaAcervo p = RelatorioDadosService.montarPanorama(atletas(), modalidades(), itens(), 4, AGORA);

        assertThat(p.totalAtletas()).isEqualTo(11);
        assertThat(p.estadosRepresentados()).isEqualTo(6);
        assertThat(p.atletasComCidadeNatal()).isEqualTo(10);
        assertThat(p.porEstado().get(0).codigo()).isEqualTo("SP");
        assertThat(p.porEstado().get(0).quantidade()).isEqualTo(4);
        assertThat(p.porEstado()).last().extracting(PanoramaAcervo.Contagem::rotulo).isEqualTo("Não informado");
        assertThat(p.estadosSemAtletas()).hasSize(21).contains("Bahia").doesNotContain("Santa Catarina");
        Map<String, Long> regioes = p.porRegiao().stream()
                .collect(Collectors.toMap(PanoramaAcervo.Contagem::rotulo, PanoramaAcervo.Contagem::quantidade));
        assertThat(regioes).containsEntry("Sudeste", 6L).containsEntry("Sul", 2L).containsEntry("Norte", 1L)
                .containsEntry("Centro-Oeste", 0L).containsEntry("Não informado", 1L);
        Map<String, Long> mods = p.porModalidade().stream()
                .collect(Collectors.toMap(PanoramaAcervo.Contagem::rotulo, PanoramaAcervo.Contagem::quantidade));
        assertThat(mods).containsEntry("Atletismo", 3L).containsEntry("Voleibol", 2L).containsEntry("Futebol", 1L)
                .containsEntry("Não informado", 1L);
        assertThat(p.atletasNaSecaoPioneiras()).isEqualTo(5);
        assertThat(p.atletas().get(0).nome()).isEqualTo("Aida dos Santos");
    }

    @Test
    void linhaDoTempoOrdenaPorAnoELimpaHtml() {
        var atletas = atletas().stream().collect(Collectors.toMap(Atleta::getId, a -> a));
        LinhaDoTempo l = RelatorioDadosService.montarLinhaDoTempo(marcos(), atletas, modalidades(), true, AGORA);
        assertThat(l.marcos()).extracting(LinhaDoTempo.Marco::ano).containsExactly(1925, 1932, 1948, 1964, 1988);
        LinhaDoTempo.Marco lenk = l.marcos().get(1);
        assertThat(lenk.descricao()).hasSize(2);
        assertThat(lenk.descricao().get(1)).contains("formatação do editor & entidades").doesNotContain("<");
        assertThat(lenk.atleta()).isEqualTo("Maria Lenk");
        assertThat(lenk.modalidade()).isEqualTo("Natação");
        assertThat(l.marcos().get(0).publicado()).isFalse();
    }

    @Test
    void geraPdfsEPlanilhasValidos() throws Exception {
        PanoramaAcervo p = RelatorioDadosService.montarPanorama(atletas(), modalidades(), itens(), 4, AGORA);
        var atletas = atletas().stream().collect(Collectors.toMap(Atleta::getId, a -> a));
        LinhaDoTempo l = RelatorioDadosService.montarLinhaDoTempo(marcos(), atletas, modalidades(), true, AGORA);

        byte[] panoramaPdf = new RelatorioPdfService().panorama(p);
        Map<String, byte[]> fotos = l.marcos().stream().filter(m -> m.imagemUrl() != null)
                .collect(Collectors.toMap(LinhaDoTempo.Marco::imagemUrl, m -> fotoDeExemplo(m.ano()), (a, b) -> a));
        byte[] linhaPdf = new RelatorioPdfService().linhaDoTempo(l, fotos);
        byte[] panoramaXlsx = new RelatorioExcelService().panorama(p);
        byte[] linhaXlsx = new RelatorioExcelService().linhaDoTempo(l);

        try (PDDocument d = Loader.loadPDF(panoramaPdf)) {
            String txt = new PDFTextStripper().getText(d);
            assertThat(txt).contains("Panorama do acervo", "São Paulo (SP)", "Atletismo", "Ainda sem atletas cadastradas");
        }
        try (PDDocument d = Loader.loadPDF(linhaPdf)) {
            String txt = new PDFTextStripper().getText(d);
            assertThat(txt).contains("Linha do tempo dos marcos", "Anos 1930", "Maria Lenk", "Florence Teixeira");
        }
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(panoramaXlsx))) {
            assertThat(wb.getSheet("Por estado")).isNotNull();
            assertThat(wb.getSheet("Atletas").getLastRowNum()).isGreaterThan(10);
        }
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(linhaXlsx))) {
            assertThat(wb.getSheet("Linha do tempo").getLastRowNum()).isGreaterThan(5);
        }

        Path dir = Path.of("target", "relatorios-exemplo");
        Files.createDirectories(dir);
        Files.write(dir.resolve("panorama.pdf"), panoramaPdf);
        Files.write(dir.resolve("linha-do-tempo.pdf"), linhaPdf);
        Files.write(dir.resolve("panorama.xlsx"), panoramaXlsx);
        Files.write(dir.resolve("linha-do-tempo.xlsx"), linhaXlsx);
    }

    @Test
    void miniaturaDoCloudinaryPedeQuadradoPequeno() {
        assertThat(RelatorioPdfService.miniatura("https://res.cloudinary.com/abc/image/upload/v12/pasta/foto.png"))
                .isEqualTo("https://res.cloudinary.com/abc/image/upload/c_fill,g_face,w_240,h_240,q_auto,f_jpg/v12/pasta/foto.png");
        assertThat(RelatorioPdfService.miniatura("https://exemplo.com/a.jpg")).isEqualTo("https://exemplo.com/a.jpg");
    }

    private static byte[] fotoDeExemplo(int semente) {
        try {
            BufferedImage img = new BufferedImage(240, 240, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            g.setPaint(new GradientPaint(0, 0, new Color(140, 74, 61), 240, 240, new Color(201, 164, 92)));
            g.fillRect(0, 0, 240, 240);
            g.setColor(new Color(246, 241, 231, 120));
            g.fillOval(70, 40 + semente % 20, 100, 100);
            g.fillOval(40, 150, 160, 140);
            g.dispose();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "jpg", out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
