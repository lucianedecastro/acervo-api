# 009 — Licenciamento de ponta a ponta: plano técnico

## Abordagem

Um `PedidoLicenciamentoService` orquestra o ciclo: pedido público, decisão da curadoria, cobrança no Asaas (spec 006), pós-pagamento disparado pelo webhook ou pela sincronização, e entrega do original por token. E-mails pelo Resend; selo pela spec 003.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| Pedido com análise da curadoria | Checkout automático, sem análise | Escolha da responsável pelo produto: o uso precisa ser avaliado e o preço depende dele. |
| Token aleatório com só o hash salvo | Token salvo em claro | Um vazamento do banco não entrega os links. |
| Links assinados do Cloudinary com 1 hora | Link permanente do original | O original é o produto pago. |
| Pós-pagamento idempotente, chamado por webhook, sincronizar e simular | Lógica só no webhook | Três gatilhos, um caminho só. |
| Selo da licença em segundo plano | Selo síncrono | A rede pode demorar; a compradora não espera. |
| Conversor de leitura do Mongo que transforma status desconhecido em `PENDENTE` | Apagar registros antigos | Um documento antigo derrubava a lista inteira. |

## API

| Método e rota | Quem acessa | Para quê |
| --- | --- | --- |
| `POST /licenciamento/pedidos` | Público | Pedido |
| `GET /licenciamento/admin/pedidos` | ADMIN | Lista |
| `POST /licenciamento/admin/pedidos/{id}/aprovar`, `.../negar` | ADMIN | Decisão |
| `POST /licenciamento/admin/pedidos/{id}/reenviar-download` | ADMIN | Reenvio |
| `GET /licenciamento/download/{token}` | Público com token | Links do original |

Variável nova opcional: `CURADORIA_EMAIL`.

## Site

- Formulário de pedido na página do item (só em itens disponíveis para licenciamento).
- `/licenca/:token` com os downloads, a validade e o selo, fora dos buscadores.
- `/admin/licenciamentos/pedidos` com aprovar, negar, conferir pagamento, simular (sandbox) e reenviar.

## Riscos e mitigação

- **Spam no formulário público.** Mitigação: campo-isca e limite por hora.
- **Webhook perdido.** Mitigação: botão Sincronizar.

## Estratégia de testes

- `PedidoLicenciamentoServiceTest` (15 casos): validação, campo-isca, bloqueio comercial, aprovação, erro do Asaas, idempotência, expiração e limite do download.
- `MongoConversoesConfigTest` (3 casos) para status legados.
- `SecurityRulesTest`: rotas públicas e de curadoria.
- Suíte: 168 testes. Teste real no sandbox com uma atleta de teste.

## Ordem de entrega

API (acervo-api#15, #16) antes do site (acervo-front#23, #24).
