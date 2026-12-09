# 010 — Atualizar o endereço do perfil sem quebrar links: plano técnico

## Abordagem

Guardar o histórico de endereços na própria atleta e fazer a busca por endereço aceitar o atual e os antigos, devolvendo sempre o atual para o site redirecionar.

## Decisões técnicas

| Decisão | Alternativa descartada | Motivo |
| --- | --- | --- |
| Lista `slugsAnteriores` na atleta | Tabela de redirecionamentos separada | Simples, e a busca já é por atleta. |
| Ação explícita `PATCH /atletas/{id}/slug` | Atualizar ao salvar o nome | Evita quebrar links por uma correção qualquer. |
| 301 no middleware da Vercel para robôs | Só redirecionar na SPA | Robôs não executam JavaScript e o 301 transfere a relevância no Google. |

## API

| Método e rota | Quem acessa | Para quê |
| --- | --- | --- |
| `PATCH /atletas/{id}/slug` | ADMIN | Refazer o endereço |
| `GET /atletas/perfil/{slug}` | Público | Aceita endereço antigo e devolve o atual |

## Estratégia de testes

- `AtletaSlugServiceTest`: geração, histórico e endereços ocupados.
- Site conferido com endereço antigo (redirecionamento com `replace`).

## Ordem de entrega

API (acervo-api#14) antes do site (acervo-front#19).
