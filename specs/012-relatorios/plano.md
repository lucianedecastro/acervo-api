# 012 — Relatórios do Admin em PDF e Excel: plano técnico

## Abordagem

Um pacote `service/relatorio` separa a coleta de dados (`RelatorioDadosService`, `PanoramaAcervo`, `LinhaDoTempo`) da escrita de cada formato (`RelatorioPdfService`, `RelatorioExcelService`). A geração roda fora do event loop do WebFlux.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| PDFBox (já usado nos contratos) para o PDF | Gerar HTML e converter | Sem dependência nova e controle total do layout. |
| Apache POI 5.3 (`poi-ooxml`, Apache 2.0) para o Excel | CSV | Abas, barras de dados e filtros. |
| Fraunces e Inter embutidas no PDF (licença SIL OFL) | Fontes padrão do PDF | Identidade visual do site. |
| Miniaturas pelo Cloudinary (240 px, `g_face`), com tempo limite | Imagem original | Arquivo leve e rosto centralizado; falha não derruba o relatório. |
| `boundedElastic` para a geração | Rodar no event loop | Geração bloqueante não pode travar a API reativa. |
| CORS expõe `Content-Disposition` | Nome fixo no site | O site lê o nome do arquivo gerado. |

## API

| Método e rota | Quem acessa | Para quê |
| --- | --- | --- |
| `GET /admin/relatorios/panorama.pdf`, `.xlsx` | ADMIN | Panorama |
| `GET /admin/relatorios/linha-do-tempo.pdf`, `.xlsx` (`?incluirRascunhos=true`) | ADMIN | Linha do tempo |

## Site

- `/admin/relatorios` com dois cartões, botões de download, "Gerando…" e tempo limite de 2 minutos (por causa do Render gratuito, que dorme).

## Estratégia de testes

- `RelatorioExportTest`: contagens por estado, região e modalidade, limpeza do HTML dos marcos, ordem cronológica, PDFs e planilhas válidos.
- `SecurityRulesTest`: 401 e 403.
- Suíte: 182 testes, 0 falhas.

## Ordem de entrega

API (acervo-api#19) antes do site (acervo-front#31).
