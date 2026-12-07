package br.com.acervodaatletabrasileira.acervoapi.controller;

import br.com.acervodaatletabrasileira.acervoapi.service.relatorio.RelatorioDadosService;
import br.com.acervodaatletabrasileira.acervoapi.service.relatorio.RelatorioExcelService;
import br.com.acervodaatletabrasileira.acervoapi.service.relatorio.RelatorioPdfService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.LocalDate;
import java.util.function.Supplier;

/**
 * Relatórios para download no Admin (rota /admin/**, exclusiva da curadoria):
 * panorama quantitativo do acervo e linha do tempo das Pioneiras, em PDF e Excel.
 */
@RestController
@RequestMapping("/admin/relatorios")
@Tag(name = "Relatórios", description = "Exportações do acervo em PDF e Excel")
@SecurityRequirement(name = "bearerAuth")
public class RelatorioController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final RelatorioDadosService dados;
    private final RelatorioPdfService pdf;
    private final RelatorioExcelService excel;

    public RelatorioController(RelatorioDadosService dados, RelatorioPdfService pdf, RelatorioExcelService excel) {
        this.dados = dados;
        this.pdf = pdf;
        this.excel = excel;
    }

    @Operation(summary = "Panorama do acervo em PDF (atletas por estado, região, modalidade...)")
    @GetMapping("/panorama.pdf")
    public Mono<ResponseEntity<byte[]>> panoramaPdf() {
        return dados.panorama().flatMap(p -> gerar(() -> pdf.panorama(p)))
                .map(b -> arquivo(b, MediaType.APPLICATION_PDF, "panorama-acervo-carmen-brandao", "pdf"));
    }

    @Operation(summary = "Panorama do acervo em Excel (.xlsx), com a lista de atletas")
    @GetMapping("/panorama.xlsx")
    public Mono<ResponseEntity<byte[]>> panoramaExcel() {
        return dados.panorama().flatMap(p -> gerar(() -> excel.panorama(p)))
                .map(b -> arquivo(b, XLSX, "panorama-acervo-carmen-brandao", "xlsx"));
    }

    @Operation(summary = "Linha do tempo das Pioneiras em PDF")
    @GetMapping("/linha-do-tempo.pdf")
    public Mono<ResponseEntity<byte[]>> linhaDoTempoPdf(
            @RequestParam(defaultValue = "false") boolean incluirRascunhos) {
        return dados.linhaDoTempo(incluirRascunhos).flatMap(l -> gerar(() -> pdf.linhaDoTempo(l)))
                .map(b -> arquivo(b, MediaType.APPLICATION_PDF, "linha-do-tempo-mulher-brasileira-no-esporte", "pdf"));
    }

    @Operation(summary = "Linha do tempo das Pioneiras em Excel (.xlsx)")
    @GetMapping("/linha-do-tempo.xlsx")
    public Mono<ResponseEntity<byte[]>> linhaDoTempoExcel(
            @RequestParam(defaultValue = "false") boolean incluirRascunhos) {
        return dados.linhaDoTempo(incluirRascunhos).flatMap(l -> gerar(() -> excel.linhaDoTempo(l)))
                .map(b -> arquivo(b, XLSX, "linha-do-tempo-mulher-brasileira-no-esporte", "xlsx"));
    }

    /** Geração do arquivo (e download das fotos) fora das threads do event loop. */
    private static Mono<byte[]> gerar(Supplier<byte[]> gerador) {
        return Mono.fromSupplier(gerador).subscribeOn(Schedulers.boundedElastic());
    }

    private static ResponseEntity<byte[]> arquivo(byte[] corpo, MediaType tipo, String nome, String extensao) {
        String arquivo = nome + "-" + LocalDate.now(RelatorioDadosService.FUSO) + "." + extensao;
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(arquivo).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(tipo)
                .body(corpo);
    }
}
