# 009 — Licenciamento de ponta a ponta: tarefas

## Fase 1 — Pedido

- [x] T01 Pedido público com validação, campo-isca e limite por hora (RF-01, RF-02, RN-05, CA-03) — acervo-api#15
- [x] T02 Bloqueio comercial no pedido (RN-01) — acervo-api#15
- [x] T03 E-mails para a compradora e a curadoria — acervo-api#15

## Fase 2 — Decisão e cobrança

- [x] T04 Aprovar com valor e prazo, gerando cobrança com split (RF-03) — acervo-api#15
- [x] T05 Negar com motivo e e-mail cuidadoso (RF-03) — acervo-api#15

## Fase 3 — Pós-pagamento e entrega

- [x] T06 Pós-pagamento idempotente a partir de webhook, sincronizar e simular (RF-04, RN-02, RN-03, CA-01) — acervo-api#15
- [x] T07 Token de download com hash, 30 dias e 20 acessos (RF-05, RN-04, CA-02) — acervo-api#15
- [x] T08 Selo da licença em segundo plano (RF-04) — acervo-api#15
- [x] T09 Reenvio do link (RF-06) — acervo-api#15

## Fase 4 — Site

- [x] T10 Formulário na página do item — acervo-front#23
- [x] T11 Página `/licenca/:token` fora dos buscadores — acervo-front#23
- [x] T12 Admin > Pedidos — acervo-front#23

## Fase 5 — Dados antigos

- [x] T13 Status legado `PENDENTE` e conversor de leitura (RF-07, CA-04) — acervo-api#16
- [x] T14 Rótulo "Registro antigo" — acervo-front#24

## Fase 6 — Verificação e entrega

- [x] T15 `PedidoLicenciamentoServiceTest`, `MongoConversoesConfigTest` e segurança passando
- [x] T16 Teste de ponta a ponta no sandbox do Asaas
- [x] T17 Publicar API e depois site
