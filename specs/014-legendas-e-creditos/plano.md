# 014 — Legendas e créditos das fotos: plano técnico

## Abordagem

Campos opcionais novos (sem migração), rotas `PATCH` específicas para legenda e crédito das fotos da atleta, e salvamento correto no formulário da modalidade. No site, um único componente de legenda e crédito, reaproveitado em atletas e modalidades.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| `PATCH` só para legenda e crédito | Reenviar a foto | Editar texto não exige novo upload. |
| Campo `credito` opcional | Preencher com "Acervo" | Crédito errado é pior que crédito vazio. |
| Reenviar a galeria como está ao editar a modalidade | Mandar `fotos: []` | O envio vazio apagava a galeria. |

## API

| Método e rota | Quem acessa | Para quê |
| --- | --- | --- |
| `PATCH /atletas/{id}/foto-perfil/legenda` | ADMIN | Legenda e crédito da foto de perfil |
| `PATCH /atletas/{id}/foto-destaque/legenda` | ADMIN | Legenda e crédito da foto de destaque |
| `PUT /modalidades/{id}` | ADMIN | Agora salva `legendaFotoDestaque` e `creditoFotoDestaque` |

## Estratégia de testes

- `LegendaCreditoFotoAtletaTest` (3) e `LegendaCreditoModalidadeTest` (3). Suíte: 191 testes.

## Ordem de entrega

API (acervo-api#21, #22) antes do site (acervo-front#34, #36).
