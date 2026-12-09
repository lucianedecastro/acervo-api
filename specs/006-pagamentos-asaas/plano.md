# 006 — Pagamentos com o Asaas: plano técnico

## Abordagem

Tornar o `AsaasService` explícito sobre o ambiente, conciliar cada venda com o valor líquido devolvido pelo Asaas e dar à curadoria ações para sincronizar, simular e preparar as atletas para receber.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| URL do sandbox como padrão; produção por `ASAAS_BASE_URL` | Produção como padrão | Ninguém cobra dinheiro real por engano. |
| Tarifa = bruto − `netValue`; plataforma = `netValue` − repasse | Tarifa fixa configurada | O valor real vem do próprio Asaas. |
| Split na cobrança para a walletId da atleta | Repasse manual depois | A atleta recebe direto; a plataforma nunca segura o dinheiro dela. |
| `StatusFinanceiro.doStatusAsaas` | Mapear em cada chamada | Um só mapa, testável. |
| Webhook protegido por token no cabeçalho | Webhook aberto | Só o Asaas confirma pagamentos. |

## Modelo de dados

- `Transacao`: `statusGateway`, `taxaGateway`, `valorLiquidoPlataforma`, `erroGateway`.
- Novo status `VENCIDA_GATEWAY`.

## API

| Método e rota | Quem acessa | Para quê |
| --- | --- | --- |
| `POST /licenciamento/admin/transacoes/{id}/sincronizar` | ADMIN | Buscar o status no Asaas |
| `POST /licenciamento/admin/transacoes/{id}/simular-pagamento` | ADMIN, só sandbox | Testar sem dinheiro |
| `GET /licenciamento/admin/prontidao` | ADMIN | Ambiente, chave, webhook |
| `GET /atletas/admin/recebimentos` | ADMIN | Situação de cada atleta |
| `PUT /atletas/{id}/gateway/wallet`, `POST /atletas/{id}/gateway/subconta` | ADMIN | Preparar a atleta |
| `POST /webhooks/asaas` | Asaas (token) | Confirmação automática |

## Site

- Simulação e cobrança com "atleta recebe / tarifa / plataforma".
- Vendas com colunas de repasse, tarifa e plataforma, filtro Vencido e motivo do erro.
- `/admin/recebimentos` com identidade, contrato e conta Asaas por atleta.

## Riscos e mitigação

- **Split desligado na conta principal.** Mitigação: erro legível do Asaas (`errors[0].description`) e item no guia de problemas conhecidos.

## Estratégia de testes

- `PagamentoConciliacaoTest`: o exemplo do CA-01.
- Teste de ponta a ponta no sandbox em 05 e 06/12/2026 com uma atleta de teste.
- Suíte: 133 testes.

## Ordem de entrega

API (acervo-api#11) antes do site (acervo-front#13). Variáveis `ASAAS_API_KEY` e `ASAAS_WEBHOOK_TOKEN` no Render.
