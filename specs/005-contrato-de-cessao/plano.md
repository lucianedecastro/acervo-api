# 005 — Contrato de cessão da atleta: plano técnico

## Abordagem

Um serviço de contrato com ciclo de estados, armazenamento privado no Cloudinary e conferência de assinatura digital com bibliotecas gratuitas. A regra "licenciar exige contrato validado" fica no serviço do item, num único ponto.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| PDFBox + Bouncy Castle para ler as assinaturas | Serviço pago de validação | Custo zero e roda dentro da API. |
| PDF no Cloudinary como `type=private`, `raw`, link de 10 minutos | Link público | O contrato tem dados pessoais. |
| Bloquear o upload antigo `/atletas/{id}/documentos?tipo=CONTRATO` | Manter as duas rotas | O caminho antigo marcava "assinado" sem conferência. |
| Contratos do fluxo antigo aparecem como "aguardando validação" | Apagar ou dar como válidos | Não perder dados nem validar sem conferir. |
| Decisões gravadas no log de governança | Só no documento | Rastreabilidade para LGPD. |

## API

| Método e rota | Quem acessa | Para quê |
| --- | --- | --- |
| `GET`, `POST /atletas/me/contrato`, `GET /atletas/me/contrato/arquivo` | ATLETA | Situação, envio e arquivo |
| `GET /atletas/admin/contratos` | ADMIN | Lista com itens para licenciamento |
| `POST /atletas/{id}/contrato`, `GET .../arquivo` | ADMIN | Enviar em nome da atleta, abrir |
| `PATCH /atletas/{id}/contrato/validacao` | ADMIN | Validar ou recusar |
| `POST /atletas/{id}/contrato/selo` | ADMIN | Selo em blockchain |

## Site

- `/dashboard/contrato` em três passos: baixar a minuta, assinar no gov.br, enviar.
- `/admin/contratos` com filtros, PDF privado, link para o validador do ITI, conferência automática, validação com sugestão de signatária pela categoria.
- Minuta de apresentação em `public/modelos/contrato-cessao-minuta.pdf`, com marca d'água.

## Riscos e mitigação

- **Conferência automática passar a falsa impressão de validade jurídica.** Mitigação: a tela sempre leva ao validador oficial e a decisão é humana.

## Estratégia de testes

- `ConferenciaAssinaturaServiceTest` com PDFs assinados de verdade nos testes, incluindo adulteração e bytes acrescentados.
- `ContratoAtletaServiceTest`: ciclo completo.
- `ItemLicenciavelContratoTest`: regra do item licenciável.
- `ContratoSecurityTest`: rotas da atleta e da curadoria.
- Suíte: 124 testes.

## Ordem de entrega

API (acervo-api#10) antes do site (acervo-front#12).
